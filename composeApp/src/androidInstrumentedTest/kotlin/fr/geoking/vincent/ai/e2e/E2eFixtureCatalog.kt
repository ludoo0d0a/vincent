package fr.geoking.vincent.ai.e2e

import fr.geoking.vincent.ai.WineCatalogEntry

/**
 * Shared decoy catalog for e2e CatalogMatch (mirrors commonTest CatalogMatchTest).
 * Top-1 for Lestage sequences must be lestage-2020; Louvière → louviere-2024.
 * Lestage EAN on back labels: 3192371136871.
 */
object E2eFixtureCatalog {
    const val LESTAGE_EAN = "3192371136871"
    const val LESTAGE_ID = "lestage-2020"
    const val LOUVIERE_ID = "louviere-2024"

    /** Crop / raw back views where the EAN is printed (GK-60 contract). */
    val LESTAGE_BACK_VIEWS = listOf(
        "lestage-v03-far-back-left.jpg",
        "lestage-v04-far-back.jpg",
        "lestage-v05-far-back-right60.jpg",
        "lestage-v09-close-back-left.jpg",
        "lestage-v10-close-back.jpg",
        "lestage-v11-close-back-right.jpg",
    )

    fun entries(): List<WineCatalogEntry> = listOf(
        WineCatalogEntry(
            id = LESTAGE_ID,
            domain = "Château Lestage",
            appellation = "Montagne-Saint-Émilion",
            vintage = "2020",
            ean = LESTAGE_EAN,
            source = "catalog",
        ),
        WineCatalogEntry(
            id = "lestage-2018",
            domain = "Château Lestage",
            appellation = "Montagne-Saint-Émilion",
            vintage = "2018",
            source = "catalog",
        ),
        WineCatalogEntry(
            id = LOUVIERE_ID,
            domain = "Château La Louvière",
            appellation = "Pessac-Léognan",
            vintage = "2024",
            source = "catalog",
        ),
        WineCatalogEntry(
            id = "angelus-2019",
            domain = "Château Angélus",
            appellation = "Saint-Émilion",
            vintage = "2019",
            source = "catalog",
        ),
        WineCatalogEntry(
            id = "cheval-blanc-2016",
            domain = "Château Cheval Blanc",
            appellation = "Saint-Émilion",
            vintage = "2016",
            source = "catalog",
        ),
        WineCatalogEntry(
            id = "petrus-2015",
            domain = "Pétrus",
            appellation = "Pomerol",
            vintage = "2015",
            source = "catalog",
        ),
        WineCatalogEntry(
            id = "arthur-cuvee",
            domain = "Arthur Yung",
            cuvee = "Cuvée Vigneron",
            appellation = "Bordeaux",
            vintage = "2020",
            source = "catalog",
        ),
    )

    fun expectedSequenceId(sequenceName: String): String =
        if (sequenceName == "louviere") LOUVIERE_ID else LESTAGE_ID
}
