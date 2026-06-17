package com.cyvra.experiment.service

import android.accessibilityservice.AccessibilityService
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.cyvra.experiment.data.local.AppDatabase
import com.cyvra.experiment.ui.fakecrash.FakeCrashActivity
import com.cyvra.experiment.ui.lock.LockActivity
import com.cyvra.experiment.ui.webblocker.BlockedPageActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Collections

class InstallMonitorService : AccessibilityService() {

    companion object {
        private const val TAG = "InstallMonitor"

        // Prefixes for authorization types
        const val AUTH_PREFIX_FAKE_CRASH = "FC_"
        const val AUTH_PREFIX_LOCK = "LC_"

        val authorizedPackages: MutableSet<String> =
            Collections.synchronizedSet(mutableSetOf<String>())

        @Volatile
        var currentlyBlockingPackage: String? = null

        // Debounce: Waktu terakhir overlay diluncurkan per paket
        @Volatile
        private var lastBlockTimestamp: Long = 0L
        
        private const val DEBOUNCE_MS = 5000L // Jeda minimal 5 detik untuk cegah blink dari splash screen

        @Volatile
        var isInternalAction: Boolean = false // Flag untuk cegah clear session saat transisi layer

        /**
         * Reset debounce — dipanggil setelah user melewati satu layer (FC/Lock)
         * agar service bisa langsung re-trigger untuk layer berikutnya.
         */
        fun resetDebounce() {
            lastBlockTimestamp = 0L
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var database: AppDatabase? = null

    // ─── Browser URL Monitoring ──────────────────────────────────
    
    /** Known browser packages */
    private val browserPackages = setOf(
        "com.android.chrome",
        "com.chrome.beta",
        "com.chrome.dev",
        "com.chrome.canary",
        "org.mozilla.firefox",
        "org.mozilla.firefox_beta",
        "org.mozilla.fenix",
        "com.opera.browser",
        "com.opera.mini.native",
        "com.microsoft.emmx",
        "com.brave.browser",
        "com.sec.android.app.sbrowser",
        "com.UCMobile",
        "com.vivaldi.browser",
        "com.duckduckgo.mobile.android",
        "com.kiwibrowser.browser",
        "mark.via.gp",
        "org.bromite.bromite",
        "com.yandex.browser"
    )

    /** Resource IDs for URL bars in popular browsers */
    private val urlBarIds = listOf(
        "com.android.chrome:id/url_bar",
        "com.android.chrome:id/search_box_text",
        "com.chrome.beta:id/url_bar",
        "com.chrome.dev:id/url_bar",
        "com.chrome.canary:id/url_bar",
        "org.mozilla.firefox:id/url_bar_title",
        "org.mozilla.fenix:id/url_bar_title",
        "org.mozilla.fenix:id/mozac_browser_toolbar_url_view",
        "com.opera.browser:id/url_field",
        "com.opera.browser:id/address_bar_edit_text",
        "com.microsoft.emmx:id/url_bar",
        "com.brave.browser:id/url_bar",
        "com.sec.android.app.sbrowser:id/location_bar_edit_text",
        "com.vivaldi.browser:id/url_bar",
        "com.duckduckgo.mobile.android:id/omnibarTextInput",
        "com.kiwibrowser.browser:id/url_bar"
    )

    /** Debounce agar tidak spam check URL terlalu sering */
    @Volatile
    private var lastUrlCheckTime = 0L
    private val URL_CHECK_INTERVAL = 500L // minimal 500ms antar check

    /** Debounce blokir website — supaya tidak spam activity */
    @Volatile
    private var lastWebBlockTime = 0L
    private val WEB_BLOCK_DEBOUNCE = 3000L

    /** Cache blocked domains agar tidak query DB tiap event */
    @Volatile
    private var cachedBlockedDomains: Set<String> = emptySet()
    
    @Volatile
    private var lastDomainCacheTime = 0L
    private val DOMAIN_CACHE_TTL = 5000L // refresh tiap 5 detik

    // ─── Known launcher packages ─────────────────────────────────

    private val launcherPackages = setOf(
        "com.google.android.apps.nexuslauncher",
        "com.sec.android.app.launcher",
        "com.miui.home",
        "com.huawei.android.launcher",
        "com.oppo.launcher",
        "com.bbk.launcher2",
        "com.realme.launcher",
        "com.oneplus.launcher",
        "com.teslacoilsw.launcher",
        "com.microsoft.launcher",
        "com.actionlauncher.playstore",
        "com.lge.launcher2",
        "com.asus.launcher"
    )

    private fun getDatabase(): AppDatabase? {
        return try {
            if (database == null) {
                database = androidx.room.Room.databaseBuilder(
                    applicationContext,
                    AppDatabase::class.java,
                    "cyvra_database"
                ).fallbackToDestructiveMigration().build()
            }
            database
        } catch (e: Exception) {
            Log.e(TAG, "Failed to init database", e)
            null
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.d(TAG, "InstallMonitorService connected")
        // Load blocked domains on start
        refreshBlockedDomains()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val packageName = event.packageName?.toString() ?: return

        // ─── BROWSER URL CHECK (on content change) ───
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            if (isBrowser(packageName)) {
                val now = System.currentTimeMillis()
                if (now - lastUrlCheckTime > URL_CHECK_INTERVAL) {
                    lastUrlCheckTime = now
                    checkBrowserUrl(packageName)
                }
            }
            return  // Don't process content changes further (protect apps logic not needed)
        }

        // ─── ORIGINAL LOGIC: TYPE_WINDOW_STATE_CHANGED ───
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        // Also check URL on window state change for browsers
        if (isBrowser(packageName)) {
            checkBrowserUrl(packageName)
        }

        // 1. Skip our own app entirely
        if (packageName == applicationContext.packageName) return

        // 2. Check for package installers
        if (isPackageInstaller(packageName)) return

        // 3. Skip system UI & other system packages
        if (isSystemPackage(packageName)) return

        // 4. Launcher check -> Clear sessions
        if (isLauncher(packageName)) {
            if (isInternalAction) {
                Log.d(TAG, "Launcher detected (Internal) — keeping sessions")
                isInternalAction = false 
                return
            }
            
            if (authorizedPackages.isNotEmpty()) {
                Log.d(TAG, "Launcher detected (User) — clearing sessions")
                authorizedPackages.clear()
                currentlyBlockingPackage = null
            }
            return
        }

        // 5. Debounce: Jangan luncurkan overlay terlalu cepat
        val now = System.currentTimeMillis()
        if (currentlyBlockingPackage == packageName && (now - lastBlockTimestamp) < DEBOUNCE_MS) {
            return
        }

        // 6. Check protection status
        serviceScope.launch {
            try {
                val db = getDatabase() ?: return@launch
                val dao = db.protectedAppDao()
                val entity = dao.getProtectedApp(packageName) ?: return@launch

                // --- LAYER 1: FAKE CRASH ---
                if (entity.isProtected) {
                    val authKey = AUTH_PREFIX_FAKE_CRASH + packageName
                    if (!authorizedPackages.contains(authKey)) {
                        Log.d(TAG, "Triggering Fake Crash for $packageName")
                        currentlyBlockingPackage = packageName
                        lastBlockTimestamp = System.currentTimeMillis()

                        withContext(Dispatchers.Main) {
                            isInternalAction = true
                            performGlobalAction(GLOBAL_ACTION_HOME)
                        }
                        delay(500)
                        forceStopApp(packageName)
                        delay(300)

                        val crashIntent = FakeCrashActivity.createIntent(
                            applicationContext,
                            packageName,
                            entity.appName
                        )
                        startActivity(crashIntent)
                        return@launch
                    }
                }

                // --- LAYER 2: APP LOCK ---
                if (entity.isLocked) {
                    val authKey = AUTH_PREFIX_LOCK + packageName
                    if (!authorizedPackages.contains(authKey)) {
                        Log.d(TAG, "Triggering App Lock for $packageName")
                        currentlyBlockingPackage = packageName
                        lastBlockTimestamp = System.currentTimeMillis()

                        withContext(Dispatchers.Main) {
                            isInternalAction = true
                            performGlobalAction(GLOBAL_ACTION_HOME)
                        }
                        delay(500)
                        forceStopApp(packageName)
                        delay(300)

                        val lockIntent = LockActivity.createIntent(
                            applicationContext,
                            packageName,
                            entity.appName
                        )
                        startActivity(lockIntent)
                        return@launch
                    }
                }

            } catch (e: Exception) {
                Log.e(TAG, "Error checking protection status", e)
            }
        }
    }

    // ─── Browser URL Checking ────────────────────────────────────

    private fun isBrowser(packageName: String): Boolean {
        return browserPackages.contains(packageName) || packageName.contains("browser")
    }

    private fun checkBrowserUrl(browserPackage: String) {
        try {
            val rootNode = rootInActiveWindow ?: return
            val url = extractUrl(rootNode, browserPackage)
            rootNode.recycle()

            if (url.isNullOrBlank()) return

            val domain = extractDomain(url) ?: return

            // Refresh cached domains if needed
            val now = System.currentTimeMillis()
            if (now - lastDomainCacheTime > DOMAIN_CACHE_TTL) {
                refreshBlockedDomains()
            }

            if (isDomainBlocked(domain)) {
                // Debounce: jangan spam block
                if (now - lastWebBlockTime < WEB_BLOCK_DEBOUNCE) return
                lastWebBlockTime = now

                Log.d(TAG, "🚫 BLOCKED WEBSITE: $domain (from $browserPackage)")

                // Press BACK to leave the page
                performGlobalAction(GLOBAL_ACTION_BACK)

                // Show blocked page
                val intent = BlockedPageActivity.createIntent(applicationContext, domain)
                startActivity(intent)
            }
        } catch (e: Exception) {
            // Silently ignore — some browsers might not expose URL
        }
    }

    /**
     * Extract URL text from browser's address bar using accessibility nodes
     */
    private fun extractUrl(rootNode: AccessibilityNodeInfo, browserPackage: String): String? {
        // Method 1: Try known resource IDs
        for (resId in urlBarIds) {
            if (resId.startsWith(browserPackage) || resId.startsWith("com.android.chrome")) {
                try {
                    val nodes = rootNode.findAccessibilityNodeInfosByViewId(resId)
                    if (!nodes.isNullOrEmpty()) {
                        val text = nodes[0].text?.toString()
                        nodes.forEach { it.recycle() }
                        if (!text.isNullOrBlank()) return text
                    }
                } catch (_: Exception) {}
            }
        }

        // Method 2: Generic — search for URL bar pattern (EditText with URL-like content)
        return findUrlInNodeTree(rootNode, 0)
    }

    /**
     * Recursively search node tree for URL-like text content (max depth 8)
     */
    private fun findUrlInNodeTree(node: AccessibilityNodeInfo, depth: Int): String? {
        if (depth > 8) return null

        try {
            val text = node.text?.toString()
            if (!text.isNullOrBlank() && looksLikeUrl(text)) {
                return text
            }

            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                val result = findUrlInNodeTree(child, depth + 1)
                child.recycle()
                if (result != null) return result
            }
        } catch (_: Exception) {}

        return null
    }

    /** Simple heuristic: does this text look like a URL? */
    private fun looksLikeUrl(text: String): Boolean {
        val t = text.trim().lowercase()
        // Must contain a dot, no spaces, and look domain-like
        return t.contains(".") && 
               !t.contains(" ") && 
               t.length > 4 &&
               t.length < 500 &&
               (t.contains(".com") || t.contains(".net") || t.contains(".org") || 
                t.contains(".id") || t.contains(".co") || t.contains(".io") ||
                t.contains(".dev") || t.contains(".me") || t.contains(".xyz") ||
                t.startsWith("http") || t.startsWith("www."))
    }

    /**
     * Extract bare domain from URL text
     * e.g. "https://m.facebook.com/page/123" → "m.facebook.com"
     */
    private fun extractDomain(urlText: String): String? {
        var cleaned = urlText.trim().lowercase()
        cleaned = cleaned.removePrefix("https://")
        cleaned = cleaned.removePrefix("http://")
        cleaned = cleaned.removePrefix("www.")
        val domain = cleaned.split("/").firstOrNull() ?: return null
        return if (domain.contains(".") && domain.length > 3) domain else null
    }

    private fun isDomainBlocked(domain: String): Boolean {
        for (blocked in cachedBlockedDomains) {
            if (domain == blocked || domain.endsWith(".$blocked")) return true
        }
        return false
    }

    private fun refreshBlockedDomains() {
        serviceScope.launch {
            try {
                val db = getDatabase() ?: return@launch
                val domains = db.blockedWebsiteDao().getEnabledDomains()
                cachedBlockedDomains = domains.map { it.lowercase().trim() }.toSet()
                lastDomainCacheTime = System.currentTimeMillis()
                Log.d(TAG, "Refreshed blocked domains: $cachedBlockedDomains")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to refresh blocked domains", e)
            }
        }
    }

    // ─── Existing helpers ────────────────────────────────────────

    private fun isPackageInstaller(packageName: String): Boolean {
        return packageName == "com.google.android.packageinstaller" ||
               packageName == "com.android.packageinstaller" ||
               packageName == "com.samsung.android.packageinstaller" ||
               packageName == "com.miui.packageinstaller" ||
               packageName == "com.google.android.permissioncontroller" ||
               packageName == "com.android.permissioncontroller" ||
               packageName == "com.android.vending" ||
               packageName == "com.android.documentsui" ||
               packageName == "com.google.android.documentsui" ||
               packageName == "com.android.providers.downloads.ui" ||
               packageName == "com.android.providers.downloads" ||
               packageName == "com.google.android.apps.nbu.files" ||
               packageName == "com.mi.android.globalFileexplorer" ||
               packageName == "com.sec.android.app.myfiles" ||
               packageName.contains("packageinstaller") ||
               packageName.contains("filemanager") ||
               packageName.contains("documentsui") ||
               packageName == "com.android.vpndialogs"
    }

    private fun isLauncher(packageName: String): Boolean {
        if (launcherPackages.contains(packageName)) return true
        try {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
            }
            val resolveInfo = applicationContext.packageManager.resolveActivity(
                homeIntent, 0
            )
            if (resolveInfo?.activityInfo?.packageName == packageName) {
                return true
            }
        } catch (_: Exception) {}
        return false
    }

    private fun isSystemPackage(packageName: String): Boolean {
        return packageName.startsWith("com.android.systemui") ||
               packageName == "android" ||
               packageName == "com.android.settings" ||
               packageName == "com.android.launcher" ||
               packageName == "com.android.launcher3"
    }

    private fun forceStopApp(packageName: String) {
        try {
            val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            am?.killBackgroundProcesses(packageName)
            Log.d(TAG, "Force-stopped background processes: $packageName")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to force-stop $packageName", e)
        }
    }

    override fun onInterrupt() {
        Log.d(TAG, "Service Interrupted")
    }

    override fun onDestroy() {
        serviceScope.cancel()
        database?.close()
        super.onDestroy()
    }
}
