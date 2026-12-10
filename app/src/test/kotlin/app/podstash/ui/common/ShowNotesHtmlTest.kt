package app.podstash.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class ShowNotesHtmlTest {
    @Test fun `html stays as it is, paragraphs get a blank line after them`() {
        val html = "<p>Intro <a href=\"https://e.com\">link</a></p><P>More</P>"
        assertEquals("<p>Intro <a href=\"https://e.com\">link</a></p><br><P>More</p><br>", ShowNotesHtml.normalize(html))
    }

    @Test fun `plain text gets links and line breaks and is escaped`() {
        val plain = "Sign up at https://www.historyhit.com/subscribe.\nA < B & C"
        assertEquals(
            "Sign up at <a href=\"https://www.historyhit.com/subscribe\">https://www.historyhit.com/subscribe</a>." +
                "<br>A &lt; B &amp; C",
            ShowNotesHtml.normalize(plain),
        )
    }

    @Test fun `a url in brackets keeps the closing bracket outside the link`() {
        assertEquals(
            "(see <a href=\"http://e.com/a?b=1\">http://e.com/a?b=1</a>)",
            ShowNotesHtml.normalize("(see http://e.com/a?b=1)"),
        )
    }

    @Test fun `blank notes are empty`() {
        assertEquals("", ShowNotesHtml.normalize("  \n "))
    }
}
