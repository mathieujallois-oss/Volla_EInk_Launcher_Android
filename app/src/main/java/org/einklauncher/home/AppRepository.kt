package org.einklauncher.home

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserManager

object AppRepository {

    fun loadAllApps(ctx: Context): List<AppItem> {
        val iconPackPkg = PrefsManager.getIconPackPackage(ctx)
        IconPackManager.loadPack(ctx, iconPackPkg)

        val launcherApps = ctx.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        val userManager = ctx.getSystemService(Context.USER_SERVICE) as UserManager
        val myUser = Process.myUserHandle()
        val result = mutableListOf<AppItem>()

        for (profile in userManager.userProfiles) {
            val isWork = profile != myUser
            val serial = userManager.getSerialNumberForUser(profile)
            val activities = try {
                launcherApps.getActivityList(null, profile)
            } catch (_: Exception) {
                emptyList()
            }
            for (info in activities) {
                val pkg = info.applicationInfo.packageName
                if (pkg == ctx.packageName) continue
                val label = PrefsManager.getAppCustomName(ctx, pkg) ?: info.label?.toString()?.trim().takeUnless { it.isNullOrBlank() } ?: pkg
                val baseIcon = try {
                    info.getBadgedIcon(0)
                } catch (_: Exception) {
                    null
                }
                val finalIcon = if (iconPackPkg.isNotBlank()) {
                    IconPackManager.getIconForComponent(info.componentName, baseIcon)
                } else {
                    baseIcon
                }
                result.add(
                    AppItem(
                        label = label,
                        packageName = pkg,
                        componentName = info.componentName,
                        userHandle = profile,
                        userSerial = serial,
                        isWorkProfile = isWork,
                        icon = IconMasks.apply(ctx, finalIcon)
                    )
                )
            }
        }
        return result.sortedBy { AlphabetHelper.normalizeForSearch(it.label) }
    }

    fun launchApp(ctx: Context, app: AppItem): Boolean {
        return try {
            val launcherApps = ctx.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
            launcherApps.startMainActivity(app.componentName, app.userHandle, null, null)
            PrefsManager.recordAppOpened(ctx, app.uniqueKey())
            true
        } catch (_: Exception) {
            try {
                val intent = ctx.packageManager.getLaunchIntentForPackage(app.packageName)
                if (intent != null) {
                    ctx.startActivity(intent)
                    PrefsManager.recordAppOpened(ctx, app.uniqueKey())
                    true
                } else false
            } catch (_: Exception) {
                false
            }
        }
    }

    fun hasUsageStatsPermission(ctx: Context): Boolean {
        return try {
            val appOps = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val mode = appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                ctx.packageName
            )
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) {
            false
        }
    }

    fun getRecentlyOpenedApps(ctx: Context, visibleApps: List<AppItem>, limit: Int = 10): List<AppItem> {
        val byKey = visibleApps.associateBy { it.uniqueKey() }
        val byPkg = visibleApps.groupBy { it.packageName }
        val ordered = LinkedHashMap<String, AppItem>()

        for (key in PrefsManager.getLocalRecentApps(ctx)) {
            val app = byKey[key]
            if (app != null) ordered[app.uniqueKey()] = app
            if (ordered.size >= limit) return ordered.values.toList()
        }

        if (hasUsageStatsPermission(ctx)) {
            try {
                val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
                val end = System.currentTimeMillis()
                val start = end - 1000L * 60L * 60L * 24L * 7L
                val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end)
                    .filter { it.lastTimeUsed > 0L }
                    .sortedByDescending { it.lastTimeUsed }
                for (st in stats) {
                    val candidates = byPkg[st.packageName] ?: continue
                    val app = candidates.firstOrNull { !it.isWorkProfile } ?: candidates.first()
                    ordered[app.uniqueKey()] = app
                    if (ordered.size >= limit) break
                }
            } catch (_: Exception) {}
        }

        if (ordered.isEmpty()) {
            visibleApps.take(limit).forEach { ordered[it.uniqueKey()] = it }
        }
        return ordered.values.take(limit)
    }
}
