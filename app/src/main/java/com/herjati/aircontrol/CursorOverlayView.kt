package com.herjati.aircontrol

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.View

class CursorOverlayView(context: Context) : View(context) {

    private val density = context.resources.displayMetrics.density
    private val mainHandler = Handler(Looper.getMainLooper())

    var cursorX: Float = context.resources.displayMetrics.widthPixels / 2f
    var cursorY: Float = context.resources.displayMetrics.heightPixels / 2f
    var cursorVisible: Boolean = true
    /** -1 = left edge, 0 = center, +1 = right edge, 2 = top edge (notifications/quick settings) */
    var edgeZone: Int = 0

    private var clickFlashActive = false
    private var badgeText: String = "GYRO"
    private var statusAccentColor: Int = Color.parseColor("#00E5FF")
    private var voiceListening: Boolean = false
    private var isSubtle: Boolean = false

    private val shadowRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4.2f * density
        color = Color.parseColor("#88000000")
    }

    private val outerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
        color = Color.WHITE
    }

    private val innerFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#B300E5FF")
    }

    private val centerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }

    private val clickRipplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
        color = Color.parseColor("#FFFFD600")
    }

    private val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#99111622")
    }

    private val pillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
        color = Color.parseColor("#00E5FF")
    }

    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 9.5f * density
        isFakeBoldText = true
    }

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#00E5FF")
    }

    private val edgeGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#66FFAB00")
    }

    private val edgeArrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 13f * density
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }

    private val pillRect = RectF()

    fun updateCursor(x: Float, y: Float) {
        cursorX = x
        cursorY = y
        postInvalidateOnAnimation()
    }

    fun triggerClickFlash() {
        clickFlashActive = true
        invalidate()
        mainHandler.removeCallbacks(clearFlashRunnable)
        mainHandler.postDelayed(clearFlashRunnable, 200L)
    }

    private val clearFlashRunnable = Runnable {
        clickFlashActive = false
        invalidate()
    }

    fun updateStatus(
        title: String,
        @Suppress("UNUSED_PARAMETER") subtitle: String = "",
        accentColor: Int,
        listening: Boolean = false,
        subtle: Boolean = false
    ) {
        badgeText = if (title.length > 26) title.take(25) + "…" else title
        statusAccentColor = accentColor
        voiceListening = listening
        isSubtle = subtle
        pillBgPaint.color = if (subtle) Color.parseColor("#55111622") else Color.parseColor("#99111622")
        pillBorderPaint.color = if (subtle) Color.parseColor("#6690A4AE") else accentColor
        badgeTextPaint.color = if (subtle) Color.parseColor("#B3FFFFFF") else Color.WHITE
        innerFillPaint.color = (accentColor and 0x00FFFFFF) or 0xB3000000.toInt()
        postInvalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        // Minimalist micro-badge tucked inside the empty center of Pixel 3's top status bar
        // Never overlaps top-left (Back/Menu) or top-right (Search/More) app navbar buttons
        val padH = 7f * density
        val dotR = 2.8f * density
        val textW = badgeTextPaint.measureText(badgeText)
        val pillW = textW + padH * 2 + dotR * 2 + 4.5f * density
        val pillH = 17f * density
        val left = ((width - pillW) / 2f).coerceAtLeast(10f * density)
        val right = (left + pillW).coerceAtMost(width - 10f * density)
        val top = 5f * density
        pillRect.set(left, top, right, top + pillH)

        canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, pillBgPaint)
        canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, pillBorderPaint)

        dotPaint.color = if (voiceListening) Color.parseColor("#FF5252") else statusAccentColor
        canvas.drawCircle(left + padH + dotR, top + pillH / 2f, dotR, dotPaint)

        val textX = left + padH + dotR * 2 + 4.5f * density
        val fm = badgeTextPaint.fontMetrics
        val textY = top + pillH / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText(badgeText, textX, textY, badgeTextPaint)

        // Draw cursor pointer when active
        if (!cursorVisible) return

        // Draw subtle edge bar when cursor is in Left / Right / Top Edge zone
        when (edgeZone) {
            -1 -> canvas.drawRect(0f, height * 0.30f, 5f * density, height * 0.70f, edgeGlowPaint)
            1 -> canvas.drawRect(width - 5f * density, height * 0.30f, width.toFloat(), height * 0.70f, edgeGlowPaint)
            2 -> canvas.drawRect(width * 0.25f, 0f, width * 0.75f, 5f * density, edgeGlowPaint)
        }

        val radius = 11f * density
        if (clickFlashActive) {
            canvas.drawCircle(cursorX, cursorY, 19f * density, clickRipplePaint)
        }
        canvas.drawCircle(cursorX, cursorY, radius, innerFillPaint)
        canvas.drawCircle(cursorX, cursorY, radius, shadowRingPaint)
        canvas.drawCircle(cursorX, cursorY, radius, outerRingPaint)
        when (edgeZone) {
            -1 -> canvas.drawText("←", cursorX, cursorY + 4.5f * density, edgeArrowPaint)
            1 -> canvas.drawText("→", cursorX, cursorY + 4.5f * density, edgeArrowPaint)
            2 -> canvas.drawText("↓", cursorX, cursorY + 4.5f * density, edgeArrowPaint)
            else -> canvas.drawCircle(cursorX, cursorY, 2.6f * density, centerDotPaint)
        }
    }
}
