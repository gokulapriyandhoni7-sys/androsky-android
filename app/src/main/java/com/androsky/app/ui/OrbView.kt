package com.androsky.app.ui

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import kotlin.math.sin

class OrbView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var modeState: String = "idle" // idle | listening | thinking | acting
    private var t = 0f
    private var blinkTimer = 0
    private var lookY = -8f

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        setShadowLayer(14f, 0f, 0f, Color.argb(230, 255, 255, 255))
    }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        color = Color.argb(140, 191, 219, 254)
    }

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val minDim = minOf(width, height).toFloat()
        if (minDim <= 0f) return

        t += 0.04f
        val pulse = if (modeState == "listening") sin(t * 7f) * 9f else sin(t * 2f) * 4f
        val floatY = sin(t * 1.4f) * 10f
        val r = minDim * 0.30f + pulse
        val centerY = cy + floatY

        // Outer bloom
        paint.shader = RadialGradient(
            cx - r * 0.25f, centerY - r * 0.25f, r * 1.45f,
            intArrayOf(Color.argb(130, 147, 197, 253), Color.argb(90, 37, 99, 235), Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, centerY, r * 1.45f, paint)

        // 3D glass sphere body
        paint.shader = RadialGradient(
            cx - r * 0.35f, centerY - r * 0.35f, r * 1.2f,
            intArrayOf(
                Color.parseColor("#93C5FD"),
                Color.parseColor("#2563EB"),
                Color.parseColor("#071B52"),
                Color.parseColor("#1D4ED8")
            ),
            floatArrayOf(0f, 0.28f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, centerY, r, paint)
        canvas.drawCircle(cx, centerY, r - 2f, rimPaint)

        // Specular crescent reflection
        paint.shader = RadialGradient(
            cx - r * 0.32f, centerY - r * 0.36f, r * 0.48f,
            Color.argb(165, 255, 255, 255), Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx - r * 0.30f, centerY - r * 0.32f, r * 0.48f, paint)
        paint.shader = null

        // Expressive eyes
        blinkTimer++
        val isBlinking = blinkTimer in 155..163
        if (blinkTimer > 163) blinkTimer = 0

        val targetY = when (modeState) {
            "acting" -> r * 0.20f
            "thinking" -> r * 0.08f
            else -> -r * 0.08f
        }
        lookY += (targetY - lookY) * 0.1f

        val eyeW = r * 0.12f
        val eyeH = if (isBlinking) r * 0.04f else r * 0.32f
        val eyeOffsetX = r * 0.22f
        val ey = centerY + lookY

        // Left eye
        canvas.drawRoundRect(
            cx - eyeOffsetX - eyeW / 2f, ey - eyeH / 2f,
            cx - eyeOffsetX + eyeW / 2f, ey + eyeH / 2f,
            eyeW, eyeW, eyePaint
        )

        // Right eye (winks when thinking)
        val rightH = if (modeState == "thinking") r * 0.06f else eyeH
        val rightW = if (modeState == "thinking") r * 0.20f else eyeW
        canvas.drawRoundRect(
            cx + eyeOffsetX - rightW / 2f, ey - rightH / 2f,
            cx + eyeOffsetX + rightW / 2f, ey + rightH / 2f,
            rightW, rightW, eyePaint
        )

        postInvalidateOnAnimation()
    }
}
