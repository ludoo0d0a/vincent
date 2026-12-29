# Vincent — wine cellar (Kotlin Multiplatform)

A "block/rack-type" wine cellar manager — a pun on *vin* (wine). Visual direction:
*modern minimal*, lie-de-vin accent, status by wine colour (red / white / rosé /
sparkling). Features inspired by PLOC and Vivino, UI inspired by myBar.

All UI lives in **`commonMain`** (Compose Multiplatform) — ready to share with
iOS/desktop later; only the **Android** target is wired for now.

## Stack

| | |
|---|---|
| Language | Kotlin 2.3.21 (KSP 2.3.9) |
| UI | Compose Multiplatform 1.11.1 (Material 3) |
| Build | AGP 8.13.2 · Gradle 8.13 |
| Toolchain | JDK 21 (build via `jvmToolchain(21)` + daemon via `gradle/gradle-daemon-jvm.properties`, requires an installed JDK 21) |
| SDK | min 24 · compile/target 36 |

## Run

The binary Gradle wrapper (`gradle-wrapper.jar` + `gradlew`) is not committed.
Two options:

**Android Studio (recommended)** — *Ladybug* or newer: open the `vincent/`
folder, let it sync, then ▶ on the `composeApp` run configuration.

**Command line** — generate the wrapper once, then build:

```bash
gradle wrapper --gradle-version 8.13
./gradlew :composeApp:installDebug    # on a connected device/emulator
```

## Screens

Material bottom-nav with 4 tabs (Home · Racks · Bottles · Search), an add FAB,
plus surfaces reached by navigation:

| # | Screen | File |
|---|---|---|
| 1 | Dashboard (value, colour donut) | `screens/DashboardScreen.kt` |
| 2 | Racks — display mode **Colour · Price · Vintage · Category** | `screens/CellarScreen.kt` |
| 3 | Bottle list / grid | `screens/BottlesScreen.kt` |
| 4 | Detail — food pairings, drink window, origin/merchant/occasion | `screens/BottleDetailScreen.kt` |
| 5 | Add — scan / photo / voice / manual form | `screens/AddScreen.kt` |
| 6 | Search & filters (colour, price, origin, merchant, occasion) | `screens/SearchScreen.kt` |
| 7 | Google sign-in (cloud + favourites) | `screens/LoginScreen.kt` |
| 8 | Account & favourites | `screens/AccountScreen.kt` |
| 9 | Recently added (by date + source) | `screens/RecentScreen.kt` |
| 10 | Wine guide (offline cépages & appellations) | `screens/WineGuideScreen.kt` + `data/WineGuideCatalog.kt` |

## Architecture

```
composeApp/src/
├── androidMain/fr.geoking.vincent/
│   ├── MainActivity.kt     # Android entry point: build Room + Cellar.bootstrap
│   └── db/                 # BottleEntity, BottleDao, VincentDatabase, RoomCellarRepository
└── commonMain/fr.geoking.vincent/
    ├── App.kt              # root navigation (Scaffold + bottom bar + overlays)
    ├── theme/Theme.kt      # lie-de-vin palette + Material3 + type
    ├── model/              # Models.kt (WineColor, Bottle, RackCell…) + SampleData.kt
    ├── data/               # Cellar (reactive store) + CellarRepository (persistence seam)
    ├── ui/                 # WineBottle (Canvas), ColorTag, Stars, ScreenHeader, VCard
    └── screens/            # the 9 screens
```

**Repo root (Firebase CLI):** `firebase.json` (points to `firestore.rules`),
`.firebaserc` (default project `vincent-499318`). Deploy rules with
`firebase deploy --only firestore:rules` from the repo root.

## Wine data providers

All providers implement `WineDataProvider` (`commonMain/.../data/ProductLookup.kt`).
`WineDataSource` routes each operation to the providers declaring the matching
capability, **in the order of `wineDataProviders()`** (`androidMain/.../data/ProductLookup.android.kt`):
barcode → first non-null wins; text search → results merged.

Capabilities: `BARCODE_SCAN`, `LABEL_SCAN`, `TEXT_SEARCH`, `ENRICH`.

| # | Provider | Capabilities | Auth / key | Status |
|---|----------|--------------|------------|--------|
| 1 | **Open Food Facts** | `BARCODE_SCAN` | none (open API) | ✅ active |
| 2 | **grapeminds** | `TEXT_SEARCH`, `LABEL_SCAN`, `ENRICH`, `LIST_*` | `GRAPEMINDS_API_KEY` (`Authorization: Bearer`) | ✅ active when key set (label scan needs Enterprise plan) |
| 3 | **Wikidata** | `TEXT_SEARCH`, `ENRICH`, `LIST_REGIONS` | none (SPARQL) | ✅ active — search domaines/appellations/vins (+ image P18); enrich faits; list = régions viticoles FR |
| 4 | **WineMag archive** | `TEXT_SEARCH` | Worker `AI_PROXY_URL` + D1 (`/v1/catalog/search`) | ✅ secondary search; no `ENRICH`; badge « Archive 2017 » |
| 5 | **AI Label** | `LABEL_SCAN` | on-device **Gemma 3 1B** (download in Settings); optional **Gemini BYOK** | ⏸ gated by `AI_ENABLED` (off in V1) |

## Reference data (local Room)

Not `WineDataProvider` catalogue sources — imported JSON via **Gestion des données**:

| Source | Room table | Import | Scripts |
|--------|------------|--------|---------|
| **VIVC** | `grapes` | bundled `grapes-popular.json` + full JSON file | `scripts/catalog/ingest-vivc.py` |
| **INAO SIQO** | `appellations` | JSON file | `scripts/catalog/ingest-inao-siqo.py` |
| **INAO parcellaire** | map packs on device | Worker `GET /v1/catalog/map-pack` (mobile default; `?variant=full`) → R2 | `scripts/catalog/ingest-inao-geo.py` |
| **Label OCR dict** | (bundled JSON, not Room) | `wine-label-dictionary.json` | `scripts/catalog/build-label-dictionary.py` |

Offline label OCR (`WineLabelParser` + ML Kit Latin) loads `wine-label-dictionary.json` off the main thread (INAO SIQO Licence Ouverte 2.0, curated EU GIs / complementary IGP, grape aliases). Regenerate with the script above; keep the bundle compact.

Attribution: VIVC (Röckel et al.), INAO (Licence Ouverte 2.0), OSM (ODbL), Wikidata (CC0 facts; Commons images via P18, badge « Wikidata »). Origins map: `OriginsMapScreen` (osmdroid + GeoJSON overlay).

### INAO map pack (R2)

Two packs are built and uploaded to R2 bucket `vincent-map-pack`:

| Key | Role | Approx. size |
|-----|------|----------------|
| `appellations-map-fr-mobile.zip` | **Default** app download (dissolved + ~200 m simplify) | ~10 MiB |
| `appellations-map-fr.zip` | Full parcellaire detail | ~270 MiB |

Worker: `GET /v1/catalog/map-pack` → mobile; `?variant=full` → full.

One-time setup:

1. Create the R2 bucket: `wrangler r2 bucket create vincent-map-pack` (binding is in `worker/wrangler.jsonc`).
2. Download the [INAO parcellaire shapefile](https://www.data.gouv.fr/datasets/delimitation-parcellaire-des-aoc-viticoles-de-linao/) into `scripts/catalog/data/` (or `scripts/catalog/data/inao-shp/`).
3. Build locally: `python scripts/catalog/ingest-inao-geo.py --shp scripts/catalog/data/inao-shp/*.shp`
4. Upload both:
   ```bash
   wrangler r2 object put vincent-map-pack/appellations-map-fr.zip --file scripts/catalog/out/appellations-map-fr.zip
   wrangler r2 object put vincent-map-pack/appellations-map-fr-mobile.zip --file scripts/catalog/out/appellations-map-fr-mobile.zip
   ```

Or run the GitHub Action **Catalog ingest → inao-geo** (requires shapefile committed or supplied as a CI artifact, plus `CLOUDFLARE_API_TOKEN` and `CLOUDFLARE_ACCOUNT_ID` secrets).

The app bundles simplified macro-region polygons (`france-macro-regions.geojson`) so the cellar map works before the first map-pack download.

> Real priority: `OpenFoodFacts → grapeminds → Wikidata → WineMag → AiLabel` for text search merge; enrich routes by `externalSource` (grapeminds or Wikidata).

> **On-device label + voice (cost cut):** the Add flow opens a **guided multi-frame
> CameraX scan** (`LabelLiveScanScreen` + `OcrFrameMerger` / `LabelScanSession`) that
> merges ML Kit OCR lines across frames (glare / curved bottle / cut edges), shows
> live field readings (searching / to confirm / validated) with activity feedback
> when frames are blurry or empty, and highlights the label outline plus text zones
> over the preview (Drive-like UX, without Google's Document Scanner). Mapping from
> analysis → preview is pure (`ScanCoordinateMapper` + shared `ViewPort`). Live OCR
> runs on a full-size upright bitmap (`InputImage.fromBitmap(..., 0)`): **display**
> boxes stay in that image’s pixels; **reading order** is a derived
> `OcrUprightNormalizer.forReading` copy that joins only side-by-side fragments
> (geometric test — never a % of image height). Group photos must not assemble
> before `BottleGrouper`. Overlays animate via `OverlaySmoother` (per-line lifetime,
> isolated from the camera composable). Auto-capture
> fires only when key fields are validated (`LabelTextPlausibility`) **and** the
> frame is sharp / geometrically steady / low-glare (`AutoCaptureGate` + hold-still,
> `ImageCapture` capped ~2400 px, else best analysed JPEG). Still-photo and gallery
> fallbacks keep working (single shot → form with review flags). Still photos also get
> a contrast-enhanced second OCR pass when the first is weak. A **group photo** (still /
> gallery) can be split into several bottles via `BottleGrouper` + correction / batch
> review (`GroupPhotoFlowScreen`); live scan stays single-bottle. Local parse
> (`ai/WineLabelParser`) and optional grapeminds `TEXT_SEARCH` follow. **Gemma**
> (MediaPipe `.task`, downloaded from Settings) is the generative fallback. **Gemini**
> is optional BYOK (key stored encrypted in Settings) — text/vision only when the user
> enables fallback. JPEGs are downscaled
> before any vision upload. KPIs live on `AiUsage` (`localParseHits`, `gemmaTextCalls`,
> `geminiVisionCalls`, `geminiTextCalls`, `fallbackRate()`, `lastPath`).

> grapeminds Public API v1 — base `https://api.grapeminds.eu/public/v1`, `Accept-Language` ∈ {de,en,es,fr,it,da}.
> Full typed client: `androidMain/.../data/GrapeMindsClient.kt` (wines, producers, regions, region insights,
> drinking periods, photo analysis). Catalogue lists (`/wines`, `/producers`, `/regions`) go through the
> Worker proxy; search, detail, enrichment and photo use the direct API with `GRAPEMINDS_API_KEY`.
> **Enrichment**: when a grapeminds catalogue suggestion is picked in Add, `WineDataSource.enrich(source, id)`
> fetches `/wines/{id}` + `/drinking-periods/{id}` and fills the bottle's new rich fields — `description`,
> `pairingNotes`, `grapes`, `flavorProfile` (sweetness/acidity/tannins/alcohol/body/finish 0–10), `maturity`
> (statement + young/ripe/storage), plus the drink window (`drinkFrom`/`drinkTo` = vintage + ageing offsets)
> and `tastingNotes`. These are persisted (Room **v8**, `MIGRATION_7_8` adds the columns) and rendered on the
> bottle detail screen (Description, Grape varieties, Flavour-profile bars, pairing prose, maturity notes).
> No barcode and no price field; region insights are available on the client but not yet wired in the UI.

> Real priority: `OpenFoodFacts → grapeminds → Wikidata → WineMag → AiLabel` (AiLabel itself is OCR → parse → Gemma → optional Gemini).

### Label / voice cost KPIs (relative)

| Path | Cloud $ | Offline structure |
|---|---|---|
| OCR + local parse hit | ~0 | yes |
| Voice STT + local parse hit | ~0 | yes (STT often offline) |
| OCR weak → Gemma text | ~0 (on-device) | yes after model download |
| OCR empty → Gemini vision (BYOK) | user's Gemini bill | no |
| Status quo (vision every label) | highest | no |

### Config keys

Resolved by the `secret()` function in `composeApp/build.gradle.kts`, in order:
`local.properties` → Gradle property → environment variable. While a key equals
`xxx` (default), the matching provider stays inert.

| Key | Role | Default if absent |
|-----|------|-------------------|
| `GRAPEMINDS_API_KEY` | grapeminds provider (Bearer token) | `xxx` |
| `GEMMA_MODEL_URL` | CDN / mirror for Gemma `.task` (optional) | Hugging Face default |
| `GEMINI_API_KEY` | legacy build-time key (unused for recognition; prefer Settings BYOK) | blank in release |
| `AI_PROXY_URL` | Cloudflare Worker (grapeminds catalogue proxy) | blank |
| `WEB_CLIENT_ID` | Google Sign-in / Firebase | — |
| `AI_ENABLED` | AI/LLM + online enrichment catalogues | `false` |
| `AR_ENABLED` | AR feature flag | `false` |
| `ORIGINS_MAP_ENABLED` | Origins map (carte des origines) | `true` |
| `REFERENCE_CATALOGS_ENABLED` | Reference catalogues (cépages / appellations / régions) | `false` |
| `CLOUD_SYNC` | Firestore cloud sync feature flag | `false` |
| `MONETIZATION_ENABLED` | Free-tier cap + Pro paywall (V1.1); needs API key to activate | `true` |
| `REVENUECAT_GOOGLE_API_KEY` | RevenueCat public Google API key | blank (unrestricted until set) |
| `AFFILIATE_AMAZON_TAG` | Optional Amazon Associates tag for comparator links | blank |
| `AFFILIATE_COMPARATOR_PARAMS` | Optional per-retailer affiliate params / https `redirect=…{url}` templates (`retailer:…;…`). Empty = clean direct URLs; never invent or commit affiliate IDs. Full formats, programmes, and signup notes: [`doc/affiliation.md`](doc/affiliation.md). | blank |

Keys present in `local.properties` but **not read by the app code** (used by CI/deploy or to integrate):
`CLOUDFLARE_API_TOKEN`, `CLOUDFLARE_ACCOUNT_ID`, `NETLIFY_TOKEN`.

> ⚠️ `local.properties` holds secrets in clear text — it must stay in `.gitignore`.
> Any key that was ever committed must be revoked and regenerated.

## Notes

- **State** — `data/Cellar.kt` is the single source of truth (Compose snapshot
  state). Screens are **reactive**: adding a bottle (Add → Confirm), serving −1 / +1,
  (un)favouriting and filtering actually mutate the data, and the dashboard /
  favourites / recents recompute. The API is kept narrow (`addBottle` /
  `adjustQuantity` / `toggleFavorite` + derived reads) so a persistent
  implementation can replace the in-memory lists without touching the UI.
  Demo bottles (`SampleData`) are **not** auto-inserted on first launch; load them
  manually from Settings / Data management.
- **Persistence: Room (wired).** `CellarRepository` (commonMain) is implemented by
  `RoomCellarRepository` (androidMain) over a Room database (`db/VincentDatabase`,
  `BottleEntity`, suspend DAO). `MainActivity` builds the DB and calls
  `Cellar.bootstrap(repo, shouldSeed = false)`: first launch starts empty; afterwards
  stored bottles load, and every add / serve / favourite is written through. Room
  runs on the Android target via KSP (`kspAndroid`); enums are stored by name, so
  no `TypeConverter`.
- **Google sign-in (Firebase Auth).** **Credential Manager** → Google ID token →
  **Firebase Authentication** (users in Firebase Console). Android `actual`
  (`data/GoogleSignIn.android.kt`); session via `data/Auth.android.kt` listener;
  `bootstrapAuth()` in `MainActivity`. Account screen shows name/email + sign out.
  ⚠️ **Required**: `composeApp/google-services.json` from Firebase (project
  `vincent-499318`, package `fr.geoking.vincent`) + **Google** provider enabled in
  Firebase Authentication. `./scripts/setup-release.sh firebase` sets it up (Firebase
  CLI if `firebase login`, else manual download); CI reads secret `GOOGLE_SERVICES_JSON`.
- **CSV import / export (wired).** `data/CsvFormat.kt` serialises the cellar
  (Vincent format, round-trip) and parses an incoming CSV with **tolerant column
  mapping**: detects Vincent / Vivino / PLOC / spreadsheet via headers (FR/EN) and
  maps colour, vintage, price, region, rating… File access goes through the Storage
  Access Framework (`data/FileTransfer*.kt`, `expect/actual`). An **Import / Export**
  screen is reachable from Account.
- **V1 Play scope (feature flags).** `AI_ENABLED`, `AR_ENABLED`, and
  `REFERENCE_CATALOGS_ENABLED` default to **false**. `ORIGINS_MAP_ENABLED` defaults
  to **true** (dashboard card + detail “view on map”). The shipped V1 build does
  **not** expose AI/LLM recognition, price estimation, generative food pairings,
  or AR cellar. Code for those paths remains in the tree for later releases; gate
  via `FeatureFlags` / `BuildConfig`.
- **V1.1 monetization (RevenueCat).** Caps and Pro gates activate only when
  `MONETIZATION_ENABLED=true` **and** `REVENUECAT_GOOGLE_API_KEY` is set (a blank key
  keeps the app fully unrestricted — safe to ship before the secret is plugged in).
  Once configured, the free tier allows **50 bottles** total (sum of quantities);
  existing bottles above that stay editable, drinkable and removable. The `pro`
  entitlement unlocks unlimited bottles, advanced cellar valuation on the dashboard
  and a valued CSV export. Products: `vincent_pro_monthly`, `vincent_pro_annual` and
  `vincent_pro_lifetime`, grouped in the current RevenueCat offering as the monthly,
  annual and lifetime packages. Price-compare / Quick Buy links stay clean
  direct URLs until affiliate secrets are set; configured ones show « Lien
  affilié ». Owner docs (programmes, config, tests):
  [`doc/affiliation.md`](doc/affiliation.md). Quick Buy partners appear on
  bottle detail (prioritized short list + « Voir plus »); a restock CTA opens
  when quantity is 0 or 1.
- **Barcode (wired, V1).** `ai/Barcode.kt` (expect) + `Barcode.android.kt`: **Google Code
  Scanner** (`play-services-code-scanner`, no camera permission, module preloaded via
  the manifest `mlkit.vision.DEPENDENCIES` meta-data) reads the EAN/UPC. `data/ProductLookup.kt`
  (expect) + `ProductLookup.android.kt` resolves it against **Open Food Facts** (free,
  no key) and prefills the **manual** form (name/brand). EANs rarely encode vintage/price,
  so the user completes those.
- **Manual entry (wired, V1).** A real form in the Add screen (`screens/AddScreen.kt`) for
  domaine/appellation/colour/category/vintage/price/quantity/rack. The confirm button
  stays disabled until there is a real bottle.
- **Offline label scan (wired, V1).** From the manual add form, **Scanner l'étiquette**
  opens the guided multi-frame scan (`LabelLiveScanScreen` — still photo, gallery, and
  multi-bottle group paths included). ML Kit OCR + `WineLabelParser` prefill the form
  with review hints; no LLM / AI proxy / online catalogue. Independent of `AI_ENABLED`.
- **AI / voice / online enrichment (code present, off in V1).** When `AI_ENABLED=true`,
  `ai/WineAi.kt` exposes `WineRecognizer`, `PriceEstimator`, `FoodPairer`, plus
  dictation (`Dictation`) and generative fallbacks (OCR → Gemma → optional Gemini BYOK).
  Identify / Voice mode tabs stay hidden while the flag is false.
- **In-app updates (wired).** Shared `fr.geoking.tools:in-app-update` (geoking-tools):
  flexible Play update at startup (dialog + notification), background download, then
  **auto-complete (restart)**. Settings → **Check for updates**. Tap the notification
  to start without a second confirm. Play-installed builds only; soft no-op in debug/sideload.
- **Still to wire**: photo sync to cloud storage.
- **Cloud sync (phase 1, wired).** Signed-in Google users sync cellar **metadata**
  (bottles, racks, tastings, producers, suppliers) to **Firestore** under
  `users/{uid}/…` via `data/CloudSync.kt` + `data/CloudSync.android.kt`.
  Bottle photos and rack AR reference images stay **on-device only**; merge is
  last-write-wins per document (`updatedAt`). Guest mode stays local-only.
  Flag: `CLOUD_SYNC` env / `local.properties` → `BuildConfig.CLOUD_SYNC` →
  `FeatureFlags.CLOUD_SYNC` (default **off**; account screen: backup status + “Sync now”).
  Repo Actions variable: `CLOUD_SYNC` (set via `gh variable set CLOUD_SYNC`).
  **Firestore setup** (once per project):
  1. Enable **Firestore** (Native mode) in the [Firebase console](https://console.firebase.google.com/project/vincent-499318/firestore).
  2. From the repo root (`firebase.json` + `.firebaserc` → project `vincent-499318`):
     ```bash
     firebase login
     firebase deploy --only firestore:rules
     ```
     Rules live in `firestore.rules` (each user can only read/write `users/{uid}/…`).
- **Bottles** are drawn vectorially (`ui/WineBottle`) — capsule, body, label — so
  they stay crisp at any size with no bitmap assets. Replaceable with real photos later.
- **Launcher icon (wired).** The brand PNG `playstore/icon-512.png` (wine glass on a
  lie-de-vin gradient): used full-bleed as the adaptive **background** bitmap
  (`drawable-nodpi/ic_launcher_bg.png`, transparent `drawable/ic_launcher_fg.xml`
  foreground → no white-border legacy treatment on API 26+), with square PNG mipmaps
  (`mipmap-*dpi/`) as the API 24–25 fallback.
- **No fullscreen / insets.** The app stays within the system bars: the root applies
  `WindowInsets.systemBars` padding (and the Scaffold/NavigationBar add none), so the
  top back button and bottom navigation are never hidden under the status/nav bars.

## Consoles & project manifest

IDs and console URLs live in **`scripts/project.manifest.json`** (per-project config;
shared logic in sibling **[geoking-tools](https://github.com/ludoo0d0a/geoking-tools)**).
Edit the JSON once; scripts and docs stay in sync.

| Console | Lien |
|---------|------|
| **Firebase** (`vincent-499318`) | [console.firebase.google.com/project/vincent-499318/](https://console.firebase.google.com/project/vincent-499318/) |
| **Google Cloud** (`vincent-499318`) | [console.cloud.google.com/welcome?project=vincent-499318](https://console.cloud.google.com/welcome?project=vincent-499318) |
| **Play Console** — Vincent (dashboard) | [app-dashboard](https://play.google.com/console/u/0/developers/8648842673731499425/app/4975982411132001122/app-dashboard) |
| Play — Intégrité / SHA-1 app signing | [keymanagement](https://play.google.com/console/u/0/developers/8648842673731499425/app/4975982411132001122/keymanagement) |
| Firebase Auth → Google | [authentication/providers](https://console.firebase.google.com/project/vincent-499318/authentication/providers) |
| Firebase Auth → Users | [authentication/users](https://console.firebase.google.com/project/vincent-499318/authentication/users) |
| Firestore (data + rules) | [firestore](https://console.firebase.google.com/project/vincent-499318/firestore) |
| GCP OAuth credentials | [apis/credentials](https://console.cloud.google.com/apis/credentials?project=vincent-499318) |

Package Android : `fr.geoking.vincent` · Play developer `8648842673731499425` ·
Play app `4975982411132001122`.

## CI/CD (GitHub Actions)

Workflows in `.github/workflows/` are thin callers to reusable workflows in public
**[geoking-ci](https://github.com/ludoo0d0a/geoking-ci)** (JDK 21 + Gradle 8.13,
no wrapper jar committed → call `gradle …`):

- **`android-ci.yml`** — on PR to `main`: `testDebugUnitTest` + `assembleDebug` + APK artifact.
- **`release-play.yml`** — **on every push to `main`** (tracks **internal**), plus on
  `v*` tags and manual dispatch (tracks choice): builds a **signed AAB** and uploads
  to Google Play (`r0adkll/upload-google-play`). Deploys are serialized
  (`concurrency: play-release`).

`versionCode` is derived from `github.run_number`, `versionName` is the tag on tag
pushes (else `1.0.<run>`) — no manual bump. The release job signs from env vars; a
local release build stays unsigned (debug works with nothing configured).

> **Fastest path:** run `./scripts/setup-release.sh` — a guided, re-runnable
> wizard that generates the keystore, opens each Google console page, and registers
> every secret via `gh`. Run a single step with
> `./scripts/setup-release.sh keystore|play|firebase|oauth|gemini|secrets|verify`.
> Scripts partagés : clone `geoking-tools` next to this repo (or set `GK_TOOLS`).

### Repository secrets to create (Settings → Secrets and variables → Actions)

| Secret | What it is |
|---|---|
| `KEYSTORE_BASE64` | the upload keystore, base64-encoded (see below) |
| `KEYSTORE_PASSWORD` | the keystore (store) password |
| `KEY_ALIAS` | the key alias inside the keystore |
| `KEY_PASSWORD` | the key password (often same as the store password) |
| `PLAY_SERVICE_ACCOUNT_JSON` | full JSON of a Google Play service account (see below) |

#### Where to get them — signing keystore

1. **Create the keystore** (once; keep `release.keystore` safe and backed up — if you
   lose it you can't update the app, unless you use Play App Signing):

   ```bash
   keytool -genkeypair -v \
     -keystore release.keystore \
     -alias vincent \
     -keyalg RSA -keysize 2048 -validity 10000
   ```

   `keytool` ships with the JDK. It will prompt for:
   - a **keystore password** → this is `KEYSTORE_PASSWORD`
   - your name/org (cosmetic, in the certificate)
   - a **key password** (press Enter to reuse the keystore one) → `KEY_PASSWORD`

   The `-alias` you chose (`vincent` here) is `KEY_ALIAS`.

2. **Encode it to base64** for the secret (it must be a single line, no wrapping):

   ```bash
   # macOS
   base64 -i release.keystore | pbcopy
   # Linux
   base64 -w0 release.keystore
   ```

   Paste the result into `KEYSTORE_BASE64`.

3. *(Optional)* the **SHA-1 fingerprint** needed for Google Sign-In comes from the
   same keystore:

   ```bash
   keytool -list -v -keystore release.keystore -alias vincent
   ```

#### Where to get them — Play service account

1. **Google Cloud Console** → the project linked to your Play account → *IAM & Admin
   → Service Accounts* → **Create service account**.
2. Create a **JSON key** for it (Keys → Add key → JSON) and download the file. Its
   full contents go into `PLAY_SERVICE_ACCOUNT_JSON`.
3. **Google Play Console** → *Users and permissions* → **Invite** that service-account
   email and grant it **Release manager** (or *Admin*) on the app. Ensure the *Google
   Play Android Developer API* is enabled in Cloud Console.

### Play prerequisites

1. The app must **already exist** on the Play Console with **a first AAB uploaded
   manually** (the API does not create the app).
2. The `applicationId` `fr.geoking.vincent` must match the one in the Console.
3. The service account must be linked under Play Console → Users and permissions.

## Landing page

A static marketing site lives in `website/` and is published on
[Cloudflare Pages](https://pages.cloudflare.com/) (`wrangler.toml`,
`pages_build_output_dir = "website"`, no build step). It reuses the app's
lie-de-vin palette and renders live phone-frame "screenshots". Pushes to `main`
that touch `website/` trigger `.github/workflows/cloudflare-pages.yml`.

**One-time setup**

1. [Cloudflare dashboard](https://dash.cloudflare.com) → Account ID (sidebar).
2. My Profile → API Tokens → Create token → **Edit Cloudflare Workers** template
   (includes Pages deploy).
3. GitHub repo → Settings → Secrets → Actions:
   - `CLOUDFLARE_API_TOKEN`
   - `CLOUDFLARE_ACCOUNT_ID`
4. Push to `main` (or run the workflow manually): CI creates the **vin-cent**
   Pages project on first deploy if it does not exist yet.
5. After the first deploy, Workers & Pages → **vin-cent** → Custom domains → add
   `vincent.geoking.fr` and point DNS to Cloudflare (CNAME to
   `vin-cent.pages.dev` if the zone is already on Cloudflare).

Local preview: `npx wrangler pages dev website`. Manual deploy:
`npx wrangler pages deploy website --project-name=vin-cent`.
