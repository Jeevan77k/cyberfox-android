package com.cyberfox.bot

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Gives CyberFox real cross-app visibility and touch automation on Android:
 * read screen text, click buttons by label, swipe/scroll, Home, Back, Notifications.
 */
class CyberFoxAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: CyberFoxAccessibilityService? = null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Passive observation; screen is inspected on-demand when user asks CyberFox.
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    fun readScreenText(): String {
        val root = rootInActiveWindow ?: return ""
        val out = StringBuilder()
        collectText(root, out, 0)
        return out.toString().trim()
    }

    private fun collectText(node: AccessibilityNodeInfo?, sb: StringBuilder, depth: Int) {
        if (node == null || depth > 14 || sb.length > 2200) return
        val txt = node.text?.toString()?.trim()
        val desc = node.contentDescription?.toString()?.trim()
        if (!txt.isNullOrEmpty()) sb.append(txt).append('\n')
        else if (!desc.isNullOrEmpty()) sb.append(desc).append('\n')
        for (i in 0 until node.childCount) {
            collectText(node.getChild(i), sb, depth + 1)
        }
    }

    fun clickByText(label: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val nodes = root.findAccessibilityNodeInfosByText(label)
        for (node in nodes) {
            var cur: AccessibilityNodeInfo? = node
            while (cur != null) {
                if (cur.isClickable) {
                    return cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                }
                cur = cur.parent
            }
        }
        return false
    }

    fun performSwipe(startX: Float, startY: Float, endX: Float, endY: Float, durationMs: Long = 280L) {
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, durationMs)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun executeActionTag(tag: String): Boolean {
        val clean = tag.trim()
        return when {
            clean.equals("HOME", ignoreCase = true) -> performGlobalAction(GLOBAL_ACTION_HOME)
            clean.equals("BACK", ignoreCase = true) -> performGlobalAction(GLOBAL_ACTION_BACK)
            clean.equals("NOTIFICATIONS", ignoreCase = true) -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            clean.equals("SCROLL_DOWN", ignoreCase = true) -> {
                val dm = resources.displayMetrics
                performSwipe(dm.widthPixels / 2f, dm.heightPixels * 0.72f, dm.widthPixels / 2f, dm.heightPixels * 0.25f)
                true
            }
            clean.equals("SCROLL_UP", ignoreCase = true) -> {
                val dm = resources.displayMetrics
                performSwipe(dm.widthPixels / 2f, dm.heightPixels * 0.28f, dm.widthPixels / 2f, dm.heightPixels * 0.75f)
                true
            }
            clean.startsWith("CLICK:", ignoreCase = true) -> {
                val target = clean.substringAfter(":").trim()
                clickByText(target)
            }
            else -> false
        }
    }
}
