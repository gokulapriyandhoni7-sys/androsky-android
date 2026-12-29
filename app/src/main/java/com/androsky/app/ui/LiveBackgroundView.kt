package com.androsky.app.ui

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import kotlin.math.sin
import kotlin.random.Random

class LiveBackgroundView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var modeState: String = "idle" // idle | listening | thinking | acting
    private var t = 0f

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(18, 96, 165, 250)
        strokeWidth = 1.5f
    }
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bgPaint = Paint()
    private val auraPaint = Paint()

    private data class Particle(var x: Float, var y: Float, val r: Float, val vy: Float, val alpha: Int)

    private val particles = List(28) {
        Particle(
            x = Random.nextFloat(),
            y = Random.nextFloat(),
            r = 2f + Random.nextFloat() * 3.5f,
            vy = 0.0005f + Random.nextFloat() * 0.001f,
            alpha = 45 + Random.nextInt(115)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        t += 0.03f

        val bottomColor = when (modeState) {
            "listening" -> Color.parseColor("#1246B5")
            "acting" -> Color.parseColor("#0D549C")
            else -> Color.parseColor("#0F368D")
        }

        bgPaint.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(Color.parseColor("#030817"), Color.parseColor("#071436"), bottomColor),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // Subtle scrolling cyber grid
        val step = 72f
        val offsetY = (t * 16f) % step
        var x = 0f
        while (x < w) {
            canvas.drawLine(x, 0f, x, h, gridPaint)
            x += step
        }
        var y = offsetY
        while (y < h) {
            canvas.drawLine(0f, y, w, y, gridPaint)
            y += step
        }

        // Pulsing radial aura behind the orb
        val auraRadius = (w * 0.55f) + sin(t * 2.2f) * 24f + if (modeState == "listening") 45f else 0f
        val auraColor = if (modeState == "acting") Color.argb(105, 34, 211, 238) else Color.argb(95, 59, 130, 246)
        auraPaint.shader = RadialGradient(
            w / 2f, h * 0.34f, auraRadius,
            auraColor, Color.TRANSPARENT, Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, auraPaint)

        // Floating luminous particles
        for (p in particles) {
            p.y -= p.vy
            if (p.y < -0.02f) p.y = 1.02f
            particlePaint.color = Color.argb(p.alpha, 147, 197, 253)
            canvas.drawCircle(p.x * w, p.y * h, p.r, particlePaint)
        }

        postInvalidateOnAnimation()
    }
}
