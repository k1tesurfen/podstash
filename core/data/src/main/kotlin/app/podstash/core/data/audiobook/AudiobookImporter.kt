package app.podstash.core.data.audiobook

import android.net.Uri
import androidx.room.withTransaction
import app.podstash.core.data.db.EpisodeEntity
import app.podstash.core.data.db.PodcastEntity
import app.podstash.core.data.db.PodstashDatabase
import app.podstash.core.data.db.toModel
import app.podstash.core.data.repository.AudiobookFiles
import app.podstash.core.model.Audiobook
import app.podstash.core.model.AutoQueueMode
import app.podstash.core.model.DownloadState
import app.podstash.core.model.NaturalOrder
import app.podstash.core.model.PodcastKind
import app.podstash.core.model.StableIds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.Clock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/** Progress of an import, for the "Adding …" row on Discover. */
data class AudiobookImportProgress(
    val bookIndex: Int,
    val bookCount: Int,
    val title: String,
    val copiedBytes: Long,
    val totalBytes: Long,
) {
    val percent: Int get() = if (totalBytes <= 0) 0 else ((copiedBytes * 100) / totalBytes).toInt().coerceIn(0, 100)
}

data class AudiobookImportSummary(
    val added: List<String> = emptyList(),
    val alreadyAdded: List<String> = emptyList(),
    val failed: List<Pair<String, String>> = emptyList(),
) {
    val nothingFound: Boolean get() = added.isEmpty() && alreadyAdded.isEmpty() && failed.isEmpty()
}

/**
 * Adds audiobooks from a picked folder (design/AUDIOBOOKS.md): either one book's folder or a parent folder whose
 * book folders are all added. Files are copied into podstash's storage; metadata comes from the MP3 tags, a cover
 * image in the folder (or the embedded cover) and an optional `podstash.json` that overrides any value. Books that
 * were already added (same title + author) are skipped.
 */
@Singleton
class AudiobookImporter(
    private val db: PodstashDatabase,
    private val files: AudiobookFiles,
    private val probe: AudioProbe,
    private val clock: Clock,
) {
    @Inject
    constructor(db: PodstashDatabase, files: AudiobookFiles, clock: Clock) : this(db, files, AndroidAudioProbe(), clock)

    suspend fun import(
        root: SourceFolder,
        onProgress: (AudiobookImportProgress) -> Unit = {},
    ): AudiobookImportSummary =
        withContext(Dispatchers.IO) {
            val books = bookFolders(root, depth = 0)
            var summary = AudiobookImportSummary()
            books.forEachIndexed { i, folder ->
                coroutineContext.ensureActive()
                summary =
                    try {
                        when (
                            val r =
                                importBook(folder) { title, done, total ->
                                    onProgress(AudiobookImportProgress(i + 1, books.size, title, done, total))
                                }
                        ) {
                            is BookResult.Added -> summary.copy(added = summary.added + r.title)
                            is BookResult.AlreadyAdded -> summary.copy(alreadyAdded = summary.alreadyAdded + r.title)
                        }
                    } catch (e: IOException) {
                        summary.copy(failed = summary.failed + (folder.name to (e.message ?: "Couldn't copy the files")))
                    } catch (e: IllegalArgumentException) {
                        summary.copy(failed = summary.failed + (folder.name to (e.message ?: "Couldn't read the book")))
                    }
            }
            summary
        }

    private sealed interface BookResult {
        data class Added(
            val id: String,
            val title: String,
        ) : BookResult

        data class AlreadyAdded(
            val title: String,
        ) : BookResult
    }

    /** A folder with audio files is a book; otherwise its subfolders are searched (a parent folder of several books). */
    private fun bookFolders(
        folder: SourceFolder,
        depth: Int,
    ): List<SourceFolder> =
        when {
            folder.files().any { Audiobook.isAudio(it.name) } -> listOf(folder)
            depth >= MAX_DEPTH -> emptyList()
            else -> folder.folders().sortedWith { a, b -> NaturalOrder.compare(a.name, b.name) }.flatMap { bookFolders(it, depth + 1) }
        }

    private suspend fun importBook(
        folder: SourceFolder,
        progress: (title: String, copied: Long, total: Long) -> Unit,
    ): BookResult {
        val all = folder.files()
        val overrides =
            all.firstOrNull { it.name.equals(BookOverrides.FILE_NAME, ignoreCase = true) }
                ?.let { f -> BookOverrides.parse(f.open().use { it.readBytes().decodeToString() }) }
                ?: BookOverrides()
        val audio = all.filter { Audiobook.isAudio(it.name) }.sortedWith { a, b -> NaturalOrder.compare(a.name, b.name) }
        val coverName = Audiobook.coverFile(all.map { it.name })
        val cover = all.firstOrNull { it.name == coverName }
        val total = audio.sumOf { it.size } + (cover?.size ?: 0)
        if (files.root.apply { mkdirs() }.usableSpace in 1 until total + FREE_SPACE_MARGIN) throw IOException("Not enough storage")

        val staging = File(files.root, ".adding-${UUID.randomUUID()}").apply { mkdirs() }
        try {
            var copied = 0L
            var title = overrides.title ?: folder.name

            fun copy(f: SourceFile): File {
                val target = File(staging, safeName(f.name))
                f.open().use { input ->
                    target.outputStream().use { out ->
                        val buf = ByteArray(BUFFER)
                        var lastReport = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            copied += n
                            if (copied - lastReport >= REPORT_EVERY_BYTES) {
                                lastReport = copied
                                progress(title, copied, total)
                            }
                        }
                    }
                }
                return target
            }

            // the first file tells who the book is: stop early (before copying everything) if it was added already
            progress(title, 0, total)
            val first = copy(audio.first())
            val firstTags = probe.tags(first, withPicture = false)
            title = overrides.title ?: firstTags.album ?: folder.name
            val author = overrides.author ?: firstTags.artist ?: firstTags.albumArtist ?: ""
            val id = StableIds.audiobookId(title, author)
            if (db.podcastDao().get(id) != null) return BookResult.AlreadyAdded(title)

            val copiedAudio = listOf(first) + audio.drop(1).map { coroutineContext.ensureActive().let { _ -> copy(it) } }
            val copiedCover = cover?.let { copy(it) }
            progress(title, total, total)

            val tags = copiedAudio.associate { it.name to if (it == first) firstTags else probe.tags(it, withPicture = false) }
            val ordered =
                Audiobook.chapterOrder(
                    copiedAudio.map {
                        Audiobook.ChapterFile(it.name, tags.getValue(it.name).track, tags.getValue(it.name).disc)
                    },
                )
                    .map { cf -> copiedAudio.first { it.name == cf.fileName } }

            val dir = files.bookDir(id)
            dir.deleteRecursively()
            if (!staging.renameTo(dir)) throw IOException("Couldn't store the book")
            val chapterFiles = ordered.map { File(dir, it.name) }
            val coverFile =
                copiedCover?.let { File(dir, it.name) }
                    ?: probe.tags(chapterFiles.first(), withPicture = true).picture?.let { bytes ->
                        File(dir, if (bytes.isPng()) "cover.png" else "cover.jpg").apply { writeBytes(bytes) }
                    }

            val now = clock.millis()
            val book =
                PodcastEntity(
                    id = id,
                    feedUrl = StableIds.audiobookFeedUrl(id),
                    title = title,
                    author = author,
                    artworkUrl = coverFile?.let { Uri.fromFile(it).toString() },
                    description = overrides.description ?: firstTags.comment ?: "",
                    autoQueueMode = AutoQueueMode.OFF,
                    subscribedAt = now,
                    updatedAt = now,
                    kind = PodcastKind.AUDIOBOOK,
                    narrator = overrides.narrator ?: firstTags.composer ?: "",
                    series = overrides.series,
                    seriesNumber = overrides.number,
                    year = overrides.year ?: firstTags.year,
                )
            val chapters =
                chapterFiles.mapIndexed { i, f ->
                    EpisodeEntity(
                        id = StableIds.chapterId(id, f.name),
                        podcastId = id,
                        guid = f.name,
                        title = overrides.chapters.getOrNull(i)?.ifEmpty { null } ?: tags.getValue(f.name).title ?: f.nameWithoutExtension,
                        // chapter order doubles as release order: "older" episodes are earlier chapters
                        publishedAt = now + i,
                        durationMs = probe.durationMs(f),
                        audioUrl = Uri.fromFile(f).toString(),
                        mimeType = mimeFor(f.extension),
                        sizeBytes = f.length(),
                        downloadState = DownloadState.LOCAL,
                        localPath = f.path,
                        downloadedBytes = f.length(),
                        firstSeenAt = now,
                        updatedAt = now,
                        chapterNumber = i + 1,
                    )
                }
            db.withTransaction {
                val existing = db.podcastDao().audiobooks()
                val at = Audiobook.insertionIndex(existing.map { it.toModel() }, book.toModel())
                val order = existing.toMutableList().apply { add(at, book) }
                db.podcastDao().upsert(book)
                db.episodeDao().insertNew(chapters)
                order.forEachIndexed { i, p -> db.podcastDao().setSortIndex(p.id, i, now) }
            }
            return BookResult.Added(id, title)
        } finally {
            if (staging.exists()) staging.deleteRecursively()
        }
    }

    private fun safeName(name: String) = name.replace('/', '_').replace('\u0000', '_').ifBlank { "file" }

    private fun ByteArray.isPng() = size > 4 && this[0] == 0x89.toByte() && this[1] == 'P'.code.toByte()

    private fun mimeFor(ext: String) =
        when (ext.lowercase()) {
            "mp3" -> "audio/mpeg"
            "m4a", "m4b" -> "audio/mp4"
            "aac" -> "audio/aac"
            "ogg" -> "audio/ogg"
            "opus" -> "audio/opus"
            "flac" -> "audio/flac"
            else -> null
        }

    companion object {
        private const val MAX_DEPTH = 3
        private const val BUFFER = 64 * 1024
        private const val REPORT_EVERY_BYTES = 1024 * 1024L
        private const val FREE_SPACE_MARGIN = 50L * 1024 * 1024
    }
}
