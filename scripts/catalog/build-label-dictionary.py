# -*- coding: utf-8 -*-
#!/usr/bin/env python3
"""Build the compact offline wine-label OCR dictionary bundled in the app.

Sources (public, check licences before regenerating):
  - INAO SIQO referential (data.gouv.fr) - Licence Ouverte 2.0
    https://www.data.gouv.fr/datasets/referentiel-des-produits-sous-signe-officiel-didentification-de-la-qualite-et-de-lorigine-siqo/
  - Complementary French IGP / denominations not always listed as AOC rows
    (e.g. Coteaux de l'Ardèche) - curated from INAO / public notices
  - EU wine geographical indications (eAmbrosia public register) when reachable -
    European Commission open data; filter wine GIs only
  - Grape varieties - curated popular list with aliases (aligned with VIVC naming;
    VIVC itself is not redistributed here)

Output:
  composeApp/src/commonMain/composeResources/files/wine-label-dictionary.json

Keep the file compact (names + region + aliases only). The app loads it off the
main thread via WineLabelDictionary.

Usage:
  python scripts/catalog/build-label-dictionary.py
  python scripts/catalog/build-label-dictionary.py --skip-download   # use curated only
"""
from __future__ import annotations

import argparse
import csv
import io
import json
import re
import sys
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT = (
    ROOT
    / "composeApp"
    / "src"
    / "commonMain"
    / "composeResources"
    / "files"
    / "wine-label-dictionary.json"
)

SIQO_DATASET = (
    "https://www.data.gouv.fr/api/1/datasets/"
    "referentiel-des-produits-sous-signe-officiel-didentification-de-la-qualite-et-de-lorigine-siqo/"
)

WINE_KEYWORDS = re.compile(
    r"\b(vin|wine|vitic|champagne|cr[eé]mant|mousseux|liquoreux|mut[eé])\b",
    re.I,
)

# Macro-region hints for common FR appellations (used when SIQO has no region).
REGION_HINTS = {
    "bordeaux": "Bordeaux",
    "médoc": "Bordeaux",
    "medoc": "Bordeaux",
    "saint-émilion": "Bordeaux",
    "saint-emilion": "Bordeaux",
    "pomerol": "Bordeaux",
    "graves": "Bordeaux",
    "sauternes": "Bordeaux",
    "pauillac": "Bordeaux",
    "margaux": "Bordeaux",
    "saint-julien": "Bordeaux",
    "pessac": "Bordeaux",
    "bourgogne": "Bourgogne",
    "chablis": "Bourgogne",
    "beaune": "Bourgogne",
    "meursault": "Bourgogne",
    "puligny": "Bourgogne",
    "chassagne": "Bourgogne",
    "gevrey": "Bourgogne",
    "vosne": "Bourgogne",
    "nuits": "Bourgogne",
    "mâcon": "Bourgogne",
    "macon": "Bourgogne",
    "beaujolais": "Bourgogne",
    "pouilly-fuissé": "Bourgogne",
    "côte-rôtie": "Rhône",
    "cote-rotie": "Rhône",
    "hermitage": "Rhône",
    "crozes": "Rhône",
    "châteauneuf": "Rhône",
    "chateauneuf": "Rhône",
    "gigondas": "Rhône",
    "vacqueyras": "Rhône",
    "côtes du rhône": "Rhône",
    "cotes du rhone": "Rhône",
    "condrieu": "Rhône",
    "ardèche": "Rhône",
    "ardeche": "Rhône",
    "provence": "Provence",
    "bandol": "Provence",
    "cassis": "Provence",
    "côtes de provence": "Provence",
    "loire": "Loire",
    "sancerre": "Loire",
    "pouilly-fumé": "Loire",
    "vouvray": "Loire",
    "muscadet": "Loire",
    "chinon": "Loire",
    "saumur": "Loire",
    "anjou": "Loire",
    "champagne": "Champagne",
    "alsace": "Alsace",
    "languedoc": "Languedoc",
    "roussillon": "Roussillon",
    "minervois": "Languedoc",
    "corbières": "Languedoc",
    "fitou": "Languedoc",
    "rioja": "Rioja",
    "chianti": "Toscana",
    "barolo": "Piemonte",
    "barbaresco": "Piemonte",
    "ribera del duero": "Castilla y León",
    "priorat": "Catalunya",
    "douro": "Douro",
    "porto": "Douro",
    "vinho verde": "Vinho Verde",
    "mosel": "Mosel",
    "rheingau": "Rheingau",
    "napa": "Napa Valley",
    "sonoma": "Sonoma",
}

# Complementary denominations / IGP often printed on labels but easy to miss in SIQO wine filter.
COMPLEMENTARY = [
    {"n": "Coteaux de l'Ardèche", "r": "Rhône", "als": ["Coteaux de l'Ardeche", "IGP Ardèche", "IGP Ardeche"]},
    {"n": "Pays d'Oc", "r": "Languedoc", "als": ["Pays d Oc", "IGP Pays d'Oc"]},
    {"n": "Vin de France", "r": "", "als": ["VDF"]},
    {"n": "Vin de Pays", "r": "", "als": ["VDP"]},
    {"n": "Comté Tolosan", "r": "Sud-Ouest", "als": ["Comte Tolosan"]},
    {"n": "Côtes de Gascogne", "r": "Sud-Ouest", "als": ["Cotes de Gascogne"]},
    {"n": "Côtes du Tarn", "r": "Sud-Ouest", "als": ["Cotes du Tarn"]},
    {"n": "Val de Loire", "r": "Loire", "als": ["IGP Val de Loire"]},
    {"n": "Méditerranée", "r": "Provence", "als": ["Mediterranee", "IGP Méditerranée"]},
    {"n": "Atlantique", "r": "Bordeaux", "als": ["IGP Atlantique"]},
    {"n": "Collines Rhodaniennes", "r": "Rhône", "als": []},
    {"n": "Drôme", "r": "Rhône", "als": ["Drome", "IGP Drôme"]},
    {"n": "Gard", "r": "Languedoc", "als": ["IGP Gard"]},
    {"n": "Aude", "r": "Languedoc", "als": ["IGP Aude"]},
    {"n": "Hérault", "r": "Languedoc", "als": ["Herault", "IGP Hérault"]},
    {"n": "Var", "r": "Provence", "als": ["IGP Var"]},
    {"n": "Alpes-de-Haute-Provence", "r": "Provence", "als": []},
    {"n": "Bouches-du-Rhône", "r": "Provence", "als": ["Bouches-du-Rhone"]},
    {"n": "Sable de Camargue", "r": "Languedoc", "als": ["Sables de Camargue"]},
    {"n": "Coteaux Varois en Provence", "r": "Provence", "als": ["Coteaux Varois"]},
    {"n": "Coteaux d'Aix-en-Provence", "r": "Provence", "als": ["Coteaux d Aix"]},
]

# Major EU / foreign GIs commonly seen on labels (fallback when eAmbrosia is unreachable).
EU_FALLBACK = [
    {"n": "Rioja", "r": "Rioja", "als": ["DOCa Rioja", "DOC Rioja"]},
    {"n": "Ribera del Duero", "r": "Castilla y León", "als": ["Ribera del Duero DO"]},
    {"n": "Priorat", "r": "Catalunya", "als": ["Priorato"]},
    {"n": "Rías Baixas", "r": "Galicia", "als": ["Rias Baixas"]},
    {"n": "Chianti", "r": "Toscana", "als": ["Chianti Classico"]},
    {"n": "Barolo", "r": "Piemonte", "als": []},
    {"n": "Barbaresco", "r": "Piemonte", "als": []},
    {"n": "Brunello di Montalcino", "r": "Toscana", "als": ["Brunello"]},
    {"n": "Prosecco", "r": "Veneto", "als": []},
    {"n": "Soave", "r": "Veneto", "als": []},
    {"n": "Valpolicella", "r": "Veneto", "als": []},
    {"n": "Amarone della Valpolicella", "r": "Veneto", "als": ["Amarone"]},
    {"n": "Douro", "r": "Douro", "als": ["DOC Douro"]},
    {"n": "Porto", "r": "Douro", "als": ["Port", "Vinho do Porto"]},
    {"n": "Vinho Verde", "r": "Vinho Verde", "als": []},
    {"n": "Dão", "r": "Dão", "als": ["Dao"]},
    {"n": "Alentejo", "r": "Alentejo", "als": []},
    {"n": "Mosel", "r": "Mosel", "als": ["Moselle"]},
    {"n": "Rheingau", "r": "Rheingau", "als": []},
    {"n": "Pfalz", "r": "Pfalz", "als": []},
    {"n": "Cava", "r": "Catalunya", "als": []},
    {"n": "Rueda", "r": "Castilla y León", "als": []},
    {"n": "Toro", "r": "Castilla y León", "als": []},
    {"n": "Jumilla", "r": "Murcia", "als": []},
    {"n": "Champagne", "r": "Champagne", "als": []},
    {"n": "Côtes du Rhône", "r": "Rhône", "als": ["Cotes du Rhone"]},
    {"n": "Bordeaux", "r": "Bordeaux", "als": []},
    {"n": "Bourgogne", "r": "Bourgogne", "als": ["Burgundy"]},
    {"n": "Alsace", "r": "Alsace", "als": []},
    {"n": "Sancerre", "r": "Loire", "als": []},
    {"n": "Chablis", "r": "Bourgogne", "als": []},
    {"n": "Châteauneuf-du-Pape", "r": "Rhône", "als": ["Chateauneuf-du-Pape"]},
]

GRAPES = [
    {"n": "Cabernet Sauvignon", "als": ["Cab. Sauvignon", "Cabernet-Sauvignon"]},
    {"n": "Cabernet Franc", "als": ["Cab. Franc", "Cabernet-Franc"]},
    {"n": "Merlot", "als": []},
    {"n": "Pinot Noir", "als": ["Pinot noir", "Spätburgunder", "Spatburgunder"]},
    {"n": "Pinot Gris", "als": ["Pinot Grigio", "Grauburgunder"]},
    {"n": "Pinot Blanc", "als": ["Pinot Bianco", "Weissburgunder"]},
    {"n": "Chardonnay", "als": []},
    {"n": "Sauvignon Blanc", "als": ["Sauvignon", "Blanc Fumé", "Blanc Fume"]},
    {"n": "Syrah", "als": ["Shiraz"]},
    {"n": "Grenache", "als": ["Grenache Noir", "Garnacha"]},
    {"n": "Grenache Blanc", "als": ["Garnacha Blanca"]},
    {"n": "Mourvèdre", "als": ["Mourvedre", "Monastrell"]},
    {"n": "Tempranillo", "als": ["Tinta Roriz", "Aragonez"]},
    {"n": "Sangiovese", "als": []},
    {"n": "Nebbiolo", "als": []},
    {"n": "Riesling", "als": []},
    {"n": "Gewürztraminer", "als": ["Gewurztraminer"]},
    {"n": "Viognier", "als": []},
    {"n": "Chenin Blanc", "als": ["Chenin"]},
    {"n": "Sémillon", "als": ["Semillon"]},
    {"n": "Malbec", "als": ["Côt", "Cot"]},
    {"n": "Petit Verdot", "als": []},
    {"n": "Gamay", "als": ["Gamay Noir"]},
    {"n": "Zinfandel", "als": ["Primitivo"]},
    {"n": "Carignan", "als": ["Carignane", "Mazuelo", "Cariñena"]},
    {"n": "Cinsault", "als": ["Cinsaut"]},
    {"n": "Ugni Blanc", "als": ["Trebbiano"]},
    {"n": "Muscat", "als": ["Moscato", "Muscat Blanc", "Muscat Blanc à Petits Grains"]},
    {"n": "Vermentino", "als": ["Rolle"]},
    {"n": "Aligoté", "als": ["Aligote"]},
    {"n": "Alicante", "als": ["Alicante Bouschet", "Alicante Henri Bouschet"]},
    {"n": "Clairette", "als": []},
    {"n": "Roussanne", "als": []},
    {"n": "Marsanne", "als": []},
    {"n": "Picpoul", "als": ["Piquepoul", "Picpoul de Pinet"]},
    {"n": "Tannat", "als": []},
    {"n": "Melon de Bourgogne", "als": ["Melon", "Muscadet"]},
    {"n": "Grolleau", "als": []},
    {"n": "Pineau d'Aunis", "als": ["Pineau d Aunis"]},
    {"n": "Poulsard", "als": []},
    {"n": "Trousseau", "als": []},
    {"n": "Savagnin", "als": []},
    {"n": "Macabeo", "als": ["Macabeu", "Viura"]},
    {"n": "Xarel·lo", "als": ["Xarello", "Xarel-lo"]},
    {"n": "Parellada", "als": []},
    {"n": "Touriga Nacional", "als": []},
    {"n": "Touriga Franca", "als": ["Touriga Francesa"]},
    {"n": "Albariño", "als": ["Albarino", "Alvarinho"]},
    {"n": "Godello", "als": []},
    {"n": "Mencía", "als": ["Mencia"]},
    {"n": "Nero d'Avola", "als": ["Nero d Avola"]},
    {"n": "Montepulciano", "als": []},
    {"n": "Barbera", "als": []},
    {"n": "Dolcetto", "als": []},
    {"n": "Corvina", "als": []},
    {"n": "Garganega", "als": []},
    {"n": "Grüner Veltliner", "als": ["Gruner Veltliner"]},
    {"n": "Blaufränkisch", "als": ["Blaufrankisch", "Lemberger"]},
    {"n": "Furmint", "als": []},
]


def fold(s: str) -> str:
    import unicodedata

    s = s.replace("œ", "oe").replace("Œ", "oe").replace("æ", "ae").replace("Æ", "ae")
    nfkd = unicodedata.normalize("NFKD", s)
    return "".join(c for c in nfkd if not unicodedata.combining(c)).lower()


def region_for(name: str) -> str:
    f = fold(name)
    best = ""
    best_len = 0
    for key, region in REGION_HINTS.items():
        if key in f and len(key) > best_len:
            best = region
            best_len = len(key)
    return best


def find_siqo_csv_url() -> str | None:
    try:
        with urllib.request.urlopen(SIQO_DATASET, timeout=60) as resp:
            data = json.loads(resp.read().decode())
        for res in data.get("resources", []):
            title = (res.get("title") or "").lower()
            fmt = (res.get("format") or "").lower()
            if "csv" in fmt or title.endswith(".csv") or "csv" in title:
                return res.get("url")
    except Exception as e:
        print(f"Could not resolve SIQO CSV: {e}", file=sys.stderr)
    return None


def parse_siqo(text: str) -> list[dict]:
    # Detect delimiter
    sample = text[:4096]
    delim = ";" if sample.count(";") > sample.count(",") else ","
    reader = csv.DictReader(io.StringIO(text), delimiter=delim)
    out: list[dict] = []
    seen: set[str] = set()
    for row in reader:
        joined = " ".join(str(v) for v in row.values() if v)
        if not WINE_KEYWORDS.search(joined):
            continue
        name = (
            row.get("nom_officiel")
            or row.get("Nom officiel")
            or row.get("appellation")
            or row.get("libelle")
            or row.get("nom")
            or row.get("Nom")
            or ""
        ).strip()
        if not name or len(name) < 3:
            continue
        key = fold(name)
        if key in seen:
            continue
        seen.add(key)
        sign = (row.get("signe") or row.get("Signe") or row.get("type") or "").strip()
        als: list[str] = []
        if sign and sign.upper() in {"AOC", "AOP", "IGP", "AOVDQS"}:
            als.append(f"{sign} {name}")
        out.append({"n": name, "r": region_for(name), "als": als})
    return out


def try_eambrosia() -> list[dict]:
    """Best-effort fetch of EU wine GIs; returns [] if unreachable."""
    # Public eAmbrosia search is HTML/JS heavy; optional CSV mirrors may move.
    # Keep curated EU_FALLBACK as the stable set; attempt a known open-data dump if present.
    urls = [
        # Placeholder / optional mirrors - failures are ignored.
        "https://ec.europa.eu/info/food-farming-fisheries/food-safety-and-quality/certification/quality-labels/geographical-indications-register/",
    ]
    for url in urls:
        try:
            with urllib.request.urlopen(url, timeout=20) as resp:
                resp.read(256)
            # Page reachable but not machine-parsed here; rely on EU_FALLBACK.
        except Exception:
            pass
    return []


def merge_apps(rows: list[dict]) -> list[dict]:
    by_key: dict[str, dict] = {}
    for row in rows:
        name = row["n"].strip()
        if not name:
            continue
        key = fold(name)
        cur = by_key.get(key)
        if cur is None:
            by_key[key] = {
                "n": name,
                "r": row.get("r") or "",
                "als": list(dict.fromkeys(a for a in row.get("als", []) if a and fold(a) != key)),
            }
        else:
            if not cur["r"] and row.get("r"):
                cur["r"] = row["r"]
            for a in row.get("als", []):
                if a and fold(a) != key and a not in cur["als"]:
                    cur["als"].append(a)
    # Prefer longer official names; stable sort by name
    return sorted(by_key.values(), key=lambda x: fold(x["n"]))


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--skip-download", action="store_true")
    ap.add_argument("--out", type=Path, default=OUT)
    args = ap.parse_args()

    apps: list[dict] = []
    apps.extend(COMPLEMENTARY)
    apps.extend(EU_FALLBACK)

    if not args.skip_download:
        url = find_siqo_csv_url()
        if url:
            print(f"Downloading SIQO: {url}")
            try:
                with urllib.request.urlopen(url, timeout=120) as resp:
                    raw = resp.read()
                # Try utf-8 then latin-1
                try:
                    text = raw.decode("utf-8-sig")
                except UnicodeDecodeError:
                    text = raw.decode("latin-1")
                siqo = parse_siqo(text)
                print(f"  SIQO wine rows: {len(siqo)}")
                apps.extend(siqo)
            except Exception as e:
                print(f"SIQO download failed: {e}", file=sys.stderr)
        else:
            print("No SIQO CSV URL - using curated sets only", file=sys.stderr)
        apps.extend(try_eambrosia())

    merged = merge_apps(apps)
    grapes = []
    seen_g: set[str] = set()
    for g in GRAPES:
        key = fold(g["n"])
        if key in seen_g:
            continue
        seen_g.add(key)
        grapes.append(
            {
                "n": g["n"],
                "als": [a for a in g.get("als", []) if a and fold(a) != key],
            }
        )

    payload = {
        "version": 1,
        "sources": [
            {
                "name": "INAO SIQO",
                "url": SIQO_DATASET,
                "licence": "Licence Ouverte 2.0",
            },
            {
                "name": "eAmbrosia / EU wine GIs (curated fallback)",
                "url": "https://ec.europa.eu/info/food-farming-fisheries/food-safety-and-quality/certification/quality-labels/geographical-indications-register/",
                "licence": "European Commission open data / public register",
            },
            {
                "name": "Complementary FR IGP / denominations",
                "url": "https://www.inao.gouv.fr/",
                "licence": "Public notices / Licence Ouverte where applicable",
            },
            {
                "name": "Grape aliases (curated; VIVC-aligned names, not a VIVC dump)",
                "url": "https://www.vivc.de/",
                "licence": "Curated list for OCR matching only",
            },
        ],
        "appellations": merged,
        "grapes": grapes,
    }

    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(payload, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    size = args.out.stat().st_size
    print(f"Wrote {args.out} ({size} bytes, {len(merged)} appellations, {len(grapes)} grapes)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
