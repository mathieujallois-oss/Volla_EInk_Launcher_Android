package com.volla.einklauncher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Xml
import androidx.core.content.res.ResourcesCompat
import org.xmlpull.v1.XmlPullParser
import java.util.Locale

object IconPackManager {

    private val ICON_PACK_ACTIONS = listOf(
        "org.adw.launcher.THEMES",
        "com.novalauncher.THEME",
        "com.anddoes.launcher.THEME",
        "com.gau.go.launcherex.theme",
        "com.teslacoilsw.launcher.THEME"
    )

    private var loadedPackPkg: String = ""
    private var packResources: Resources? = null
    private val componentToDrawable = HashMap<String, String>()
    private val packageToDrawable = HashMap<String, String>()

    fun getInstalledIconPacks(ctx: Context): List<IconPackInfo> {
        val pm = ctx.packageManager
        val found = LinkedHashMap<String, IconPackInfo>()
        for (action in ICON_PACK_ACTIONS) {
            try {
                val intent = Intent(action)
                val list = pm.queryIntentActivities(intent, PackageManager.GET_META_DATA)
                for (ri in list) {
                    val pkg = ri.activityInfo?.packageName ?: continue
                    if (pkg == ctx.packageName || found.containsKey(pkg)) continue
                    val label = try {
                        ri.loadLabel(pm).toString()
                    } catch (_: Exception) {
                        pkg
                    }
                    found[pkg] = IconPackInfo(pkg, label)
                }
            } catch (_: Exception) {}
        }
        return found.values.sortedBy { it.label.lowercase(Locale.ROOT) }
    }

    fun loadPack(ctx: Context, packPkg: String) {
        if (packPkg == loadedPackPkg) return
        loadedPackPkg = packPkg
        packResources = null
        componentToDrawable.clear()
        packageToDrawable.clear()
        if (packPkg.isBlank()) return

        try {
            val res = ctx.packageManager.getResourcesForApplication(packPkg)
            packResources = res

            val xmlId = res.getIdentifier("appfilter", "xml", packPkg)
            if (xmlId != 0) {
                parseAppFilter(res.getXml(xmlId))
                return
            }

            try {
                res.assets.open("appfilter.xml").use { stream ->
                    val parser = Xml.newPullParser()
                    parser.setInput(stream, "UTF-8")
                    parseAppFilter(parser)
                }
            } catch (_: Exception) {}
        } catch (_: Exception) {
            packResources = null
        }
    }

    private fun parseAppFilter(parser: XmlPullParser) {
        try {
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "item") {
                    val comp = parser.getAttributeValue(null, "component")
                    val drawable = parser.getAttributeValue(null, "drawable")
                    if (!comp.isNullOrBlank() && !drawable.isNullOrBlank()) {
                        val cleaned = comp.removePrefix("ComponentInfo{").removeSuffix("}")
                        componentToDrawable[cleaned] = drawable
                        val slashIdx = cleaned.indexOf('/')
                        if (slashIdx > 0) {
                            val pkg = cleaned.substring(0, slashIdx)
                            if (!packageToDrawable.containsKey(pkg)) {
                                packageToDrawable[pkg] = drawable
                            }
                        }
                    }
                }
                event = parser.next()
            }
        } catch (_: Exception) {}
    }

    fun getIconForComponent(component: ComponentName, fallback: Drawable?): Drawable? {
        val res = packResources ?: return fallback
        if (loadedPackPkg.isBlank()) return fallback

        val keyFull = "${component.packageName}/${component.className}"
        val shortClass = if (component.className.startsWith(component.packageName)) {
            component.className.removePrefix(component.packageName)
        } else component.className
        val keyShort = "${component.packageName}/$shortClass"

        val drawableName = componentToDrawable[keyFull]
            ?: componentToDrawable[keyShort]
            ?: packageToDrawable[component.packageName]
            ?: return fallback

        val resId = res.getIdentifier(drawableName, "drawable", loadedPackPkg)
        if (resId == 0) return fallback
        return try {
            ResourcesCompat.getDrawable(res, resId, null) ?: fallback
        } catch (_: Exception) {
            fallback
        }
    }
}
