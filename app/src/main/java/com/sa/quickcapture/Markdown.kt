package com.sa.quickcapture

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration

data class ParsedLine(
    val type: BlockType,
    val text: String,
    val checked: Boolean = false,
    val indent: Int = 0,
)

object Markdown {
    private val taskRe = Regex("""^([\t ]*)[-*+] \[([ xX])\] ?(.*)$""")
    private val bulletRe = Regex("""^([\t ]*)[-*+] (.*)$""")
    private val headingRe = Regex("""^(#{1,6}) (.*)$""")
    private val quoteRe = Regex("""^> ?(.*)$""")

    private fun indentOf(ws: String): Int =
        (ws.count { it == '\t' } + ws.count { it == ' ' } / 2).coerceAtMost(MAX_INDENT)

    /** Reads one markdown line. Plain text gets [fallback] as its type. */
    fun parseLine(line: String, fallback: BlockType = BlockType.PARAGRAPH, fallbackIndent: Int = 0): ParsedLine {
        taskRe.matchEntire(line)?.let { m ->
            return ParsedLine(BlockType.TASK, m.groupValues[3], m.groupValues[2].isNotBlank(), indentOf(m.groupValues[1]))
        }
        bulletRe.matchEntire(line)?.let { m ->
            return ParsedLine(BlockType.BULLET, m.groupValues[2], indent = indentOf(m.groupValues[1]))
        }
        headingRe.matchEntire(line)?.let { m ->
            val t = when (m.groupValues[1].length) {
                1 -> BlockType.H1
                2 -> BlockType.H2
                else -> BlockType.H3
            }
            return ParsedLine(t, m.groupValues[2])
        }
        quoteRe.matchEntire(line)?.let { m -> return ParsedLine(BlockType.QUOTE, m.groupValues[1]) }
        return ParsedLine(fallback, line, indent = if (fallback.isList) fallbackIndent else 0)
    }

    /** Whole markdown text to lines; skips a frontmatter block and blank lines. */
    fun parse(md: String): List<ParsedLine> {
        var lines = md.replace("\r\n", "\n").split('\n')
        if (lines.firstOrNull()?.trim() == "---") {
            val end = lines.drop(1).indexOfFirst { it.trim() == "---" }
            if (end >= 0) lines = lines.drop(end + 2)
        }
        return lines.filter { it.isNotBlank() }.map { parseLine(it) }
    }

    fun line(b: Block): String {
        val t = b.value.text
        val tabs = "\t".repeat(b.indent)
        return when (b.type) {
            BlockType.PARAGRAPH -> t
            BlockType.H1 -> "# $t"
            BlockType.H2 -> "## $t"
            BlockType.H3 -> "### $t"
            BlockType.BULLET -> "$tabs- $t"
            BlockType.TASK -> "$tabs- [${if (b.checked) "x" else " "}] $t"
            BlockType.QUOTE -> "> $t"
        }
    }

    /** Blocks to an Obsidian-friendly markdown body. Empty lines are dropped. */
    fun serialize(blocks: List<Block>): String {
        val kept = blocks.filter { it.value.text.isNotBlank() }
        if (kept.isEmpty()) return ""
        val sb = StringBuilder()
        var prev: Block? = null
        for (b in kept) {
            if (prev != null) {
                val tight = (prev.type.isList && b.type.isList) ||
                    (prev.type == BlockType.QUOTE && b.type == BlockType.QUOTE)
                sb.append(if (tight) "\n" else "\n\n")
            }
            sb.append(line(b))
            prev = b
        }
        return sb.append('\n').toString()
    }
}

/**
 * Live-preview styling for inline markdown: **bold**, *italic*, ~~strike~~,
 * ==highlight==, `code`, [[wikilinks]], [links](url) and #tags.
 * While a line is being edited its markers show faintly; otherwise they are hidden.
 */
data class InlineMarkdown(
    val showMarkers: Boolean,
    val accent: Color,
    val faint: Color,
    val codeBg: Color,
    val markBg: Color,
) : VisualTransformation {

    private class Rule(val re: Regex, val style: SpanStyle, val isCode: Boolean = false)

    private val rules by lazy {
        val bold = SpanStyle(fontWeight = FontWeight.Bold)
        val italic = SpanStyle(fontStyle = FontStyle.Italic)
        val link = SpanStyle(color = accent, textDecoration = TextDecoration.Underline)
        listOf(
            Rule(Regex("`([^`\\n]+)`"), SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg), isCode = true),
            Rule(Regex("""\*\*(?=\S)(.+?)(?<=\S)\*\*"""), bold),
            Rule(Regex("""__(?=\S)(.+?)(?<=\S)__"""), bold),
            Rule(Regex("""~~(?=\S)(.+?)(?<=\S)~~"""), SpanStyle(textDecoration = TextDecoration.LineThrough)),
            Rule(Regex("""==(?=\S)(.+?)(?<=\S)=="""), SpanStyle(background = markBg)),
            Rule(Regex("""\[\[([^\[\]\n]+)\]\]"""), link),
            Rule(Regex("""\[([^\[\]\n]+)\]\((\S+?)\)"""), link),
            Rule(Regex("""(?<![*\w])\*(?![\s*])(.+?)(?<![\s*])\*(?![*\w])"""), italic),
            Rule(Regex("""(?<![_\w])_(?![\s_])(.+?)(?<![\s_])_(?![_\w])"""), italic),
            Rule(Regex("""(?<![\w#&])#[\p{L}_][\p{L}\p{N}_/-]*"""), SpanStyle(color = accent, background = accent.copy(alpha = 0.12f))),
        )
    }

    override fun filter(text: AnnotatedString): TransformedText {
        val s = text.text
        val markers = ArrayList<IntArray>() // [start, endExclusive)
        val codes = ArrayList<IntArray>()
        val styles = ArrayList<Triple<Int, Int, SpanStyle>>()

        fun overlaps(list: List<IntArray>, a: Int, b: Int) = list.any { it[0] < b && a < it[1] }

        for (rule in rules) {
            for (m in rule.re.findAll(s)) {
                val a = m.range.first
                val b = m.range.last + 1
                val content = if (m.groups.size > 1) m.groups[1]?.range else null
                val cs = content?.first ?: a
                val ce = content?.let { it.last + 1 } ?: b
                if (overlaps(codes, a, b)) continue
                if (overlaps(markers, a, cs) || overlaps(markers, ce, b)) continue
                if (content == null && overlaps(markers, a, b)) continue
                if (cs > a) markers += intArrayOf(a, cs)
                if (b > ce) markers += intArrayOf(ce, b)
                if (rule.isCode) codes += intArrayOf(a, b)
                styles += Triple(cs, ce, rule.style)
            }
        }

        if (showMarkers || markers.isEmpty()) {
            val out = AnnotatedString.Builder(s)
            styles.forEach { (a, b, st) -> if (b > a) out.addStyle(st, a, b) }
            markers.forEach { out.addStyle(SpanStyle(color = faint), it[0], it[1]) }
            return TransformedText(out.toAnnotatedString(), OffsetMapping.Identity)
        }

        val hidden = BooleanArray(s.length)
        markers.forEach { for (i in it[0] until it[1]) hidden[i] = true }
        val kept = (s.indices).filter { !hidden[it] }.toIntArray()
        val before = IntArray(s.length + 1) // kept chars before each original offset
        for (i in s.indices) before[i + 1] = before[i] + if (hidden[i]) 0 else 1
        val visible = buildString { kept.forEach { append(s[it]) } }

        val out = AnnotatedString.Builder(visible)
        styles.forEach { (a, b, st) ->
            val ta = before[a]
            val tb = before[b]
            if (tb > ta) out.addStyle(st, ta, tb)
        }
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int = before[offset.coerceIn(0, s.length)]
            override fun transformedToOriginal(offset: Int): Int =
                if (offset in kept.indices) kept[offset] else s.length
        }
        return TransformedText(out.toAnnotatedString(), mapping)
    }
}
