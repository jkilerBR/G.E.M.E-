package com.example.overlay

import android.annotation.SuppressLint
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.Toast
import com.example.R
import kotlin.math.abs

class DarkOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var bubbleView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!OverlayUtils.canDrawOverlays(this)) {
            OverlayUtils.setBubbleActive(false)
            stopSelf()
            return
        }
        attachBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!OverlayUtils.canDrawOverlays(this)) {
            OverlayUtils.setBubbleActive(false)
            stopSelf()
            return START_NOT_STICKY
        }
        if (bubbleView == null) {
            attachBubble()
        }
        return START_STICKY
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachBubble() {
        val wm = getSystemService(WINDOW_SERVICE) as? WindowManager ?: run {
            stopSelf()
            return
        }
        windowManager = wm

        val density = resources.displayMetrics.density
        val sizePx = (60 * density).toInt()
        val padPx = (4 * density).toInt()

        val container = FrameLayout(this).apply {
            contentDescription = getString(R.string.cd_floating_bubble)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E60F0B18"))
                setStroke((2 * density).toInt(), Color.parseColor("#9D4EDD"))
            }
            elevation = 10 * density
            setPadding(padPx, padPx, padPx, padPx)
        }

        val iconView = ImageView(this).apply {
            setImageResource(R.drawable.ic_widget_spark)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setColorFilter(Color.parseColor("#E0AAFF"))
            val innerPad = (12 * density).toInt()
            setPadding(innerPad, innerPad, innerPad, innerPad)
        }
        container.addView(
            iconView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (16 * density).toInt()
            y = (resources.displayMetrics.heightPixels / 3)
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false
        var downTime = 0L

        container.setOnTouchListener { _, event ->
            val currentParams = layoutParams ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = currentParams.x
                    initialY = currentParams.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    downTime = System.currentTimeMillis()
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) {
                        moved = true
                    }
                    val maxX = (resources.displayMetrics.widthPixels - sizePx).coerceAtLeast(0)
                    val maxY = (resources.displayMetrics.heightPixels - sizePx).coerceAtLeast(0)
                    currentParams.x = (initialX + dx).coerceIn(0, maxX)
                    currentParams.y = (initialY + dy).coerceIn(0, maxY)
                    runCatching { wm.updateViewLayout(container, currentParams) }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    val elapsed = System.currentTimeMillis() - downTime
                    if (!moved && elapsed > 650L) {
                        Toast.makeText(
                            this,
                            getString(R.string.overlay_bubble_closed),
                            Toast.LENGTH_SHORT
                        ).show()
                        stopSelf()
                    } else if (!moved) {
                        OverlayUtils.launchAssistantOverlay(this, autoListen = true)
                    } else {
                        // Snap horizontally to nearest edge for comfortable one-hand access.
                        val screenW = resources.displayMetrics.widthPixels
                        val margin = (8 * density).toInt()
                        currentParams.x = if (currentParams.x + sizePx / 2 < screenW / 2) {
                            margin
                        } else {
                            (screenW - sizePx - margin).coerceAtLeast(0)
                        }
                        runCatching { wm.updateViewLayout(container, currentParams) }
                    }
                    true
                }

                else -> false
            }
        }

        val added = runCatching {
            wm.addView(container, params)
            true
        }.getOrDefault(false)

        if (added) {
            bubbleView = container
            layoutParams = params
            OverlayUtils.setBubbleActive(true)
        } else {
            OverlayUtils.setBubbleActive(false)
            stopSelf()
        }
    }

    override fun onDestroy() {
        runCatching {
            bubbleView?.let { windowManager?.removeView(it) }
        }
        bubbleView = null
        layoutParams = null
        OverlayUtils.setBubbleActive(false)
        super.onDestroy()
    }
}
