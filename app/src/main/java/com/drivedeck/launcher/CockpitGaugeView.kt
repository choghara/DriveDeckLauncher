package com.drivedeck.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class CockpitGaugeView(
    context: Context,
    private val rpmMode: Boolean
) : View(context) {

    private val cyan = 0xFF63DFFF.toInt()
    private val red = 0xFFFF1838.toInt()
    private val muted = 0xFF657181.toInt()
    private val white = 0xFFF1F4F8.toInt()
    private val silver = 0xFFAEB8C4.toInt()

    private var speed = 0f

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun setSpeed(value: Float) {
        speed = value.coerceIn(0f, 220f)
        invalidate()
    }

    private fun dp(value: Float): Float {
        return value * resources.displayMetrics.density
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val cx = width / 2f
        val cy = height * .53f
        val radius = min(width * .43f, height * .43f)
        val rect = RectF(
            cx - radius,
            cy - radius,
            cx + radius,
            cy + radius
        )

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(7f)
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = 0xFF252D38.toInt()
        canvas.drawArc(rect, 135f, 270f, false, paint)

        paint.strokeWidth = dp(2f)
        paint.color = if (rpmMode) red else cyan
        canvas.drawArc(rect, 135f, 270f, false, paint)

        for (i in 0..20) {
            val angle = Math.toRadians((135f + i * 13.5f).toDouble())
            val inner = radius * .79f
            val outer = radius * .91f
            val x1 = cx + cos(angle).toFloat() * inner
            val y1 = cy + sin(angle).toFloat() * inner
            val x2 = cx + cos(angle).toFloat() * outer
            val y2 = cy + sin(angle).toFloat() * outer

            paint.color = if (i % 5 == 0) silver else muted
            paint.strokeWidth = if (i % 5 == 0) dp(2f) else dp(1f)
            canvas.drawLine(x1, y1, x2, y2, paint)
        }

        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.color = silver
        paint.textSize = dp(10f)
        paint.typeface = android.graphics.Typeface.create(
            "sans-serif-medium",
            android.graphics.Typeface.BOLD
        )

        canvas.drawText(
            if (rpmMode) "ENGINE" else "GPS SPEED",
            cx,
            dp(15f),
            paint
        )

        if (rpmMode) {
            paint.color = red
            paint.textSize = dp(13f)
            canvas.drawText("NO ENGINE", cx, cy - dp(2f), paint)
            canvas.drawText("DATA", cx, cy + dp(15f), paint)
        } else {
            val angle = Math.toRadians((135f + speed / 220f * 270f).toDouble())
            val needleLength = radius * .68f

            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(3f)
            paint.strokeCap = Paint.Cap.ROUND
            paint.color = cyan
            canvas.drawLine(
                cx,
                cy,
                cx + cos(angle).toFloat() * needleLength,
                cy + sin(angle).toFloat() * needleLength,
                paint
            )

            paint.style = Paint.Style.FILL
            paint.color = cyan
            canvas.drawCircle(cx, cy, dp(5f), paint)

            paint.color = white
            paint.textSize = dp(27f)
            canvas.drawText(speed.toInt().toString(), cx, cy + radius * .48f, paint)

            paint.color = silver
            paint.textSize = dp(10f)
            canvas.drawText("km/h", cx, cy + radius * .48f + dp(14f), paint)
        }
    }
}
