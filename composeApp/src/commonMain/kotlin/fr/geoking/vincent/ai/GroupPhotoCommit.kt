package fr.geoking.vincent.ai

import fr.geoking.vincent.data.Cellar
import fr.geoking.vincent.data.LabelImageSaver
import fr.geoking.vincent.model.AddSource
import fr.geoking.vincent.model.Bottle
import fr.geoking.vincent.model.BottlePhotoKind

/**
 * Persist a confirmed group-photo batch: write every crop first, insert all bottles
 * in one repository transaction, then report success. On any failure, delete crops
 * already written and save nothing.
 */
object GroupPhotoCommit {

    data class Outcome(
        val ok: Boolean,
        val bottles: List<Bottle> = emptyList(),
    )

    /**
     * [cropJpegs] aligns 1:1 with [bottles]. A missing or empty crop at index i
     * falls back to [sourceJpeg] for that bottle only.
     */
    suspend fun commit(
        bottles: List<Bottle>,
        cropJpegs: List<ByteArray?>,
        sourceJpeg: ByteArray,
        saver: LabelImageSaver,
        persist: suspend (List<Bottle>) -> Boolean = { Cellar.addBottles(it) },
    ): Outcome {
        if (bottles.isEmpty()) return Outcome(ok = false)
        val written = mutableListOf<String>()
        return try {
            val withPhotos = bottles.mapIndexed { index, bottle ->
                val crop = cropJpegs.getOrNull(index)?.takeIf { it.isNotEmpty() } ?: sourceJpeg
                val uri = saver.save(crop, bottle.id, BottlePhotoKind.LABEL)
                written += uri
                bottle.copy(photoLabel = uri, source = AddSource.PHOTO)
            }
            val persisted = persist(withPhotos)
            if (!persisted) {
                written.forEach { saver.delete(it) }
                Outcome(ok = false)
            } else {
                Outcome(ok = true, bottles = withPhotos)
            }
        } catch (_: Exception) {
            written.forEach { runCatching { saver.delete(it) } }
            Outcome(ok = false)
        }
    }
}
