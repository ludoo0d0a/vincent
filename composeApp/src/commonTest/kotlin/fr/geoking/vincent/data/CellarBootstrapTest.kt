package fr.geoking.vincent.data

import fr.geoking.vincent.model.AddSource
import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.model.SampleData
import fr.geoking.vincent.model.WineCategory
import fr.geoking.vincent.model.WineColor
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class CellarBootstrapTest {

    private val repo = InMemoryCellarRepository()

    @BeforeTest
    fun setUp() = runBlocking {
        repo.deleteAll()
        Cellar.bottles.clear()
        Cellar.recent.clear()
        Cellar.addedThisMonth = 0
    }

    @AfterTest
    fun tearDown() = runBlocking {
        repo.deleteAll()
        Cellar.bottles.clear()
        Cellar.recent.clear()
        Cellar.addedThisMonth = 0
    }

    @Test
    fun firstLaunchWithoutSeed_leavesEmptyCellar() = runBlocking {
        assertTrue(repo.loadAll().isEmpty())
        Cellar.bootstrap(repo, shouldSeed = false)
        assertEquals(0, Cellar.bottles.size)
        assertEquals(0, Cellar.totalBottles())
        assertTrue(repo.loadAll().isEmpty())
    }

    @Test
    fun manualSeedStillWorks() = runBlocking {
        Cellar.bootstrap(repo, shouldSeed = false)
        assertEquals(0, Cellar.bottles.size)

        Cellar.bootstrap(repo, shouldSeed = true)
        assertEquals(SampleData.bottles.size, Cellar.bottles.size)
        assertEquals(SampleData.bottles.size, repo.loadAll().size)
    }

    @Test
    fun seedDemoData_insertsSampleBottles() = runBlocking {
        Cellar.bootstrap(repo, shouldSeed = false)
        Cellar.seedDemoData()
        assertEquals(SampleData.bottles.size, Cellar.bottles.size)
        assertTrue(Cellar.bottles.any { it.id == SampleData.bottles.first().id })
    }

    @Test
    fun bootstrapLoadsPersistedBottlesWithoutReseeding() = runBlocking {
        val existing = Bottle(
            id = "user-1",
            domain = "User Wine",
            appellation = "Alsace",
            color = WineColor.WHITE,
            category = WineCategory.OTHER,
            vintage = "2022",
            price = 12,
            quantity = 1,
            rating = 0.0,
            cellarSpot = "A1",
            provenance = "Alsace",
            merchant = "—",
            purchaseDate = "—",
            occasion = "—",
            source = AddSource.MANUAL,
        )
        repo.upsert(existing)
        Cellar.bootstrap(repo, shouldSeed = true) // shouldSeed ignored when DB is non-empty
        assertEquals(1, Cellar.bottles.size)
        assertEquals("user-1", Cellar.bottles.first().id)
    }
}

private class InMemoryCellarRepository : CellarRepository {
    private val store = linkedMapOf<String, Bottle>()

    override suspend fun loadAll(): List<Bottle> = store.values.toList()

    override suspend fun upsert(bottle: Bottle) {
        store[bottle.id] = bottle
    }

    override suspend fun delete(id: String) {
        store.remove(id)
    }

    override suspend fun deleteAll() {
        store.clear()
    }

    override suspend fun count(): Int = store.size
}
