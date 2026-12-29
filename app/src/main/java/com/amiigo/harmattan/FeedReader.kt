package com.amiigo.harmattan

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.Html
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Date

/**
 * Mode lecture du feed : toucher un article ou un épisode ouvre une fenêtre
 * plein écran avec le texte seul, sans charger la page du site. Aucun script
 * n'est exécuté, donc pas de publicité, pas de bandeau cookies et pas
 * d'avertissement par-dessus l'article. La croix en haut ferme ; le bouton
 * « Supprimer » en bas à gauche retire l'élément. Dès l'ouverture, l'article
 * ou l'épisode est marqué comme lu et ne réapparaît plus dans le feed.
 * Le bouton « Original » reste là pour ouvrir la page complète.
 */
object FeedReader {
    private class Article(val text: String, val imageUrl: String?, val note: String?)

    // Derniers articles extraits, pour rouvrir aussitôt sans retélécharger la page.
    private val cache = object : LinkedHashMap<String, Article>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Article>) = size > 20
    }

    /** Un élément du feed lisible ici : article RSS, actualité, sport ou épisode de podcast. */
    fun canRead(item: EventItem): Boolean =
        item.origin != null && (articleUrl(item) != null || audioUrl(item) != null || !item.fullBody.isNullOrBlank())

    private fun isAudioUrl(url: String?): Boolean {
        if (url.isNullOrEmpty()) return false
        val path = url.substringBefore('?').lowercase()
        return path.endsWith(".mp3") || path.endsWith(".m4a") || path.endsWith(".ogg") ||
            path.endsWith(".opus") || path.endsWith(".aac") || path.endsWith(".wav")
    }

    private fun audioUrl(item: EventItem): String? =
        item.audioLink ?: item.link?.takeIf { isAudioUrl(it) }

    private fun articleUrl(item: EventItem): String? =
        item.articleLink?.takeIf { it.startsWith("http") }
            ?: item.link?.takeIf { it.startsWith("http") && !isAudioUrl(it) }

    fun show(ctx: Context, item: EventItem) {
        if (ctx !is Activity || ctx.isFinishing || ctx.isDestroyed) {
            EventStore.open(item)
            return
        }
        val density = ctx.resources.displayMetrics.density
        fun dp(v: Int) = (v * density + 0.5f).toInt()

        val dialog = Dialog(ctx, android.R.style.Theme_DeviceDefault_NoActionBar)
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
        }

        fun label(text: String, sizeSp: Float, color: Int, bold: Boolean = false) = TextView(ctx).apply {
            this.text = text
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            typeface = if (bold) N9.bold else N9.regular
            setLineSpacing(0f, 1.35f)
        }

        // En-tête : source et date, fermeture toujours visible.
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(22), dp(18), dp(10), dp(10))
        }
        val source = item.source?.takeIf { it.isNotEmpty() } ?: "Feed"
        val date = DateFormat.getMediumDateFormat(ctx).format(Date(item.time)) + " · " +
            DateFormat.getTimeFormat(ctx).format(Date(item.time))
        header.addView(label("$source\n$date", 13f, 0xFF9E9E9E.toInt()).apply {
            setLineSpacing(0f, 1.2f)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(TextView(ctx).apply {
            text = "✕"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            typeface = N9.regular
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF262626.toInt())
            }
            contentDescription = "Fermer le mode lecture"
            setOnClickListener { dialog.dismiss() }
        }, LinearLayout.LayoutParams(dp(56), dp(56)))
        card.addView(header)
        card.addView(View(ctx).apply { setBackgroundColor(0xFF262626.toInt()) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))

        val content = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(18), dp(22), dp(28))
        }
        val image = ImageView(ctx).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = if (item.image == null) View.GONE else View.VISIBLE
            item.image?.let { setImageBitmap(it) }
            contentDescription = "Image de l'article"
        }
        content.addView(image, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(250)).apply {
            bottomMargin = dp(18)
        })
        content.addView(label(item.title, 26f, Color.WHITE, bold = true).apply {
            setLineSpacing(0f, 1.18f)
        })
        val loadingRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(16), 0, dp(4))
        }
        loadingRow.addView(ProgressBar(ctx).apply { isIndeterminate = true },
            LinearLayout.LayoutParams(dp(28), dp(28)).apply { marginEnd = dp(12) })
        loadingRow.addView(label("Chargement du mode lecture…", 14f, 0xFFBDBDBD.toInt()))
        content.addView(loadingRow)

        val body = label(initialText(item), 18f, 0xFFF2F2F2.toInt()).apply {
            setPadding(0, dp(14), 0, 0)
            setLineSpacing(0f, 1.48f)
            setTextIsSelectable(true)
        }
        content.addView(body)
        val note = label("", 13f, 0xFF9E9E9E.toInt()).apply {
            setPadding(0, dp(22), 0, 0)
            visibility = View.GONE
        }
        content.addView(note)

        val scroll = ScrollView(ctx).apply {
            isFillViewport = false
            isVerticalScrollBarEnabled = true
            addView(content)
        }
        card.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // Boutons du bas : supprimer à gauche, écouter un podcast, ou ouvrir la page d'origine.
        // La fermeture se fait par la croix en haut à droite.
        val buttons = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(14), dp(10), dp(14), dp(22))
        }
        fun actionButton(text: String, primary: Boolean, delete: Boolean = false, action: () -> Unit) = Button(ctx).apply {
            this.text = text
            isAllCaps = false
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = if (primary) N9.bold else N9.regular
            background = GradientDrawable().apply {
                setColor(when {
                    delete -> 0xFF8E1F1F.toInt()
                    primary -> 0xFF1565C0.toInt()
                    else -> 0xFF262626.toInt()
                })
                cornerRadius = dp(16).toFloat()
            }
            setOnClickListener { action() }
        }
        buttons.addView(actionButton("Supprimer", false, delete = true) {
            EventStore.markFeedItemRead(item)
            TodayExtras.removeFeedItem(item)
            dialog.dismiss()
        }, LinearLayout.LayoutParams(0, dp(54), 1f).apply { marginEnd = dp(8) })
        audioUrl(item)?.let { audio ->
            buttons.addView(actionButton("▶ Écouter", true) {
                dialog.dismiss()
                EventStore.openLink(audio, item.pkg)
            }, LinearLayout.LayoutParams(0, dp(54), 1.25f).apply { marginEnd = dp(8) })
        }
        articleUrl(item)?.let { article ->
            buttons.addView(actionButton("Original", audioUrl(item) == null) {
                dialog.dismiss()
                EventStore.openLink(article, item.pkg)
            }, LinearLayout.LayoutParams(0, dp(54), 1.1f))
        }
        card.addView(buttons)

        dialog.setContentView(card)
        dialog.setCanceledOnTouchOutside(false)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.BLACK))
            setDimAmount(0f)
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setGravity(Gravity.CENTER)
            addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
            if (Build.VERSION.SDK_INT >= 28) {
                attributes.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (Build.VERSION.SDK_INT >= 30) setDecorFitsSystemWindows(false)
        }
        dialog.show()
        // Vrai plein écran : barres système masquées, retour par balayage.
        dialog.window?.let { w ->
            if (Build.VERSION.SDK_INT >= 30) {
                w.insetsController?.let {
                    it.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                    it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            } else {
                @Suppress("DEPRECATION")
                w.decorView.systemUiVisibility =
                    (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
            }
        }
        // Lu dès l'ouverture : il ne doit pas réapparaître dans le feed,
        // que l'on ferme par la croix, Supprimer, Écouter ou Original.
        EventStore.markFeedItemRead(item)
        TodayExtras.removeFeedItem(item)

        val article = articleUrl(item)
        val full = item.fullBody?.trim().orEmpty()
        when {
            // Épisode de podcast : la description du flux est le texte à lire, l'audio est au bouton.
            audioUrl(item) != null && article == null -> {
                loadingRow.visibility = View.GONE
                note.text = "Description de l'épisode, sans la page du site. Touche Écouter pour lancer l'audio."
                note.visibility = View.VISIBLE
            }
            // Flux qui donne déjà l'article entier : rien à télécharger.
            full.length >= 2500 -> {
                loadingRow.visibility = View.GONE
                body.text = full
                note.text = "Mode lecture : texte du flux, sans publicité ni bandeau de la page."
                note.visibility = View.VISIBLE
            }
            article == null -> {
                loadingRow.visibility = View.GONE
                note.text = "Aperçu fourni par le flux."
                note.visibility = View.VISIBLE
            }
            else -> loadArticle(article, item) { result ->
                if (!dialog.isShowing) return@loadArticle
                loadingRow.visibility = View.GONE
                if (result.text.isNotEmpty()) body.text = result.text
                note.text = result.note ?: "Mode lecture : article seul, sans publicité ni bandeau de la page."
                note.visibility = View.VISIBLE
                scroll.scrollTo(0, 0)
                result.imageUrl?.let { imageUrl ->
                    Thread {
                        val bmp = runCatching { downloadImage(imageUrl) }.getOrNull()
                        if (bmp != null) image.post {
                            if (dialog.isShowing) {
                                image.setImageBitmap(bmp)
                                image.visibility = View.VISIBLE
                            }
                        }
                    }.start()
                }
            }
        }
    }

    private fun initialText(item: EventItem): String {
        val text = (item.fullBody ?: item.body).orEmpty().trim()
            .removePrefix("🎧").trim()
        return text.ifEmpty { "Chargement de l'article…" }
    }

    private fun loadArticle(url: String, item: EventItem, done: (Article) -> Unit) {
        synchronized(cache) { cache[url] }?.let {
            // Le rappel reste sur le fil principal, comme après un téléchargement.
            android.os.Handler(android.os.Looper.getMainLooper()).post { done(it) }
            return
        }
        Thread {
            val result = runCatching {
                val (html, finalUrl) = fetchPage(url)
                extract(html, finalUrl, item)
            }.getOrElse {
                Article(
                    text = initialText(item),
                    imageUrl = null,
                    note = "Le texte complet n'a pas pu être récupéré : aperçu du flux ci-dessus, " +
                        "ou touche Original pour ouvrir la page du site.",
                )
            }
            synchronized(cache) { cache[url] = result }
            android.os.Handler(android.os.Looper.getMainLooper()).post { done(result) }
        }.start()
    }

    /** Page téléchargée comme un navigateur, mais jamais affichée ni exécutée. */
    private fun fetchPage(url: String): Pair<String, String> {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36")
            setRequestProperty("Accept", "text/html,application/xhtml+xml,*/*;q=0.8")
            setRequestProperty("Accept-Language", "fr-FR,fr;q=0.9,en;q=0.5")
        }
        val code = c.responseCode
        if (code >= 400) {
            c.disconnect()
            throw java.io.IOException("HTTP $code")
        }
        val finalUrl = c.url.toString()
        val contentType = c.contentType.orEmpty()
        val out = ByteArrayOutputStream()
        c.inputStream.use { input ->
            val buffer = ByteArray(64 * 1024)
            while (out.size() < 3_500_000) {
                val n = input.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
            }
        }
        val bytes = out.toByteArray()
        val head = String(bytes, 0, minOf(bytes.size, 4096), Charsets.ISO_8859_1)
        val charsetName = Regex("charset=([A-Za-z0-9._-]+)", RegexOption.IGNORE_CASE)
            .find(contentType)?.groupValues?.get(1)
            ?: Regex("<meta[^>]+charset=[\"']?([A-Za-z0-9._-]+)", RegexOption.IGNORE_CASE)
                .find(head)?.groupValues?.get(1)
        val charset = charsetName?.let { runCatching { charset(it) }.getOrNull() } ?: Charsets.UTF_8
        return String(bytes, charset) to finalUrl
    }

    private fun downloadImage(url: String): Bitmap? {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
        }
        if (c.responseCode >= 400) {
            c.disconnect()
            return null
        }
        val bytes = c.inputStream.use { it.readBytes() }
        if (bytes.size > 8 * 1024 * 1024) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 1200 || bounds.outHeight / (sample * 2) >= 1200) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample })
    }

    // ---- extraction du texte de l'article ----

    private fun extract(html: String, baseUrl: String, item: EventItem): Article {
        val imageUrl = metaContent(html, "og:image") ?: metaContent(html, "twitter:image")
        val resolvedImage = imageUrl?.let {
            runCatching { URL(URL(baseUrl), decode(it)).toString() }.getOrNull()
        }
        val jsonText = jsonLdArticleBody(html)?.let { cleanParagraphs(it, item.title) }.orEmpty()
        val cleaned = removeUnwanted(html)
        val candidates = ArrayList<String>()
        Regex("<article\\b[^>]*>(.*?)</article>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .findAll(cleaned).forEach { candidates += it.groupValues[1] }
        Regex("<main\\b[^>]*>(.*?)</main>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .findAll(cleaned).forEach { candidates += it.groupValues[1] }
        candidates += cleaned

        var best = ""
        var bestScore = -1
        for (candidate in candidates) {
            val text = paragraphsFromHtml(candidate, item.title)
            val score = text.split("\n\n").sumOf { minOf(it.length, 700) }
            if (score > bestScore) {
                bestScore = score
                best = text
            }
        }

        var text = when {
            jsonText.length >= 500 && jsonText.length >= best.length * 0.65 -> jsonText
            best.length >= jsonText.length -> best
            else -> jsonText
        }
        val summary = initialText(item)
        if (text.length < 700) {
            val description = (metaContent(html, "og:description") ?: metaContent(html, "description"))
                ?.let { decode(it).trim() }.orEmpty()
            val parts = listOf(description, text, summary)
                .map { it.trim() }
                .filter { it.length >= 40 }
                .distinctBy { it.lowercase().take(120) }
            // Garder l'ordre résumé puis début d'article, sans répéter le même texte.
            text = parts.sortedByDescending { it.length }.take(2)
                .sortedBy { if (it == description) 0 else 1 }
                .joinToString("\n\n")
        }
        text = text.take(30_000).trim()
        val note = if (text.length < 700)
            "Le site ne fournit qu'un aperçu dans son flux ou sa page : texte disponible ci-dessus, " +
                "sans publicité ni bandeau. Original ouvre la page complète."
        else null
        return Article(text.ifEmpty { summary }, resolvedImage, note)
    }

    private fun removeUnwanted(html: String): String {
        var out = html.replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), " ")
        for (tag in listOf("script", "style", "noscript", "svg", "iframe", "form", "nav",
            "header", "footer", "aside", "button", "select", "textarea", "figure")) {
            out = out.replace(
                Regex("<$tag\\b[^>]*>.*?</$tag>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)),
                " ",
            )
        }
        return out
    }

    private fun paragraphsFromHtml(html: String, title: String): String {
        val paragraphs = ArrayList<String>()
        val seen = HashSet<String>()
        val blocks = Regex("<(h2|h3|p|blockquote|li)\\b[^>]*>(.*?)</\\1>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(html)
        for (block in blocks) {
            val tag = block.groupValues[1].lowercase()
            val inner = block.groupValues[2]
            val text = stripTags(inner)
            if (text.isEmpty()) continue
            val lower = text.lowercase()
            if (lower == title.lowercase().trim()) continue
            if (isBoilerplate(lower)) continue
            if (tag == "li" && text.length < 90) continue
            if ((tag == "p" || tag == "blockquote") && text.length < 45) continue
            if ((tag == "h2" || tag == "h3") && (text.length < 4 || text.length > 160)) continue
            // Listes de liens, menus et encarts : presque tout le texte est cliquable.
            val linkText = Regex("<a\\b[^>]*>(.*?)</a>",
                setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(inner)
                .sumOf { stripTags(it.groupValues[1]).length }
            if (text.length < 240 && linkText > text.length * 0.65) continue
            val key = lower.take(160)
            if (!seen.add(key)) continue
            paragraphs += if (tag == "h2" || tag == "h3") "▸ $text" else text
            if (paragraphs.sumOf { it.length } > 30_000) break
        }
        return paragraphs.joinToString("\n\n")
    }

    private fun isBoilerplate(lower: String): Boolean {
        val phrases = listOf(
            "cookie", "consentement", "publicité", "advertisement", "adblock", "bloqueur de publicité",
            "abonnez-vous", "s'abonner", "newsletter", "lire aussi", "à lire aussi", "sur le même sujet",
            "partager sur", "partagez cet article", "tous droits réservés", "copyright",
            "conditions générales", "politique de confidentialité", "mentions légales",
            "votre navigateur", "activer javascript", "javascript est désactivé",
            "contenu réservé aux abonnés", "article réservé aux abonnés", "déjà abonné",
            "créer un compte", "se connecter", "inscrivez-vous gratuitement",
            "suivez-nous", "retrouvez-nous sur", "téléchargez l'application",
            "les commentaires sont", "commentaires sont fermés", "signaler un abus",
        )
        return phrases.any { it in lower }
    }

    private fun stripTags(html: String): String {
        val withBreaks = html
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</(p|div|li|h[1-6]|blockquote)>", RegexOption.IGNORE_CASE), "\n")
        return decode(withBreaks.replace(Regex("<[^>]+>"), " "))
            .replace(Regex("[ \\t\\u00A0]+"), " ")
            .replace(Regex(" *\\n *"), "\n")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    private fun cleanParagraphs(raw: String, title: String): String {
        val text = stripTags(raw)
        return text.split(Regex("\\n{2,}"))
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.length >= 35 && it.lowercase() != title.lowercase().trim() && !isBoilerplate(it.lowercase()) }
            .distinctBy { it.lowercase().take(160) }
            .joinToString("\n\n")
    }

    private fun decode(text: String): String {
        var out = text
        repeat(2) {
            out = Html.fromHtml(out, Html.FROM_HTML_MODE_COMPACT).toString()
        }
        return out.replace('￼', ' ')
    }

    private fun metaContent(html: String, name: String): String? {
        for (match in Regex("<meta\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(html)) {
            val tag = match.value
            val key = Regex("(?:property|name)=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
                .find(tag)?.groupValues?.get(1)
            if (key.equals(name, true)) {
                return Regex("content=[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE)
                    .find(tag)?.groupValues?.get(1)?.takeIf { it.isNotEmpty() }
            }
        }
        return null
    }

    /** Texte complet déclaré par le site dans ses données structurées, quand il existe. */
    private fun jsonLdArticleBody(html: String): String? {
        var best: String? = null
        val scripts = Regex("<script\\b[^>]*type=[\"']application/ld\\+json[\"'][^>]*>(.*?)</script>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(html)
        fun visit(value: Any?) {
            when (value) {
                is JSONObject -> {
                    val body = value.optString("articleBody").trim()
                    if (body.length > (best?.length ?: 0)) best = body
                    val keys = value.keys()
                    while (keys.hasNext()) visit(value.opt(keys.next()))
                }
                is JSONArray -> for (i in 0 until value.length()) visit(value.opt(i))
            }
        }
        for (script in scripts) {
            val raw = decode(script.groupValues[1]).trim()
            runCatching { visit(JSONObject(raw)) }
                .recoverCatching { visit(JSONArray(raw)) }
        }
        return best
    }
}
