# Exigences du scan continu d’étiquette

Document de référence pour le scan live d’étiquette de vin (écran `LabelLiveScanScreen`, code sous `composeApp/src/commonMain/kotlin/fr/geoking/vincent/ai/` et `androidMain/.../ai/LabelLiveScan.android.kt`).

Ticket : [GK-58](https://linear.app/gk-julius/issue/GK-58) — consignées le 2 janvier 2027.

## 1. Exigences fonctionnelles (testables)

1. **Surlignage live façon Google Drive** — Pendant le scan caméra, l’étiquette détectée est surlignée en direct sur l’aperçu, dans le même esprit que le scan de document Google Drive.
2. **Contour bleu foncé** — Les bords de la zone étiquette sont dessinés en bleu foncé.
3. **Remplissage bleu clair transparent** — L’intérieur de la zone étiquette est rempli en bleu clair avec **70 % de transparence**.
4. **Texte en réalité augmentée** — Les textes identifiés par l’OCR sont posés sur l’étiquette en mode VR / réalité augmentée (alignés sur la zone réelle dans l’aperçu caméra).
5. **Texte validé figé** — Dès qu’un texte (ou un champ) est **validé**, son affichage est figé : il ne doit plus être modifié ni remplacé par une lecture ultérieure.
6. **Sens de balayage libre** — L’utilisateur peut scanner de droite à gauche **ou** de gauche à droite.
7. **Rotation de la bouteille** — L’utilisateur peut tourner la bouteille dans un sens **ou** dans l’autre pendant le scan ; le flux reste utilisable dans les deux cas.
8. **Guidage en cas de difficulté** — Si la capture des informations est difficile, l’app affiche des instructions pour déplacer la caméra ou tourner la bouteille.
9. **Photos multi-angles pour aplat** — Le scan capture des photos de l’étiquette **de face**, **de face à ±30°**, et **de dos**, destinées à reconstruire les étiquettes à plat.
10. **Galerie multi-photos** — Les photos originales alimentent la galerie photos du vin ; plusieurs photos doivent pouvoir être stockées.

## 2. Décisions antérieures (propriétaire)

Ces décisions complètent les exigences ci-dessus et restent applicables.

1. **Comportement Drive, implémentation maison** — Même expérience utilisateur que le scan de document Google Drive, mais **sans** réutiliser le composant Google ML Kit Document Scanner : implémentation propre.
2. **Champs tous facultatifs** — Domaine, appellation, millésime et cuvée sont optionnels : une étiquette ne les porte pas toujours. Le scan tolère les lectures OCR approximatives et se termine lorsqu’il n’apprend plus rien de nouveau. Quand un domaine est trouvé, afficher « Domaine : xxx » près du haut de l’écran.
3. **Photos progressives + animation + vignettes** — Les photos sont prises au fil de la détection de la zone étiquette ; chaque capture s’anime depuis la zone caméra vers le cercle vert (effet de repli d’image, comme l’import de page Google Drive). Des vignettes s’affichent en bas de l’écran.
4. **Aplat local, hors ligne** — L’étiquette à plat est reconstruite localement à partir de plusieurs photos, **hors ligne**, sans LLM ni modèle génératif. Une recherche web éventuelle est optionnelle : elle n’envoie que du **texte**, jamais la photo, et le résultat est proposé à validation utilisateur.
5. **Option développeur** — L’option `debug_scan_overlay` existe ; le menu du mode développeur se trouve en bas des Réglages.
6. **V1 offline sans LLM** — La V1 fonctionne hors ligne, sans aucun LLM.

## 3. Notes techniques (essais locaux)

Résultats d’**essais sur un petit nombre de photos** — indications utiles, **pas des garanties** produit.

- Un aplat par **modèle géométrique de cylindre** fonctionne bien lorsque les bords de bouteille sont connus (OCR : **43/43** mots de contrôle trouvés vs **36/43** sur le crop brut).
- La **détection automatique des bords** de bouteille s’est montrée peu fiable (les deux côtés corrects sur **3/9** bouteilles ; les quatre bords sur **0/9**).
- En conséquence, l’app conserve la **meilleure photo originale** sauf si la version aplatie passe un contrôle qualité.
- L’**assemblage multi-photos** n’a pas été validé sur de vraies photos.

### Tickets liés

| Ticket | Sujet | Statut (réf.) |
|--------|--------|----------------|
| [GK-54](https://linear.app/gk-julius/issue/GK-54) | Cadres bien placés, champs facultatifs, tolérance aux lectures approximatives | Fait |
| [GK-55](https://linear.app/gk-julius/issue/GK-55) | Photos au fil de la détection, animation de repli, vignettes | Photos + animation |
| [GK-56](https://linear.app/gk-julius/issue/GK-56) | Reconstruire l’étiquette à plat depuis plusieurs photos (sur l’appareil) | Étiquette à plat |
| [GK-57](https://linear.app/gk-julius/issue/GK-57) | Compléter un scan incomplet par une recherche web | Recherche web |

Voir aussi [GK-53](https://linear.app/gk-julius/issue/GK-53) (surlignage des zones détectées, façon Drive — fait).
