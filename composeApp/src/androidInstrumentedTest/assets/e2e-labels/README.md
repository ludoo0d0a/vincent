# Vincent label-scan end-to-end fixtures

Source: the owner’s private wine-bottle photos and one screenshot. Expected values are based on the visually verified benchmark transcriptions and were rechecked against each crop.

Consent: label-only crops published with the owner’s consent, 2 Jan 2027.

The owner also consented on 2 Jan 2027 to publishing the full, unmasked and uncropped photos in raw/ in the public repository.

## Processing

Masked crops in the top-level folder:

- Each image is a tight crop of the original label or labels, with a small margin.
- Natural curvature is preserved; nothing was flattened or upscaled.
- Everything outside the labels, including bottle glass that reflected or showed the surroundings, is replaced with neutral grey (RGB 128, 128, 128).
- JPEG quality 92, longest side at most 1600 px. EXIF and other source metadata were removed; orientation was applied before export.
- Every image was checked visually. Full photos with metadata removed are available separately in raw/.
- The original bottle01–bottle09 and group fixtures contain one view per bottle. The louviere-v and lestage-v fixtures add front, side, back and angled views.

## expected.json

Top-level keys are image filenames, except for the sequence entry, which groups rotation views, and the raw entry, which contains expectations for the full photos. Each single-label entry has domain, cuvee, appellation, grape and vintage. null means the field is not printed on the visible label. optional lists fields whose values may be detected but must not be required by a test. reliable lists the non-null fields a test can require.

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
| louviere-v01-front-left30.jpg | rotation photo 0a664aa7 | 665 × 1600 | — | domain, appellation, vintage |
| louviere-v02-front.jpg | rotation photo 0a408724 | 1033 × 1600 | domain, appellation, vintage | — |
| louviere-v03-front-right30.jpg | rotation photo 38484ec8 | 862 × 1600 | vintage | domain, appellation |
| louviere-v04-side.jpg | rotation photo 95c5fdf2 | 1099 × 1600 | — | domain, appellation |
| louviere-v05-back-left.jpg | rotation photo 251c69c7 | 730 × 1354 | domain, vintage | appellation |
| louviere-v06-back.jpg | rotation photo f2337c45 | 1012 × 1368 | domain, appellation, vintage | — |
| louviere-v07-back-right.jpg | rotation photo eecbd90b | 452 × 1340 | — | domain, appellation |
| louviere-v08-front-right30.jpg | rotation photo 3b20d4fc | 624 × 1600 | vintage | domain, appellation |
| louviere-v09-front-left30.jpg | rotation photo 3566ced4 | 723 × 1600 | — | domain, appellation, vintage |
| louviere-v10-front.jpg | rotation photo 251b0eb6 | 966 × 1600 | domain, appellation, vintage | — |
| lestage-v01-far-front.jpg | rotation photo 3192811e | 705 × 1080 | appellation, vintage | domain |
| lestage-v02-far-front-right60.jpg | rotation photo 4c999adf | 275 × 1030 | — | domain, appellation |
| lestage-v03-far-back-left.jpg | rotation photo 5f52f003 | 326 × 718 | — | domain, appellation |
| lestage-v04-far-back.jpg | rotation photo 690d80ee | 618 × 750 | domain, appellation | — |
| lestage-v05-far-back-right60.jpg | rotation photo 0dc1b0a9 | 202 × 722 | — | domain, appellation |
| lestage-v06-far-front-left30.jpg | rotation photo 7e37a315 | 520 × 1060 | vintage | domain, appellation |
| lestage-v07-close-front.jpg | rotation photo 8ebafb8f | 1126 × 1600 | domain, appellation, vintage | — |
| lestage-v08-close-side.jpg | rotation photo a9780891 | 346 × 1600 | — | domain, appellation |
| lestage-v09-close-back-left.jpg | rotation photo e514652c | 946 × 1544 | — | domain, appellation |
| lestage-v10-close-back.jpg | rotation photo df2814ce | 1152 × 1587 | domain | appellation |
| lestage-v11-close-back-right.jpg | rotation photo 1e3e85be | 805 × 1600 | — | domain, appellation |
| lestage-v12-close-front-left30.jpg | rotation photo a38e8a93 | 715 × 1600 | — | domain, appellation, vintage |
| lestage-v13-close-front.jpg | rotation photo cdb2dba9 | 1142 × 1600 | domain, appellation, vintage | — |
| lestage-v14-far-front.jpg | rotation photo 4d15ea5e | 746 × 1066 | domain, appellation, vintage | — |
| lestage-v15-top-down-capsule.jpg | rotation photo 41cc1867 | 681 × 1139 | — (negative: no label fields expected) | — |

## Rotation series: Château La Louvière and Château Lestage

- La Louvière: domain Château La Louvière, appellation Pessac-Léognan, vintage 2024, cuvée null, grape null. The back label also prints 750 ml and 13% vol.
- Lestage: domain Château Lestage, appellation Montagne-Saint-Émilion, vintage 2020, cuvée null, grape null. “Arthur Yung Vigneron” is recorded separately as producer and must not be extracted as the domain. The back label prints “Appellation Montagne-Saint-Émilion Contrôlée”, 14% vol and 750 ml; it does not print the vintage.
- Fields partially cut off by the viewing angle, and all visible fields in side views, are optional. Fields not visible at all are null.
- Filename convention: left views retain the beginning (left part) of the label, while its right part turns away; right views retain the end (right part) of the label, while its left part turns away. Angles are approximate.
- Handwriting on the right edge of the La Louvière front label was covered with a flat patch of the label paper colour in louviere-v02, v03, v04, v08 and v10. QR codes and barcodes were retained.
- All glass, reflections of the surroundings, hands and capsules were masked in the label images. louviere-v04-side retains both visible label edges; other views with a narrow separate fragment of the adjacent label retain only the main label.
- lestage-v15-top-down-capsule.jpg is a negative fixture showing only the capsule, with everything else grey. No label fields are expected.
- Consumers that iterate over every key in expected.json must skip the sequence and raw keys, or read them separately.

| Sequence | Images in rotation order |
|---|---|
| louviere | louviere-v01-front-left30, louviere-v02-front, louviere-v03-front-right30, louviere-v04-side, louviere-v05-back-left, louviere-v06-back, louviere-v07-back-right |
| lestage-far | lestage-v01-far-front, lestage-v02-far-front-right60, lestage-v03-far-back-left, lestage-v04-far-back, lestage-v05-far-back-right60, lestage-v06-far-front-left30 |
| lestage-close | lestage-v07-close-front, lestage-v08-close-side, lestage-v09-close-back-left, lestage-v10-close-back, lestage-v11-close-back-right, lestage-v12-close-front-left30, lestage-v13-close-front |

Each main sequence covers both the front and back labels. louviere-v08 to v10 and lestage-v14 are additional views listed under additionalImages.

## Raw full photos

The owner consented to publishing these raw photos in the public repository. They are full scenes: nothing was masked or cropped, so the surroundings, reflections, hands and handwriting remain visible.
EXIF orientation was applied, all source metadata (EXIF, GPS, XMP, ICC profiles and comments) was removed, and the images were resized so that the longest side is at most 1600 px without upscaling. They are saved as JPEG quality 88.

Each unique source photo is stored once. The raw section of expected.json maps each raw file to the expected fields of its corresponding crop. The crops array lists every crop derived from that photo. An exception is raw/lestage-v15-top-down-capsule.jpg: its capsule crop is negative, but the full photo shows LESTAGE on the capsule and part of the label, so the domain is optional there. Both group photos therefore appear only once each.
For full-scene photos with small labels (group photos, La Louvière whole-bottle views and distant Lestage views), all fields are optional except the domain on clear front views. Group label boxes are normalized to the full raw photo.

| Raw file | Corresponding crops | Size | Reliable printed fields | Optional fields |
|---|---|---|---|---|
| raw/group01-pecoulas-lablachere.jpg | group01-pecoulas-lablachere.jpg, bottle01-pecoulas-viognier.jpg, bottle02-pecoulas-chardonnay.jpg, bottle03-lablachere-trias-cevenol.jpg | 1200 × 1600 | 1: domain; 2: domain; 3: — | 1: appellation, grape; 2: appellation, grape; 3: domain, cuvee, appellation, grape |
| raw/group02-sieur-darques-javeline-rebmann.jpg | group02-sieur-darques-javeline-rebmann.jpg, bottle04-sieur-darques-chardo.jpg, bottle05-la-javeline-touraine.jpg, bottle06-rebmann-pinot-gris.jpg | 1200 × 1600 | 4: —; 5: —; 6: domain | 4: domain, cuvee, appellation, grape; 5: cuvee, appellation, grape, vintage; 6: appellation, grape, vintage |
| raw/bottle07-alma-cersius-eclatant.jpg | bottle07-alma-cersius-eclatant.jpg | 1079 × 1237 | domain, cuvee, appellation, grape, vintage | — |
| raw/bottle08-ravasqueira-reserva.jpg | bottle08-ravasqueira-reserva.jpg | 1200 × 1600 | domain, appellation, vintage | cuvee |
| raw/bottle09-chateau-la-louviere.jpg | bottle09-chateau-la-louviere.jpg | 727 × 1600 | domain, appellation, vintage | — |
| raw/louviere-v01-front-left30.jpg | louviere-v01-front-left30.jpg | 1200 × 1600 | — | domain, appellation, vintage |
| raw/louviere-v02-front.jpg | louviere-v02-front.jpg | 1200 × 1600 | domain | appellation, vintage |
| raw/louviere-v03-front-right30.jpg | louviere-v03-front-right30.jpg | 1200 × 1600 | — | domain, appellation, vintage |
| raw/louviere-v04-side.jpg | louviere-v04-side.jpg | 1200 × 1600 | — | domain, appellation |
| raw/louviere-v05-back-left.jpg | louviere-v05-back-left.jpg | 1200 × 1600 | — | domain, appellation, vintage |
| raw/louviere-v06-back.jpg | louviere-v06-back.jpg | 1200 × 1600 | — | domain, appellation, vintage |
| raw/louviere-v07-back-right.jpg | louviere-v07-back-right.jpg | 1200 × 1600 | — | domain, appellation |
| raw/louviere-v08-front-right30.jpg | louviere-v08-front-right30.jpg | 1200 × 1600 | — | domain, appellation, vintage |
| raw/louviere-v09-front-left30.jpg | louviere-v09-front-left30.jpg | 1200 × 1600 | — | domain, appellation, vintage |
| raw/louviere-v10-front.jpg | louviere-v10-front.jpg | 1200 × 1600 | domain | appellation, vintage |
| raw/lestage-v01-far-front.jpg | lestage-v01-far-front.jpg | 1200 × 1600 | domain | appellation, vintage |
| raw/lestage-v02-far-front-right60.jpg | lestage-v02-far-front-right60.jpg | 1200 × 1600 | — | domain, appellation |
| raw/lestage-v03-far-back-left.jpg | lestage-v03-far-back-left.jpg | 1200 × 1600 | — | domain, appellation |
| raw/lestage-v04-far-back.jpg | lestage-v04-far-back.jpg | 1200 × 1600 | — | domain, appellation |
| raw/lestage-v05-far-back-right60.jpg | lestage-v05-far-back-right60.jpg | 1200 × 1600 | — | domain, appellation |
| raw/lestage-v06-far-front-left30.jpg | lestage-v06-far-front-left30.jpg | 1200 × 1600 | — | domain, appellation, vintage |
| raw/lestage-v07-close-front.jpg | lestage-v07-close-front.jpg | 1200 × 1600 | domain, appellation, vintage | — |
| raw/lestage-v08-close-side.jpg | lestage-v08-close-side.jpg | 1200 × 1600 | — | domain, appellation |
| raw/lestage-v09-close-back-left.jpg | lestage-v09-close-back-left.jpg | 1200 × 1600 | — | domain, appellation |
| raw/lestage-v10-close-back.jpg | lestage-v10-close-back.jpg | 1200 × 1600 | domain | appellation |
| raw/lestage-v11-close-back-right.jpg | lestage-v11-close-back-right.jpg | 1200 × 1600 | — | domain, appellation |
| raw/lestage-v12-close-front-left30.jpg | lestage-v12-close-front-left30.jpg | 1200 × 1600 | — | domain, appellation, vintage |
| raw/lestage-v13-close-front.jpg | lestage-v13-close-front.jpg | 1200 × 1600 | domain, appellation, vintage | — |
| raw/lestage-v14-far-front.jpg | lestage-v14-far-front.jpg | 1200 × 1600 | domain | appellation, vintage |
| raw/lestage-v15-top-down-capsule.jpg | lestage-v15-top-down-capsule.jpg | 1200 × 1600 | — | domain |

## Notes

- bottle01-pecoulas-viognier.jpg: Upper-right corner is masked where a separate bottle sticker overlapped the label; no printed field is affected.
- bottle02-pecoulas-chardonnay.jpg: Domain is printed without an accent: PECOULAS. Lower transparent band contains secondary bottling text only.
- bottle05-la-javeline-touraine.jpg: No domain is printed. La Javeline is recorded as the cuvée to match the reference data. The lower band contains the Touraine appellation.
- bottle06-rebmann-pinot-gris.jpg: Appellation is printed as VIN D’ALSACE.
- bottle07-alma-cersius-eclatant.jpg: A small handwritten mark in the upper-right corner was removed; no printed field is affected.
- bottle08-ravasqueira-reserva.jpg: The top of the label is cut off by the original photo. 1943 is the estate founding year, not the vintage.
- bottle09-chateau-la-louviere.jpg: Extracted from a screenshot whose label area had no app overlay.

Two other La Louvière screenshots were skipped because app overlays covered the label.

Use only the JPEG files in this folder and its raw/ subdirectory. Do not commit original camera files that still contain metadata.
