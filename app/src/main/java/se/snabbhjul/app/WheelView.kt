package se.snabbhjul.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.animation.OvershootInterpolator
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * Själva hjulet. Ritas i ett genomskinligt helskärmsfönster som inte tar emot
 * tryck; fingrets position skickas hit från fliken via [track].
 *
 * @param k skalfaktor så att hjulet får plats även på smala skärmar.
 */
class WheelView(
    context: Context,
    private val apps: List<ItemCfg>,
    private val icons: List<Bitmap?>,
    k: Float,
) : View(context) {

    private val dp = resources.displayMetrics.density
    private val r1 = 100 * dp * k          // radie till apparna
    private val r2 = 172 * dp * k          // radie till genvägarna
    private val appR = 31 * dp * k
    private val subR = 26 * dp * k
    private val centerR = 50 * dp * k
    private val dead = 44 * dp * k         // mitten = avbryt
    private val subStart = 140 * dp * k    // längre ut än så = välj genväg
    private val spread = 30f               // grader mellan genvägar

    private var cxRaw = 0f
    private var cyRaw = 0f
    private var moved = false
    var activeApp = -1; private set
    var activeSub = -1; private set
    private var subsFor = -1
    private var openT = 0f
    private var subT = 0f
    private val loc = IntArray(2)

    private val dimPaint = Paint().apply { color = Color.rgb(5, 7, 15) }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2 * dp }
    private val emojiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; color = Color.WHITE }
    private val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; color = Color.WHITE; textSize = 12.5f * dp * k
    }
    private val centerBold = Paint(centerPaint).apply { typeface = Typeface.DEFAULT_BOLD }

    private val openAnim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 200
        interpolator = OvershootInterpolator(1.3f)
        addUpdateListener { openT = it.animatedValue as Float; invalidate() }
    }
    private val subAnim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 200
        interpolator = OvershootInterpolator(1.2f)
        addUpdateListener { subT = it.animatedValue as Float; invalidate() }
    }

    fun start(rawCx: Float, rawCy: Float) {
        cxRaw = rawCx; cyRaw = rawCy
        activeApp = -1; activeSub = -1; subsFor = -1; moved = false
        openT = 0f; subT = 0f
        openAnim.start()
    }

    private fun appAngle(i: Int) = -90f + i * 360f / apps.size
    private fun subAngle(a: Int, k: Int, n: Int) = appAngle(a) + (k - (n - 1) / 2f) * spread
    private fun angDiff(a: Float, b: Float) = abs(((a - b) % 360f + 540f) % 360f - 180f)
    private fun nearestApp(ang: Float) = apps.indices.minBy { angDiff(ang, appAngle(it)) }

    /** Fingrets position i skärmkoordinater. */
    fun track(rawX: Float, rawY: Float) {
        val dx = rawX - cxRaw
        val dy = rawY - cyRaw
        val dist = hypot(dx, dy)
        val ang = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
        moved = true

        var newApp = activeApp
        var newSub = -1
        when {
            dist < dead -> newApp = -1
            dist < subStart || activeApp < 0 -> newApp = nearestApp(ang)
            else -> {
                val n = apps[activeApp].shortcuts.size
                val best = (0 until n).minByOrNull { angDiff(ang, subAngle(activeApp, it, n)) }
                if (best != null && angDiff(ang, subAngle(activeApp, best, n)) < spread) newSub = best
                else newApp = nearestApp(ang) // drog långt åt fel håll: byt app
            }
        }

        if (newApp != activeApp || newSub != activeSub) {
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        activeApp = newApp
        activeSub = newSub
        if (activeApp != subsFor) {
            subsFor = activeApp
            subT = 0f
            if (activeApp >= 0) subAnim.start() else subAnim.cancel()
        }
        invalidate()
    }

    override fun onDetachedFromWindow() {
        openAnim.cancel(); subAnim.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(c: Canvas) {
        getLocationOnScreen(loc)
        val cx = cxRaw - loc[0]
        val cy = cyRaw - loc[1]
        val o = openT.coerceIn(0f, 1f)

        dimPaint.alpha = (115 * o).toInt()
        c.drawPaint(dimPaint)

        // Genvägar (bakom apparna)
        if (subsFor >= 0) {
            val app = apps[subsFor]
            val n = app.shortcuts.size
            val base = Math.toRadians(appAngle(subsFor).toDouble())
            val fromX = (cos(base) * r1).toFloat()
            val fromY = (sin(base) * r1).toFloat()
            app.shortcuts.forEachIndexed { k, s ->
                val a = Math.toRadians(subAngle(subsFor, k, n).toDouble())
                val x = cx + fromX + ((cos(a) * r2).toFloat() - fromX) * subT
                val y = cy + fromY + ((sin(a) * r2).toFloat() - fromY) * subT
                bubble(c, x, y, subR * (0.3f + 0.7f * subT), s.emoji, s.label, null,
                    active = k == activeSub, sub = true, alpha = subT.coerceIn(0f, 1f))
            }
        }

        // Apparna
        apps.forEachIndexed { i, app ->
            val a = Math.toRadians(appAngle(i).toDouble())
            val x = cx + (cos(a) * r1).toFloat() * openT
            val y = cy + (sin(a) * r1).toFloat() * openT
            val scale = (0.2f + 0.8f * openT) * (if (i == activeApp) 1.12f else 1f)
            bubble(c, x, y, appR * scale, app.emoji, app.label, icons.getOrNull(i),
                active = i == activeApp, sub = false, alpha = o)
        }

        // Mitten
        fill.color = Color.rgb(20, 24, 40); fill.alpha = (217 * o).toInt()
        c.drawCircle(cx, cy, centerR * openT, fill)
        stroke.color = Color.WHITE; stroke.alpha = (46 * o).toInt()
        c.drawCircle(cx, cy, centerR * openT, stroke)

        val (line1, line2, boldSecond) = when {
            activeApp < 0 && moved -> Triple("Släpp =", "avbryt", false)
            activeApp < 0 -> Triple("Dra mot", "en app", false)
            activeSub < 0 -> Triple(apps[activeApp].label, "dra ut för mer", false)
            else -> Triple(apps[activeApp].label, "→ " + apps[activeApp].shortcuts[activeSub].label, true)
        }
        val p1 = if (activeApp >= 0 && !boldSecond) centerBold else centerPaint
        val p2 = if (boldSecond) centerBold else centerPaint
        p1.alpha = (255 * o).toInt(); p2.alpha = (255 * o).toInt()
        val lh = centerPaint.textSize * 1.25f
        c.drawText(line1, cx, cy - lh * 0.15f, fit(p1, line1, centerR * 1.75f))
        c.drawText(line2, cx, cy + lh * 0.95f, fit(p2, line2, centerR * 1.75f))
    }

    private val tmp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val iconRect = RectF()
    /** Krymper texten om den inte får plats på [maxW] pixlar. */
    private fun fit(p: Paint, text: String, maxW: Float): Paint {
        tmp.set(p)
        val w = tmp.measureText(text)
        if (w > maxW) tmp.textSize = tmp.textSize * maxW / w
        return tmp
    }

    private fun bubble(
        c: Canvas, x: Float, y: Float, r: Float, emoji: String, label: String, icon: Bitmap?,
        active: Boolean, sub: Boolean, alpha: Float,
    ) {
        val a = (alpha * 255).toInt().coerceIn(0, 255)
        fill.color = when {
            active && sub -> Color.rgb(255, 138, 61)
            active -> Color.rgb(91, 124, 255)
            sub -> Color.rgb(50, 58, 96)
            else -> Color.rgb(35, 40, 64)
        }
        fill.alpha = if (active) a else (a * 0.93f).toInt()
        c.drawCircle(x, y, r, fill)
        stroke.color = Color.WHITE
        stroke.alpha = if (active) a else (a * 0.16f).toInt()
        c.drawCircle(x, y, r, stroke)

        if (icon != null) {
            val s = r * 0.9f
            iconRect.set(x - s / 2, y - r * 0.64f, x + s / 2, y - r * 0.64f + s)
            iconPaint.alpha = a
            c.drawBitmap(icon, null, iconRect, iconPaint)
        } else {
            emojiPaint.textSize = r * 0.72f
            emojiPaint.alpha = a
            c.drawText(emoji.ifEmpty { "❔" }, x, y + r * 0.12f, emojiPaint)
        }

        labelPaint.textSize = r * 0.31f
        labelPaint.alpha = a
        val w = labelPaint.measureText(label)
        val maxW = r * 1.7f
        if (w > maxW) labelPaint.textSize = labelPaint.textSize * maxW / w
        c.drawText(label, x, y + r * 0.6f, labelPaint)
    }

    companion object {
        /** Hur långt ut från mitten hjulet når, i dp (utan skalning). */
        const val REACH_DP = 204f

        fun scaleFor(context: Context): Float {
            val m = context.resources.displayMetrics
            val half = min(m.widthPixels, m.heightPixels) / 2f - 6 * m.density
            return min(1f, half / (REACH_DP * m.density))
        }
    }
}
