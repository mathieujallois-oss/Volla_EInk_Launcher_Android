package com.amiigo.harmattan

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.os.Build
import android.os.IBinder
import android.os.Process
import android.provider.Settings
import org.lsposed.hiddenapibypass.HiddenApiBypass
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * "Slide up from the bottom to Active Frames", in the spirit of BlackBerry 10's peek.
 *
 * Android reserves the very bottom edge for its own Home/Recents gesture and gives no public way
 * for a third-party home app to replace the system Recents provider, nor to stop that gesture
 * pilfering a touch that starts on the edge (systemGestureExclusionRects does not cover it).
 * Meego Update therefore does the closest clean equivalent itself: when the user turns this
 * option on, its accessibility service keeps a thin strip, marked by a discreet accent pill,
 * just ABOVE Android's bottom gesture inset in other apps. Sliding up from the pill minimises
 * the window under the finger; releasing past the threshold lands on Meego Update's Overview
 * (Active Frames), sliding back down cancels, and a system cancellation never opens anything.
 * The very edge stays Android's; its Recents, when it appears, is bounced to Active Frames
 * only once the touch has ended.
 *
 * The service reads no window content: it only sees window-state changes (package/class), which is
 * what lets it hide the strip over Meego Update itself, Settings and permission dialogs, and spot
 * the system Recents window.
 */
object ActiveFramesGesture {
    private const val PREFS = "home"
    private const val KEY_ENABLED = "bottom_frames_gesture"
    private const val KEY_LAST_RESULT = "bottom_frames_last_result"
    private const val KEY_LAST_AT = "bottom_frames_last_at"

    fun enabled(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)

    fun setEnabled(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, on).apply()
        SleepService.instance?.refreshBottomGesture()
    }

    /** Whether the accessibility service that carries the bottom strip is switched on. */
    fun serviceOn(ctx: Context): Boolean = Sleep.serviceOn(ctx)

    /** Record what last happened, for the visible diagnostic in Settings → Overview. */
    fun record(ctx: Context, result: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_LAST_RESULT, result)
            .putLong(KEY_LAST_AT, System.currentTimeMillis())
            .apply()
    }

    /** Last front window seen (package/class only), for the diagnostic. */
    fun recordWindow(ctx: Context, pkg: String, cls: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("bottom_frames_last_window", pkg + "/" + cls.substringAfterLast('.'))
            .apply()
    }

    /** Where the pill sits above the bottom edge, for the diagnostic. */
    fun recordStripOffset(ctx: Context, dpAboveEdge: Int) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("bottom_frames_strip_dp", dpAboveEdge).apply()
    }

    /** Short diagnostic line, kept under the settings row's subtitle limit. */
    fun diagnostic(ctx: Context, french: Boolean): String {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val at = prefs.getLong(KEY_LAST_AT, 0L)
        val time = if (at > 0L) SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(at)) else null
        val last = when (prefs.getString(KEY_LAST_RESULT, null)) {
            "opened" -> if (french) "ouvert" else "opened"
            "redirected" -> if (french) "redirigé" else "redirected"
            "cancelled" -> if (french) "annulé" else "cancelled"
            "touched" -> if (french) "bande touchée" else "strip touched"
            "service_shizuku" -> if (french) "service activé" else "service on"
            "failed" -> if (french) "échec" else "failed"
            else -> null
        }
        val state = when {
            !enabled(ctx) -> if (french) "Geste coupé" else "Gesture off"
            serviceOn(ctx) -> if (french) "Service actif" else "Service active"
            else -> if (french) "Service à activer" else "Service to enable"
        }
        val stripDp = prefs.getInt("bottom_frames_strip_dp", 0)
        val pill = if (stripDp > 0 && enabled(ctx) && serviceOn(ctx)) {
            if (french) " · barre à $stripDp dp du bas" else " · pill $stripDp dp above edge"
        } else ""
        val seen = prefs.getString("bottom_frames_last_window", null)
            ?.takeIf { enabled(ctx) && serviceOn(ctx) }
            ?.let { " · vu: " + it.take(42) } ?: ""
        return when {
            time != null && last != null -> "$state · $time · $last$pill$seen"
            enabled(ctx) && serviceOn(ctx) -> state + if (french) " · aucun geste" else " · no gesture yet"
            else -> state
        }
    }

    private var lastOpenAt = 0L

    /**
     * Stamp of the last bottom-gesture activity (strip touched, Recents
     * recognised, frames opened). Home uses it to tell a swipe-up release
     * (which Android also reports as a Home intent) from a real Home press:
     * the former must stay on Active Frames, not jump to Applications.
     */
    fun markActivity(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong("bottom_frames_activity_at", System.currentTimeMillis()).apply()
    }

    fun lastActivityAt(ctx: Context): Long =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong("bottom_frames_activity_at", 0L)

    /**
     * Open Meego Update on Overview (Active Frames), from wherever the finger was.
     * [velocityDpPerSec] is the finger's upward speed at release (0 when Android's Recents
     * was bounced instead): Home matches its settling animation to how the gesture was made,
     * so a flick lands fast and a slow deliberate slide settles gently.
     */
    fun openFrames(ctx: Context, result: String = "opened", velocityDpPerSec: Float = 0f): Boolean {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastOpenAt < 350L) return true // strip + Recents bounce racing: one opening only
        lastOpenAt = now
        return runCatching {
        val intent = Intent(ctx, HomeActivity::class.java)
            .putExtra(HomeActivity.EXTRA_SHOW_FRAMES, true)
            .putExtra(HomeActivity.EXTRA_FRAMES_VELOCITY, velocityDpPerSec)
            .putExtra(HomeActivity.EXTRA_FRAMES_SOURCE, result)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        // No system window transition, ever: the veil is the one and only
        // animation. A system slide/fade on top of it (window background is
        // black) is what flashed whole black screens in the 31 Dec video.
        intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
        ctx.startActivity(intent)
        record(ctx, result)
        true
        }.onFailure { record(ctx, "failed") }.getOrDefault(false)
    }

    /**
     * Turn Meego Update's own accessibility service on through Shizuku, after the user has
     * explicitly switched the gesture on in Settings. Shizuku's shell identity grants
     * WRITE_SECURE_SETTINGS to Meego Update (declared in the manifest), then Meego Update appends
     * only its own component to enabled_accessibility_services, leaving every other service as it
     * was. Returns false when Shizuku is absent/not allowed or Android refuses; the caller then
     * walks the user through Accessibility settings instead. Nothing here runs on its own.
     */
    fun enableServiceViaShizuku(ctx: Context): Boolean {
        if (serviceOn(ctx)) return true
        if (!SystemRecents.granted()) return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= 28) HiddenApiBypass.addHiddenApiExemptions("")
            if (ctx.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) != PackageManager.PERMISSION_GRANTED) {
                grantSecureSettings(ctx)
            }
            if (ctx.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) != PackageManager.PERMISSION_GRANTED) {
                return@runCatching false
            }
            val me = ComponentName(ctx, SleepService::class.java).flattenToString()
            val current = Settings.Secure.getString(
                ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            val parts = current.split(':').filter { it.isNotBlank() }
            if (parts.none { it.equals(me, ignoreCase = true) }) {
                Settings.Secure.putString(
                    ctx.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                    (parts + me).joinToString(":")
                )
            }
            Settings.Secure.putInt(ctx.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            record(ctx, "service_shizuku")
            true
        }.getOrDefault(false)
    }

    /** pm grant … WRITE_SECURE_SETTINGS, as the shell user, through Shizuku's binder wrapper. */
    private fun grantSecureSettings(ctx: Context) {
        val userId = Process.myUserHandle().hashCode()
        val perm = Manifest.permission.WRITE_SECURE_SETTINGS
        // Android 15+: IPermissionManager.grantRuntimePermission(pkg, perm, "default:0", userId).
        invokeGrant(
            service = "permission",
            stubClass = "android.permission.IPermissionManager\$Stub",
            types = arrayOf(String::class.java, String::class.java, String::class.java, Int::class.javaPrimitiveType!!),
            args = arrayOf(ctx.packageName, perm, "default:0", userId)
        )
        if (ctx.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED) return
        // Older Android: IPermissionManager / IPackageManager with (pkg, perm, userId).
        invokeGrant(
            service = "permission",
            stubClass = "android.permission.IPermissionManager\$Stub",
            types = arrayOf(String::class.java, String::class.java, Int::class.javaPrimitiveType!!),
            args = arrayOf(ctx.packageName, perm, userId)
        )
        if (ctx.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED) return
        invokeGrant(
            service = "package",
            stubClass = "android.content.pm.IPackageManager\$Stub",
            types = arrayOf(String::class.java, String::class.java, Int::class.javaPrimitiveType!!),
            args = arrayOf(ctx.packageName, perm, userId)
        )
    }

    private fun invokeGrant(service: String, stubClass: String, types: Array<Class<*>>, args: Array<Any>) {
        runCatching {
            val binder: IBinder = ShizukuBinderWrapper(SystemServiceHelper.getSystemService(service))
            val stub = Class.forName(stubClass)
            val manager = stub.getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
            val method = manager.javaClass.getMethod("grantRuntimePermission", *types)
            method.invoke(manager, *args)
        }
    }

    private var recentsComponent: ComponentName? = null
    private var recentsComponentRead = false

    /** The phone's configured system Recents component (config_recentsComponentName), if readable. */
    fun systemRecentsComponent(): ComponentName? {
        if (!recentsComponentRead) {
            recentsComponentRead = true
            recentsComponent = runCatching {
                val res = Resources.getSystem()
                val id = res.getIdentifier("config_recentsComponentName", "string", "android")
                if (id == 0) null else ComponentName.unflattenFromString(res.getString(id))
            }.getOrNull()
        }
        return recentsComponent
    }

    /** Whether Meego Update is the phone's current Home app. */
    fun isDefaultHome(ctx: Context): Boolean = runCatching {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        ctx.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName == ctx.packageName
    }.getOrDefault(false)

    /**
     * Whether a window event is Android's own Recents screen.
     *
     * The class name alone is not enough: on TCL phones the stock launcher
     * (com.tcl.android.launcher, a Launcher3 fork) can show Recents from its ordinary
     * Launcher activity, with no "Recents" or "Overview" anywhere in the class name —
     * which is exactly how the grey Android multitasking stayed on screen in the
     * 31 December video. While Meego Update is the default Home, that stock launcher
     * has no legitimate reason to come to the front except to show Recents, so any
     * window of the configured Recents provider (or of a known stock launcher) counts.
     * When Meego Update is not Home, only an explicitly Recents-shaped class counts,
     * so the other launcher's home screen is never hijacked. SystemUI likewise only
     * counts with a Recents-shaped class, so the notification shade is left alone.
     */
    fun isSystemRecents(ctx: Context, pkg: String, cls: String): Boolean {
        if (pkg == ctx.packageName) return false
        val recentsClass = listOf(
            "Recents", "Recent", "Overview", "Quickstep", "RecentTasks",
            "Multitask", "TaskSwitcher", "TaskView", "Switcher"
        ).any { cls.contains(it, ignoreCase = true) }
        val configured = systemRecentsComponent()
        if (configured != null && pkg == configured.packageName) {
            if (cls == configured.className || recentsClass) return true
            return isDefaultHome(ctx)
        }
        if (pkg == "com.android.systemui") return recentsClass
        val stockLauncher = pkg in setOf(
            "com.android.launcher3",
            "com.google.android.apps.nexuslauncher",
            "com.tcl.android.launcher",
            "com.tcl.launcher",
            "com.tcl.mie.tlauncher",
            "com.tct.launcher"
        )
        if (stockLauncher) return recentsClass || isDefaultHome(ctx)
        if (pkg.contains("recents", ignoreCase = true) ||
            pkg.contains("quickstep", ignoreCase = true)) return true
        // Any other launcher coming to the front while Meego Update is
        // Home is showing Recents (31 Dec video: TCL grey Recents stayed
        // for seconds, unrecognised, while cards were swiped). Its own
        // home screen is never hijacked when it is the default Home,
        // because then isDefaultHome is false for Meego Update.
        if (pkg.contains("launcher", ignoreCase = true)) {
            return recentsClass || isDefaultHome(ctx)
        }
        return false
    }

    /** Packages over which the bottom strip must never sit: Meego Update, Settings, permission UI. */
    fun stripHiddenFor(ctx: Context, pkg: String): Boolean =
        pkg == ctx.packageName ||
            pkg == "com.android.settings" ||
            pkg == "com.android.permissioncontroller" ||
            pkg == "com.google.android.permissioncontroller" ||
            pkg == "com.android.packageinstaller" ||
            pkg == "com.google.android.packageinstaller" ||
            pkg == "com.android.systemui"
}
