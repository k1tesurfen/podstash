package app.podstash.core.data.audiobook

import android.content.ContentResolver
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.InputStream

/** A folder the user picked (or one inside it). */
interface SourceFolder {
    val name: String

    fun files(): List<SourceFile>

    fun folders(): List<SourceFolder>
}

interface SourceFile {
    val name: String
    val size: Long

    fun open(): InputStream
}

/** A plain directory (tests, debug builds). */
class FileSourceFolder(
    private val dir: File,
) : SourceFolder {
    override val name: String get() = dir.name

    override fun files(): List<SourceFile> =
        dir.listFiles()?.filter { it.isFile }?.map { f ->
            object : SourceFile {
                override val name = f.name
                override val size = f.length()

                override fun open(): InputStream = f.inputStream()
            }
        }.orEmpty()

    override fun folders(): List<SourceFolder> = dir.listFiles()?.filter { it.isDirectory }?.map(::FileSourceFolder).orEmpty()
}

/** A folder from the Android folder picker (Storage Access Framework tree URI). */
class DocumentSourceFolder(
    private val resolver: ContentResolver,
    private val treeUri: Uri,
    private val documentId: String = DocumentsContract.getTreeDocumentId(treeUri),
    override val name: String = "",
) : SourceFolder {
    private data class Child(
        val id: String,
        val name: String,
        val mime: String,
        val size: Long,
    )

    private val children: List<Child> by lazy {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId)
        val columns =
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
            )
        resolver.query(uri, columns, null, null, null)?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(Child(c.getString(0), c.getString(1).orEmpty(), c.getString(2).orEmpty(), if (c.isNull(3)) 0 else c.getLong(3)))
                }
            }
        }.orEmpty()
    }

    override fun files(): List<SourceFile> =
        children.filter { it.mime != DocumentsContract.Document.MIME_TYPE_DIR }.map { child ->
            object : SourceFile {
                override val name = child.name
                override val size = child.size

                override fun open(): InputStream =
                    resolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(treeUri, child.id))
                        ?: throw java.io.FileNotFoundException(child.name)
            }
        }

    override fun folders(): List<SourceFolder> =
        children.filter {
            it.mime == DocumentsContract.Document.MIME_TYPE_DIR
        }.map { DocumentSourceFolder(resolver, treeUri, it.id, it.name) }

    companion object {
        /** The picked folder itself, with its display name. */
        fun root(
            resolver: ContentResolver,
            treeUri: Uri,
        ): DocumentSourceFolder {
            val id = DocumentsContract.getTreeDocumentId(treeUri)
            val name =
                resolver.query(
                    DocumentsContract.buildDocumentUriUsingTree(treeUri, id),
                    arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: id.substringAfterLast(':').substringAfterLast('/')
            return DocumentSourceFolder(resolver, treeUri, id, name)
        }
    }
}

/** Reads tags and durations of copied chapter files. */
interface AudioProbe {
    fun tags(
        file: File,
        withPicture: Boolean,
    ): AudioTags

    /** Duration in ms, or 0 if unknown (the player fills it in later). */
    fun durationMs(file: File): Long
}

/** MP3: our ID3 reader (it also reads comments). Other formats: Android's MediaMetadataRetriever. */
class AndroidAudioProbe : AudioProbe {
    override fun tags(
        file: File,
        withPicture: Boolean,
    ): AudioTags {
        if (file.extension.equals("mp3", ignoreCase = true)) {
            val id3 = file.inputStream().buffered().use { Id3Reader.read(it, withPicture) }
            if (id3 != AudioTags()) return id3
        }
        return retrieve(file) { r ->
            AudioTags(
                title = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),
                album = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                artist = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                albumArtist = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST),
                composer = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COMPOSER),
                track = AudioTags.number(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)),
                disc = AudioTags.number(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)),
                year =
                    AudioTags.year(
                        r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)
                            ?: r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE),
                    ),
                picture = if (withPicture) r.embeddedPicture else null,
            )
        } ?: AudioTags()
    }

    override fun durationMs(file: File): Long =
        retrieve(file) { it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() } ?: 0

    private fun <T> retrieve(
        file: File,
        block: (MediaMetadataRetriever) -> T,
    ): T? =
        runCatching {
            MediaMetadataRetriever().use { r ->
                r.setDataSource(file.path)
                block(r)
            }
        }.getOrNull()
}

/** The optional `podstash.json` in a book folder; every field overrides the tags (design/AUDIOBOOKS.md). */
data class BookOverrides(
    val title: String? = null,
    val series: String? = null,
    val number: Double? = null,
    val author: String? = null,
    val narrator: String? = null,
    val description: String? = null,
    val year: Int? = null,
    val chapters: List<String> = emptyList(),
) {
    companion object {
        const val FILE_NAME = "podstash.json"

        /** @throws IllegalArgumentException when the file isn't a JSON object. */
        fun parse(json: String): BookOverrides {
            val o =
                try {
                    JSONObject(json)
                } catch (e: JSONException) {
                    throw IllegalArgumentException("podstash.json is not valid JSON", e)
                }

            fun str(key: String) = if (o.has(key) && !o.isNull(key)) o.optString(key).trim().ifEmpty { null } else null

            fun num(key: String) = if (o.has(key) && !o.isNull(key)) o.optString(key).trim().replace(',', '.').toDoubleOrNull() else null
            val chapters = o.optJSONArray("chapters")
            return BookOverrides(
                title = str("title"),
                series = str("series"),
                number = num("number"),
                author = str("author"),
                narrator = str("narrator"),
                description = str("description"),
                year = num("year")?.toInt(),
                chapters = if (chapters == null) emptyList() else (0 until chapters.length()).map { chapters.optString(it).trim() },
            )
        }
    }
}
