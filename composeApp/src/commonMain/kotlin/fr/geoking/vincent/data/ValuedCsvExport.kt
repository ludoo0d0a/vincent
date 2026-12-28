package fr.geoking.vincent.data

import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.model.WineColor

/**
 * Pro-tier valued cellar export: CSV of bottles with per-line valuation plus a
 * short summary preamble (totals by colour / overall value).
 */
object ValuedCsvExport {

    fun toCsv(bottles: List<Bottle>): String = buildString {
        val totalBottles = bottles.sumOf { it.quantity }
        val totalValue = bottles.sumOf { it.price * it.quantity }
        val refs = bottles.size
        appendLine("# Vincent — export valorisé")
        appendLine("# references=$refs")
        appendLine("# bottles=$totalBottles")
        appendLine("# estimated_value_eur=$totalValue")
        WineColor.entries.forEach { color ->
            val qty = bottles.filter { it.color == color }.sumOf { it.quantity }
            val value = bottles.filter { it.color == color }.sumOf { it.price * it.quantity }
            if (qty > 0) appendLine("# ${color.name.lowercase()}: bottles=$qty value_eur=$value")
        }
        appendLine("# ---")
        appendLine(
            listOf(
                "id", "domain", "appellation", "color", "category", "vintage",
                "unit_price_eur", "quantity", "line_value_eur", "rating", "cellarSpot",
                "merchant", "drinkFrom", "drinkTo",
            ).joinToString(",") { CsvFormatPublic.esc(it) },
        )
        bottles.forEach { b ->
            val lineValue = b.price * b.quantity
            val row = listOf(
                b.id, b.domain, b.appellation, b.color.name, b.category.name, b.vintage,
                b.price.toString(), b.quantity.toString(), lineValue.toString(),
                b.rating.toString(), b.cellarSpot, b.merchant,
                b.drinkFrom.toString(), b.drinkTo.toString(),
            )
            appendLine(row.joinToString(",") { CsvFormatPublic.esc(it) })
        }
    }
}

/** Narrow escape helper so valued export stays independent of CsvFormat internals. */
internal object CsvFormatPublic {
    fun esc(s: String): String {
        val needs = s.contains(',') || s.contains('"') || s.contains('\n') || s.contains('\r')
        return if (!needs) s else "\"" + s.replace("\"", "\"\"") + "\""
    }
}
