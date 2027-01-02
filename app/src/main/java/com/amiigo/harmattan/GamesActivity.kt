package com.amiigo.harmattan

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.res.Configuration
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

/**
 * Jeux du feed : bibliothèque Game Boy / Game Boy Color et jeux Java J2ME
 * via JASM (ajout manuel de ROM/JAR, catalogue JASM en ligne). La console
 * Game Boy reste réaliste sur noir OLED — écran en haut, croix à gauche,
 * B et A en diagonale à droite, Select et Start petites pastilles
 * inclinées en bas au centre.
 */
class GamesActivity : Activity() {

    private data class Rom(val file: File, val title: String, val isCgb: Boolean)
    private data class J2meGame(val file: File, val title: String)

    private val prefs get() = getSharedPreferences("games", Context.MODE_PRIVATE)
    private var core: GameBoyCore? = null
    private var currentRom: Rom? = null
    private var running = false
    private var loopGeneration = 0
    @Volatile private var activityPaused = false
    private var thread: Thread? = null
    private var screenView: GameBoyScreenView? = null
    private var muted: Boolean
        get() = prefs.getBoolean("muted", false)
        set(v) { prefs.edit().putBoolean("muted", v).apply() }
    private var palette: Int
        get() = prefs.getInt("palette", GameBoyCore.PAL_DMG_GREEN)
        set(v) { prefs.edit().putInt("palette", v).apply() }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private fun gamesDir(): File = File(filesDir, "games").apply { mkdirs() }
    private fun j2meDir(): File = File(filesDir, "j2me").apply { mkdirs() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        showLibrary()
    }

    /** Rotation: same game, layout rebuilt for the new orientation; library re-centred. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        N9.init(this)
        val rom = currentRom; val emulator = core
        if (rom != null && emulator != null && screenView != null) buildConsole(rom, emulator)
        else if (core == null) showLibrary()
    }

    override fun onPause() {
        super.onPause()
        // Pause réelle : la boucle s'arrête et le son est coupé, tampon vidé.
        activityPaused = true
        runCatching { core?.suspendAudio() }
        saveScreenshot()
        persistSram()
    }

    override fun onResume() {
        super.onResume()
        activityPaused = false
        runCatching { core?.resumeAudio() }
    }

    override fun onDestroy() {
        stopCore()
        super.onDestroy()
    }

    // ---------- bibliothèque ----------

    private fun roms(): List<Rom> = gamesDir().listFiles()
        .orEmpty()
        .filter { it.isFile && (it.name.endsWith(".gb", true) || it.name.endsWith(".gbc", true)) }
        .map { file ->
            val bytes = runCatching { file.readBytes() }.getOrDefault(ByteArray(0))
            Rom(
                file,
                if (bytes.size >= 0x150) GameBoyCore.parseHeaderTitle(bytes, file.nameWithoutExtension)
                else file.nameWithoutExtension,
                bytes.size >= 0x150 && GameBoyCore.isCgbRom(bytes)
            )
        }
        .sortedBy { it.title.lowercase() }

    private fun j2meGames(): List<J2meGame> = j2meDir().listFiles()
        .orEmpty()
        .filter { it.isFile && it.name.endsWith(".jar", true) }
        .map { file ->
            J2meGame(
                file,
                file.nameWithoutExtension.replace('_', ' ').replace('-', ' ').trim()
                    .ifBlank { "Jeu Java" }
            )
        }
        .sortedBy { it.title.lowercase() }

    private fun sectionTitle(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 15f
        typeface = Typeface.DEFAULT_BOLD
        letterSpacing = 0.08f
        setTextColor(Color.parseColor("#D6006D"))
        setPadding(dp(2), dp(18), dp(2), dp(4))
    }

    private fun libraryRow(
        title: String,
        subtitle: String,
        coverTitle: String,
        onClick: () -> Unit,
        onLongClick: (() -> Unit)? = null
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(16), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#151515"))
            }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                setMargins(0, dp(5), 0, dp(5))
            }
            isClickable = true
            setOnClickListener { onClick() }
            if (onLongClick != null) {
                setOnLongClickListener {
                    onLongClick()
                    true
                }
            }
        }
        row.addView(ImageView(this).apply {
            setImageBitmap(TodayExtras.generatedCoverFor(coverTitle))
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#222222"))
            }
            clipToOutline = true
        }, LinearLayout.LayoutParams(dp(72), dp(65)).apply { marginEnd = dp(14) })
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(this).apply {
            text = title
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        texts.addView(TextView(this).apply {
            text = subtitle
            textSize = 13f
            setTextColor(Color.parseColor("#9A9A9A"))
        })
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        return row
    }

    private fun showLibrary() {
        stopCore()
        val widthDp = resources.displayMetrics.widthPixels / resources.displayMetrics.density
        val side = maxOf(16, ((widthDp - 760f) / 2f).toInt())
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(dp(side), dp(16), dp(side), dp(12))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = "Jeux"
            textSize = 30f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        header.addView(Button(this).apply {
            text = "＋ JAR"
            textSize = 15f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(Color.parseColor("#D6006D"))
            }
            setPadding(dp(13), dp(6), dp(13), dp(6))
            setOnClickListener { pickJars() }
        })
        header.addView(Button(this).apply {
            text = "＋ ROM"
            textSize = 15f
            isAllCaps = false
            setTextColor(Color.BLACK)
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(Color.WHITE)
            }
            setPadding(dp(13), dp(6), dp(13), dp(6))
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(8) }
            setOnClickListener { pickRoms() }
        })
        header.addView(Button(this).apply {
            text = "✕"
            textSize = 20f
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { finish() }
        })
        root.addView(header)
        root.addView(TextView(this).apply {
            text = "Game Boy, Game Boy Color, jeux Java des anciens téléphones (J2ME via JASM) et catalogue Nokia N-Gage, directement dans le feed. Toucher un jeu le lance ; appui long pour le retirer."
            textSize = 14f
            setTextColor(Color.parseColor("#9A9A9A"))
            setPadding(0, dp(6), 0, dp(10))
        })
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        list.addView(sectionTitle("GAME BOY"))
        val all = roms()
        if (all.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "Aucune ROM pour le moment. Touche ＋ ROM et choisis un fichier .gb ou .gbc."
                textSize = 15f
                setTextColor(Color.parseColor("#CCCCCC"))
                setPadding(dp(2), dp(8), dp(2), dp(4))
            })
        }
        val lastName = prefs.getString("last_rom", null)
        for (rom in all) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(16), dp(10))
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.parseColor("#151515"))
                }
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                    setMargins(0, dp(5), 0, dp(5))
                }
                isClickable = true
                setOnClickListener { play(rom) }
                setOnLongClickListener {
                    AlertDialog.Builder(this@GamesActivity)
                        .setTitle(rom.title)
                        .setMessage("Retirer ce jeu de la bibliothèque ? Sa sauvegarde sera aussi supprimée.")
                        .setPositiveButton("Retirer") { _, _ ->
                            rom.file.delete()
                            File(gamesDir(), rom.file.name + ".png").delete()
                            File(gamesDir(), rom.file.name + ".sav").delete()
                            File(gamesDir(), rom.file.name + ".state").delete()
                            showLibrary()
                        }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
                    true
                }
            }
            // Image du jeu : capture de la partie si elle existe, sinon jaquette au nom du jeu.
            val coverFile = File(gamesDir(), rom.file.name + ".png")
            val cover = coverFile.takeIf { it.isFile }?.let { android.graphics.BitmapFactory.decodeFile(it.path) }
            row.addView(ImageView(this).apply {
                if (cover != null) setImageBitmap(cover)
                else setImageBitmap(TodayExtras.generatedCoverFor(rom.title))
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = GradientDrawable().apply {
                    cornerRadius = dp(8).toFloat()
                    setColor(Color.parseColor("#222222"))
                }
                clipToOutline = true
            }, LinearLayout.LayoutParams(dp(72), dp(65)).apply { marginEnd = dp(14) })
            val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            texts.addView(TextView(this).apply {
                text = rom.title
                textSize = 19f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
            })
            texts.addView(TextView(this).apply {
                text = (if (rom.isCgb) "Game Boy Color" else "Game Boy") +
                    if (rom.file.name == lastName) "  ·  dernier jeu joué" else ""
                textSize = 13f
                setTextColor(Color.parseColor("#9A9A9A"))
            })
            row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
            list.addView(row)
        }

        list.addView(sectionTitle("JAVA · J2ME · JASM"))
        list.addView(libraryRow(
            title = "Catalogue JASM",
            subtitle = "13 745 jeux Java de l'Internet Archive · connexion requise",
            coverTitle = "JASM",
            onClick = {
                startActivity(Intent(this, JasmActivity::class.java)
                    .putExtra(JasmActivity.EXTRA_CATALOGUE, true))
            }
        ))
        val javaGames = j2meGames()
        if (javaGames.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "Aucun JAR importé. Touche ＋ JAR pour ajouter tes jeux Java : ils resteront jouables hors ligne, sauvegardes comprises."
                textSize = 15f
                setTextColor(Color.parseColor("#CCCCCC"))
                setPadding(dp(2), dp(8), dp(2), dp(4))
            })
        }
        val lastJar = prefs.getString("last_jar", null)
        for (game in javaGames) {
            list.addView(libraryRow(
                title = game.title,
                subtitle = "Java J2ME · hors ligne" +
                    if (game.file.name == lastJar) "  ·  dernier jeu joué" else "",
                coverTitle = game.title,
                onClick = {
                    prefs.edit().putString("last_jar", game.file.name).apply()
                    startActivity(Intent(this, JasmActivity::class.java)
                        .putExtra(JasmActivity.EXTRA_FILE, game.file.name)
                        .putExtra(JasmActivity.EXTRA_TITLE, game.title))
                },
                onLongClick = {
                    AlertDialog.Builder(this@GamesActivity)
                        .setTitle(game.title)
                        .setMessage("Retirer ce jeu Java de la bibliothèque ?")
                        .setPositiveButton("Retirer") { _, _ ->
                            game.file.delete()
                            showLibrary()
                        }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
                }
            ))
        }
        list.addView(sectionTitle("NOKIA N-GAGE"))
        list.addView(libraryRow(
            title = "Catalogue N-Gage",
            subtitle = "51 jeux N-Gage dans le navigateur · connexion requise",
            coverTitle = "N-GAGE",
            onClick = {
                startActivity(Intent(this, JasmActivity::class.java)
                    .putExtra(JasmActivity.EXTRA_CATALOGUE, true)
                    .putExtra(JasmActivity.EXTRA_URL, "https://analogbits.github.io/ngage/")
                    .putExtra(JasmActivity.EXTRA_LABEL, "Catalogue N-Gage"))
            }
        ))
        root.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun pickRoms() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        @Suppress("DEPRECATION")
        runCatching { startActivityForResult(intent, REQ_ROM) }
            .onFailure { Toast.makeText(this, "Sélecteur de fichiers indisponible", Toast.LENGTH_LONG).show() }
    }

    private fun pickJars() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        @Suppress("DEPRECATION")
        runCatching { startActivityForResult(intent, REQ_JAR) }
            .onFailure { Toast.makeText(this, "Sélecteur de fichiers indisponible", Toast.LENGTH_LONG).show() }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val java = requestCode == REQ_JAR
        if ((!java && requestCode != REQ_ROM) || resultCode != RESULT_OK || data == null) return
        val uris = ArrayList<Uri>()
        data.data?.let { uris += it }
        val clip = data.clipData
        if (clip != null) {
            for (i in 0 until clip.itemCount) uris += clip.getItemAt(i).uri
        }
        if (uris.isEmpty()) return
        Thread {
            var added = 0
            var refused = 0
            for (uri in uris) {
                val name = displayName(uri)
                val lower = name.lowercase()
                val accepted = if (java) lower.endsWith(".jar")
                    else lower.endsWith(".gb") || lower.endsWith(".gbc")
                if (!accepted) {
                    refused++
                    continue
                }
                val bytes = runCatching {
                    contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
                val valid = if (java) {
                    bytes != null && bytes.size in 4..MAX_JAR_BYTES &&
                        bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
                } else {
                    bytes != null && bytes.size >= 0x150
                }
                if (!valid || bytes == null) {
                    refused++
                    continue
                }
                val safeName = name.replace(Regex("[^A-Za-z0-9._()\\- ]"), "_")
                runCatching { File(if (java) j2meDir() else gamesDir(), safeName).writeBytes(bytes) }
                    .onSuccess { added++ }
                    .onFailure { refused++ }
            }
            runOnUiThread {
                Toast.makeText(
                    this,
                    when {
                        added > 0 && refused == 0 -> "$added jeu(x) ajouté(s)"
                        added > 0 && java -> "$added jeu(x) Java ajouté(s), $refused refusé(s) (seuls les .jar valides)"
                        added > 0 -> "$added jeu(x) ajouté(s), $refused refusé(s) (seuls .gb et .gbc)"
                        java -> "Aucun jeu ajouté : seuls les fichiers .jar valides sont acceptés"
                        else -> "Aucun jeu ajouté : seuls les fichiers .gb et .gbc sont acceptés"
                    },
                    Toast.LENGTH_LONG
                ).show()
                showLibrary()
            }
        }.start()
    }

    private fun displayName(uri: Uri): String {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "jeu.gb"
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx)?.let { name = it }
                }
            }
        }
        return name
    }

    // ---------- console, noir OLED, boutons comme l'originale ----------

    private fun play(rom: Rom) {
        stopCore()
        currentRom = rom
        prefs.edit().putString("last_rom", rom.file.name).apply()
        val bytes = runCatching { rom.file.readBytes() }.getOrNull()
        if (bytes == null || bytes.size < 0x150) {
            Toast.makeText(this, "ROM illisible", Toast.LENGTH_LONG).show()
            showLibrary()
            return
        }
        val emulator = GameBoyCore(bytes)
        core = emulator
        emulator.setPaletteMode(palette, Color.BLACK, Color.parseColor("#9A9A9A"),
            Color.parseColor("#555555"), Color.BLACK)
        emulator.setMuted(muted)
        val sav = File(gamesDir(), rom.file.name + ".sav")
        if (sav.isFile) runCatching { emulator.importSaveRam(sav.readBytes()) }
        buildConsole(rom, emulator)
    }

    /**
     * Console layout for the current orientation. Portrait: screen on top,
     * controls below, as the original. Landscape: screen in the middle,
     * D-pad on the left, B/A on the right, Select/Start under the screen.
     * Rebuilt on rotation around the same core, so the game keeps running.
     */
    private fun buildConsole(rom: Rom, emulator: GameBoyCore) {
        val landscape = resources.displayMetrics.widthPixels > resources.displayMetrics.heightPixels
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK) // noir OLED
            setPadding(dp(10), dp(8), dp(10), dp(10))
        }
        // Barre d'outils discrète.
        val tools = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        fun tool(label: String, action: () -> Unit): Button = Button(this).apply {
            text = label
            textSize = 14f
            isAllCaps = false
            setTextColor(Color.parseColor("#CCCCCC"))
            setBackgroundColor(Color.TRANSPARENT)
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnClickListener { action() }
        }
        tools.addView(tool("☰ Jeux") { persistSram(); showLibrary() })
        tools.addView(TextView(this).apply {
            text = rom.title
            textSize = 14f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(Color.parseColor("#8A8A8A"))
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        tools.addView(tool("Palette") {
            palette = (palette + 1) % GameBoyCore.PAL_LABELS.size
            emulator.setPaletteMode(palette, Color.BLACK, Color.parseColor("#9A9A9A"),
                Color.parseColor("#555555"), Color.BLACK)
            Toast.makeText(this, GameBoyCore.PAL_LABELS[palette], Toast.LENGTH_SHORT).show()
        })
        lateinit var soundButton: Button
        soundButton = tool(if (muted) "Son ✕" else "Son ♪") {
            muted = !muted
            emulator.setMuted(muted)
            soundButton.text = if (muted) "Son ✕" else "Son ♪"
        }
        tools.addView(soundButton)
        tools.addView(tool("💾") {
            runCatching {
                File(gamesDir(), rom.file.name + ".state").writeBytes(emulator.saveState())
                Toast.makeText(this, "État sauvegardé", Toast.LENGTH_SHORT).show()
            }
        })
        tools.addView(tool("↩") {
            val state = File(gamesDir(), rom.file.name + ".state")
            val ok = state.isFile && runCatching { emulator.loadState(state.readBytes()) }.getOrDefault(false)
            Toast.makeText(this, if (ok) "État restauré" else "Aucun état sauvegardé", Toast.LENGTH_SHORT).show()
        })
        tools.addView(tool("Reset") { emulator.reset() })
        root.addView(tools)

        // Écran dans son cadre, LED et nom de la console comme l'originale.
        val screenFrame = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(Color.parseColor("#101010"))
                setStroke(dp(1), Color.parseColor("#2A2A2A"))
            }
        }
        val screen = GameBoyScreenView(this)
        screenView = screen
        screenFrame.addView(screen, LinearLayout.LayoutParams(-1, 0, 1f))
        screenFrame.addView(TextView(this).apply {
            text = "●  GAME BOY" + if (rom.isCgb) " COLOR" else ""
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.18f
            setTextColor(Color.parseColor("#7A7A7A"))
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, 0)
        })
        // Assembled below, per orientation.

        // Croix à gauche, B et A en diagonale rapprochés à droite.
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(14), dp(6), 0)
        }
        val dpad = GameBoyDpadView(this).apply {
            applyStyle(Color.parseColor("#1C1C1C"), Color.parseColor("#3A3A3A"), Color.parseColor("#8E1F4F"))
            onDirectionChanged = { up, down, left, right ->
                emulator.setDpadState(up, down, left, right)
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(168), 1f)
        }
        if (!landscape) controls.addView(dpad)
        val abBox = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(168), 1f)
        }
        val buttonB = roundButton("B", GameBoyCore.BTN_B, emulator)
        val buttonA = roundButton("A", GameBoyCore.BTN_A, emulator)
        abBox.addView(buttonB, FrameLayout.LayoutParams(dp(76), dp(76)).apply {
            gravity = Gravity.BOTTOM or Gravity.START
            leftMargin = dp(18)
            bottomMargin = dp(18)
        })
        abBox.addView(buttonA, FrameLayout.LayoutParams(dp(76), dp(76)).apply {
            gravity = Gravity.TOP or Gravity.END
            rightMargin = dp(10)
            topMargin = dp(18)
        })
        if (!landscape) controls.addView(abBox)

        // Select et Start : petites pastilles inclinées, centrées, comme l'originale.
        val pills = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, dp(4))
        }
        pills.addView(pillButton("SELECT", GameBoyCore.BTN_SELECT, emulator))
        pills.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(42), 1) })
        pills.addView(pillButton("START", GameBoyCore.BTN_START, emulator))
        if (landscape) {
            val body = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val leftBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            }
            dpad.layoutParams = LinearLayout.LayoutParams(dp(190), dp(190))
            leftBox.addView(dpad)
            body.addView(leftBox, LinearLayout.LayoutParams(dp(210), -1))
            val centre = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            centre.addView(screenFrame, LinearLayout.LayoutParams(-1, 0, 1f))
            centre.addView(pills)
            body.addView(centre, LinearLayout.LayoutParams(0, -1, 1f))
            val rightBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            }
            abBox.layoutParams = LinearLayout.LayoutParams(dp(190), dp(190))
            rightBox.addView(abBox)
            body.addView(rightBox, LinearLayout.LayoutParams(dp(210), -1))
            root.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))
        } else {
            root.addView(screenFrame, LinearLayout.LayoutParams(-1, 0, 1.15f))
            root.addView(controls, LinearLayout.LayoutParams(-1, 0, 1f))
            root.addView(pills)
            root.addView(TextView(this).apply {
                text = "╱╱╱╱╱╱"
                textSize = 16f
                setTextColor(Color.parseColor("#333333"))
                gravity = Gravity.END
                setPadding(0, 0, dp(18), 0)
            })
        }

        setContentView(root)
        hideSystemBars()
        startLoop(emulator, screen)
    }

    private fun roundButton(label: String, mask: Int, emulator: GameBoyCore): Button =
        Button(this).apply {
            text = label
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#8E1F4F"))
                setStroke(dp(2), Color.parseColor("#5E1233"))
            }
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        emulator.setButton(mask, true)
                        v.alpha = 0.65f
                        v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        emulator.setButton(mask, false)
                        v.alpha = 1f
                    }
                }
                true
            }
        }

    private fun pillButton(label: String, mask: Int, emulator: GameBoyCore): Button =
        Button(this).apply {
            text = label
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.12f
            isAllCaps = false
            setTextColor(Color.parseColor("#AAAAAA"))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#222222"))
                setStroke(dp(1), Color.parseColor("#3A3A3A"))
            }
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(18), dp(2), dp(18), dp(2))
            rotation = -18f
            layoutParams = LinearLayout.LayoutParams(dp(96), dp(30))
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        emulator.setButton(mask, true)
                        v.alpha = 0.6f
                        v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        emulator.setButton(mask, false)
                        v.alpha = 1f
                    }
                }
                true
            }
        }

    private fun startLoop(emulator: GameBoyCore, screen: GameBoyScreenView) {
        running = true
        val generation = ++loopGeneration
        thread = Thread {
            var nextFrame = System.nanoTime()
            val frameNs = 1_000_000_000L / 60
            var frames = 0
            while (running && core === emulator && generation == loopGeneration) {
                if (activityPaused) {
                    runCatching { Thread.sleep(50) }
                    nextFrame = System.nanoTime()
                    continue
                }
                emulator.runFrame()
                screen.postFrame(emulator.framebuffer.copyOf())
                frames++
                if (frames % 300 == 0) { persistSram(); saveScreenshot() }
                nextFrame += frameNs
                val sleepNs = nextFrame - System.nanoTime()
                if (sleepNs > 0) {
                    runCatching { Thread.sleep(sleepNs / 1_000_000, (sleepNs % 1_000_000).toInt()) }
                } else {
                    nextFrame = System.nanoTime()
                }
            }
        }.apply {
            isDaemon = true
            start()
        }
    }

    /** Capture de la partie en cours : c'est l'image du jeu dans le feed et la bibliothèque. */
    private fun saveScreenshot() {
        val emulator = core ?: return
        val rom = currentRom ?: return
        val frame = runCatching { emulator.framebuffer.copyOf() }.getOrNull() ?: return
        if (frame.size < 160 * 144) return
        Thread {
            runCatching {
                val bmp = Bitmap.createBitmap(frame, 160, 144, Bitmap.Config.ARGB_8888)
                val scaled = Bitmap.createScaledBitmap(bmp, 320, 288, false)
                File(gamesDir(), rom.file.name + ".png").outputStream().use {
                    scaled.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            }
        }.start()
    }

    private fun persistSram() {
        val emulator = core ?: return
        val rom = currentRom ?: return
        if (!emulator.sramDirty) return
        val data = emulator.exportSaveRam() ?: return
        runCatching { File(gamesDir(), rom.file.name + ".sav").writeBytes(data) }
        emulator.sramDirty = false
    }

    private fun stopCore() {
        saveScreenshot()
        persistSram()
        running = false
        loopGeneration++
        thread = null
        runCatching { core?.releaseAudio() }
        core = null
        screenView = null
    }

    private fun hideSystemBars() {
        runCatching {
            window.insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }

    companion object {
        private const val REQ_ROM = 0x91
        private const val REQ_JAR = 0x93
        private const val MAX_JAR_BYTES = 64 * 1024 * 1024
    }
}
