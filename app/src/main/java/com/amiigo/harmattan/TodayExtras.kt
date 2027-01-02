package com.amiigo.harmattan

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Handler
import android.os.Looper
import java.io.File
import java.util.Calendar
import java.util.concurrent.Executors
import java.util.zip.ZipInputStream
import kotlin.math.abs

/**
 * Les blocs personnels du feed de Today (repris des autres lanceurs de Mathieu) :
 * citation inspirante, livre EPUB en cours, horoscope, scores ESPN en direct
 * et jeux. Chacun s'active ou se coupe dans les options de cette vue
 * (Customize Today et l'écran Feed), dans l'ordre choisi. Les flux RSS
 * (actualité, info sport, podcasts…) vivent dans la liste unique des sources
 * du feed (EventStore) : plus de sections Actualité / Info sport séparées,
 * un seul endroit pour ajouter un flux. Les scores ESPN des compétitions
 * suivies arrivent directement dans le feed.
 */
object TodayExtras {
    private lateinit var app: Context
    private val prefs get() = app.getSharedPreferences("today_extras", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val listeners = mutableListOf<() -> Unit>()

    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        seedOpmlFeeds()
        seedAfterFoot()
        seedAfterFootV13()
        migrateToUnifiedFeeds()
        migrateAppsBlockBeforeRss()
        migrateAppsBlockFirst()
    }

    /**
     * 1.0.28 : le bloc Notifications des applications passe avant les flux
     * RSS (une fois). Placé après, un post LinkedIn/Instagram était enterré
     * sous des dizaines de titres RSS et semblait ne jamais arriver.
     * L'ordre reste modifiable ensuite dans Ordre du feed.
     */
    private fun migrateAppsBlockBeforeRss() {
        if (prefs.getBoolean("apps_block_before_rss_v28", false)) return
        val order = feedOrder.toMutableList()
        val appsAt = order.indexOf("apps")
        val rssAt = order.indexOf("rss")
        if (appsAt >= 0 && rssAt >= 0 && appsAt > rssAt) {
            order.removeAt(appsAt)
            order.add(order.indexOf("rss"), "apps")
        }
        prefs.edit().putString("feed_order", order.joinToString(","))
            .putBoolean("apps_block_before_rss_v28", true).apply()
    }

    /**
     * 1.0.29 : le bloc Notifications des applications passe en tête du feed
     * (une fois), comme dans le projet d'origine où les posts des applications
     * arrivaient juste sous l'en-tête Feed. Placé après citation, EPUB,
     * horoscope, ESPN et jeux, un post LinkedIn semblait ne jamais arriver.
     * L'ordre reste modifiable ensuite dans Ordre du feed.
     */
    private fun migrateAppsBlockFirst() {
        if (prefs.getBoolean("apps_block_first_v29", false)) return
        val order = feedOrder.toMutableList()
        if (order.remove("apps")) order.add(0, "apps")
        prefs.edit().putString("feed_order", order.joinToString(","))
            .putBoolean("apps_block_first_v29", true).apply()
    }

    fun addListener(l: () -> Unit) { listeners += l }
    fun removeListener(l: () -> Unit) { listeners -= l }
    private fun changed() = main.post { listeners.forEach { it() } }

    // ---- options (dans la vue Today et dans l'écran Feed) ----

    var showQuote: Boolean
        get() = prefs.getBoolean("quote", true)
        set(v) { prefs.edit().putBoolean("quote", v).apply(); changed() }
    var showEpub: Boolean
        get() = prefs.getBoolean("epub", true)
        set(v) { prefs.edit().putBoolean("epub", v).apply(); changed() }
    var showHoroscope: Boolean
        get() = prefs.getBoolean("horoscope", true)
        set(v) { prefs.edit().putBoolean("horoscope", v).apply(); changed() }
    /** Les scores ESPN en direct des compétitions choisies dans le menu. */
    var showEspnLive: Boolean
        get() = prefs.getBoolean("espn_live", true)
        set(v) {
            prefs.edit().putBoolean("espn_live", v).apply()
            if (!v) espnLive = emptyList()
            changed(); if (v) refresh(force = true)
        }
    var showAi: Boolean
        get() = prefs.getBoolean("ai", true)
        set(v) { prefs.edit().putBoolean("ai", v).apply(); changed() }
    var showGames: Boolean
        get() = prefs.getBoolean("games", true)
        set(v) { prefs.edit().putBoolean("games", v).apply(); changed() }

    val anyOn: Boolean get() = showAi || showQuote || showEpub || showHoroscope || showEspnLive || showGames

    // ---- ordre des éléments du feed (modifiable dans les options de la vue) ----

    val BLOCKS = listOf("apps", "ai", "quote", "epub", "horoscope", "espn", "games", "rss")
    val BLOCK_LABELS = mapOf(
        "quote" to "Citation", "epub" to "Livre EPUB", "horoscope" to "Horoscope",
        "espn" to "Sport en direct (ESPN)", "games" to "Jeux",
        "rss" to "Flux RSS et podcasts", "apps" to "Notifications des applications",
        "ai" to "Demander à Meego (IA locale)",
    )

    /** L'ordre choisi ; les blocs inconnus ou absents sont réconciliés sans perdre le choix. */
    val feedOrder: List<String>
        get() {
            // Migrations : rubrique (1.0.7) puis Actualité / Info sport (1.0.17)
            // fusionnés — les flux RSS à la place d'Actualité, ESPN à celle du Sport.
            val saved = prefs.getString("feed_order", "").orEmpty().split(",").map { it.trim() }
                .flatMap {
                    when (it) {
                        "rubrique" -> listOf("rss", "espn")
                        "news" -> listOf("rss")
                        "sport" -> listOf("espn")
                        else -> listOf(it)
                    }
                }
                .filter { it in BLOCKS }.distinct()
            val reconciled = (saved + BLOCKS.filter { it !in saved }).toMutableList()
            // Séparation 1.0.23, ordre 1.0.28 : les notifications des
            // applications ont leur propre bloc, juste avant les flux RSS —
            // après, elles étaient enterrées sous les titres RSS.
            if ("apps" !in saved && "rss" in saved) {
                reconciled.remove("apps")
                reconciled.add(reconciled.indexOf("rss"), "apps")
            }
            return reconciled
        }

    fun moveBlock(id: String, delta: Int) {
        val order = feedOrder.toMutableList()
        val from = order.indexOf(id)
        val to = from + delta
        if (from < 0 || to !in order.indices) return
        order.removeAt(from); order.add(to, id)
        prefs.edit().putString("feed_order", order.joinToString(",")).apply()
        changed()
    }

    /** Ouvre les jeux du feed (bibliothèque Game Boy / Color). */
    fun openGames(ctx: Context) {
        runCatching {
            ctx.startActivity(Intent(ctx, GamesActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** Dernier jeu joué, pour la ligne Jeux du feed. */
    fun lastGameTitle(ctx: Context): String? {
        val name = ctx.getSharedPreferences("games", Context.MODE_PRIVATE)
            .getString("last_rom", null) ?: return null
        val file = File(File(ctx.filesDir, "games"), name)
        if (!file.isFile) return null
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        return if (bytes.size >= 0x150) GameBoyCore.parseHeaderTitle(bytes, file.nameWithoutExtension)
        else file.nameWithoutExtension
    }

    private var coverCacheKey: String? = null
    private var coverCache: Bitmap? = null

    /**
     * L'image du jeu en cours, à la place du carré vert : la capture de la partie
     * (enregistrée par la console), sinon une jaquette dessinée au nom du jeu.
     */
    fun lastGameCover(ctx: Context): Bitmap? {
        val name = ctx.getSharedPreferences("games", Context.MODE_PRIVATE)
            .getString("last_rom", null) ?: return null
        val rom = File(File(ctx.filesDir, "games"), name)
        if (!rom.isFile) return null
        val shot = File(File(ctx.filesDir, "games"), name + ".png")
        val key = name + "|" + shot.lastModified()
        if (key == coverCacheKey) return coverCache
        val bmp = shot.takeIf { it.isFile }?.let { BitmapFactory.decodeFile(it.path) }
            ?: generatedGameCover(lastGameTitle(ctx) ?: rom.nameWithoutExtension)
        coverCacheKey = key; coverCache = bmp
        return bmp
    }

    /** Clé de l'image du jeu en cours : change quand la capture change, pour rafraîchir la ligne du feed. */
    fun lastGameCoverKey(ctx: Context): String {
        val name = ctx.getSharedPreferences("games", Context.MODE_PRIVATE)
            .getString("last_rom", null) ?: return "none"
        val shot = File(File(ctx.filesDir, "games"), name + ".png")
        return name + "|" + shot.lastModified()
    }

    /** Jaquette de secours, propre à chaque jeu (couleurs et titre), jamais un carré uni. */
    /** Jaquette dessinée d'un jeu sans capture encore (bibliothèque et feed). */
    fun generatedCoverFor(title: String): Bitmap = generatedGameCover(title)

    private fun generatedGameCover(title: String): Bitmap {
        val w = 320; val h = 288
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val palettes = arrayOf(
            intArrayOf(0xFF123B7A.toInt(), 0xFF2E9CCA.toInt()), intArrayOf(0xFF4A145A.toInt(), 0xFFC2185B.toInt()),
            intArrayOf(0xFF7A2E0E.toInt(), 0xFFF2A541.toInt()), intArrayOf(0xFF0E4D3C.toInt(), 0xFF2FBF71.toInt()),
            intArrayOf(0xFF263238.toInt(), 0xFF78909C.toInt()), intArrayOf(0xFF5D4037.toInt(), 0xFFD7A86E.toInt()),
        )
        val colors = palettes[abs(title.lowercase().hashCode()) % palettes.size]
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), colors[0], colors[1], Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
        val deco = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; alpha = 46 }
        c.drawCircle(w * 0.82f, h * 0.20f, 74f, deco)
        c.drawCircle(w * 0.12f, h * 0.88f, 58f, deco)
        val strip = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC000000.toInt() }
        c.drawRect(0f, h - 48f, w.toFloat(), h.toFloat(), strip)
        val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 25f; typeface = Typeface.DEFAULT_BOLD; letterSpacing = 0.18f
        }
        c.drawText("GAME BOY", 22f, h - 16f, small)
        // Titre en grandes lettres, retour à la ligne par mots.
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 42f; typeface = Typeface.DEFAULT_BOLD
            setShadowLayer(5f, 0f, 3f, 0x99000000.toInt())
        }
        val lines = ArrayList<String>()
        var line = ""
        for (word in title.uppercase().split(Regex("\\s+"))) {
            val candidate = if (line.isEmpty()) word else "$line $word"
            if (titlePaint.measureText(candidate) <= w - 44f || line.isEmpty()) line = candidate
            else { lines += line; line = word }
            if (lines.size == 3) break
        }
        if (line.isNotEmpty() && lines.size < 4) lines += line
        var y = 66f
        for (l in lines.take(4)) { c.drawText(l, 22f, y, titlePaint); y += 48f }
        val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; alpha = 150; style = Paint.Style.STROKE; strokeWidth = 4f }
        c.drawRoundRect(RectF(7f, 7f, w - 7f, h - 7f), 18f, 18f, frame)
        return bmp
    }

    // ---- sport en direct ESPN : compétitions à suivre, choisies dans le menu ----

    /** Toutes les compétitions ESPN proposées dans le menu (sport, compétition). */
    val espnOptions: List<Pair<SportsRepository.SportCategory, SportsRepository.LeagueOption>>
        get() = SportsRepository.CATEGORIES.flatMap { cat ->
            cat.leagues.filter { it.espnPath.isNotBlank() }.map { cat to it }
        }

    fun espnKey(cat: SportsRepository.SportCategory, league: SportsRepository.LeagueOption): String =
        cat.id + "|" + league.code

    /**
     * Les compétitions ESPN suivies. Au premier lancement, on reprend le choix
     * de l'ancienne rubrique Sport si c'était une compétition ESPN, sinon la
     * Ligue 1 seule, pour ne pas inonder le feed : le reste se coche au menu.
     */
    fun espnFollows(): Set<String> {
        val valid = espnOptions.map { espnKey(it.first, it.second) }.toSet()
        if (!prefs.contains("espn_follows")) {
            val old = app.getSharedPreferences("sport", Context.MODE_PRIVATE)
            val cat = old.getString("category", "foot") ?: "foot"
            val league = old.getString("league_$cat", null)
            val migrated = if (league != null && "$cat|$league" in valid) "$cat|$league" else "foot|fra.1"
            prefs.edit().putString("espn_follows", migrated).apply()
            return setOf(migrated)
        }
        return prefs.getString("espn_follows", "").orEmpty().lines()
            .map { it.trim() }.filter { it in valid }.toSet()
    }

    fun isEspnFollowed(cat: SportsRepository.SportCategory, league: SportsRepository.LeagueOption): Boolean =
        espnKey(cat, league) in espnFollows()

    /** Suit ou ne suit plus une compétition ESPN, effet immédiat dans le feed. */
    fun setEspnFollowed(cat: SportsRepository.SportCategory, league: SportsRepository.LeagueOption, on: Boolean) {
        val key = espnKey(cat, league)
        val follows = espnFollows().toMutableSet()
        if (on) follows += key else follows -= key
        prefs.edit().putString("espn_follows", follows.joinToString("\n"))
            .putLong("espn_update", 0L).apply()
        urlsGeneration++
        if (!on) {
            espnLive = espnLive.filter { !it.key.startsWith("espn:$key|") }
            changed()
        } else if (showEspnLive) refresh(force = true)
    }

    // ---- citation ----

    private var quoteShift = 0

    /** La citation du jour (parmi les 538 des autres lanceurs) ; un toucher en montre une autre. */
    fun quote(): Pair<String, String> {
        val cal = Calendar.getInstance()
        val seed = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
        return feedQuotes[abs(seed + quoteShift * 137) % feedQuotes.size]
    }

    fun nextQuote() { quoteShift++; changed() }

    // ---- horoscope ----

    val SIGNS = arrayOf(
        "♈ Bélier", "♉ Taureau", "♊ Gémeaux", "♋ Cancer",
        "♌ Lion", "♍ Vierge", "♎ Balance", "♏ Scorpion",
        "♐ Sagittaire", "♑ Capricorne", "♒ Verseau", "♓ Poissons",
    )

    var sign: Int
        get() = prefs.getInt("sign", 0).coerceIn(0, SIGNS.lastIndex)
        set(v) { prefs.edit().putInt("sign", v.coerceIn(0, SIGNS.lastIndex)).apply(); changed() }

    private val GENERAL = arrayOf(
        "Une clarté nouvelle vous aide à trancher sans hésitation sur un sujet laissé en suspens.",
        "Votre calme fait toute la différence aujourd'hui : avancez pas à pas sans vous laisser presser.",
        "Osez simplifier : en allant droit à l'essentiel, vous gagnez un temps précieux aujourd'hui.",
        "Un contretemps mineur se transforme vite en occasion d'améliorer votre organisation.",
        "Une belle énergie de fond vous permet d'avancer avec méthode et sérénité.",
        "Votre intuition est particulièrement juste pour repérer ce qui compte vraiment.",
    )
    private val WORK = arrayOf(
        "Priorisez une seule tâche clé à la fois : votre concentration est votre meilleur atout.",
        "Un détail observé sur le terrain vous donne une longueur d'avance appréciable.",
        "Restez méthodique face aux demandes urgentes : tout ne mérite pas la même priorité.",
        "Une idée pratique mérite d'être partagée ; votre franc-parler constructif sera bien reçu.",
        "Un pas concret vaut mieux que dix scénarios dans la tête.",
    )
    private val LOVE = arrayOf(
        "Une belle dynamique d'échange facilite les accords et dissipe les petits malentendus.",
        "Écoutez entre les lignes : un proche apprécie particulièrement votre présence attentive.",
        "Prenez le temps d'un vrai moment hors écran avec ceux qui comptent pour vous.",
        "Une conversation anodine pourrait vous souffler une piste très utile pour la suite de la semaine.",
    )
    private val ADVICE = arrayOf(
        "Protégez votre attention : dites non à une distraction inutile.",
        "Gardez votre énergie pour ce qui dépend réellement de vous.",
        "Accordez-vous une vraie pause respiratoire loin du bruit.",
        "Prenez quelques minutes de recul en milieu de journée pour garder l'esprit net et disponible.",
    )

    /** L'horoscope du jour du signe choisi, comme dans MeeGo. */
    fun horoscope(): String {
        val cal = Calendar.getInstance()
        val seed = abs((cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)) * 31 + sign * 17)
        return GENERAL[seed % GENERAL.size] + "\n" +
            WORK[(seed / 3 + sign) % WORK.size] + "\n" +
            LOVE[(seed / 5 + sign) % LOVE.size] + "\n" +
            ADVICE[(seed / 7 + sign) % ADVICE.size]
    }

    // ---- anciennes adresses Actualité / Info sport : migration 1.0.17 ----
    // Ces listes ne servent plus qu'à alimenter une fois la liste unique des
    // flux RSS (EventStore) ; ensuite tout se gère là, en un seul endroit.

    /** Les adresses d'origine, proposées au premier lancement et restaurables. */
    val DEFAULT_NEWS_URLS = listOf(
        "https://www.francetvinfo.fr/titres.rss",
        "https://www.lemonde.fr/rss/une.xml",
    )
    val DEFAULT_SPORT_URLS = listOf(
        "https://www.francetvinfo.fr/sports.rss",
        "https://www.lequipe.fr/rss/actu_rss.xml",
        // Ajouté directement à la demande de Mathieu, sans adresse à coller.
        Rss.AFTER_FOOT_URL,
    )

    /** Nom lisible des adresses d'origine, pour les reconnaître dans les options. */
    val URL_NAMES = mapOf(
        "https://www.francetvinfo.fr/titres.rss" to "franceinfo — titres",
        "https://www.lemonde.fr/rss/une.xml" to "Le Monde — à la une",
        "https://www.francetvinfo.fr/sports.rss" to "franceinfo — sport",
        "https://www.lequipe.fr/rss/actu_rss.xml" to "L'Équipe — actualité",
        "https://feeds.simplecast.com/VVMraBM_" to "L'After Foot — RMC (podcast)",
        // Les flux du fichier OPML de Mathieu (1.0.11), rangés Actualité / Sport.
        "https://www.20minutes.fr/feeds/rss-hightech.xml" to "20 Minutes — High-Tech",
        "https://www.20minutes.fr/feeds/rss-people.xml" to "20 Minutes — People",
        "https://www.20minutes.fr/feeds/rss-economie.xml" to "20 Minutes — Économie",
        "https://www.20minutes.fr/feeds/rss-une.xml" to "20 Minutes — À la une",
        "https://rmcsport.bfmtv.com/rss/fil-sport/" to "RMC Sport — Fil Sport",
        "https://rmcsport.bfmtv.com/rss/sports-de-combat/boxe/" to "RMC Sport — Boxe",
        "https://rmcsport.bfmtv.com/rss/football/coupe-du-monde/" to "RMC Sport — Coupe du Monde",
        "https://rmcsport.bfmtv.com/rss/jeux-olympiques/" to "RMC Sport — Jeux Olympiques",
        "https://rmcsport.bfmtv.com/rss/football/ligue-1/" to "RMC Sport — Ligue 1",
        "https://rmcsport.bfmtv.com/rss/football/transferts/" to "RMC Sport — Mercato",
        "https://rmcsport.bfmtv.com/rss/football/premier-league/" to "RMC Sport — Premier League",
    )

    /** Les flux OPML de Mathieu, ajoutés une fois aux adresses (désactivés, à cocher). */
    private val OPML_NEWS_URLS = listOf(
        "https://www.20minutes.fr/feeds/rss-hightech.xml",
        "https://www.20minutes.fr/feeds/rss-people.xml",
        "https://www.20minutes.fr/feeds/rss-economie.xml",
        "https://www.20minutes.fr/feeds/rss-une.xml",
        "https://www.francetvinfo.fr/titres.rss",
    )
    private val OPML_SPORT_URLS = listOf(
        "https://rmcsport.bfmtv.com/rss/fil-sport/",
        "https://rmcsport.bfmtv.com/rss/sports-de-combat/boxe/",
        "https://rmcsport.bfmtv.com/rss/football/coupe-du-monde/",
        "https://rmcsport.bfmtv.com/rss/jeux-olympiques/",
        "https://rmcsport.bfmtv.com/rss/football/ligue-1/",
        "https://rmcsport.bfmtv.com/rss/football/transferts/",
        "https://rmcsport.bfmtv.com/rss/football/premier-league/",
    )

    /**
     * Ajoute une seule fois les flux du fichier OPML de Mathieu aux adresses
     * Actualité et Sport. Les nouveaux arrivent désactivés (interrupteur éteint)
     * pour ne pas inonder le feed d'un coup : il active ceux qu'il veut voir.
     * Un flux déjà présent garde son état.
     */
    private fun seedOpmlFeeds() {
        if (prefs.getBoolean("opml_seeded", false)) return
        val disabled = disabledKeys().toMutableSet()
        val e = prefs.edit()
        for ((kind, opml) in listOf("news" to OPML_NEWS_URLS, "sport" to OPML_SPORT_URLS)) {
            val current = urlsFor(kind)
            val added = opml.filter { it !in current }
            if (added.isNotEmpty()) {
                e.putString(if (kind == "sport") "sport_urls" else "news_urls",
                    (current + added).joinToString("\n"))
                added.forEach { disabled += "$kind|$it" }
            }
        }
        e.putString("disabled_urls", disabled.joinToString("\n"))
            .putBoolean("opml_seeded", true).apply()
    }

    /**
     * L'After Foot (RMC) ajouté une fois au Sport, activé : Mathieu l'a demandé
     * et le collage de l'adresse échouait. Déjà présent, son état est conservé.
     */
    private fun seedAfterFoot() {
        if (prefs.getBoolean("afterfoot_seeded_v12", false)) return
        val url = "https://feeds.simplecast.com/VVMraBM_"
        val current = urlsFor("sport")
        val e = prefs.edit()
        if (url !in current) {
            e.putString("sport_urls", (current + url).joinToString("\n"))
            e.putString("disabled_urls",
                disabledKeys().filter { it != "sport|$url" }.joinToString("\n"))
            e.putLong("extras_update", 0L)
        }
        e.putBoolean("afterfoot_seeded_v12", true).apply()
    }


    /**
     * 1.0.13 : L'After Foot est remis une fois dans Sport et activé, même
     * s'il avait été retiré ou masqué avant cette version. Ensuite, son
     * interrupteur et sa suppression sont de nouveau respectés.
     */
    private fun seedAfterFootV13() {
        if (prefs.getBoolean("afterfoot_seeded_v13", false)) return
        val current = urlsFor("sport")
        val e = prefs.edit()
        if (Rss.AFTER_FOOT_URL !in current)
            e.putString("sport_urls", (current + Rss.AFTER_FOOT_URL).joinToString("\n"))
        e.putString("disabled_urls",
            disabledKeys().filter { it != "sport|${Rss.AFTER_FOOT_URL}" }.joinToString("\n"))
            .putLong("extras_update", 0L)
            .putBoolean("afterfoot_seeded_v13", true).apply()
    }

    /**
     * 1.0.17 : les sections Actualité et Info sport sont supprimées. Tous leurs
     * flux rejoignent une fois la liste unique des flux RSS, avec leur nom et
     * leur état activé/masqué (interrupteur général coupé = flux masqués).
     * Ensuite, un flux supprimé de la liste unique ne revient pas.
     */
    private fun migrateToUnifiedFeeds() {
        if (prefs.getBoolean("rss_unified_v17", false)) return
        EventStore.init(app)
        val feeds = listOf("news" to prefs.getBoolean("news", true),
                "sport" to prefs.getBoolean("sport", true))
            .flatMap { (kind, masterOn) ->
                urlsFor(kind).map { url ->
                    Triple(url, urlName(url), masterOn && isUrlEnabled(kind, url))
                }
            }
        EventStore.mergeMigratedSources(feeds)
        prefs.edit().putBoolean("rss_unified_v17", true).apply()
    }

    /** Nom lisible d'une ancienne adresse, pour la migration vers la liste unique. */
    private fun urlName(url: String): String? = URL_NAMES[url] ?: runCatching {
        org.json.JSONObject(prefs.getString("url_names", "{}")!!).optString(url)
    }.getOrNull()?.takeIf { it.isNotEmpty() }

    // ---- activer / désactiver un flux sans le supprimer ----

    private fun disabledKeys(): Set<String> =
        prefs.getString("disabled_urls", "").orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    /** Ce flux est-il visible dans le feed ? Désactivé, il reste dans les options. */
    private fun isUrlEnabled(kind: String, url: String): Boolean = "$kind|$url" !in disabledKeys()

    /** Les anciennes adresses d'un bloc ("news" ou "sport"), pour la migration. */
    private fun urlsFor(kind: String): List<String> {
        val key = if (kind == "sport") "sport_urls" else "news_urls"
        if (!prefs.contains(key)) return if (kind == "sport") DEFAULT_SPORT_URLS else DEFAULT_NEWS_URLS
        return prefs.getString(key, "").orEmpty().lines().map { it.trim() }
            .filter { it.startsWith("http://") || it.startsWith("https://") }.distinct()
    }

    private var urlsGeneration = 0

    var espnLive: List<EventItem> = emptyList()
        private set

    /** Scores ESPN effacés par la croix rouge : ils ne reviennent pas à l'actualisation. */
    private fun espnDismissed(): LinkedHashSet<String> =
        prefs.getString("espn_dismissed", "").orEmpty().lines()
            .map { it.trim() }.filter { it.isNotEmpty() }.toCollection(LinkedHashSet())

    /** Efface un score ESPN du feed (petite croix rouge en appui long sur Today). */
    fun dismissEspn(item: EventItem) {
        val keys = espnDismissed()
        keys.remove(item.key); keys += item.key
        while (keys.size > 200) keys.remove(keys.first())
        prefs.edit().putString("espn_dismissed", keys.joinToString("\n")).apply()
        espnLive = espnLive.filter { it.key != item.key }
        changed()
    }
    private var refreshing = false
    private var espnLoaded = false

    /** Relit les scores ESPN en direct si périmés (5 min), ou tout de suite si [force]. */
    fun refresh(force: Boolean = false) {
        if (refreshing || !showEspnLive) return
        val now = System.currentTimeMillis()
        val espnStale = now - prefs.getLong("espn_update", 0L) >= 5 * 60_000L
        if (!force && !espnStale && (espnLive.isNotEmpty() || espnLoaded)) return
        refreshing = true
        val generation = urlsGeneration
        val wantedEspn = espnFollows()
        io.execute {
            val freshEspn = fetchEspnLive(wantedEspn)
            main.post {
                refreshing = false
                // Les compétitions suivies ont changé pendant la lecture :
                // on ne remet pas les anciens scores.
                if (generation != urlsGeneration) { refresh(force = true); return@post }
                espnLoaded = true
                if (showEspnLive) espnLive = freshEspn
                prefs.edit().putLong("espn_update", System.currentTimeMillis()).apply()
                changed()
            }
        }
    }

    /**
     * Les scores ESPN des compétitions suivies, en lignes du feed : en direct
     * d'abord, puis à venir, puis terminés. Le premier résultat de chaque
     * compétition suivie reste visible, sans inonder le feed.
     */
    private fun fetchEspnLive(follows: Set<String>): List<EventItem> {
        if (follows.isEmpty()) return emptyList()
        val perFollow = espnOptions.filter { espnKey(it.first, it.second) in follows }
            .map { (cat, league) ->
                val key = espnKey(cat, league)
                runCatching { SportsRepository.fetchEspnLive(cat.id, league.code) }
                    .getOrDefault(emptyList()).take(3).map { match ->
                        val title = when {
                            match.awayTeam.isBlank() -> match.homeTeam
                            match.state == "pre" -> match.homeTeam + " – " + match.awayTeam
                            else -> match.homeTeam + "  " + match.homeScore +
                                " – " + match.awayScore + "  " + match.awayTeam
                        }
                        EventItem(
                            key = "espn:$key|" + match.id,
                            pkg = "",
                            title = title,
                            body = match.statusText + " · " + match.leagueName,
                            subtitle = null,
                            time = System.currentTimeMillis(),
                            icon = null, image = null, intent = null,
                            link = match.link.ifBlank { null },
                            source = "ESPN live · " + cat.label + " · " + league.label,
                            clearable = false,
                        )
                    }
            }.filter { it.isNotEmpty() }
        val dismissed = espnDismissed()
        val visible = perFollow.map { list -> list.filter { it.key !in dismissed } }.filter { it.isNotEmpty() }
        val guaranteed = visible.map { it.first() }
        val rest = visible.flatten().filter { it !in guaranteed }
        return (guaranteed + rest).take(maxOf(12, guaranteed.size))
    }

    // ---- livre EPUB en cours ----

    val epubUri: String? get() = prefs.getString("epub_uri", null)
    val epubTitle: String? get() = prefs.getString("epub_title", null)
    val epubAuthor: String? get() = prefs.getString("epub_author", null)

    fun epubCover(): Bitmap? =
        File(app.filesDir, "epub_cover.png").takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }

    /** Ouvre le livre choisi dans le lecteur EPUB intégré, plein écran. */
    fun openEpub(ctx: Context) {
        if (epubUri == null) return
        runCatching {
            ctx.startActivity(Intent(ctx, EpubReaderActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /**
     * Retient le livre choisi (accès durable) et lit son titre, son auteur et sa
     * jaquette dans le fichier EPUB lui-même. Réseau disque : hors fil principal.
     */
    fun setEpub(ctx: Context, uri: Uri, done: (Boolean) -> Unit) {
        runCatching {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        io.execute {
            val meta = runCatching { readEpub(ctx, uri) }.getOrNull()
            main.post {
                if (meta == null) { done(false); return@post }
                prefs.edit()
                    .putString("epub_uri", uri.toString())
                    .putString("epub_title", meta.first)
                    .putString("epub_author", meta.second)
                    .apply()
                changed()
                done(true)
            }
        }
    }

    /** Titre et auteur depuis l'OPF de l'EPUB ; la jaquette est gardée en fichier. */
    private fun readEpub(ctx: Context, uri: Uri): Pair<String, String?>? {
        val entries = HashMap<String, ByteArray>()
        ctx.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zip ->
                var e = zip.nextEntry
                while (e != null) {
                    val name = e.name
                    // Ne garder que les petits fichiers de description et les images possibles.
                    if (!e.isDirectory && (name.endsWith(".opf") || name.endsWith("container.xml") ||
                            name.lowercase().let { it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".png") })
                    ) {
                        val bytes = zip.readBytes()
                        if (bytes.size in 1..4_000_000) entries[name] = bytes
                    }
                    e = zip.nextEntry
                }
            }
        } ?: return null
        val container = entries.entries.firstOrNull { it.key.endsWith("container.xml") }
            ?.value?.decodeToString().orEmpty()
        val opfPath = Regex("full-path=\"([^\"]+\\.opf)\"").find(container)?.groupValues?.get(1)
        val opfEntry = entries.entries.firstOrNull { it.key == opfPath }
            ?: entries.entries.firstOrNull { it.key.endsWith(".opf") } ?: return null
        val opf = opfEntry.value.decodeToString()
        fun tag(name: String): String? =
            Regex("<(?:dc:)?$name[^>]*>([^<]+)</(?:dc:)?$name>", RegexOption.IGNORE_CASE)
                .find(opf)?.groupValues?.get(1)?.trim()?.ifEmpty { null }
        val title = tag("title") ?: return null
        val author = tag("creator")
        // Jaquette : l'image déclarée cover dans l'OPF, sinon la première image du livre.
        val opfDir = opfEntry.key.substringBeforeLast('/', "")
        val coverHref = Regex("<meta[^>]*name=\"cover\"[^>]*content=\"([^\"]+)\"").find(opf)?.groupValues?.get(1)
            ?.let { id -> Regex("<item[^>]*id=\"$id\"[^>]*href=\"([^\"]+)\"").find(opf)?.groupValues?.get(1) }
            ?: Regex("<item[^>]*properties=\"[^\"]*cover-image[^\"]*\"[^>]*href=\"([^\"]+)\"").find(opf)?.groupValues?.get(1)
        val coverBytes = coverHref?.let { href ->
            entries[href] ?: entries[if (opfDir.isEmpty()) href else "$opfDir/$href"]
                ?: entries.entries.firstOrNull { it.key.endsWith("/" + href.substringAfterLast('/')) }?.value
        } ?: entries.entries.firstOrNull {
            it.key.lowercase().let { k -> k.endsWith(".jpg") || k.endsWith(".jpeg") || k.endsWith(".png") }
        }?.value
        val cover = coverBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        val file = File(app.filesDir, "epub_cover.png")
        if (cover != null) {
            val scaled = EventStore.scaleDown(cover, N9.ipx(168))
            runCatching { file.outputStream().use { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        } else file.delete()
        return title to author
    }
}
