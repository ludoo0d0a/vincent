# Affiliation — Vincent (doc propriétaire)

Doc interne pour activer et suivre l’affiliation des liens « comparer les prix » / Quick Buy.  
Code : `composeApp/.../data/PriceCompareLinks.kt` (`PriceRetailer`, `AffiliateConfig`, `PriceCompareUrlBuilder`).  
Contexte d’origine : [PR #62](https://github.com/ludoo0d0a/vincent/pull/62).

**Date de relecture des sources publiques : 2026-12-29.**  
Les statuts ne dépassent jamais ce que la source citée affirme. Relire les CGU (apps mobiles, alcool) de chaque réseau **avant** de candidater — cette doc ne donne aucune conclusion juridique.

---

## 1. État actuel

- Sans config, chaque caviste / comparateur ouvre une **URL https directe** (recherche domaine + millésime + appellation). Aucune commission.
- **Aucun identifiant d’affiliation n’est dans le dépôt.** Les secrets CI / `local.properties` sont vides par défaut.
- Dès qu’un paramètre ou un template `redirect` est défini pour un retailer, l’UI affiche le libellé discret **« Lien affilié »** (`detail_affiliate_disclosure`).

---

## 2. Tableau des retailers (`PriceRetailer`)

Légende statut : **confirmé** · **à vérifier** · **inactif** · **aucun trouvé**.

| Clé config | Nom | Réseau / programme | Statut | Source | Vérifié |
|---|---|---|---|---|---|
| `vandb` | V and B | Historique Tradedoubler / FlexOffers | **inactif** | [Affilitizer vandb.fr](https://www.affilitizer.com/programs/vandb.fr) (Inactive ; retiré oct. 2024) ; [FlexOffers](https://www.flexoffers.com/affiliate-programs/v-and-b-fr-affiliate-program/) (« not currently offering ») | 2026-12-29 |
| `1jour1vin` | 1jour1vin | Affilae | **confirmé** | [Affilitizer 1jour1vin.com](https://www.affilitizer.com/programs/1jour1vin.com) (Active depuis avr. 2025) ; [affi.io](https://affi.io/m/1-jour-1-vin) | 2026-12-29 |
| `nicolas` | Nicolas | — | **aucun trouvé** | Pas de fiche Affilitizer / Affilae / Awin trouvée ; site = fidélité / franchise | 2026-12-29 |
| `vinatis` | Vinatis | TradeDoubler (FR) ; Awin FR fermé selon agrégateurs | **à vérifier** | [affi.io Vinatis](https://affi.io/m/vinatis) (FR TradeDoubler Opened, Awin Closed) — non confirmé sur le dashboard réseau | 2026-12-29 |
| `lavinia` | Lavinia | Awin / TimeOne (listings agrégateurs) | **à vérifier** | [affi.io Lavinia](https://affi.io/m/lavinia) (Awin & TimeOne Opened ; Affilae Closed) | 2026-12-29 |
| `millesima` | Millésima | millesima.fr : plus de réseau actif ; USA ? FR | **inactif** (FR) | [Affilitizer millesima.fr](https://www.affilitizer.com/programs/millesima.fr) (Inactive, retiré Rakuten nov. 2026). Programme US Awin sur millesima-usa.com — hors cible FR | 2026-12-29 |
| `idealwine` | iDealwine | — | **aucun trouvé** | Aucune fiche Affilitizer / Affilae / Awin trouvée | 2026-12-29 |
| `avenue-des-vins` | Avenue des Vins | Affilae (listing historique) | **à vérifier** | URL Affilae citée en PR #62 ? **404** au recheck ; pas d’autre source primaire | 2026-12-29 |
| `twil` | Twil | Parrainage / fidélité côté site ; pas de programme ouvert trouvé | **aucun trouvé** | Pas de fiche Affilitizer ; [twil.fr/jeux-promo](https://www.twil.fr/jeux-promo/) = promo client ; mention TimeOne ancienne (baromètre CPA 2018) non actuelle | 2026-12-29 |
| `vente-a-la-propriete` | Vente à la Propriété | Parrainage client uniquement | **aucun trouvé** | [Zendesk referrals](https://ventealapropriete.zendesk.com/hc/en-us/articles/360012662299-How-does-referrals-work) (€10 par filleul) — pas un réseau d’affiliation éditeur | 2026-12-29 |
| `chateaunet` | Chateaunet | Awin (historique) | **inactif** | [Affilitizer chateaunet.com](https://www.affilitizer.com/programs/chateaunet.com) (Inactive ; retiré Awin **27 fév. 2026**). [Club Affiliation](http://www.clubaffiliation.com/programme/chateaunet-fr-106051.html) renvoie encore vers Awin sans détail public | 2026-12-29 |
| `le-petit-ballon` | Le Petit Ballon | Affilae (+ Daisycon sur agrégateurs) | **confirmé** | [Fiche Affilae](https://app.affilae.com/fr/programme-affiliation-le-petit-ballon) (jusqu’à 8 %) ; [affi.io](https://affi.io/m/le-petit-ballon) | 2026-12-29 |
| `chais-doeuvre` | Chais d'Œuvre | Fidélité / parrainage Loyoly | **aucun trouvé** | [Étude Loyoly](https://www.loyoly.io/fr/case-studies/chais-doeuvre) — pas de réseau d’affiliation public | 2026-12-29 |
| `vivino` | Vivino | Programme Vivino | **inactif** | [Page officielle Vivino](https://www.vivino.com/en/wine-news/vivino-affiliate-program) (« closed » juin 2023) ; [affi.io](https://affi.io/m/vivino) Closed | 2026-12-29 |
| `wine-searcher` | Wine-Searcher | Schéma invitation (pas d’inscription ouverte) | **à vérifier** | [wine-searcher.com/trade/wine-link](https://www.wine-searcher.com/trade/wine-link) : affiliés choisis à leur discrétion après trafic | 2026-12-29 |
| `amazon` | Amazon | Amazon Partenaires (Associates) | **confirmé** | Programme public Amazon FR ; côté app : secret `AFFILIATE_AMAZON_TAG` ? query `tag=` | 2026-12-29 |
| `google` | Google | — | **aucun trouvé** | Recherche Google : pas de programme d’affiliation pour ce lien | 2026-12-29 |

### Non intégrés (volontairement absents de `PriceRetailer`)

| Candidat | Raison | Affiliation (indicatif) |
|---|---|---|
| **Wineandco** | Pattern de recherche non vérifié en live (site derrière challenge Cloudflare / 403) — PR #62 | Mention cashback [Facile2Soutenir](https://www.facile2soutenir.fr/marchands/wineandco/) ; réseau Awin/Affilae **non confirmé** |
| **Cdiscount Vins** | Idem Cloudflare ; motif `/search/10/<query>.html` **non** vérifié sur le site live — PR #62 | Listings agrégateurs Awin (Cdiscount FR) — **à vérifier** ; hors app tant que l’URL de recherche n’est pas prouvée |

---

## 3. Ordre d’inscription suggéré

Rappel : relire les conditions du réseau (diffusion via **application mobile**, promotion d’**alcool**, typologies autorisées) avant toute candidature.

### 1) Affilae en premier

Programmes **confirmés** : **1jour1vin**, **Le Petit Ballon**.

Étapes limitées à la [doc publique Affilae](https://affilae.com/fr/documentations/creation-compte-editeur/) et au [guide affilié](https://affilae.com/fr/documentations/guide-de-laffilie-creation-de-compte/) :

1. Compte éditeur (« Rejoignez-nous » ? « Je suis un éditeur ») ; confirmer l’e-mail ; MFA.
2. Créer un **profil** (URL site / store / landing) ; l’IA pré-remplit, à relire.
3. Dans **Match**, postuler aux programmes (recherche « 1 jour 1 Vin », « Le Petit Ballon ») ; attendre le statut Validé.
4. **Générateur de liens** : coller l’URL de destination Vincent ; copier le lien tracké (seul ce lien compte les clics).
5. Brancher le template dans `AFFILIATE_COMPARATOR_PARAMS` (format `redirect=…{url}`).

### 2) Awin ensuite

PR #62 pointait **Chateaunet** via Awin. Au recheck **2026-12-29**, Affilitizer le marque **inactif** (retiré Awin fin fév. 2026). Ne pas candidater en partant du principe que le programme est encore ouvert : vérifier l’inventaire Awin le jour J. Autres pistes Awin (ex. Lavinia) restent **à vérifier** via listings agrégateurs.

Étapes typiques indiquées sur les pages publiques d’inscription éditeur Awin (ex. `ui.awin.com/publisher-signup`) :

1. Inscription publisher (région, type de promo, URL de l’espace promo).
2. Dépôt de vérification remboursable si demandé par le formulaire.
3. Une fois le réseau accepté : **Join Programme** sur chaque annonceur ; attendre l’approbation marchand.
4. Générer le deep link / creatives ; configurer `redirect=https://…{url}` (souvent `awin1.com/cread.php?…&ued={url}` — **IDs fictifs uniquement** dans les exemples ci-dessous).

### Amazon (parallèle)

Inscription séparée au programme **Amazon Partenaires** ; renseigner seulement `AFFILIATE_AMAZON_TAG` (ex. tag de tracking Associates).

---

## 4. Configuration

| Variable | Où | Rôle |
|---|---|---|
| `AFFILIATE_AMAZON_TAG` | Secret GitHub Actions (`android-ci.yml`, `release-play.yml`) **et** `local.properties` / env Gradle via `secret()` | Tag Associates ? `tag=` sur les URLs Amazon |
| `AFFILIATE_COMPARATOR_PARAMS` | Idem | Spec multi-retailers (voir formats) |

Injection : `composeApp/build.gradle.kts` ? `BuildConfig` ? `Features.android.kt` ? `AffiliateConfig.fromFeatures()`.

### Formats (`AFFILIATE_COMPARATOR_PARAMS`)

Plusieurs entrées séparées par `;`. Clé = `PriceRetailer.key` (minuscules).

1. **Paramètre query** — ajouté à l’URL de destination  
   `retailer:param=value`  
   Ex. : `vinatis:utm_source=vincent-demo`

2. **Redirect https** — enveloppe la destination (déjà paramétrée) ; `{url}` = destination **percent-encodée**  
   `retailer:redirect=https://…{url}`  
   Ex. : `1jour1vin:redirect=https://track.example.com/click?url={url}`

Exemple **factice** (ne pas committer de vrais IDs) :

```properties
AFFILIATE_AMAZON_TAG=vincent-demo-21
AFFILIATE_COMPARATOR_PARAMS=1jour1vin:redirect=https://track.example.com/click?url={url};le-petit-ballon:redirect=https://track.example.com/click?u={url};vinatis:utm_source=vincent-demo;wine-searcher:ref=demo-ws;chateaunet:redirect=https://www.awin1.com/cread.php?awinmid=99999&awinaffid=00000&ued={url}
```

Plusieurs paires pour le **même** retailer sont OK (`vinatis:utm_source=…;vinatis:redirect=https://…{url}`) : les params s’appliquent à la destination **avant** le wrap redirect.

### Règles du parseur (à connaître)

| Règle | Comportement |
|---|---|
| https only | Template `redirect` rejeté s’il ne commence pas par `https://` (http ? URL directe) |
| `{url}` obligatoire | Sans le placeholder ? redirect ignoré |
| `;` dans une valeur | **Casse** le split d’entrées — interdire `;` dans param ou template |
| Premier `=` | Sépare nom et valeur ; le reste de la valeur peut contenir d’autres `=` (URLs Awin OK) |
| Retailer inconnu / valeur vide | Entrée ignorée |
| Spec vide | URLs propres, `affiliated = false` |

Référence tests : `PriceCompareLinksTest` (`configuredAffiliateParamsAreAppended`, `redirectTemplateWrapsEncodedHttpsDestination`, `redirectTemplateRejectsNonHttpsAndMissingPlaceholder`).

---

## 5. Tester un lien · libellé · nouveau retailer

### Tester le tracking

1. Mettre les secrets factices ou réels dans `local.properties` (jamais commités).
2. Rebuild debug (`:composeApp:assembleDebug` ou run IDE) pour régénérer `BuildConfig`.
3. Ouvrir une fiche bouteille ? caviste affilié ? long-press / partager l’URL ou inspecter via log / proxy.
4. Vérifier :
   - présence du query param **ou** host de tracking + destination encodée dans `{url}` ;
   - pastille **« Lien affilié »** sur le chip ;
   - clic comptabilisé dans le dashboard Affilae / Awin / Amazon (délai réseau variable).
5. Contrôle négatif : sans secret ? pas de pastille, URL = domaine marchand uniquement.

### Ajouter un retailer

1. Entrée `PriceRetailer` (`key`, `label`, `role`, `priority`, `quickBuy` si besoin).
2. Branche `when` dans `PriceCompareUrlBuilder.url` avec une URL de recherche **vérifiée en live**.
3. Étendre `PriceCompareLinksTest` (URL propre + clé dans `affiliateKeysCoverAllRetailers`).
4. Pas d’ID d’affiliation dans le code : uniquement via secrets une fois le programme approuvé.

---

## 6. Avertissement sécurité

- **Ne jamais committer** de vrais tags / awinaffid / liens Affilae.
- Les valeurs passent dans `BuildConfig` ? **extractibles de l’APK** publié. Ce ne sont pas des secrets au sens « non publics » une fois l’app en production ; les secrets GitHub servent surtout à ne pas les mettre dans git et à différencier debug / release.
- Rotation : si un ID a fuité dans un commit, le régénérer côté réseau et mettre à jour le secret CI.
