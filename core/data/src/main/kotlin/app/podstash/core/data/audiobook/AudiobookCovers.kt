package app.podstash.core.data.audiobook

import android.net.Uri
import app.podstash.core.data.db.PodstashDatabase
import app.podstash.core.data.repository.AudiobookFiles
import app.podstash.core.model.PodcastKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Book settings → Cover: replaces a book's cover with an image file the user picked (e.g. from Downloads).
 * The image is copied into the book's folder; the old cover file is deleted.
 */
@Singleton
class AudiobookCovers
    @Inject
    constructor(
        private val db: PodstashDatabase,
        private val files: AudiobookFiles,
        private val clock: Clock,
    ) {
        sealed interface Result {
            data object Replaced : Result

            data class Failed(
                val reason: String,
            ) : Result
        }

        suspend fun replace(
            bookId: String,
            image: InputStream,
        ): Result =
            withContext(Dispatchers.IO) {
                val book = db.podcastDao().get(bookId)
                if (book == null || book.kind != PodcastKind.AUDIOBOOK) return@withContext Result.Failed("Book not found")
                val bytes = image.readNBytes(MAX_BYTES + 1)
                if (bytes.size > MAX_BYTES) return@withContext Result.Failed("Image is too large (max 20 MB)")
                val ext = imageExtension(bytes) ?: return@withContext Result.Failed("Not a JPEG, PNG or WebP image")
                val dir = files.bookDir(bookId).apply { mkdirs() }
                // a new name each time, so image caches never show the previous cover
                val target = File(dir, "cover-${clock.millis()}.$ext")
                target.writeBytes(bytes)
                val old = book.artworkUrl?.let { Uri.parse(it).path }?.let(::File)
                db.podcastDao().upsert(book.copy(artworkUrl = Uri.fromFile(target).toString(), artHue = null, updatedAt = clock.millis()))
                if (old != null && old != target && old.parentFile?.canonicalPath == dir.canonicalPath) old.delete()
                Result.Replaced
            }

        companion object {
            private const val MAX_BYTES = 20 * 1024 * 1024

            /** By content, not by file name: JPEG, PNG or WebP, else null. */
            fun imageExtension(b: ByteArray): String? =
                when {
                    b.size > 3 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte() && b[2] == 0xFF.toByte() -> "jpg"
                    b.size > 8 && b[0] == 0x89.toByte() && ascii(b, 1, 3) == "PNG" -> "png"
                    b.size > 12 && ascii(b, 0, 4) == "RIFF" && ascii(b, 8, 4) == "WEBP" -> "webp"
                    else -> null
                }

            private fun ascii(
                b: ByteArray,
                at: Int,
                length: Int,
            ) = String(b, at, length, Charsets.ISO_8859_1)
        }
    }
