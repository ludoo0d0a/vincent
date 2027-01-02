#!/usr/bin/env python3
"""Build ML Kit score pack (JSON + markdown) from LabelScanE2eTest report."""

from __future__ import annotations

import argparse
import json
import re
import unicodedata
from collections import defaultdict
from pathlib import Path
from typing import Any


FIELDS = ("domain", "appellation", "vintage", "cuvee", "grape", "producer")


def fold_keep_accents(s: str) -> str:
    """Lowercase; keep accents (NFKC + casefold)."""
    return unicodedata.normalize("NFKC", s or "").casefold().strip()


def fold_strip_accents(s: str) -> str:
    s = unicodedata.normalize("NFKD", s or "")
    s = "".join(ch for ch in s if not unicodedata.combining(ch))
    return s.casefold().strip()


def levenshtein(a: str, b: str) -> int:
    if a == b:
        return 0
    if not a:
        return len(b)
    if not b:
        return len(a)
    prev = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        cur = [i]
        for j, cb in enumerate(b, 1):
            ins = cur[j - 1] + 1
            delete = prev[j] + 1
            sub = prev[j - 1] + (ca != cb)
            cur.append(min(ins, delete, sub))
        prev = cur
    return prev[-1]


def cer(hyp: str, ref: str) -> float:
    """Character error rate = edit_distance / max(1, len(ref))."""
    if not ref and not hyp:
        return 0.0
    if not ref:
        return 1.0
    return levenshtein(hyp, ref) / len(ref)


def map_field_status(check: dict[str, Any] | None, expected: str | None, optional: bool) -> str:
    if expected is None or expected == "":
        return "not-printed"
    if check is None:
        return "optional-missing" if optional else "missing"
    status = check.get("status") or ""
    match = bool(check.get("match"))
    found = check.get("found")
    if match:
        return "correct"
    if found in (None, ""):
        return "optional-missing" if optional or check.get("optional") else "missing"
    # Non-empty classified value that does not match expected → wrong,
    # including optional fields (optional_miss in the e2e report).
    return "wrong"


def producer_score(expected_producer: str | None, class_checks: list[dict], found_domain: str | None) -> dict:
    if not expected_producer:
        return {
            "expected": None,
            "classified": None,
            "status": "not-printed",
        }
    bad = next(
        (c for c in class_checks if c.get("rule") == "producer_as_domain" and not c.get("ok")),
        None,
    )
    # Parser folds producer into domain; classified producer is only observable
    # when mis-attributed, otherwise leave null (not a dedicated field).
    if bad:
        return {
            "expected": expected_producer,
            "classified": found_domain,
            "status": "wrong",
            "detail": bad.get("detail"),
        }
    ok = next((c for c in class_checks if c.get("rule") == "producer_as_domain"), None)
    return {
        "expected": expected_producer,
        # Parser has no dedicated producer field; classified is domain when
        # producer was not mistaken, otherwise the mistaken domain/cuvee.
        "classified": found_domain,
        "status": "correct" if ok is None or ok.get("ok") else "wrong",
        "detail": (ok or {}).get("detail"),
    }


def expected_strings_for_cer(label: dict[str, Any] | None) -> list[str]:
    if not label:
        return []
    out = []
    for k in ("domain", "appellation", "vintage", "cuvee", "grape", "producer"):
        v = label.get(k)
        if isinstance(v, str) and v.strip():
            out.append(v.strip())
    return out


def image_group(name: str) -> str:
    base = name.split("/")[-1]
    if name.startswith("raw/") or name.startswith("raw:"):
        return "raw"
    if base.startswith("bottle0") or base.startswith("group0"):
        return "bottle01-09"
    if base.startswith("louviere"):
        return "louviere"
    if base.startswith("lestage"):
        return "lestage"
    if name.startswith("sequence:") or name.startswith("sequence/"):
        # attribute sequence under its bottle family when possible
        if "louviere" in name:
            return "louviere"
        if "lestage" in name:
            return "lestage"
        return "sequence"
    return "other"


def lookup_expected(expected_root: dict, image: str) -> dict[str, Any] | None:
    if image in expected_root:
        node = expected_root[image]
        if isinstance(node, dict) and "labels" in node:
            return None  # group handled separately
        return node if isinstance(node, dict) else None
    raw = expected_root.get("raw") or {}
    if image in raw:
        node = raw[image]
        if isinstance(node, dict) and "labels" not in node:
            return node
    return None


def lookup_expected_producer(expected_root: dict, image: str, bottle: int | None = None) -> str | None:
    if image.startswith("sequence:"):
        seq_name = image.split(":", 1)[1]
        seq = (expected_root.get("sequence") or {}).get(seq_name) or {}
        return seq.get("producer")
    node = lookup_expected(expected_root, image)
    if node:
        return node.get("producer")
    # groups
    for key in (image, image if image.startswith("raw/") else f"raw/{image}"):
        g = expected_root.get(key) or (expected_root.get("raw") or {}).get(key)
        if isinstance(g, dict) and "labels" in g and bottle is not None:
            for lab in g["labels"]:
                if lab.get("bottle") == bottle:
                    return lab.get("producer")
    return None


def checks_to_fields(
    field_checks: list[dict],
    expected_label: dict | None,
    class_checks: list[dict],
    found: dict | None,
) -> dict[str, dict]:
    by_field = {c["field"]: c for c in field_checks}
    out: dict[str, dict] = {}
    for field in FIELDS:
        if field == "producer":
            out[field] = producer_score(
                (expected_label or {}).get("producer"),
                class_checks,
                (found or {}).get("domain"),
            )
            continue
        check = by_field.get(field)
        expected = (check or {}).get("expected")
        if expected is None and expected_label is not None:
            expected = expected_label.get(field)
        optional = bool((check or {}).get("optional")) or (
            field in ((expected_label or {}).get("optional") or [])
        )
        classified = (check or {}).get("found")
        status = map_field_status(check, expected, optional)
        out[field] = {
            "expected": expected,
            "classified": classified,
            "status": status,
            "allowlisted": bool((check or {}).get("allowlisted")),
            "reportStatus": (check or {}).get("status"),
        }
    return out


def best_window_cer(hyp: str, needle: str) -> float:
    """Min CER of any window of hyp against needle (OCR may contain extra lines)."""
    if not needle:
        return 0.0
    if not hyp:
        return 1.0
    if needle in hyp:
        return 0.0
    n, m = len(hyp), len(needle)
    best = 1.0
    lo = max(1, m - 2)
    hi = min(n, m + 4)
    for w in range(lo, hi + 1):
        last = n - w
        # Cap window scans on very long sequence OCR.
        step = 1 if last <= 400 else max(1, last // 400)
        i = 0
        while i <= last:
            best = min(best, cer(hyp[i : i + w], needle))
            if best == 0.0:
                return 0.0
            i += step
    return best


def cer_for_image(ocr_lines: list[str], expected_label: dict | None) -> dict:
    refs = expected_strings_for_cer(expected_label)
    hyp = "\n".join(ocr_lines or [])
    hyp_acc = fold_keep_accents(hyp)
    hyp_stripped = fold_strip_accents(hyp)
    ref_acc = fold_keep_accents("\n".join(refs))
    ref_stripped = fold_strip_accents("\n".join(refs))
    field_cers_acc = [best_window_cer(hyp_acc, fold_keep_accents(r)) for r in refs] if refs else []
    field_cers_strip = [
        best_window_cer(hyp_stripped, fold_strip_accents(r)) for r in refs
    ] if refs else []
    mean_field_acc = round(sum(field_cers_acc) / len(field_cers_acc), 4) if field_cers_acc else None
    mean_field_strip = (
        round(sum(field_cers_strip) / len(field_cers_strip), 4) if field_cers_strip else None
    )
    accented_ref = sum(1 for ch in ref_acc if fold_strip_accents(ch) != ch)
    accented_hyp = sum(1 for ch in hyp_acc if fold_strip_accents(ch) != ch)
    return {
        "cerKeepAccents": round(cer(hyp_acc, ref_acc), 4) if refs else None,
        "cerStripAccents": round(cer(hyp_stripped, ref_stripped), 4) if refs else None,
        "meanFieldCerKeepAccents": mean_field_acc,
        "meanFieldCerStripAccents": mean_field_strip,
        "accentStat": {
            "refAccentedChars": accented_ref,
            "hypAccentedChars": accented_hyp,
            "cerDeltaKeepMinusStrip": (
                round(
                    (cer(hyp_acc, ref_acc) - cer(hyp_stripped, ref_stripped)),
                    4,
                )
                if refs
                else None
            ),
        },
        "refCharCountKeepAccents": len(ref_acc),
        "hypCharCountKeepAccents": len(hyp_acc),
    }


def score_variant(
    *,
    image: str,
    kind: str,
    ocr_lines: list[str],
    field_checks: list[dict],
    class_checks: list[dict],
    found: dict | None,
    expected_label: dict | None,
    bottle: int | None = None,
) -> dict:
    fields = checks_to_fields(field_checks, expected_label, class_checks, found)
    required = [
        f
        for f, info in fields.items()
        if info["expected"]
        and info["status"] != "not-printed"
        and f != "producer"
        and not (
            expected_label
            and f in (expected_label.get("optional") or [])
        )
    ]
    # Prefer report's required flag when present
    req_from_checks = [c["field"] for c in field_checks if c.get("required")]
    if req_from_checks:
        required = req_from_checks
    optional_fields = [
        c["field"]
        for c in field_checks
        if c.get("optional") and c.get("expected")
    ]
    req_correct = sum(
        1
        for f in required
        if fields.get(f, {}).get("status") == "correct"
    )
    opt_found = sum(
        1
        for f in optional_fields
        if fields.get(f, {}).get("status") == "correct"
    )
    return {
        "image": image,
        "kind": kind,
        "group": image_group(image),
        "bottle": bottle,
        "rawOcrLines": ocr_lines or [],
        "fields": fields,
        "totals": {
            "requiredCorrect": req_correct,
            "requiredTotal": len(required),
            "optionalFound": opt_found,
            "optionalTotal": len(optional_fields),
        },
        "cer": cer_for_image(ocr_lines or [], expected_label),
    }


def combined_as_label(combined: dict, producer: str | None) -> dict:
    lab = dict(combined or {})
    if producer:
        lab["producer"] = producer
    return lab


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--report", required=True, type=Path)
    ap.add_argument("--expected", required=True, type=Path)
    ap.add_argument("--out-dir", required=True, type=Path)
    ap.add_argument("--source-run", default=None)
    args = ap.parse_args()

    report = json.loads(args.report.read_text(encoding="utf-8"))
    expected_root = json.loads(args.expected.read_text(encoding="utf-8"))

    images_out: list[dict] = []

    for img in report.get("images") or []:
        name = img["image"]
        kind = img.get("kind") or "image"
        baseline = img.get("baseline") or {}
        group_bottles = img.get("groupBottles") or []

        if group_bottles:
            # One score row per expected bottle in the group.
            for gb in group_bottles:
                bottle = gb.get("expectedBottle")
                bl = gb.get("baseline") or {}
                exp_label = None
                node = expected_root.get(name) or (expected_root.get("raw") or {}).get(name)
                if isinstance(node, dict) and "labels" in node:
                    for lab in node["labels"]:
                        if lab.get("bottle") == bottle:
                            exp_label = lab
                            break
                images_out.append(
                    score_variant(
                        image=f"{name}#bottle{bottle}",
                        kind=kind,
                        ocr_lines=bl.get("rawOcrLines") or [],
                        field_checks=bl.get("fieldChecks") or [],
                        class_checks=bl.get("classificationChecks") or [],
                        found=bl.get("found"),
                        expected_label=exp_label,
                        bottle=bottle,
                    )
                )
            continue

        exp_label = lookup_expected(expected_root, name)
        images_out.append(
            score_variant(
                image=name,
                kind=kind,
                ocr_lines=baseline.get("rawOcrLines") or [],
                field_checks=baseline.get("fieldChecks") or [],
                class_checks=baseline.get("classificationChecks") or [],
                found=baseline.get("found"),
                expected_label=exp_label,
            )
        )

    for seq in report.get("sequences") or []:
        name = seq["name"]
        seq_exp = (expected_root.get("sequence") or {}).get(name) or {}
        exp_label = combined_as_label(seq_exp.get("combined") or {}, seq_exp.get("producer"))
        images_out.append(
            score_variant(
                image=f"sequence:{name}",
                kind="sequence",
                ocr_lines=seq.get("rawOcrLines") or [],
                field_checks=seq.get("fieldChecks") or [],
                class_checks=seq.get("classificationChecks") or [],
                found=seq.get("found"),
                expected_label=exp_label,
            )
        )

    # Aggregate totals
    req_c = sum(i["totals"]["requiredCorrect"] for i in images_out)
    req_t = sum(i["totals"]["requiredTotal"] for i in images_out)
    opt_c = sum(i["totals"]["optionalFound"] for i in images_out)
    opt_t = sum(i["totals"]["optionalTotal"] for i in images_out)
    field_cers_all = [
        i["cer"]["meanFieldCerKeepAccents"]
        for i in images_out
        if i["cer"].get("meanFieldCerKeepAccents") is not None
    ]
    doc_cers_all = [
        i["cer"]["cerKeepAccents"]
        for i in images_out
        if i["cer"].get("cerKeepAccents") is not None
    ]

    by_group: dict[str, dict] = {}
    for g in ("bottle01-09", "louviere", "lestage", "raw", "sequence", "other"):
        rows = [i for i in images_out if i["group"] == g]
        if not rows:
            continue
        cers = [i["cer"]["cerKeepAccents"] for i in rows if i["cer"].get("cerKeepAccents") is not None]
        field_cers = [
            i["cer"]["meanFieldCerKeepAccents"]
            for i in rows
            if i["cer"].get("meanFieldCerKeepAccents") is not None
        ]
        by_group[g] = {
            "images": len(rows),
            "requiredCorrect": sum(i["totals"]["requiredCorrect"] for i in rows),
            "requiredTotal": sum(i["totals"]["requiredTotal"] for i in rows),
            "optionalFound": sum(i["totals"]["optionalFound"] for i in rows),
            "optionalTotal": sum(i["totals"]["optionalTotal"] for i in rows),
            "meanCerKeepAccents": round(sum(cers) / len(cers), 4) if cers else None,
            "meanFieldCerKeepAccents": (
                round(sum(field_cers) / len(field_cers), 4) if field_cers else None
            ),
        }

    payload = {
        "engine": "mlkit",
        "ocrEnginePrimary": report.get("ocrEnginePrimary"),
        "ocrEngineFallbackUsed": report.get("ocrEngineFallbackUsed"),
        "ocrFallbackReason": report.get("ocrFallbackReason"),
        "sourceReportGeneratedAtEpochMs": report.get("generatedAtEpochMs"),
        "sourceRun": args.source_run,
        "e2eSummary": report.get("summary"),
        "totals": {
            "requiredCorrect": req_c,
            "requiredTotal": req_t,
            "optionalFound": opt_c,
            "optionalTotal": opt_t,
            "images": len(images_out),
            "meanFieldCerKeepAccents": (
                round(sum(field_cers_all) / len(field_cers_all), 4) if field_cers_all else None
            ),
            "meanDocCerKeepAccents": (
                round(sum(doc_cers_all) / len(doc_cers_all), 4) if doc_cers_all else None
            ),
        },
        "totalsByGroup": by_group,
        "images": images_out,
    }

    out_dir = args.out_dir
    out_dir.mkdir(parents=True, exist_ok=True)
    json_path = out_dir / "mlkit-e2e-scores.json"
    md_path = out_dir / "mlkit-e2e-scores.md"
    json_path.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    md_path.write_text(render_markdown(payload), encoding="utf-8")
    print(f"Wrote {json_path}")
    print(f"Wrote {md_path}")
    return 0


def render_markdown(payload: dict) -> str:
    lines: list[str] = []
    lines.append("# ML Kit e2e OCR scores")
    lines.append("")
    lines.append(f"- Engine primary: `{payload.get('ocrEnginePrimary')}`")
    if payload.get("sourceRun"):
        lines.append(f"- Source run: `{payload['sourceRun']}`")
    t = payload["totals"]
    lines.append(
        f"- Required fields: **{t['requiredCorrect']}/{t['requiredTotal']}** correct"
    )
    lines.append(
        f"- Optional fields: **{t['optionalFound']}/{t['optionalTotal']}** found"
    )
    if t.get("meanFieldCerKeepAccents") is not None:
        lines.append(
            f"- Mean field CER (lowercase, accents kept): **{t['meanFieldCerKeepAccents']:.4f}**"
        )
    if t.get("meanDocCerKeepAccents") is not None:
        lines.append(
            f"- Mean document CER of raw OCR vs joined expected strings: **{t['meanDocCerKeepAccents']:.4f}**"
        )
    lines.append(
        "- Field status: `correct` / `wrong` / `missing` / `optional-missing` / `not-printed`"
    )
    lines.append(
        "- CER: raw ML Kit text vs expected field strings; lowercase; accents kept (strip-accent CER in JSON)"
    )
    lines.append("")
    lines.append("## Totals by group")
    lines.append("")
    lines.append(
        "| Group | Images | Required | Optional | Mean field CER (accents kept) | Mean doc CER |"
    )
    lines.append("|---|---:|---:|---:|---:|---:|")
    for g, info in (payload.get("totalsByGroup") or {}).items():
        fcer = info.get("meanFieldCerKeepAccents")
        cer = info.get("meanCerKeepAccents")
        fcer_s = "—" if fcer is None else f"{fcer:.4f}"
        cer_s = "—" if cer is None else f"{cer:.4f}"
        lines.append(
            f"| {g} | {info['images']} | "
            f"{info['requiredCorrect']}/{info['requiredTotal']} | "
            f"{info['optionalFound']}/{info['optionalTotal']} | {fcer_s} | {cer_s} |"
        )
    lines.append("")
    lines.append("## Per image")
    lines.append("")
    lines.append(
        "| Image | Group | OCR lines (raw) | domain | appellation | vintage | cuvee | grape | producer | req | field CER |"
    )
    lines.append("|---|---|---|---|---|---|---|---|---|---:|---:|")

    def cell(field_info: dict) -> str:
        exp = field_info.get("expected") or "—"
        got = field_info.get("classified")
        got_s = "—" if got in (None, "") else str(got)
        st = field_info.get("status")
        # Escape pipes
        exp_s = str(exp).replace("|", "\\|").replace("\n", " ")
        got_s = got_s.replace("|", "\\|").replace("\n", " ")
        return f"{st}<br>exp=`{exp_s}`<br>got=`{got_s}`"

    for img in payload["images"]:
        ocr_lines = img.get("rawOcrLines") or []
        ocr = " / ".join(
            (ln or "").replace("|", "\\|").replace("\n", " ")
            for ln in ocr_lines[:6]
        )
        if len(ocr_lines) > 6:
            ocr += f" … ({len(ocr_lines)} lines)"
        if not ocr:
            ocr = "—"
        fields = img["fields"]
        cells = [cell(fields[f]) for f in FIELDS]
        tot = img["totals"]
        cer = img["cer"].get("meanFieldCerKeepAccents")
        if cer is None:
            cer = img["cer"].get("cerKeepAccents")
        cer_s = "—" if cer is None else f"{cer:.4f}"
        lines.append(
            f"| `{img['image']}` | {img['group']} | {ocr} | "
            + " | ".join(cells)
            + f" | {tot['requiredCorrect']}/{tot['requiredTotal']} | {cer_s} |"
        )
    lines.append("")
    lines.append("## Raw ML Kit OCR lines")
    lines.append("")
    for img in payload["images"]:
        lines.append(f"### `{img['image']}`")
        lines.append("")
        ocr_lines = img.get("rawOcrLines") or []
        if not ocr_lines:
            lines.append("_no OCR lines_")
        else:
            lines.append("```")
            lines.extend(ocr_lines)
            lines.append("```")
        lines.append("")
    return "\n".join(lines) + "\n"


if __name__ == "__main__":
    raise SystemExit(main())
