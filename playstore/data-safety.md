# Google Play — Data safety (Vincent)

Fiche prête à copier-coller dans la Play Console (**Contenu de l’appli → Sécurité des données**).  
Langue : français. Base : comportement du **build release** tel que câblé dans le dépôt au 29 décembre 2026.

**Périmètre monétisation :** ce formulaire suppose `MONETIZATION_ENABLED=true` **et** `REVENUECAT_GOOGLE_API_KEY` renseigné (achats Vincent Pro actifs). Tant que la clé est vide, le plafond et le paywall restent inactifs (`BillingManager.isMonetizationActive`) — ne pas publier cette fiche Data safety « achats » avant d’activer la clé.

**Sources code :** chemins relatifs à la racine du dépôt.  
**Sources éditeurs :** liens officiels Google / RevenueCat / Firebase / ML Kit.

Politique de confidentialité publique : `https://vincent.geoking.fr/terms.html`  
Contact confidentialité / suppression : `scora.app@gmail.com`

---

## A. Questions générales (Sécurité des données)

| Question Play Console | Réponse | Preuve |
|---|---|---|
| L’appli collecte-t-elle ou partage-t-elle des types de données utilisateur requis ? | **Oui** | Achats (RevenueCat), Auth Google optionnelle (Firebase), OCR/barcode (ML Kit / Code Scanner diagnostics), tuiles carte, Open Food Facts, App Check / Play Integrity, sauvegarde Auto Backup Android |
| Toutes les données collectées sont-elles chiffrées en transit ? | **Oui** | HTTPS pour les SDK Firebase / RevenueCat / ML Kit ; appels HTTP app en HTTPS (`ProductLookup.android.kt`, osmdroid MAPNIK, etc.). [Firebase Play disclosure](https://firebase.google.com/docs/android/play-data-disclosure) · [RevenueCat Data safety](https://www.revenuecat.com/docs/platform-resources/google-platform-resources/google-plays-data-safety) · [ML Kit Android disclosure](https://developers.google.com/ml-kit/android-data-disclosure) |
| Proposez-vous un moyen de demander la suppression des données ? | **Oui** | Contact `scora.app@gmail.com` (page `website/terms.html`). Suppression locale : Gestion des données → réinitialisation (`VincentBackup.clearAll`). Pas de bouton « supprimer mon compte Firebase / RevenueCat » in-app — traitement manuel via e-mail (et tableau de bord RevenueCat / Firebase côté éditeur). Guide RC : [Data safety](https://www.revenuecat.com/docs/platform-resources/google-platform-resources/google-plays-data-safety) |

---

## B. Types de données — réponses détaillées

Pour chaque type : **Collecté / Partagé / Obligatoire ou optionnel / Éphémère / Finalités / Chiffré en transit / Suppression**.

Légende finalités Play : *Fonctionnalité de l’appli* · *Gestion du compte* · *Analytique* · *Sécurité / fraude* (selon libellés Console).

### 1. Infos personnelles — Nom

| Champ | Réponse |
|---|---|
| Collecté | **Oui** (si connexion Google) |
| Partagé | **Non** (Firebase = prestataire de service) |
| Obligatoire / optionnel | **Optionnel** — la cave fonctionne sans compte |
| Traité de façon éphémère | **Non** |
| Finalités | Fonctionnalité de l’appli ; Gestion du compte |
| Chiffré en transit | **Oui** |
| Suppression | Demande à `scora.app@gmail.com` ; déconnexion locale via Compte |
| Preuve | `Auth.android.kt` (`displayName`) · `GoogleSignIn.android.kt` · [Firebase Auth disclosure](https://firebase.google.com/docs/android/play-data-disclosure#authentication) |

### 2. Infos personnelles — Adresse e-mail

| Champ | Réponse |
|---|---|
| Collecté | **Oui** (si connexion Google) |
| Partagé | **Non** |
| Obligatoire / optionnel | **Optionnel** |
| Éphémère | **Non** |
| Finalités | Fonctionnalité de l’appli ; Gestion du compte |
| Chiffré en transit | **Oui** |
| Suppression | `scora.app@gmail.com` |
| Preuve | `Auth.android.kt` (`email`) · Firebase Auth (fournisseur Google) |

### 3. Infos personnelles — Identifiants utilisateur

| Champ | Réponse |
|---|---|
| Collecté | **Oui** — UID Firebase Auth si connecté ; identifiant RevenueCat (anonyme `$RCAnonymousID` ou UID Firebase après `logIn`) |
| Partagé | **Non** (Firebase / RevenueCat = prestataires) |
| Obligatoire / optionnel | Auth : **optionnel**. Billing (quand Pro actif) : identifiant RC **requis** pour le SDK |
| Éphémère | **Non** |
| Finalités | Fonctionnalité de l’appli ; Gestion du compte |
| Chiffré en transit | **Oui** |
| Suppression | `scora.app@gmail.com` (+ suppression client RevenueCat dashboard / API) |
| Preuve | `RevenueCatBilling.android.kt` (`.appUserID(uid)`, `awaitLogIn`) · `BillingManager.syncUser` · [RC Data safety](https://www.revenuecat.com/docs/platform-resources/google-platform-resources/google-plays-data-safety) · [Firebase Auth](https://firebase.google.com/docs/android/play-data-disclosure#authentication) |

### 4. Infos financières — Historique des achats

| Champ | Réponse |
|---|---|
| Collecté | **Oui** (dès que RevenueCat est configuré) |
| Partagé | **Non** (sauf si vous branchez plus tard une intégration RC vers un tiers hors prestataire — aujourd’hui : non) |
| Obligatoire / optionnel | **Obligatoire** pour Vincent Pro (ne peut pas être désactivé tout en gardant les achats) |
| Éphémère | **Non** |
| Finalités | Fonctionnalité de l’appli ; Analytique *(selon guide RevenueCat)* |
| Chiffré en transit | **Oui** |
| Suppression | Demande à `scora.app@gmail.com` ; suppression côté RevenueCat |
| Preuve | `RevenueCatBilling.android.kt` · entitlement `pro` (`ProPackage.kt`) · [RC Data safety — Purchase history](https://www.revenuecat.com/docs/platform-resources/google-platform-resources/google-plays-data-safety) · [Play Data safety — collect](https://support.google.com/googleplay/android-developer/answer/10787469) |

**Note paiement :** les numéros de carte / infos de paiement collectés **directement** par Google Play (jamais lus par Vincent) **ne se déclarent pas** comme « infos de paiement » de l’appli, d’après [la guidance Android / Play](https://developer.android.com/privacy-and-security/declare-data-use) et [App metadata bundles](https://developer.android.com/about/versions/14/features/app-metadata). Déclarer en revanche l’**historique d’achat** reçu via RevenueCat.

### 5. Infos financières — Autres infos financières

| Champ | Réponse |
|---|---|
| Collecté | **Non** (Vincent ne stocke pas de CB ni de compte bancaire) |
| Preuve | Paiement délégué à Play Billing via RevenueCat |

### 6. Localisation — Emplacement approximatif

| Champ | Réponse |
|---|---|
| Collecté | **Oui** (dérivé IP possible) |
| Partagé | **Non** |
| Obligatoire / optionnel | **Obligatoire** côté SDK quand les services concernés tournent (RevenueCat indique l’emplacement approximatif via pays dérivé de l’IP ; Firebase Auth collecte l’IP pour sécurité) |
| Éphémère | **Non** (RC) ; Auth IP selon usage Firebase (sécurité) |
| Finalités | Fonctionnalité de l’appli ; Analytique (RC) ; Sécurité / fraude (Auth) |
| Chiffré en transit | **Oui** |
| Suppression | Via contact éditeur / politiques Google & RevenueCat |
| Preuve | [RC Data safety — Location](https://www.revenuecat.com/docs/platform-resources/google-platform-resources/google-plays-data-safety) · [Firebase Auth — IP](https://firebase.google.com/docs/android/play-data-disclosure#authentication) |

**Précise :** **Non** — pas de GPS déclaré par Vincent ; la carte des origines charge des tuiles OSM sans géolocaliser l’utilisateur (`OriginsMapScreen.android.kt`, `TileSourceFactory.MAPNIK`).

### 7. Photos et vidéos

| Champ | Réponse |
|---|---|
| Collecté (hors appareil) | **Non** par Vincent pour l’OCR : traitement **on-device** ML Kit |
| Partagé | **Non** |
| Remarque | Photos d’étiquettes / bouteilles stockées **localement** (Room / fichiers). Sync cloud photos : non câblée. Si `CLOUD_SYNC` est un jour activé, les métadonnées sync sans photos (`CloudSync.android.kt` préserve les chemins locaux). Une URL d’image Open Food Facts peut être **téléchargée** pour affichage après scan code-barres (`ProductLookup.android.kt` + `RemoteImage.android.kt` / Coil) — ce n’est pas une photo utilisateur uploadée. |
| Preuve OCR | `LabelOcr.android.kt` · `AddManualFormLogic.kt` (`isOfflineLabelScanAvailable`) · [ML Kit Terms — Privacy](https://developers.google.com/ml-kit/terms) |

### 8. Fichiers et docs

| Champ | Réponse |
|---|---|
| Collecté | **Non** hors appareil par défaut. Export/import CSV ou `.vincent` via Storage Access Framework reste sous contrôle utilisateur (`FileTransfer.android.kt`). |
| Auto Backup | Voir section D — peut copier base/fichiers app vers le compte Google de l’appareil (mécanisme Android, pas un « partage » développeur vers un tiers marketing). |

### 9. Activité dans l’appli / interactions

| Champ | Réponse |
|---|---|
| Collecté | **Non** via un SDK analytics dédié (pas de Firebase Analytics / Crashlytics dans `composeApp/build.gradle.kts`). RevenueCat Paywalls UI native non utilisée (paywall Compose maison `PaywallScreen.kt`) — pas de déclaration « App interactions » RC Paywalls. |
| ML Kit | Métriques d’usage API / perf / erreurs (pas le contenu OCR) — voir §10. |

### 10. Infos sur l’appli et les performances — Diagnostics / Autre

| Champ | Réponse |
|---|---|
| Collecté | **Oui** — diagnostics ML Kit (appareil, package, identifiants d’installation, latence, config API, codes d’erreur, etc.) |
| Partagé | **Non** (Google / ML Kit ; pas de transfert à un tiers selon la doc ML Kit) |
| Obligatoire / optionnel | **Obligatoire** tant que ML Kit / Code Scanner sont utilisés (pas de opt-out in-app) |
| Éphémère | **Non** (rétention côté Google selon leur politique) |
| Finalités | Analytique ; Fonctionnalité de l’appli (maintien des API) |
| Chiffré en transit | **Oui** (HTTPS) |
| Suppression | Selon politiques Google ; contact éditeur pour le reste des données Vincent |
| Preuve | Manifeste `com.google.mlkit.vision.DEPENDENCIES` = `barcode_ui,ocr` · deps `google.code.scanner` + `google.mlkit.text.recognition` · [ML Kit Android data disclosure](https://developers.google.com/ml-kit/android-data-disclosure) · [ML Kit Terms](https://developers.google.com/ml-kit/terms) |

Pour **Barcode scanning**, la doc ML Kit ajoute des métriques auto-zoom seulement si l’option est activée — vérifier la config Code Scanner au moment de la soumission ; le flux Vincent utilise le scanner Play Services (`Barcode.android.kt`).

### 11. Identifiants de l’appareil ou autres identifiants

| Champ | Réponse |
|---|---|
| Collecté | **Oui** — identifiants d’installation / appareil utilisés par ML Kit (thin/bundled) ; App Check / Play Integrity (jeton d’attestation appareil) ; éventuel user-agent Firebase |
| Partagé | **Non** (prestataires Google) |
| Obligatoire / optionnel | **Obligatoire** pour ces SDK |
| Éphémère | Jetons Play Integrity : rétention fixe côté Google ([Play Integrity data safety](https://developer.android.com/google/play/integrity/terms)) ; autres selon Firebase / ML Kit |
| Finalités | Sécurité / fraude (App Check) ; Analytique / diagnostics (ML Kit) |
| Chiffré en transit | **Oui** |
| Preuve | `MainActivity.kt` (`PlayIntegrityAppCheckProviderFactory`) · [Firebase App Check disclosure](https://firebase.google.com/docs/android/play-data-disclosure) · [Play Integrity terms / data safety](https://developer.android.com/google/play/integrity/terms) · [ML Kit disclosure](https://developers.google.com/ml-kit/android-data-disclosure) |

**Advertising ID / gpsAdId :** **Non** déclaré — pas d’intégration pubs / attributors RC de ce type dans le code.

### 12. Messages / Audio / Contacts / Agenda / Santé / Historique de navigation

| Type | Réponse |
|---|---|
| Tous | **Non collectés** par Vincent |
| Preuve | Pas de SDK concernés. `RECORD_AUDIO` est dans le manifeste mais la dictée (`Dictation.android.kt` / `SpeechTextInput`) n’est exposée que si `AI_ENABLED=true` (`AddScreen.kt` mode Voice) — **défaut `false`** (`build.gradle.kts`, `FeatureFlags.kt`). |

### 13. Données de cave (hors taxonomie Play stricte)

Play n’a pas de type « inventaire vin ». En pratique :

| Flux | Hors appareil ? | Déclarer ? |
|---|---|---|
| Room locale | Non | Stockage on-device — hors « collect » Play |
| `CLOUD_SYNC` (défaut **false**) | Si un jour activé : métadonnées bottles/racks/tastings/producers/suppliers sous `users/{uid}/…` | Aujourd’hui **non actif en V1** (`BuildConfig.CLOUD_SYNC` défaut false). Si vous activez le secret CI : ajouter infos personnelles / contenus utilisateur sync + finalité fonctionnalité |
| Open Food Facts | EAN en GET HTTPS | Pas un type Play listé clairement ; documenter dans la politique. Optionnel (utilisateur scanne). Éphémère côté requête. `ProductLookup.android.kt` |
| Tuiles OSM Mapnik | Téléchargement tuiles | Pareil — politique + INTERNET. `OriginsMapScreen.android.kt` |
| Liens cavistes | Ouverture navigateur | Action utilisateur ; affiliation seulement si secrets renseignés (`PriceCompareLinks.kt`, `doc/affiliation.md`) |

---

## C. Déclarations Play Console liées (hors formulaire Data safety)

À cocher / renseigner **avant** d’activer les achats en production :

| Élément | Valeur recommandée | Preuve |
|---|---|---|
| **Achats intégrés** | **Oui** | `vincent_pro_monthly` / `vincent_pro_annual` / `vincent_pro_lifetime` (`ProPackage.kt`) · entitlement `pro` · `PaywallScreen.kt` |
| **URL politique de confidentialité** | `https://vincent.geoking.fr/terms.html` | `PaywallScreen.kt` (`TERMS_URL`) · `playstore/listing.md` |
| **E-mail développeur / contact** | `scora.app@gmail.com` | Demande propriétaire |
| **Publicités** | Non | Pas de SDK pubs |
| **Classification — contenu lié à l’alcool** | **Oui** (questionnaire classification) | App cave à vin ; `listing.md` |
| **Suppression de compte** (exigence comptes sign-in) | Compte Google **optionnel**. Prévoir processus : e-mail `scora.app@gmail.com` + purge Firebase Auth / éventuel Firestore / client RevenueCat. Pas de flux in-app dédié aujourd’hui → aussi listé sous « À corriger dans l’app » si Play l’exige pour votre cas. | `GoogleSignIn.android.kt` · reset local `VincentBackup.clearAll` + `cloudSyncClearAll` (no-op si sync off) |
| **Forfait gratuit / Pro** | Gratuit : 50 bouteilles (somme quantités). Pro : illimité + valorisation + export valorisé | `FreeTier.BOTTLE_LIMIT` · `ProGate.kt` · strings paywall |

Produits : le **prix affiché** vient de Play via RevenueCat (`product.price.formatted`). Les montants `2,99 €` / `19,99 €` / `49,99 €` dans `ProPackageKind` ne sont que des **secours d’affichage** non achetable (`purchasable = false`) — **ne pas** les figer dans la fiche Play comme prix officiels.

---

## D. Sauvegarde Android (Auto Backup)

| Point | Réalité |
|---|---|
| Manifeste | `android:allowBackup="true"` (`AndroidManifest.xml`) |
| Règles custom | **Absentes** (pas de `fullBackupContent` / `dataExtractionRules`) |
| Effet | Auto Backup Android peut sauvegarder préférences, base Room, fichiers internes app vers le compte Google de l’appareil ([doc Auto Backup](https://developer.android.com/identity/data/autobackup)) |
| Data safety | Ce n’est en général **pas** un « partage » développeur vers un tiers ; décrire clairement dans la politique (`website/terms.html`). Si la Console pose une question sécurité / sauvegarde, rester factuel. |

---

## E. Récap « collecté = oui » (quand Pro + Auth optionnelle + V1 flags)

1. Nom, e-mail, User ID — si Google Sign-In  
2. Historique d’achats — RevenueCat  
3. Emplacement approximatif (IP) — RC / Firebase Auth  
4. Diagnostics / identifiants d’installation — ML Kit  
5. Identifiants appareil / jetons d’intégrité — App Check + Play Integrity  

**Non :** paiement CB par l’app, pub, analytics Firebase, Crashlytics, audio (V1), cloud sync cave (V1), IA/LLM (V1).

---

## F. Liens éditeurs (à garder sous la main)

- [Play Console — Data safety](https://support.google.com/googleplay/android-developer/answer/10787469)  
- [RevenueCat — Google Play Data safety](https://www.revenuecat.com/docs/platform-resources/google-platform-resources/google-plays-data-safety)  
- [Firebase Android — Play data disclosure](https://firebase.google.com/docs/android/play-data-disclosure)  
- [ML Kit — Android data disclosure](https://developers.google.com/ml-kit/android-data-disclosure)  
- [ML Kit — Terms & Privacy](https://developers.google.com/ml-kit/terms)  
- [Play Integrity — Terms & data safety](https://developer.android.com/google/play/integrity/terms)  
- [Android Auto Backup](https://developer.android.com/identity/data/autobackup)  
