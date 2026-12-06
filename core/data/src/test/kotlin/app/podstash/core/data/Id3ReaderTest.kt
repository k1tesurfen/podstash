package app.podstash.core.data

import app.podstash.core.data.audiobook.AudioTags
import app.podstash.core.data.audiobook.Id3Reader
import com.google.common.truth.Truth.assertThat
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class Id3ReaderTest {
    private fun read(
        bytes: ByteArray,
        withPicture: Boolean = false,
    ) = Id3Reader.read(bytes.inputStream(), withPicture)

    @Test fun `reads the fields the spec maps (v2_3)`() {
        val t =
            read(
                Id3Fixture.tag(
                    listOf(
                        Id3Fixture.text("TALB", "Twig im Dunkelwald"),
                        Id3Fixture.text("TPE1", "Paul Stewart, Chris Riddell"),
                        Id3Fixture.text("TCOM", "Volker Niederfahrenhorst", encoding = 1),
                        Id3Fixture.text("TIT2", "Twig im Dunkelwald - 01"),
                        Id3Fixture.text("TRCK", "01/13"),
                        Id3Fixture.text("TPOS", "1/2"),
                        Id3Fixture.text("TYER", "2003"),
                        Id3Fixture.comment("Twig lebt als Findelkind bei den Waldtrollen.", encoding = 1),
                    ),
                ),
            )
        assertThat(t.album).isEqualTo("Twig im Dunkelwald")
        assertThat(t.artist).isEqualTo("Paul Stewart, Chris Riddell")
        assertThat(t.composer).isEqualTo("Volker Niederfahrenhorst")
        assertThat(t.title).isEqualTo("Twig im Dunkelwald - 01")
        assertThat(t.track).isEqualTo(1)
        assertThat(t.disc).isEqualTo(1)
        assertThat(t.year).isEqualTo(2003)
        assertThat(t.comment).isEqualTo("Twig lebt als Findelkind bei den Waldtrollen.")
    }

    @Test fun `v2_4 with syncsafe sizes, UTF-8 and TDRC`() {
        val t =
            read(
                Id3Fixture.tag(
                    listOf(Id3Fixture.text("TALB", "Größe – ein Hörbuch", encoding = 3), Id3Fixture.text("TDRC", "2019-05-01")),
                    version = 4,
                ),
            )
        assertThat(t.album).isEqualTo("Größe – ein Hörbuch")
        assertThat(t.year).isEqualTo(2019)
    }

    @Test fun `v2_2 three-letter frames`() {
        val t = read(Id3Fixture.tagV22(listOf(Id3Fixture.text("TAL", "Old Book"), Id3Fixture.text("TRK", "7"))))
        assertThat(t.album).isEqualTo("Old Book")
        assertThat(t.track).isEqualTo(7)
    }

    @Test fun `comments with an iTunes description are ignored in favour of the plain comment`() {
        val t =
            read(
                Id3Fixture.tag(
                    listOf(Id3Fixture.comment(" 00000A0B 00000A0B", description = "iTunNORM"), Id3Fixture.comment("The real description")),
                ),
            )
        assertThat(t.comment).isEqualTo("The real description")
    }

    @Test fun `embedded picture prefers the front cover and is only read on request`() {
        val back = byteArrayOf(1, 2, 3)
        val front = byteArrayOf(9, 8, 7, 6)
        val tag = Id3Fixture.tag(listOf(Id3Fixture.picture(back, type = 4), Id3Fixture.picture(front, type = 3)))
        assertThat(read(tag, withPicture = true).picture).isEqualTo(front)
        assertThat(read(tag).picture).isNull()
    }

    @Test fun `files without a tag give empty tags`() {
        val t = read(ByteArray(100) { 0x55 })
        assertThat(t.album).isNull()
        assertThat(t.track).isNull()
    }

    /** Runs only on a machine with the architect's local example book (never committed, see .gitignore). */
    @Test fun `reads the local example book if present`() {
        val dir = File("../../assets/example audiobook with meta")
        val mp3 = dir.listFiles()?.firstOrNull { it.extension == "mp3" }
        assumeTrue(mp3 != null)
        val t = mp3!!.inputStream().buffered().use { Id3Reader.read(it, withPicture = true) }
        assertThat(t.album).isNotEmpty()
        assertThat(t.artist).isNotEmpty()
        assertThat(t.composer).isNotEmpty()
        assertThat(t.track).isEqualTo(1)
        assertThat(t.comment).isNotEmpty()
        assertThat(t.year).isNotNull()
        assertThat(t.picture).isNotNull()
    }

    @Test fun `tags compare by value, pictures by content`() {
        assertThat(AudioTags()).isEqualTo(AudioTags())
        assertThat(AudioTags().isEmpty).isTrue()
        assertThat(AudioTags(album = "A", picture = byteArrayOf(1))).isEqualTo(AudioTags(album = "A", picture = byteArrayOf(1)))
        assertThat(AudioTags(album = "A")).isNotEqualTo(AudioTags(album = "B"))
        assertThat(AudioTags(picture = byteArrayOf(1)).isEmpty).isFalse()
    }
}
