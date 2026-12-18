package com.personal.cachecleaner

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

object CleanerManager {
    @Volatile
    var isCleaning: Boolean = false
        private set

    private val queue: ArrayDeque<String> = ArrayDeque()
    var totalCount: Int = 0
        private set
    var processedCount: Int = 0
        private set
    var currentPackage: String? = null
        private set

    var onStatusChanged: ((String) -> Unit)? = null

    fun startCleaning(context: Context, packages: List<String>) {
        if (packages.isEmpty()) return
        queue.clear()
        queue.addAll(packages)
        totalCount = packages.size
        processedCount = 0
        isCleaning = true
        openNextApp(context)
    }

    fun openNextApp(context: Context) {
        if (!isCleaning) return

        val nextPkg = queue.removeFirstOrNull()
        if (nextPkg == null) {
            finishCleaning(context)
            return
        }

        currentPackage = nextPkg
        processedCount++
        onStatusChanged?.invoke("Cleaning $processedCount / $totalCount...")

        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$nextPkg")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NO_HISTORY)
        }
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            openNextApp(context)
        }
    }

    fun stopCleaning() {
        isCleaning = false
        queue.clear()
        currentPackage = null
        onStatusChanged?.invoke("Cleaning stopped ($processedCount / $totalCount checked).")
    }

    private fun finishCleaning(context: Context) {
        isCleaning = false
        currentPackage = null
        onStatusChanged?.invoke("Done! Checked $processedCount apps.")

        val backToApp = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        try {
            context.startActivity(backToApp)
        } catch (_: Exception) {
        }
    }
}
