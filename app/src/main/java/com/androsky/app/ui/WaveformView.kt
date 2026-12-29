package com.androsky.app.ui

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.sin

class WaveformView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var modeState: String = "idle"
    private var t = 0f
    private val path = Path()
    private val paints = listOf(
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 5f; color = Color.argb(195, 96, 165, 250)
        },
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 3.5f; color = Color.argb(145, 34, 211, 238)
        },
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 2.5f; color = Color.argb(115, 191, 219, 254)
        }
    )

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        t += 0.08f
        val amp = when (modeState) {
            "listening" -> h * 0.36f
            "acting" -> h * 0.24f
            "thinking" -> h * 0.16f
            else -> h * 0.09f
        }
        val freqs = floatArrayOf(0.022f, 0.032f, 0.018f)
        val phases = floatArrayOf(0f, 1.5f, 3.0f)

        for (i in paints.indices) {
            path.reset()
            var x = 0f
            while (x <= w) {
                val env = sin((x / w) * PI).toFloat()
                val y = h / 2f + sin(x * freqs[i] + t * 2.1f + phases[i]) * amp * env
                if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                x += 6f
            }
            canvas.drawPath(path, paints[i])
        }

        postInvalidateOnAnimation()
    }
}
