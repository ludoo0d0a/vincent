package fr.geoking.vincent.data

import fr.geoking.vincent.model.*

/**
 * CSV import/export for the cellar.
 *
 * Export uses Vincent's own column set (metadata only — photos stay on device).
 * Import is tolerant: it maps columns by header name across known aliases (FR/EN),
 * so files exported from Vincent, Vivino, PLOC and most spreadsheet exports load
 * without manual mapping. Photo columns in legacy files are ignored.
 */
object CsvFormat {

    private val COLUMNS = listOf(
        "id", "domain", "appellation", "cuvee", "color", "category", "vintage", "price",
        "quantity", "rating", "cellarSpot", "provenance", "merchant", "purchaseDate",
        "occasion", "alcoholLevel", "sugarLevel", "favorite", "pairings", "drinkFrom",
        "drinkTo", "drinkNow", "agingPotential", "tastingNotes", "source", "addedLabel",
        "addedAt", "ean",
    )

    // Header aliases (lower-cased) used to locate a value across app formats.
    private val ALIASES = mapOf(
        "domain" to listOf("domain", "domaine", "winery", "producer", "producteur", "nom du vin", "nom", "name"),
        "appellation" to listOf("appellation", "wine name", "wine", "vin"),
        "cuvee" to listOf("cuvee", "cuvée", "cuvee name", "nom de cuvée", "wine name"),
        "color" to listOf("color", "colour", "couleur", "wine type"),
        "vintage" to listOf("vintage", "millésime", "millesime", "année", "annee", "year"),
        "price" to listOf(
            "price", "prix", "prix d'achat", "purchase price", "price paid",
            "estimation", "prix unitaire", "prix de vente",
        ),
        "quantity" to listOf("stock (en cave)", "stock en cave", "quantity", "quantité", "quantite", "qty", "stock", "bottles", "nombre"),
        "rating" to listOf("rating", "note", "your rating", "score", "ma note"),
        "cellarSpot" to listOf("cellarspot", "casier", "emplacement", "location", "bin", "rangement"),
        "provenance" to listOf("provenance", "region", "région", "origine"),
        "country" to listOf("country", "pays"),
        "merchant" to listOf("merchant", "caviste", "magasin", "store", "vendor", "acheté chez", "fournisseur"),
        "purchaseDate" to listOf("purchasedate", "purchase date", "date d'achat", "scan date"),
        "occasion" to listOf("occasion", "usage"),
        "alcoholLevel" to listOf("alcohollevel", "alcohol", "alcool", "degré", "degre", "degré d'alcool"),
        "sugarLevel" to listOf("sugarlevel", "sugar", "sucre", "taux de sucre"),
        "id" to listOf("id", "idvin"),
        "category" to listOf("category", "catégorie", "categorie"),
        "favorite" to listOf("favorite", "favori", "favourite"),
        "pairings" to listOf("pairings", "accords", "accords mets-vin", "plats"),
        "grapes" to listOf("grapes", "cépages", "cepages"),
        "drinkFrom" to listOf("drinkfrom", "apogée début", "apogee debut", "drink from", "begin consume"),
        "drinkTo" to listOf("drinkto", "apogée fin", "apogee fin", "drink to", "à boire avant", "end consume"),
        "apogee" to listOf("apogée", "apogee"),
        "drinkNow" to listOf("drinknow"),
        "agingPotential" to listOf("agingpotential", "potentiel de garde", "aging potential"),
        "tastingNotes" to listOf("tastingnotes", "notes", "tasting notes", "commentaire", "commentaires"),
        "source" to listOf("source"),
        "addedLabel" to listOf("addedlabel"),
        "addedAt" to listOf("addedat", "date d'ajout", "added date"),
        "ean" to listOf("ean", "ean13", "barcode", "code barre", "code-barres", "gtin", "upc"),

        // Tastings
        "wineName" to listOf("winename", "vin", "bouteille", "nom du vin", "nom"),
        "date" to listOf("date", "date dégustation", "tasting date"),
        "notes" to listOf("notes", "commentaire", "commentaires", "tasting notes"),
        "place" to listOf("place", "lieu", "location"),

        // Producers / Suppliers
        "name" to listOf("name", "nom", "raison sociale"),
        "region" to listOf("region", "région", "ville"),
        "website" to listOf("website", "site web", "url"),
        "email" to listOf("email", "e-mail", "courriel"),
        "phone" to listOf("phone", "téléphone", "portable", "tel", "fax"),
        "type" to listOf("type"),

        // Racks
        "cols" to listOf("cols", "colonnes", "nombre de colonnes", "colonne"),
        "rows" to listOf("rows", "rangées", "nombre de lignes", "ligne"),
        "staggered" to listOf("staggered", "quinconce"),
        "staggerOffset" to listOf("staggeroffset", "décalage", "decalage"),
        "format" to listOf("format", "type de casier"),
    )

    // ---------- export ----------

    fun toCsv(bottles: List<Bottle>): String = buildString {
        appendLine(COLUMNS.joinToString(",") { esc(it) })
        bottles.forEach { b ->
            val row = listOf(
                b.id, b.domain, b.appellation, b.cuvee, b.color.name, b.category.name, b.vintage,
                b.price.toString(), b.quantity.toString(), b.rating.toString(), b.cellarSpot,
                b.provenance, b.merchant, b.purchaseDate, b.occasion, b.alcoholLevel.toString(),
                b.sugarLevel.name, b.favorite.toString(), b.pairings.joinToString(";"),
                b.drinkFrom.toString(), b.drinkTo.toString(), b.drinkNow.toString(),
                b.agingPotential.toString(), b.tastingNotes, b.source.name, b.addedLabel,
                b.addedAt.toString(), b.ean,
            )
            appendLine(row.joinToString(",") { esc(it) })
        }
    }

    fun racksToCsv(racks: List<Rack>): String = buildString {
        appendLine(listOf("name", "cols", "rows", "staggered", "staggerOffset", "format").joinToString(",") { esc(it) })
        racks.forEach { r ->
            val row = listOf(
                r.name, r.cols.toString(), r.rows.toString(), r.staggered.toString(),
                r.staggerOffset.toString(), r.format.name
            )
            appendLine(row.joinToString(",") { esc(it) })
        }
    }

    fun tastingsToCsv(tastings: List<Tasting>): String = buildString {
        appendLine(listOf("wineName", "date", "rating", "notes", "color", "vintage", "place").joinToString(",") { esc(it) })
        tastings.forEach { t ->
            val row = listOf(
                t.wineName, t.date, t.rating.toString(), t.notes, t.color?.name ?: "", t.vintage ?: "", t.place
            )
            appendLine(row.joinToString(",") { esc(it) })
        }
    }

    fun producersToCsv(producers: List<Producer>): String = buildString {
        appendLine(listOf("name", "region", "country", "website", "email", "phone").joinToString(",") { esc(it) })
        producers.forEach { p ->
            val row = listOf(p.name, p.region, p.country, p.website, p.email, p.phone)
            appendLine(row.joinToString(",") { esc(it) })
        }
    }

    fun suppliersToCsv(suppliers: List<Supplier>): String = buildString {
        appendLine(listOf("name", "type", "website", "email", "phone").joinToString(",") { esc(it) })
        suppliers.forEach { s ->
            val row = listOf(s.name, s.type, s.website, s.email, s.phone)
            appendLine(row.joinToString(",") { esc(it) })
        }
    }

    private fun esc(v: String): String =
        if (v.contains(',') || v.contains('"') || v.contains('\n')) "\"" + v.replace("\"", "\"\"") + "\"" else v

    // ---------- import ----------

    enum class ImportType { BOTTLES, RACKS, TASTINGS, PRODUCERS, SUPPLIERS, UNKNOWN }
    data class ImportResult(
        val type: ImportType,
        val bottles: List<Bottle> = emptyList(),
        val racks: List<Rack> = emptyList(),
        val tastings: List<Tasting> = emptyList(),
        val producers: List<Producer> = emptyList(),
        val suppliers: List<Supplier> = emptyList(),
        /** Wines referenced in caves / dégustations rows (for auto bottle creation). */
        val referencedWines: List<PlocWineRef> = emptyList(),
        val source: String,
    )

    /** First-row headers (lower-cased, quotes stripped) for PLOC bundle file classification. */
    internal fun peekHeader(text: String): List<String> = normalizeHeader(tokenize(text).firstOrNull() ?: emptyList())

    fun parse(
        text: String,
        preferredType: ImportType? = null,
        wineLookup: ((plocId: String?, wineName: String, vintage: String?) -> Bottle?)? = null,
    ): ImportResult {
        val rows = tokenize(text)
        if (rows.isEmpty()) return ImportResult(ImportType.UNKNOWN, source = "Inconnu")
        val header = normalizeHeader(rows.first())
        val index = HashMap<String, Int>()
        header.forEachIndexed { i, h ->
            if (h.isNotEmpty()) index.putIfAbsent(h, i)
        }

        val source = detectSource(header)
        val type = when (preferredType) {
            ImportType.SUPPLIERS, ImportType.PRODUCERS ->
                if ("contact principal" in header) preferredType else detectType(header)
            else -> detectType(header)
        }

        return when (type) {
            ImportType.BOTTLES -> ImportResult(type, bottles = rows.drop(1).mapNotNull { it.toBottle(index) }, source = source)
            ImportType.RACKS -> {
                val isPlocGrid = "ligne" in header && "colonne" in header
                val (racks, refs) = if (isPlocGrid) parsePlocRacks(rows, index, wineLookup)
                else rows.drop(1).mapNotNull { it.toRack(index) } to emptyList()
                ImportResult(type, racks = racks, referencedWines = refs, source = source)
            }
            ImportType.TASTINGS -> {
                val tastings = rows.drop(1).mapNotNull { it.toTasting(index) }
                val refs = tastings.map { PlocWineRef(it.wineName, it.vintage, color = it.color) }
                ImportResult(type, tastings = tastings, referencedWines = refs, source = source)
            }
            ImportType.PRODUCERS -> ImportResult(type, producers = rows.drop(1).mapNotNull { it.toProducer(index) }, source = source)
            ImportType.SUPPLIERS -> ImportResult(type, suppliers = rows.drop(1).mapNotNull { it.toSupplier(index) }, source = source)
            else -> ImportResult(ImportType.UNKNOWN, source = source)
        }
    }

    private fun parsePlocRacks(
        rows: List<List<String>>,
        index: Map<String, Int>,
        wineLookup: ((plocId: String?, wineName: String, vintage: String?) -> Bottle?)? = null,
    ): Pair<List<Rack>, List<PlocWineRef>> {
        val dataRows = rows.drop(1)
        val refs = mutableListOf<PlocWineRef>()
        val grouped = dataRows.groupBy { (it.field("name", index) ?: "Inconnu").trim() }
        val racks = grouped.map { (name, cells) ->
            val maxRow = cells.maxOfOrNull { plocGridIndex(it.field("rows", index)) + 1 } ?: 1
            val maxCol = cells.maxOfOrNull { plocGridIndex(it.field("cols", index)) + 1 } ?: 1

            val rackCells = MutableList(maxRow * maxCol) { RackCell(rowLabel(it / maxCol), false) }
            cells.forEach { row ->
                val r = plocGridIndex(row.field("rows", index))
                val c = plocGridIndex(row.field("cols", index))
                val wineName = row.plocColumn("nom du vin", index)
                if (r in 0 until maxRow && c in 0 until maxCol) {
                    val idx = r * maxCol + c
                    if (!wineName.isNullOrBlank()) {
                        val vintage = row.field("vintage", index)
                        val plocId = row.field("id", index)?.takeIf { it.isNotBlank() }
                        val bottle = wineLookup?.invoke(plocId, wineName, vintage)
                        val bottleId = bottle?.id ?: plocId
                        refs += PlocWineRef(wineName, vintage, plocId, bottle?.color)
                        rackCells[idx] = RackCell(
                            row = rowLabel(r),
                            occupied = true,
                            color = bottle?.color,
                            category = bottle?.category,
                            vintage = vintage ?: bottle?.vintage,
                            price = bottle?.price?.takeIf { it > 0 },
                            bottleId = bottleId,
                        )
                    }
                }
            }
            Rack(name, maxCol, maxRow, false, rackCells)
        }
        return racks to refs.distinctBy { it.key }
    }

    private fun normalizeHeader(row: List<String>): List<String> = row.map {
        var h = it.trim().lowercase()
        if (h.startsWith("\"") && h.endsWith("\"")) {
            h = h.substring(1, h.length - 1).replace("\"\"", "\"")
        }
        h
    }

    fun detectSource(header: List<String>): String = when {
        "id" in header && "domain" in header && "color" in header -> "Vincent"
        header.any { it == "winery" } || header.any { it == "wine name" } -> "Vivino"
        ("nom" in header || "nom du vin" in header || "idvin" in header) &&
            (header.any { it == "couleur" } || header.any { it == "millésime" || it == "millesime" } ||
                header.any { it == "date dégustation" } || "ligne" in header || "contact principal" in header) -> "PLOC"
        header.any { it == "bin" } || header.any { it == "begin consume" } || header.any { it == "valuation" } -> "CellarTracker"
        else -> "CSV générique"
    }

    fun detectType(header: List<String>): ImportType = when {
        "ligne" in header && "colonne" in header -> ImportType.RACKS
        "contact principal" in header -> ImportType.PRODUCERS
        header.any { it in ALIASES["date"]!! } && (header.any { it in ALIASES["notes"]!! } || header.any { it == "emotiploc" }) -> ImportType.TASTINGS
        header.any { it in ALIASES["domain"]!! } && header.any { it in ALIASES["vintage"]!! } -> ImportType.BOTTLES
        header.any { it in ALIASES["cols"]!! } || (header.any { it == "nom" } && header.size <= 5) -> ImportType.RACKS
        header.any { it == "région" } -> ImportType.PRODUCERS
        header.any { it == "type" } && header.any { it == "nom" } -> ImportType.SUPPLIERS
        else -> ImportType.BOTTLES // Default to bottles if ambiguous
    }

    private fun List<String>.field(key: String, index: Map<String, Int>): String? {
        val aliases = ALIASES[key] ?: return null
        val alias = aliases.firstOrNull { it.lowercase().trim() in index } ?: return null
        val i = index[alias.lowercase().trim()] ?: return null
        if (i < size) {
            var v = this[i].trim()
            if (v.startsWith("\"") && v.endsWith("\"")) {
                v = v.substring(1, v.length - 1).replace("\"\"", "\"")
            }
            if (v.isNotEmpty() && v != "\"\"") return v
        }
        return null
    }

    /** Read a PLOC column by exact header (avoids alias clashes, e.g. rack "Nom" vs "Nom du vin"). */
    private fun List<String>.plocColumn(header: String, index: Map<String, Int>): String? {
        val i = index[header.lowercase()] ?: return null
        if (i >= size) return null
        var v = this[i].trim()
        if (v.startsWith("\"") && v.endsWith("\"")) {
            v = v.substring(1, v.length - 1).replace("\"\"", "\"")
        }
        return v.takeIf { it.isNotEmpty() && it != "\"\"" }
    }

    private fun List<String>.toBottle(index: Map<String, Int>): Bottle? {
        val isPloc = "idvin" in index || ("nom du vin" in index && "couleur" in index)
        if (isPloc) return toPlocBottle(index)

        val domain = field("domain", index) ?: field("appellation", index) ?: return null
        val appellation = field("appellation", index) ?: field("provenance", index) ?: ""
        val cuvee = field("cuvee", index).orEmpty()
        val color = parseColor(field("color", index))
        val provenance = field("provenance", index) ?: appellation
        val vintage = field("vintage", index) ?: "NM"
        val id = field("id", index) ?: slug("$domain-$vintage")
        val category = field("category", index)?.let { runCatching { WineCategory.valueOf(it) }.getOrNull() }
            ?: wineCategoryFromText(provenance + " " + appellation)

        return Bottle(
            id = id,
            domain = domain,
            appellation = appellation.ifEmpty { provenance },
            cuvee = cuvee,
            color = color,
            category = category,
            vintage = vintage,
            price = field("price", index).toPriceOr(0),
            quantity = field("quantity", index).toIntOr(1),
            rating = field("rating", index).toDoubleOr(0.0).let { if (it > 5) it / 20.0 else it },
            cellarSpot = field("cellarSpot", index) ?: "—",
            provenance = provenance,
            merchant = field("merchant", index) ?: "—",
            purchaseDate = field("purchaseDate", index) ?: "—",
            occasion = field("occasion", index) ?: "—",
            alcoholLevel = field("alcoholLevel", index).toDoubleOr(0.0),
            sugarLevel = parseSugar(field("sugarLevel", index)),
            favorite = field("favorite", index).toBoolLoose(),
            pairings = field("pairings", index)?.split(";", ",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList(),
            grapes = field("grapes", index)?.split(";", ",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList(),
            drinkFrom = field("drinkFrom", index).toIntOr(0),
            drinkTo = field("drinkTo", index).toIntOr(0),
            drinkNow = field("drinkNow", index)?.toFloatOrNull() ?: 0.5f,
            agingPotential = field("agingPotential", index).toIntOr(0),
            tastingNotes = field("tastingNotes", index) ?: "",
            source = field("source", index)?.let { runCatching { AddSource.valueOf(it) }.getOrNull() } ?: AddSource.MANUAL,
            addedLabel = field("addedLabel", index) ?: "importé",
            addedAt = field("addedAt", index)?.toLongOrNull() ?: 0L,
            ean = field("ean", index).orEmpty(),
        )
    }

    /** PLOC Vins.csv — exact headers to avoid alias clashes (Nom du vin vs Producteur vs Appellation). */
    private fun List<String>.toPlocBottle(index: Map<String, Int>): Bottle? {
        val wineName = plocColumn("nom du vin", index)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val producer = plocColumn("producteur", index)?.trim()?.takeIf { it.isNotEmpty() }
        val appellationCol = plocColumn("appellation", index)?.trim()?.takeIf { it.isNotEmpty() }
        val cuvee = plocColumn("cuvée", index)?.trim()?.takeIf { it.isNotEmpty() }
            ?: plocColumn("cuvee", index)?.trim()?.takeIf { it.isNotEmpty() }
        val region = plocColumn("région", index)?.trim()?.takeIf { it.isNotEmpty() }
            ?: plocColumn("region", index)?.trim()?.takeIf { it.isNotEmpty() }
        val country = plocColumn("pays", index)?.trim()?.takeIf { it.isNotEmpty() }
        val colorRaw = plocColumn("couleur", index)
        val color = parseColor(colorRaw)
        val vintage = plocColumn("millésime", index)?.trim()?.takeIf { it.isNotEmpty() }
            ?: plocColumn("millesime", index)?.trim()?.takeIf { it.isNotEmpty() }
            ?: "NM"
        val id = plocColumn("idvin", index)?.trim()?.takeIf { it.isNotEmpty() }
            ?: slug("$wineName-$vintage")

        // Nom du vin is the display identity; Appellation fills the secondary line;
        // dedicated Cuvée column maps to [Bottle.cuvee] when present.
        val domain = wineName
        val appellation = appellationCol ?: producer.orEmpty()
        val provenance = listOfNotNull(region, country).joinToString(", ").ifBlank { region ?: country ?: "" }
        val category = wineCategoryFromText("$provenance $appellation $wineName $producer ${cuvee.orEmpty()}")
        val (drinkFrom, drinkTo) = parseApogee(plocColumn("apogée", index) ?: plocColumn("apogee", index))

        return Bottle(
            id = id,
            domain = domain,
            appellation = appellation.ifEmpty { provenance.ifEmpty { wineName } },
            cuvee = cuvee.orEmpty(),
            color = color,
            category = category,
            vintage = vintage,
            price = field("price", index).toPriceOr(0),
            quantity = field("quantity", index).toIntOr(0),
            rating = field("rating", index).toDoubleOr(0.0).let { if (it > 5) it / 20.0 else it },
            cellarSpot = "—",
            provenance = provenance.ifEmpty { "—" },
            merchant = "—",
            purchaseDate = "—",
            occasion = "—",
            alcoholLevel = field("alcoholLevel", index).toDoubleOr(0.0),
            sugarLevel = when {
                colorRaw?.lowercase()?.let { "liquor" in it || "moel" in it || "doux" in it } == true ->
                    SugarLevel.MOELLEUX
                else -> parseSugar(field("sugarLevel", index))
            },
            favorite = false,
            pairings = emptyList(),
            grapes = field("grapes", index)?.split(";", ",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList(),
            drinkFrom = drinkFrom,
            drinkTo = drinkTo,
            drinkNow = 0.5f,
            agingPotential = 0,
            tastingNotes = field("tastingNotes", index) ?: "",
            source = AddSource.MANUAL,
            addedLabel = "import PLOC",
            addedAt = 0L,
        )
    }

    /** PLOC "Apogée" is often `2019/2022` or a single year. */
    private fun parseApogee(raw: String?): Pair<Int, Int> {
        if (raw.isNullOrBlank()) return 0 to 0
        val years = Regex("""\d{4}""").findAll(raw).map { it.value.toInt() }.toList()
        return when (years.size) {
            0 -> 0 to 0
            1 -> years[0] to years[0]
            else -> years[0] to years[1]
        }
    }

    private fun List<String>.toRack(index: Map<String, Int>): Rack? {
        val name = field("name", index) ?: return null
        var cols = field("cols", index).toIntOr(6)
        var rows = field("rows", index).toIntOr(6)
        val staggered = field("staggered", index).toBoolLoose()
        val staggerOffset = field("staggerOffset", index).toBoolLoose()
        val format = field("format", index)?.let { runCatching { RackFormat.valueOf(it.uppercase()) }.getOrNull() }
            ?: RackFormat.GRID
        // X-bins group 2×2 cells, so the grid must be even in both dimensions.
        if (format == RackFormat.X) {
            if (cols % 2 != 0) cols += 1
            if (rows % 2 != 0) rows += 1
        }
        return emptyRack(name, cols, rows, staggered).copy(format = format, staggerOffset = staggerOffset)
    }

    private fun List<String>.toTasting(index: Map<String, Int>): Tasting? {
        val wineName = field("wineName", index) ?: field("domain", index) ?: return null
        val date = field("date", index) ?: "—"
        val rating = field("rating", index).toDoubleOr(0.0)
        val notes = field("notes", index) ?: ""
        return Tasting(
            id = slug("$wineName-$date"),
            wineName = wineName,
            date = date,
            rating = rating,
            notes = notes,
            color = parseColor(field("color", index)),
            vintage = field("vintage", index),
            place = field("place", index).orEmpty(),
        )
    }

    private fun List<String>.toProducer(index: Map<String, Int>): Producer? {
        val name = field("name", index) ?: return null
        return Producer(
            id = slug(name),
            name = name,
            region = field("region", index) ?: "",
            country = field("country", index) ?: "",
            website = field("website", index) ?: "",
            email = field("email", index) ?: "",
            phone = field("phone", index) ?: "",
        )
    }

    private fun List<String>.toSupplier(index: Map<String, Int>): Supplier? {
        val name = field("name", index) ?: return null
        return Supplier(
            id = slug(name),
            name = name,
            type = field("type", index) ?: "",
            website = field("website", index) ?: "",
            email = field("email", index) ?: "",
            phone = field("phone", index) ?: "",
        )
    }

    // ---------- helpers ----------

    private fun parseColor(raw: String?): WineColor {
        val v = raw?.lowercase() ?: return WineColor.RED
        if (v.startsWith("#")) return plocHexColor(v)
        return when {
            "ros" in v -> WineColor.ROSE
            "blanc" in v || "white" in v -> WineColor.WHITE
            "pétill" in v || "petill" in v || "spark" in v || "champ" in v || "efferv" in v || "mousseux" in v -> WineColor.SPARKLING
            else -> WineColor.RED
        }
    }

    /** PLOC dégustations export encodes colour as a hex swatch. */
    private fun plocHexColor(hex: String): WineColor = when (hex.uppercase()) {
        "#E18891" -> WineColor.ROSE
        "#FFD374", "#FFF8DC" -> WineColor.WHITE
        "#EDD6B6", "#F5E6C8" -> WineColor.SPARKLING
        else -> WineColor.RED
    }

    private fun parseSugar(raw: String?): SugarLevel {
        val v = raw?.lowercase() ?: return SugarLevel.SEC
        return when {
            "demi" in v -> SugarLevel.DEMI_SEC
            "moel" in v || "doux" in v || "liquor" in v -> SugarLevel.MOELLEUX
            else -> SugarLevel.SEC
        }
    }

    private fun slug(s: String): String =
        s.lowercase().map { if (it.isLetterOrDigit()) it else '-' }.joinToString("").trim('-')

    private fun String?.toIntOr(d: Int): Int =
        this?.filter { it.isDigit() }?.toIntOrNull() ?: d

    /** Euro amounts may use a comma decimal (`7,6`); keep the integer part only. */
    private fun String?.toPriceOr(d: Int): Int {
        val n = this?.replace(',', '.')?.filter { it.isDigit() || it == '.' }?.toDoubleOrNull() ?: return d
        return n.toInt()
    }

    private fun String?.toDoubleOr(d: Double): Double =
        this?.replace(',', '.')?.filter { it.isDigit() || it == '.' }?.toDoubleOrNull() ?: d

    private fun String?.toBoolLoose(): Boolean =
        this?.lowercase() in setOf("true", "1", "oui", "yes", "y")

    /** Quote-aware CSV tokenizer; normalises CRLF and drops fully-blank rows. */
    private fun tokenize(text: String): List<List<String>> {
        val s = text.removePrefix("\uFEFF").replace("\r\n", "\n").replace("\r", "\n")
        val firstLine = s.lineSequence().firstOrNull { it.isNotBlank() } ?: ""
        val separator = if (firstLine.count { it == ';' } > firstLine.count { it == ',' }) ';' else ','

        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        var field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                inQuotes -> when {
                    c == '"' && i + 1 < s.length && s[i + 1] == '"' -> { field.append('"'); i++ }
                    c == '"' -> inQuotes = false
                    else -> field.append(c)
                }
                c == '"' -> inQuotes = true
                c == separator -> { row.add(field.toString()); field = StringBuilder() }
                c == '\n' -> { row.add(field.toString()); rows.add(row); row = mutableListOf(); field = StringBuilder() }
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) { row.add(field.toString()); rows.add(row) }
        return rows.filter { cells -> cells.any { it.isNotBlank() } }
    }
}
