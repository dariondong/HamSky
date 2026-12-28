package dev.dariondong.hamsky.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/**
 * The model is asked for plain text, but occasionally still emits `**bold**`
 * or `###` headings. Render those inline instead of leaking Markdown markers.
 */
@Composable
fun MarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    style: TextStyle = LocalTextStyle.current,
) {
    val annotated = remember(text) { markdownToAnnotatedString(text) }
    Text(
        text = annotated,
        modifier = modifier,
        color = color,
        style = style,
    )
}

fun markdownToAnnotatedString(raw: String): AnnotatedString = buildAnnotatedString {
    val normalized = raw.replace("\r\n", "\n").trim()
    val lines = normalized.split('\n')
    lines.forEachIndexed { lineIndex, original ->
        if (lineIndex > 0) append('\n')
        var line = original.trimEnd()
        // Strip ATX heading markers.
        line = line.replace(Regex("^\\s{0,3}#{1,6}\\s+"), "")
        // Turn common bullet markers into a compact mid-dot bullet.
        line = line.replace(Regex("^\\s*[-*]\\s+"), "• ")
        // Backticks are not useful in a plain briefing.
        line = line.replace("`", "")
        // Convert **bold** / __bold__ segments to emphasis spans.
        val markers = Regex("\\*\\*|__")
        var cursor = 0
        var bold = false
        while (cursor < line.length) {
            val match = markers.find(line, cursor)
            if (match == null) {
                if (bold) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(line.substring(cursor)) }
                } else {
                    append(line.substring(cursor))
                }
                break
            }
            if (match.range.first > cursor) {
                if (bold) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(line.substring(cursor, match.range.first))
                    }
                } else {
                    append(line.substring(cursor, match.range.first))
                }
            }
            bold = !bold
            cursor = match.range.last + 1
        }
    }
}
