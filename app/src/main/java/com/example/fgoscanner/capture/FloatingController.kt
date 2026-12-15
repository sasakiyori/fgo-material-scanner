package com.example.fgoscanner.capture

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.PixelFormat
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.fgoscanner.R

/**
 * 悬浮入口使用 TYPE_ACCESSIBILITY_OVERLAY：由无障碍服务添加，无需 SYSTEM_ALERT_WINDOW 权限。
 * 点击后先弹二次确认，确认后才真正截屏，避免误触把无关画面当成统计结果。
 */
object FloatingController {
    private var windowManager: WindowManager? = null
    private var floatingView: View? = null
    private var confirmView: View? = null

    fun attach(service: AccessibilityService) {
        if (floatingView != null) return
        val wm = service.getSystemService(WindowManager::class.java)
        if (wm == null) return
        windowManager = wm

        floatingView = ImageButton(service).apply {
            background = ContextCompat.getDrawable(service, R.drawable.bg_floating)
            setImageDrawable(ContextCompat.getDrawable(service, R.drawable.ic_capture))
            val pad = service.dp(10f)
            setPadding(pad, pad, pad, pad)
            contentDescription = service.getString(R.string.floating_button_label)
            setOnClickListener { showConfirm(service) }
        }
    }

    /** 只在 FGO 前台时显示，避免遮挡本 App 的设置项和其它应用。 */
    fun show(service: AccessibilityService) {
        val view = floatingView
        if (view == null || view.parent != null) return
        runCatching {
            windowManager?.addView(view, overlayParams(service).apply {
                x = service.dp(12f)
                y = service.dp(96f)
            })
        }
    }

    fun setBusy(busy: Boolean) {
        floatingView?.isEnabled = !busy
        floatingView?.alpha = if (busy) 0.45f else 1f
    }

    fun hide() {
        // 只隐藏入口按钮；确认框由用户点击或服务销毁来关闭，
        // 否则确认框自身的窗口事件会把它立刻关掉。
        floatingView?.let { view ->
            if (view.parent != null) {
                runCatching { windowManager?.removeView(view) }
            }
        }
    }

    fun detach() {
        confirmView?.let { runCatching { windowManager?.removeView(it) } }
        floatingView?.let { runCatching { windowManager?.removeView(it) } }
        confirmView = null
        floatingView = null
        onConfirm = null
        windowManager = null
    }

    private fun showConfirm(service: AccessibilityService) {
        showPanel(service, "将自动回顶并逐屏识别道具。\n请停留在「持有道具一览」，期间请勿操作。", true)
    }

    fun showResult(service: AccessibilityService, text: String) {
        dismissConfirm()
        showPanel(service, text, false)
    }

    private fun showPanel(service: AccessibilityService, body: String, confirm: Boolean) {
        if (confirmView != null) return
        val wm = windowManager ?: return

        val message = TextView(service).apply {
            text = body
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 14f
        }

        val ok = Button(service).apply {
            text = if (confirm) "开始截取" else "知道了"
            setOnClickListener {
                dismissConfirm()
                if (confirm) onConfirm?.invoke()
            }
        }
        val cancel = Button(service).apply {
            text = "取消"
            setOnClickListener { dismissConfirm() }
        }

        val actions = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            if (confirm) addView(cancel)
            addView(ok)
        }

        val panel = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(service, R.drawable.bg_confirm)
            addView(message)
            addView(actions)
        }

        confirmView = panel
        wm.addView(panel, overlayParams(service).apply {
            gravity = Gravity.CENTER
            flags = WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        })
    }

    private var onConfirm: (() -> Unit)? = null

    /** 由服务在 attach 之前设置确认后的动作。 */
    fun setConfirmAction(action: () -> Unit) {
        onConfirm = action
    }

    private fun dismissConfirm() {
        confirmView?.let { view ->
            runCatching { windowManager?.removeView(view) }
        }
        confirmView = null
    }

    private fun overlayParams(context: Context): WindowManager.LayoutParams =
        WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

    private fun Context.dp(value: Float): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            resources.displayMetrics
        ).toInt()
}
