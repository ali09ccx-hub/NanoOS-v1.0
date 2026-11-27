package com.nanoos

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot

interface InputListener {
    fun onKey(name: String, down: Boolean)
    fun onMove(dx: Float, dy: Float)   // العصا: من -1 إلى 1
    fun onLook(dx: Float, dy: Float)   // سحب النظر (ماوس نسبي)
}

class ControlOverlayView(context: Context) : View(context) {

    var listener: InputListener? = null
    var status: String = "جاهز"

    private val d = resources.displayMetrics.density
    private val prefs = context.getSharedPreferences("nanoos_layout", Context.MODE_PRIVATE)

    private class Btn(val label: String, var fx: Float, var fy: Float) {
        var pid = -1
    }

    private val buttons = listOf(
        Btn("E", 0.90f, 0.55f),
        Btn("Space", 0.90f, 0.80f),
        Btn("Shift", 0.76f, 0.80f),
        Btn("Enter", 0.76f, 0.58f)
    )
    private var jfx = 0.14f
    private var jfy = 0.70f
    private var knobX = 0f
    private var knobY = 0f

    private var editMode = false
    private var joyId = -1
    private var lookId = -1
    private var lastX = 0f
    private var lastY = 0f
    private var dragId = -1
    private var dragBtn: Btn? = null
    private var dragJoy = false

    private val btnR = 32 * d
    private val joyR = 62 * d

    private val gridP = Paint().apply { color = Color.parseColor("#1B232C"); strokeWidth = 1f }
    private val textP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = 16 * d
    }
    private val ringP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 3 * d; color = Color.parseColor("#88FFFFFF")
    }
    private val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL; color = Color.parseColor("#55FFFFFF")
    }

    init {
        for (b in buttons) {
            b.fx = prefs.getFloat(b.label + "_x", b.fx)
            b.fy = prefs.getFloat(b.label + "_y", b.fy)
        }
        jfx = prefs.getFloat("joy_x", jfx)
        jfy = prefs.getFloat("joy_y", jfy)
    }

    private fun save() {
        val ed = prefs.edit()
        for (b in buttons) {
            ed.putFloat(b.label + "_x", b.fx)
            ed.putFloat(b.label + "_y", b.fy)
        }
        ed.putFloat("joy_x", jfx)
        ed.putFloat("joy_y", jfy)
        ed.apply()
    }

    private fun editRect() = RectF(width - 64 * d, 12 * d, width - 12 * d, 52 * d)

    override fun onDraw(c: Canvas) {
        c.drawColor(Color.parseColor("#0F1419"))
        val step = 48 * d
        var gx = 0f
        while (gx < width) { c.drawLine(gx, 0f, gx, height.toFloat(), gridP); gx += step }
        var gy = 0f
        while (gy < height) { c.drawLine(0f, gy, width.toFloat(), gy, gridP); gy += step }

        textP.color = Color.WHITE
        c.drawText("NanoOS - شاشة النظام (تجريبي)", width / 2f, height * 0.15f, textP)
        c.drawText(status, width / 2f, height * 0.15f + 26 * d, textP)
        if (editMode) {
            textP.color = Color.YELLOW
            c.drawText("وضع التعديل: اسحب الأزرار والعصا إلى أماكنها", width / 2f, height * 0.15f + 52 * d, textP)
        }

        val jx = jfx * width
        val jy = jfy * height
        ringP.color = if (editMode) Color.YELLOW else Color.parseColor("#88FFFFFF")
        c.drawCircle(jx, jy, joyR, ringP)
        c.drawCircle(jx + knobX, jy + knobY, joyR * 0.45f, fillP)

        for (b in buttons) {
            val bx = b.fx * width
            val by = b.fy * height
            fillP.color = if (b.pid != -1) Color.parseColor("#AA4FC3F7") else Color.parseColor("#55FFFFFF")
            c.drawCircle(bx, by, btnR, fillP)
            c.drawCircle(bx, by, btnR, ringP)
            textP.color = Color.WHITE
            textP.textSize = if (b.label.length > 3) 12 * d else 18 * d
            c.drawText(b.label, bx, by + textP.textSize / 3, textP)
        }
        textP.textSize = 16 * d

        val er = editRect()
        fillP.color = if (editMode) Color.parseColor("#AAFFEB3B") else Color.parseColor("#55FFFFFF")
        c.drawRoundRect(er, 8 * d, 8 * d, fillP)
        textP.color = Color.WHITE
        c.drawText(if (editMode) "حفظ" else "تعديل", er.centerX(), er.centerY() + 6 * d, textP)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                touchDown(e.getPointerId(i), e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until e.pointerCount) touchMove(e.getPointerId(i), e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                touchUp(e.getPointerId(e.actionIndex))
            }
            MotionEvent.ACTION_CANCEL -> {
                for (i in 0 until e.pointerCount) touchUp(e.getPointerId(i))
            }
        }
        invalidate()
        return true
    }

    private fun touchDown(id: Int, x: Float, y: Float) {
        if (editRect().contains(x, y)) {
            editMode = !editMode
            if (!editMode) save()
            return
        }
        val btn = buttons.firstOrNull { hypot(x - it.fx * width, y - it.fy * height) <= btnR }
        val onJoy = hypot(x - jfx * width, y - jfy * height) <= joyR * 1.4f

        if (editMode) {
            if (dragId == -1) {
                if (btn != null) { dragId = id; dragBtn = btn; dragJoy = false }
                else if (onJoy) { dragId = id; dragBtn = null; dragJoy = true }
            }
            return
        }
        when {
            btn != null -> { btn.pid = id; listener?.onKey(btn.label, true) }
            onJoy -> { joyId = id; updateJoy(x, y) }
            x > width * 0.5f -> { lookId = id; lastX = x; lastY = y }
        }
    }

    private fun touchMove(id: Int, x: Float, y: Float) {
        if (editMode) {
            if (id == dragId) {
                val fx = (x / width).coerceIn(0.05f, 0.95f)
                val fy = (y / height).coerceIn(0.08f, 0.95f)
                if (dragJoy) { jfx = fx; jfy = fy } else dragBtn?.let { it.fx = fx; it.fy = fy }
            }
            return
        }
        if (id == joyId) {
            updateJoy(x, y)
        } else if (id == lookId) {
            listener?.onLook(x - lastX, y - lastY)
            lastX = x; lastY = y
        }
    }

    private fun touchUp(id: Int) {
        if (id == dragId) {
            dragId = -1; dragBtn = null; dragJoy = false
            return
        }
        buttons.firstOrNull { it.pid == id }?.let {
            it.pid = -1
            listener?.onKey(it.label, false)
        }
        if (id == joyId) {
            joyId = -1; knobX = 0f; knobY = 0f
            listener?.onMove(0f, 0f)
        }
        if (id == lookId) lookId = -1
    }

    private fun updateJoy(x: Float, y: Float) {
        val dx = x - jfx * width
        val dy = y - jfy * height
        val dist = hypot(dx, dy)
        val k = if (dist > joyR) joyR / dist else 1f
        knobX = dx * k
        knobY = dy * k
        listener?.onMove(knobX / joyR, knobY / joyR)
    }
}
