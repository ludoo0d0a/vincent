package fr.geoking.vincent.ai

import fr.geoking.vincent.data.Cellar
import fr.geoking.vincent.data.CellarRepository
import fr.geoking.vincent.data.LabelImageSaver
import fr.geoking.vincent.model.AddSource
import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.model.BottlePhotoKind
import fr.geoking.vincent.model.WineCategory
import fr.geoking.vincent.model.WineColor
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GroupPhotoCommitTest {

    private val repo = RecordingRepo()

    @BeforeTest
    fun setUp() = runBlocking {
        repo.reset()
        Cellar.bottles.clear()
        Cellar.recent.clear()
        Cellar.addedThisMonth = 0
        Cellar.bootstrap(repo, shouldSeed = false)
    }

    @AfterTest
    fun tearDown() = runBlocking {
        Cellar.clearAll()
        repo.reset()
    }

    private fun bottle(id: String, domain: String) = Bottle(
        id = id,
        domain = domain,
        appellation = "Bandol",
        color = WineColor.RED,
        category = WineCategory.PROVENCE,
        vintage = "2018",
        price = 0,
        quantity = 1,
        rating = 0.0,
        cellarSpot = "--",
        provenance = "",
        merchant = "--",
        purchaseDate = "",
        occasion = "",
        source = AddSource.PHOTO,
    )

    @Test
    fun missingCrop_fallsBackToGroupPhotoPerIndex() = runBlocking {
        val saver = MemorySaver()
        val source = byteArrayOf(9, 9, 9)
        val bottles = listOf(bottle("new-a", "A"), bottle("new-b", "B"), bottle("new-c", "C"))
        val crops = listOf(byteArrayOf(1), null, byteArrayOf())
        val outcome = GroupPhotoCommit.commit(bottles, crops, source, saver)
        assertTrue(outcome.ok)
        assertEquals(3, Cellar.bottles.size)
        assertTrue(saver.bytesFor("new-a")!!.contentEquals(byteArrayOf(1)))
        assertTrue(saver.bytesFor("new-b")!!.contentEquals(source), "null crop uses group photo")
        assertTrue(saver.bytesFor("new-c")!!.contentEquals(source), "empty crop uses group photo")
    }

    @Test
    fun failingRepository_savesNothingAndDeletesCrops() = runBlocking {
        repo.failUpsertAll = true
        val saver = MemorySaver()
        val bottles = listOf(bottle("new-x", "X"), bottle("new-y", "Y"))
        val outcome = GroupPhotoCommit.commit(
            bottles = bottles,
            cropJpegs = listOf(byteArrayOf(3), byteArrayOf(4)),
            sourceJpeg = byteArrayOf(0),
            saver = saver,
        )
        assertFalse(outcome.ok)
        assertTrue(Cellar.bottles.isEmpty())
        assertEquals(0, repo.count())
        assertTrue(saver.savedUris.isEmpty(), "written crops must be deleted")
    }

    @Test
    fun successfulCommit_isOneBatchInsert() = runBlocking {
        val saver = MemorySaver()
        val bottles = listOf(bottle("new-p", "P"), bottle("new-q", "Q"))
        val outcome = GroupPhotoCommit.commit(
            bottles,
            listOf(byteArrayOf(5), byteArrayOf(6)),
            byteArrayOf(0),
            saver,
        )
        assertTrue(outcome.ok)
        assertEquals(1, repo.upsertAllCalls)
        assertEquals(2, repo.count())
        assertEquals(2, Cellar.bottles.size)
    }
}

private class MemorySaver : LabelImageSaver {
    private val store = linkedMapOf<String, ByteArray>()
    val savedUris: Set<String> get() = store.keys

    override suspend fun save(jpeg: ByteArray, bottleId: String, kind: BottlePhotoKind): String {
        val uri = "mem://$bottleId-${kind.suffix}"
        store[uri] = jpeg
        return uri
    }

    override suspend fun delete(uri: String) {
        store.remove(uri)
    }

    fun bytesFor(bottleId: String): ByteArray? = store["mem://$bottleId-label"]
}

private class RecordingRepo : CellarRepository {
    private val store = linkedMapOf<String, Bottle>()
    var failUpsertAll = false
    var upsertAllCalls = 0

    fun reset() {
        store.clear()
        failUpsertAll = false
        upsertAllCalls = 0
    }

    override suspend fun loadAll(): List<Bottle> = store.values.toList()

    override suspend fun upsert(bottle: Bottle) {
        store[bottle.id] = bottle
    }

    override suspend fun upsertAll(bottles: List<Bottle>) {
        upsertAllCalls++
        if (failUpsertAll) error("upsertAll failed")
        bottles.forEach { store[it.id] = it }
    }

    override suspend fun delete(id: String) {
        store.remove(id)
    }

    override suspend fun deleteAll() {
        store.clear()
    }

    override suspend fun count(): Int = store.size
}
