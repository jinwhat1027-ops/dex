package com.example.dexbrowserswitcher

import android.app.Activity
import android.app.AlertDialog
import android.app.UiModeManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private val prefs by lazy { getSharedPreferences("browser_routes", MODE_PRIVATE) }
    private var pendingUri: Uri? = null
    private lateinit var statusText: TextView

    companion object {
        private const val KEY_PHONE = "phone_browser_package"
        private const val KEY_DEX = "dex_browser_package"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showHome()

        if (intent?.action == Intent.ACTION_VIEW && intent.data != null) {
            routeUrl(intent.data!!)
        } else {
            updateStatus()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Intent.ACTION_VIEW && intent.data != null) {
            routeUrl(intent.data!!)
        }
    }

    private fun showHome() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(28, 36, 28, 28)
        }

        val title = TextView(this).apply {
            text = "DeX Browser Switcher"
            textSize = 24f
            gravity = Gravity.CENTER
        }
        statusText = TextView(this).apply {
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 24)
        }

        val phoneButton = Button(this).apply {
            text = "일반 모드 브라우저 선택"
            setOnClickListener { chooseBrowser(KEY_PHONE) }
        }
        val dexButton = Button(this).apply {
            text = "DeX 모드 브라우저 선택"
            setOnClickListener { chooseBrowser(KEY_DEX) }
        }
        val refreshButton = Button(this).apply {
            text = "현재 모드 확인"
            setOnClickListener { updateStatus() }
        }

        listOf(title, statusText, phoneButton, dexButton, refreshButton).forEach {
            layout.addView(
                it,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 12 }
            )
        }
        setContentView(layout)
    }

    private fun updateStatus() {
        val dex = isSamsungDex()
        val phoneName = browserLabel(prefs.getString(KEY_PHONE, null))
        val dexName = browserLabel(prefs.getString(KEY_DEX, null))
        statusText.text = buildString {
            append("현재 환경: ")
            append(if (dex) "Samsung DeX" else "일반 모드")
            append("\n일반 모드: ")
            append(phoneName ?: "미설정")
            append("\nDeX 모드: ")
            append(dexName ?: "미설정")
        }
    }

    private fun chooseBrowser(key: String) {
        val candidates = findBrowsers()
        if (candidates.isEmpty()) {
            Toast.makeText(this, "선택할 수 있는 브라우저를 찾지 못했습니다.", Toast.LENGTH_LONG).show()
            return
        }

        val labels = candidates.map { it.second }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(if (key == KEY_DEX) "DeX 모드 브라우저" else "일반 모드 브라우저")
            .setItems(labels) { _, which ->
                val packageName = candidates[which].first
                prefs.edit().putString(key, packageName).apply()
                updateStatus()
                Toast.makeText(this, "${candidates[which].second} 선택 완료", Toast.LENGTH_SHORT).show()

                val uri = pendingUri
                if (uri != null) {
                    pendingUri = null
                    openInBrowser(packageName, uri)
                }
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun routeUrl(uri: Uri) {
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") {
            Toast.makeText(this, "HTTP 또는 HTTPS 링크만 처리할 수 있습니다.", Toast.LENGTH_LONG).show()
            return
        }

        val key = if (isSamsungDex()) KEY_DEX else KEY_PHONE
        val selectedPackage = prefs.getString(key, null)

        if (selectedPackage.isNullOrBlank() || !isInstalledBrowser(selectedPackage)) {
            pendingUri = uri
            chooseBrowser(key)
            return
        }
        openInBrowser(selectedPackage, uri)
    }

    private fun openInBrowser(packageName: String, uri: Uri) {
        try {
            val browserIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(packageName)
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
            startActivity(browserIntent)
        } catch (_: Exception) {
            Toast.makeText(this, "브라우저를 실행할 수 없습니다. 설정을 다시 선택해 주세요.", Toast.LENGTH_LONG).show()
            val key = if (isSamsungDex()) KEY_DEX else KEY_PHONE
            chooseBrowser(key)
        }
    }

    private fun findBrowsers(): List<Pair<String, String>> {
        val testIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }

        return packageManager.queryIntentActivities(testIntent, PackageManager.MATCH_DEFAULT_ONLY)
            .mapNotNull { resolveInfo ->
                val appInfo = resolveInfo.activityInfo?.applicationInfo ?: return@mapNotNull null
                val packageName = appInfo.packageName
                if (packageName == packageNameOfThisApp()) return@mapNotNull null
                val label = resolveInfo.loadLabel(packageManager)?.toString() ?: packageName
                packageName to label
            }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
    }

    private fun isInstalledBrowser(packageName: String): Boolean {
        return findBrowsers().any { it.first == packageName }
    }

    private fun browserLabel(packageName: String?): String? {
        if (packageName.isNullOrBlank()) return null
        return findBrowsers().firstOrNull { it.first == packageName }?.second
    }

    private fun packageNameOfThisApp(): String = applicationContext.packageName

    /**
     * Samsung's documented DeX configuration check is attempted first.
     * The UI_MODE_TYPE_DESK + 160 dpi check is a fallback for compatible desk-mode devices.
     */
    private fun isSamsungDex(): Boolean {
        try {
            val configClass = Configuration::class.java
            val enabledConstant = configClass.getField("SEM_DESKTOP_MODE_ENABLED").getInt(null)
            val currentValue = configClass.getField("semDesktopModeEnabled")
                .getInt(resources.configuration)
            if (currentValue == enabledConstant) return true
        } catch (_: ReflectiveOperationException) {
            // Non-Samsung device or Samsung firmware without these fields.
        } catch (_: RuntimeException) {
            // Continue to the generic fallback.
        }

        return try {
            val uiModeManager = getSystemService(UI_MODE_SERVICE) as UiModeManager
            val isDeskUi = uiModeManager.currentModeType == Configuration.UI_MODE_TYPE_DESK
            val isDexDensity = resources.displayMetrics.densityDpi == 160
            isDeskUi && isDexDensity
        } catch (_: Exception) {
            false
        }
    }
}
