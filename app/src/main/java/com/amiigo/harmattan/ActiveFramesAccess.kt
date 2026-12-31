package com.amiigo.harmattan

import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Clean-room Active Frames access, inspired by the principle of a companion
 * service (Ripe / Ripe Powerup) but with no copied code and none of the
 * machinery that locked the phone in v1.0.53-beta:
 *
 * - no accessibility overlay, ever: nothing is drawn over another app;
 * - no bottom strip and no touch interception: Android keeps its gesture;
 * - no screenshot and no window-content reading;
 * - the accessibility service only receives window-state changes. When the
 *   window that comes to the front is Android's own Recents screen, Meego
 *   Update simply brings its own Active Frames panel to the front instead.
 *
 * Safety circuit breaker, because v1.0.53-beta could cover the whole screen:
 * the feature is off by default, duplicate events are ignored, three
 * redirects inside twenty seconds trip it off, and a redirect that Home does
 * not confirm within four seconds also trips it off. Tripping only turns this
 * option off: Android's Recents and every other screen stay usable, and the
 * switch in Settings > Overview is the manual emergency stop.
 */
object ActiveFramesAccess {
    const val EXTRA_OPEN_ACTIVE_FRAMES = "com.amiigo.harmattan.OPEN_ACTIVE_FRAMES"

    private const val PREFS = "home"
    private const val KEY_ENABLED = "active_frames_access_enabled"
    private const val KEY_TRIPPED = "active_frames_access_tripped"
    private const val KEY_LAST_RESULT = "active_frames_access_last_result"
    private const val KEY_LAST_AT = "active_frames_access_last_at"
    private const val KEY_LAST_WINDOW = "active_frames_access_last_window"
    private const val KEY_REDIRECTS = "active_frames_access_redirects"

    private const val DUPLICATE_WINDOW_MS = 1_200L
    private const val LOOP_WINDOW_MS = 20_000L
    private const val LOOP_LIMIT = 3
    private const val CONFIRM_TIMEOUT_MS = 4_000L

    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var pendingToken = 0L
    @Volatile private var lastRedirectElapsed = 0L
    private var configuredRecents: ComponentName? = null
    private var configuredRecentsRead = false
    private var homePackages: Set<String>? = null

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun enabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_ENABLED, false)

    fun tripped(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_TRIPPED, false)

    /** Manual switch / emergency stop. Turning it on always re-arms a tripped breaker. */
    fun setEnabled(ctx: Context, on: Boolean) {
        pendingToken = 0L
        handler.removeCallbacksAndMessages(null)
        prefs(ctx).edit()
            .putBoolean(KEY_ENABLED, on)
            .putBoolean(KEY_TRIPPED, false)
            .remove(KEY_REDIRECTS)
            .putString(KEY_LAST_RESULT, if (on) "activé, en attente du multitâche Android" else "arrêté manuellement")
            .putLong(KEY_LAST_AT, System.currentTimeMillis())
            .commit()
    }

    fun diagnostic(ctx: Context): String {
        val p = prefs(ctx)
        val state = when {
            tripped(ctx) -> "coupe-circuit déclenché, accès arrêté"
            !enabled(ctx) -> "coupé"
            !Sleep.serviceOn(ctx) -> "activé, service d’accessibilité à autoriser"
            else -> "activé, service actif"
        }
        val last = p.getString(KEY_LAST_RESULT, null)
        val at = p.getLong(KEY_LAST_AT, 0L)
        val seen = p.getString(KEY_LAST_WINDOW, null)
        val time = if (at > 0L) SimpleDateFormat("HH:mm:ss", Locale.FRANCE).format(Date(at)) else null
        return buildString {
            append(state)
            if (last != null) append(" · ").append(last)
            if (time != null) append(" à ").append(time)
            if (!seen.isNullOrBlank()) append(" · vu : ").append(seen.take(64))
        }
    }

    /**
     * A foreground window changed. [previousPackage] is the last meaningful
     * foreground package before this one, tracked by the service. Returns
     * true only when this event was Android Recents and a redirect was sent.
     */
    fun onWindowChanged(ctx: Context, pkg: String, cls: String, previousPackage: String?): Boolean {
        if (!enabled(ctx) || tripped(ctx)) return false
        if (pkg.isBlank() || pkg == ctx.packageName) return false
        recordSeen(ctx, pkg, cls)
        if (!isSystemRecents(ctx, pkg, cls, previousPackage)) return false
        if (!screenUsable(ctx)) return false

        val nowElapsed = SystemClock.elapsedRealtime()
        if (nowElapsed - lastRedirectElapsed < DUPLICATE_WINDOW_MS) return true

        val now = System.currentTimeMillis()
        val recent = redirectTimes(ctx).filter { now - it < LOOP_WINDOW_MS }
        if (recent.size >= LOOP_LIMIT) {
            trip(ctx, "boucle détectée, coupe-circuit déclenché")
            return false
        }

        lastRedirectElapsed = nowElapsed
        val token = nowElapsed
        pendingToken = token
        prefs(ctx).edit()
            .putString(KEY_REDIRECTS, (recent + now).joinToString(","))
            .putString(KEY_LAST_RESULT, "multitâche Android reconnu, ouverture Active Frames")
            .putLong(KEY_LAST_AT, now)
            .commit()

        val intent = Intent(ctx, HomeActivity::class.java)
            .putExtra(EXTRA_OPEN_ACTIVE_FRAMES, true)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
        val sent = runCatching { ctx.startActivity(intent); true }.getOrDefault(false)
        if (!sent) {
            pendingToken = 0L
            trip(ctx, "ouverture refusée par Android, coupe-circuit déclenché")
            return false
        }

        handler.postDelayed({
            if (pendingToken == token) {
                pendingToken = 0L
                trip(ctx, "arrivée Active Frames non confirmée, coupe-circuit déclenché")
            }
        }, CONFIRM_TIMEOUT_MS)
        return true
    }

    /** Home reached Active Frames after a redirect: the breaker stays armed. */
    fun confirmArrival(ctx: Context) {
        if (pendingToken == 0L) return
        pendingToken = 0L
        handler.removeCallbacksAndMessages(null)
        prefs(ctx).edit()
            .putString(KEY_LAST_RESULT, "ouvert")
            .putLong(KEY_LAST_AT, System.currentTimeMillis())
            .apply()
    }

    private fun trip(ctx: Context, reason: String) {
        pendingToken = 0L
        handler.removeCallbacksAndMessages(null)
        prefs(ctx).edit()
            .putBoolean(KEY_ENABLED, false)
            .putBoolean(KEY_TRIPPED, true)
            .remove(KEY_REDIRECTS)
            .putString(KEY_LAST_RESULT, reason)
            .putLong(KEY_LAST_AT, System.currentTimeMillis())
            .commit()
    }

    private fun redirectTimes(ctx: Context): List<Long> =
        prefs(ctx).getString(KEY_REDIRECTS, "").orEmpty()
            .split(',')
            .mapNotNull { it.toLongOrNull() }

    private fun recordSeen(ctx: Context, pkg: String, cls: String) {
        val seen = if (cls.isBlank()) pkg else "$pkg/${cls.substringAfterLast('.')}"
        val p = prefs(ctx)
        if (p.getString(KEY_LAST_WINDOW, null) != seen) {
            p.edit().putString(KEY_LAST_WINDOW, seen).apply()
        }
    }

    private fun screenUsable(ctx: Context): Boolean {
        val power = ctx.getSystemService(PowerManager::class.java)
        if (power?.isInteractive != true) return false
        val keyguard = ctx.getSystemService(KeyguardManager::class.java)
        return keyguard?.isKeyguardLocked != true
    }

    private fun isDefaultHome(ctx: Context): Boolean {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return ctx.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName == ctx.packageName
    }

    private fun configuredRecentsComponent(ctx: Context): ComponentName? {
        if (!configuredRecentsRead) {
            configuredRecentsRead = true
            configuredRecents = runCatching {
                val res = ctx.resources
                val id = res.getIdentifier("config_recentsComponentName", "string", "android")
                if (id == 0) null else ComponentName.unflattenFromString(res.getString(id))
            }.getOrNull()
        }
        return configuredRecents
    }

    private fun homePackages(ctx: Context): Set<String> {
        homePackages?.let { return it }
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val found = runCatching {
            ctx.packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
                .mapNotNull { it.activityInfo?.packageName }
                .toSet()
        }.getOrDefault(emptySet())
        homePackages = found
        return found
    }

    /**
     * Whether this window is Android's Recents screen. An explicitly
     * Recents-shaped class always counts. The broad case — the phone's
     * Recents provider (TCL shows Recents from its ordinary launcher
     * activity, with no Recents/Overview in the class name) — only counts
     * while Meego Update is the default home and the previous foreground
     * window was an ordinary app, never Meego itself or Settings. Opening
     * another launcher deliberately from home therefore stays untouched.
     */
    private fun isSystemRecents(ctx: Context, pkg: String, cls: String, previousPackage: String?): Boolean {
        if (pkg == "com.android.settings" ||
            pkg == "com.google.android.permissioncontroller" ||
            pkg == "com.android.permissioncontroller" ||
            pkg == "com.android.packageinstaller" ||
            pkg == "com.google.android.packageinstaller"
        ) return false

        val recentsClass = listOf(
            "Recents", "Recent", "Overview", "Quickstep", "RecentTasks", "TaskView", "Switcher"
        ).any { cls.contains(it, ignoreCase = true) }
        if (pkg == "com.android.systemui") return recentsClass
        if (recentsClass) return true
        if (pkg.contains("recents", ignoreCase = true) ||
            pkg.contains("quickstep", ignoreCase = true)
        ) return true

        if (!isDefaultHome(ctx)) return false
        val previous = previousPackage ?: return false
        if (previous == ctx.packageName || previous == pkg ||
            previous == "com.android.settings" || previous == "com.android.systemui"
        ) return false

        val configured = configuredRecentsComponent(ctx)
        if (configured != null && pkg == configured.packageName) return true

        val stockLaunchers = setOf(
            "com.android.launcher3",
            "com.google.android.apps.nexuslauncher",
            "com.tcl.android.launcher",
            "com.tcl.mie.tlauncher",
            "com.tct.launcher",
            "com.tcl.launcher"
        )
        if (pkg in stockLaunchers) return true
        return pkg in homePackages(ctx)
    }
}
