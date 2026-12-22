package com.volla.einklauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

data class KpopPhotoEntry(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val wikiSlug: String? = null,
    val localFile: File? = null
)

data class KpopLoadedPhoto(
    val id: String,
    val label: String,
    val bitmap: Bitmap
)

/**
 * Manages rotating K-Pop idol & group portraits for the K-Pop / Stray Kids theme:
 * - Fetches clean public portraits via Wikipedia/Wikimedia REST API and caches them locally
 * - Also supports custom gallery photos imported by the user
 */
object KpopWallpaperManager {

    private const val USER_AGENT = "VollaEInkLauncher/4.9 (Android; KPopWallpaper)"

    private val STRAY_KIDS_CATALOG = listOf(
        KpopPhotoEntry("skz_group", "Stray Kids", "Groupe", "Stray_Kids"),
        KpopPhotoEntry("skz_bangchan", "Bang Chan", "Stray Kids", "Bang_Chan"),
        KpopPhotoEntry("skz_leeknow", "Lee Know", "Stray Kids", "Lee_Know"),
        KpopPhotoEntry("skz_changbin", "Changbin", "Stray Kids", "Changbin"),
        KpopPhotoEntry("skz_hyunjin", "Hyunjin", "Stray Kids", "Hyunjin"),
        KpopPhotoEntry("skz_han", "Han", "Stray Kids", "Han_(rapper)"),
        KpopPhotoEntry("skz_felix", "Felix", "Stray Kids", "Felix_(musician)"),
        KpopPhotoEntry("skz_seungmin", "Seungmin", "Stray Kids", "Seungmin"),
        KpopPhotoEntry("skz_in", "I.N", "Stray Kids", "I.N")
    )

    private val MIXED_KPOP_EXTRA = listOf(
        KpopPhotoEntry("kpop_bts", "BTS", "K-Pop", "BTS"),
        KpopPhotoEntry("kpop_jk", "Jung Kook", "BTS", "Jungkook"),
        KpopPhotoEntry("kpop_v", "V", "BTS", "V_(singer)"),
        KpopPhotoEntry("kpop_lesserafim", "LE SSERAFIM", "K-Pop", "Le_Sserafim"),
        KpopPhotoEntry("kpop_blackpink", "BLACKPINK", "K-Pop", "Blackpink"),
        KpopPhotoEntry("kpop_lisa", "Lisa", "BLACKPINK", "Lisa_(rapper)"),
        KpopPhotoEntry("kpop_jennie", "Jennie", "BLACKPINK", "Jennie_(singer)"),
        KpopPhotoEntry("kpop_twice", "TWICE", "K-Pop", "Twice"),
        KpopPhotoEntry("kpop_ateez", "ATEEZ", "K-Pop", "Ateez"),
        KpopPhotoEntry("kpop_aespa", "aespa", "K-Pop", "Aespa"),
        KpopPhotoEntry("kpop_txt", "TXT", "K-Pop", "Tomorrow_X_Together"),
        KpopPhotoEntry("kpop_enhypen", "ENHYPEN", "K-Pop", "Enhypen"),
        KpopPhotoEntry("kpop_seventeen", "SEVENTEEN", "K-Pop", "Seventeen_(South_Korean_band)"),
        KpopPhotoEntry("kpop_ive", "IVE", "K-Pop", "Ive_(group)")
    )

    fun cacheDir(context: Context): File = File(context.filesDir, "kpop_cache").apply { if (!exists()) mkdirs() }
    fun customDir(context: Context): File = File(context.filesDir, "kpop_custom").apply { if (!exists()) mkdirs() }

    fun getCustomPhotoCount(context: Context): Int =
        customDir(context).listFiles()?.count { it.isFile && it.name.endsWith(".jpg", true) } ?: 0

    fun clearCustomPhotos(context: Context) {
        customDir(context).listFiles()?.forEach { it.delete() }
    }

    fun importCustomPhoto(context: Context, uri: Uri): Boolean {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            var sample = 1
            while (opts.outWidth / sample > 1080 || opts.outHeight / sample > 1600) sample *= 2
            val decOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decOpts) }
                ?: return false
            val dest = File(customDir(context), "custom_${UUID.randomUUID().toString().take(8)}.jpg")
            FileOutputStream(dest).use { out -> bmp.compress(Bitmap.CompressFormat.JPEG, 88, out) }
            bmp.recycle()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun buildPlaylist(context: Context): List<KpopPhotoEntry> {
        val customFiles = (customDir(context).listFiles() ?: emptyArray())
            .filter { it.isFile && it.name.endsWith(".jpg", true) }
            .sortedBy { it.name }
            .mapIndexed { idx, file ->
                KpopPhotoEntry(
                    id = "custom_${file.name}",
                    displayName = "Ma photo K-Pop #${idx + 1}",
                    subtitle = "Galerie",
                    localFile = file
                )
            }

        return when (PrefsManager.getKpopSourceMode(context)) {
            PrefsManager.KPOP_SRC_CUSTOM_ONLY -> customFiles.ifEmpty { STRAY_KIDS_CATALOG }
            PrefsManager.KPOP_SRC_MIXED -> customFiles + STRAY_KIDS_CATALOG + MIXED_KPOP_EXTRA
            else -> customFiles + STRAY_KIDS_CATALOG
        }
    }

    fun loadPhoto(context: Context, advance: Boolean): KpopLoadedPhoto? {
        val playlist = buildPlaylist(context)
        if (playlist.isEmpty()) return null

        var idx = PrefsManager.getKpopPhotoIndex(context)
        if (idx !in playlist.indices) idx = 0
        if (advance && playlist.size > 1) {
            idx = (idx + 1) % playlist.size
        }

        val maxAttempts = playlist.size.coerceAtMost(8)
        for (attempt in 0 until maxAttempts) {
            val tryIdx = (idx + attempt) % playlist.size
            val entry = playlist[tryIdx]
            val bmp = loadEntryBitmap(context, entry)
            if (bmp != null) {
                PrefsManager.setKpopPhotoIndex(context, tryIdx)
                PrefsManager.setKpopLastChangeMs(context, System.currentTimeMillis())
                val label = if (entry.subtitle.isNotBlank() && entry.subtitle != entry.displayName) {
                    "${entry.displayName} · ${entry.subtitle}"
                } else {
                    entry.displayName
                }
                return KpopLoadedPhoto(entry.id, label, bmp)
            }
        }
        return null
    }

    private fun loadEntryBitmap(context: Context, entry: KpopPhotoEntry): Bitmap? {
        if (entry.localFile != null && entry.localFile.exists()) {
            return decodeSafeFile(entry.localFile)
        }
        val cachedFile = File(cacheDir(context), "${entry.id}.jpg")
        if (cachedFile.exists() && cachedFile.length() > 4096L) {
            decodeSafeFile(cachedFile)?.let { return it }
        }
        val slug = entry.wikiSlug ?: return null
        val imgUrls = fetchWikipediaPortraitUrls(slug)
        for (urlStr in imgUrls) {
            val downloaded = downloadAndScaleBitmap(urlStr)
            if (downloaded != null) {
                try {
                    FileOutputStream(cachedFile).use { out ->
                        downloaded.compress(Bitmap.CompressFormat.JPEG, 86, out)
                    }
                } catch (_: Exception) {}
                return downloaded
            }
        }
        return null
    }

    private fun fetchWikipediaPortraitUrls(slug: String): List<String> {
        val apiUrl = "https://en.wikipedia.org/api/rest_v1/page/summary/$slug"
        val body = httpGetString(apiUrl) ?: return emptyList()
        val urls = mutableListOf<String>()
        try {
            val json = JSONObject(body)
            val thumb = json.optJSONObject("thumbnail")?.optString("source", "") ?: ""
            val orig = json.optJSONObject("originalimage")?.optString("source", "") ?: ""
            if (thumb.isNotBlank()) {
                val upgraded = thumb.replace(Regex("/\\d+px-"), "/800px-")
                if (upgraded != thumb) urls.add(upgraded)
                urls.add(thumb)
            }
            if (orig.isNotBlank() && !orig.endsWith(".svg", true) && !orig.endsWith(".webp", true)) {
                urls.add(orig)
            }
        } catch (_: Exception) {}
        return urls.distinct()
    }

    private fun httpGetString(urlStr: String): String? {
        val conn = try {
            (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                instanceFollowRedirects = true
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
        } catch (_: Exception) {
            return null
        }
        return try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else null
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun downloadAndScaleBitmap(urlStr: String): Bitmap? {
        val conn = try {
            (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 7000
                readTimeout = 8000
                instanceFollowRedirects = true
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
            }
        } catch (_: Exception) {
            return null
        }
        return try {
            if (conn.responseCode !in 200..299) return null
            val bytes = conn.inputStream.use { it.readBytes() }
            if (bytes.size < 2048) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth < 120 || bounds.outHeight < 120) return null
            var sample = 1
            while (bounds.outWidth / sample > 1080 || bounds.outHeight / sample > 1600) sample *= 2
            val dec = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, dec)
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun decodeSafeFile(file: File): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > 1080 || bounds.outHeight / sample > 1600) sample *= 2
            val dec = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.absolutePath, dec)
        } catch (_: Exception) {
            null
        }
    }
}
