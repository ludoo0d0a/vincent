package fr.geoking.vincent.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import fr.geoking.vincent.getCurrentYear
import fr.geoking.vincent.model.AgingStatus
import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.model.BottlePhotoKind
import fr.geoking.vincent.model.ColorBreakdown
import fr.geoking.vincent.model.SampleData
import fr.geoking.vincent.model.WineColor
import fr.geoking.vincent.model.withPhoto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Single source of truth for the cellar. Holds Compose snapshot state, so any
 * composable that reads [bottles] (directly or via the derived helpers) recomposes
 * when a bottle is added, served, or favourited.
 *
 * Bound to a [CellarRepository] (Room) via [bootstrap]: persisted bottles load on
 * launch (empty on first install), and every mutation is written through to disk.
 * Demo bottles are inserted only via [seedDemoData] (Settings / Data management).
 * The UI never sees the persistence engine.
 */
private fun calculateAddedThisMonth(bottles: List<Bottle>): Int {
    val now = fr.geoking.vincent.getCurrentTimeMillis()
    val thirtyDaysAgo = now - 2592000000L
    return bottles.count { it.addedAt >= thirtyDaysAgo }
}

object Cellar {

    val bottles = mutableStateListOf<Bottle>()
    val recent = mutableStateListOf<Bottle>()

    var addedThisMonth by mutableStateOf(0)

    private var repo: CellarRepository? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    /** Bumped on [clearAll] so in-flight [persist] upserts cannot recreate wiped rows. */
    private var generation = 0

    /**
     * Wire a persistent store. When [shouldSeed] is true and the DB is empty,
     * [SampleData] is persisted (manual/demo path). Production first launch passes
     * `shouldSeed = false` so the cellar stays empty. Call once at app start.
     */
    suspend fun bootstrap(repository: CellarRepository, shouldSeed: Boolean = false) {
        repo = repository
        val persisted = repository.loadAll()
        if (persisted.isEmpty() && shouldSeed) {
            val seed = SampleData.bottles
            seed.forEach { repository.upsert(it) }
            bottles.clear(); bottles.addAll(seed)
            recent.clear(); recent.addAll(seed.take(6))
            addedThisMonth = SampleData.addedThisMonth
        } else {
            bottles.clear(); bottles.addAll(persisted)
            recent.clear(); recent.addAll(persisted.take(6))
            addedThisMonth = calculateAddedThisMonth(persisted)
        }
    }

    suspend fun seedDemoData() {
        val r = repo ?: return
        val seed = SampleData.bottles
        seed.forEach { r.upsert(it) }
        bottles.clear()
        bottles.addAll(seed)
        recent.clear()
        recent.addAll(seed.take(6))
        addedThisMonth = SampleData.addedThisMonth
    }

    /** Reload in-memory state from Room after a cloud merge (keeps photos local). */
    suspend fun reloadFromRepository() {
        val r = repo ?: return
        val persisted = r.loadAll()
        bottles.clear(); bottles.addAll(persisted)
        recent.clear(); recent.addAll(persisted.take(6))
    }

    // --- reads (call inside composition to observe changes) ---

    fun bottle(id: String): Bottle? = bottles.firstOrNull { it.id == id }

    val favorites: List<Bottle> get() = bottles.filter { it.favorite }

    fun totalBottles(): Int = bottles.sumOf { it.quantity }
    fun references(): Int = bottles.size
    fun estimatedValue(): Int = bottles.sumOf { it.price * it.quantity }
    fun averagePrice(): Int = estimatedValue() / totalBottles().coerceAtLeast(1)
    /**
     * Bottles currently in their drink window (READY / AT_PEAK / DRINK_SOON),
     * counted by quantity. Uses the live calendar year rather than the stale
     * stored [Bottle.drinkNow] snapshot (which is often a default 0.5f).
     */
    fun readyToDrink(currentYear: Int = getCurrentYear()): Int =
        bottles.sumOf { b ->
            when (b.agingStatus(currentYear)) {
                AgingStatus.READY, AgingStatus.AT_PEAK, AgingStatus.DRINK_SOON -> b.quantity
                else -> 0
            }
        }

    /** In-stock quantity counts for each [AgingStatus]. */
    fun agingStatusCounts(currentYear: Int = getCurrentYear()): Map<AgingStatus, Int> =
        fr.geoking.vincent.data.agingStatusCounts(bottles.toList(), currentYear)

    /** In-stock bottles at peak or near end of window, most urgent first. */
    fun toOpenSoon(currentYear: Int = getCurrentYear()): List<Bottle> =
        bottlesToOpenSoon(bottles.toList(), currentYear)

    /** In-stock bottles past their drinking window. */
    fun pastWindow(currentYear: Int = getCurrentYear()): List<Bottle> =
        bottlesPastWindow(bottles.toList(), currentYear)

    fun breakdown(): List<ColorBreakdown> {
        val total = totalBottles().coerceAtLeast(1)
        return WineColor.entries
            .map { c -> ColorBreakdown(c, bottles.filter { it.color == c }.sumOf { it.quantity } * 100 / total) }
            .filter { it.percent > 0 }
    }

    /** Bottles matching an optional colour filter, used by the search/results count. */
    fun matching(color: WineColor?): List<Bottle> =
        if (color == null) bottles else bottles.filter { it.color == color }

    /** Text search across domain, appellation and category — for add-form suggestions and lists. */
    fun search(query: String, limit: Int = 8): List<Bottle> {
        val q = query.trim().lowercase()
        if (q.length < 2) return emptyList()
        return bottles
            .filter { b ->
                b.domain.lowercase().contains(q) ||
                    b.appellation.lowercase().contains(q) ||
                    b.cuvee.lowercase().contains(q) ||
                    b.category.short.lowercase().contains(q) ||
                    b.vintage.lowercase().contains(q)
            }
            .distinctBy { "${it.domain}|${it.appellation}|${it.cuvee}|${it.vintage}" }
            .take(limit)
    }

    // --- mutations (update snapshot state immediately, persist asynchronously) ---

    fun addBottle(b: Bottle) {
        val updated = if (b.addedAt == 0L) b.copy(addedAt = fr.geoking.vincent.getCurrentTimeMillis()) else b
        bottles.add(0, updated)
        recent.add(0, updated)
        addedThisMonth += 1
        persist(updated)
    }

    /**
     * Persist every bottle in one repository transaction, then update in-memory state.
     * Returns false and leaves memory + disk unchanged when persistence fails.
     */
    suspend fun addBottles(incoming: List<Bottle>): Boolean {
        if (incoming.isEmpty()) return true
        val now = fr.geoking.vincent.getCurrentTimeMillis()
        val stamped = incoming.map { b ->
            if (b.addedAt == 0L) b.copy(addedAt = now) else b
        }
        val r = repo
        if (r != null) {
            val gen = generation
            try {
                r.upsertAll(stamped)
            } catch (_: Exception) {
                return false
            }
            if (gen != generation) return false
        }
        for (b in stamped.asReversed()) {
            bottles.add(0, b)
            recent.add(0, b)
            addedThisMonth += 1
        }
        stamped.forEach { cloudSyncPushBottle(it) }
        return true
    }

    fun updateBottle(updated: Bottle) {
        val i = bottles.indexOfFirst { it.id == updated.id }
        if (i >= 0) {
            bottles[i] = updated
            val ri = recent.indexOfFirst { it.id == updated.id }
            if (ri >= 0) recent[ri] = updated
            persist(updated)
        }
    }

    fun adjustQuantity(id: String, delta: Int) {
        val i = bottles.indexOfFirst { it.id == id }
        if (i >= 0) {
            val updated = bottles[i].copy(quantity = (bottles[i].quantity + delta).coerceAtLeast(0))
            bottles[i] = updated
            persist(updated)
        }
    }

    fun toggleFavorite(id: String) {
        val i = bottles.indexOfFirst { it.id == id }
        if (i >= 0) {
            val updated = bottles[i].copy(favorite = !bottles[i].favorite)
            bottles[i] = updated
            persist(updated)
        }
    }

    fun updatePhoto(id: String, kind: BottlePhotoKind, uri: String?) {
        val i = bottles.indexOfFirst { it.id == id }
        if (i >= 0) {
            val updated = bottles[i].withPhoto(kind, uri)
            bottles[i] = updated
            recent.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.let { recent[it] = updated }
            persist(updated)
        }
    }

    /** Serialise the whole cellar to Vincent CSV (round-trip importable). */
    fun exportCsv(): String = CsvFormat.toCsv(bottles)

    /** Merge imported bottles by id (add or replace), persisting each. */
    fun importBottles(incoming: List<Bottle>): Int {
        val now = fr.geoking.vincent.getCurrentTimeMillis()
        incoming.forEach { b ->
            val updated = if (b.addedAt == 0L) b.copy(addedAt = now) else b
            val i = bottles.indexOfFirst { it.id == updated.id }
            if (i >= 0) bottles[i] = updated else bottles.add(0, updated)
            persist(updated)
        }
        return incoming.size
    }

    suspend fun clearAll() {
        generation++
        bottles.clear()
        recent.clear()
        addedThisMonth = 0
        repo?.deleteAll()
    }

    private fun persist(b: Bottle) {
        val r = repo ?: return
        val gen = generation
        scope.launch {
            if (gen != generation) return@launch
            r.upsert(b)
            cloudSyncPushBottle(b)
        }
    }
}
