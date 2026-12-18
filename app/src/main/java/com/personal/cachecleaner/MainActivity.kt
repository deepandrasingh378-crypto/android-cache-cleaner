package com.personal.cachecleaner

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvAppCount: TextView
    private lateinit var btnEnableService: Button
    private lateinit var btnAutoClean: Button
    private lateinit var rvApps: RecyclerView

    private var userApps: List<AppItem> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        tvAppCount = findViewById(R.id.tvAppCount)
        btnEnableService = findViewById(R.id.btnEnableService)
        btnAutoClean = findViewById(R.id.btnAutoClean)
        rvApps = findViewById(R.id.rvApps)

        rvApps.layoutManager = LinearLayoutManager(this)
        loadInstalledUserApps()

        btnEnableService.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        btnAutoClean.setOnClickListener {
            if (CleanerManager.isCleaning) {
                CleanerManager.stopCleaning()
                updateUiState()
                return@setOnClickListener
            }

            if (!isAccessibilityServiceEnabled()) {
                Toast.makeText(
                    this,
                    "Please enable 'Cache Cleaner Auto-Tap' in Accessibility Settings first.",
                    Toast.LENGTH_LONG
                ).show()
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                return@setOnClickListener
            }

            if (userApps.isEmpty()) {
                Toast.makeText(this, "No user apps found.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            CleanerManager.startCleaning(this, userApps.map { it.packageName })
            updateUiState()
        }

        CleanerManager.onStatusChanged = { statusMsg ->
            runOnUiThread {
                tvStatus.text = statusMsg
                updateUiState()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        updateUiState()
    }

    private fun loadInstalledUserApps() {
        val pm = packageManager
        val installed = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        userApps = installed
            .filter { app ->
                val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                !isSystem && app.packageName != packageName
            }
            .map { app ->
                AppItem(
                    name = pm.getApplicationLabel(app).toString(),
                    packageName = app.packageName,
                    icon = pm.getApplicationIcon(app)
                )
            }
            .sortedBy { it.name.lowercase() }

        tvAppCount.text = "Installed User Apps (${userApps.size})"
        rvApps.adapter = AppAdapter(userApps) { item ->
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${item.packageName}")
            }
            startActivity(intent)
        }
    }

    private fun updateUiState() {
        val enabled = isAccessibilityServiceEnabled()
        if (CleanerManager.isCleaning) {
            btnAutoClean.text = "Stop Cleaning"
        } else {
            btnAutoClean.text = "Auto-Clean All"
            tvStatus.text = if (enabled) {
                "Ready: Accessibility Service is ON. Tap 'Auto-Clean All' to start."
            } else {
                "Action Needed: Tap 'Enable Service' and turn ON 'Cache Cleaner Auto-Tap'."
            }
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val am = getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        return enabledServices.any {
            it.resolveInfo.serviceInfo.packageName == packageName &&
                it.resolveInfo.serviceInfo.name == CacheCleanerService::class.java.name
        }
    }
}
