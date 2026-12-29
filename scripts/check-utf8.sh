#!/usr/bin/env bash
# Fail when a tracked source / resource / JSON text file is not valid UTF-8
# or contains U+FFFD (replacement character).
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
cd "$root"

skip_ext_regex='\.(png|jpe?g|gif|webp|ico|jar|apk|aab|so|ttf|otf|woff2?|pdf|keystore|jks|bin|dex|zip)$'

failures=0
while IFS= read -r -d '' f; do
  if [[ "$f" =~ $skip_ext_regex ]]; then
    continue
  fi
  if [[ ! -s "$f" ]]; then
    continue
  fi
  if ! iconv -f UTF-8 -t UTF-8 "$f" >/dev/null 2>&1; then
    echo "INVALID UTF-8: $f"
    failures=$((failures + 1))
    continue
  fi
  if python3 -c "import sys; data=open(sys.argv[1],encoding='utf-8').read(); sys.exit(0 if '\ufffd' in data else 1)" "$f"; then
    echo "CONTAINS U+FFFD: $f"
    failures=$((failures + 1))
  fi
done < <(git ls-files -z)

if [[ "$failures" -gt 0 ]]; then
  echo "UTF-8 check failed ($failures file(s))."
  exit 1
fi
echo "UTF-8 check passed."
