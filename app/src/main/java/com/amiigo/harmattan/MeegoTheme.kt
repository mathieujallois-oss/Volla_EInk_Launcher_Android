package com.amiigo.harmattan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Meego Update theme (Settings → Appearance → Theme).
 *
 * Three states, one store:
 * - [MODE_OLED]: the current wallpaper is pure OLED black. Home checks on
 *   activation that Android's home wallpaper really is that black (and puts
 *   it back if something else replaced it), so Recents stays black too.
 * - [MODE_IMAGE]: a picture chosen on the phone.
 * - [MODE_COVER]: a cover found by name (film, series, music, game) or a
 *   free image found by theme.
 *
 * For a picture, the accent colours and the dark surface tint are extracted
 * from the picture itself, so buttons, switches, sliders, selections and
 * the Active Frames edge follow the image instead of staying blue/magenta.
 */
object MeegoTheme {
    const val MODE_OLED = "oled"
    const val MODE_IMAGE = "image"
    const val MODE_COVER = "cover"
    const val MODE_MATRIX = "matrix"

    const val KIND_FILM = "film"
    const val KIND_SERIES = "series"
    const val KIND_MUSIC = "music"
    const val KIND_GAME = "game"
    const val KIND_IMAGE = "image"
    const val KIND_WALLPAPER = "wallpaper"

    const val DEFAULT_ACCENT = 0xFF4591FF.toInt()
    const val DEFAULT_ACCENT2 = 0xFFE6007E.toInt()

    data class Result(
        val title: String,
        val subtitle: String,
        val imageUrl: String,
        val thumbUrl: String,
        val source: String,
        val fallbackUrl: String? = null,
    )

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("home", Context.MODE_PRIVATE)

    /** Signature applied by this process (for phones that report no wallpaper id). */
    private var processSignature: String? = null

    private fun stored(ctx: Context, key: String): String? =
        runCatching { prefs(ctx).getString(key, null) }.getOrNull()

    private fun storedInt(ctx: Context, key: String, fallback: Int): Int =
        runCatching { prefs(ctx).getInt(key, fallback) }.getOrDefault(fallback)

    /**
     * The active mode. An install from before themes that already chose a
     * wallpaper keeps it as an image theme; with no picture, OLED black.
     * A stored image theme whose picture is gone falls back to OLED.
     */
    fun mode(ctx: Context): String {
        val m = stored(ctx, "theme_mode")
        return when {
            m == MODE_OLED -> MODE_OLED
            m == MODE_MATRIX -> MODE_MATRIX
            (m == MODE_IMAGE || m == MODE_COVER) && Wallpaper.exists(ctx) -> m
            m == MODE_IMAGE || m == MODE_COVER -> MODE_OLED
            Wallpaper.exists(ctx) -> MODE_IMAGE
            else -> MODE_OLED
        }
    }

    fun isOled(ctx: Context) = mode(ctx) == MODE_OLED
    fun isMatrix(ctx: Context) = mode(ctx) == MODE_MATRIX

    /**
     * The Matrix black / white / green filter: a colour's luminance is
     * remapped onto black -> deep green -> Matrix green -> white, alpha
     * kept. Applied baked into icon bitmaps (never a per-draw filter, so
     * scrolling grids cannot tile or stutter), which is what turns every
     * app, folder, feed and status icon noir-blanc-vert in this theme.
     */
    fun matrixColor(color: Int): Int {
        val a = Color.alpha(color)
        if (a == 0) return color
        val lum = (0.2126 * Color.red(color) + 0.7152 * Color.green(color) +
            0.0722 * Color.blue(color)) / 255.0
        val t = Math.pow(lum, 0.85).toFloat().coerceIn(0f, 1f)
        // Gradient stops: luminance -> (r, g, b), black to white via green.
        val stops = floatArrayOf(0f, 0.16f, 0.38f, 0.68f, 0.88f, 1f)
        val cols = arrayOf(
            intArrayOf(0, 0, 0), intArrayOf(0, 26, 8), intArrayOf(0, 179, 64),
            intArrayOf(0, 255, 65), intArrayOf(184, 255, 200), intArrayOf(255, 255, 255),
        )
        var i = 0
        while (i < stops.size - 2 && t > stops[i + 1]) i++
        val k = ((t - stops[i]) / (stops[i + 1] - stops[i])).coerceIn(0f, 1f)
        fun ch(j: Int) = (cols[i][j] + (cols[i + 1][j] - cols[i][j]) * k).toInt().coerceIn(0, 255)
        return Color.argb(a, ch(0), ch(1), ch(2))
    }

    /** [color] through the Matrix filter when that theme is on, else unchanged. */
    fun themedColor(ctx: Context, color: Int): Int =
        if (isMatrix(ctx)) matrixColor(color) else color

    /**
     * [src] through the Matrix filter when that theme is on, else [src]
     * itself. A bitmap already in the black / white / green palette (the
     * filter's own output, scaled or not) is returned as is, so applying
     * it twice — theme art first, then the finished icon — never washes
     * the greens brighter.
     */
    fun matrixFilter(ctx: Context, src: Bitmap): Bitmap {
        if (!isMatrix(ctx) || src.width <= 0 || src.height <= 0) return src
        val px = IntArray(src.width * src.height)
        src.getPixels(px, 0, src.width, 0, 0, src.width, src.height)
        var already = true
        for (c in px) {
            if (Color.alpha(c) <= 8) continue
            val g = Color.green(c)
            if (Color.red(c) > g + 2 || Color.blue(c) > g + 2) { already = false; break }
        }
        if (already) return src
        for (i in px.indices) px[i] = matrixColor(px[i])
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, src.width, 0, 0, src.width, src.height)
        return out
    }

    // Matrix rain greens, readable on the pure black it falls over.
    const val MATRIX_ACCENT = 0xFF00E65C.toInt()
    const val MATRIX_ACCENT2 = 0xFF00B340.toInt()
    const val MATRIX_SURFACE = 0xFF000A03.toInt()
    const val MATRIX_SECONDARY = 0xFF9FD8AE.toInt()

    fun name(ctx: Context): String = when (mode(ctx)) {
        MODE_OLED -> "Noir OLED"
        MODE_MATRIX -> "Matrix"
        else -> stored(ctx, "theme_name")?.takeIf { it.isNotBlank() } ?: "Image du téléphone"
    }

    fun summary(ctx: Context): String = when (mode(ctx)) {
        MODE_OLED -> "Noir OLED — fond actuel noir pur"
        MODE_MATRIX -> "Matrix — pluie de code défilante, filtre noir blanc vert"
        MODE_COVER -> name(ctx)
        else -> name(ctx)
    }

    fun accent(ctx: Context): Int = when {
        isMatrix(ctx) -> MATRIX_ACCENT
        isOled(ctx) -> DEFAULT_ACCENT
        else -> storedInt(ctx, "theme_accent", DEFAULT_ACCENT)
    }

    fun accent2(ctx: Context): Int = when {
        isMatrix(ctx) -> MATRIX_ACCENT2
        isOled(ctx) -> DEFAULT_ACCENT2
        else -> storedInt(ctx, "theme_accent2", DEFAULT_ACCENT2)
    }

    /** Very dark tint of the picture (pure black in OLED mode). */
    fun surface(ctx: Context): Int = when {
        isMatrix(ctx) -> MATRIX_SURFACE
        isOled(ctx) -> Color.BLACK
        else -> storedInt(ctx, "theme_surface", Color.BLACK)
    }

    /** Secondary text, lightly tinted by the picture. */
    fun secondary(ctx: Context): Int = when {
        isMatrix(ctx) -> MATRIX_SECONDARY
        isOled(ctx) -> 0xFFC8C8C8.toInt()
        else -> storedInt(ctx, "theme_secondary", 0xFFC8C8C8.toInt())
    }

    // ---- colour helpers (also used by Pill / settings widgets) ----

    fun mix(a: Int, b: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        fun ch(shift: Int): Int {
            val x = (a ushr shift) and 0xFF
            val y = (b ushr shift) and 0xFF
            return (x + (y - x) * k).toInt().coerceIn(0, 255)
        }
        return Color.rgb(ch(16), ch(8), ch(0))
    }

    fun darken(c: Int, t: Float) = mix(c, Color.BLACK, t)
    fun lighten(c: Int, t: Float) = mix(c, Color.WHITE, t)
    fun withAlpha(c: Int, alpha: Int) = (alpha.coerceIn(0, 255) shl 24) or (c and 0xFFFFFF)

    private fun luminance(c: Int): Double {
        fun lin(v: Int): Double {
            val x = v / 255.0
            return if (x <= 0.03928) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * lin(Color.red(c)) + 0.7152 * lin(Color.green(c)) + 0.0722 * lin(Color.blue(c))
    }

    /** Keep an accent readable on black without washing its hue out. */
    private fun readableOnBlack(c: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(c, hsv)
        if (hsv[1] > 0.12f) hsv[1] = hsv[1].coerceIn(0.45f, 0.92f)
        hsv[2] = hsv[2].coerceIn(0.68f, 0.96f)
        var out = Color.HSVToColor(hsv)
        var guard = 0
        while (luminance(out) < 0.16 && guard++ < 6) out = lighten(out, 0.18f)
        return out
    }

    private fun hueDistance(a: Int, b: Int): Float {
        val ha = FloatArray(3); val hb = FloatArray(3)
        Color.colorToHSV(a, ha); Color.colorToHSV(b, hb)
        val d = abs(ha[0] - hb[0]) % 360f
        return min(d, 360f - d)
    }

    /**
     * Palette from a picture: a vibrant accent, a second accent far enough
     * in hue, a near-black surface tint and a tinted secondary text colour.
     * Quantised colour buckets, scored by coverage and saturation, so a
     * small bright logo does not beat the poster's real colours.
     */
    fun palette(bmp: Bitmap): IntArray {
        val small = Bitmap.createScaledBitmap(bmp, 96, 96, true)
        val counts = HashMap<Int, Int>()
        val sums = HashMap<Int, LongArray>()
        var total = 0
        for (y in 0 until small.height) for (x in 0 until small.width) {
            val p = small.getPixel(x, y)
            if (Color.alpha(p) < 128) continue
            total++
            val key = ((Color.red(p) shr 4) shl 8) or ((Color.green(p) shr 4) shl 4) or (Color.blue(p) shr 4)
            counts[key] = (counts[key] ?: 0) + 1
            val s = sums.getOrPut(key) { LongArray(3) }
            s[0] = s[0] + Color.red(p); s[1] = s[1] + Color.green(p); s[2] = s[2] + Color.blue(p)
        }
        if (small !== bmp) small.recycle()
        if (total == 0) return intArrayOf(DEFAULT_ACCENT, DEFAULT_ACCENT2, Color.BLACK, 0xFFC8C8C8.toInt())

        data class Bucket(val color: Int, val share: Float, val sat: Float, val value: Float)
        val buckets = counts.entries.map { (key, n) ->
            val s = sums.getValue(key)
            val c = Color.rgb((s[0] / n).toInt(), (s[1] / n).toInt(), (s[2] / n).toInt())
            val hsv = FloatArray(3); Color.colorToHSV(c, hsv)
            Bucket(c, n.toFloat() / total, hsv[1], hsv[2])
        }.sortedByDescending { it.share }

        val dominant = buckets.first().color
        // Vibrant first: enough coverage, saturated, neither black nor white.
        val vibrant = buckets
            .filter { it.sat > 0.28f && it.value in 0.18f..0.98f }
            .maxByOrNull { sqrt(it.share.toDouble()) * (0.35 + it.sat) * (0.55 + it.value) }
        val accentRaw = vibrant?.color ?: buckets.maxByOrNull { it.share * (0.4f + it.value) }?.color ?: DEFAULT_ACCENT
        val accent = readableOnBlack(accentRaw)
        val secondRaw = buckets
            .filter { it.sat > 0.25f && it.value in 0.18f..0.98f && hueDistance(it.color, accentRaw) > 38f }
            .maxByOrNull { sqrt(it.share.toDouble()) * (0.35 + it.sat) }
            ?.color
        val accent2 = if (secondRaw != null) readableOnBlack(secondRaw) else {
            val hsv = FloatArray(3); Color.colorToHSV(accent, hsv)
            hsv[0] = (hsv[0] + 42f) % 360f
            Color.HSVToColor(hsv)
        }
        // Surface: the dominant colour taken almost to black (OLED-friendly).
        val surface = mix(dominant, Color.BLACK, 0.86f)
        val secondary = mix(0xFFC8C8C8.toInt(), accent2, 0.22f)
        return intArrayOf(accent, accent2, surface, secondary)
    }

    private fun storePalette(ctx: Context, bmp: Bitmap) {
        val p = palette(bmp)
        prefs(ctx).edit()
            .putInt("theme_accent", p[0]).putInt("theme_accent2", p[1])
            .putInt("theme_surface", p[2]).putInt("theme_secondary", p[3])
            .apply()
    }

    /** Home rebuilds on resume when layout_version moves: theme colours included. */
    private fun bumpLayout(ctx: Context) {
        val p = prefs(ctx)
        val v = runCatching { p.getInt("layout_version", 0) }.getOrDefault(0)
        p.edit().putInt("layout_version", v + 1).apply()
        // Icons are baked with the theme filter (Matrix noir-blanc-vert):
        // rebuild them now, silently (this runs off the main thread), so
        // settings previews already show the new colours and leaving
        // Matrix brings the original icon colours straight back.
        runCatching { Apps.reload(notify = false) }
    }

    // ---- applying a theme ----

    /**
     * Pure OLED black: the picture is cleared (no stale bitmap behind home),
     * Now Playing wallpaper is turned off so music cannot repaint the
     * background, and Android's home wallpaper is set to pure black.
     * Blocking; call off the main thread.
     */
    fun applyOled(ctx: Context): Boolean {
        Wallpaper.remove(ctx)
        NowPlayingWall.setEnabled(ctx, false)
        prefs(ctx).edit()
            .putString("theme_mode", MODE_OLED)
            .putString("theme_name", "Noir OLED")
            .remove("theme_accent").remove("theme_accent2")
            .remove("theme_surface").remove("theme_secondary")
            .apply()
        bumpLayout(ctx)
        return ensureCurrentWallpaper(ctx, force = true)
    }

    /**
     * Matrix: falling code rain drawn by the wallpaper layer itself over
     * pure black, green accents everywhere. The saved picture is kept, so
     * switching back to it loses nothing; Now Playing is turned off so
     * music cannot repaint over the rain, and Android's own wallpaper is
     * pure black (the rain lives in Meego Update, not in a system live
     * wallpaper). Blocking; call off the main thread.
     */
    fun applyMatrix(ctx: Context): Boolean {
        NowPlayingWall.setEnabled(ctx, false)
        prefs(ctx).edit()
            .putString("theme_mode", MODE_MATRIX)
            .putString("theme_name", "Matrix")
            .apply()
        bumpLayout(ctx)
        return ensureCurrentWallpaper(ctx, force = true)
    }

    /** A picture already saved as the wallpaper (phone picker / Today). Blocking. */
    fun applyFromSavedWallpaper(ctx: Context, mode: String, name: String): Boolean {
        val bmp = Wallpaper.load(ctx) ?: return false
        storePalette(ctx, bmp)
        prefs(ctx).edit().putString("theme_mode", mode).putString("theme_name", name).apply()
        bumpLayout(ctx)
        return ensureCurrentWallpaper(ctx, force = true)
    }

    /** Download a chosen cover/image, save it as the theme picture. Blocking. */
    fun applyRemote(ctx: Context, result: Result): Boolean {
        val bytes = download(result.imageUrl) ?: result.fallbackUrl?.let { download(it) } ?: return false
        val bmp = decodeBounded(bytes, 1800) ?: return false
        if (!Wallpaper.saveBitmap(ctx, bmp)) return false
        return applyFromSavedWallpaper(ctx, MODE_COVER, result.title)
    }

    private fun decodeBounded(bytes: ByteArray, maxSide: Int): Bitmap? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        var sample = 1
        while (max(o.outWidth, o.outHeight) / (sample * 2) >= maxSide) sample *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()

    /**
     * Make Android's current home wallpaper match the theme, and keep it
     * that way on activation: if something else replaced it (the system
     * wallpaper id changed), it is put back. OLED = pure black; a picture
     * theme = the picture itself when "Phone wallpaper too" is on, else the
     * picture heavily darkened towards the theme surface when "Multitâche
     * noir" is on, so Android Recents echoes the theme without going grey.
     * Blocking; call off the main thread.
     */
    @Synchronized
    fun ensureCurrentWallpaper(ctx: Context, force: Boolean = false): Boolean = runCatching {
        val m = mode(ctx)
        // A pre-theme wallpaper gets its palette the first time home activates.
        if (m != MODE_OLED && m != MODE_MATRIX && stored(ctx, "theme_mode") == null) {
            Wallpaper.load(ctx)?.let { storePalette(ctx, it) }
            prefs(ctx).edit().putString("theme_mode", m)
                .putString("theme_name", name(ctx)).apply()
        }
        val share = Wallpaper.shareWithSystem(ctx)
        val recentsBlack = Wallpaper.recentsBlack(ctx)
        if (m != MODE_OLED && m != MODE_MATRIX && !share && !recentsBlack) return true // user opted out of touching Android's wallpaper
        if ((m == MODE_OLED || m == MODE_MATRIX) && !recentsBlack && !force) return true // explicit opt-out respected

        val signature = listOf(m, Wallpaper.stamp(ctx), accent(ctx), surface(ctx), share, recentsBlack, "fit2")
            .joinToString("|")
        val wm = android.app.WallpaperManager.getInstance(ctx)
        val currentId = runCatching {
            wm.getWallpaperId(android.app.WallpaperManager.FLAG_SYSTEM)
        }.getOrDefault(-1)
        val storedSig = stored(ctx, "theme_system_signature")
        val storedId = runCatching { prefs(ctx).getInt("theme_system_id", -1) }.getOrDefault(-1)
        if (!force && signature == storedSig &&
            ((currentId != -1 && currentId == storedId) ||
                (currentId == -1 && processSignature == signature))) return true

        val bitmap: Bitmap = when {
            m == MODE_OLED || m == MODE_MATRIX -> Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
                .apply { eraseColor(Color.BLACK) }
            // Fitted to the screen, whole picture visible: handed the raw
            // picture, Android would cover-crop it itself.
            share -> Wallpaper.load(ctx)?.let { Wallpaper.fittedBitmap(ctx, it, surface(ctx)) }
                ?: return false
            else -> {
                val src = Wallpaper.load(ctx) ?: return false
                Wallpaper.fittedBitmap(ctx, src, surface(ctx)).also { out ->
                    val c = Canvas(out)
                    // 86% towards the theme surface: near-black, still the picture's hue.
                    c.drawColor(withAlpha(surface(ctx), 0xDB))
                    c.drawColor(0x59000000)
                }
            }
        }
        // Full-bitmap crop hint: Android must show it as composed, whole.
        wm.setBitmap(bitmap, android.graphics.Rect(0, 0, bitmap.width, bitmap.height), true,
            android.app.WallpaperManager.FLAG_SYSTEM)
        val newId = runCatching {
            wm.getWallpaperId(android.app.WallpaperManager.FLAG_SYSTEM)
        }.getOrDefault(-1)
        processSignature = signature
        prefs(ctx).edit()
            .putString("theme_system_signature", signature)
            .putInt("theme_system_id", newId)
            .putBoolean("recents_black_applied", true)
            .apply()
        true
    }.getOrDefault(false)

    /** Home activation check, off the main thread. */
    fun ensureOnActivation(ctx: Context) {
        val app = ctx.applicationContext
        Thread { ensureCurrentWallpaper(app) }.start()
    }

    // ---- cover / image search by name (no account, no key) ----

    private fun enc(s: String) = URLEncoder.encode(s.trim(), "UTF-8")

    private fun httpBytes(url: String, maxBytes: Int = 4_000_000): ByteArray? = runCatching {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 9000; readTimeout = 12000
            setRequestProperty("User-Agent", "MeegoUpdate/1.0 (Android launcher theme search)")
            setRequestProperty("Accept", "application/json,image/*,*/*")
        }
        if (c.responseCode !in 200..299) return null
        c.inputStream.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(32 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > maxBytes) return null
            }
            out.toByteArray()
        }
    }.getOrNull()

    private fun httpJson(url: String): org.json.JSONObject? =
        httpBytes(url)?.let { runCatching { org.json.JSONObject(it.decodeToString()) }.getOrNull() }

    private fun download(url: String): ByteArray? =
        if (url.startsWith("https://") || url.startsWith("http://")) httpBytes(url, 15_000_000) else null

    /** Thumbnail bytes for a search result row. Blocking. */
    fun thumbnail(url: String): Bitmap? = download(url)?.let { decodeBounded(it, 360) }

    private val adultWords = listOf(
        "porn", "nude", "naked", "erotic", "hentai", "xxx", "adult only", "nsfw",
    )

    private fun looksAdult(text: String): Boolean {
        val t = text.lowercase()
        return adultWords.any { t.contains(it) }
    }

    /**
     * Search covers/images by the name the user indicates, in every kind:
     * the chosen kind first, then the others, so "Breaking Bad" searched as
     * Film still finds the series instead of "nothing found". Film, series
     * and music covers from the iTunes catalogue (FR, then US when FR has
     * nothing), series posters from TVmaze, game capsules from Steam, free
     * images from Openverse then Wikimedia Commons. Each result keeps its
     * real kind as its source label. Adult-flagged free images are filtered
     * out. Sources run in parallel and one failing never empties the rest.
     * Blocking; call off the main thread.
     */
    fun search(kind: String, query: String): List<Result> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        // Phone wallpapers are their own search: only tall portrait
        // pictures, so nothing found here needs cropping to fit the screen.
        if (kind == KIND_WALLPAPER) return phoneWallpapers(q)
        val byKind: List<Pair<String, () -> List<Result>>> = listOf(
            KIND_FILM to { itunes(q, "movie", "movie", "Film") },
            KIND_SERIES to { tvmaze(q) + itunes(q, "tvShow", "tvSeason", "Série") },
            KIND_MUSIC to { itunes(q, "music", "album", "Musique") },
            KIND_GAME to { steam(q) },
            KIND_IMAGE to { openverse(q).ifEmpty { wikimedia(q) } },
        )
        val ordered = byKind.sortedBy { if (it.first == kind) 0 else 1 }
        val pool = java.util.concurrent.Executors.newFixedThreadPool(ordered.size)
        try {
            val futures = ordered.map { (k, fn) ->
                k to pool.submit<List<Result>> { runCatching { fn() }.getOrDefault(emptyList()) }
            }
            val out = ArrayList<Result>()
            val seen = HashSet<String>()
            for ((k, future) in futures) {
                val found = runCatching { future.get() }.getOrDefault(emptyList())
                // The chosen kind keeps its full list; the others contribute
                // their best matches without flooding the results.
                val cap = if (k == kind) 14 else 8
                var added = 0
                for (r in found) {
                    if (added >= cap) break
                    val key = r.title.lowercase() + "|" + r.source.lowercase() + "|" + r.imageUrl
                    if (!seen.add(key)) continue
                    out += r
                    added++
                }
            }
            return out
        } finally {
            pool.shutdownNow()
        }
    }

    private fun itunes(q: String, media: String, entity: String, source: String): List<Result> {
        // FR first; a title absent from the French catalogue (or a series
        // searched as a film) is then looked up in the US catalogue.
        val fr = itunesCountry(q, media, entity, source, "FR")
        return fr.ifEmpty { itunesCountry(q, media, entity, source, "US") }
    }

    private fun itunesCountry(q: String, media: String, entity: String, source: String, country: String): List<Result> {
        val url = "https://itunes.apple.com/search?term=${enc(q)}&country=$country&media=$media" +
            "&entity=$entity&limit=14"
        val results = httpJson(url)?.optJSONArray("results") ?: return emptyList()
        val out = ArrayList<Result>()
        for (i in 0 until results.length()) {
            val o = results.optJSONObject(i) ?: continue
            val art = o.optString("artworkUrl100")
            if (art.isBlank()) continue
            // Seasons and albums are named by their collection; a track name
            // there would be one episode or one song.
            val title = if (entity == "movie")
                o.optString("trackName").ifBlank { o.optString("collectionName") }
            else
                o.optString("collectionName").ifBlank { o.optString("trackName") }
            if (title.isBlank()) continue
            val artist = o.optString("artistName")
            val year = o.optString("releaseDate").take(4)
            val genre = o.optString("primaryGenreName")
            val sub = listOf(artist, genre, year).filter { it.isNotBlank() }.distinct().joinToString(" · ")
            val big = art.replace(Regex("""/\d+x\d+bb\."""), "/800x800bb.")
            out += Result(title, sub, big, art, source, fallbackUrl = art)
        }
        return out.distinctBy { it.title.lowercase() + "|" + it.subtitle.lowercase() }
    }

    private fun tvmaze(q: String): List<Result> {
        val bytes = httpBytes("https://api.tvmaze.com/search/shows?q=${enc(q)}") ?: return emptyList()
        val arr = runCatching { org.json.JSONArray(bytes.decodeToString()) }.getOrNull() ?: return emptyList()
        val out = ArrayList<Result>()
        for (i in 0 until arr.length()) {
            val show = arr.optJSONObject(i)?.optJSONObject("show") ?: continue
            val image = show.optJSONObject("image") ?: continue
            val original = image.optString("original")
            val medium = image.optString("medium")
            if (original.isBlank() && medium.isBlank()) continue
            val title = show.optString("name")
            if (title.isBlank()) continue
            val genres = show.optJSONArray("genres")?.let { g ->
                (0 until min(g.length(), 3)).map { g.optString(it) }.filter { it.isNotBlank() }
            }.orEmpty()
            val year = show.optString("premiered").take(4)
            val sub = (genres + listOf(year)).filter { it.isNotBlank() }.joinToString(" · ")
            out += Result(title, sub, original.ifBlank { medium }, medium.ifBlank { original },
                "Série", fallbackUrl = medium.ifBlank { null })
        }
        return out
    }

    private fun steam(q: String): List<Result> {
        val url = "https://store.steampowered.com/api/storesearch/?term=${enc(q)}&l=french&cc=FR"
        val items = httpJson(url)?.optJSONArray("items") ?: return emptyList()
        val out = ArrayList<Result>()
        for (i in 0 until items.length()) {
            val o = items.optJSONObject(i) ?: continue
            val id = o.optInt("id", 0)
            val title = o.optString("name")
            if (id <= 0 || title.isBlank()) continue
            val tiny = o.optString("tiny_image")
            val capsule = "https://cdn.akamai.steamstatic.com/steam/apps/$id/capsule_616x353.jpg"
            val header = "https://cdn.akamai.steamstatic.com/steam/apps/$id/header.jpg"
            out += Result(title, "Jeu Steam", capsule, tiny.ifBlank { header }, "Jeu",
                fallbackUrl = header)
        }
        return out
    }

    /**
     * Wallpapers adapted to a phone screen: free images searched as
     * wallpapers and kept only when really tall portrait (height at
     * least 1.7x the width, near a phone's ratio), with their real
     * dimensions shown, so the picture fills the screen whole instead
     * of being cropped or floating between bands. Best ratio first.
     */
    private fun phoneWallpapers(q: String): List<Result> {
        val queries = listOf("$q phone wallpaper", "$q wallpaper vertical", q)
        val pool = java.util.concurrent.Executors.newFixedThreadPool(queries.size)
        try {
            val futures = queries.map { query ->
                pool.submit<List<Result>> { runCatching { openversePortrait(query) }.getOrDefault(emptyList()) }
            }
            val seen = HashSet<String>()
            val out = ArrayList<Result>()
            for (f in futures) for (r in runCatching { f.get() }.getOrDefault(emptyList())) {
                if (seen.add(r.imageUrl)) out += r
            }
            val found = out.ifEmpty { wikimediaPortrait(q) }
            // Closest to a phone ratio (about 2.17) first, then the largest.
            fun dims(r: Result): Pair<Int, Int> {
                val parts = r.subtitle.substringBefore(" ·").split("×")
                return (parts.getOrNull(0)?.toIntOrNull() ?: 0) to (parts.getOrNull(1)?.toIntOrNull() ?: 0)
            }
            return found.sortedWith(compareBy(
                { val (w, h) = dims(it); if (w > 0) kotlin.math.abs(h.toFloat() / w - 2.17f) else 9f },
                { -dims(it).second },
            )).take(20)
        } finally {
            pool.shutdownNow()
        }
    }

    /** Portrait-only Openverse results, real dimensions in the subtitle. */
    private fun openversePortrait(q: String): List<Result> {
        val url = "https://api.openverse.org/v1/images/?q=${enc(q)}&page_size=40&filter_dead=false"
        val results = httpJson(url)?.optJSONArray("results") ?: return emptyList()
        val out = ArrayList<Result>()
        for (i in 0 until results.length()) {
            val o = results.optJSONObject(i) ?: continue
            if (o.optBoolean("mature", false)) continue
            val w = o.optInt("width", 0); val h = o.optInt("height", 0)
            if (w <= 0 || h < 900 || h.toFloat() / w < 1.7f) continue
            val direct = o.optString("url")
            if (!direct.startsWith("http")) continue
            val title = o.optString("title").ifBlank { q }
            val tags = o.optJSONArray("tags")?.let { t ->
                (0 until t.length()).joinToString(" ") { t.optJSONObject(it)?.optString("name").orEmpty() }
            }.orEmpty()
            if (looksAdult("$title $tags")) continue
            val thumb = o.optString("thumbnail").ifBlank { direct }
            out += Result(title, "%d×%d · portrait smartphone".format(w, h), direct, thumb,
                "Fond smartphone", fallbackUrl = thumb)
        }
        return out
    }

    /** Portrait-only Wikimedia results, when Openverse has nothing tall. */
    private fun wikimediaPortrait(q: String): List<Result> {
        val url = "https://commons.wikimedia.org/w/api.php?action=query&format=json" +
            "&generator=search&gsrnamespace=6&gsrlimit=40&gsrsearch=${enc("filetype:bitmap $q wallpaper")}" +
            "&prop=imageinfo&iiprop=url|size&iiurlwidth=1000"
        val pages = httpJson(url)?.optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
        val out = ArrayList<Result>()
        val keys = pages.keys()
        while (keys.hasNext()) {
            val page = pages.optJSONObject(keys.next()) ?: continue
            val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
            val w = info.optInt("width", 0); val h = info.optInt("height", 0)
            if (w <= 0 || h < 900 || h.toFloat() / w < 1.7f) continue
            val thumb = info.optString("thumburl")
            val direct = info.optString("url")
            if (thumb.isBlank() && direct.isBlank()) continue
            if (direct.endsWith(".svg", ignoreCase = true)) continue
            val title = page.optString("title").removePrefix("File:")
                .substringBeforeLast('.').replace('_', ' ')
            if (title.isBlank() || looksAdult(title)) continue
            out += Result(title, "%d×%d · portrait smartphone".format(w, h),
                thumb.ifBlank { direct }, thumb.ifBlank { direct },
                "Fond smartphone", fallbackUrl = direct.ifBlank { null })
        }
        return out
    }

    private fun openverse(q: String): List<Result> {
        val url = "https://api.openverse.org/v1/images/?q=${enc(q)}&page_size=14&filter_dead=false"
        val results = httpJson(url)?.optJSONArray("results") ?: return emptyList()
        val out = ArrayList<Result>()
        for (i in 0 until results.length()) {
            val o = results.optJSONObject(i) ?: continue
            if (o.optBoolean("mature", false)) continue
            val direct = o.optString("url")
            if (!direct.startsWith("http")) continue
            val title = o.optString("title").ifBlank { q }
            val tags = o.optJSONArray("tags")?.let { t ->
                (0 until t.length()).joinToString(" ") { t.optJSONObject(it)?.optString("name").orEmpty() }
            }.orEmpty()
            if (looksAdult("$title $tags")) continue
            val creator = o.optString("creator")
            val license = o.optString("license").uppercase()
            val sub = listOf(creator, license).filter { it.isNotBlank() }.joinToString(" · ")
            val thumb = o.optString("thumbnail").ifBlank { direct }
            out += Result(title, sub, direct, thumb, "Image libre", fallbackUrl = thumb)
        }
        return out
    }

    private fun wikimedia(q: String): List<Result> {
        val url = "https://commons.wikimedia.org/w/api.php?action=query&format=json" +
            "&generator=search&gsrnamespace=6&gsrlimit=14&gsrsearch=${enc("filetype:bitmap $q")}" +
            "&prop=imageinfo&iiprop=url&iiurlwidth=1000"
        val pages = httpJson(url)?.optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
        val out = ArrayList<Result>()
        val keys = pages.keys()
        while (keys.hasNext()) {
            val page = pages.optJSONObject(keys.next()) ?: continue
            val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
            val thumb = info.optString("thumburl")
            val direct = info.optString("url")
            if (thumb.isBlank() && direct.isBlank()) continue
            if (direct.endsWith(".svg", ignoreCase = true)) continue
            val title = page.optString("title").removePrefix("File:")
                .substringBeforeLast('.').replace('_', ' ')
            if (title.isBlank() || looksAdult(title)) continue
            out += Result(title, "Wikimedia Commons", thumb.ifBlank { direct },
                thumb.ifBlank { direct }, "Image libre", fallbackUrl = direct.ifBlank { null })
        }
        return out
    }
}
