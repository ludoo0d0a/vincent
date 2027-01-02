# ML Kit e2e OCR scores

- Engine primary: `play-services-mlkit-text-recognition:19.0.1`
- Source run: `https://github.com/ludoo0d0a/vincent/actions/runs/53309484410 (commit 4025ffe; e2e failed on catalog_top1 for sequence:louviere and sequence:lestage-close)`
- Required fields: **60/110** correct
- Optional fields: **37/116** found
- Mean field CER (lowercase, accents kept): **0.3421**
- Mean document CER of raw OCR vs joined expected strings: **2.8583**
- Field status: `correct` / `wrong` / `missing` / `optional-missing` / `not-printed`
- CER: raw ML Kit text vs expected field strings; lowercase; accents kept (strip-accent CER in JSON)

## Totals by group

| Group | Images | Required | Optional | Mean field CER (accents kept) | Mean doc CER |
|---|---:|---:|---:|---:|---:|
| bottle01-09 | 15 | 30/46 | 2/10 | 0.1781 | 1.3316 |
| louviere | 11 | 7/16 | 3/15 | 0.3864 | 8.5056 |
| lestage | 17 | 11/23 | 3/19 | 0.3799 | 2.5179 |
| raw | 34 | 12/25 | 29/72 | 0.3823 | 1.8650 |

## Per image

| Image | Group | OCR lines (raw) | domain | appellation | vintage | cuvee | grape | producer | req | field CER |
|---|---|---|---|---|---|---|---|---|---:|---:|
| `bottle01-pecoulas-viognier.jpg` | bottle01-09 | VIOGNIER / COTEAUX I DE L'ARDECHE / INDICATION GEOGRAPHIQOE PROTECEE / DOMAINE DE / ecoulal / Mis en bouteille à la propriété par Eldin pere et ils | correct<br>exp=`Domaine de Pécoulas`<br>got=`DOMAINE DE ecoulal` | correct<br>exp=`Coteaux de l'Ardèche`<br>got=`Ardèche` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`INDICATION GEOGRAPHIQOE PROTECEE` | correct<br>exp=`Viognier`<br>got=`Viognier` | not-printed<br>exp=`—`<br>got=`—` | 3/3 | 0.1202 |
| `bottle02-pecoulas-chardonnay.jpg` | bottle01-09 | DOMA AINE / PECOULA / DE / COTEAUX DE L / L'ARDÈCHE / INDICATION GÉOGRAPHIQUE PROTÉGÉE … (8 lines) | wrong<br>exp=`Domaine de Pecoulas`<br>got=`DOMA AINE` | correct<br>exp=`Coteaux de l'Ardèche`<br>got=`Ardèche` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`Charden` | missing<br>exp=`Chardonnay`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | 1/3 | 0.2895 |
| `bottle03-lablachere-trias-cevenol.jpg` | bottle01-09 | CAVE / DEablachee / VIOGNIER / ARDÈCHE / hiss | correct<br>exp=`Cave de Lablachère`<br>got=`CAVE DEablachee` | correct<br>exp=`Ardèche`<br>got=`Ardèche` | not-printed<br>exp=`—`<br>got=`—` | wrong<br>exp=`Trias Cévenol`<br>got=`hiss` | correct<br>exp=`Viognier`<br>got=`Viognier` | not-printed<br>exp=`—`<br>got=`—` | 3/3 | 0.2756 |
| `bottle04-sieur-darques-chardo.jpg` | bottle01-09 | Charde / SANS SULFTES / AJOUTÉS / CHARDONNAY / PAYS D'00 / NOIDATIOl 6E OBRAPHOUE … (7 lines) | wrong<br>exp=`Sieur d'Arques`<br>got=`SIEUR D'AROIEA` | missing<br>exp=`Pays d'Oc`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | wrong<br>exp=`Chardo`<br>got=`Charde` | correct<br>exp=`Chardonnay`<br>got=`Chardonnay` | not-printed<br>exp=`—`<br>got=`—` | 1/3 | 0.1091 |
| `bottle05-la-javeline-touraine.jpg` | bottle01-09 | 2024 / SAUVIGNON / TOURA WNE | not-printed<br>exp=`—`<br>got=`SAUVIGNON` | missing<br>exp=`Touraine`<br>got=`—` | correct<br>exp=`2024`<br>got=`2024` | wrong<br>exp=`La Javeline`<br>got=`TOURA WNE` | correct<br>exp=`Sauvignon`<br>got=`Sauvignon Blanc` | not-printed<br>exp=`—`<br>got=`—` | 1/2 | 0.2443 |
| `bottle06-rebmann-pinot-gris.jpg` | bottle01-09 | EE MA A / PINOT GRIS / VIN D'ALSACE / Appellation ndOrigine Protégee / 2024 | wrong<br>exp=`Rebmann`<br>got=`VIN D'ALSACE` | correct<br>exp=`Alsace`<br>got=`Alsace` | correct<br>exp=`2024`<br>got=`2024` | not-printed<br>exp=`—`<br>got=`EE MA A` | correct<br>exp=`Pinot Gris`<br>got=`Pinot Gris` | not-printed<br>exp=`—`<br>got=`—` | 3/4 | 0.1429 |
| `bottle07-alma-cersius-eclatant.jpg` | bottle01-09 | Eclalant / StRAH GRENACHE ALICANTE / 2015 / ALMA CERSIUS / CoTEAUX DI BÉZIERS | wrong<br>exp=`Alma Cersius`<br>got=`CoTEAUX DI BÉZIERS` | missing<br>exp=`Coteaux de Béziers`<br>got=`—` | correct<br>exp=`2015`<br>got=`2015` | correct<br>exp=`EclaTant`<br>got=`Eclalant` | wrong<br>exp=`Syrah, Grenache, Alicante`<br>got=`Grenache, Alicante` | not-printed<br>exp=`—`<br>got=`—` | 2/5 | 0.0601 |
| `bottle08-ravasqueira-reserva.jpg` | bottle01-09 | RAVAS SQJEIRA / DESDE 1943 / RESERVE / DA FA / AMILIA / VINHO REGIONAL … (9 lines) | wrong<br>exp=`Ravasqueira`<br>got=`VINHO REGIONAL` | missing<br>exp=`Vinho Regional Alentejano`<br>got=`—` | correct<br>exp=`2021`<br>got=`2021` | wrong<br>exp=`Reserva da Família`<br>got=`RAVAS SQJEIRA` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | 1/3 | 0.2076 |
| `bottle09-chateau-la-louviere.jpg` | bottle01-09 | 2024 / CHẤTEAU, / LOUV. IÈRE / PESSAC-LE ÉOGNAN / Grand Vin de BordeatuN / TAMILLE ANDRE LURTON | wrong<br>exp=`Château La Louvière`<br>got=`PESSAC-LE ÉOGNAN` | missing<br>exp=`Pessac-Léognan`<br>got=`—` | correct<br>exp=`2024`<br>got=`2024` | not-printed<br>exp=`—`<br>got=`LOUV. IÈRE` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | 1/3 | 0.1704 |
| `group01-pecoulas-lablachere.jpg#bottle1` | bottle01-09 | VIOGNIER / CoTEAUX DE E L'ARDBCHE / INDICATION GEOGRAPHICOE E PROTEGEE / DOMAINE DE / coulas / Mis en bouteille à la propriété par Eldin pere et fils | correct<br>exp=`Domaine de Pécoulas`<br>got=`DOMAINE DE coulas` | correct<br>exp=`Coteaux de l'Ardèche`<br>got=`Ardèche` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`INDICATION GEOGRAPHICOE E PROTEGEE` | correct<br>exp=`Viognier`<br>got=`Viognier` | not-printed<br>exp=`—`<br>got=`—` | 3/3 | 0.1026 |
| `group01-pecoulas-lablachere.jpg#bottle2` | bottle01-09 | DOMAINE / PECOULAS / DE / COTEAUX DE L'ARDÈCHE / ( DE L / INDICATION GÉOGRAPHIQUE PROTÉGEE … (8 lines) | correct<br>exp=`Domaine de Pecoulas`<br>got=`DOMAINE PECOULAS` | correct<br>exp=`Coteaux de l'Ardèche`<br>got=`Coteaux de l'Ardèche` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`Charden` | missing<br>exp=`Chardonnay`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | 2/3 | 0.2211 |
| `group01-pecoulas-lablachere.jpg#bottle3` | bottle01-09 | CAVE DE) / VIOGNIER / ARDÈCHE | wrong<br>exp=`Cave de Lablachère`<br>got=`CAVE DE) VIOGNIER` | correct<br>exp=`Ardèche`<br>got=`Ardèche` | not-printed<br>exp=`—`<br>got=`—` | optional-missing<br>exp=`Trias Cévenol`<br>got=`—` | correct<br>exp=`Viognier`<br>got=`Viognier` | not-printed<br>exp=`—`<br>got=`—` | 2/2 | 0.3504 |
| `group02-sieur-darques-javeline-rebmann.jpg#bottle4` | bottle01-09 | Chando / SANS SULFITES AIoUTES / CHARDONNAY / PAYS D'OC / KOiDATION 6E00RAPUES / SIEUR D'AROLEA | wrong<br>exp=`Sieur d'Arques`<br>got=`SANS SULFITES AIoUTES` | correct<br>exp=`Pays d'Oc`<br>got=`Pays d'Oc` | not-printed<br>exp=`—`<br>got=`—` | wrong<br>exp=`Chardo`<br>got=`Chando` | correct<br>exp=`Chardonnay`<br>got=`Chardonnay` | not-printed<br>exp=`—`<br>got=`—` | 2/3 | 0.0536 |
| `group02-sieur-darques-javeline-rebmann.jpg#bottle5` | bottle01-09 | 2024 / SAUViGNON / TOURAINE | not-printed<br>exp=`—`<br>got=`SAUViGNON` | correct<br>exp=`Touraine`<br>got=`Touraine` | correct<br>exp=`2024`<br>got=`2024` | optional-missing<br>exp=`La Javeline`<br>got=`—` | correct<br>exp=`Sauvignon`<br>got=`Sauvignon Blanc` | not-printed<br>exp=`—`<br>got=`—` | 2/2 | 0.1818 |
| `group02-sieur-darques-javeline-rebmann.jpg#bottle6` | bottle01-09 | EE M A N / MA / PINOT GRIS / VIN D'ALSACE / Appellation d'Origine Protégée / 2024 | wrong<br>exp=`Rebmann`<br>got=`VIN D'ALSACE` | correct<br>exp=`Alsace`<br>got=`Alsace` | correct<br>exp=`2024`<br>got=`2024` | not-printed<br>exp=`—`<br>got=`EE M A N` | correct<br>exp=`Pinot Gris`<br>got=`Pinot Gris` | not-printed<br>exp=`—`<br>got=`—` | 3/4 | 0.1429 |
| `louviere-v01-front-left30.jpg` | louviere | L4 LO / PESSAC / FAMILL4 | wrong<br>exp=`Château La Louvière`<br>got=`PESSAC` | optional-missing<br>exp=`Pessac-Léognan`<br>got=`—` | optional-missing<br>exp=`2024`<br>got=`—` | not-printed<br>exp=`—`<br>got=`L4 LO` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | 0/0 | 0.7212 |
| `louviere-v02-front.jpg` | louviere | 2024 / CHẬTEAU / LA LOIIVIE / PESSAC-LEEOGN NAN / Grand a de / FAMALLE ANDRÉ h | wrong<br>exp=`Château La Louvière`<br>got=`LA LOIIVIE` | missing<br>exp=`Pessac-Léognan`<br>got=`—` | correct<br>exp=`2024`<br>got=`2024` | not-printed<br>exp=`—`<br>got=`PESSAC-LEEOGN NAN` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | 1/3 | 0.1767 |
| `louviere-v03-front-right30.jpg` | louviere | 2024 / EAU / UVÈRE / ciOGHA / Bordeaux | wrong<br>exp=`Château La Louvière`<br>got=`ciOGHA` | wrong<br>exp=`Pessac-Léognan`<br>got=`Bordeaux` | correct<br>exp=`2024`<br>got=`2024` | not-printed<br>exp=`—`<br>got=`UVÈRE` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | 1/1 | 0.5013 |
| `louviere-v04-side.jpg` | louviere | Chắtenu etl / History / nbkenu / Histuri | wrong<br>exp=`Château La Louvière`<br>got=`nbkenu` | optional-missing<br>exp=`Pessac-Léognan`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`Chắtenu etl` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | 0/0 | 0.6823 |
| `louviere-v05-back-left.jpg` | louviere | Grand / Château emblème de Pessac-Léognan / raisonnée. Élevage en barriques de chêt / Historique, Vi ignobles de Merlot et Caberner Su / INGREDIENTS / NUTAITION / E (100 ml): 309 KJ/ 75 kcal … (31 lines) | wrong<br>exp=`Château La Louvière`<br>got=`Château emblème de Pessac-Léognan` | correct<br>exp=`Pessac-Léognan`<br>got=`Pessac-Léognan` | missing<br>exp=`2024`<br>got=`—` | not-printed<br>exp=`—`<br>got=`Historic Monument. Vineyards of Merlot u C` | not-printed<br>exp=`—`<br>got=`Merlot` | not-printed<br>exp=`—`<br>got=`—` | 0/2 | 0.2412 |
| `louviere-v06-back.jpg` | louviere | LA LOUVIÈRE / CHẤTEAU / Grand Vin de Bordeaux / Aleau enblème de Pessac-Léognan depuis 1799. Classé Monument / Tasomnée. Đlev age en barriques de chêne français, en demi-muids et / istoigueVignobles de Merlot et Cabernet Sauvignon en culture … (34 lines) | wrong<br>exp=`Château La Louvière`<br>got=`Domaine familial et V ignoble Engagé` | correct<br>exp=`Pessac-Léognan`<br>got=`Pessac-Léognan` | correct<br>exp=`2024`<br>got=`2024` | not-printed<br>exp=`—`<br>got=`Histoi Monument Viney ards of Merlot and Cabernet Sauvignon` | not-printed<br>exp=`—`<br>got=`Cabernet Sauvignon, Sauvignon Blanc, Merlot` | not-printed<br>exp=`—`<br>got=`—` | 2/3 | 0.1754 |
| `louviere-v07-back-right.jpg` | louviere | tirdeaux / puis 1799,Classé Monument / tnet SauvYgnon en culture / keneIrancaiS, ,en demi-muids et / ŠInoe 1799, / ,Classified … (10 lines) | wrong<br>exp=`Château La Louvière`<br>got=`keneIrancaiS, ,en demi-muids et` | optional-missing<br>exp=`Pessac-Léognan`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`3 l338835l0 24 104` | not-printed<br>exp=`—`<br>got=`Sauvignon Blanc` | not-printed<br>exp=`—`<br>got=`—` | 0/0 | 0.6635 |
| `louviere-v08-front-right30.jpg` | louviere | 2024 / NÀTEAU / \VIÈRE / iOGNA AN / Vnde / Bordeaux … (7 lines) | wrong<br>exp=`Château La Louvière`<br>got=`NÀTEAU` | wrong<br>exp=`Pessac-Léognan`<br>got=`Bordeaux` | correct<br>exp=`2024`<br>got=`2024` | not-printed<br>exp=`—`<br>got=`\VIÈRE` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | 1/1 | 0.4662 |
| `louviere-v09-front-left30.jpg` | louviere | 2024 / CHÂTE / LA L OU / PESSAC-L0 / FAMILLE.ANDKE | correct<br>exp=`Château La Louvière`<br>got=`CHÂTE` | optional-missing<br>exp=`Pessac-Léognan`<br>got=`—` | correct<br>exp=`2024`<br>got=`2024` | not-printed<br>exp=`—`<br>got=`LA L OU` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | 0/0 | 0.2769 |
| `louviere-v10-front.jpg` | louviere | 2024 / LA LOUV VIỆRE / CHẮTEAU / PESSAAC-LÉOGNNAN / Grand Vin de. Bordeaux / FAMILLE ANDRE LURTON | wrong<br>exp=`Château La Louvière`<br>got=`PESSAAC-LÉOGNNAN` | wrong<br>exp=`Pessac-Léognan`<br>got=`Bordeaux` | correct<br>exp=`2024`<br>got=`2024` | not-printed<br>exp=`—`<br>got=`LA LOUV VIỆRE` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | 1/3 | 0.2406 |
| `lestage-v01-far-front.jpg` | lestage | Ghâteau / ESTTAGE / AGNE-SAIINT-ÉMILION / 2020 / Arthur Yung Vigneron / GRAHD VIN DE BORDEAUX | wrong<br>exp=`Château Lestage`<br>got=`Arthur Yung Vigneron` | wrong<br>exp=`Montagne-Saint-Émilion`<br>got=`Bordeaux` | correct<br>exp=`2020`<br>got=`2020` | not-printed<br>exp=`—`<br>got=`ESTTAGE` | not-printed<br>exp=`—`<br>got=`Sémillon` | wrong<br>exp=`Arthur Yung Vigneron`<br>got=`Arthur Yung Vigneron` | 1/2 | 0.1235 |
| `lestage-v02-far-front-right60.jpg` | lestage | — | optional-missing<br>exp=`Château Lestage`<br>got=`—` | optional-missing<br>exp=`Montagne-Saint-Émilion`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`—` | 0/0 | 1.0000 |
| `lestage-v03-far-back-left.jpg` | lestage | LES! / MONTA CNE5 / APPELLA7/ON MONTACNE / Arthar ans / CRA No IN DE / 4%10 … (12 lines) | correct<br>exp=`Château Lestage`<br>got=`CHÂTEAU LESTAGE PRODb` | optional-missing<br>exp=`Montagne-Saint-Émilion`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`LES!` | not-printed<br>exp=`—`<br>got=`—` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`CHÂTEAU LESTAGE PRODb` | 0/0 | 0.3970 |
| `lestage-v04-far-back.jpg` | lestage | Ghateau / LES!TAGE / APPELLATIoN MONTAGNE-SAINT-ÉMILION CONTRÔLÉE / MONTAGNES ATNT-ÉMILION / Arthur Yung Vigneron / CHÂTEAU LESTAGE SCEA LESTAGE MONTAGNE … (12 lines) | correct<br>exp=`Château Lestage`<br>got=`CHÂTEAU LESTAGE SCEA LESTAGE MONTAGNE` | wrong<br>exp=`Montagne-Saint-Émilion`<br>got=`Montagny` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`Sémillon` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`CHÂTEAU LESTAGE SCEA LESTAGE MONTAGNE` | 1/2 | 0.0000 |
| `lestage-v05-far-back-right60.jpg` | lestage | eneron / wowTAcNE | wrong<br>exp=`Château Lestage`<br>got=`wowTAcNE` | optional-missing<br>exp=`Montagne-Saint-Émilion`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`eneron` | not-printed<br>exp=`—`<br>got=`—` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`wowTAcNE` | 0/0 | 0.9556 |
| `lestage-v06-far-front-left30.jpg` | lestage | LE / ESTI / MONTAAGNE-5 / Arthur / GRAND VIN DE | wrong<br>exp=`Château Lestage`<br>got=`MONTAAGNE-5` | optional-missing<br>exp=`Montagne-Saint-Émilion`<br>got=`—` | missing<br>exp=`2020`<br>got=`—` | not-printed<br>exp=`—`<br>got=`ESTI` | not-printed<br>exp=`—`<br>got=`—` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`MONTAAGNE-5` | 0/1 | 0.7114 |
| `lestage-v07-close-front.jpg` | lestage | Gháteau / LESTA / MONTAGNNE-SAINTT-ÉMILION / 2020 / Arthur Yung Vigneron / GRAND VI IN DE BO ORDEAUX | wrong<br>exp=`Château Lestage`<br>got=`MONTAGNNE-SAINTT-ÉMILION` | wrong<br>exp=`Montagne-Saint-Émilion`<br>got=`Bordeaux` | correct<br>exp=`2020`<br>got=`2020` | not-printed<br>exp=`—`<br>got=`LESTA` | not-printed<br>exp=`—`<br>got=`Sémillon` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`MONTAGNNE-SAINTT-ÉMILION` | 1/3 | 0.1061 |
| `lestage-v08-close-side.jpg` | lestage | — | optional-missing<br>exp=`Château Lestage`<br>got=`—` | optional-missing<br>exp=`Montagne-Saint-Émilion`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`—` | 0/0 | 1.0000 |
| `lestage-v09-close-back-left.jpg` | lestage | Gtead / LESTA / MONTA GNE SAINI / APPELLATION / MONTAGNE-SAINT-EM / Vig … (14 lines) | wrong<br>exp=`Château Lestage`<br>got=`CHÂTEAU LES TAGE SCEA LES TA` | wrong<br>exp=`Montagne-Saint-Émilion`<br>got=`Montagny` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`CÔNTIENT DES SULFITES -CONI` | not-printed<br>exp=`—`<br>got=`—` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`CHÂTEAU LES TAGE SCEA LES TA` | 0/0 | 0.2313 |
| `lestage-v10-close-back.jpg` | lestage | Ghateau / LESTAGI / MONTAG / APPELLATION / AGNE SATNT- ÉMIL / MONTAGNE-SAINT-ÉMILION CONT … (15 lines) | correct<br>exp=`Château Lestage`<br>got=`CHATEAU LESTAGE SCEA LESTA AGE MON TAS` | correct<br>exp=`Montagne-Saint-Émilion`<br>got=`Montagne-Saint-Emilion` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`MONTAGNE-SAINT-ÉMILION CONT` | not-printed<br>exp=`—`<br>got=`Sémillon` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`CHATEAU LESTAGE SCEA LESTA AGE MON TAS` | 1/1 | 0.0222 |
| `lestage-v11-close-back-right.jpg` | lestage | Ghoteauu / STAG GE / RSAINT-E / CNESAINT- / -EMILION CONTRÔLÉE / ÉMILIoN … (15 lines) | wrong<br>exp=`Château Lestage`<br>got=`CHATEAU PAR LESTAGE MONTAGNE` | correct<br>exp=`Montagne-Saint-Émilion`<br>got=`Saint-Emilion` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`STAG GE` | not-printed<br>exp=`—`<br>got=`Sémillon` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`CHATEAU PAR LESTAGE MONTAGNE` | 0/0 | 0.3793 |
| `lestage-v12-close-front-left30.jpg` | lestage | LESI / MONTA CNESA / ORAND | wrong<br>exp=`Château Lestage`<br>got=`MONTA CNESA` | optional-missing<br>exp=`Montagne-Saint-Émilion`<br>got=`—` | optional-missing<br>exp=`2020`<br>got=`—` | not-printed<br>exp=`—`<br>got=`LESI` | not-printed<br>exp=`—`<br>got=`—` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`MONTA CNESA` | 0/0 | 0.8223 |
| `lestage-v13-close-front.jpg` | lestage | Gháteaa / STA / MONTAGNE-SAINTT-EMILION / LES AGE / 2020 / Arthur Yung Vigneron … (7 lines) | correct<br>exp=`Château Lestage`<br>got=`STA` | wrong<br>exp=`Montagne-Saint-Émilion`<br>got=`Montagny` | correct<br>exp=`2020`<br>got=`2020` | not-printed<br>exp=`—`<br>got=`LES AGE` | not-printed<br>exp=`—`<br>got=`Sémillon` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`STA` | 2/3 | 0.1561 |
| `lestage-v14-far-front.jpg` | lestage | Gháteau / LES STA GE / MONTAGN NE-SAINT-E EMILION / 2020 / Arthur Yung Vigneron / GRAND VIN DE BORD EAUX | wrong<br>exp=`Château Lestage`<br>got=`Arthur Yung Vigneron` | wrong<br>exp=`Montagne-Saint-Émilion`<br>got=`Montagny` | correct<br>exp=`2020`<br>got=`2020` | not-printed<br>exp=`—`<br>got=`LES STA GE` | not-printed<br>exp=`—`<br>got=`Sémillon` | wrong<br>exp=`Arthur Yung Vigneron`<br>got=`Arthur Yung Vigneron` | 1/3 | 0.1568 |
| `lestage-v15-top-down-capsule.jpg` | lestage | COLTANT / SPUE / DD / FRANGARe / La B0 / BC | not-printed<br>exp=`—`<br>got=`FRANGARe` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`COLTANT` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | 0/2 | — |
| `raw/group01-pecoulas-lablachere.jpg#bottle1` | raw | VIOGNIER / CoTEAUX DE L'ARDECHE / vGEoGRABICO / INDICATION / DOMAINE DE / coulas … (8 lines) | correct<br>exp=`Domaine de Pécoulas`<br>got=`DOMAINE DE coulas` | correct<br>exp=`Coteaux de l'Ardèche`<br>got=`Coteaux de l'Ardèche` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`vGEoGRABICO` | correct<br>exp=`Viognier`<br>got=`Viognier` | not-printed<br>exp=`—`<br>got=`—` | 1/1 | 0.0693 |
| `raw/group01-pecoulas-lablachere.jpg#bottle2` | raw | DOMAINE / DE / PEC CoULAS / COTEAUX DE L'ARDÈCHE / HQUE PROTEGÉE / INDICATION … (8 lines) | correct<br>exp=`Domaine de Pecoulas`<br>got=`DOMAINE DE PEC CoULAS` | correct<br>exp=`Coteaux de l'Ardèche`<br>got=`Coteaux de l'Ardèche` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`Chadenu` | optional-missing<br>exp=`Chardonnay`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | 1/1 | 0.2702 |
| `raw/group01-pecoulas-lablachere.jpg#bottle3` | raw | CAVE / VIOGNIER / ARDÈCHE / iss | wrong<br>exp=`Cave de Lablachère`<br>got=`CAVE VIOGNIER` | correct<br>exp=`Ardèche`<br>got=`Ardèche` | not-printed<br>exp=`—`<br>got=`—` | optional-missing<br>exp=`Trias Cévenol`<br>got=`—` | correct<br>exp=`Viognier`<br>got=`Viognier` | not-printed<br>exp=`—`<br>got=`—` | 0/0 | 0.3729 |
| `raw/group02-sieur-darques-javeline-rebmann.jpg#bottle4` | raw | SIEUR D ARQUR / Chando / SANS SULFITES AJOUTÉS / CHARDONNAY / oiDATI / PAYS DOo | wrong<br>exp=`Sieur d'Arques`<br>got=`SANS SULFITES AJOUTÉS` | optional-missing<br>exp=`Pays d'Oc`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | wrong<br>exp=`Chardo`<br>got=`Chando` | correct<br>exp=`Chardonnay`<br>got=`Chardonnay` | not-printed<br>exp=`—`<br>got=`—` | 0/0 | 0.1091 |
| `raw/group02-sieur-darques-javeline-rebmann.jpg#bottle5` | raw | 2024 / SAUVIGNON / TOURAINE | not-printed<br>exp=`—`<br>got=`SAUVIGNON` | correct<br>exp=`Touraine`<br>got=`Touraine` | correct<br>exp=`2024`<br>got=`2024` | optional-missing<br>exp=`La Javeline`<br>got=`—` | correct<br>exp=`Sauvignon`<br>got=`Sauvignon Blanc` | not-printed<br>exp=`—`<br>got=`—` | 0/0 | 0.1818 |
| `raw/group02-sieur-darques-javeline-rebmann.jpg#bottle6` | raw | O'UNE SPLONA / S / ALE / ONNE / MA AN / PINOT GRIS … (9 lines) | wrong<br>exp=`Rebmann`<br>got=`VIN D'ALSACE` | correct<br>exp=`Alsace`<br>got=`Alsace` | correct<br>exp=`2024`<br>got=`2024` | not-printed<br>exp=`—`<br>got=`MA AN` | correct<br>exp=`Pinot Gris`<br>got=`Pinot Gris` | not-printed<br>exp=`—`<br>got=`—` | 0/1 | 0.1429 |
| `raw/bottle07-alma-cersius-eclatant.jpg` | raw | Eclal'ant / SrRAH GRENACHE ALICANTE Q / 2015 / ALMA CERSIUS / COTEAUX DE BE ZIERS | wrong<br>exp=`Alma Cersius`<br>got=`COTEAUX DE BE ZIERS` | missing<br>exp=`Coteaux de Béziers`<br>got=`—` | correct<br>exp=`2015`<br>got=`2015` | correct<br>exp=`EclaTant`<br>got=`Eclal'ant` | wrong<br>exp=`Syrah, Grenache, Alicante`<br>got=`Grenache, Alicante` | not-printed<br>exp=`—`<br>got=`—` | 2/5 | 0.0962 |
| `raw/bottle08-ravasqueira-reserva.jpg` | raw | RAVAS SQUEIRA / DESDE 1943 / RESERV / DA F FAMÍLIA / VINHO REGIONAL ALENTEJANO / 2021 … (7 lines) | correct<br>exp=`Ravasqueira`<br>got=`RAVAS SQUEIRA` | missing<br>exp=`Vinho Regional Alentejano`<br>got=`—` | correct<br>exp=`2021`<br>got=`2021` | wrong<br>exp=`Reserva da Família`<br>got=`VINHO REGIONAL ALENTEJANO` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | 2/3 | 0.1010 |
| `raw/bottle09-chateau-la-louviere.jpg` | raw | 16:59 / X / 2024 / CHẤTEAU, / LA LOUVIỆRE / PESSAC-LÉOGNAN … (15 lines) | wrong<br>exp=`Château La Louvière`<br>got=`Domaine Appellation Cuvée Cépage` | correct<br>exp=`Pessac-Léognan`<br>got=`Pessac-Léognan` | correct<br>exp=`2024`<br>got=`2024` | not-printed<br>exp=`—`<br>got=`LA LOUVIỆRE` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | 2/3 | 0.0702 |
| `raw/louviere-v01-front-left30.jpg` | raw | NDRE LURTO / 90 / CHÂ / LA Lol / PESSAC | correct<br>exp=`Château La Louvière`<br>got=`CHÂ` | optional-missing<br>exp=`Pessac-Léognan`<br>got=`—` | optional-missing<br>exp=`2024`<br>got=`—` | not-printed<br>exp=`—`<br>got=`LA Lol` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | 0/0 | 0.7224 |
| `raw/louviere-v02-front.jpg` | raw | LURTON / 2024 / LA LoUVỆ / CHẬTEAU / PESSAC LEOGNAN / Grand Vn … (7 lines) | wrong<br>exp=`Château La Louvière`<br>got=`PESSAC LEOGNAN` | correct<br>exp=`Pessac-Léognan`<br>got=`Pessac-Léognan` | correct<br>exp=`2024`<br>got=`2024` | not-printed<br>exp=`—`<br>got=`LA LoUVỆ` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | 0/1 | 0.2581 |
| `raw/louviere-v03-front-right30.jpg` | raw | 2024 / ON / HATENU / AND / TÈRE / BordeaUN | wrong<br>exp=`Château La Louvière`<br>got=`TÈRE` | wrong<br>exp=`Pessac-Léognan`<br>got=`Bordeaux` | correct<br>exp=`2024`<br>got=`2024` | not-printed<br>exp=`—`<br>got=`HATENU` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | 0/0 | 0.4724 |
| `raw/louviere-v04-side.jpg` | raw | LA LOUV / ANDRE LỰ | wrong<br>exp=`Château La Louvière`<br>got=`ANDRE LỰ` | optional-missing<br>exp=`Pessac-Léognan`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`LA LOUV` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | 0/0 | 0.9286 |
| `raw/louviere-v05-back-left.jpg` | raw | LOUVIERE / DAE LURTON / CHÂTEAU / LA LO/VIỆR / Grand liBnk / Château embleobles de … (28 lines) | wrong<br>exp=`Château La Louvière`<br>got=`CHÂTEAU LA LO/VIỆR` | optional-missing<br>exp=`Pessac-Léognan`<br>got=`—` | correct<br>exp=`2024`<br>got=`2024` | not-printed<br>exp=`—`<br>got=`E(00 n S09WI75 kal ESSACLO` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | 0/0 | 0.1892 |
| `raw/louviere-v06-back.jpg` | raw | IERE / UTON / LA LOUVIÈRE / CHẤTEAU, / Grand Vin de Bordeaux / enbkme de Pess … (37 lines) | wrong<br>exp=`Château La Louvière`<br>got=`Domaine familial et Vignoble Engagé` | correct<br>exp=`Pessac-Léognan`<br>got=`Pessac-Léognan` | correct<br>exp=`2024`<br>got=`2024` | not-printed<br>exp=`—`<br>got=`IERE` | not-printed<br>exp=`—`<br>got=`Cabernet Sauvignon, Sauvignon Blanc, Merlot` | not-printed<br>exp=`—`<br>got=`—` | 0/0 | 0.1228 |
| `raw/louviere-v07-back-right.jpg` | raw | ERE / rdeaux / Monum / ument / en cultur / demi-uids et … (10 lines) | wrong<br>exp=`Château La Louvière`<br>got=`rdeaux` | wrong<br>exp=`Pessac-Léognan`<br>got=`Bordeaux` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`ERE` | not-printed<br>exp=`—`<br>got=`Sauvignon Blanc` | not-printed<br>exp=`—`<br>got=`—` | 0/0 | 0.6898 |
| `raw/louviere-v08-front-right30.jpg` | raw | 2024 / WÀTEAU / ÈRE / c1i0GNAN / ANDRE / Bordeaux | wrong<br>exp=`Château La Louvière`<br>got=`c1i0GNAN` | wrong<br>exp=`Pessac-Léognan`<br>got=`Bordeaux` | correct<br>exp=`2024`<br>got=`2024` | not-printed<br>exp=`—`<br>got=`WÀTEAU` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | 0/0 | 0.4599 |
| `raw/louviere-v09-front-left30.jpg` | raw | .2024 / CHẬTE / LA LOUV / PESSAC-LFO / FAMILLE ANDA | wrong<br>exp=`Château La Louvière`<br>got=`PESSAC-LFO` | optional-missing<br>exp=`Pessac-Léognan`<br>got=`—` | correct<br>exp=`2024`<br>got=`2024` | not-printed<br>exp=`—`<br>got=`LA LOUV` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | 0/0 | 0.2356 |
| `raw/louviere-v10-front.jpg` | raw | URTON / 2024 / LA LOUVIÈRE / CHẮTEAU, / PESSAC-LÉOGNAN / Grand Vin de Bordeaux … (7 lines) | wrong<br>exp=`Château La Louvière`<br>got=`URTON` | correct<br>exp=`Pessac-Léognan`<br>got=`Pessac-Léognan` | correct<br>exp=`2024`<br>got=`2024` | not-printed<br>exp=`—`<br>got=`LA LOUVIÈRE` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | 0/1 | 0.1404 |
| `raw/lestage-v01-far-front.jpg` | raw | E LESTAG / Ghâteau / MGHTAGGNE-SAINT-ÉMILION / TAGE / 2020 / rihur Yung Vigeron … (7 lines) | wrong<br>exp=`Château Lestage`<br>got=`Ghâteau` | correct<br>exp=`Montagne-Saint-Émilion`<br>got=`Saint-Emilion` | correct<br>exp=`2020`<br>got=`2020` | not-printed<br>exp=`—`<br>got=`MGHTAGGNE-SAINT-ÉMILION` | not-printed<br>exp=`—`<br>got=`Sémillon` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`Ghâteau` | 0/1 | 0.1716 |
| `raw/lestage-v02-far-front-right60.jpg` | raw | AGE LESTI | optional-missing<br>exp=`Château Lestage`<br>got=`—` | optional-missing<br>exp=`Montagne-Saint-Émilion`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`AGE LESTI` | not-printed<br>exp=`—`<br>got=`—` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`—` | 0/0 | 1.0000 |
| `raw/lestage-v03-far-back-left.jpg` | raw | LESTAGE / TA CNESA / MONTAGN / APPELLATIoNWA / CRANO | correct<br>exp=`Château Lestage`<br>got=`LESTAGE` | wrong<br>exp=`Montagne-Saint-Émilion`<br>got=`Montagny` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`TA CNESA` | not-printed<br>exp=`—`<br>got=`—` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`LESTAGE` | 0/0 | 0.6707 |
| `raw/lestage-v04-far-back.jpg` | raw | TAGE LESI / Ghảteau / LESTAÀGE / ONTAGNESAINT- ÉMILION / ATiONM MONTAGNE SAINT-ÉMILIOON CONTabLEt / Arthur Yune Vignero … (11 lines) | wrong<br>exp=`Château Lestage`<br>got=`TAGE LESI` | correct<br>exp=`Montagne-Saint-Émilion`<br>got=`Montagne-Saint-Emilion` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`LESTAÀGE` | not-printed<br>exp=`—`<br>got=`Sémillon` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`TAGE LESI` | 0/0 | 0.1525 |
| `raw/lestage-v05-far-back-right60.jpg` | raw | ESTAGE | optional-missing<br>exp=`Château Lestage`<br>got=`—` | optional-missing<br>exp=`Montagne-Saint-Émilion`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`ESTAGE` | not-printed<br>exp=`—`<br>got=`—` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`—` | 0/0 | 1.0000 |
| `raw/lestage-v06-far-front-left30.jpg` | raw | AGE 1EST / LEST / MONTAGNE-5A | wrong<br>exp=`Château Lestage`<br>got=`MONTAGNE-5A` | wrong<br>exp=`Montagne-Saint-Émilion`<br>got=`Montagny` | optional-missing<br>exp=`2020`<br>got=`—` | not-printed<br>exp=`—`<br>got=`LEST` | not-printed<br>exp=`—`<br>got=`—` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`MONTAGNE-5A` | 0/0 | 0.8326 |
| `raw/lestage-v07-close-front.jpg` | raw | Gháteau / LES"TA A GE / MONTAGNE-SAINT-ÉMILION / 2020 / Arthur Yung Vigneran / GRAND VIN DE BORDEA UX | wrong<br>exp=`Château Lestage`<br>got=`MONTAGNE-SAINT-ÉMILION` | correct<br>exp=`Montagne-Saint-Émilion`<br>got=`Montagne-Saint-Emilion` | correct<br>exp=`2020`<br>got=`2020` | not-printed<br>exp=`—`<br>got=`LES"TA A GE` | not-printed<br>exp=`—`<br>got=`Sémillon` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`MONTAGNE-SAINT-ÉMILION` | 2/3 | 0.1125 |
| `raw/lestage-v08-close-side.jpg` | raw | — | optional-missing<br>exp=`Château Lestage`<br>got=`—` | optional-missing<br>exp=`Montagne-Saint-Émilion`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`—` | 0/0 | 1.0000 |
| `raw/lestage-v09-close-back-left.jpg` | raw | Ghảteau / LESTẠGE / MONTA GN E +SA INT.ÉMIL I0 / APPELLATION'MONTAGNE-SAINT- EMILION cONTAA / Arthur Yung Vigneron / GRAND VI INDE BORDEA UI … (17 lines) | wrong<br>exp=`Château Lestage`<br>got=`LESTẠGE` | wrong<br>exp=`Montagne-Saint-Émilion`<br>got=`Bordeaux` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`MONTA GN E +SA INT.ÉMIL I0` | not-printed<br>exp=`—`<br>got=`Sémillon` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`LESTẠGE` | 0/0 | 0.0747 |
| `raw/lestage-v10-close-back.jpg` | raw | Gháteau / LESTAGE / MONTAGNE-S AINT-ÉMILION / APPELLATION MONTAGNE-SAINT-ÉMILION C CONTRÕLÉE / Arthur Yung Vigneron / GRAND VIN DE BoRDEA UX … (15 lines) | wrong<br>exp=`Château Lestage`<br>got=`MONTAGNE-S AINT-ÉMILION` | wrong<br>exp=`Montagne-Saint-Émilion`<br>got=`Montagny` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`LESTAGE` | not-printed<br>exp=`—`<br>got=`Sémillon` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`MONTAGNE-S AINT-ÉMILION` | 0/1 | 0.0667 |
| `raw/lestage-v11-close-back-right.jpg` | raw | Ghoteauw / STAGE / ESAINT-ÉMILION / ANESAINT- / -EMILION CONTRÔLÉE / Yung Vigneron … (13 lines) | wrong<br>exp=`Château Lestage`<br>got=`CHATEAU PAR cLA LESTAGGE MONTAGNE` | correct<br>exp=`Montagne-Saint-Émilion`<br>got=`Saint-Emilion` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`STAGE` | not-printed<br>exp=`—`<br>got=`Sémillon` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`CHATEAU PAR cLA LESTAGGE MONTAGNE` | 0/0 | 0.3020 |
| `raw/lestage-v12-close-front-left30.jpg` | raw | LESI / MONTA GNE | wrong<br>exp=`Château Lestage`<br>got=`MONTA GNE` | optional-missing<br>exp=`Montagne-Saint-Émilion`<br>got=`—` | optional-missing<br>exp=`2020`<br>got=`—` | not-printed<br>exp=`—`<br>got=`LESI` | not-printed<br>exp=`—`<br>got=`—` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`MONTA GNE` | 0/0 | 0.9500 |
| `raw/lestage-v13-close-front.jpg` | raw | Gháteaa / LES STAGE / MONTAGNE-SAINT-EMILION / 2020 / Arthur Yung Vigneron / SRAND VIN DE BORDEAUX | wrong<br>exp=`Château Lestage`<br>got=`MONTAGNE-SAINT-EMILION` | correct<br>exp=`Montagne-Saint-Émilion`<br>got=`Montagne-Saint-Emilion` | correct<br>exp=`2020`<br>got=`2020` | not-printed<br>exp=`—`<br>got=`LES STAGE` | not-printed<br>exp=`—`<br>got=`Sémillon` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`MONTAGNE-SAINT-EMILION` | 2/3 | 0.1114 |
| `raw/lestage-v14-far-front.jpg` | raw | LESTAGE / Gháteau / LES STAGE / MONTAGNE-SAlNT-ÉMILION / 2020 / Arthur Yung Vignerat … (7 lines) | wrong<br>exp=`Château Lestage`<br>got=`MONTAGNE-SAlNT-ÉMILION` | wrong<br>exp=`Montagne-Saint-Émilion`<br>got=`Montagny` | correct<br>exp=`2020`<br>got=`2020` | not-printed<br>exp=`—`<br>got=`LES STAGE` | not-printed<br>exp=`—`<br>got=`Sémillon` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`MONTAGNE-SAlNT-ÉMILION` | 0/1 | 0.1197 |
| `raw/lestage-v15-top-down-capsule.jpg` | raw | ECOL,TANT / a BC / 588 | wrong<br>exp=`Château Lestage`<br>got=`a BC` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`ECOL,TANT` | not-printed<br>exp=`—`<br>got=`—` | not-printed<br>exp=`—`<br>got=`—` | 0/0 | 0.8000 |
| `sequence:louviere` | louviere | L4 LO / PESSAC / FAMILL4 / 2024 / CHẬTEAU / LA LOIIVIE … (88 lines) | wrong<br>exp=`Château La Louvière`<br>got=`L4 LO` | wrong<br>exp=`Pessac-Léognan`<br>got=`Bordeaux` | correct<br>exp=`2024`<br>got=`2024` | not-printed<br>exp=`—`<br>got=`Historic Monument. Vineyards of Merlot u C` | not-printed<br>exp=`—`<br>got=`Cabernet Sauvignon, Sauvignon Blanc, Merlot` | not-printed<br>exp=`—`<br>got=`—` | 1/3 | 0.1053 |
| `sequence:lestage-far` | lestage | Ghâteau / ESTTAGE / AGNE-SAIINT-ÉMILION / 2020 / Arthur Yung Vigneron / GRAHD VIN DE BORDEAUX … (35 lines) | correct<br>exp=`Château Lestage`<br>got=`CHÂTEAU LESTAGE PRODb` | wrong<br>exp=`Montagne-Saint-Émilion`<br>got=`Bordeaux` | correct<br>exp=`2020`<br>got=`2020` | not-printed<br>exp=`—`<br>got=`eneron` | not-printed<br>exp=`—`<br>got=`Sémillon` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`CHÂTEAU LESTAGE PRODb` | 2/3 | 0.0000 |
| `sequence:lestage-close` | lestage | Gháteau / LESTA / MONTAGNNE-SAINTT-ÉMILION / 2020 / Arthur Yung Vigneron / GRAND VI IN DE BO ORDEAUX … (51 lines) | wrong<br>exp=`Château Lestage`<br>got=`CHÂTEAU LES TAGE SCEA LES TA` | correct<br>exp=`Montagne-Saint-Émilion`<br>got=`Montagne-Saint-Emilion` | correct<br>exp=`2020`<br>got=`2020` | not-printed<br>exp=`—`<br>got=`LESTA` | not-printed<br>exp=`—`<br>got=`Sémillon` | correct<br>exp=`Arthur Yung Vigneron`<br>got=`CHÂTEAU LES TAGE SCEA LES TA` | 2/3 | 0.0167 |

## Raw ML Kit OCR lines

### `bottle01-pecoulas-viognier.jpg`

```
VIOGNIER
COTEAUX I DE L'ARDECHE
INDICATION GEOGRAPHIQOE PROTECEE
DOMAINE DE
ecoulal
Mis en bouteille à la propriété par Eldin pere et ils
```

### `bottle02-pecoulas-chardonnay.jpg`

```
DOMA AINE
PECOULA
DE
COTEAUX DE L
L'ARDÈCHE
INDICATION GÉOGRAPHIQUE PROTÉGÉE
Charden
PROPRIÉTÉ PAR ELD
```

### `bottle03-lablachere-trias-cevenol.jpg`

```
CAVE
DEablachee
VIOGNIER
ARDÈCHE
hiss
```

### `bottle04-sieur-darques-chardo.jpg`

```
Charde
SANS SULFTES
AJOUTÉS
CHARDONNAY
PAYS D'00
NOIDATIOl 6E OBRAPHOUE
SIEUR D'AROIEA
```

### `bottle05-la-javeline-touraine.jpg`

```
2024
SAUVIGNON
TOURA WNE
```

### `bottle06-rebmann-pinot-gris.jpg`

```
EE MA A
PINOT GRIS
VIN D'ALSACE
Appellation ndOrigine Protégee
2024
```

### `bottle07-alma-cersius-eclatant.jpg`

```
Eclalant
StRAH GRENACHE ALICANTE
2015
ALMA CERSIUS
CoTEAUX DI BÉZIERS
```

### `bottle08-ravasqueira-reserva.jpg`

```
RAVAS SQJEIRA
DESDE 1943
RESERVE
DA FA
AMILIA
VINHO REGIONAL
2021
ALENTEJANO
ESTAT TE B OTTLED
```

### `bottle09-chateau-la-louviere.jpg`

```
2024
CHẤTEAU,
LOUV. IÈRE
PESSAC-LE ÉOGNAN
Grand Vin de BordeatuN
TAMILLE ANDRE LURTON
```

### `group01-pecoulas-lablachere.jpg#bottle1`

```
VIOGNIER
CoTEAUX DE E L'ARDBCHE
INDICATION GEOGRAPHICOE E PROTEGEE
DOMAINE DE
coulas
Mis en bouteille à la propriété par Eldin pere et fils
```

### `group01-pecoulas-lablachere.jpg#bottle2`

```
DOMAINE
PECOULAS
DE
COTEAUX DE L'ARDÈCHE
( DE L
INDICATION GÉOGRAPHIQUE PROTÉGEE
Charden
19UTEILLE A LA PROPRIÉTÉ PAR EL DIN Pns I
```

### `group01-pecoulas-lablachere.jpg#bottle3`

```
CAVE DE)
VIOGNIER
ARDÈCHE
```

### `group02-sieur-darques-javeline-rebmann.jpg#bottle4`

```
Chando
SANS SULFITES AIoUTES
CHARDONNAY
PAYS D'OC
KOiDATION 6E00RAPUES
SIEUR D'AROLEA
```

### `group02-sieur-darques-javeline-rebmann.jpg#bottle5`

```
2024
SAUViGNON
TOURAINE
```

### `group02-sieur-darques-javeline-rebmann.jpg#bottle6`

```
EE M A N
MA
PINOT GRIS
VIN D'ALSACE
Appellation d'Origine Protégée
2024
```

### `louviere-v01-front-left30.jpg`

```
L4 LO
PESSAC
FAMILL4
```

### `louviere-v02-front.jpg`

```
2024
CHẬTEAU
LA LOIIVIE
PESSAC-LEEOGN NAN
Grand a de
FAMALLE ANDRÉ h
```

### `louviere-v03-front-right30.jpg`

```
2024
EAU
UVÈRE
ciOGHA
Bordeaux
```

### `louviere-v04-side.jpg`

```
Chắtenu etl
History
nbkenu
Histuri
```

### `louviere-v05-back-left.jpg`

```
Grand
Château emblème de Pessac-Léognan
raisonnée. Élevage en barriques de chêt
Historique, Vi ignobles de Merlot et Caberner Su
INGREDIENTS / NUTAITION
E (100 ml): 309 KJ/ 75 kcal
LÀ LOUVIERI
R
La
CHẤTEAU
Emblematic Château of the Pessac-L Lgnan s
Historic Monument. Vineyards of Merlot u C
Z0% en amphors.
Domaine familial et
Aged in oak barrels, demi-muids and
Family estate and sustainabe
Under sústainable lar
D'UNE exPLOnA
AUTE
VRONN
CONTAJNS SU0LRINA
INNEHALLER
SIARCZYNY -C
PESSA 1ClEO
APPELLATION PESSACLEOGNA
PRODUIT DE FRANCE PAUOE
2094
FAMILLEANLRE LORT
MIS EN BOUTEILLE AU
- RNDEHODMESS
axcr des cocséye
```

### `louviere-v06-back.jpg`

```
LA LOUVIÈRE
CHẤTEAU
Grand Vin de Bordeaux
Aleau enblème de Pessac-Léognan depuis 1799. Classé Monument
Tasomnée. Đlev age en barriques de chêne français, en demi-muids et
istoigueVignobles de Merlot et Cabernet Sauvignon en culture
Entblernatic Château of the Pessac-Léognan since l799, Classified
Histoi Monument Viney ards of Merlot and Cabernet Sauvignon
Aged in oak barrels, demi-muids and 20% in amphoras.
Domaine familial et V ignoble Engagé.
20% en amphores.
under sustainable farming
Family estate and sustainable vineyard.
SoUNE SPLOTA
CE.NO
NALEU
SMENT
uSTAA,
HABLs
2024
PESSAC LEOGNAN
WIN
APPELLATION PESSAC-LÉOGNAN CONTROLÉE
PRODUIT DE FRANCE. PRODUCT OF FRANCE
CERTIFIED WINEGAOWER
FAMILLE ANDRÉ LURTON
EILLE AU CHATEAU
ANDRÉ LUKION, TiCULTEUR À I ÉoGNAN.FRANG
BNTHALT SULFKTE - BEVA. SULIETEN
alcoohsécs pendaat la
SULFITTER
SULFIITTEJA
ZAWIERA
aves sự la sake de l'enfent
```

### `louviere-v07-back-right.jpg`

```
tirdeaux
puis 1799,Classé Monument
tnet SauvYgnon en culture
keneIrancaiS, ,en demi-muids et
ŠInoe 1799,
,Classified
d Cabernet t Sauvignon
in amphoras.
NTROLER
3 l338835l0 24 104
```

### `louviere-v08-front-right30.jpg`

```
2024
NÀTEAU
\VIÈRE
iOGNA AN
Vnde
Bordeaux
LURTON
```

### `louviere-v09-front-left30.jpg`

```
2024
CHÂTE
LA L OU
PESSAC-L0
FAMILLE.ANDKE
```

### `louviere-v10-front.jpg`

```
2024
LA LOUV VIỆRE
CHẮTEAU
PESSAAC-LÉOGNNAN
Grand Vin de. Bordeaux
FAMILLE ANDRE LURTON
```

### `lestage-v01-far-front.jpg`

```
Ghâteau
ESTTAGE
AGNE-SAIINT-ÉMILION
2020
Arthur Yung Vigneron
GRAHD VIN DE BORDEAUX
```

### `lestage-v02-far-front-right60.jpg`

_no OCR lines_

### `lestage-v03-far-back-left.jpg`

```
LES!
MONTA CNE5
APPELLA7/ON MONTACNE
Arthar ans
CRA No IN DE
4%10
EN BOuTEIELE
MIS E
CHÂTEAU LESTAGE
33570 NONI
PRODb
cON TIENr0ES SULF
```

### `lestage-v04-far-back.jpg`

```
Ghateau
LES!TAGE
APPELLATIoN MONTAGNE-SAINT-ÉMILION CONTRÔLÉE
MONTAGNES ATNT-ÉMILION
Arthur Yung Vigneron
CHÂTEAU LESTAGE SCEA LESTAGE MONTAGNE
MIS EN BOUTEILLE AU CHATEAU PAR
GRAND VIN DE BORDEAUX
S3570 MONTAGNE -FRAN NCE
coNTIENT DES SULEITES-CONTAINS SULFITES
3l 19237113687 1
NRODUIT DE FRANCE
```

### `lestage-v05-far-back-right60.jpg`

```
eneron
wowTAcNE
```

### `lestage-v06-far-front-left30.jpg`

```
LE
ESTI
MONTAAGNE-5
Arthur
GRAND VIN DE
```

### `lestage-v07-close-front.jpg`

```
Gháteau
LESTA
MONTAGNNE-SAINTT-ÉMILION
2020
Arthur Yung Vigneron
GRAND VI IN DE BO ORDEAUX
```

### `lestage-v08-close-side.jpg`

_no OCR lines_

### `lestage-v09-close-back-left.jpg`

```
Gtead
LESTA
MONTA GNE SAINI
APPELLATION
MONTAGNE-SAINT-EM
Vig
Arthur Yung
GRAND VIN DE E BOR
S EN BOU TELLLE A CH
CHÂTEAU LES TAGE SCEA LES TA
3357o M ONTA GNE
3l192371/136
4PRODUIT DE FRAN
CÔNTIENT DES SULFITES -CONI
```

### `lestage-v10-close-back.jpg`

```
Ghateau
LESTAGI
MONTAG
APPELLATION
AGNE SATNT- ÉMIL
MONTAGNE-SAINT-ÉMILION CONT
GRANDVIN DE E BORDEAUX
Arthur Yung Vigneron
S EN BOUTELLLE AU CHÂTEAU PA
CHATEAU LESTAGE SCEA LESTA AGE MON TAS
53570 MON IAGNE - FRANCE
3192371
113687 71
PR RODUAI DE FRANCE
CONTIENI DES VLEITES-CON TAINS SULFITES
```

### `lestage-v11-close-back-right.jpg`

```
Ghoteauu
STAG GE
RSAINT-E
CNESAINT-
-EMILION CONTRÔLÉE
ÉMILIoN
Yung Vigneron
DE
RDEAUX
CHATEAU PAR
LESTAGE MONTAGNE
FRANCE
36871
ANCE
SULEITES
```

### `lestage-v12-close-front-left30.jpg`

```
LESI
MONTA CNESA
ORAND
```

### `lestage-v13-close-front.jpg`

```
Gháteaa
STA
MONTAGNE-SAINTT-EMILION
LES AGE
2020
Arthur Yung Vigneron
SRAND YIN DE BORDEAUA
```

### `lestage-v14-far-front.jpg`

```
Gháteau
LES STA GE
MONTAGN NE-SAINT-E EMILION
2020
Arthur Yung Vigneron
GRAND VIN DE BORD EAUX
```

### `lestage-v15-top-down-capsule.jpg`

```
COLTANT
SPUE
DD
FRANGARe
La B0
BC
```

### `raw/group01-pecoulas-lablachere.jpg#bottle1`

```
VIOGNIER
CoTEAUX DE L'ARDECHE
vGEoGRABICO
INDICATION
DOMAINE DE
coulas
Mis en bouteille à la a prcopriété par Eldin pére et is
1358
```

### `raw/group01-pecoulas-lablachere.jpg#bottle2`

```
DOMAINE
DE
PEC CoULAS
COTEAUX DE L'ARDÈCHE
HQUE PROTEGÉE
INDICATION
N GEOGRAPHIC
Chadenu
```

### `raw/group01-pecoulas-lablachere.jpg#bottle3`

```
CAVE
VIOGNIER
ARDÈCHE
iss
```

### `raw/group02-sieur-darques-javeline-rebmann.jpg#bottle4`

```
SIEUR D ARQUR
Chando
SANS SULFITES AJOUTÉS
CHARDONNAY
oiDATI
PAYS DOo
```

### `raw/group02-sieur-darques-javeline-rebmann.jpg#bottle5`

```
2024
SAUVIGNON
TOURAINE
```

### `raw/group02-sieur-darques-javeline-rebmann.jpg#bottle6`

```
O'UNE SPLONA
S
ALE
ONNE
MA AN
PINOT GRIS
VIN D'ALSACE
Appellation dOrigine Protégée
2024
```

### `raw/bottle07-alma-cersius-eclatant.jpg`

```
Eclal'ant
SrRAH GRENACHE ALICANTE Q
2015
ALMA CERSIUS
COTEAUX DE BE ZIERS
```

### `raw/bottle08-ravasqueira-reserva.jpg`

```
RAVAS SQUEIRA
DESDE 1943
RESERV
DA F FAMÍLIA
VINHO REGIONAL ALENTEJANO
2021
ESTATE BOTTLED
```

### `raw/bottle09-chateau-la-louviere.jpg`

```
16:59
X
2024
CHẤTEAU,
LA LOUVIỆRE
PESSAC-LÉOGNAN
Grand Vin de Bordeats
TAMILLE ANDRE LURTON
Domaine Appellation
O Photo unique
ķ° LTE l57
Millésime
Cuvée Cépage
4 Galerie
V Utiliser ceci
```

### `raw/louviere-v01-front-left30.jpg`

```
NDRE LURTO
90
CHÂ
LA Lol
PESSAC
```

### `raw/louviere-v02-front.jpg`

```
LURTON
2024
LA LoUVỆ
CHẬTEAU
PESSAC LEOGNAN
Grand Vn
AMILLE ANRRE
```

### `raw/louviere-v03-front-right30.jpg`

```
2024
ON
HATENU
AND
TÈRE
BordeaUN
```

### `raw/louviere-v04-side.jpg`

```
LA LOUV
ANDRE LỰ
```

### `raw/louviere-v05-back-left.jpg`

```
LOUVIERE
DAE LURTON
CHÂTEAU
LA LO/VIỆR
Grand liBnk
Château embleobles de
nblème de Pessaco et
raisonnée. Élevage en bi
riques de chene
Domaine familial
Pessac-Lése
Emblematic Chậteau of the of Me
sta
Historic Monu
nument. Vineya
ee demi-
ed eusai
Aged ino
Oak
Family estate an
NGREDENTS INUTRITION
E(00 n S09WI75 kal
4
ESSACLO
P'RODUT DE P
2024
FAMILLEANDRE L
MIS 0UTEILLE
```

### `raw/louviere-v06-back.jpg`

```
IERE
UTON
LA LOUVIÈRE
CHẤTEAU,
Grand Vin de Bordeaux
enbkme de Pess
pobles
es de M
lture
Monument
evage en barriq
ETlot et Cabernet Sauvignon muids e
20 es
ene trançais, en
e en amp
e Chatecau
Domaine familial et Vignoble Engagé.
Léognan depuis 1799, Classe
nent, vhe Pessac-Léognan since
underrds of Merlot and C
Cabernet
Pamaels, demie Tarm:amphoras.
htate and sustainable vineyard.
ESSACL
ATION PESSA
oUTE
EAMILLE ANDRE LURTON
LEOGNA
FRANCE. PROCE OF FRANCE
2024
1799,
ALY
LE AU CHATEO
MiTLTEUR ALBOGNAN FRANO
ODEEYAT SLRA
LTAN SOLPiTSA
Classified
```

### `raw/louviere-v07-back-right.jpg`

```
ERE
rdeaux
Monum
ument
en cultur
demi-uids et
e 1799,Cassified
thet Sauvignon
TALO
ANDRE
```

### `raw/louviere-v08-front-right30.jpg`

```
2024
WÀTEAU
ÈRE
c1i0GNAN
ANDRE
Bordeaux
```

### `raw/louviere-v09-front-left30.jpg`

```
.2024
CHẬTE
LA LOUV
PESSAC-LFO
FAMILLE ANDA
```

### `raw/louviere-v10-front.jpg`

```
URTON
2024
LA LOUVIÈRE
CHẮTEAU,
PESSAC-LÉOGNAN
Grand Vin de Bordeaux
FAMILLE ANDRÉ LURTON
```

### `raw/lestage-v01-far-front.jpg`

```
E LESTAG
Ghâteau
MGHTAGGNE-SAINT-ÉMILION
TAGE
2020
rihur Yung Vigeron
BORDEAUX
```

### `raw/lestage-v02-far-front-right60.jpg`

```
AGE LESTI
```

### `raw/lestage-v03-far-back-left.jpg`

```
LESTAGE
TA CNESA
MONTAGN
APPELLATIoNWA
CRANO
```

### `raw/lestage-v04-far-back.jpg`

```
TAGE LESI
Ghảteau
LESTAÀGE
ONTAGNESAINT- ÉMILION
ATiONM MONTAGNE SAINT-ÉMILIOON CONTabLEt
Arthur Yune Vignero
NDE BoRu PAN
ONTA
sAGE SCEA LESTAGEM
NTAGNE
2371136871
```

### `raw/lestage-v05-far-back-right60.jpg`

```
ESTAGE
```

### `raw/lestage-v06-far-front-left30.jpg`

```
AGE 1EST
LEST
MONTAGNE-5A
```

### `raw/lestage-v07-close-front.jpg`

```
Gháteau
LES"TA A GE
MONTAGNE-SAINT-ÉMILION
2020
Arthur Yung Vigneran
GRAND VIN DE BORDEA UX
```

### `raw/lestage-v08-close-side.jpg`

_no OCR lines_

### `raw/lestage-v09-close-back-left.jpg`

```
Ghảteau
LESTẠGE
MONTA GN E +SA INT.ÉMIL I0
APPELLATION'MONTAGNE-SAINT- EMILION cONTAA
Arthur Yung Vigneron
GRAND VI INDE BORDEA UI
3357o MON TAGNE
STAGE
MIS EN BOUTEILLE
CHẤTEAU LEESTAGE SCEA LESCRAN
3ll19237
wON
Z17736871
4NCEa
PRODUIT DE ARNS
cONTIENT L
DES SULEITES- CONT
```

### `raw/lestage-v10-close-back.jpg`

```
Gháteau
LESTAGE
MONTAGNE-S AINT-ÉMILION
APPELLATION MONTAGNE-SAINT-ÉMILION C CONTRÕLÉE
Arthur Yung Vigneron
GRAND VIN DE BoRDEA UX
MIS EN BOUTEILLE AU CHATE EAU PAR
ATEAU LESTAGE SCEA LES TAGE
53579 MONTAGNE FRANCI
CHÂNEL
192371L136871
MONTAGNE
RODULT DE FRANCE
sWLEITES
DES SULFITES-CONTAINS SWA
```

### `raw/lestage-v11-close-back-right.jpg`

```
Ghoteauw
STAGE
ESAINT-ÉMILION
ANESAINT-
-EMILION CONTRÔLÉE
Yung Vigneron
BORDEAUX
cLA LESTAGGE MONTAGNE
CHATEAU PAR
FRANCE
13687
AiNs suLFITES
50 m
```

### `raw/lestage-v12-close-front-left30.jpg`

```
LESI
MONTA GNE
```

### `raw/lestage-v13-close-front.jpg`

```
Gháteaa
LES STAGE
MONTAGNE-SAINT-EMILION
2020
Arthur Yung Vigneron
SRAND VIN DE BORDEAUX
```

### `raw/lestage-v14-far-front.jpg`

```
LESTAGE
Gháteau
LES STAGE
MONTAGNE-SAlNT-ÉMILION
2020
Arthur Yung Vignerat
GRAND vIN DE BORDEAV
```

### `raw/lestage-v15-top-down-capsule.jpg`

```
ECOL,TANT
a BC
588
```

### `sequence:louviere`

```
L4 LO
PESSAC
FAMILL4
2024
CHẬTEAU
LA LOIIVIE
PESSAC-LEEOGN NAN
Grand a de
FAMALLE ANDRÉ h
EAU
UVÈRE
ciOGHA
Bordeaux
Chắtenu etl
History
nbkenu
Histuri
CHẤTEAU
LÀ LOUVIERI
Grand
Château emblème de Pessac-Léognan
Historique, Vi ignobles de Merlot et Caberner Su
Z0% en amphors.
raisonnée. Élevage en barriques de chêt
Domaine familial et
Emblematic Château of the Pessac-L Lgnan s
Historic Monument. Vineyards of Merlot u C
Under sústainable lar
Aged in oak barrels, demi-muids and
Family estate and sustainabe
D'UNE exPLOnA
INGREDIENTS / NUTAITION AUTE
VRONN
PESSA 1ClEO
APPELLATION PESSACLEOGNA
PRODUIT DE FRANCE PAUOE
2094
E (100 ml): 309 KJ/ 75 kcal
FAMILLEANLRE LORT
R
MIS EN BOUTEILLE AU
- RNDEHODMESS
CONTAJNS SU0LRINA
INNEHALLER
SIARCZYNY -C
axcr des cocséye
La
LA LOUVIÈRE
Grand Vin de Bordeaux
Aleau enblème de Pessac-Léognan depuis 1799. Classé Monument
istoigueVignobles de Merlot et Cabernet Sauvignon en culture
Tasomnée. Đlev age en barriques de chêne français, en demi-muids et
20% en amphores.
Domaine familial et V ignoble Engagé.
Entblernatic Château of the Pessac-Léognan since l799, Classified
Histoi Monument Viney ards of Merlot and Cabernet Sauvignon
under sustainable farming
Aged in oak barrels, demi-muids and 20% in amphoras.
Family estate and sustainable vineyard.
SoUNE SPLOTA
HABLs
uSTAA,
CE.NO
NALEU
WIN
SMENT
CERTIFIED WINEGAOWER
PESSAC LEOGNAN
APPELLATION PESSAC-LÉOGNAN CONTROLÉE
PRODUIT DE FRANCE. PRODUCT OF FRANCE
FAMILLE ANDRÉ LURTON
EILLE AU CHATEAU
ANDRÉ LUKION, TiCULTEUR À I ÉoGNAN.FRANG
BNTHALT SULFKTE - BEVA. SULIETEN
SULFITTER ZAWIERA
SULFIITTEJA
alcoohsécs pendaat la
aves sự la sake de l'enfent
tirdeaux
puis 1799,Classé Monument
tnet SauvYgnon en culture
keneIrancaiS, ,en demi-muids et
ŠInoe 1799,
,Classified
d Cabernet t Sauvignon
in amphoras.
NTROLER
3 l338835l0 24 104
```

### `sequence:lestage-far`

```
Ghâteau
ESTTAGE
AGNE-SAIINT-ÉMILION
2020
Arthur Yung Vigneron
GRAHD VIN DE BORDEAUX
LES!
MONTA CNE5
APPELLA7/ON MONTACNE
Arthar ans
CRA No IN DE
EN BOuTEIELE
MIS E
CHÂTEAU LESTAGE
33570 NONI
PRODb
4%10 cON TIENr0ES SULF
Ghateau
LES!TAGE
MONTAGNES ATNT-ÉMILION
APPELLATIoN MONTAGNE-SAINT-ÉMILION CONTRÔLÉE
GRAND VIN DE BORDEAUX
MIS EN BOUTEILLE AU CHATEAU PAR
CHÂTEAU LESTAGE SCEA LESTAGE MONTAGNE
S3570 MONTAGNE -FRAN NCE
3l 19237113687 1
NRODUIT DE FRANCE
coNTIENT DES SULEITES-CONTAINS SULFITES
eneron
wowTAcNE
ESTI
LE
MONTAAGNE-5
Arthur
GRAND VIN DE
```

### `sequence:lestage-close`

```
Gháteau
LESTA
MONTAGNNE-SAINTT-ÉMILION
2020
Arthur Yung Vigneron
GRAND VI IN DE BO ORDEAUX
Gtead
MONTA GNE SAINI
APPELLATION MONTAGNE-SAINT-EM
Arthur YungVig
GRAND VIN DE E BOR
S EN BOU TELLLE A CH
CHÂTEAU LES TAGE SCEA LES TA
3357o M ONTA GNE
3l192371/136
4PRODUIT DE FRAN
CÔNTIENT DES SULFITES -CONI
Ghateau
LESTAGI
AGNE SATNT- ÉMIL
MONTAGNE-SAINT-ÉMILION CONT
APPELLATION
GRANDVIN DE E BORDEAUX
S EN BOUTELLLE AU CHÂTEAU PA
CHATEAU LESTAGE SCEA LESTA AGE MON TAS
53570 MON IAGNE - FRANCE
113687 71
3192371
PR RODUAI DE FRANCE
CONTIENI DES VLEITES-CON TAINS SULFITES
Ghoteauu
STAG GE
RSAINT-E
ÉMILIoN
CNESAINT--EMILION CONTRÔLÉE
Yung Vigneron
DE RDEAUX
CHATEAU PAR
LESTAGE MONTAGNE
FRANCE
36871
ANCE
SULEITES
LESI
MONTA CNESA
ORAND
Gháteaa
LES AGE
STA
MONTAGNE-SAINTT-EMILION
SRAND YIN DE BORDEAUA
```

