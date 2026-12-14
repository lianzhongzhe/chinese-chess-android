package com.stephen.chess

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

class ChessView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    var board: IntArray = IntArray(90)
    var selected: Int = -1
    var targets: IntArray = IntArray(0)
    var lastMove: Int = 0
    var onCellTap: ((Int) -> Unit)? = null

    private var scale = 0f
    private var cell = 0f
    private var margin = 0f
    private var ox = 0f
    private var oy = 0f

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E8C88F")
        style = Paint.Style.FILL
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#7A5C33")
        style = Paint.Style.STROKE
    }
    private val riverPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#7A5C33")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("serif", Typeface.NORMAL)
    }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(89, 240, 200, 60) // rgba(240,200,60,.35)
        style = Paint.Style.FILL
    }
    private val selectedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E67E22")
        style = Paint.Style.STROKE
    }
    private val pieceFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FDF6E3")
        style = Paint.Style.FILL
    }
    private val pieceShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(46, 0, 0, 0)
        style = Paint.Style.FILL
    }
    private val pieceStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val pieceText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("serif", Typeface.BOLD)
    }
    private val targetDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(217, 60, 120, 60) // rgba(60,120,60,.85)
        style = Paint.Style.FILL
    }
    private val targetRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(230, 192, 57, 43) // rgba(192,57,43,.9)
        style = Paint.Style.STROKE
    }
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(166, 52, 110, 210) // rgba(52,110,210,.65)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val arrowFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(166, 52, 110, 210)
        style = Paint.Style.FILL
    }

    private fun updateGeom() {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        scale = min(w / 528f, h / 584f)
        cell = 56f * scale
        margin = 40f * scale
        ox = (w - (8f * cell + 2f * margin)) / 2f
        oy = (h - (9f * cell + 2f * margin)) / 2f
    }

    private fun px(idx: Int): Float = ox + margin + (idx % 9) * cell
    private fun py(idx: Int): Float = oy + margin + (idx / 9) * cell

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        updateGeom()
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), 16f, 16f, bgPaint)
        if (cell <= 0f) return

        // 网格
        linePaint.strokeWidth = 1.5f * scale
        val x0 = ox + margin
        val y0 = oy + margin
        val x8 = x0 + 8f * cell
        val y9 = y0 + 9f * cell
        for (r in 0..9) {
            canvas.drawLine(x0, y0 + r * cell, x8, y0 + r * cell, linePaint)
        }
        for (c in 0..8) {
            val x = x0 + c * cell
            if (c == 0 || c == 8) {
                canvas.drawLine(x, y0, x, y9, linePaint)
            } else {
                canvas.drawLine(x, y0, x, y0 + 4f * cell, linePaint)
                canvas.drawLine(x, y0 + 5f * cell, x, y9, linePaint)
            }
        }
        // 九宫斜线
        canvas.drawLine(x0 + 3 * cell, y0, x0 + 5 * cell, y0 + 2 * cell, linePaint)
        canvas.drawLine(x0 + 5 * cell, y0, x0 + 3 * cell, y0 + 2 * cell, linePaint)
        canvas.drawLine(x0 + 3 * cell, y0 + 7 * cell, x0 + 5 * cell, y9, linePaint)
        canvas.drawLine(x0 + 5 * cell, y0 + 7 * cell, x0 + 3 * cell, y9, linePaint)
        // 外框加粗
        linePaint.strokeWidth = 3f * scale
        canvas.drawRect(x0 - 6 * scale, y0 - 6 * scale, x8 + 6 * scale, y9 + 6 * scale, linePaint)
        linePaint.strokeWidth = 1.5f * scale

        // 楚河汉界
        riverPaint.textSize = 28f * scale
        val fmRiver = riverPaint.fontMetrics
        val baselineRiver = y0 + 4.5f * cell - (fmRiver.ascent + fmRiver.descent) / 2f
        canvas.drawText("楚 河", x0 + 2 * cell, baselineRiver, riverPaint)
        canvas.drawText("汉 界", x0 + 6 * cell, baselineRiver, riverPaint)

        // 上一步高亮
        if (lastMove != 0) {
            val s = SRC(lastMove)
            val d = DST(lastMove)
            canvas.drawCircle(px(s), py(s), 26f * scale, highlightPaint)
            canvas.drawCircle(px(d), py(d), 26f * scale, highlightPaint)
        }
        // 选中环
        if (selected >= 0) {
            selectedPaint.strokeWidth = 3f * scale
            canvas.drawCircle(px(selected), py(selected), 27f * scale, selectedPaint)
        }
        // 棋子
        for (i in 0 until 90) {
            val p = board[i]
            if (p != 0) drawPiece(canvas, px(i), py(i), p)
        }
        // 合法落点
        for (d in targets) {
            val x = px(d)
            val y = py(d)
            if (board[d] != 0) {
                targetRingPaint.strokeWidth = 2.5f * scale
                canvas.drawCircle(x, y, 28f * scale, targetRingPaint)
            } else {
                canvas.drawCircle(x, y, 7f * scale, targetDotPaint)
            }
        }
        // 落子痕迹箭头
        if (lastMove != 0) drawArrow(canvas, SRC(lastMove), DST(lastMove))
    }

    private fun drawPiece(canvas: Canvas, x: Float, y: Float, p: Int) {
        val red = (p and COLOR_RED) != 0
        val r = 24f * scale
        canvas.drawCircle(x + 1.5f * scale, y + 2.5f * scale, r, pieceShadow)
        canvas.drawCircle(x, y, r, pieceFill)
        val color = if (red) Color.parseColor("#C0392B") else Color.parseColor("#2C2C2C")
        pieceStroke.color = color
        pieceStroke.strokeWidth = 2.5f * scale
        canvas.drawCircle(x, y, r, pieceStroke)
        pieceStroke.strokeWidth = 1f * scale
        canvas.drawCircle(x, y, r - 4f * scale, pieceStroke)

        val ch = PIECE_CHAR[p]
        if (ch != 0) {
            pieceText.color = color
            pieceText.textSize = 26f * scale
            val fm = pieceText.fontMetrics
            val baseline = y - (fm.ascent + fm.descent) / 2f
            canvas.drawText(ch.toChar().toString(), x, baseline, pieceText)
        }
    }

    private fun drawArrow(canvas: Canvas, src: Int, dst: Int) {
        val ax = px(src)
        val ay = py(src)
        val bx = px(dst)
        val by = py(dst)
        val dx = bx - ax
        val dy = by - ay
        val len = hypot(dx, dy)
        if (len <= 1f) return
        val ux = dx / len
        val uy = dy / len
        val r = 26f * scale
        val ex = bx - ux * r
        val ey = by - uy * r
        val sx = ax + ux * r
        val sy = ay + uy * r
        arrowPaint.strokeWidth = 5f * scale
        canvas.drawLine(sx, sy, ex, ey, arrowPaint)
        val k = 10f * scale
        val w = 5f * scale
        val path = Path()
        path.moveTo(ex + ux * k, ey + uy * k)
        path.lineTo(ex - uy * w - ux * 4 * scale, ey + ux * w - uy * 4 * scale)
        path.lineTo(ex + uy * w - ux * 4 * scale, ey - ux * w - uy * 4 * scale)
        path.close()
        canvas.drawPath(path, arrowFillPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) {
            updateGeom()
            if (cell > 0f) {
                val c = Math.round((event.x - ox - margin) / cell)
                val r = Math.round((event.y - oy - margin) / cell)
                if (c in 0..8 && r in 0..9) {
                    val tx = ox + margin + c * cell
                    val ty = oy + margin + r * cell
                    if (abs(event.x - tx) <= cell * 0.48f && abs(event.y - ty) <= cell * 0.48f) {
                        performClick()
                        onCellTap?.invoke(r * 9 + c)
                    }
                }
            }
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
