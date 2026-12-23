package org.einklauncher.home

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import java.util.concurrent.Executors

/**
 * Captures periodic local thumbnails of the active foreground app (Android 11+ / API 30+)
 * using AccessibilityService.takeScreenshot() — no root or Shizuku required.
 */
class ActiveFrameService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private val captureExecutor = Executors.newSingleThreadExecutor()

    @Volatile private var currentPkg: String? = null
    @Volatile private var captureInFlight = false
    @Volatile private var lastCaptureMs = 0L
    private var imePackages: Set<String> = emptySet()
    private var imeListLoadedAt = 0L

    private val periodicCapture = object : Runnable {
        override fun run() {
            val pkg = currentPkg ?: return
            if (shouldCapturePackage(pkg)) {
                requestCapture(pkg)
            }
            handler.postDelayed(this, REFRESH_INTERVAL_MS)
        }
    }

    companion object {
        @Volatile var connected = false
        @Volatile var captures = 0
        @Volatile var lastError = 0
        // Horodatage de la demande d'ouverture des fenêtres E-Ink, posée
        // quand le multitâche système est intercepté (swipe haut maintenu).
        @Volatile var pendingOpenFramesAt = 0L
        private const val FIRST_CAPTURE_DELAY_MS = 650L
        private const val REFRESH_INTERVAL_MS = 2900L
        private const val MIN_GAP_MS = 1200L

        private val IGNORED_PACKAGES = setOf(
            "android",
            "com.android.systemui",
            "com.google.android.permissioncontroller",
            "com.android.permissioncontroller",
            "com.google.android.packageinstaller",
            "com.android.packageinstaller"
        )
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        connected = true
        refreshImeList()
        // Service activé alors qu'une application est déjà au premier plan :
        // ne pas attendre le prochain changement de fenêtre pour capturer.
        handler.postDelayed({
            val pkg = try {
                rootInActiveWindow?.packageName?.toString()?.trim().orEmpty()
            } catch (_: Exception) { "" }
            if (pkg.isNotEmpty()) onForegroundPackage(pkg)
        }, FIRST_CAPTURE_DELAY_MS)
    }

    private fun onForegroundPackage(pkg: String) {
        if (pkg == packageName) {
            currentPkg = null
            handler.removeCallbacks(periodicCapture)
            return
        }
        if (!shouldCapturePackage(pkg)) return
        val changed = pkg != currentPkg
        currentPkg = pkg
        if (changed) {
            handler.removeCallbacks(periodicCapture)
            handler.postDelayed(periodicCapture, FIRST_CAPTURE_DELAY_MS)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg: String
        val className: String
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                pkg = event.packageName?.toString()?.trim().orEmpty()
                className = event.className?.toString()?.trim().orEmpty()
            }
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> {
                val root = try { rootInActiveWindow } catch (_: Exception) { null }
                pkg = root?.packageName?.toString()?.trim().orEmpty()
                className = root?.className?.toString()?.trim().orEmpty()
            }
            else -> return
        }
        if (pkg.isEmpty()) return
        if (isSystemRecents(pkg, className)) {
            redirectRecentsToFrames()
            return
        }
        onForegroundPackage(pkg)
    }

    /**
     * Le multitâche d'origine (cartes horizontales) vit dans le lanceur
     * système / SystemUI, avec une activité dont le nom contient « Recents »
     * (ex. com.android.quickstep.RecentsActivity sur AOSP / Volla OS).
     */
    private fun isSystemRecents(pkg: String, className: String): Boolean {
        if (pkg == packageName) return false
        if (!className.contains("recents", ignoreCase = true)) return false
        val p = pkg.lowercase()
        return p.contains("launcher") || p.contains("systemui") ||
            p.contains("quickstep") || p.contains("volla") || p == "android"
    }

    @Volatile private var lastRedirectMs = 0L

    private fun redirectRecentsToFrames() {
        if (!PrefsManager.isRecentsRedirectEnabled(this)) return
        val now = System.currentTimeMillis()
        if (now - lastRedirectMs < 1500L) return
        lastRedirectMs = now
        currentPkg = null
        handler.removeCallbacks(periodicCapture)
        // Retour accueil : MainActivity verra le drapeau et ouvrira
        // directement la page des fenêtres ouvertes (cartes verticales).
        pendingOpenFramesAt = now
        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    private fun shouldCapturePackage(pkg: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        if (pkg == packageName || pkg in IGNORED_PACKAGES) return false
        if (System.currentTimeMillis() - imeListLoadedAt > 60_000L) refreshImeList()
        if (pkg in imePackages) return false
        if (pkg.contains("launcher", ignoreCase = true) && pkg == packageName) return false

        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm != null && !pm.isInteractive) return false
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km != null && km.isKeyguardLocked) return false
        return true
    }

    private fun refreshImeList() {
        imeListLoadedAt = System.currentTimeMillis()
        imePackages = try {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.enabledInputMethodList?.mapNotNull { it.packageName }?.toSet() ?: emptySet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun requestCapture(targetPkg: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        if (captureInFlight) return
        val now = System.currentTimeMillis()
        if (now - lastCaptureMs < MIN_GAP_MS) return

        captureInFlight = true
        lastCaptureMs = now
        // Si le callback ne revient jamais (bug OEM), ne pas rester bloqué.
        handler.postDelayed({ captureInFlight = false }, 4000L)
        try {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                captureExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        var hwBitmap: Bitmap? = null
                        var softBitmap: Bitmap? = null
                        val hwBuf = screenshot.hardwareBuffer
                        try {
                            val cs = screenshot.colorSpace ?: ColorSpace.get(ColorSpace.Named.SRGB)
                            hwBitmap = Bitmap.wrapHardwareBuffer(hwBuf, cs)
                            if (hwBitmap != null) {
                                softBitmap = hwBitmap.copy(Bitmap.Config.ARGB_8888, false)
                            }
                            if (softBitmap != null) {
                                // Sauvegarder même si l'utilisateur vient de revenir
                                // à l'accueil : c'est justement le dernier aperçu utile.
                                ActiveFrameStore.saveBitmap(applicationContext, targetPkg, softBitmap)
                                captures++
                                lastError = 0
                            } else {
                                lastError = -2
                            }
                        } catch (_: Exception) {
                            lastError = -2
                        } finally {
                            try { hwBuf.close() } catch (_: Exception) {}
                            try { softBitmap?.recycle() } catch (_: Exception) {}
                            try { hwBitmap?.recycle() } catch (_: Exception) {}
                            captureInFlight = false
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        lastError = errorCode
                        captureInFlight = false
                    }
                }
            )
        } catch (_: Exception) {
            lastError = -3
            captureInFlight = false
        }
    }

    override fun onInterrupt() {
        handler.removeCallbacks(periodicCapture)
    }

    override fun onDestroy() {
        connected = false
        currentPkg = null
        handler.removeCallbacksAndMessages(null)
        try { captureExecutor.shutdownNow() } catch (_: Exception) {}
        super.onDestroy()
    }
}
