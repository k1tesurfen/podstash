package app.podstash.core.data.audiobook

import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.charset.Charset

/** What an audio file's tags say about its book and chapter (design/AUDIOBOOKS.md → Metadata). */
data class AudioTags(
    val title: String? = null,
    val album: String? = null,
    val artist: String? = null,
    val albumArtist: String? = null,
    val composer: String? = null,
    val track: Int? = null,
    val disc: Int? = null,
    val comment: String? = null,
    val year: Int? = null,
    /** Embedded cover (front cover preferred). Only read when asked for. */
    val picture: ByteArray? = null,
) {
    private fun fields(): List<Any?> = listOf(title, album, artist, albumArtist, composer, track, disc, comment, year)

    /** No tag found at all. */
    val isEmpty: Boolean get() = fields().all { it == null } && picture == null

    // ByteArray compares by identity in a data class: compare the picture by content
    override fun equals(other: Any?): Boolean = other is AudioTags && fields() == other.fields() && picture.contentEquals(other.picture)

    override fun hashCode(): Int = 31 * fields().hashCode() + picture.contentHashCode()

    companion object {
        /** "01/13" → 1. */
        fun number(raw: String?): Int? = raw?.trim()?.substringBefore('/')?.trim()?.toIntOrNull()

        /** "2003", "2003-05-01" → 2003. */
        fun year(raw: String?): Int? = raw?.let { Regex("\\d{4}").find(it)?.value?.toIntOrNull() }
    }
}

/**
 * Minimal ID3v2 (2.2, 2.3, 2.4) reader for MP3 chapters: title, album, artist, album artist, composer, track, disc,
 * comment, year and the embedded picture. Pure Kotlin so it runs in unit tests; Android's MediaMetadataRetriever
 * can't read comments.
 */
object Id3Reader {
    private const val MAX_TAG_BYTES = 32 * 1024 * 1024

    /** Reads the ID3v2 tag at the start of [input]; returns empty tags when there is none. Doesn't close [input]. */
    fun read(
        input: InputStream,
        withPicture: Boolean = false,
    ): AudioTags {
        val data = DataInputStream(input)
        val header = ByteArray(10)
        if (!readFully(data, header) || !isId3v2(header)) return AudioTags()
        val size = syncsafe(header, 6)
        if (size !in 1..MAX_TAG_BYTES) return AudioTags()
        val tag = ByteArray(size)
        return if (readFully(data, tag)) parseTag(header[3].toInt(), header[5].toInt(), tag, withPicture) else AudioTags()
    }

    private fun isId3v2(header: ByteArray): Boolean =
        header[0] == 'I'.code.toByte() && header[1] == 'D'.code.toByte() && header[2] == '3'.code.toByte() && header[3].toInt() in 2..4

    private fun parseTag(
        major: Int,
        flags: Int,
        raw: ByteArray,
        withPicture: Boolean,
    ): AudioTags {
        val tag = if (major < 4 && flags and 0x80 != 0) unsynchronise(raw) else raw
        var pos = 0
        if (flags and 0x40 != 0 && major >= 3) {
            pos =
                if (major == 3) {
                    4 + int32(tag, 0)
                } else {
                    syncsafe(tag, 0)
                }
        }
        return Frames(major, withPicture).parse(tag, pos)
    }

    private class Frames(
        private val major: Int,
        private val withPicture: Boolean,
    ) {
        private val text = mutableMapOf<String, String>()
        private val comments = mutableListOf<Pair<String, String>>()
        private var picture: ByteArray? = null
        private var pictureIsFront = false

        fun parse(
            tag: ByteArray,
            start: Int,
        ): AudioTags {
            val idLen = if (major == 2) 3 else 4
            val headLen = if (major == 2) 6 else 10
            var pos = start
            while (pos + headLen <= tag.size) {
                if (tag[pos].toInt() == 0) break // padding
                val id = String(tag, pos, idLen, Charsets.ISO_8859_1)
                if (!id.all { it.isLetterOrDigit() }) break
                val size =
                    when (major) {
                        2 -> {
                            ((tag[pos + 3].toInt() and 0xFF) shl 16) or ((tag[pos + 4].toInt() and 0xFF) shl 8) or
                                (tag[pos + 5].toInt() and 0xFF)
                        }

                        3 -> {
                            int32(tag, pos + 4)
                        }

                        else -> {
                            syncsafe(tag, pos + 4)
                        }
                    }
                val formatFlags = if (major == 2) 0 else tag[pos + 9].toInt()
                pos += headLen
                if (size <= 0 || pos + size > tag.size) break
                frame(normalise(id), tag.copyOfRange(pos, pos + size), formatFlags)
                pos += size
            }
            return AudioTags(
                title = text["TIT2"],
                album = text["TALB"],
                artist = text["TPE1"],
                albumArtist = text["TPE2"],
                composer = text["TCOM"],
                track = AudioTags.number(text["TRCK"]),
                disc = AudioTags.number(text["TPOS"]),
                comment = (comments.firstOrNull { it.first.isEmpty() } ?: comments.firstOrNull { !it.first.startsWith("iTun") })?.second,
                year = AudioTags.year(text["TDRC"] ?: text["TYER"]),
                picture = picture,
            )
        }

        private fun frame(
            id: String,
            raw: ByteArray,
            formatFlags: Int,
        ) {
            var body = raw
            if (major == 3 && formatFlags and 0xC0 != 0) return // compressed or encrypted
            if (major == 4) {
                if (formatFlags and 0x0C != 0) return // compressed or encrypted
                if (formatFlags and 0x02 != 0) body = unsynchronise(body)
                if (formatFlags and 0x01 != 0) body = body.copyOfRange(4.coerceAtMost(body.size), body.size)
            }
            if (body.isEmpty()) return
            when {
                id == "COMM" -> comment(body)
                id == "APIC" -> if (withPicture) picture(body)
                id.startsWith("T") && id != "TXXX" -> decodeText(body, 1, body[0].toInt())?.let { text.putIfAbsent(id, it) }
            }
        }

        private fun comment(body: ByteArray) {
            if (body.size < 5) return
            val enc = body[0].toInt()
            val descEnd = terminator(body, 4, enc)
            val desc = decode(body, 4, descEnd, enc)
            val textStart = descEnd + terminatorLength(enc)
            val value = decodeText(body, textStart, enc) ?: return
            comments += desc to value
        }

        private fun picture(body: ByteArray) {
            val enc = body[0].toInt()
            var pos: Int
            if (major == 2) {
                pos = 4 // encoding + 3-char image format
            } else {
                pos = 1
                while (pos < body.size && body[pos].toInt() != 0) pos++
                pos++ // MIME type
            }
            if (pos >= body.size) return
            val type = body[pos].toInt()
            pos++
            pos = terminator(body, pos, enc) + terminatorLength(enc)
            if (pos >= body.size) return
            val isFront = type == 3
            if (picture == null || (isFront && !pictureIsFront)) {
                picture = body.copyOfRange(pos, body.size)
                pictureIsFront = isFront
            }
        }

        /** ID3v2.2 three-letter ids → their v2.3 names. */
        private fun normalise(id: String): String =
            if (major != 2) {
                id
            } else {
                mapOf(
                    "TT2" to "TIT2",
                    "TAL" to "TALB",
                    "TP1" to "TPE1",
                    "TP2" to "TPE2",
                    "TCM" to "TCOM",
                    "TRK" to "TRCK",
                    "TPA" to "TPOS",
                    "TYE" to "TYER",
                    "COM" to "COMM",
                    "PIC" to "APIC",
                )[id] ?: id
            }
    }

    private fun decodeText(
        body: ByteArray,
        start: Int,
        enc: Int,
    ): String? {
        if (start >= body.size) return null
        // v2.4 allows several null-separated values: the first one is enough here
        val end = terminator(body, start, enc)
        return decode(body, start, end, enc).trim().ifEmpty { null }
    }

    private fun decode(
        body: ByteArray,
        start: Int,
        end: Int,
        enc: Int,
    ): String {
        if (end <= start) return ""
        return String(body, start, end - start, charset(enc)).trimEnd('\u0000').removePrefix("")
    }

    private fun charset(enc: Int): Charset =
        when (enc) {
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> Charsets.ISO_8859_1
        }

    private fun terminatorLength(enc: Int) = if (enc == 1 || enc == 2) 2 else 1

    /** Index of the string terminator starting at [start] (or the end of [body]). */
    private fun terminator(
        body: ByteArray,
        start: Int,
        enc: Int,
    ): Int {
        if (enc == 1 || enc == 2) {
            var i = start
            while (i + 1 < body.size) {
                if (body[i].toInt() == 0 && body[i + 1].toInt() == 0) return i
                i += 2
            }
            return body.size
        }
        var i = start
        while (i < body.size && body[i].toInt() != 0) i++
        return i
    }

    private fun unsynchronise(b: ByteArray): ByteArray {
        val out = java.io.ByteArrayOutputStream(b.size)
        var i = 0
        while (i < b.size) {
            out.write(b[i].toInt())
            if (b[i] == 0xFF.toByte() && i + 1 < b.size && b[i + 1].toInt() == 0) i++
            i++
        }
        return out.toByteArray()
    }

    private fun syncsafe(
        b: ByteArray,
        at: Int,
    ): Int =
        ((b[at].toInt() and 0x7F) shl 21) or ((b[at + 1].toInt() and 0x7F) shl 14) or ((b[at + 2].toInt() and 0x7F) shl 7) or
            (b[at + 3].toInt() and 0x7F)

    private fun int32(
        b: ByteArray,
        at: Int,
    ): Int =
        ((b[at].toInt() and 0xFF) shl 24) or ((b[at + 1].toInt() and 0xFF) shl 16) or ((b[at + 2].toInt() and 0xFF) shl 8) or
            (b[at + 3].toInt() and 0xFF)

    private fun readFully(
        input: DataInputStream,
        into: ByteArray,
    ): Boolean =
        try {
            input.readFully(into)
            true
        } catch (_: IOException) {
            false
        }
}
