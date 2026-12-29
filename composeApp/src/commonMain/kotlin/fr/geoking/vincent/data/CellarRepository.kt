package fr.geoking.vincent.data

import fr.geoking.vincent.model.Bottle

/**
 * Persistence seam for the cellar. [Cellar] keeps the reactive in-memory state for
 * the UI; an implementation of this interface (Room on Android — see
 * `androidMain/.../db/RoomCellarRepository`) provides durable storage behind it.
 *
 * Kept in commonMain so the UI never depends on the platform persistence engine.
 */
interface CellarRepository {
    suspend fun loadAll(): List<Bottle>
    suspend fun upsert(bottle: Bottle)

    /**
     * Insert or replace every bottle. Implementations should run as one transaction
     * so a failure leaves the store unchanged.
     */
    suspend fun upsertAll(bottles: List<Bottle>) {
        bottles.forEach { upsert(it) }
    }

    suspend fun delete(id: String)
    suspend fun deleteAll()
    suspend fun count(): Int
}
