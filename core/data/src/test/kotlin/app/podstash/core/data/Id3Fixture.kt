package app.podstash.core.data

import java.io.ByteArrayOutputStream
import java.io.File

/** Writes small fake MP3 files with ID3v2 tags for importer tests (no real audio needed). */
object Id3Fixture {
    data class Frame(
        val id: String,
        val body: ByteArray,
    )

    /** Text frame; encoding 0 = ISO-8859-1, 1 = UTF-16 with BOM, 3 = UTF-8. */
    fun text(
        id: String,
        value: String,
        encoding: Int = 0,
    ): Frame = Frame(id, byteArrayOf(encoding.toByte()) + encode(value, encoding))

    fun comment(
        value: String,
        description: String = "",
        encoding: Int = 0,
    ): Frame =
        Frame(
            "COMM",
            byteArrayOf(encoding.toByte()) + "eng".toByteArray() + encode(description, encoding) + terminator(encoding) +
                encode(value, encoding),
        )

    fun picture(
        bytes: ByteArray,
        type: Int = 3,
    ): Frame = Frame("APIC", byteArrayOf(0) + "image/jpeg".toByteArray() + byteArrayOf(0, type.toByte()) + byteArrayOf(0) + bytes)

    /** A complete tag (v2.3 by default; v2.4 uses syncsafe frame sizes). */
    fun tag(
        frames: List<Frame>,
        version: Int = 3,
    ): ByteArray {
        val body = ByteArrayOutputStream()
        frames.forEach { f ->
            body.write(f.id.toByteArray())
            body.write(if (version == 4) syncsafe(f.body.size) else int32(f.body.size))
            body.write(byteArrayOf(0, 0))
            body.write(f.body)
        }
        body.write(ByteArray(16)) // padding
        val b = body.toByteArray()
        return "ID3".toByteArray() + byteArrayOf(version.toByte(), 0, 0) + syncsafe(b.size) + b
    }

    /** ID3v2.2: three-letter ids, 3-byte sizes, no flags. */
    fun tagV22(frames: List<Frame>): ByteArray {
        val body = ByteArrayOutputStream()
        frames.forEach { f ->
            body.write(f.id.toByteArray())
            body.write(byteArrayOf((f.body.size shr 16).toByte(), (f.body.size shr 8).toByte(), f.body.size.toByte()))
            body.write(f.body)
        }
        val b = body.toByteArray()
        return "ID3".toByteArray() + byteArrayOf(2, 0, 0) + syncsafe(b.size) + b
    }

    /** A fake MP3 chapter: tag + a few bytes of "audio". */
    fun mp3(
        file: File,
        album: String? = null,
        artist: String? = null,
        composer: String? = null,
        title: String? = null,
        track: String? = null,
        comment: String? = null,
        year: String? = null,
        picture: ByteArray? = null,
    ): File {
        val frames =
            listOfNotNull(
                title?.let { text("TIT2", it) },
                album?.let { text("TALB", it) },
                artist?.let { text("TPE1", it) },
                composer?.let { text("TCOM", it) },
                track?.let { text("TRCK", it) },
                year?.let { text("TYER", it) },
                comment?.let { comment(it) },
                picture?.let { picture(it) },
            )
        file.parentFile?.mkdirs()
        file.writeBytes(tag(frames) + ByteArray(2048) { (it % 251).toByte() })
        return file
    }

    private fun encode(
        s: String,
        encoding: Int,
    ): ByteArray =
        when (encoding) {
            1 -> byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + s.toByteArray(Charsets.UTF_16LE)
            3 -> s.toByteArray(Charsets.UTF_8)
            else -> s.toByteArray(Charsets.ISO_8859_1)
        }

    private fun terminator(encoding: Int) = if (encoding == 1 || encoding == 2) byteArrayOf(0, 0) else byteArrayOf(0)

    private fun int32(n: Int) = byteArrayOf((n shr 24).toByte(), (n shr 16).toByte(), (n shr 8).toByte(), n.toByte())

    private fun syncsafe(n: Int) =
        byteArrayOf(((n shr 21) and 0x7F).toByte(), ((n shr 14) and 0x7F).toByte(), ((n shr 7) and 0x7F).toByte(), (n and 0x7F).toByte())
}
