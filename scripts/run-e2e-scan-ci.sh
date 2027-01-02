#!/usr/bin/env bash
# Single-process CI entrypoint for label-scan e2e.
# reactivecircus/android-emulator-runner runs each YAML `script:` line in a
# separate `sh -c`, so `set +e` never covers Gradle and the report pull never
# runs after a test failure. Keep the whole flow in one bash process.
set -uo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
cd "$root"

export GK_TOOLS="${GK_TOOLS:-${GITHUB_WORKSPACE:-$root}/geoking-tools}"

# Production androidMain stays on play-services-mlkit-text-recognition (unbundled).
# On API 30 google_apis emulators, ModuleInstall.API is unavailable, so the
# unbundled OCR model cannot download. This TEST job therefore builds with
# -Pvincent.e2e.bundledOcr=true (bundled Latin model).
echo "::notice::E2E uses bundled ML Kit OCR on emulator (ModuleInstall unavailable); production dependency unchanged"

set +e
./gradlew :composeApp:connectedDebugAndroidTest \
  -Pvincent.e2e.bundledOcr=true \
  -Pandroid.testInstrumentationRunnerArguments.class=fr.geoking.vincent.ai.e2e.LabelScanE2eTest \
  -Pandroid.testInstrumentationRunnerArguments.bundled_ocr=true \
  --no-daemon \
  --stacktrace
test_rc=$?
set -e

bash scripts/pull-e2e-scan-report.sh || true
mkdir -p artifacts/e2e-scan
extra="$(find composeApp/build/outputs/connected_android_test_additional_output -name 'e2e-scan-report.json' 2>/dev/null | head -1 || true)"
if [[ -n "$extra" ]]; then
  cp -f "$(dirname "$extra")"/e2e-scan-report.* artifacts/e2e-scan/ || true
  echo "Copied AGP additional test output from $(dirname "$extra")"
fi

if [[ -f artifacts/e2e-scan/e2e-scan-report.json ]]; then
  echo "e2e-scan-report.json present ($(wc -c < artifacts/e2e-scan/e2e-scan-report.json) bytes)"
  python3 scripts/mlkit-e2e-scores-from-report.py \
    --report artifacts/e2e-scan/e2e-scan-report.json \
    --expected composeApp/src/androidInstrumentedTest/assets/e2e-labels/expected.json \
    --out-dir artifacts/e2e-scan \
    || echo "WARNING: score generation failed" >&2
else
  echo "WARNING: e2e-scan-report.json missing after pull" >&2
fi

exit "$test_rc"
