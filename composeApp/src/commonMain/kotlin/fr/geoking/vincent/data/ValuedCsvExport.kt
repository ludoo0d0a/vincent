package fr.geoking.vincent.data

import fr.geoking.vincent.model.Bottle

/**
 * Pro valued cellar export: one row per reference with its line value and share
 * of the cellar, followed by a summary section (totals, by colour, by region).
 * This is a report for spreadsheets; [CsvFormat.toCsv] remains the re-importable export.
 */
object ValuedCsvExport {

    private val HEADER = listOf(
        "domaine", "appellation", "cuvee", "couleur", "region", "millesime",
        "prix_unitaire_eur", "quantite", "valeur_ligne_eur", "part_cave_pct",
        "casier", "caviste", "a_boire_de", "a_boire_a",
    )

    fun toCsv(bottles: List<Bottle>): String = buildString {
        val v = CellarValuation.of(bottles)
        fun row(vararg cells: Any) = appendLine(cells.joinToString(",") { esc(it.toString()) })
        fun share(value: Int): String {
            val tenths = if (v.totalEur == 0) 0L else value * 1000L / v.totalEur
            return "${tenths / 10}.${tenths % 10}"
        }

        appendLine(HEADER.joinToString(","))
        bottles.filter { it.quantity > 0 }
            .sortedByDescending { it.lineValue() }
            .forEach { b ->
                row(
                    b.domain, b.appellation, b.cuvee, b.color.name, b.category.name, b.vintage,
                    b.price, b.quantity, b.lineValue(), share(b.lineValue()),
                    b.cellarSpot, b.merchant,
                    b.drinkFrom.takeIf { it > 0 } ?: "", b.drinkTo.takeIf { it > 0 } ?: "",
                )
            }

        appendLine()
        row("synthese_cave", "bouteilles", "valeur_eur")
        row("total", v.bottles, v.totalEur)
        row("references", v.references, "")
        row("sans_prix", v.unpricedReferences, "")
        row("prix_moyen", "", v.averageEur)
        row("prix_median", "", v.medianEur)
        v.byColor.forEach { row("couleur_${it.key.name}", it.bottles, it.valueEur) }
        v.byRegion.forEach { row("region_${it.key.name}", it.bottles, it.valueEur) }
    }

    private fun esc(s: String): String =
        if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + s.replace("\"", "\"\"") + "\""
        } else {
            s
        }
}
