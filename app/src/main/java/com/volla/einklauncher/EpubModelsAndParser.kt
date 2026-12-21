package com.volla.einklauncher

import android.text.Html
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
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

data class EpubChapter(
    val title: String,
    val paragraphs: List<String>
)

data class ParsedEpub(
    val title: String,
    val author: String,
    val chapters: List<EpubChapter>
)

data class EpubPageSlice(
    val text: String,
    val firstParagraphIndex: Int,
    val lastParagraphIndex: Int
)

object EpubPaginator {

    fun paginateChapter(
        paragraphs: List<String>,
        paint: TextPaint,
        availWidth: Int,
        availHeight: Int,
        lineSpacingAdd: Float = 6f
    ): List<EpubPageSlice> {
        if (paragraphs.isEmpty()) return listOf(EpubPageSlice("", 0, 0))
        val width = availWidth.coerceAtLeast(120)
        val height = availHeight.coerceAtLeast(160)

        val fullBuilder = StringBuilder()
        val paraStartOffsets = IntArray(paragraphs.size)
        for (i in paragraphs.indices) {
            paraStartOffsets[i] = fullBuilder.length
            fullBuilder.append(paragraphs[i])
            if (i < paragraphs.lastIndex) {
                fullBuilder.append("\n\n")
            }
        }
        val fullText = fullBuilder.toString()
        if (fullText.isBlank()) return listOf(EpubPageSlice("", 0, 0))

        val layout = StaticLayout.Builder.obtain(fullText, 0, fullText.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(lineSpacingAdd, 1.0f)
            .setIncludePad(false)
            .build()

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
            val sliceText = fullText.substring(charStart, charEnd).trim()

            val firstPara = findParagraphForOffset(paraStartOffsets, charStart)
            val lastPara = findParagraphForOffset(paraStartOffsets, (charEnd - 1).coerceAtLeast(charStart))

            if (sliceText.isNotEmpty()) {
                pages.add(EpubPageSlice(sliceText, firstPara, lastPara))
            }
            startLine = lastLineOnPage + 1
        }
        return if (pages.isEmpty()) listOf(EpubPageSlice(fullText, 0, paragraphs.lastIndex)) else pages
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
                val paragraphs = htmlToParagraphs(rawHtml)
                if (paragraphs.isNotEmpty()) {
                    val heading = extractHeading(rawHtml) ?: "Chapitre ${chapters.size + 1}"
                    chapters.add(EpubChapter(heading, paragraphs))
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
        val text = Html.fromHtml(m.groupValues[1], Html.FROM_HTML_MODE_LEGACY).toString().trim()
        return text.takeIf { it.isNotBlank() && it.length <= 90 }
    }

    private fun htmlToParagraphs(rawHtml: String): List<String> {
        val cleaned = rawHtml
            .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<head[^>]*>.*?</head>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("</?(p|div|h[1-6]|li|blockquote|tr|br)\\b[^>]*>", RegexOption.IGNORE_CASE), "\n")
        val plain = Html.fromHtml(cleaned, Html.FROM_HTML_MODE_LEGACY).toString()
        return plain.split("\n")
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() }
    }

    private fun safeNextText(parser: XmlPullParser): String {
        return try {
            parser.nextText()?.trim() ?: ""
        } catch (_: Exception) {
            ""
        }
    }
}
