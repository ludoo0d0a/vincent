# Vincent label-scan end-to-end fixtures

Source: the owner’s private wine-bottle photos and one screenshot. Expected values are based on the visually verified benchmark transcriptions and were rechecked against each crop.

Consent: label-only crops published with the owner’s consent, 2 Jan 2027.

## Processing

- Each image is a tight crop of the original label or labels, with a small margin.
- Natural curvature is preserved; nothing was flattened or upscaled.
- Everything outside the labels, including bottle glass that reflected or showed the surroundings, is replaced with neutral grey (RGB 128, 128, 128).
- JPEG quality 92, longest side at most 1600 px. EXIF and other source metadata were removed; orientation was applied before export.
- Every image was checked visually. The original photos are not included.
- These fixtures contain only one view per bottle; there are no real back or angled views.

## expected.json

Top-level keys are image filenames. Each single-label entry has domain, cuvee, appellation, grape and vintage. null means the field is not printed on the visible label. optional lists fields whose values may be detected but must not be required by a test. reliable lists the non-null fields a test can require.

Group images have a labels array ordered left to right. Each label refers to its individual file and has a box [x0, y0, x1, y1] in normalized coordinates (0 to 1).

## Files

| File | Source | Size | Reliable printed fields | Optional fields |
|---|---|---|---|---|
| bottle01-pecoulas-viognier.jpg | group photo A | 937 × 988 | domain, appellation, grape | — |
| bottle02-pecoulas-chardonnay.jpg | group photo A | 1002 × 1071 | domain, appellation, grape | — |
| bottle03-lablachere-trias-cevenol.jpg | group photo A | 805 × 850 | domain, appellation, grape | cuvee (Thin, low-contrast script) |
| bottle04-sieur-darques-chardo.jpg | group photo B | 829 × 903 | cuvee, appellation, grape | domain (Embossed, low-contrast lettering on the right half) |
| bottle05-la-javeline-touraine.jpg | group photo B | 579 × 770 | appellation, grape | cuvee (Blurred script over a printed drawing), vintage (Blurred; appears to read 2024) |
| bottle06-rebmann-pinot-gris.jpg | group photo B | 1089 × 1385 | domain, appellation, grape, vintage | — |
| bottle07-alma-cersius-eclatant.jpg | single-bottle photo C | 682 × 767 | domain, cuvee, appellation, grape, vintage | — |
| bottle08-ravasqueira-reserva.jpg | single-bottle photo D | 1028 × 1600 | domain, appellation, vintage | cuvee (Lower-contrast lettering) |
| bottle09-chateau-la-louviere.jpg | La Louvière screenshot | 809 × 1337 | domain, appellation, vintage | — |
| group01-pecoulas-lablachere.jpg | group photo A | 1600 × 588 | 1: domain, appellation, grape; 2: domain, appellation, grape; 3: appellation, grape | 3: domain, cuvee |
| group02-sieur-darques-javeline-rebmann.jpg | group photo B | 1600 × 866 | 4: cuvee, appellation, grape; 5: appellation, grape; 6: domain, appellation, grape, vintage | 4: domain; 5: cuvee, vintage |

## Notes

- bottle01-pecoulas-viognier.jpg: Upper-right corner is masked where a separate bottle sticker overlapped the label; no printed field is affected.
- bottle02-pecoulas-chardonnay.jpg: Domain is printed without an accent: PECOULAS. Lower transparent band contains secondary bottling text only.
- bottle05-la-javeline-touraine.jpg: No domain is printed. La Javeline is recorded as the cuvée to match the reference data. The lower band contains the Touraine appellation.
- bottle06-rebmann-pinot-gris.jpg: Appellation is printed as VIN D’ALSACE.
- bottle07-alma-cersius-eclatant.jpg: A small handwritten mark in the upper-right corner was removed; no printed field is affected.
- bottle08-ravasqueira-reserva.jpg: The top of the label is cut off by the original photo. 1943 is the estate founding year, not the vintage.
- bottle09-chateau-la-louviere.jpg: Extracted from a screenshot whose label area had no app overlay.

Two other La Louvière screenshots were skipped because app overlays covered the label.

Use this folder’s JPEG files only. Do not commit source photos.

## known-failures.json

Allow-list of **required** field checks that currently fail with real ML Kit readings.
Format: `{ "image.jpg": ["field", "bottle:field"] }`. Soft-fails keep CI green; the e2e
report still shows expected vs found. Do not weaken `expected.json` to hide failures.
