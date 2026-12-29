package com.androsky.app.services

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class AndroskyAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: AndroskyAccessibilityService? = null

        @Volatile
        var pendingWhatsAppAutoSend: Boolean = false
        private var pendingExpireMs: Long = 0L

        fun armWhatsAppAutoSend(timeoutMs: Long = 15_000L) {
            pendingWhatsAppAutoSend = true
            pendingExpireMs = System.currentTimeMillis() + timeoutMs
        }
    }

    private val handler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (pendingWhatsAppAutoSend) {
            if (System.currentTimeMillis() > pendingExpireMs) {
                pendingWhatsAppAutoSend = false
                return
            }
            val pkg = event.packageName?.toString() ?: ""
            if (pkg.contains("whatsapp")) {
                handler.postDelayed({
                    if (pendingWhatsAppAutoSend) {
                        val clicked = clickNodeByTextOrDesc("Send")
                        if (clicked) pendingWhatsAppAutoSend = false
                    }
                }, 450)
            }
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    fun performTap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 80))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun performScrollDown(): Boolean {
        val metrics = resources.displayMetrics
        val x = metrics.widthPixels / 2f
        val startY = metrics.heightPixels * 0.72f
        val endY = metrics.heightPixels * 0.28f
        val path = Path().apply {
            moveTo(x, startY)
            lineTo(x, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 320))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun performBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun performHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)
    fun performRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    fun clickNodeByTextOrDesc(query: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = findNodeRecursive(root, query.lowercase())
        if (target != null) {
            var current: AccessibilityNodeInfo? = target
            while (current != null) {
                if (current.isClickable) {
                    return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                }
                current = current.parent
            }
        }
        return false
    }

    private fun findNodeRecursive(node: AccessibilityNodeInfo, q: String): AccessibilityNodeInfo? {
        val text = node.text?.toString()?.lowercase() ?: ""
        val desc = node.contentDescription?.toString()?.lowercase() ?: ""
        if (text == q || desc == q || desc.contains(q)) {
            return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findNodeRecursive(child, q)
            if (found != null) return found
        }
        return null
    }
}
