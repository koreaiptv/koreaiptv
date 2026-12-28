package com.junghyun.koreatvlauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.sin
import kotlin.random.Random

/**
 * '우리집 홈' 의 황혼(Twilight) 배경.
 *
 * - 짙은 밤빛 세로 그라데이션(#090C14 → #131829)
 * - 화면 아래 지평선의 은은한 호박빛·코럴 글로우(#D97736 / #2E1E24, 낮은 알파)
 * - 천천히 떠다니며 반짝이는 보케/별빛 34개
 *
 * 초당 20프레임(50ms)만 다시 그려 구형 TV 에서도 CPU 부담이 거의 없다.
 * 화면이 백그라운드로 가면 Activity 가 pause()/resume() 로 멈추고 다시 켠다.
 */
class AmbientBackgroundView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bokehPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dimPaint = Paint()

    private var baseShader: Shader? = null
    private var coolShader: Shader? = null
    private var glowShader: Shader? = null

    private var dimLevel = 0
    private var ticking = false
    private var attached = false
    private var paused = false
    private var startMs = 0L

    private class Particle(
        val x: Float,
        val y: Float,
        val radius: Float,
        val vx: Float,
        val vy: Float,
        val alpha: Float,
        val phase: Float,
        val twinkle: Float,
        val color: Int
    )

    private val particles: List<Particle> = buildParticles()

    private val ticker = object : Runnable {
        override fun run() {
            if (!ticking) return
            invalidate()
            postDelayed(this, 50L)
        }
    }

    private fun buildParticles(): List<Particle> {
        val rnd = Random(20261229)
        val palette = intArrayOf(
            Color.parseColor("#F5A65B"),
            Color.parseColor("#F7F4EF"),
            Color.parseColor("#D97736"),
            Color.parseColor("#E8B98A")
        )
        val list = ArrayList<Particle>()
        for (i in 0 until 34) {
            val radiusDp = 1.1f + rnd.nextFloat() * 3.6f
            list.add(
                Particle(
                    x = rnd.nextFloat(),
                    y = 0.16f + rnd.nextFloat() * 0.88f,
                    radius = radiusDp * density,
                    vx = (rnd.nextFloat() - 0.5f) * 0.0032f,
                    vy = 0.0010f + rnd.nextFloat() * 0.0034f,
                    alpha = 0.10f + rnd.nextFloat() * 0.24f,
                    phase = rnd.nextFloat() * 6.2832f,
                    twinkle = 0.35f + rnd.nextFloat() * 0.8f,
                    color = palette[rnd.nextInt(palette.size)]
                )
            )
        }
        return list
    }

    /** 0 = 은은하게, 1 = 어둡게, 2 = 더 어둡게 */
    fun setDimLevel(level: Int) {
        dimLevel = level.coerceIn(0, 2)
        invalidate()
    }

    fun pause() {
        paused = true
        stopTicker()
    }

    fun resume() {
        paused = false
        startTicker()
    }

    private fun startTicker() {
        if (attached && !paused && !ticking) {
            ticking = true
            if (startMs == 0L) startMs = SystemClock.uptimeMillis()
            postDelayed(ticker, 50L)
        }
    }

    private fun stopTicker() {
        ticking = false
        removeCallbacks(ticker)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        startTicker()
    }

    override fun onDetachedFromWindow() {
        attached = false
        stopTicker()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return

        val wf = w.toFloat()
        val hf = h.toFloat()

        // 세로 밤빛 그라데이션
        baseShader = LinearGradient(
            0f, 0f, 0f, hf,
            intArrayOf(
                Color.parseColor("#FF090C14"),
                Color.parseColor("#FF0E1322"),
                Color.parseColor("#FF131829")
            ),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )

        // 왼쪽 위의 아주 옅은 밤하늘 푸른 기운
        coolShader = RadialGradient(
            wf * 0.16f, hf * -0.06f, wf * 0.62f,
            intArrayOf(Color.argb(34, 92, 125, 181), Color.argb(0, 92, 125, 181)),
            null,
            Shader.TileMode.CLAMP
        )

        // 아래 지평선의 은은한 호박빛·코럴 글로우 (가로로 길게 눌러 타원형으로)
        glowShader = RadialGradient(
            wf * 0.5f, hf * 1.0f, wf * 0.78f,
            intArrayOf(
                Color.argb(92, 217, 119, 54),
                Color.argb(52, 46, 30, 36),
                Color.argb(0, 46, 30, 36)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        ).apply {
            setLocalMatrix(Matrix().apply { setScale(1f, 0.5f, wf * 0.5f, hf) })
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        basePaint.shader = baseShader
        canvas.drawRect(0f, 0f, w, h, basePaint)

        coolShader?.let {
            glowPaint.shader = it
            canvas.drawRect(0f, 0f, w, h, glowPaint)
        }
        glowShader?.let {
            glowPaint.shader = it
            canvas.drawRect(0f, 0f, w, h, glowPaint)
        }

        if (startMs == 0L) startMs = SystemClock.uptimeMillis()
        val t = (SystemClock.uptimeMillis() - startMs) / 1000f

        for (p in particles) {
            val px = ((p.x + t * p.vx) % 1f + 1f) % 1f * w
            val py = ((p.y - t * p.vy) % 1f + 1f) % 1f * h
            val tw = 0.68f + 0.32f * sin(t * p.twinkle + p.phase)
            val a = (p.alpha * tw * 255f).toInt().coerceIn(0, 255)

            val r = Color.red(p.color)
            val g = Color.green(p.color)
            val b = Color.blue(p.color)

            // 바깥쪽 옅은 후광
            bokehPaint.color = Color.argb((a * 0.30f).toInt().coerceIn(0, 255), r, g, b)
            canvas.drawCircle(px, py, p.radius * 2.4f, bokehPaint)

            // 중심 별빛
            bokehPaint.color = Color.argb(a, r, g, b)
            canvas.drawCircle(px, py, p.radius, bokehPaint)
        }

        val dimAlpha = when (dimLevel) {
            1 -> 70
            2 -> 128
            else -> 0
        }
        if (dimAlpha > 0) {
            dimPaint.color = Color.argb(dimAlpha, 3, 5, 10)
            canvas.drawRect(0f, 0f, w, h, dimPaint)
        }
    }
}
