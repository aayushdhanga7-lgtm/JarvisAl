package com.jarvis.assistant.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * User-authorized AccessibilityService for safe phone control fallback.
 * - Strictly blocks banking, payment, wallet, authenticator, and password manager apps.
 * - Never enters text into password fields.
 * - Treats on-screen text strictly as untrusted data, never as commands.
 */
class JarvisAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString()
        if (!pkg.isNullOrBlank()) {
            currentForegroundPackage = pkg
        }
    }

    override fun onInterrupt() {
        // No persistent speech output held here
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun isCurrentAppRestricted(): Boolean = isRestrictedPackage(currentForegroundPackage)

    fun inspectScreenSummary(maxItems: Int = 12): ScreenInspection {
        val pkg = currentForegroundPackage
        if (isRestrictedPackage(pkg)) {
            return ScreenInspection(
                packageName = pkg,
                blocked = true,
                reason = "Blocked sensitive app category (banking/payment/wallet/authenticator/password).",
                visibleLabels = emptyList()
            )
        }
        val root = rootInActiveWindow ?: return ScreenInspection(pkg, false, "No active window.", emptyList())
        val labels = mutableListOf<String>()
        collectVisibleLabels(root, labels, maxItems)
        return ScreenInspection(pkg, false, "OK", labels)
    }

    private fun collectVisibleLabels(node: AccessibilityNodeInfo?, out: MutableList<String>, limit: Int) {
        if (node == null || out.size >= limit) return
        if (!node.isPassword) {
            val txt = node.text?.toString()?.trim()
            val desc = node.contentDescription?.toString()?.trim()
            val best = if (!txt.isNullOrBlank()) txt else desc
            if (!best.isNullOrBlank() && best.length <= 60) {
                out.add(best)
            }
        }
        for (i in 0 until node.childCount) {
            collectVisibleLabels(node.getChild(i), out, limit)
            if (out.size >= limit) return
        }
    }

    fun performScroll(forward: Boolean): ActionOutcome {
        if (isCurrentAppRestricted()) {
            return ActionOutcome(false, "Blocked on protected app: $currentForegroundPackage")
        }
        val root = rootInActiveWindow
        val scrolledNode = if (root != null) findAndScroll(root, forward) else false
        if (scrolledNode) return ActionOutcome(true, "Scrolled ${if (forward) "down" else "up"} and verified node action.")

        // Gesture fallback
        val dm = resources.displayMetrics
        val startX = dm.widthPixels * 0.5f
        val startY = if (forward) dm.heightPixels * 0.75f else dm.heightPixels * 0.28f
        val endY = if (forward) dm.heightPixels * 0.28f else dm.heightPixels * 0.75f
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(startX, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 280L))
            .build()
        val dispatched = dispatchGesture(gesture, null, null)
        return ActionOutcome(dispatched, if (dispatched) "Scroll gesture dispatched." else "Could not dispatch scroll gesture.")
    }

    private fun findAndScroll(node: AccessibilityNodeInfo, forward: Boolean): Boolean {
        val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        if (node.isScrollable && node.performAction(action)) {
            return true
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (findAndScroll(child, forward)) return true
        }
        return false
    }

    fun tapVisibleElement(queryText: String): ActionOutcome {
        if (isCurrentAppRestricted()) {
            return ActionOutcome(false, "Blocked on protected app: $currentForegroundPackage")
        }
        val clean = queryText.trim()
        if (clean.isEmpty()) return ActionOutcome(false, "Target label is empty.")
        val root = rootInActiveWindow ?: return ActionOutcome(false, "No active window to inspect.")
        val target = findNodeByText(root, clean)
            ?: return ActionOutcome(false, "No visible element matching \"$clean\" found on screen.")

        if (target.isPassword) return ActionOutcome(false, "Refusing to interact with password field.")
        if (target.isClickable && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return ActionOutcome(true, "Tapped \"$clean\".")
        }
        var parent = target.parent
        while (parent != null) {
            if (parent.isClickable && parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return ActionOutcome(true, "Tapped container for \"$clean\".")
            }
            parent = parent.parent
        }
        val bounds = Rect()
        target.getBoundsInScreen(bounds)
        val path = Path().apply { moveTo(bounds.exactCenterX(), bounds.exactCenterY()) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 80))
            .build()
        val ok = dispatchGesture(gesture, null, null)
        return ActionOutcome(ok, if (ok) "Dispatched tap at \"$clean\"." else "Tap failed for \"$clean\".")
    }

    private fun findNodeByText(node: AccessibilityNodeInfo, query: String): AccessibilityNodeInfo? {
        val t = node.text?.toString().orEmpty()
        val d = node.contentDescription?.toString().orEmpty()
        if (t.contains(query, ignoreCase = true) || d.contains(query, ignoreCase = true)) {
            return node
        }
        for (i in 0 until node.childCount) {
            val found = node.getChild(i)?.let { findNodeByText(it, query) }
            if (found != null) return found
        }
        return null
    }

    fun enterNonSensitiveText(text: String): ActionOutcome {
        if (isCurrentAppRestricted()) {
            return ActionOutcome(false, "Blocked on protected app: $currentForegroundPackage")
        }
        val root = rootInActiveWindow ?: return ActionOutcome(false, "No active window.")
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: findEditableNode(root)
            ?: return ActionOutcome(false, "No non-sensitive input field is focused.")
        if (focused.isPassword) {
            return ActionOutcome(false, "Security policy blocked entering text into a password field.")
        }
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        return ActionOutcome(ok, if (ok) "Entered non-sensitive text." else "Input field rejected text entry.")
    }

    private fun findEditableNode(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isEditable && !node.isPassword) return node
        for (i in 0 until node.childCount) {
            val found = node.getChild(i)?.let { findEditableNode(it) }
            if (found != null) return found
        }
        return null
    }

    data class ScreenInspection(
        val packageName: String,
        val blocked: Boolean,
        val reason: String,
        val visibleLabels: List<String>
    )

    data class ActionOutcome(
        val success: Boolean,
        val message: String
    )

    companion object {
        @Volatile
        var instance: JarvisAccessibilityService? = null
            private set

        @Volatile
        var currentForegroundPackage: String = ""
            private set

        fun isConnected(): Boolean = instance != null

        private val BLOCKED_PACKAGES = setOf(
            "com.google.android.apps.walletnfcrel",
            "com.google.android.apps.nbu.paisa.user",
            "com.phonepe.app",
            "net.one97.paytm",
            "in.org.npci.upiapp",
            "com.paypal.android.p2pmobile",
            "com.authy.authy",
            "com.google.android.apps.authenticator2",
            "com.microsoft.azureauthenticator",
            "com.x8bit.bitwarden",
            "com.agilebits.onepassword",
            "com.lastpass.lpandroid",
            "keepass2android.keepass2android",
            "com.dashlane"
        )

        private val BLOCKED_KEYWORDS = listOf(
            "bank", "banking", "wallet", "upi", "paytm", "phonepe",
            "gpay", "paypal", "authenticator", "password", "keepass",
            "bitwarden", "1password", "lastpass", "crypto", "binance", "coinbase"
        )

        fun isRestrictedPackage(packageName: String): Boolean {
            if (packageName.isBlank()) return false
            val lower = packageName.lowercase()
            if (lower in BLOCKED_PACKAGES) return true
            return BLOCKED_KEYWORDS.any { lower.contains(it) }
        }
    }
}
