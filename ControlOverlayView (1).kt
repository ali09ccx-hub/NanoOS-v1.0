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
    fun onLook(dx: Float, dy: Float)   // سحب النظر / تحريك المؤشر (ماوس نسبي)
}

class ControlOverlayView(context: Context) : View(context) {

    var listener: InputListener? = null
    var status: String = "جاهز"

    private val d = resources.displayMetrics.density
    private val prefs = context.getSharedPreferences("nanoos_layout2", Context.MODE_PRIVATE)

    private class Btn(val label: String, var fx: Float, var fy: Float) {
        var pid = -1
    }

    // نمط: ألعاب (عصا + أزرار + سحب النظر)، أو تطبيقات (لوحة لمس للمؤشر + أزرار لوحة المفاتيح)
    private class Profile(
        val id: String,
        val title: String,
        val joystick: Boolean,
        val buttons: List<Btn>,
        var jfx: Float,
        var jfy: Float
    )

    private val profiles = listOf(
        Profile(
            "games", "ألعاب", true,
            listOf(
                Btn("E", 0.90f, 0.50f), Btn("Space", 0.90f, 0.78f), Btn("Shift", 0.76f, 0.78f),
                Btn("Ctrl", 0.76f, 0.52f), Btn("Enter", 0.62f, 0.80f), Btn("Esc", 0.62f, 0.56f)
            ),
            0.14f, 0.70f
        ),
        Profile(
            "apps", "تطبيقات", false,
            listOf(
                Btn("LMB", 0.10f, 0.86f), Btn("RMB", 0.22f, 0.86f), Btn("Alt", 0.42f, 0.86f),
                Btn("Ctrl", 0.54f, 0.86f), Btn("Tab", 0.66f, 0.86f), Btn("Esc", 0.78f, 0.86f),
                Btn("Enter", 0.90f, 0.86f)
            ),
            0f, 0f
        )
    )
    private var cur = profiles[0]

    private var knobX = 0f
    private var knobY = 0f

    private var editMode = false
    private var joyId = -1
    private var lookId = -1
    private var lastX = 0f
    private var lastY = 0f
    private var downT = 0L
    private var moved = 0f
    private var dragId = -1
    private var dragBtn: Btn? = null
    private var dragJoy = false

    private val btnR = 30 * d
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
        val saved = prefs.getString("profile", "games")
        cur = profiles.firstOrNull { it.id == saved } ?: profiles[0]
        for (p in profiles) {
            for (b in p.buttons) {
                b.fx = prefs.getFloat("${p.id}_${b.label}_x", b.fx)
                b.fy = prefs.getFloat("${p.id}_${b.label}_y", b.fy)
            }
            p.jfx = prefs.getFloat("${p.id}_joy_x", p.jfx)
            p.jfy = prefs.getFloat("${p.id}_joy_y", p.jfy)
        }
    }

    private fun save() {
        val ed = prefs.edit()
        for (p in profiles) {
            for (b in p.buttons) {
                ed.putFloat("${p.id}_${b.label}_x", b.fx)
                ed.putFloat("${p.id}_${b.label}_y", b.fy)
            }
            ed.putFloat("${p.id}_joy_x", p.jfx)
            ed.putFloat("${p.id}_joy_y", p.jfy)
        }
        ed.putString("profile", cur.id)
        ed.apply()
    }

    private fun editRect() = RectF(width - 64 * d, 12 * d, width - 12 * d, 52 * d)

    private fun chipRect(i: Int): RectF {
        val left = 12 * d + i * 100 * d
        return RectF(left, 12 * d, left + 92 * d, 52 * d)
    }

    private fun selectProfile(p: Profile) {
        releaseAll()
        cur = p
        save()
    }

    private fun releaseAll() {
        for (b in cur.buttons) {
            if (b.pid != -1) {
                b.pid = -1
                listener?.onKey(b.label, false)
            }
        }
        if (joyId != -1) {
            joyId = -1; knobX = 0f; knobY = 0f
            listener?.onMove(0f, 0f)
        }
        lookId = -1
        dragId = -1
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(Color.parseColor("#0F1419"))
        val step = 48 * d
        var gx = 0f
        while (gx < width) { c.drawLine(gx, 0f, gx, height.toFloat(), gridP); gx += step }
        var gy = 0f
        while (gy < height) { c.drawLine(0f, gy, width.toFloat(), gy, gridP); gy += step }

        textP.textSize = 16 * d
        textP.color = Color.WHITE
        c.drawText("NanoOS - شاشة النظام (تجريبي)", width / 2f, height * 0.15f, textP)
        c.drawText(status, width / 2f, height * 0.15f + 26 * d, textP)
        if (editMode) {
            textP.color = Color.YELLOW
            c.drawText("وضع التعديل: اختر النمط ثم اسحب العناصر", width / 2f, height * 0.15f + 52 * d, textP)
        } else {
            textP.color = Color.parseColor("#88FFFFFF")
            textP.textSize = 13 * d
            c.drawText("النمط: " + cur.title, 70 * d, 32 * d, textP)
            textP.textSize = 16 * d
        }

        if (cur.joystick) {
            val jx = cur.jfx * width
            val jy = cur.jfy * height
            ringP.color = if (editMode) Color.YELLOW else Color.parseColor("#88FFFFFF")
            c.drawCircle(jx, jy, joyR, ringP)
            c.drawCircle(jx + knobX, jy + knobY, joyR * 0.45f, fillP)
        }

        for (b in cur.buttons) {
            val bx = b.fx * width
            val by = b.fy * height
            fillP.color = if (b.pid != -1) Color.parseColor("#AA4FC3F7") else Color.parseColor("#55FFFFFF")
            ringP.color = if (editMode) Color.YELLOW else Color.parseColor("#88FFFFFF")
            c.drawCircle(bx, by, btnR, fillP)
            c.drawCircle(bx, by, btnR, ringP)
            textP.color = Color.WHITE
            textP.textSize = if (b.label.length > 3) 12 * d else 16 * d
            c.drawText(b.label, bx, by + textP.textSize / 3, textP)
        }
        textP.textSize = 16 * d

        if (editMode) {
            for (i in profiles.indices) {
                val r = chipRect(i)
                fillP.color = if (profiles[i] === cur) Color.parseColor("#AA4FC3F7") else Color.parseColor("#55FFFFFF")
                c.drawRoundRect(r, 8 * d, 8 * d, fillP)
                textP.color = Color.WHITE
                c.drawText(profiles[i].title, r.centerX(), r.centerY() + 6 * d, textP)
            }
        }

        val er = editRect()
        fillP.color = if (editMode) Color.parseColor("#AAFFEB3B") else Color.parseColor("#55FFFFFF")
        c.drawRoundRect(er, 8 * d, 8 * d, fillP)
        textP.color = Color.WHITE
        c.drawText(if (editMode) "حفظ" else "تخصيص", er.centerX(), er.centerY() + 6 * d, textP)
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
        if (editMode) {
            for (i in profiles.indices) {
                if (chipRect(i).contains(x, y)) {
                    selectProfile(profiles[i])
                    return
                }
            }
        }
        val btn = cur.buttons.firstOrNull { hypot(x - it.fx * width, y - it.fy * height) <= btnR }
        val onJoy = cur.joystick && hypot(x - cur.jfx * width, y - cur.jfy * height) <= joyR * 1.4f

        if (editMode) {
            if (dragId == -1) {
                if (btn != null) { dragId = id; dragBtn = btn; dragJoy = false }
                else if (onJoy) { dragId = id; dragBtn = null; dragJoy = true }
            }
            return
        }
        val lookZone = !cur.joystick || x > width * 0.5f
        when {
            btn != null -> { btn.pid = id; listener?.onKey(btn.label, true) }
            onJoy -> { joyId = id; updateJoy(x, y) }
            lookZone -> {
                lookId = id; lastX = x; lastY = y
                downT = System.currentTimeMillis(); moved = 0f
            }
        }
    }

    private fun touchMove(id: Int, x: Float, y: Float) {
        if (editMode) {
            if (id == dragId) {
                val fx = (x / width).coerceIn(0.05f, 0.95f)
                val fy = (y / height).coerceIn(0.08f, 0.95f)
                if (dragJoy) { cur.jfx = fx; cur.jfy = fy } else dragBtn?.let { it.fx = fx; it.fy = fy }
            }
            return
        }
        if (id == joyId) {
            updateJoy(x, y)
        } else if (id == lookId) {
            val ddx = x - lastX
            val ddy = y - lastY
            moved += hypot(ddx, ddy)
            listener?.onLook(ddx, ddy)
            lastX = x; lastY = y
        }
    }

    private fun touchUp(id: Int) {
        if (id == dragId) {
            dragId = -1; dragBtn = null; dragJoy = false
            return
        }
        cur.buttons.firstOrNull { it.pid == id }?.let {
            it.pid = -1
            listener?.onKey(it.label, false)
        }
        if (id == joyId) {
            joyId = -1; knobX = 0f; knobY = 0f
            listener?.onMove(0f, 0f)
        }
        if (id == lookId) {
            lookId = -1
            // في نمط التطبيقات: نقرة سريعة على الشاشة = نقر بالماوس
            if (!cur.joystick && moved < 8 * d && System.currentTimeMillis() - downT < 250) {
                listener?.onKey("LMB", true)
                listener?.onKey("LMB", false)
            }
        }
    }

    private fun updateJoy(x: Float, y: Float) {
        val dx = x - cur.jfx * width
        val dy = y - cur.jfy * height
        val dist = hypot(dx, dy)
        val k = if (dist > joyR) joyR / dist else 1f
        knobX = dx * k
        knobY = dy * k
        listener?.onMove(knobX / joyR, knobY / joyR)
    }
}
