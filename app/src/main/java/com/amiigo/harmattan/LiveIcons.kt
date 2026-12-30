package com.amiigo.harmattan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Live N9 icons: the Clock icon's hands show the real time (orange second hand
 * included), the Maps icon's compass needle points to real (magnetic) north,
 * following the phone's orientation sensor, and the Calendar icon shows the
 * real day of the month. All three are cut with the alpha silhouette of an
 * original N9 icon, so their outline is exactly the other icons' outline.
 * Only runs while home is on screen ([start]/[stop] from HomeActivity's
 * resume/pause); the bitmaps are regenerated in place on the app entries and
 * only their grid buttons are redrawn.
 */
object LiveIcons : SensorEventListener {

    private val main = Handler(Looper.getMainLooper())
    private var sensors: SensorManager? = null
    private var running = false

    /** Direction the top of the phone faces, degrees clockwise from north; null until the sensor speaks. */
    private var azimuth: Float? = null
    private var lastMapsDrawn = Float.NaN
    private var lastMapsAt = 0L
    private var lastCalendarDay = -1

    /** For the exact N9 silhouette (see [exactShape]); set by [init]/[start]. */
    private var appContext: Context? = null
    private val shapeCache = HashMap<Int, Bitmap>()

    fun init(ctx: Context) {
        appContext = ctx.applicationContext
    }

    // Fallback sensors (no rotation vector): latest accelerometer + magnetometer readings.
    private var gravity: FloatArray? = null
    private var geomagnetic: FloatArray? = null

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            val day = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)
            val dayChanged = day != lastCalendarDay
            if (dayChanged) lastCalendarDay = day
            Apps.updateLiveIcons(clock = true, maps = false, calendar = dayChanged)
            main.postDelayed(this, 250L)
        }
    }

    fun start(ctx: Context) {
        init(ctx)
        if (running) return
        running = true
        val sm = ctx.getSystemService(SensorManager::class.java)
        sensors = sm
        if (sm != null) {
            val rotation = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            if (rotation != null) {
                sm.registerListener(this, rotation, SensorManager.SENSOR_DELAY_UI)
            } else {
                sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
                sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
            }
        }
        lastCalendarDay = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)
        Apps.updateLiveIcons(clock = true, maps = true, calendar = true)
        main.removeCallbacks(tick)
        main.postDelayed(tick, 250L)
    }

    fun stop() {
        running = false
        main.removeCallbacks(tick)
        sensors?.unregisterListener(this)
        sensors = null
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onSensorChanged(e: SensorEvent) {
        val matrix = FloatArray(9)
        val ok = when (e.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(matrix, e.values); true
            }
            Sensor.TYPE_ACCELEROMETER -> { gravity = e.values.clone(); false }
            Sensor.TYPE_MAGNETIC_FIELD -> { geomagnetic = e.values.clone(); false }
            else -> false
        }
        val have = if (ok) true else {
            val g = gravity; val m = geomagnetic
            g != null && m != null && SensorManager.getRotationMatrix(matrix, null, g, m)
        }
        if (!have) return
        val orientation = FloatArray(3)
        SensorManager.getOrientation(matrix, orientation)
        // Held upright (reading the screen), the flat azimuth swings wildly: remap so the
        // heading is taken around the axis pointing out of the screen instead.
        val pitch = Math.toDegrees(orientation[1].toDouble())
        val heading = if (abs(pitch) > 55.0) {
            val remapped = FloatArray(9)
            if (SensorManager.remapCoordinateSystem(matrix, SensorManager.AXIS_X, SensorManager.AXIS_Z, remapped)) {
                val o2 = FloatArray(3)
                SensorManager.getOrientation(remapped, o2)
                Math.toDegrees(o2[0].toDouble())
            } else Math.toDegrees(orientation[0].toDouble())
        } else Math.toDegrees(orientation[0].toDouble())
        val target = ((heading % 360.0) + 360.0) % 360.0
        val current = azimuth
        azimuth = if (current == null) target.toFloat() else {
            // Circular low-pass so the needle glides instead of jittering.
            var diff = (target - current) % 360.0
            if (diff > 180.0) diff -= 360.0
            if (diff < -180.0) diff += 360.0
            (((current + diff * 0.25) % 360.0) + 360.0).toFloat() % 360f
        }
        val now = android.os.SystemClock.uptimeMillis()
        val a = azimuth ?: return
        var moved = abs(a - lastMapsDrawn) % 360f
        if (moved > 180f) moved = 360f - moved
        if ((lastMapsDrawn.isNaN() || moved >= 1.5f) && now - lastMapsAt >= 120L) {
            lastMapsDrawn = a
            lastMapsAt = now
            Apps.updateLiveIcons(clock = false, maps = true)
        }
    }

    // ---- drawing (exact original N9 silhouette, soft top gloss) ----

    /**
     * The alpha silhouette shared by the original N9 app icons (Contacts is the
     * reference), scaled to [size]. Cutting the live icons with it — instead of
     * an approximated rounded rectangle — gives Clock, Maps and Calendar
     * exactly the same outline, inset and corner curve as every other icon.
     */
    private fun exactShape(size: Int): Bitmap? {
        val ctx = appContext ?: return null
        return synchronized(shapeCache) {
            shapeCache.getOrPut(size) {
                val reference = N9.bitmap(ctx, R.drawable.n9_app_contacts)
                if (reference.width == size && reference.height == size) reference
                else Bitmap.createScaledBitmap(reference, size, size, true)
            }
        }
    }

    /**
     * Cut [b] to the exact N9 icon silhouette, through the same mask path as
     * every other shaped icon (Apps.applyMask): draw the reference icon, then
     * keep the live artwork only where its alpha is (SRC_IN). The previous
     * DST_IN cut with an extractAlpha() bitmap left the tile square and
     * full-bleed on the phone. Without a context, fall back to the same
     * inset squircle instead of ever returning a square tile.
     */
    private fun finish(b: Bitmap): Bitmap {
        val size = b.width
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val oc = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val shape = exactShape(size)
        if (shape != null) {
            oc.drawBitmap(shape, null, Rect(0, 0, size, size), paint)
        } else {
            val inset = size / 80f
            val rect = RectF(inset, inset, size - inset, size - inset)
            paint.color = Color.BLACK
            oc.drawRoundRect(rect, rect.width() * 0.24f, rect.width() * 0.24f, paint)
            paint.color = Color.WHITE
        }
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        oc.drawBitmap(b, 0f, 0f, paint)
        return out
    }

    private fun tile(size: Int, top: Int, bottom: Int): Pair<Bitmap, Canvas> {
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, size.toFloat(), top, bottom, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), fill)
        // Gloss: a soft white wash over the top half, as on the blanco artwork,
        // and a gentle shade at the foot so the tile keeps its bevelled depth.
        val gloss = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, size / 2f, 0x40FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, size.toFloat(), size / 2f, gloss)
        val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, size * 0.72f, 0f, size.toFloat(), 0x00000000, 0x26000000, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, size * 0.72f, size.toFloat(), size.toFloat(), shade)
        return b to c
    }

    private fun hand(c: Canvas, cx: Float, cy: Float, degrees: Double, length: Float, tail: Float, width: Float, color: Int) {
        val rad = Math.toRadians(degrees - 90.0)
        val dx = cos(rad).toFloat(); val dy = sin(rad).toFloat()
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; strokeWidth = width; strokeCap = Paint.Cap.ROUND; style = Paint.Style.STROKE
        }
        c.drawLine(cx - dx * tail, cy - dy * tail, cx + dx * length, cy + dy * length, p)
    }

    /** The Clock icon with the real time on its hands. */
    fun clockIcon(size: Int): Bitmap {
        val (b, c) = tile(size, Color.WHITE, 0xFFBDBDC0.toInt())
        val cx = size / 2f; val cy = size / 2f
        val now = Calendar.getInstance()
        val ms = now.get(Calendar.MILLISECOND)
        val s = now.get(Calendar.SECOND) + ms / 1000.0
        val m = now.get(Calendar.MINUTE) + s / 60.0
        val h = (now.get(Calendar.HOUR) % 12) + m / 60.0
        // Soft shadow under the hands, like the original artwork.
        c.save(); c.translate(size * 0.008f, size * 0.012f)
        hand(c, cx, cy, h * 30.0, size * 0.27f, size * 0.03f, size * 0.058f, 0x33000000)
        hand(c, cx, cy, m * 6.0, size * 0.37f, size * 0.03f, size * 0.048f, 0x33000000)
        c.restore()
        hand(c, cx, cy, h * 30.0, size * 0.27f, size * 0.03f, size * 0.058f, 0xFF111111.toInt())
        hand(c, cx, cy, m * 6.0, size * 0.37f, size * 0.03f, size * 0.048f, 0xFF111111.toInt())
        hand(c, cx, cy, s * 6.0, size * 0.40f, size * 0.11f, size * 0.018f, 0xFFF26522.toInt())
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF111111.toInt() }
        c.drawCircle(cx, cy, size * 0.032f, dot)
        dot.color = 0xFFF26522.toInt()
        c.drawCircle(cx, cy, size * 0.016f, dot)
        return finish(b)
    }

    /** The Maps icon with its needle pointing to real north for the phone's current heading. */
    fun mapsIcon(size: Int): Bitmap {
        val (b, c) = tile(size, 0xFF64B400.toInt(), 0xFF336500.toInt())
        val cx = size / 2f; val cy = size / 2f
        // Needle angle on screen: north is straight up when the phone faces north.
        val north = -(azimuth ?: 0f).toDouble()
        val rad = Math.toRadians(north - 90.0)
        val dx = cos(rad).toFloat(); val dy = sin(rad).toFloat()
        val px = -dy; val py = dx // perpendicular
        val len = size * 0.315f
        val halfW = size * 0.085f
        fun needle(sign: Float, color: Int) {
            val tipX = cx + dx * len * sign; val tipY = cy + dy * len * sign
            val path = Path().apply {
                moveTo(tipX, tipY)
                lineTo(cx + px * halfW, cy + py * halfW)
                lineTo(cx - px * halfW, cy - py * halfW)
                close()
            }
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
            c.drawPath(path, p)
        }
        // Shadow, then the white south half and the red north half.
        c.save(); c.translate(size * 0.01f, size * 0.014f)
        needle(1f, 0x33000000); needle(-1f, 0x33000000)
        c.restore()
        needle(-1f, 0xFFF2F2F2.toInt())
        needle(1f, 0xFFF80D01.toInt())
        // Centre cap.
        val cap = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE8E8E8.toInt() }
        c.drawCircle(cx, cy, size * 0.055f, cap)
        cap.color = 0xFFB9B9B9.toInt()
        c.drawCircle(cx, cy, size * 0.028f, cap)
        // "N" rides with the needle, upright for reading, just short of the red tip.
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = size * 0.17f; typeface = N9.bold; textAlign = Paint.Align.CENTER
            setShadowLayer(size * 0.012f, 0f, size * 0.008f, 0x66000000)
        }
        val nx = cx + dx * size * 0.385f
        val ny = cy + dy * size * 0.385f
        val fm = label.fontMetrics
        c.drawText("N", nx, ny - (fm.ascent + fm.descent) / 2f, label)
        return finish(b)
    }

    /** The Calendar icon with the real day of the month, in the exact N9 shape. */
    fun calendarIcon(size: Int, day: Int = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)): Bitmap {
        val (b, c) = tile(size, Color.WHITE, 0xFFC9C9CC.toInt())
        // Orange header band, as on the original artwork.
        val header = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, size * 0.24f, 0xFFFF7A1A.toInt(), 0xFFF26522.toInt(), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, size.toFloat(), size * 0.24f, header)
        val gloss = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, size * 0.24f, 0x38FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, size.toFloat(), size * 0.24f, gloss)
        // The two binder holes.
        val hole = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF9E3D08.toInt() }
        val holeLight = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66FFFFFF }
        for (x in floatArrayOf(size * 0.34f, size * 0.66f)) {
            c.drawCircle(x, size * 0.125f, size * 0.026f, hole)
            c.drawCircle(x, size * 0.137f, size * 0.026f, holeLight)
            c.drawCircle(x, size * 0.125f, size * 0.020f, hole)
        }
        // Page curl shading at the lower right, kept inside the silhouette.
        val curl = Path().apply {
            moveTo(size * 0.72f, size.toFloat())
            quadTo(size * 0.86f, size * 0.88f, size.toFloat(), size * 0.70f)
            lineTo(size.toFloat(), size.toFloat())
            close()
        }
        val curlPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(size * 0.72f, size.toFloat(), size.toFloat(), size * 0.70f,
                0x00000000, 0x38000000, Shader.TileMode.CLAMP)
        }
        c.drawPath(curl, curlPaint)
        // The real day, big and orange like the original numbered artwork.
        val text = day.toString()
        val number = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF26522.toInt()
            typeface = N9.bold
            textAlign = Paint.Align.CENTER
            textSize = size * if (text.length == 1) 0.58f else 0.50f
            setShadowLayer(size * 0.008f, 0f, size * 0.006f, 0x22000000)
        }
        val fm = number.fontMetrics
        val cy = size * 0.605f
        c.drawText(text, size / 2f, cy - (fm.ascent + fm.descent) / 2f, number)
        return finish(b)
    }
}
