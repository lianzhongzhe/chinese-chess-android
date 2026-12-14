package com.stephen.chess

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.exp

// 评估分对比条：上方文字 + 下方红黑占比条
class AdvBarView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    var diff: Int = 0
        set(value) {
            field = value
            invalidate()
        }
    var label: String = "评估"
        set(value) {
            field = value
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#6B6157")
        textSize = 13f * density
        textAlign = Paint.Align.CENTER
    }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#DDD5C8")
        style = Paint.Style.FILL
    }
    private val redPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#C0392B")
        style = Paint.Style.FILL
    }
    private val clipPath = Path()
    private val rect = RectF()

    private fun textOf(): String {
        val d = diff
        return when {
            kotlin.math.abs(d) < 25 -> "均势 · 评估 0"
            d > 0 -> "红方优势 +$d · $label"
            else -> "黑方优势 +${-d} · $label"
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        if (w <= 0f) return
        // 文字
        val fm = textPaint.fontMetrics
        val textBaseline = 14f * density - (fm.ascent + fm.descent) / 2f
        canvas.drawText(textOf(), w / 2f, textBaseline, textPaint)
        // 条
        val barTop = 26f * density
        val barH = 6f * density
        val radius = barH / 2f
        rect.set(0f, barTop, w, barTop + barH)
        trackPaint.let { canvas.drawRoundRect(rect, radius, radius, it) }
        val redPct = (100.0 / (1.0 + exp(-diff / 400.0))).toFloat()
        val redW = w * redPct / 100f
        if (redW > 0f) {
            clipPath.reset()
            clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clipPath)
            canvas.drawRect(0f, barTop, redW, barTop + barH, redPaint)
            canvas.restore()
        }
    }
}
