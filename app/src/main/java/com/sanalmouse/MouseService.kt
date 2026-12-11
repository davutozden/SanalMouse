package com.sanalmouse

import android.accessibilityservice.AccessibilityButtonController
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/**
 * Ekrana bir imleç + kontrol paneli (touchpad, kaydırma şeridi, sol/sağ tuş) çizer
 * ve imlecin olduğu yere dokunma hareketleri gönderir.
 *
 * Not: Android, gerçek parmak dokunuşu sürerken enjekte edilen hareketi iptal eder.
 * Bu yüzden tıklama, kaydırma ve sürükleme parmak kalktığı anda gönderilir.
 */
class MouseService : AccessibilityService() {

    companion object {
        var instance: MouseService? = null
            private set
        const val PREFS = "ayarlar"
    }

    private lateinit var wm: WindowManager
    private val handler = Handler(Looper.getMainLooper())

    private var cursorView: CursorView? = null
    private var panel: LinearLayout? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var body: View? = null
    private var buttonsRow: View? = null
    private var minimized = false

    var screenW = 1080
        private set
    var screenH = 1920
        private set

    // İmleç konumu (ekran pikseli)
    var cx = 0f
        private set
    var cy = 0f
        private set

    // Sürükleme kaydı
    private var dragActive = false
    private var leftHeld = false
    private var padTouching = false
    private var leftDownTime = 0L
    private var firstMoveTime = 0L
    private var lastMoveTime = 0L
    private val dragPoints = ArrayList<FloatArray>()

    val isShowing: Boolean get() = panel != null

    // ---------------------------------------------------------------- yaşam döngüsü

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        updateScreenSize()
        cx = screenW / 2f
        cy = screenH / 2f
        show()

        accessibilityButtonController.registerAccessibilityButtonCallback(
            object : AccessibilityButtonController.AccessibilityButtonCallback() {
                override fun onClicked(controller: AccessibilityButtonController) {
                    toggle()
                }
            }
        )
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateScreenSize()
        cx = cx.coerceIn(0f, screenW - 1f)
        cy = cy.coerceIn(0f, screenH - 1f)
        panelParams?.let {
            it.x = it.x.coerceIn(0, maxOf(0, screenW - dp(120)))
            it.y = it.y.coerceIn(0, maxOf(0, screenH - dp(60)))
            panel?.let { p -> wm.updateViewLayout(p, it) }
        }
        cursorView?.invalidate()
    }

    override fun onDestroy() {
        hide()
        instance = null
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun updateScreenSize() {
        val m = DisplayMetrics()
        wm.defaultDisplay.getRealMetrics(m)
        screenW = m.widthPixels
        screenH = m.heightPixels
    }

    private fun prefs() = getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    // ---------------------------------------------------------------- göster / gizle

    fun toggle() {
        if (isShowing) hide() else show()
    }

    fun show() {
        if (isShowing) return
        minimized = false

        // 1) Tam ekran, dokunmaya kapalı imleç katmanı
        val cv = CursorView(this, this)
        val cParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        if (Build.VERSION.SDK_INT >= 28) {
            cParams.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        wm.addView(cv, cParams)
        cursorView = cv

        // 2) Kontrol paneli
        val p = buildPanel()
        val pp = WindowManager.LayoutParams(
            dp(prefs().getInt("panelWidth", 300)),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        pp.gravity = Gravity.TOP or Gravity.START
        pp.x = prefs().getInt("panelX", dp(16))
        pp.y = prefs().getInt("panelY", screenH - dp(360))
        wm.addView(p, pp)
        panel = p
        panelParams = pp
    }

    fun hide() {
        cursorView?.let { runCatching { wm.removeView(it) } }
        panel?.let { runCatching { wm.removeView(it) } }
        cursorView = null
        panel = null
        panelParams = null
        dragActive = false
        leftHeld = false
        padTouching = false
    }

    private fun setMinimized(m: Boolean) {
        minimized = m
        body?.visibility = if (m) View.GONE else View.VISIBLE
        buttonsRow?.visibility = if (m) View.GONE else View.VISIBLE
        cursorView?.visibility = if (m) View.INVISIBLE else View.VISIBLE
        panelParams?.let { pp ->
            pp.width = if (m) WindowManager.LayoutParams.WRAP_CONTENT
            else dp(prefs().getInt("panelWidth", 300))
            panel?.let { wm.updateViewLayout(it, pp) }
        }
    }

    // ---------------------------------------------------------------- panel arayüzü

    private fun roundBg(color: Int, radiusDp: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }

    private fun smallButton(text: String, onClick: () -> Unit) = TextView(this).apply {
        this.text = text
        setTextColor(Color.WHITE)
        textSize = 16f
        gravity = Gravity.CENTER
        background = roundBg(0x33FFFFFF, 8)
        setPadding(dp(10), dp(4), dp(10), dp(4))
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, dp(32)
        ).apply { marginStart = dp(6) }
    }

    private fun buildPanel(): LinearLayout {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(0xE0202124.toInt(), 18)
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }

        // --- Üst çubuk: tutamak + geri + küçült + kapat
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val handle = TextView(this).apply {
            text = "⠿ Mouse"
            setTextColor(0xFFB0BEC5.toInt())
            textSize = 14f
            setPadding(dp(6), dp(4), dp(6), dp(4))
            layoutParams = LinearLayout.LayoutParams(0, dp(32), 1f)
            gravity = Gravity.CENTER_VERTICAL
        }
        attachDragToMove(handle)
        top.addView(handle)
        top.addView(smallButton("◀") { performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) })
        top.addView(smallButton("—") { setMinimized(!minimized) })
        top.addView(smallButton("✕") { hide() })
        root.addView(top)

        // --- Orta: touchpad + kaydırma şeridi
        val mid = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(prefs().getInt("padHeight", 170))
            ).apply { topMargin = dp(6) }
        }
        val pad = TouchpadView(this, this).apply {
            background = roundBg(0x22FFFFFF, 12)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        }
        val strip = ScrollStripView(this, this).apply {
            background = roundBg(0x33FFFFFF, 12)
            layoutParams = LinearLayout.LayoutParams(dp(40), LinearLayout.LayoutParams.MATCH_PARENT)
                .apply { marginStart = dp(6) }
        }
        mid.addView(pad)
        mid.addView(strip)
        root.addView(mid)
        body = mid

        // --- Alt: sol / sağ tuş
        val btns = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(54)
            ).apply { topMargin = dp(6) }
        }
        val left = TextView(this).apply {
            text = "Sol"
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = roundBg(0x44FFFFFF, 12)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        }
        left.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.background = roundBg(0x884FC3F7.toInt(), 12)
                    leftButtonDown()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.background = roundBg(0x44FFFFFF, 12)
                    leftButtonUp(e.actionMasked == MotionEvent.ACTION_CANCEL)
                }
            }
            true
        }
        val right = TextView(this).apply {
            text = "Sağ"
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = roundBg(0x44FFFFFF, 12)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                .apply { marginStart = dp(6) }
            setOnClickListener { rightClick() }
        }
        btns.addView(left)
        btns.addView(right)
        root.addView(btns)
        buttonsRow = btns

        return root
    }

    private fun attachDragToMove(v: View) {
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        v.setOnTouchListener { _, e ->
            val pp = panelParams ?: return@setOnTouchListener false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = pp.x; startY = pp.y
                    touchX = e.rawX; touchY = e.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    pp.x = (startX + (e.rawX - touchX)).toInt().coerceIn(0, maxOf(0, screenW - dp(80)))
                    pp.y = (startY + (e.rawY - touchY)).toInt().coerceIn(0, maxOf(0, screenH - dp(48)))
                    panel?.let { wm.updateViewLayout(it, pp) }
                }
                MotionEvent.ACTION_UP -> {
                    prefs().edit().putInt("panelX", pp.x).putInt("panelY", pp.y).apply()
                }
            }
            true
        }
    }

    // ---------------------------------------------------------------- imleç hareketi

    /** Touchpad'den gelen ham parmak hareketi (piksel). */
    fun moveCursor(rawDx: Float, rawDy: Float) {
        val sens = prefs().getInt("sens", 8) / 5f          // 0.2 .. 4.0
        val dist = hypot(rawDx, rawDy)
        val accel = 1f + min(dist / 12f, 2.5f)             // hızlı hareket = daha uzağa
        cx = (cx + rawDx * sens * accel).coerceIn(0f, screenW - 1f)
        cy = (cy + rawDy * sens * accel).coerceIn(0f, screenH - 1f)
        cursorView?.invalidate()

        if (dragActive) {
            val now = SystemClock.uptimeMillis()
            if (firstMoveTime == 0L) firstMoveTime = now
            lastMoveTime = now
            dragPoints.add(floatArrayOf(cx, cy))
        }
    }

    private fun flashCursor() {
        cursorView?.clicking = true
        cursorView?.invalidate()
        handler.postDelayed({
            cursorView?.clicking = false
            cursorView?.invalidate()
        }, 150)
    }

    // ---------------------------------------------------------------- hareket gönderme

    private fun dispatch(
        stroke: GestureDescription.StrokeDescription,
        onDone: (() -> Unit)? = null
    ) {
        val g = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(g, object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                onDone?.invoke()
            }
        }, null)
    }

    private fun pointPath(x: Float, y: Float) = Path().apply { moveTo(x, y) }

    fun leftClick() {
        flashCursor()
        dispatch(GestureDescription.StrokeDescription(pointPath(cx, cy), 0, 40))
    }

    /** Android'de sağ tıkın karşılığı: uzun basma (bağlam menüsü). */
    fun rightClick() {
        flashCursor()
        dispatch(GestureDescription.StrokeDescription(pointPath(cx, cy), 0, 650))
    }

    /** dy > 0: içerik aşağı iner (fare tekerleği yukarı). */
    fun scroll(fingerDx: Float, fingerDy: Float) {
        val invert = prefs().getBoolean("invert", false)
        val k = if (invert) -2.2f else 2.2f
        var dx = fingerDx * k
        var dy = fingerDy * k
        if (abs(dx) < dp(8) && abs(dy) < dp(8)) return
        // baskın yönü kullan
        if (abs(dy) >= abs(dx)) dx = 0f else dy = 0f

        val margin = 2f
        val sx = cx.coerceIn(margin, screenW - margin)
        val sy = cy.coerceIn(margin, screenH - margin)
        val ex = (sx + dx).coerceIn(margin, screenW - margin)
        val ey = (sy + dy).coerceIn(margin, screenH - margin)
        if (abs(ex - sx) < 4 && abs(ey - sy) < 4) return

        val path = Path().apply { moveTo(sx, sy); lineTo(ex, ey) }
        dispatch(GestureDescription.StrokeDescription(path, 0, 220))
    }

    // ---------------------------------------------------------------- sol tuş & sürükleme

    private fun leftButtonDown() {
        leftHeld = true
        dragActive = true
        leftDownTime = SystemClock.uptimeMillis()
        firstMoveTime = 0L
        lastMoveTime = 0L
        dragPoints.clear()
        dragPoints.add(floatArrayOf(cx, cy))
        cursorView?.clicking = true
        cursorView?.invalidate()
    }

    private fun leftButtonUp(cancelled: Boolean) {
        leftHeld = false
        if (cancelled) {
            endDrag(send = false)
            return
        }
        if (!padTouching) endDrag(send = true)
        // touchpad'de hâlâ parmak varsa, o kalkınca endDrag çağrılır
    }

    fun onPadTouchStart() {
        padTouching = true
    }

    fun onPadTouchEnd() {
        padTouching = false
        if (dragActive && !leftHeld) endDrag(send = true)
    }

    private fun endDrag(send: Boolean) {
        if (!dragActive) return
        dragActive = false
        cursorView?.clicking = false
        cursorView?.invalidate()
        if (!send) return

        val pts = ArrayList(dragPoints)
        val start = pts.first()
        val end = pts.last()
        val moved = hypot(end[0] - start[0], end[1] - start[1]) > dp(6) || pts.size > 3

        if (!moved || firstMoveTime == 0L) {
            // hareket yoksa: basılı tutma süresine göre tık veya uzun basma
            val held = SystemClock.uptimeMillis() - leftDownTime
            flashCursor()
            val dur = if (held > 500) held.coerceAtMost(2000) else 40L
            dispatch(GestureDescription.StrokeDescription(pointPath(start[0], start[1]), 0, dur))
            return
        }

        val path = Path().apply {
            moveTo(start[0], start[1])
            for (i in 1 until pts.size) lineTo(pts[i][0], pts[i][1])
        }
        val moveDur = (lastMoveTime - firstMoveTime).coerceIn(200L, 4000L)
        val holdMs = firstMoveTime - leftDownTime

        if (holdMs > 350) {
            // Önce basılı tut (ör. simge taşımak için uzun basma), sonra sürükle
            val hold = GestureDescription.StrokeDescription(
                pointPath(start[0], start[1]), 0, holdMs.coerceAtMost(1500L), true
            )
            dispatch(hold) {
                dispatch(hold.continueStroke(path, 0, moveDur, false))
            }
        } else {
            dispatch(GestureDescription.StrokeDescription(path, 0, moveDur))
        }
    }
}
