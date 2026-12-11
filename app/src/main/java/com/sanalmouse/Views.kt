package com.sanalmouse

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.hypot

/** Tam ekran katmanda fare okunu çizer. */
class CursorView(ctx: Context, private val svc: MouseService) : View(ctx) {
    var clicking = false
    private val loc = IntArray(2)
    private val d = resources.displayMetrics.density
    private val s = d * 1.4f

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.BLACK
        strokeWidth = 1.6f * d
        strokeJoin = Paint.Join.ROUND
    }
    // Klasik ok imleci; ucu (0,0)
    private val arrow = Path().apply {
        moveTo(0f, 0f)
        lineTo(0f, 17f * s)
        lineTo(4f * s, 13f * s)
        lineTo(7f * s, 20f * s)
        lineTo(9.5f * s, 19f * s)
        lineTo(6.5f * s, 12f * s)
        lineTo(12f * s, 12f * s)
        close()
    }

    override fun onDraw(canvas: Canvas) {
        getLocationOnScreen(loc)
        canvas.save()
        canvas.translate(svc.cx - loc[0], svc.cy - loc[1])
        fill.color = if (clicking) 0xFF4FC3F7.toInt() else Color.WHITE
        canvas.drawPath(arrow, fill)
        canvas.drawPath(arrow, stroke)
        canvas.restore()
    }
}

/**
 * Laptop touchpad'i gibi:
 *  - 1 parmak kaydır  → imleci taşı
 *  - 1 parmak dokun   → sol tık
 *  - 2 parmak dokun   → sağ tık
 *  - 2 parmak kaydır  → sayfa kaydır (parmak kalkınca uygulanır)
 */
@SuppressLint("ViewConstructor")
class TouchpadView(ctx: Context, private val svc: MouseService) : View(ctx) {
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    private var lastX = 0f
    private var lastY = 0f
    private var downTime = 0L
    private var travel = 0f
    private var maxPointers = 1
    private var multi = false
    private var scrollDx = 0f
    private var scrollDy = 0f

    private fun avgX(e: MotionEvent): Float {
        var s = 0f; for (i in 0 until e.pointerCount) s += e.getX(i); return s / e.pointerCount
    }
    private fun avgY(e: MotionEvent): Float {
        var s = 0f; for (i in 0 until e.pointerCount) s += e.getY(i); return s / e.pointerCount
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                svc.onPadTouchStart()
                lastX = e.x; lastY = e.y
                downTime = SystemClock.uptimeMillis()
                travel = 0f; maxPointers = 1; multi = false
                scrollDx = 0f; scrollDy = 0f
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                maxPointers = maxOf(maxPointers, e.pointerCount)
                multi = true
                lastX = avgX(e); lastY = avgY(e)
            }
            MotionEvent.ACTION_MOVE -> {
                if (multi) {
                    val x = avgX(e); val y = avgY(e)
                    scrollDx += x - lastX; scrollDy += y - lastY
                    travel += hypot(x - lastX, y - lastY)
                    lastX = x; lastY = y
                } else {
                    val dx = e.x - lastX; val dy = e.y - lastY
                    lastX = e.x; lastY = e.y
                    travel += hypot(dx, dy)
                    if (travel > slop) svc.moveCursor(dx, dy)
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                // kalan parmaklara göre referansı güncelle (zıplamayı önler)
                val up = e.actionIndex
                var sx = 0f; var sy = 0f; var n = 0
                for (i in 0 until e.pointerCount) if (i != up) { sx += e.getX(i); sy += e.getY(i); n++ }
                if (n > 0) { lastX = sx / n; lastY = sy / n }
            }
            MotionEvent.ACTION_UP -> {
                val dur = SystemClock.uptimeMillis() - downTime
                val isTap = travel < slop * 1.5f && dur < 300
                if (isTap) {
                    if (maxPointers >= 2) svc.rightClick() else svc.leftClick()
                } else if (multi) {
                    svc.scroll(scrollDx, scrollDy)
                }
                svc.onPadTouchEnd()
            }
            MotionEvent.ACTION_CANCEL -> svc.onPadTouchEnd()
        }
        return true
    }
}

/** Sağdaki dikey şerit: fare tekerleği gibi kaydırma. */
@SuppressLint("ViewConstructor")
class ScrollStripView(ctx: Context, private val svc: MouseService) : View(ctx) {
    private var startY = 0f
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x88FFFFFF.toInt() }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val r = 2.5f * resources.displayMetrics.density
        for (i in 1..5) canvas.drawCircle(cx, height * i / 6f, r, dot)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startY = e.y
                alpha = 0.6f
            }
            MotionEvent.ACTION_UP -> {
                alpha = 1f
                svc.scroll(0f, e.y - startY)
            }
            MotionEvent.ACTION_CANCEL -> alpha = 1f
        }
        return true
    }
}
