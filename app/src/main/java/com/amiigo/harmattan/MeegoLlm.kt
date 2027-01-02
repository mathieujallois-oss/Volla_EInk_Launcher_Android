package com.amiigo.harmattan

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * IA locale de la recherche Meego Update, mécanisme repris de Tessel
 * (sylvmrtn/tessel) : llama.cpp embarqué (app/src/main/cpp), petit modèle
 * GGUF téléchargé une fois depuis Hugging Face dans le stockage de
 * l'application, choisi selon la mémoire du téléphone. Ensuite tout se
 * passe sur le téléphone, même en mode avion ; rien ne sort. Le modèle se
 * charge à la première question et se libère quelques minutes après.
 */
object MeegoLlm {

    /** Nom, dépôt Hugging Face, fichier, taille en Mo, format de conversation. */
    val MODELS: Array<Array<String>> = arrayOf(
        arrayOf("Qwen 3.5 0.8B", "lmstudio-community/Qwen3.5-0.8B-GGUF", "Qwen3.5-0.8B-Q4_K_M.gguf", "530", "qwen"),
        arrayOf("Qwen 3.5 2B", "lmstudio-community/Qwen3.5-2B-GGUF", "Qwen3.5-2B-Q4_K_M.gguf", "1270", "qwen"),
        arrayOf("Qwen 3.5 4B", "lmstudio-community/Qwen3.5-4B-GGUF", "Qwen3.5-4B-Q4_K_M.gguf", "2710", "qwen"),
        arrayOf("Qwen 3.5 9B", "lmstudio-community/Qwen3.5-9B-GGUF", "Qwen3.5-9B-Q4_K_M.gguf", "5630", "qwen"),
        arrayOf("LFM 2.5 1.2B", "LiquidAI/LFM2.5-1.2B-Instruct-GGUF", "LFM2.5-1.2B-Instruct-Q4_K_M.gguf", "731", "chatml"),
        arrayOf("Ministral 3 3B", "mistralai/Ministral-3-3B-Instruct-2512-GGUF", "Ministral-3-3B-Instruct-2512-Q4_K_M.gguf", "2147", "mistral"),
    )

    /** Fenêtre de contexte choisie dans Réglages → Apparence → IA locale. */
    fun ctxSize(c: Context): Int = prefs(c).getInt("ai_ctx", 4096).coerceIn(1024, 8192)
    fun setCtxSize(c: Context, v: Int) { prefs(c).edit().putInt("ai_ctx", v).apply() }
    fun attachmentsEnabled(c: Context): Boolean = prefs(c).getBoolean("ai_attach", true)
    fun setAttachmentsEnabled(c: Context, on: Boolean) { prefs(c).edit().putBoolean("ai_attach", on).apply() }
    fun ocrEnabled(c: Context): Boolean = prefs(c).getBoolean("ai_ocr", true)
    fun setOcrEnabled(c: Context, on: Boolean) { prefs(c).edit().putBoolean("ai_ocr", on).apply() }
    private const val MAX_TOKENS = 400
    private const val PICK = "ai_model"
    private const val WIFI = "ai_wifi_only"
    private const val IDLE_MS = 3 * 60_000L
    private const val CLOSED_MS = 30_000L

    // ---------- Natif ----------

    private var loaded = false
    @JvmStatic private external fun init(libDir: String)
    @JvmStatic private external fun load(path: String, threads: Int, ctx: Int): Long
    @JvmStatic private external fun generate(h: Long, prompt: String, maxTokens: Int, sink: Sink): Int
    @JvmStatic private external fun free(h: Long)

    fun interface Sink { fun piece(utf8: ByteArray): Boolean }

    @Synchronized
    private fun nativeInit(c: Context) {
        if (loaded) return
        System.loadLibrary("meego_llm")
        init(c.applicationInfo.nativeLibraryDir)
        loaded = true
    }

    // ---------- Choix du modèle ----------

    private fun prefs(c: Context): SharedPreferences = c.getSharedPreferences("home", Context.MODE_PRIVATE)

    fun memoryGb(c: Context): Double {
        val m = ActivityManager.MemoryInfo()
        c.getSystemService(ActivityManager::class.java).getMemoryInfo(m)
        return m.totalMem / 1e9
    }

    /** Le modèle que ce téléphone fait tourner sans fermer les autres applications. */
    fun advised(c: Context): Int {
        val gb = memoryGb(c)
        return when {
            gb < 5.5 -> 0
            gb < 10.5 -> 1
            gb < 14.5 -> 2
            else -> 3
        }
    }

    /** Trop lourd pour ce téléphone : plus de 30 % de sa mémoire. */
    fun heavy(c: Context, i: Int): Boolean = MODELS[i][3].toInt() > memoryGb(c) * 300

    fun picked(c: Context): Int {
        val i = prefs(c).getInt(PICK, -1)
        return if (i in MODELS.indices) i else advised(c)
    }

    fun pick(c: Context, i: Int) { prefs(c).edit().putInt(PICK, i).apply() }

    fun file(c: Context, i: Int): File = File(File(c.filesDir, "models"), MODELS[i][2])

    fun ready(c: Context): Boolean = file(c, picked(c)).isFile

    fun size(i: Int): String {
        val mb = MODELS[i][3].toInt()
        return if (mb < 1000) "$mb Mo" else String.format(Locale.FRANCE, "%.1f Go", mb / 1000.0)
    }

    fun wifiOnly(c: Context): Boolean = prefs(c).getBoolean(WIFI, true)
    fun setWifiOnly(c: Context, on: Boolean) { prefs(c).edit().putBoolean(WIFI, on).apply() }

    /** Retire les modèles téléchargés autres que celui choisi. */
    fun tidy(c: Context) {
        val all = File(c.filesDir, "models").listFiles() ?: return
        val keep = MODELS[picked(c)][2]
        for (f in all) if (f.name != keep && !(Download.running && f.name.startsWith(keep))) f.delete()
    }

    // ---------- Téléchargement ----------

    fun interface Progress { fun update(done: Long, total: Long, error: String?) }

    /** Un téléchargement à la fois, repris où il s'est arrêté (.part + Range HTTP). */
    object Download {
        @Volatile private var thread: Thread? = null
        @Volatile private var cancel = false
        @Volatile private var listener: Progress? = null
        @Volatile private var done = 0L
        @Volatile private var total = 0L

        val running: Boolean get() = thread != null

        fun listen(p: Progress?) {
            listener = p
            if (p != null && running) p.update(done, total, null)
        }

        fun cancel() { cancel = true }

        /** Null si ça démarre, sinon la raison en français. */
        fun start(c: Context, i: Int): String? {
            if (running) return null
            val cm = c.getSystemService(ConnectivityManager::class.java)
            if (cm.activeNetwork == null) return "Pas de connexion"
            if (wifiOnly(c) && cm.isActiveNetworkMetered)
                return "En attente du Wi-Fi, ou autorise les données mobiles dans Réglages → Apparence → IA locale"
            val out = file(c, i)
            val part = File(out.path + ".part")
            out.parentFile?.mkdirs()
            val need = MODELS[i][3].toLong() * 1_000_000L - part.length() + 200_000_000L
            if ((out.parentFile?.usableSpace ?: 0L) < need)
                return "Pas assez de place, il faut ${size(i)} de libre"
            cancel = false
            val app = c.applicationContext
            val main = Handler(Looper.getMainLooper())
            thread = Thread {
                var error: String? = null
                try {
                    val h = URL("https://huggingface.co/${MODELS[i][1]}/resolve/main/${MODELS[i][2]}")
                        .openConnection() as HttpURLConnection
                    h.connectTimeout = 15_000
                    h.readTimeout = 30_000
                    var from = part.length()
                    if (from > 0) h.setRequestProperty("Range", "bytes=$from-")
                    when (val code = h.responseCode) {
                        200 -> from = 0
                        206 -> Unit
                        else -> throw IOException("HTTP $code")
                    }
                    total = from + h.contentLengthLong
                    done = from
                    h.inputStream.use { input ->
                        FileOutputStream(part, from > 0).use { o ->
                            val buf = ByteArray(1 shl 16)
                            var shown = 0L
                            while (!cancel) {
                                val n = input.read(buf)
                                if (n <= 0) break
                                o.write(buf, 0, n)
                                done += n
                                if (done - shown > total / 200) {
                                    shown = done
                                    val p = listener
                                    val d = done
                                    val t = total
                                    if (p != null) main.post { p.update(d, t, null) }
                                }
                            }
                        }
                    }
                    error = when {
                        cancel -> "Téléchargement arrêté"
                        done < total -> "Téléchargement incomplet, réessaie"
                        !part.renameTo(out) -> "Impossible d'enregistrer le modèle"
                        else -> null
                    }
                } catch (e: IOException) {
                    error = "Téléchargement interrompu, il reprendra où il s'est arrêté"
                }
                val shownError = error
                main.post {
                    thread = null
                    app.stopService(Intent(app, Keep::class.java))
                    if (shownError == null) tidy(app)
                    listener?.update(done, total, shownError)
                }
            }.also { it.start() }
            runCatching {
                if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(Intent(c, Keep::class.java))
                else c.startService(Intent(c, Keep::class.java))
            }
            return null
        }
    }

    /** Tourne pendant le téléchargement, pour qu'Android ne ferme pas Meego Update. */
    class Keep : Service() {
        override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
            val nm = getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(
                    NotificationChannel("ai", "Téléchargement de l'IA", NotificationManager.IMPORTANCE_LOW)
                )
            }
            val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, "ai")
                else @Suppress("DEPRECATION") Notification.Builder(this)
            val notif = builder.setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("Téléchargement de l'IA")
                .setOngoing(true)
                .build()
            if (Build.VERSION.SDK_INT >= 29)
                startForeground(1, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(1, notif)
            if (!Download.running) stopSelf()
            return START_NOT_STICKY
        }

        override fun onBind(intent: Intent?): IBinder? = null
    }

    // ---------- Réponse ----------

    @Volatile private var engine = 0L
    /** Dernier échec de démarrage, affiché dans la conversation pour diagnostiquer. */
    @Volatile var lastError: String? = null
        private set
    private var engineModel = -1
    private var engineCtx = 0
    private val main = Handler(Looper.getMainLooper())
    private val release = Runnable { releaseNow() }

    private fun threads(): Int {
        val n = Runtime.getRuntime().availableProcessors()
        return if (n >= 8) 4 else maxOf(2, n / 2)
    }

    fun isLoaded(): Boolean = engine != 0L

    /** Charge le modèle choisi s'il ne l'est pas ; false s'il ne peut pas. */
    @Synchronized
    fun warm(c: Context): Boolean {
        main.removeCallbacks(release)
        val i = picked(c)
        if (engine != 0L && engineModel == i && engineCtx == ctxSize(c)) return true
        if (!file(c, i).isFile) { lastError = "modèle absent : " + file(c, i).name; return false }
        runCatching { nativeInit(c) }.getOrElse {
            lastError = "bibliothèque native : " + (it.message ?: it.javaClass.simpleName)
            return false
        }
        if (engine != 0L) { free(engine); engine = 0L }
        engine = runCatching { load(file(c, i).path, threads(), ctxSize(c)) }.getOrElse {
            lastError = "chargement du modèle : " + (it.message ?: it.javaClass.simpleName)
            0L
        }
        engineModel = if (engine != 0L) i else -1
        engineCtx = if (engine != 0L) ctxSize(c) else 0
        if (engine == 0L && lastError == null)
            lastError = "llama.cpp n'a pas pu charger " + MODELS[i][0] + " (" + file(c, i).length() / 1_000_000 + " Mo sur le téléphone)"
        if (engine != 0L) lastError = null
        return engine != 0L
    }

    /** Répond au prompt morceau par morceau ; 0, ou code négatif (-2 : trop long). */
    @Synchronized
    fun answer(c: Context, prompt: String, sink: Sink): Int {
        if (!warm(c)) return -1
        try {
            return generate(engine, prompt, MAX_TOKENS, sink)
        } finally {
            main.removeCallbacks(release)
            main.postDelayed(release, IDLE_MS)
        }
    }

    /** Fenêtre fermée : le modèle part bientôt, sauf si une question revient. */
    fun closed() {
        main.removeCallbacks(release)
        main.postDelayed(release, CLOSED_MS)
    }

    private fun releaseNow() {
        Thread {
            synchronized(this) {
                if (main.hasCallbacks(release)) return@Thread
                if (engine != 0L) { free(engine); engine = 0L; engineModel = -1 }
            }
        }.start()
    }

    /** La conversation au format du modèle : ChatML (Qwen sans réflexion, LFM), [INST] pour Ministral. */
    fun prompt(i: Int, system: String, messages: List<Array<String>>): String {
        val b = StringBuilder()
        if (MODELS[i][4] == "mistral") {
            b.append("[SYSTEM_PROMPT]").append(system).append("[/SYSTEM_PROMPT]")
            for (m in messages) {
                if (m[0] == "user") b.append("[INST]").append(m[1]).append("[/INST]")
                else b.append(m[1]).append("</s>")
            }
            return b.toString()
        }
        b.append("<|im_start|>system\n").append(system).append("<|im_end|>\n")
        for (m in messages) b.append("<|im_start|>").append(m[0]).append('\n').append(m[1]).append("<|im_end|>\n")
        b.append("<|im_start|>assistant\n")
        if (MODELS[i][4] == "qwen") b.append("<think>\n\n</think>\n\n")
        return b.toString()
    }
}
