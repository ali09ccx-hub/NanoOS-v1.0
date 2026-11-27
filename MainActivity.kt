package com.nanoos

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import kotlin.math.roundToInt

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val view = ControlOverlayView(this)
        view.listener = object : InputListener {
            override fun onKey(name: String, down: Boolean) {
                view.status = "$name " + if (down) "↓" else "↑"
            }

            override fun onMove(dx: Float, dy: Float) {
                val keys = StringBuilder()
                if (dy < -0.4f) keys.append("W ")
                if (dx < -0.4f) keys.append("A ")
                if (dy > 0.4f) keys.append("S ")
                if (dx > 0.4f) keys.append("D ")
                view.status = if (keys.isEmpty()) "جاهز" else "حركة: $keys"
            }

            override fun onLook(dx: Float, dy: Float) {
                view.status = "نظر: ${dx.roundToInt()} , ${dy.roundToInt()}"
            }
        }
        setContentView(view)
    }

    @Suppress("DEPRECATION")
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    or View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
        }
    }
}
