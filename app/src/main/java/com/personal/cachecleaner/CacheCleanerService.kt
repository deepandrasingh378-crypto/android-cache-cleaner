package com.personal.cachecleaner

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class CacheCleanerService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var lastHandledPackage: String? = null
    private var clickedStorage = false
    private var clickedClearCache = false

    private val storageLabels = listOf(
        "storage & cache",
        "storage usage",
        "storage",
        "स्टोरेज"
    )

    private val clearCacheLabels = listOf(
        "clear cache",
        "कैश साफ़ करें",
        "कैश हटाएं"
    )

    private val timeoutRunnable = Runnable {
        if (CleanerManager.isCleaning) {
            moveToNextApp()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!CleanerManager.isCleaning) return
        val pkg = CleanerManager.currentPackage ?: return
        val root = rootInActiveWindow ?: return

        // Reset per-app state when a new app starts
        if (pkg != lastHandledPackage) {
            lastHandledPackage = pkg
            clickedStorage = false
            clickedClearCache = false
            scheduleTimeout(4500L)
        }

        // Step 1: Try clicking "Clear cache" directly if already visible on screen
        if (!clickedClearCache) {
            val clearNode = findNodeByLabels(root, clearCacheLabels, rejectData = true)
            if (clearNode != null) {
                val clickable = findClickableParent(clearNode)
                if (clickable != null && clickable.isEnabled) {
                    clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    clickedClearCache = true
                    handler.removeCallbacks(timeoutRunnable)
                    handler.postDelayed({ moveToNextApp() }, 450L)
                    return
                } else {
                    // Cache is already 0 B (button disabled) -> skip to next app
                    clickedClearCache = true
                    handler.removeCallbacks(timeoutRunnable)
                    handler.postDelayed({ moveToNextApp() }, 250L)
                    return
                }
            }
        }

        // Step 2: Otherwise click "Storage" / "Storage & cache" to enter the storage screen
        if (!clickedStorage) {
            val storageNode = findNodeByLabels(root, storageLabels, rejectData = false)
            if (storageNode != null) {
                val clickable = findClickableParent(storageNode)
                if (clickable != null && clickable.isEnabled) {
                    clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    clickedStorage = true
                    scheduleTimeout(3500L)
                }
            }
        }
    }

    private fun scheduleTimeout(delayMs: Long) {
        handler.removeCallbacks(timeoutRunnable)
        handler.postDelayed(timeoutRunnable, delayMs)
    }

    private fun moveToNextApp() {
        handler.removeCallbacks(timeoutRunnable)
        if (CleanerManager.isCleaning) {
            CleanerManager.openNextApp(applicationContext)
        }
    }

    private fun findNodeByLabels(
        root: AccessibilityNodeInfo,
        labels: List<String>,
        rejectData: Boolean
    ): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val text = node.text?.toString()?.trim()?.lowercase() ?: ""
            val desc = node.contentDescription?.toString()?.trim()?.lowercase() ?: ""
            val combined = "$text $desc".trim()

            if (combined.isNotEmpty()) {
                val isDangerous = rejectData && (
                    combined.contains("clear data") ||
                    combined.contains("clear storage") ||
                    combined.contains("clear all data") ||
                    combined.contains("डेटा साफ़")
                )
                if (!isDangerous && labels.any { combined.contains(it) }) {
                    return node
                }
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun findClickableParent(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        var current = node
        var depth = 0
        while (current != null && depth < 6) {
            if (current.isClickable) return current
            current = current.parent
            depth++
        }
        return null
    }

    override fun onInterrupt() {
        handler.removeCallbacks(timeoutRunnable)
        CleanerManager.stopCleaning()
    }

    override fun onDestroy() {
        handler.removeCallbacks(timeoutRunnable)
        super.onDestroy()
    }
}
