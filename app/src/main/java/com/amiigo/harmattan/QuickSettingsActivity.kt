package com.amiigo.harmattan

import android.app.Activity
import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The N9 status menu, rebuilt for Meego Update.
 *
 * Layout follows Mathieu's Nokia N9 capture — Profil (Silencieux / Bip /
 * Sonnerie segmented control), Volume with the purple bar, then Wi-Fi and
 * Bluetooth rows — and carries the controls from his TCL quick-settings
 * capture underneath: media, brightness, mobile data, airplane, rotation,
 * location, Wallet, vibrate, torch, dark mode, battery saver, reading mode,
 * colour correction, QR, Do Not Disturb, hotspot, home controls, eye comfort,
 * TCL Share and extra-dim.
 *
 * What Android lets a launcher change directly is changed directly (ringer
 * profile, volume, torch, vibrate, rotation/brightness when write-settings
 * is granted, Do Not Disturb when policy access is granted). The rest opens
 * the matching system settings screen, because Android reserves those
 * switches to SystemUI — the tile still shows the real current state
 * whenever it can be read.
 */
class QuickSettingsActivity : Activity() {

    private val french: Boolean get() = Locale.getDefault().language == "fr"
    private fun t(en: String, fr: String): String = if (french) fr else en
    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).toInt().coerceAtLeast(1)

    private lateinit var scroll: ScrollView
    private var torchOn = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        N9.init(this)
        MediaWatcher.init(this)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        scroll = ScrollView(this).apply {
            setBackgroundColor(Color.BLACK)
            isFillViewport = true
        }
        setContentView(scroll)
        rebuild()
    }

    override fun onResume() {
        super.onResume()
        if (::scroll.isInitialized) rebuild()
    }

    // ---------- building blocks ----------

    private fun text(s: String, size: Float, color: Int = Color.WHITE, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = s
            textSize = size
            setTextColor(color)
            typeface = if (bold) N9.bold else N9.regular
            includeFontPadding = false
        }

    private fun roundBg(color: Int, radiusDp: Float): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
        }

    private fun row(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun divider(): View = View(this).apply {
        setBackgroundColor(0xFF2A2A2A.toInt())
        layoutParams = LinearLayout.LayoutParams(-1, dp(1f)).apply {
            topMargin = dp(14f); bottomMargin = dp(14f)
        }
    }

    private fun openSettings(action: String) {
        runCatching { startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure {
                runCatching { startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    // ---------- the panel ----------

    private fun rebuild() {
        val scrollY = if (::scroll.isInitialized) scroll.scrollY else 0
        val audio = getSystemService(AudioManager::class.java)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22f), dp(34f), dp(22f), dp(40f))
            setBackgroundColor(Color.BLACK)
        }

        // Header: big clock + date (TCL capture), settings gear at the right.
        val head = row()
        val clockCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        clockCol.addView(text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()), 44f, bold = false))
        clockCol.addView(text(
            SimpleDateFormat(if (french) "EEE d MMMM yyyy" else "EEE, d MMM yyyy", Locale.getDefault()).format(Date()),
            15f, 0xFFC8C8C8.toInt()
        ).apply { setPadding(0, dp(4f), 0, 0) })
        head.addView(clockCol, LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(ImageView(this).apply {
            setImageResource(R.drawable.n9_app_settings)
            layoutParams = LinearLayout.LayoutParams(dp(46f), dp(46f))
            setOnClickListener { openSettings(Settings.ACTION_SETTINGS) }
        })
        root.addView(head)
        root.addView(divider())

        // Media (TCL capture top-left), only meaningful with a session.
        MediaWatcher.attach()
        val mediaTitle = MediaWatcher.title
        val media = row().apply {
            background = roundBg(0xFF1C1C1E.toInt(), 18f)
            setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
        }
        val mediaCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        mediaCol.addView(text(mediaTitle ?: t("Not playing", "Pas en lecture"), 16f, bold = mediaTitle != null))
        MediaWatcher.artist?.takeIf { mediaTitle != null }?.let {
            mediaCol.addView(text(it, 13f, 0xFFC8C8C8.toInt()).apply { setPadding(0, dp(2f), 0, 0) })
        }
        media.addView(mediaCol, LinearLayout.LayoutParams(0, -2, 1f))
        fun mediaBtn(res: Int, action: () -> Unit) = ImageView(this).apply {
            setImageResource(res)
            layoutParams = LinearLayout.LayoutParams(dp(40f), dp(40f)).apply { leftMargin = dp(6f) }
            alpha = if (mediaTitle == null) 0.35f else 1f
            setOnClickListener { if (mediaTitle != null) { action(); rebuild() } }
        }
        media.addView(mediaBtn(R.drawable.n9_media_previous) { MediaWatcher.previous() })
        media.addView(mediaBtn(if (MediaWatcher.playing) R.drawable.n9_media_pause else R.drawable.n9_media_play) { MediaWatcher.playPause() })
        media.addView(mediaBtn(R.drawable.n9_media_next) { MediaWatcher.next() })
        media.setOnClickListener { if (mediaTitle != null) MediaWatcher.open() }
        root.addView(media)
        root.addView(divider())

        // Profil — the N9 segmented control: Silencieux | Bip | Sonnerie.
        root.addView(text(t("Profile", "Profil"), 19f))
        val profiles = listOf(
            t("Silent", "Silencieux") to AudioManager.RINGER_MODE_SILENT,
            t("Beep", "Bip") to AudioManager.RINGER_MODE_VIBRATE,
            t("Ringing", "Sonnerie") to AudioManager.RINGER_MODE_NORMAL
        )
        val seg = row().apply {
            background = roundBg(0xFF2C2C2E.toInt(), 6f)
            layoutParams = LinearLayout.LayoutParams(-1, dp(44f)).apply { topMargin = dp(10f) }
        }
        for ((label, mode) in profiles) {
            val selected = audio.ringerMode == mode
            seg.addView(text(label, 16f, if (selected) Color.WHITE else 0xFFC8C8C8.toInt(), bold = selected).apply {
                gravity = Gravity.CENTER
                if (selected) background = roundBg(0xFF2E9BFF.toInt(), 6f)
                layoutParams = LinearLayout.LayoutParams(0, -1, 1f)
                setOnClickListener { setRinger(audio, mode) }
            })
        }
        root.addView(seg)

        // Volume — the N9 purple bar.
        root.addView(text("Volume", 19f).apply { setPadding(0, dp(20f), 0, 0) })
        val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_RING).coerceAtLeast(1)
        root.addView(SeekBar(this).apply {
            max = maxVol
            progress = audio.getStreamVolume(AudioManager.STREAM_RING)
            progressDrawable = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xFFB44DFF.toInt(), 0xFFB44DFF.toInt())
            ).apply { cornerRadius = dp(3f).toFloat(); setSize(0, dp(10f)) }
            thumb = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFFB44DFF.toInt())
                setSize(dp(20f), dp(20f))
            }
            layoutParams = LinearLayout.LayoutParams(-1, dp(36f)).apply { topMargin = dp(6f) }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                    if (fromUser) runCatching {
                        audio.setStreamVolume(AudioManager.STREAM_RING, value, 0)
                    }
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) { rebuild() }
            })
        })

        // Brightness (TCL capture) + auto.
        root.addView(text(t("Brightness", "Luminosité"), 19f).apply { setPadding(0, dp(14f), 0, 0) })
        val canWrite = Settings.System.canWrite(this)
        val autoBright = runCatching {
            Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE)
        }.getOrDefault(0) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        val brightRow = row()
        brightRow.addView(SeekBar(this).apply {
            max = 255
            progress = runCatching {
                Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS)
            }.getOrDefault(128)
            layoutParams = LinearLayout.LayoutParams(0, dp(36f), 1f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    if (!canWrite) { requestWriteSettings(); return }
                    runCatching {
                        Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
                            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                        Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, value.coerceIn(1, 255))
                    }
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) { rebuild() }
            })
        })
        brightRow.addView(text("Auto", 15f, if (autoBright) Color.WHITE else 0xFF8E8E93.toInt(), bold = autoBright).apply {
            background = roundBg(if (autoBright) 0xFF2E9BFF.toInt() else 0xFF2C2C2E.toInt(), 16f)
            setPadding(dp(14f), dp(7f), dp(14f), dp(7f))
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(10f) }
            setOnClickListener {
                if (!canWrite) requestWriteSettings()
                else {
                    runCatching {
                        Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
                            if (autoBright) Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                            else Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
                    }
                    rebuild()
                }
            }
        })
        root.addView(brightRow)
        root.addView(divider())

        // Wi-Fi / Bluetooth rows, N9 style: icon, name, state underneath.
        root.addView(connectionRow(
            iconRes = R.drawable.n9_status_wlan,
            title = wifiName(),
            state = if (wifiOn()) t("Connected", "Connecté") else t("Off", "Non"),
            on = wifiOn()
        ) { openSettings(Settings.ACTION_WIFI_SETTINGS) })
        root.addView(connectionRow(
            iconRes = R.drawable.n9_settings_bluetooth,
            title = "Bluetooth",
            state = if (bluetoothOn()) t("On", "Activé") else t("Off", "Non"),
            on = bluetoothOn()
        ) { openSettings(Settings.ACTION_BLUETOOTH_SETTINGS) })
        root.addView(divider())

        // The TCL tiles, in his order, N9 circles on black.
        val tiles = listOf(
            Tile(t("Mobile data", "Données mobiles"), mobileDataState(), "5G", mobileDataOn()) {
                openSettings(Settings.ACTION_DATA_ROAMING_SETTINGS)
            },
            Tile(t("Airplane mode", "Mode Avion"), onOff(airplaneOn()), "✈", airplaneOn()) {
                openSettings(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            },
            Tile(t("Auto-rotate", "Rotation automatique"), null, "⟳", rotationOn()) { toggleRotation() },
            Tile(t("Location", "Emplacement"), onOff(locationOn()), "◎", locationOn()) {
                openSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            },
            Tile("Wallet", null, "▣", false) { openWallet() },
            Tile(t("Vibrate", "Vibreur"), null, "≋", audio.ringerMode == AudioManager.RINGER_MODE_VIBRATE) {
                setRinger(audio, if (audio.ringerMode == AudioManager.RINGER_MODE_VIBRATE)
                    AudioManager.RINGER_MODE_NORMAL else AudioManager.RINGER_MODE_VIBRATE)
            },
            Tile(t("Torch", "Lampe de poche"), null, "⚡", torchOn) { toggleTorch() },
            Tile(t("Dark mode", "Mode sombre"), null, "☾", darkModeOn()) {
                openSettings(Settings.ACTION_DISPLAY_SETTINGS)
            },
            Tile(t("Battery saver", "Mode économie d’énergie"), null, "◐", false) {
                openSettings(Settings.ACTION_BATTERY_SAVER_SETTINGS)
            },
            Tile(t("Reading mode", "Mode Lecture"), null, "▤", false) {
                openSettings(Settings.ACTION_DISPLAY_SETTINGS)
            },
            Tile(t("Colour correction", "Correction couleur"), null, "◍", false) {
                openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            },
            Tile(t("QR code reader", "Lecteur de codes QR"), null, "▦", false) { openCamera() },
            Tile(t("Do not disturb", "Ne pas déranger"), null, "⊖", dndOn()) { toggleDnd() },
            Tile(t("Hotspot", "Point d’accès"), null, "⌁", false) {
                openSettings(Settings.ACTION_WIRELESS_SETTINGS)
            },
            Tile(t("Home controls", "Commandes de contrôle"), null, "⌂", false) {
                openSettings(Settings.ACTION_SETTINGS)
            },
            Tile(t("Eye comfort", "Mode Confort des yeux"), null, "◉", false) {
                openSettings(Settings.ACTION_DISPLAY_SETTINGS)
            },
            Tile("TCL Share", null, "⌬", false) { openSettings(Settings.ACTION_WIRELESS_SETTINGS) },
            Tile(t("Extra dim", "Très sombre"), null, "☀", false) {
                openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            }
        )
        var tileRow: LinearLayout? = null
        tiles.forEachIndexed { i, tile ->
            if (i % 4 == 0) {
                tileRow = row().apply {
                    gravity = Gravity.TOP
                    layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                        if (i > 0) topMargin = dp(18f)
                    }
                }
                root.addView(tileRow)
            }
            tileRow?.addView(tileView(tile), LinearLayout.LayoutParams(0, -2, 1f))
        }

        root.addView(text(
            t("Android keeps some switches for its own panel: those tiles open the matching system settings.",
              "Android garde certains interrupteurs pour son propre panneau : ces tuiles ouvrent le réglage système correspondant."),
            12f, 0xFF8E8E93.toInt()
        ).apply { setPadding(0, dp(26f), 0, 0) })

        scroll.removeAllViews()
        scroll.addView(root, ViewGroup.LayoutParams(-1, -2))
        scroll.post { scroll.scrollTo(0, scrollY) }
    }

    private data class Tile(
        val label: String,
        val state: String?,
        val glyph: String,
        val on: Boolean,
        val action: () -> Unit
    )

    private fun tileView(tile: Tile): LinearLayout {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setOnClickListener { tile.action() }
        }
        col.addView(text(tile.glyph, 24f, if (tile.on) Color.BLACK else Color.WHITE).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (tile.on) 0xFFE8E8EA.toInt() else 0xFF2C2C2E.toInt())
            }
            layoutParams = LinearLayout.LayoutParams(dp(62f), dp(62f))
        })
        col.addView(text(tile.label, 12.5f).apply {
            gravity = Gravity.CENTER
            setPadding(dp(2f), dp(7f), dp(2f), 0)
        })
        tile.state?.let {
            col.addView(text(it, 11.5f, 0xFFC8C8C8.toInt()).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(2f), 0, 0)
            })
        }
        return col
    }

    private fun connectionRow(iconRes: Int, title: String, state: String, on: Boolean, action: () -> Unit): LinearLayout {
        val r = row().apply {
            setPadding(0, dp(10f), 0, dp(10f))
            setOnClickListener { action() }
        }
        r.addView(ImageView(this).apply {
            setImageResource(iconRes)
            alpha = if (on) 1f else 0.4f
            layoutParams = LinearLayout.LayoutParams(dp(44f), dp(44f))
        })
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(16f) }
        }
        col.addView(text(title, 19f, bold = true))
        col.addView(text(state, 15f, 0xFFC8C8C8.toInt()).apply { setPadding(0, dp(2f), 0, 0) })
        r.addView(col)
        r.addView(text("›", 26f, 0xFF8E8E93.toInt()))
        return r
    }

    // ---------- state readers ----------

    private fun onOff(on: Boolean) = if (on) t("On", "Activé") else t("Off", "Désac.")

    private fun wifiManager(): WifiManager? =
        runCatching { applicationContext.getSystemService(WifiManager::class.java) }.getOrNull()

    private fun wifiOn(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java)
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        return caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
            wifiManager()?.isWifiEnabled == true
    }

    private fun wifiName(): String {
        if (!wifiOn()) return "Wi-Fi"
        @Suppress("DEPRECATION")
        val ssid = runCatching { wifiManager()?.connectionInfo?.ssid }.getOrNull()
            ?.trim('"')?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
        return ssid ?: "Wi-Fi"
    }

    private fun bluetoothOn(): Boolean =
        runCatching { BluetoothAdapter.getDefaultAdapter()?.isEnabled == true }.getOrDefault(false)

    private fun mobileDataOn(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java)
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
    }

    private fun mobileDataState(): String = if (mobileDataOn()) "5G" else onOff(false)

    private fun airplaneOn(): Boolean =
        Settings.Global.getInt(contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0

    private fun rotationOn(): Boolean = runCatching {
        Settings.System.getInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION, 1) != 0
    }.getOrDefault(true)

    private fun locationOn(): Boolean =
        runCatching {
            val lm = getSystemService(android.location.LocationManager::class.java)
            if (Build.VERSION.SDK_INT >= 28) lm?.isLocationEnabled == true
            else Settings.Secure.getInt(contentResolver, Settings.Secure.LOCATION_MODE, 0) != 0
        }.getOrDefault(false)

    private fun darkModeOn(): Boolean =
        (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

    private fun dndOn(): Boolean {
        val nm = getSystemService(NotificationManager::class.java)
        return nm != null && nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
    }

    // ---------- actions Android allows a launcher ----------

    private fun setRinger(audio: AudioManager, mode: Int) {
        val ok = runCatching { audio.ringerMode = mode; audio.ringerMode == mode }.getOrDefault(false)
        if (!ok) {
            // Silent needs Do-Not-Disturb policy access on modern Android.
            toast(t("Android needs Do Not Disturb access for Silent",
                    "Android demande l’accès Ne pas déranger pour Silencieux"))
            openSettings(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        }
        rebuild()
    }

    private fun toggleRotation() {
        if (!Settings.System.canWrite(this)) { requestWriteSettings(); return }
        runCatching {
            Settings.System.putInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION,
                if (rotationOn()) 0 else 1)
        }
        rebuild()
    }

    private fun requestWriteSettings() {
        toast(t("Allow Meego Update to modify system settings, then come back",
                "Autorise Meego Update à modifier les réglages système, puis reviens"))
        runCatching {
            startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:$packageName")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { openSettings(Settings.ACTION_DISPLAY_SETTINGS) }
    }

    private fun toggleTorch() {
        val cm = getSystemService(CameraManager::class.java) ?: return
        val id = runCatching {
            cm.cameraIdList.firstOrNull { camId ->
                cm.getCameraCharacteristics(camId)
                    .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
        if (id == null) { toast(t("No torch on this phone", "Pas de lampe sur ce téléphone")); return }
        torchOn = !torchOn
        runCatching { cm.setTorchMode(id, torchOn) }
            .onFailure { torchOn = !torchOn }
        rebuild()
    }

    private fun toggleDnd() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (!nm.isNotificationPolicyAccessGranted) {
            toast(t("Allow Do Not Disturb access, then come back",
                    "Autorise l’accès Ne pas déranger, puis reviens"))
            openSettings(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            return
        }
        runCatching {
            nm.setInterruptionFilter(
                if (dndOn()) NotificationManager.INTERRUPTION_FILTER_ALL
                else NotificationManager.INTERRUPTION_FILTER_NONE
            )
        }
        rebuild()
    }

    private fun openWallet() {
        val launch = packageManager.getLaunchIntentForPackage("com.google.android.apps.walletnfcrel")
        if (launch != null) {
            runCatching { startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onFailure { openSettings(Settings.ACTION_NFC_SETTINGS) }
        } else openSettings(Settings.ACTION_NFC_SETTINGS)
    }

    private fun openCamera() {
        runCatching {
            startActivity(Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { openSettings(Settings.ACTION_SETTINGS) }
    }
}
