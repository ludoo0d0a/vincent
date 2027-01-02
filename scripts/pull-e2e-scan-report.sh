#!/usr/bin/env bash
# Pull LabelScanE2eTest JSON/Markdown reports from the emulator / device.
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
out="${root}/artifacts/e2e-scan"
mkdir -p "$out"

pkg="fr.geoking.vincent"
ext_dir="/storage/emulated/0/Android/data/${pkg}/files"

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
pull_one "${ext_dir}/e2e-scan-report.json" "e2e-scan-report.json" && ok=1 || true
pull_one "${ext_dir}/e2e-scan-report.md" "e2e-scan-report.md" && ok=1 || true

if [[ "$ok" -eq 0 ]]; then
  echo "Reports not found under ${ext_dir}; listing Android/data..."
  adb shell "ls -la /storage/emulated/0/Android/data/${pkg}/files 2>/dev/null || true" || true
  # Fallback: run-as (debuggable builds).
  for name in e2e-scan-report.json e2e-scan-report.md; do
    if adb shell "run-as ${pkg} test -f files/${name}" >/dev/null 2>&1; then
      adb exec-out run-as "$pkg" cat "files/${name}" > "${out}/${name}"
      echo "Pulled ${name} via run-as"
      ok=1
    fi
  done
fi

if [[ "$ok" -eq 0 ]]; then
  echo "WARNING: could not pull e2e-scan reports from device" >&2
  exit 0
fi

echo "Reports in ${out}:"
ls -la "$out"
