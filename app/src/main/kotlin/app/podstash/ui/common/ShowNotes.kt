package app.podstash.ui.common

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextDecoration
import app.podstash.core.designsystem.theme.PodstashTheme

/**
 * Episode show notes with tappable links (they open in the browser). Feeds send either HTML or plain text;
 * plain text gets its bare URLs turned into links and keeps its line breaks.
 */
@Composable
fun ShowNotes(
    raw: String,
    modifier: Modifier = Modifier,
    style: TextStyle = PodstashTheme.type.body,
    color: Color = PodstashTheme.colors.textSecondary,
    empty: String = "No show notes for this episode.",
) {
    val accent = PodstashTheme.colors.accent
    val text =
        remember(raw, accent) {
            val html = ShowNotesHtml.normalize(raw)
            if (html.isEmpty()) {
                null
            } else {
                AnnotatedString.fromHtml(
                    html,
                    linkStyles = TextLinkStyles(SpanStyle(color = accent, textDecoration = TextDecoration.Underline)),
                ).let(ShowNotesHtml::trim)
            }
        }
    BasicText(text ?: AnnotatedString(empty), modifier, style = style.copy(color = color))
}

/** The string work behind [ShowNotes], separate so it is unit tested. */
object ShowNotesHtml {
    private val TAG = Regex("<[a-zA-Z/!][^>]*>")

    /** Android's HTML parser puts this object-replacement character where an image was. */
    private const val IMAGE = '\uFFFC'
    private val PARAGRAPH_END = Regex("</p>", RegexOption.IGNORE_CASE)
    private val URL = Regex("""https?://[^\s<>"]+[^\s<>".,;:!?)\]]""")

    /** HTML as is; plain text escaped, with links for bare URLs and `<br>` for line breaks. Blank → "". */
    fun normalize(raw: String): String {
        val s = raw.trim()
        if (s.isEmpty()) return ""
        // Android's HTML parser ends a paragraph with a single line break; a blank line reads like the web page
        if (TAG.containsMatchIn(s)) return s.replace(PARAGRAPH_END, "</p><br>")
        val escaped = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        return URL.replace(escaped) { m -> "<a href=\"${m.value}\">${m.value}</a>" }.replace("\n", "<br>")
    }

    /** Drops image placeholders and leading/trailing blank lines that HTML paragraphs leave behind. */
    fun trim(s: AnnotatedString): AnnotatedString {
        val withoutImages =
            if (IMAGE in s.text) AnnotatedString.Builder().apply { appendWithout(s, IMAGE) }.toAnnotatedString() else s
        val start = withoutImages.text.indexOfFirst { !it.isWhitespace() }
        if (start < 0) return AnnotatedString("")
        val end = withoutImages.text.indexOfLast { !it.isWhitespace() } + 1
        return withoutImages.subSequence(start, end)
    }

    private fun AnnotatedString.Builder.appendWithout(
        s: AnnotatedString,
        c: Char,
    ) {
        var from = 0
        while (true) {
            val i = s.text.indexOf(c, from)
            if (i < 0) {
                append(s.subSequence(from, s.length))
                return
            }
            append(s.subSequence(from, i))
            from = i + 1
        }
    }
}
