package org.einklauncher.home

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.LruCache
import java.io.File
import java.io.FileOutputStream

/**
 * Local in-memory + disk thumbnail cache for Active Frames live app previews.
 * All captures remain strictly on-device in filesDir/active_frames/.
 */
object ActiveFrameStore {

    private const val DIR_NAME = "active_frames"
    private const val TARGET_WIDTH = 420
    private const val MAX_HEIGHT = 760
    private const val JPEG_QUALITY = 78

    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var updateListener: ((String) -> Unit)? = null

    private val memCache = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private fun frameDir(ctx: Context): File = File(ctx.filesDir, DIR_NAME).apply {
        if (!exists()) mkdirs()
    }

    private fun fileFor(ctx: Context, pkg: String): File {
        val safe = pkg.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(frameDir(ctx), "$safe.jpg")
    }

    fun setUpdateListener(listener: ((String) -> Unit)?) {
        updateListener = listener
    }

    fun isServiceEnabled(ctx: Context): Boolean {
        // Si le service est connecté, il est forcément activé, même si le
        // format de la liste système varie selon l'OS (Volla, etc.).
        if (ActiveFrameService.connected) return true
        return try {
            val enabled = Settings.Secure.getString(
                ctx.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val target = ComponentName(ctx, ActiveFrameService::class.java)
            enabled.split(':').any { entry ->
                val cn = ComponentName.unflattenFromString(entry.trim())
                cn != null && cn.packageName == target.packageName && cn.className == target.className
            }
        } catch (_: Exception) {
            false
        }
    }

    fun hasAnyCapture(ctx: Context): Boolean =
        frameDir(ctx).listFiles()?.any { it.isFile && it.length() > 0L && it.extension == "jpg" } == true

    fun openAccessibilitySettings(ctx: Context) {
        try {
            ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } catch (_: Exception) {
            try { ctx.startActivity(Intent(Settings.ACTION_SETTINGS)) } catch (_: Exception) {}
        }
    }

    fun saveBitmap(ctx: Context, pkg: String, source: Bitmap) {
        if (pkg.isBlank() || source.isRecycled || source.width <= 0 || source.height <= 0) return
        val scaled = try {
            scaleTopAligned(source, TARGET_WIDTH, MAX_HEIGHT)
        } catch (_: Exception) {
            return
        }
        memCache.put(pkg, scaled)
        val outFile = fileFor(ctx, pkg)
        val tmpFile = File(outFile.parentFile, "${outFile.name}.tmp")
        try {
            FileOutputStream(tmpFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
                fos.flush()
            }
            if (outFile.exists()) outFile.delete()
            tmpFile.renameTo(outFile)
        } catch (_: Exception) {
            try { tmpFile.delete() } catch (_: Exception) {}
        }
        val cb = updateListener
        if (cb != null) {
            mainHandler.post { try { cb(pkg) } catch (_: Exception) {} }
        }
    }

    fun getBitmap(ctx: Context, pkg: String): Bitmap? {
        if (pkg.isBlank()) return null
        val cached = memCache.get(pkg)
        if (cached != null && !cached.isRecycled) return cached
        val f = fileFor(ctx, pkg)
        if (!f.exists() || f.length() == 0L) return null
        return try {
            val bmp = BitmapFactory.decodeFile(f.absolutePath)
            if (bmp != null) memCache.put(pkg, bmp)
            bmp
        } catch (_: Exception) {
            null
        }
    }

    fun lastCapturedAt(ctx: Context, pkg: String): Long {
        val f = fileFor(ctx, pkg)
        return if (f.exists()) f.lastModified() else 0L
    }

    fun remove(ctx: Context, pkg: String) {
        memCache.remove(pkg)
        try { fileFor(ctx, pkg).delete() } catch (_: Exception) {}
    }

    fun clearAll(ctx: Context) {
        memCache.evictAll()
        try { frameDir(ctx).listFiles()?.forEach { it.delete() } } catch (_: Exception) {}
    }

    private fun scaleTopAligned(src: Bitmap, targetW: Int, maxH: Int): Bitmap {
        val scale = targetW.toFloat() / src.width.toFloat()
        val fullScaledH = (src.height * scale).toInt().coerceAtLeast(1)
        val outH = fullScaledH.coerceAtMost(maxH)
        val out = Bitmap.createBitmap(targetW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val matrix = Matrix().apply { setScale(scale, scale) }
        canvas.drawBitmap(src, matrix, null)
        return out
    }
}
