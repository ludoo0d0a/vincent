#!/usr/bin/env bash
# Pull LabelScanE2eTest JSON/Markdown reports from the emulator / device.
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
out="${root}/artifacts/e2e-scan"
mkdir -p "$out"

pkg="fr.geoking.vincent"
ext_dir="/storage/emulated/0/Android/data/${pkg}/files"
# Instrumentation arg additionalTestOutputDir (device path used by the e2e test).
e2e_out_dir="${ext_dir}/e2e-out"
public_dir="/sdcard/Download/vincent-e2e"

pull_one() {
  local remote="$1"
  local local_name="$2"
  if adb shell "test -f '$remote'" >/dev/null 2>&1; then
    adb pull "$remote" "${out}/${local_name}" >/dev/null
    echo "Pulled ${local_name} from ${remote}"
    return 0
  fi
  return 1
}

ok=0
echo "pull-e2e-scan-report: starting"

# 1) World-readable mirror (when the test could write it).
for name in e2e-scan-report.json e2e-scan-report.md; do
  pull_one "${public_dir}/${name}" "$name" && ok=1 || true
done

# 2) additionalTestOutputDir / app external files (may be invisible on API 30+).
for dir in "$e2e_out_dir" "$ext_dir"; do
  for name in e2e-scan-report.json e2e-scan-report.md; do
    if [[ -f "${out}/${name}" ]]; then
      continue
    fi
    pull_one "${dir}/${name}" "$name" && ok=1 || true
  done
done

# 3) Debuggable internal filesDir via run-as (most reliable on CI emulators).
for name in e2e-scan-report.json e2e-scan-report.md; do
  if [[ -f "${out}/${name}" ]]; then
    continue
  fi
  if adb shell "run-as ${pkg} test -f files/${name}" >/dev/null 2>&1; then
    adb exec-out run-as "$pkg" cat "files/${name}" > "${out}/${name}"
    echo "Pulled ${name} via run-as files/${name}"
    ok=1
  fi
done

if [[ "$ok" -eq 0 ]]; then
  echo "Reports not found; listing candidates..."
  adb shell "ls -la '${public_dir}' 2>/dev/null || true" || true
  adb shell "ls -la '${ext_dir}' 2>/dev/null || true" || true
  adb shell "run-as ${pkg} ls -la files 2>/dev/null || true" || true
fi

if [[ "$ok" -eq 0 ]]; then
  echo "WARNING: could not pull e2e-scan reports from device" >&2
  exit 0
fi

echo "Reports in ${out}:"
ls -la "$out"
