package com.volla.einklauncher

import android.util.Xml
import androidx.core.text.HtmlCompat
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.net.URLDecoder
import java.util.zip.ZipFile

object EpubParser {

    fun parse(epubFile: File): ParsedEpub {
        ZipFile(epubFile).use { zip ->
            val opfPath = findOpfPath(zip)
            var title = epubFile.nameWithoutExtension
            var author = ""
            val manifest = mutableMapOf<String, String>()
            val spineIds = mutableListOf<String>()

            if (opfPath != null) {
                val opfDir = opfPath.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
                val opfEntry = zip.getEntry(opfPath)
                if (opfEntry != null) {
                    zip.getInputStream(opfEntry).use { stream ->
                        val parser = Xml.newPullParser()
                        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                        parser.setInput(stream, null)
                        var ev = parser.eventType
                        while (ev != XmlPullParser.END_DOCUMENT) {
                            if (ev == XmlPullParser.START_TAG) {
                                val tag = parser.name.substringAfter(':').lowercase()
                                when (tag) {
                                    "title" -> {
                                        val t = safeNextText(parser).trim()
                                        if (t.isNotEmpty()) title = t
                                    }
                                    "creator" -> {
                                        val a = safeNextText(parser).trim()
                                        if (a.isNotEmpty() && author.isEmpty()) author = a
                                    }
                                    "item" -> {
                                        val id = parser.getAttributeValue(null, "id")
                                        val href = parser.getAttributeValue(null, "href")
                                        if (!id.isNullOrBlank() && !href.isNullOrBlank()) {
                                            manifest[id] = resolvePath(opfDir, href)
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
                }
            }

            val chapterPaths = mutableListOf<String>()
            for (idref in spineIds) {
                val p = manifest[idref] ?: continue
                if (p.endsWith(".xhtml", true) || p.endsWith(".html", true) || p.endsWith(".htm", true)) {
                    chapterPaths.add(p)
                }
            }

            if (chapterPaths.isEmpty()) {
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val name = entries.nextElement().name
                    if (name.endsWith(".xhtml", true) || name.endsWith(".html", true) || name.endsWith(".htm", true)) {
                        chapterPaths.add(name)
                    }
                }
                chapterPaths.sort()
            }

            val chapters = mutableListOf<EpubChapter>()
            chapterPaths.forEachIndexed { idx, path ->
                val entry = zip.getEntry(path) ?: findEntryCaseInsensitive(zip, path) ?: return@forEachIndexed
                val rawHtml = zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
                val chTitle = extractHeading(rawHtml) ?: "Chapitre ${chapters.size + 1}"
                val paragraphs = htmlToParagraphs(rawHtml)
                if (paragraphs.isNotEmpty()) {
                    chapters.add(EpubChapter(chTitle, paragraphs))
                }
            }

            if (chapters.isEmpty()) {
                chapters.add(EpubChapter("Contenu", listOf("Impossible d'extraire le texte de ce fichier EPUB (vérifiez qu'il n'est pas protégé par DRM).")))
            }

            return ParsedEpub(title, author, chapters)
        }
    }

    private fun findOpfPath(zip: ZipFile): String? {
        val container = zip.getEntry("META-INF/container.xml")
        if (container != null) {
            try {
                zip.getInputStream(container).use { stream ->
                    val parser = Xml.newPullParser()
                    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                    parser.setInput(stream, null)
                    var ev = parser.eventType
                    while (ev != XmlPullParser.END_DOCUMENT) {
                        if (ev == XmlPullParser.START_TAG && parser.name.substringAfter(':').equals("rootfile", true)) {
                            val fp = parser.getAttributeValue(null, "full-path")
                            if (!fp.isNullOrBlank()) return fp
                        }
                        ev = parser.next()
                    }
                }
            } catch (_: Exception) {}
        }
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val name = entries.nextElement().name
            if (name.endsWith(".opf", true)) return name
        }
        return null
    }

    private fun findEntryCaseInsensitive(zip: ZipFile, path: String): java.util.zip.ZipEntry? {
        val en = zip.entries()
        while (en.hasMoreElements()) {
            val e = en.nextElement()
            if (e.name.equals(path, ignoreCase = true)) return e
        }
        return null
    }

    private fun resolvePath(baseDir: String, href: String): String {
        val cleanHref = try {
            URLDecoder.decode(href.substringBefore('#'), "UTF-8")
        } catch (_: Exception) {
            href.substringBefore('#')
        }
        val combined = "$baseDir$cleanHref"
        val parts = combined.split("/")
        val stack = mutableListOf<String>()
        for (p in parts) {
            when (p) {
                "", "." -> {}
                ".." -> if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
                else -> stack.add(p)
            }
        }
        return stack.joinToString("/")
    }

    private fun extractHeading(html: String): String? {
        val regex = Regex("<(h1|h2|h3|title)[^>]*>(.*?)</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val m = regex.find(html) ?: return null
        val clean = HtmlCompat.fromHtml(m.groupValues[2], HtmlCompat.FROM_HTML_MODE_LEGACY).toString().trim()
        return if (clean.length in 2..90) clean else null
    }

    private fun htmlToParagraphs(rawHtml: String): List<String> {
        var s = rawHtml
            .replace(Regex("<head[^>]*>.*?</head>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("</(p|div|h1|h2|h3|h4|h5|h6|li|blockquote)>", RegexOption.IGNORE_CASE), "\n\n")
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")

        val plain = HtmlCompat.fromHtml(s, HtmlCompat.FROM_HTML_MODE_LEGACY)
            .toString()
            .replace('\u00A0', ' ')
            .replace("\r", "")

        val out = mutableListOf<String>()
        for (rawBlock in plain.split(Regex("\n\\s*\n"))) {
            val clean = rawBlock.replace(Regex("[ \t]+"), " ").replace(Regex("\n+"), " ").trim()
            if (clean.length < 2) continue
            if (clean.length <= 650) {
                out.add(clean)
            } else {
                // Split very long blocks on sentence boundaries so Google TTS stays crisp & responsive
                val sentences = clean.split(Regex("(?<=[.!?…])\\s+"))
                val buf = StringBuilder()
                for (sent in sentences) {
                    if (buf.length + sent.length > 500 && buf.isNotEmpty()) {
                        out.add(buf.toString().trim())
                        buf.clear()
                    }
                    if (buf.isNotEmpty()) buf.append(' ')
                    buf.append(sent)
                }
                if (buf.isNotEmpty()) out.add(buf.toString().trim())
            }
        }
        return out
    }

    private fun safeNextText(parser: XmlPullParser): String {
        return try {
            if (parser.next() == XmlPullParser.TEXT) parser.text ?: "" else ""
        } catch (_: Exception) {
            ""
        }
    }
}
