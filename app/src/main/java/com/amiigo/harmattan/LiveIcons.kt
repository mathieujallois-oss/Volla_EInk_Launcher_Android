package com.amiigo.harmattan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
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
 * included) and the Maps icon's compass needle points to real (magnetic) north,
 * following the phone's orientation sensor. Only runs while home is on screen
 * ([start]/[stop] from HomeActivity's resume/pause); the bitmaps are regenerated
 * in place on the app entries and only their grid buttons are redrawn.
 */
object LiveIcons : SensorEventListener {

    private val main = Handler(Looper.getMainLooper())
    private var sensors: SensorManager? = null
    private var running = false

    /** Direction the top of the phone faces, degrees clockwise from north; null until the sensor speaks. */
    private var azimuth: Float? = null
    private var lastMapsDrawn = Float.NaN
    private var lastMapsAt = 0L

    // Fallback sensors (no rotation vector): latest accelerometer + magnetometer readings.
    private var gravity: FloatArray? = null
    private var geomagnetic: FloatArray? = null

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            Apps.updateLiveIcons(clock = true, maps = false)
            main.postDelayed(this, 250L)
        }
    }

    fun start(ctx: Context) {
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
        Apps.updateLiveIcons(clock = true, maps = true)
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

    // ---- drawing (the N9 tile: 78/80 squircle, soft top gloss) ----

    private fun tile(size: Int, top: Int, bottom: Int): Pair<Bitmap, Canvas> {
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val i = size / 80f
        val r = RectF(i, i, size - i, size - i)
        val path = Path().apply { addRoundRect(r, r.width() * 0.24f, r.width() * 0.24f, Path.Direction.CW) }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, r.top, 0f, r.bottom, top, bottom, Shader.TileMode.CLAMP)
        }
        c.drawPath(path, fill)
        c.save()
        c.clipPath(path)
        // Gloss: a soft white wash over the top half, as on the blanco artwork.
        val gloss = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, r.top, 0f, r.centerY(), 0x40FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        }
        c.drawRect(r.left, r.top, r.right, r.centerY(), gloss)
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
        c.restore()
        return b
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
        val len = size * 0.34f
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
        val nx = cx + dx * size * 0.40f
        val ny = cy + dy * size * 0.40f
        val fm = label.fontMetrics
        c.drawText("N", nx, ny - (fm.ascent + fm.descent) / 2f, label)
        c.restore()
        return b
    }
}
