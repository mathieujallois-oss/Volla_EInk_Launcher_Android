package com.volla.einklauncher

import android.graphics.Typeface
import android.os.Build
import android.text.Html
import android.text.Layout
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AlignmentSpan
import android.text.style.LeadingMarginSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

data class EpubBookMeta(
    val id: String,
    val title: String,
    val author: String,
    val fileName: String,
    val chapterCount: Int,
    var lastChapter: Int = 0,
    var lastParagraph: Int = 0
)

data class EpubBlock(
    val plainText: String,
    val richHtml: String,
    val isHeading: Boolean = false,
    val isQuote: Boolean = false
)

data class EpubChapter(
    val title: String,
    val blocks: List<EpubBlock>
) {
    val paragraphs: List<String> get() = blocks.map { it.plainText }
}

data class ParsedEpub(
    val title: String,
    val author: String,
    val chapters: List<EpubChapter>
)

data class EpubPageSlice(
    val text: CharSequence,
    val firstParagraphIndex: Int,
    val lastParagraphIndex: Int
)

data class ReaderLayoutConfig(
    val typeface: Typeface,
    val typefaceBold: Typeface,
    val textSizeSp: Float,
    val lineSpacingMult: Float,
    val justified: Boolean,
    val hyphenation: Boolean,
    val paraMode: Int, // 0=Indent (CrossPoint book), 1=Spaced, 2=Indent+Spaced
    val marginDp: Int,
    val bgColor: Int,
    val textColor: Int,
    val mutedColor: Int,
    val accentColor: Int,
    val accentTextColor: Int,
    val borderColor: Int,
    val surfaceColor: Int
)

object EpubPaginator {

    fun buildBlockSpanned(block: EpubBlock, indentPx: Int, applyIndent: Boolean): SpannableStringBuilder {
        val raw = Html.fromHtml(block.richHtml, Html.FROM_HTML_MODE_COMPACT)
        val ssb = SpannableStringBuilder(trimEdgeWhitespace(raw))
        if (ssb.isEmpty()) return ssb

        if (block.isHeading) {
            ssb.setSpan(StyleSpan(Typeface.BOLD), 0, ssb.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            ssb.setSpan(RelativeSizeSpan(1.18f), 0, ssb.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            ssb.setSpan(AlignmentSpan.Standard(Layout.Alignment.ALIGN_CENTER), 0, ssb.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        } else if (block.isQuote) {
            ssb.setSpan(StyleSpan(Typeface.ITALIC), 0, ssb.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            ssb.setSpan(LeadingMarginSpan.Standard(indentPx, indentPx), 0, ssb.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        } else if (applyIndent && indentPx > 0) {
            ssb.setSpan(LeadingMarginSpan.Standard(indentPx, 0), 0, ssb.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return ssb
    }

    fun paginateChapter(
        blocks: List<EpubBlock>,
        paint: TextPaint,
        availWidth: Int,
        availHeight: Int,
        config: ReaderLayoutConfig,
        density: Float
    ): List<EpubPageSlice> {
        if (blocks.isEmpty()) return listOf(EpubPageSlice("", 0, 0))
        val width = availWidth.coerceAtLeast(120)
        val height = availHeight.coerceAtLeast(160)

        val indentPx = (22f * density).toInt()
        val useIndent = config.paraMode == PrefsManager.EPUB_PARA_INDENT || config.paraMode == PrefsManager.EPUB_PARA_BOTH
        val useExtraGap = config.paraMode == PrefsManager.EPUB_PARA_SPACED || config.paraMode == PrefsManager.EPUB_PARA_BOTH

        val fullBuilder = SpannableStringBuilder()
        val paraStartOffsets = IntArray(blocks.size)

        for (i in blocks.indices) {
            val block = blocks[i]
            paraStartOffsets[i] = fullBuilder.length

            // Do not indent the very first paragraph right after a heading (classic typography rule)
            val prevWasHeading = i > 0 && blocks[i - 1].isHeading
            val applyIndent = useIndent && !block.isHeading && !block.isQuote && !prevWasHeading
            val blockSpan = buildBlockSpanned(block, indentPx, applyIndent)

            fullBuilder.append(blockSpan)
            if (i < blocks.lastIndex) {
                val nextIsHeading = blocks[i + 1].isHeading
                if (block.isHeading || nextIsHeading || useExtraGap) {
                    fullBuilder.append("\n\n")
                } else {
                    fullBuilder.append("\n")
                }
            }
        }

        if (fullBuilder.isBlank()) return listOf(EpubPageSlice("", 0, 0))

        val builder = StaticLayout.Builder.obtain(fullBuilder, 0, fullBuilder.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, config.lineSpacingMult)
            .setIncludePad(false)
            .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
            .setHyphenationFrequency(
                if (config.hyphenation) Layout.HYPHENATION_FREQUENCY_FULL else Layout.HYPHENATION_FREQUENCY_NONE
            )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setJustificationMode(
                if (config.justified) Layout.JUSTIFICATION_MODE_INTER_WORD else Layout.JUSTIFICATION_MODE_NONE
            )
        }

        val layout = builder.build()

        val pages = mutableListOf<EpubPageSlice>()
        val totalLines = layout.lineCount
        var startLine = 0

        while (startLine < totalLines) {
            val pageTop = layout.getLineTop(startLine)
            var endLine = startLine
            while (endLine < totalLines) {
                val lineBottom = layout.getLineBottom(endLine)
                if (lineBottom - pageTop > height && endLine > startLine) {
                    break
                }
                endLine++
            }
            val lastLineOnPage = (endLine - 1).coerceAtLeast(startLine)
            val charStart = layout.getLineStart(startLine)
            val charEnd = layout.getLineEnd(lastLineOnPage)

            val sliceSeq = trimEdgeNewlines(fullBuilder.subSequence(charStart, charEnd))
            val firstPara = findParagraphForOffset(paraStartOffsets, charStart)
            val lastPara = findParagraphForOffset(paraStartOffsets, (charEnd - 1).coerceAtLeast(charStart))

            if (sliceSeq.isNotBlank()) {
                pages.add(EpubPageSlice(sliceSeq, firstPara, lastPara))
            }
            startLine = lastLineOnPage + 1
        }
        return if (pages.isEmpty()) listOf(EpubPageSlice(fullBuilder, 0, blocks.lastIndex)) else pages
    }

    private fun trimEdgeWhitespace(src: CharSequence): CharSequence {
        var start = 0
        var end = src.length
        while (start < end && (src[start] == ' ' || src[start] == '\n' || src[start] == '\r' || src[start] == '\t')) start++
        while (end > start && (src[end - 1] == ' ' || src[end - 1] == '\n' || src[end - 1] == '\r' || src[end - 1] == '\t')) end--
        return src.subSequence(start, end)
    }

    private fun trimEdgeNewlines(src: CharSequence): CharSequence {
        var start = 0
        var end = src.length
        while (start < end && (src[start] == '\n' || src[start] == '\r')) start++
        while (end > start && (src[end - 1] == '\n' || src[end - 1] == '\r' || src[end - 1] == ' ')) end--
        return src.subSequence(start, end)
    }

    private fun findParagraphForOffset(offsets: IntArray, charOffset: Int): Int {
        var lo = 0
        var hi = offsets.lastIndex
        var ans = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (offsets[mid] <= charOffset) {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return ans
    }
}

object EpubParser {

    private const val SENTINEL_PREFIX = "[[EPUBBLK:"
    private const val SENTINEL_SUFFIX = "]]"

    fun parse(file: File): ParsedEpub {
        ZipFile(file).use { zip ->
            val opfPath = findOpfPath(zip) ?: throw IllegalStateException("OPF introuvable")
            val opfEntry = findEntryCaseInsensitive(zip, opfPath)
                ?: throw IllegalStateException("Entrée OPF introuvable")
            val opfDir = opfPath.substringBeforeLast('/', "").let { if (it.isNotEmpty()) "$it/" else "" }

            var bookTitle = file.nameWithoutExtension
            var bookAuthor = ""
            val manifest = LinkedHashMap<String, String>()
            val spineIds = mutableListOf<String>()

            zip.getInputStream(opfEntry).use { stream ->
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setInput(stream, null)
                var ev = parser.eventType
                while (ev != XmlPullParser.END_DOCUMENT) {
                    if (ev == XmlPullParser.START_TAG) {
                        val tag = parser.name?.lowercase()?.substringAfter(':') ?: ""
                        when (tag) {
                            "title" -> {
                                val t = safeNextText(parser)
                                if (t.isNotBlank()) bookTitle = t
                            }
                            "creator" -> {
                                val a = safeNextText(parser)
                                if (a.isNotBlank() && bookAuthor.isBlank()) bookAuthor = a
                            }
                            "item" -> {
                                val id = parser.getAttributeValue(null, "id")
                                val href = parser.getAttributeValue(null, "href")
                                if (!id.isNullOrBlank() && !href.isNullOrBlank()) {
                                    manifest[id] = href
                                }
                            }
                            "itemref" -> {
                                val idref = parser.getAttributeValue(null, "idref")
                                if (!idref.isNullOrBlank()) spineIds.add(idref)
                            }
                        }
                    }
                    ev = parser.next()
                }
            }

            val chapters = mutableListOf<EpubChapter>()
            for (idref in spineIds) {
                val href = manifest[idref] ?: continue
                val cleanHref = href.substringBefore('#')
                val entryPath = resolvePath(opfDir, cleanHref)
                val entry = findEntryCaseInsensitive(zip, entryPath) ?: continue
                val rawHtml = zip.getInputStream(entry).bufferedReader().use { it.readText() }
                val blocks = htmlToBlocks(rawHtml)
                if (blocks.isNotEmpty()) {
                    val heading = extractHeading(rawHtml)
                        ?: blocks.firstOrNull { it.isHeading }?.plainText?.take(70)
                        ?: "Chapitre ${chapters.size + 1}"
                    chapters.add(EpubChapter(heading, blocks))
                }
            }

            return ParsedEpub(bookTitle, bookAuthor, chapters)
        }
    }

    private fun findOpfPath(zip: ZipFile): String? {
        val container = findEntryCaseInsensitive(zip, "META-INF/container.xml")
        if (container != null) {
            zip.getInputStream(container).use { stream ->
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setInput(stream, null)
                var ev = parser.eventType
                while (ev != XmlPullParser.END_DOCUMENT) {
                    if (ev == XmlPullParser.START_TAG && parser.name?.lowercase()?.endsWith("rootfile") == true) {
                        val fullPath = parser.getAttributeValue(null, "full-path")
                        if (!fullPath.isNullOrBlank()) return fullPath
                    }
                    ev = parser.next()
                }
            }
        }
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val e = entries.nextElement()
            if (e.name.endsWith(".opf", ignoreCase = true)) return e.name
        }
        return null
    }

    private fun findEntryCaseInsensitive(zip: ZipFile, path: String): ZipEntry? {
        zip.getEntry(path)?.let { return it }
        val decoded = try { java.net.URLDecoder.decode(path, "UTF-8") } catch (_: Exception) { path }
        zip.getEntry(decoded)?.let { return it }
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val e = entries.nextElement()
            if (e.name.equals(path, ignoreCase = true) || e.name.equals(decoded, ignoreCase = true)) {
                return e
            }
        }
        return null
    }

    private fun resolvePath(baseDir: String, rel: String): String {
        val combined = if (rel.startsWith("/")) rel.drop(1) else baseDir + rel
        val parts = combined.split("/")
        val stack = ArrayDeque<String>()
        for (p in parts) {
            when (p) {
                "", "." -> Unit
                ".." -> if (stack.isNotEmpty()) stack.removeLast()
                else -> stack.addLast(p)
            }
        }
        return stack.joinToString("/")
    }

    private fun extractHeading(html: String): String? {
        val regex = Regex("<h[1-3][^>]*>(.*?)</h[1-3]>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val m = regex.find(html) ?: return null
        val text = Html.fromHtml(m.groupValues[1], Html.FROM_HTML_MODE_COMPACT).toString().replace(Regex("\\s+"), " ").trim()
        return text.takeIf { it.isNotBlank() && it.length <= 90 }
    }

    /**
     * Proper block-level EPUB HTML parser:
     * Preserves every paragraph break, chapter heading (h1..h6), quote (blockquote), and inline bold/italic tags!
     */
    private fun htmlToBlocks(rawHtml: String): List<EpubBlock> {
        var s = rawHtml
            .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<head[^>]*>.*?</head>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")

        // Extract body if present
        val bodyMatch = Regex("<body[^>]*>(.*?)</body>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(s)
        if (bodyMatch != null) s = bodyMatch.groupValues[1]

        // Mark headings, blockquotes, and regular paragraphs using explicit sentinels BEFORE stripping block tags
        s = s.replace(Regex("<h[1-6]\\b[^>]*>", RegexOption.IGNORE_CASE), "${SENTINEL_PREFIX}H${SENTINEL_SUFFIX}")
        s = s.replace(Regex("</h[1-6]>", RegexOption.IGNORE_CASE), "${SENTINEL_PREFIX}P${SENTINEL_SUFFIX}")
        s = s.replace(Regex("<blockquote\\b[^>]*>", RegexOption.IGNORE_CASE), "${SENTINEL_PREFIX}Q${SENTINEL_SUFFIX}")
        s = s.replace(Regex("</blockquote>", RegexOption.IGNORE_CASE), "${SENTINEL_PREFIX}P${SENTINEL_SUFFIX}")
        s = s.replace(Regex("<(?:p|div|li|tr)\\b[^>]*>", RegexOption.IGNORE_CASE), "${SENTINEL_PREFIX}P${SENTINEL_SUFFIX}")
        s = s.replace(Regex("</(?:p|div|li|tr)>", RegexOption.IGNORE_CASE), "${SENTINEL_PREFIX}P${SENTINEL_SUFFIX}")
        s = s.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "${SENTINEL_PREFIX}P${SENTINEL_SUFFIX}")
        s = s.replace(Regex("<hr\\s*/?>", RegexOption.IGNORE_CASE), "${SENTINEL_PREFIX}H${SENTINEL_SUFFIX}***${SENTINEL_PREFIX}P${SENTINEL_SUFFIX}")

        val parts = s.split(SENTINEL_PREFIX)
        val out = mutableListOf<EpubBlock>()

        for (rawPart in parts) {
            val kind: String
            val chunkHtml: String
            val suffixIdx = rawPart.indexOf(SENTINEL_SUFFIX)
            if (suffixIdx == 1) {
                kind = rawPart.substring(0, 1)
                chunkHtml = rawPart.substring(suffixIdx + SENTINEL_SUFFIX.length)
            } else {
                kind = "P"
                chunkHtml = rawPart
            }

            // Strip any remaining non-inline tags (keep b, strong, i, em, u, sup, sub)
            val safeInlineHtml = chunkHtml
                .replace(Regex("<(?!/?(b|strong|i|em|u|sup|sub)\\b)[^>]+>", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("\\s+"), " ")
                .trim()

            if (safeInlineHtml.isEmpty()) continue

            val plain = Html.fromHtml(safeInlineHtml, Html.FROM_HTML_MODE_COMPACT)
                .toString()
                .replace('\u00A0', ' ')
                .replace(Regex("\\s+"), " ")
                .trim()

            if (plain.isEmpty()) continue

            // Detect short uppercase headings even when EPUB uses <p class="title">PROLOGUE</p>
            val looksLikeShortTitle = out.isEmpty() && plain.length <= 42 && !plain.endsWith(".") && !plain.endsWith(",") && (
                plain == plain.uppercase() ||
                    plain.startsWith("chapitre", ignoreCase = true) ||
                    plain.startsWith("prologue", ignoreCase = true) ||
                    plain.startsWith("épilogue", ignoreCase = true) ||
                    plain.startsWith("epilogue", ignoreCase = true) ||
                    plain.startsWith("partie", ignoreCase = true)
                )

            val isHeading = kind == "H" || looksLikeShortTitle
            val isQuote = kind == "Q" && !isHeading

            out.add(EpubBlock(plainText = plain, richHtml = safeInlineHtml, isHeading = isHeading, isQuote = isQuote))
        }
        return out
    }

    private fun safeNextText(parser: XmlPullParser): String {
        return try {
            parser.nextText()?.trim() ?: ""
        } catch (_: Exception) {
            ""
        }
    }
}
