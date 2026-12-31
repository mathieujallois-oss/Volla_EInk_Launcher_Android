package com.amiigo.harmattan

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.ProgressBar
import android.widget.Toast
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * About > "Check for updates", working end to end from the phone.
 *
 * Why it never worked before v1.0.55-beta: it only looked at GitHub
 * Releases/tags and opened the browser, but the CI workflow only uploaded an
 * Actions artifact — the repository had zero releases and zero tags, so the
 * check could never find anything (and artifacts need a logged-in browser).
 *
 * Now the workflow also publishes each APK as a GitHub Release asset. This
 * checker lists the releases of the public repository, picks the newest one
 * carrying an .apk asset, and when it is newer than the installed version,
 * downloads it, verifies it really is this package with a higher
 * versionCode, and hands it to Android's PackageInstaller. Android still
 * asks the user to confirm the install, and the first time it asks to allow
 * Meego Update to install apps (unknown-app-sources permission).
 */
object UpdateChecker {
    private const val REPO = "mathieujallois-oss/Meego_Update"
    private const val ACTION_STATUS = "org.einklauncher.home.UPDATE_STATUS"

    private val french get() = Locale.getDefault().language == "fr"
    private fun t(en: String, fr: String) = if (french) fr else en

    private fun toast(ctx: Context, en: String, fr: String, long: Boolean = false) =
        Toast.makeText(ctx, t(en, fr), if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()

    private fun dialog(ctx: Context) =
        AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)

    /** Version numbers of "v1.0.55-beta" / "1.0.54-beta", for comparison. */
    private fun nums(s: String) =
        Regex("\\d+").findAll(s.substringBefore('-')).map { it.value.toInt() }.toList()

    private fun compare(a: String, b: String): Int {
        val x = nums(a); val y = nums(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val p = x.getOrElse(i) { 0 }; val q = y.getOrElse(i) { 0 }
            if (p != q) return p - q
        }
        return 0
    }

    fun check(activity: Activity) {
        val current = runCatching {
            activity.packageManager.getPackageInfo(activity.packageName, 0).versionName
        }.getOrNull() ?: "0"
        toast(activity, "Checking for updates…", "Recherche de mise à jour…")
        Thread {
            // Newest release (by version numbers) that carries an .apk asset.
            var found: Pair<String, String>? = null // tag to download URL
            var reachable = false
            var anyRelease = false
            runCatching {
                val conn = URL("https://api.github.com/repos/$REPO/releases?per_page=20")
                    .openConnection() as HttpURLConnection
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                conn.setRequestProperty("User-Agent", "MeegoUpdate")
                conn.connectTimeout = 10000; conn.readTimeout = 10000
                if (conn.responseCode == 200) {
                    reachable = true
                    val releases = org.json.JSONArray(
                        conn.inputStream.use { it.readBytes().decodeToString() })
                    anyRelease = releases.length() > 0
                    for (i in 0 until releases.length()) {
                        val rel = releases.getJSONObject(i)
                        if (rel.optBoolean("draft")) continue
                        val tag = rel.optString("tag_name")
                        if (tag.isEmpty()) continue
                        val assets = rel.optJSONArray("assets") ?: continue
                        var apkUrl = ""
                        for (j in 0 until assets.length()) {
                            val a = assets.getJSONObject(j)
                            if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                                apkUrl = a.optString("browser_download_url"); break
                            }
                        }
                        if (apkUrl.isEmpty()) continue
                        val best = found
                        if (best == null || compare(tag, best.first) > 0) found = tag to apkUrl
                    }
                }
            }
            activity.runOnUiThread {
                if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                val f = found
                when {
                    !reachable -> toast(activity,
                        "Couldn't reach GitHub — check the connection and retry",
                        "GitHub injoignable — vérifie la connexion et réessaie", long = true)
                    f == null -> toast(activity,
                        if (anyRelease) "No APK published yet in the releases"
                        else "No release published yet — push a build first, it now publishes one",
                        if (anyRelease) "Aucun APK publié dans les releases pour l'instant"
                        else "Aucune release publiée — pousse d'abord un build, il en publie une maintenant",
                        long = true)
                    compare(f.first, current) <= 0 -> toast(activity,
                        "Meego Update is up to date ($current)",
                        "Meego Update est à jour ($current)")
                    else -> dialog(activity)
                        .setTitle(t("Update available", "Mise à jour disponible"))
                        .setMessage(t(
                            "Version ${f.first.removePrefix("v")} is available. You have $current. Download and install it now? Your settings are kept.",
                            "La version ${f.first.removePrefix("v")} est disponible. Tu as la $current. La télécharger et l'installer maintenant ? Tes réglages sont conservés."))
                        .setNegativeButton(t("Later", "Plus tard"), null)
                        .setPositiveButton(t("Install", "Installer")) { _, _ ->
                            install(activity, f.first, f.second)
                        }
                        .show()
                }
            }
        }.start()
    }

    private fun install(activity: Activity, tag: String, apkUrl: String) {
        // Android requires a one-time "allow installing apps" grant per app.
        if (!activity.packageManager.canRequestPackageInstalls()) {
            dialog(activity)
                .setTitle(t("Allow installs first", "Autorise d'abord l'installation"))
                .setMessage(t(
                    "Android asks once: allow Meego Update to install apps, then tap \"Check for updates\" again.",
                    "Android le demande une seule fois : autorise Meego Update à installer des applications, puis touche à nouveau « Check for updates »."))
                .setNegativeButton(t("Cancel", "Annuler"), null)
                .setPositiveButton(t("Open settings", "Ouvrir les réglages")) { _, _ ->
                    runCatching {
                        activity.startActivity(Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${activity.packageName}")))
                    }
                }
                .show()
            return
        }
        val bar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; isIndeterminate = false
        }
        val progress = dialog(activity)
            .setTitle(t("Downloading ${tag.removePrefix("v")}…",
                        "Téléchargement de la ${tag.removePrefix("v")}…"))
            .setView(bar)
            .setCancelable(false)
            .show()
        Thread {
            val file = File(activity.cacheDir, "meego-update.apk")
            val ok = runCatching {
                val conn = URL(apkUrl).openConnection() as HttpURLConnection
                conn.setRequestProperty("User-Agent", "MeegoUpdate")
                conn.connectTimeout = 15000; conn.readTimeout = 30000
                conn.instanceFollowRedirects = true
                if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
                val total = conn.contentLengthLong
                conn.inputStream.use { input ->
                    file.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n); done += n
                            if (total > 0) {
                                val pct = (done * 100 / total).toInt()
                                activity.runOnUiThread { bar.progress = pct }
                            }
                        }
                    }
                }
                // Only ever install our own package, strictly newer.
                val pm = activity.packageManager
                val archive = pm.getPackageArchiveInfo(file.absolutePath, 0)
                    ?: error("unreadable APK")
                val installed = pm.getPackageInfo(activity.packageName, 0)
                val archiveCode = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode
                    else @Suppress("DEPRECATION") archive.versionCode.toLong()
                val installedCode = if (Build.VERSION.SDK_INT >= 28) installed.longVersionCode
                    else @Suppress("DEPRECATION") installed.versionCode.toLong()
                if (archive.packageName != activity.packageName) error("wrong package")
                if (archiveCode <= installedCode) error("not newer")
                true
            }.getOrDefault(false)
            activity.runOnUiThread {
                runCatching { progress.dismiss() }
                if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                if (!ok) {
                    toast(activity,
                        "Download failed or APK refused — nothing was installed",
                        "Téléchargement échoué ou APK refusé — rien n'a été installé", long = true)
                    return@runOnUiThread
                }
                if (!commitInstall(activity, file)) toast(activity,
                    "Android refused to start the install",
                    "Android a refusé de lancer l'installation", long = true)
            }
        }.start()
    }

    /** Hand the verified APK to PackageInstaller; Android shows the confirm sheet. */
    private fun commitInstall(ctx: Context, apk: File): Boolean = runCatching {
        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(
            PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(ctx.packageName)
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("meego-update.apk", 0, apk.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }
            val intent = Intent(ctx, UpdateInstallReceiver::class.java).setAction(ACTION_STATUS)
            val pending = PendingIntent.getBroadcast(
                ctx, sessionId, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            session.commit(pending.intentSender)
        }
        true
    }.getOrDefault(false)
}

/** PackageInstaller result: show Android's confirm sheet, then report. */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val french = Locale.getDefault().language == "fr"
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirm) }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> Toast.makeText(context,
                if (french) "Meego Update mis à jour" else "Meego Update updated",
                Toast.LENGTH_LONG).show()
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: ""
                Toast.makeText(context,
                    (if (french) "Installation refusée" else "Install refused") +
                        if (msg.isNotEmpty()) " : $msg" else "",
                    Toast.LENGTH_LONG).show()
            }
        }
    }
}
