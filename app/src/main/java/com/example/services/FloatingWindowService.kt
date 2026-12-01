package com.example.services

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.http.SslError
import android.os.Build
import android.os.IBinder
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.EditorInfo
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import androidx.core.app.NotificationCompat
import androidx.core.widget.ImageViewCompat
import com.example.FloatBrowserApplication
import com.example.MainActivity
import com.example.R
import com.example.browser.UserAgentManager
import com.example.core.permissions.PermissionHelper
import com.example.core.security.UrlSecurityValidator
import com.example.data.models.FloatingWindowState
import kotlin.math.abs
import kotlin.math.roundToInt

class FloatingWindowService : Service() {

    companion object {
        const val ACTION_ADD_WINDOW = "com.example.action.ADD_FLOATING_WINDOW"
        const val ACTION_REMOVE_WINDOW = "com.example.action.REMOVE_FLOATING_WINDOW"
        const val ACTION_SYNC_WINDOWS = "com.example.action.SYNC_FLOATING_WINDOWS"
        const val ACTION_BRING_TO_FRONT = "com.example.action.BRING_FLOATING_TO_FRONT"
        const val ACTION_STOP_ALL = "com.example.action.STOP_ALL_FLOATING"
        const val EXTRA_WINDOW_ID = "extra_window_id"

        private const val CHANNEL_ID = "ba_floating_overlay_channel"
        private const val NOTIFICATION_ID = 4101
    }

    private enum class ResizeDirection {
        TOP_LEFT,
        TOP_RIGHT,
        BOTTOM_LEFT,
        BOTTOM_RIGHT,
        LEFT,
        RIGHT,
        BOTTOM
    }

    private data class OverlayEntry(
        val windowId: String,
        var windowRoot: ViewGroup? = null,
        var cardBackground: GradientDrawable? = null,
        var windowParams: WindowManager.LayoutParams? = null,
        var webView: WebView? = null,
        var urlInput: EditText? = null,
        var securityIcon: ImageView? = null,
        var maxBtn: ImageButton? = null,
        var backBtn: ImageButton? = null,
        var forwardBtn: ImageButton? = null,
        var reloadBtn: ImageButton? = null,
        var desktopBtn: ImageButton? = null,
        var progressBar: ProgressBar? = null,
        var bubbleRoot: ViewGroup? = null,
        var bubbleParams: WindowManager.LayoutParams? = null,
        var bubbleSpinner: ProgressBar? = null,
        var isCurrentlyMinimized: Boolean = false
    )

    private var windowManager: WindowManager? = null
    private val app by lazy { application as FloatBrowserApplication }
    private val floatingManager by lazy { app.container.floatingWindowManager }
    private val browserManager by lazy { app.container.browserManager }
    private val overlays = linkedMapOf<String, OverlayEntry>()

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!PermissionHelper.canDrawOverlays(this)) {
            stopSelfSafely()
            return START_NOT_STICKY
        }

        runCatching { startOverlayForeground() }.onFailure {
            stopSelfSafely()
            return START_NOT_STICKY
        }

        when (intent?.action) {
            ACTION_STOP_ALL -> {
                removeAllOverlays()
                stopSelfSafely()
                return START_NOT_STICKY
            }
            ACTION_REMOVE_WINDOW -> {
                val id = intent.getStringExtra(EXTRA_WINDOW_ID)
                if (id != null) removeOverlay(id)
                syncAllWithManager()
            }
            ACTION_BRING_TO_FRONT -> {
                val id = intent.getStringExtra(EXTRA_WINDOW_ID)
                if (id != null) {
                    overlays[id]?.let { entry ->
                        val state = floatingManager.windows.value.firstOrNull { it.id == id }
                        if (state != null) {
                            detachViewsOnly(entry)
                            attachAppropriateView(entry, state)
                        }
                    }
                }
            }
            ACTION_ADD_WINDOW, ACTION_SYNC_WINDOWS, null -> {
                syncAllWithManager()
            }
        }

        updateForegroundNotification()
        if (floatingManager.windows.value.isEmpty() && overlays.isEmpty()) {
            stopSelfSafely()
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val wm = windowManager ?: return
        val dm = resources.displayMetrics
        val maxW = dm.widthPixels
        val maxH = dm.heightPixels
        overlays.values.forEach { entry ->
            entry.windowParams?.let { lp ->
                if (entry.windowRoot?.isAttachedToWindow == true) {
                    lp.width = lp.width.coerceAtMost(maxW - dp(16))
                    lp.height = lp.height.coerceAtMost(maxH - dp(80))
                    lp.x = lp.x.coerceIn(0, (maxW - lp.width).coerceAtLeast(0))
                    lp.y = lp.y.coerceIn(dp(24), (maxH - lp.height).coerceAtLeast(dp(24)))
                    runCatching { wm.updateViewLayout(entry.windowRoot, lp) }
                }
            }
            entry.bubbleParams?.let { bp ->
                if (entry.bubbleRoot?.isAttachedToWindow == true) {
                    bp.x = bp.x.coerceIn(0, (maxW - dp(72)).coerceAtLeast(0))
                    bp.y = bp.y.coerceIn(dp(32), (maxH - dp(120)).coerceAtLeast(dp(32)))
                    runCatching { wm.updateViewLayout(entry.bubbleRoot, bp) }
                }
            }
        }
    }

    override fun onDestroy() {
        removeAllOverlays()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun syncAllWithManager() {
        val desired = floatingManager.windows.value
        val desiredIds = desired.map { it.id }.toSet()

        val toRemove = overlays.keys.filter { it !in desiredIds }
        toRemove.forEach { removeOverlay(it) }

        desired.forEach { state ->
            val entry = overlays.getOrPut(state.id) { createOverlayEntry(state) }
            entry.windowRoot?.alpha = state.alpha
            attachAppropriateView(entry, state)
        }
    }

    private fun attachAppropriateView(entry: OverlayEntry, state: FloatingWindowState) {
        val wm = windowManager ?: return
        if (state.isMinimized) {
            if (entry.windowRoot?.isAttachedToWindow == true) {
                runCatching { wm.removeView(entry.windowRoot) }
            }
            if (entry.bubbleRoot?.isAttachedToWindow != true) {
                val bp = entry.bubbleParams ?: defaultBubbleParams(state)
                entry.bubbleParams = bp
                runCatching {
                    wm.addView(entry.bubbleRoot, bp)
                    entry.bubbleRoot?.let { playBubbleEntrance(it) }
                }
            }
            entry.isCurrentlyMinimized = true
        } else {
            if (entry.bubbleRoot?.isAttachedToWindow == true) {
                runCatching { wm.removeView(entry.bubbleRoot) }
            }
            val lp = entry.windowParams ?: defaultWindowParams(state)
            if (state.isMaximized) {
                val dm = resources.displayMetrics
                lp.x = dp(8)
                lp.y = dp(32)
                lp.width = (dm.widthPixels - dp(16)).coerceAtLeast(dp(260))
                lp.height = (dm.heightPixels - dp(84)).coerceAtLeast(dp(320))
            } else {
                lp.x = state.x
                lp.y = state.y
                lp.width = state.width
                lp.height = state.height
            }
            entry.windowParams = lp
            entry.maxBtn?.setImageResource(
                if (state.isMaximized) R.drawable.ic_float_restore_size else R.drawable.ic_float_maximize
            )
            entry.maxBtn?.contentDescription = if (state.isMaximized) "Restore size" else "Maximize"

            val wasAttached = entry.windowRoot?.isAttachedToWindow == true
            if (wasAttached) {
                runCatching { wm.updateViewLayout(entry.windowRoot, lp) }
            } else {
                runCatching {
                    wm.addView(entry.windowRoot, lp)
                    entry.windowRoot?.let { playWindowEntrance(it, state.alpha) }
                }
            }
            entry.isCurrentlyMinimized = false
        }
    }

    private fun playWindowEntrance(view: View, targetAlpha: Float) {
        view.scaleX = 0.91f
        view.scaleY = 0.91f
        view.alpha = 0f
        view.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(targetAlpha)
            .setDuration(220L)
            .setInterpolator(DecelerateInterpolator(1.6f))
            .start()
    }

    private fun playBubbleEntrance(view: View) {
        view.scaleX = 0.65f
        view.scaleY = 0.65f
        view.alpha = 0f
        view.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(240L)
            .setInterpolator(OvershootInterpolator(1.4f))
            .start()
    }

    private fun animateAndMinimize(entry: OverlayEntry, windowId: String) {
        val root = entry.windowRoot
        if (root == null || !root.isAttachedToWindow) {
            floatingManager.minimizeWindow(windowId)
            return
        }
        root.animate()
            .scaleX(0.86f)
            .scaleY(0.86f)
            .alpha(0f)
            .setDuration(140L)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                root.scaleX = 1f
                root.scaleY = 1f
                floatingManager.minimizeWindow(windowId)
            }
            .start()
    }

    private fun animateAndClose(entry: OverlayEntry, windowId: String) {
        val root = entry.windowRoot
        if (root == null || !root.isAttachedToWindow) {
            floatingManager.closeWindow(windowId)
            return
        }
        root.animate()
            .scaleX(0.88f)
            .scaleY(0.88f)
            .alpha(0f)
            .setDuration(140L)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                floatingManager.closeWindow(windowId)
            }
            .start()
    }

    private fun detachViewsOnly(entry: OverlayEntry) {
        val wm = windowManager ?: return
        if (entry.windowRoot?.isAttachedToWindow == true) {
            runCatching { wm.removeView(entry.windowRoot) }
        }
        if (entry.bubbleRoot?.isAttachedToWindow == true) {
            runCatching { wm.removeView(entry.bubbleRoot) }
        }
    }

    private fun removeOverlay(id: String) {
        val entry = overlays.remove(id) ?: return
        detachViewsOnly(entry)
        entry.webView?.let { wv ->
            runCatching {
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.stopLoading()
                wv.loadUrl("about:blank")
                wv.destroy()
            }
        }
    }

    private fun removeAllOverlays() {
        val keys = overlays.keys.toList()
        keys.forEach { removeOverlay(it) }
    }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun createOverlayEntry(state: FloatingWindowState): OverlayEntry {
        val entry = OverlayEntry(windowId = state.id)

        val overlayContainer = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
        }

        val cardBg = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = dp(18).toFloat()
            setStroke(dp(1), Color.parseColor("#E2E8F0"))
        }
        entry.cardBackground = cardBg

        val rootCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg
            elevation = dp(12).toFloat()
            clipToOutline = true
        }

        // Sleek minimal drag handle bar at the top (no visual icon clutter)
        val dragHeader = FrameLayout(this).apply {
            setBackgroundColor(Color.WHITE)
            setPadding(dp(24), dp(8), dp(24), dp(4))
            contentDescription = "Drag floating window"
        }
        val dragPill = View(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CBD5E1"))
                cornerRadius = dp(3).toFloat()
            }
        }
        dragHeader.addView(
            dragPill,
            FrameLayout.LayoutParams(dp(38), dp(4), Gravity.CENTER)
        )

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(2), dp(10), dp(6))
            setBackgroundColor(Color.WHITE)
        }

        val urlPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F1F5F9"))
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor("#E2E8F0"))
            }
            setPadding(dp(10), dp(5), dp(10), dp(5))
        }

        val securityIcon = ImageView(this).apply {
            val isHttps = UrlSecurityValidator.isSecureHttps(state.url)
            setImageResource(if (isHttps) R.drawable.ic_float_lock else R.drawable.ic_float_globe)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            contentDescription = if (isHttps) "HTTPS secure" else "Web page"
        }

        val urlInput = EditText(this).apply {
            setText(state.url)
            hint = "Search or enter URL"
            setTextColor(Color.parseColor("#17191C"))
            setHintTextColor(Color.parseColor("#737780"))
            textSize = 12f
            typeface = Typeface.MONOSPACE
            maxLines = 1
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_GO
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            background = null
            setPadding(dp(6), dp(2), dp(4), dp(2))
        }

        securityIcon.setOnClickListener {
            urlInput.requestFocus()
            urlInput.selectAll()
        }

        urlPill.addView(securityIcon, LinearLayout.LayoutParams(dp(15), dp(15)))
        urlPill.addView(
            urlInput,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )

        val minimizeBtn = createToolbarIconButton(
            resId = R.drawable.ic_float_minimize,
            tintHex = "#2563EB",
            bgHex = "#EFF6FF",
            desc = "Minimize to bubble"
        ) {
            animateAndMinimize(entry, state.id)
        }
        val maxBtn = createToolbarIconButton(
            resId = R.drawable.ic_float_maximize,
            tintHex = "#17191C",
            bgHex = "#F1F5F9",
            desc = "Maximize window"
        ) {
            floatingManager.toggleMaximize(state.id)
        }
        val closeBtn = createToolbarIconButton(
            resId = R.drawable.ic_float_close,
            tintHex = "#DC2626",
            bgHex = "#FEF2F2",
            desc = "Close floating window"
        ) {
            animateAndClose(entry, state.id)
        }

        topBar.addView(
            urlPill,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
        )
        topBar.addView(
            minimizeBtn,
            LinearLayout.LayoutParams(dp(32), dp(32)).apply { marginEnd = dp(4) }
        )
        topBar.addView(
            maxBtn,
            LinearLayout.LayoutParams(dp(32), dp(32)).apply { marginEnd = dp(4) }
        )
        topBar.addView(closeBtn, LinearLayout.LayoutParams(dp(32), dp(32)))

        val navBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(2), dp(10), dp(6))
            setBackgroundColor(Color.WHITE)
        }

        var isDesktopActive = state.isDesktopMode
        var isCurrentlyLoading = false

        val webView = WebView(this).apply {
            settings.apply {
                javaScriptEnabled = browserManager.currentPreferences.javaScriptEnabled
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
                useWideViewPort = true
                loadWithOverviewMode = isDesktopActive
                userAgentString = UserAgentManager.resolveUserAgent(
                    this@FloatingWindowService,
                    browserManager.currentPreferences.userAgentMode,
                    browserManager.currentPreferences.customUserAgentString,
                    isDesktopActive
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    safeBrowsingEnabled = true
                }
            }
        }

        val backBtn = createToolbarIconButton(
            resId = R.drawable.ic_float_back,
            tintHex = "#17191C",
            bgHex = "#F8FAFC",
            desc = "Back"
        ) {
            if (webView.canGoBack()) webView.goBack()
        }.apply {
            isEnabled = false
            alpha = 0.32f
        }

        val forwardBtn = createToolbarIconButton(
            resId = R.drawable.ic_float_forward,
            tintHex = "#17191C",
            bgHex = "#F8FAFC",
            desc = "Forward"
        ) {
            if (webView.canGoForward()) webView.goForward()
        }.apply {
            isEnabled = false
            alpha = 0.32f
        }

        val reloadBtn = createToolbarIconButton(
            resId = R.drawable.ic_float_reload,
            tintHex = "#2563EB",
            bgHex = "#EFF6FF",
            desc = "Reload"
        ) {
            if (isCurrentlyLoading) {
                webView.stopLoading()
            } else {
                webView.reload()
            }
        }

        val homeBtn = createToolbarIconButton(
            resId = R.drawable.ic_float_home,
            tintHex = "#17191C",
            bgHex = "#F8FAFC",
            desc = "Home"
        ) {
            val homeUrl = UrlSecurityValidator.resolveInputToUrl(
                browserManager.currentPreferences.homepageUrl,
                browserManager.currentPreferences.searchEngine
            )
            webView.loadUrl(homeUrl)
        }

        lateinit var desktopBtn: ImageButton
        desktopBtn = createToolbarIconButton(
            resId = R.drawable.ic_float_desktop,
            tintHex = if (isDesktopActive) "#2563EB" else "#64748B",
            bgHex = if (isDesktopActive) "#EFF6FF" else "#F8FAFC",
            desc = "Toggle desktop site"
        ) {
            isDesktopActive = !isDesktopActive
            webView.settings.loadWithOverviewMode = isDesktopActive
            webView.settings.userAgentString = UserAgentManager.resolveUserAgent(
                this@FloatingWindowService,
                browserManager.currentPreferences.userAgentMode,
                browserManager.currentPreferences.customUserAgentString,
                isDesktopActive
            )
            ImageViewCompat.setImageTintList(
                desktopBtn,
                ColorStateList.valueOf(Color.parseColor(if (isDesktopActive) "#2563EB" else "#64748B"))
            )
            (desktopBtn.background as? GradientDrawable)?.setColor(
                Color.parseColor(if (isDesktopActive) "#EFF6FF" else "#F8FAFC")
            )
            floatingManager.updateWindow(state.id) { it.copy(isDesktopMode = isDesktopActive) }
            webView.reload()
        }

        val openMainBtn = createToolbarIconButton(
            resId = R.drawable.ic_float_open_full,
            tintHex = "#17191C",
            bgHex = "#F8FAFC",
            desc = "Open in full browser"
        ) {
            val currentUrl = webView.url ?: state.url
            browserManager.createTab(url = currentUrl, makeActive = true)
            val launchIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(MainActivity.EXTRA_OPEN_BROWSER_URL, currentUrl)
            }
            startActivity(launchIntent)
        }

        navBar.addView(backBtn, LinearLayout.LayoutParams(dp(34), dp(30)).apply { marginEnd = dp(4) })
        navBar.addView(forwardBtn, LinearLayout.LayoutParams(dp(34), dp(30)).apply { marginEnd = dp(4) })
        navBar.addView(reloadBtn, LinearLayout.LayoutParams(dp(34), dp(30)).apply { marginEnd = dp(4) })
        navBar.addView(homeBtn, LinearLayout.LayoutParams(dp(34), dp(30)).apply { marginEnd = dp(4) })
        navBar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        navBar.addView(desktopBtn, LinearLayout.LayoutParams(dp(34), dp(30)).apply { marginEnd = dp(4) })
        navBar.addView(openMainBtn, LinearLayout.LayoutParams(dp(34), dp(30)))

        val dividerLine = View(this).apply {
            setBackgroundColor(Color.parseColor("#E8EAED"))
        }

        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            visibility = View.GONE
            progressTintList = ColorStateList.valueOf(Color.parseColor("#2563EB"))
            progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#E2E8F0"))
        }

        fun updateNavStates(view: WebView?, pageUrl: String, loading: Boolean) {
            isCurrentlyLoading = loading
            val canBack = view?.canGoBack() ?: false
            val canFwd = view?.canGoForward() ?: false
            backBtn.isEnabled = canBack
            backBtn.alpha = if (canBack) 1f else 0.32f
            forwardBtn.isEnabled = canFwd
            forwardBtn.alpha = if (canFwd) 1f else 0.32f

            reloadBtn.setImageResource(if (loading) R.drawable.ic_float_stop else R.drawable.ic_float_reload)
            reloadBtn.contentDescription = if (loading) "Stop loading" else "Reload"

            val isHttps = UrlSecurityValidator.isSecureHttps(pageUrl)
            securityIcon.setImageResource(if (isHttps) R.drawable.ic_float_lock else R.drawable.ic_float_globe)
            securityIcon.contentDescription = if (isHttps) "HTTPS secure" else "Web page"
        }

        webView.webViewClient = object : WebViewClient() {
            @Volatile
            private var trackedPageUrl: String = state.url

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return false
                return !UrlSecurityValidator.isAllowedWebNavigation(url)
            }

            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                if (request == null) return null
                return browserManager.adBlockerEngine.shouldBlock(
                    request = request,
                    currentPageUrl = trackedPageUrl,
                    sessionId = state.id,
                    onBlockedCallback = {}
                )
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                val safeUrl = url.orEmpty()
                if (safeUrl.isNotEmpty()) trackedPageUrl = safeUrl
                if (!urlInput.hasFocus()) {
                    urlInput.setText(safeUrl)
                }
                progressBar.visibility = View.VISIBLE
                entry.bubbleSpinner?.visibility = View.VISIBLE
                updateNavStates(view, safeUrl, loading = true)
                floatingManager.updateWindow(state.id) {
                    it.copy(url = safeUrl, isLoading = true, progress = 15)
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                val finalUrl = url ?: view?.url.orEmpty()
                if (finalUrl.isNotEmpty()) trackedPageUrl = finalUrl
                val title = view?.title.orEmpty().ifBlank { UrlSecurityValidator.extractHost(finalUrl) }
                if (!urlInput.hasFocus()) {
                    urlInput.setText(finalUrl)
                }
                progressBar.visibility = View.GONE
                entry.bubbleSpinner?.visibility = View.GONE
                updateNavStates(view, finalUrl, loading = false)
                floatingManager.updateWindow(state.id) {
                    it.copy(
                        url = finalUrl,
                        title = title,
                        isLoading = false,
                        progress = 100,
                        canGoBack = view?.canGoBack() ?: false,
                        canGoForward = view?.canGoForward() ?: false
                    )
                }
            }

            override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                handler?.cancel()
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progressBar.progress = newProgress
                val loading = newProgress in 1..99
                progressBar.visibility = if (loading) View.VISIBLE else View.GONE
                entry.bubbleSpinner?.visibility = if (loading) View.VISIBLE else View.GONE
                if (!loading) {
                    isCurrentlyLoading = false
                    reloadBtn.setImageResource(R.drawable.ic_float_reload)
                    reloadBtn.contentDescription = "Reload"
                }
            }
        }

        urlInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                val resolved = UrlSecurityValidator.resolveInputToUrl(
                    urlInput.text.toString(),
                    browserManager.currentPreferences.searchEngine
                )
                urlInput.clearFocus()
                webView.loadUrl(resolved)
                true
            } else false
        }

        attachWindowDragListener(dragHeader, dragPill, entry, overlayContainer, state.id)
        attachWindowDragListener(topBar, dragPill, entry, overlayContainer, state.id)
        attachWindowDragListener(navBar, dragPill, entry, overlayContainer, state.id)

        rootCard.addView(dragHeader, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(20)))
        rootCard.addView(topBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        rootCard.addView(navBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        rootCard.addView(progressBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2)))
        rootCard.addView(dividerLine, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
        rootCard.addView(webView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        overlayContainer.addView(
            rootCard,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        // Direct invisible edge & 4-corner resize touch zones (zero visual icon clutter)
        val topCornerW = dp(24)
        val topCornerH = dp(20)
        val bottomCornerSize = dp(26)
        val edgeThickness = dp(10)

        // Side edges (left, right, bottom)
        addInvisibleResizeZone(
            container = overlayContainer,
            direction = ResizeDirection.LEFT,
            layoutParams = FrameLayout.LayoutParams(edgeThickness, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START).apply {
                topMargin = dp(76)
                bottomMargin = bottomCornerSize
            },
            entry = entry,
            windowId = state.id
        )
        addInvisibleResizeZone(
            container = overlayContainer,
            direction = ResizeDirection.RIGHT,
            layoutParams = FrameLayout.LayoutParams(edgeThickness, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END).apply {
                topMargin = dp(76)
                bottomMargin = bottomCornerSize
            },
            entry = entry,
            windowId = state.id
        )
        addInvisibleResizeZone(
            container = overlayContainer,
            direction = ResizeDirection.BOTTOM,
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(12), Gravity.BOTTOM).apply {
                marginStart = bottomCornerSize
                marginEnd = bottomCornerSize
            },
            entry = entry,
            windowId = state.id
        )

        // 4 Corners (completely transparent, direct drag to enlarge/shrink)
        addInvisibleResizeZone(
            container = overlayContainer,
            direction = ResizeDirection.TOP_LEFT,
            layoutParams = FrameLayout.LayoutParams(topCornerW, topCornerH, Gravity.TOP or Gravity.START),
            entry = entry,
            windowId = state.id
        )
        addInvisibleResizeZone(
            container = overlayContainer,
            direction = ResizeDirection.TOP_RIGHT,
            layoutParams = FrameLayout.LayoutParams(topCornerW, topCornerH, Gravity.TOP or Gravity.END),
            entry = entry,
            windowId = state.id
        )
        addInvisibleResizeZone(
            container = overlayContainer,
            direction = ResizeDirection.BOTTOM_LEFT,
            layoutParams = FrameLayout.LayoutParams(bottomCornerSize, bottomCornerSize, Gravity.BOTTOM or Gravity.START),
            entry = entry,
            windowId = state.id
        )
        addInvisibleResizeZone(
            container = overlayContainer,
            direction = ResizeDirection.BOTTOM_RIGHT,
            layoutParams = FrameLayout.LayoutParams(bottomCornerSize, bottomCornerSize, Gravity.BOTTOM or Gravity.END),
            entry = entry,
            windowId = state.id
        )

        // Smart Floating Bubble (unclipped close badge with proper Z-order elevation)
        val bubbleContainer = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        val bubbleCircle = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
                setStroke(dp(1), Color.parseColor("#E2E8F0"))
            }
            elevation = dp(8).toFloat()
        }
        val bubbleIcon = ImageView(this).apply {
            setImageResource(R.drawable.ic_bubble_browser)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(14), dp(14), dp(14), dp(14))
            contentDescription = "Restore floating browser"
        }
        val bubbleSpinner = ProgressBar(this).apply {
            isIndeterminate = true
            visibility = View.GONE
            indeterminateTintList = ColorStateList.valueOf(Color.parseColor("#2563EB"))
        }
        val bubbleCloseBadge = ImageView(this).apply {
            setImageResource(R.drawable.ic_bubble_close)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#17191C"))
                setStroke(dp(2), Color.WHITE)
            }
            elevation = dp(12).toFloat()
            setPadding(dp(5), dp(5), dp(5), dp(5))
            contentDescription = "Close floating bubble"
            setOnClickListener {
                bubbleContainer.animate()
                    .scaleX(0.6f)
                    .scaleY(0.6f)
                    .alpha(0f)
                    .setDuration(130L)
                    .withEndAction { floatingManager.closeWindow(state.id) }
                    .start()
            }
        }

        bubbleCircle.addView(bubbleIcon, FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER))
        bubbleCircle.addView(bubbleSpinner, FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER))
        bubbleContainer.addView(bubbleCircle, FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER))
        bubbleContainer.addView(
            bubbleCloseBadge,
            FrameLayout.LayoutParams(dp(22), dp(22), Gravity.TOP or Gravity.END)
        )

        var bInitX = 0
        var bInitY = 0
        var bTouchX = 0f
        var bTouchY = 0f
        var bMoved = false
        bubbleCircle.setOnTouchListener { view, event ->
            val wm = windowManager ?: return@setOnTouchListener false
            val bp = entry.bubbleParams ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    bInitX = bp.x
                    bInitY = bp.y
                    bTouchX = event.rawX
                    bTouchY = event.rawY
                    bMoved = false
                    view.animate().scaleX(0.92f).scaleY(0.92f).setDuration(90L).start()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - bTouchX).roundToInt()
                    val dy = (event.rawY - bTouchY).roundToInt()
                    if (abs(dx) > 6 || abs(dy) > 6) bMoved = true
                    if (bMoved) {
                        val dm = resources.displayMetrics
                        bp.x = (bInitX + dx).coerceIn(0, (dm.widthPixels - dp(72)).coerceAtLeast(0))
                        bp.y = (bInitY + dy).coerceIn(dp(24), (dm.heightPixels - dp(96)).coerceAtLeast(dp(24)))
                        runCatching { wm.updateViewLayout(bubbleContainer, bp) }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(120L).start()
                    if (!bMoved && event.actionMasked == MotionEvent.ACTION_UP) {
                        floatingManager.restoreWindow(state.id)
                    } else if (bMoved && floatingManager.preferences.bubbleSnapToEdge) {
                        snapBubbleToNearestEdge(bubbleContainer, bp)
                    }
                    true
                }
                else -> false
            }
        }

        entry.windowRoot = overlayContainer
        entry.windowParams = defaultWindowParams(state)
        entry.webView = webView
        entry.urlInput = urlInput
        entry.securityIcon = securityIcon
        entry.maxBtn = maxBtn
        entry.backBtn = backBtn
        entry.forwardBtn = forwardBtn
        entry.reloadBtn = reloadBtn
        entry.desktopBtn = desktopBtn
        entry.progressBar = progressBar
        entry.bubbleRoot = bubbleContainer
        entry.bubbleParams = defaultBubbleParams(state)
        entry.bubbleSpinner = bubbleSpinner

        webView.loadUrl(state.url)
        return entry
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachWindowDragListener(
        dragTarget: View,
        dragPill: View,
        entry: OverlayEntry,
        overlayRoot: ViewGroup,
        windowId: String
    ) {
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        dragTarget.setOnTouchListener { _, event ->
            val wm = windowManager ?: return@setOnTouchListener false
            val lp = entry.windowParams ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = lp.x
                    initialY = lp.y
                    touchX = event.rawX
                    touchY = event.rawY
                    (dragPill.background as? GradientDrawable)?.setColor(Color.parseColor("#2563EB"))
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).roundToInt()
                    val dy = (event.rawY - touchY).roundToInt()
                    val dm = resources.displayMetrics
                    val minVisibleW = dp(100)
                    val minVisibleH = dp(100)
                    val maxX = (dm.widthPixels - minVisibleW).coerceAtLeast(0)
                    val maxY = (dm.heightPixels - minVisibleH).coerceAtLeast(dp(24))
                    lp.x = (initialX + dx).coerceIn(0, maxX)
                    lp.y = (initialY + dy).coerceIn(dp(24), maxY)
                    runCatching { wm.updateViewLayout(overlayRoot, lp) }
                    floatingManager.updateWindow(windowId) {
                        it.copy(
                            x = lp.x,
                            y = lp.y,
                            width = lp.width,
                            height = lp.height,
                            isMaximized = false
                        )
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    (dragPill.background as? GradientDrawable)?.setColor(Color.parseColor("#CBD5E1"))
                    true
                }
                else -> false
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addInvisibleResizeZone(
        container: FrameLayout,
        direction: ResizeDirection,
        layoutParams: FrameLayout.LayoutParams,
        entry: OverlayEntry,
        windowId: String
    ) {
        val touchZone = View(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            elevation = dp(16).toFloat()
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        var startX = 0
        var startY = 0
        var startW = 0
        var startH = 0
        var rightEdge = 0
        var bottomEdge = 0
        var downRawX = 0f
        var downRawY = 0f

        touchZone.setOnTouchListener { _, event ->
            val wm = windowManager ?: return@setOnTouchListener false
            val lp = entry.windowParams ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = lp.x
                    startY = lp.y
                    startW = lp.width
                    startH = lp.height
                    rightEdge = startX + startW
                    bottomEdge = startY + startH
                    downRawX = event.rawX
                    downRawY = event.rawY
                    entry.cardBackground?.setStroke(dp(2), Color.parseColor("#2563EB"))
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dm = resources.displayMetrics
                    val screenW = dm.widthPixels
                    val screenH = dm.heightPixels
                    val minW = dp(220)
                    val minH = dp(250)
                    val maxW = (screenW - dp(8)).coerceAtLeast(minW)
                    val maxH = (screenH - dp(40)).coerceAtLeast(minH)
                    val minTopY = dp(24)

                    val dx = (event.rawX - downRawX).roundToInt()
                    val dy = (event.rawY - downRawY).roundToInt()

                    var newX = startX
                    var newY = startY
                    var newW = startW
                    var newH = startH

                    when (direction) {
                        ResizeDirection.BOTTOM_RIGHT -> {
                            val allowedMaxW = (screenW - startX - dp(4)).coerceAtLeast(minW).coerceAtMost(maxW)
                            val allowedMaxH = (screenH - startY - dp(12)).coerceAtLeast(minH).coerceAtMost(maxH)
                            newW = (startW + dx).coerceIn(minW, allowedMaxW)
                            newH = (startH + dy).coerceIn(minH, allowedMaxH)
                        }
                        ResizeDirection.BOTTOM_LEFT -> {
                            val allowedMaxW = (rightEdge - dp(4)).coerceAtLeast(minW).coerceAtMost(maxW)
                            val allowedMaxH = (screenH - startY - dp(12)).coerceAtLeast(minH).coerceAtMost(maxH)
                            newW = (startW - dx).coerceIn(minW, allowedMaxW)
                            newX = (rightEdge - newW).coerceAtLeast(0)
                            newH = (startH + dy).coerceIn(minH, allowedMaxH)
                        }
                        ResizeDirection.TOP_RIGHT -> {
                            val allowedMaxW = (screenW - startX - dp(4)).coerceAtLeast(minW).coerceAtMost(maxW)
                            val allowedMaxH = (bottomEdge - minTopY).coerceAtLeast(minH).coerceAtMost(maxH)
                            newW = (startW + dx).coerceIn(minW, allowedMaxW)
                            newH = (startH - dy).coerceIn(minH, allowedMaxH)
                            newY = (bottomEdge - newH).coerceAtLeast(minTopY)
                        }
                        ResizeDirection.TOP_LEFT -> {
                            val allowedMaxW = (rightEdge - dp(4)).coerceAtLeast(minW).coerceAtMost(maxW)
                            val allowedMaxH = (bottomEdge - minTopY).coerceAtLeast(minH).coerceAtMost(maxH)
                            newW = (startW - dx).coerceIn(minW, allowedMaxW)
                            newX = (rightEdge - newW).coerceAtLeast(0)
                            newH = (startH - dy).coerceIn(minH, allowedMaxH)
                            newY = (bottomEdge - newH).coerceAtLeast(minTopY)
                        }
                        ResizeDirection.LEFT -> {
                            val allowedMaxW = (rightEdge - dp(4)).coerceAtLeast(minW).coerceAtMost(maxW)
                            newW = (startW - dx).coerceIn(minW, allowedMaxW)
                            newX = (rightEdge - newW).coerceAtLeast(0)
                        }
                        ResizeDirection.RIGHT -> {
                            val allowedMaxW = (screenW - startX - dp(4)).coerceAtLeast(minW).coerceAtMost(maxW)
                            newW = (startW + dx).coerceIn(minW, allowedMaxW)
                        }
                        ResizeDirection.BOTTOM -> {
                            val allowedMaxH = (screenH - startY - dp(12)).coerceAtLeast(minH).coerceAtMost(maxH)
                            newH = (startH + dy).coerceIn(minH, allowedMaxH)
                        }
                    }

                    lp.x = newX
                    lp.y = newY
                    lp.width = newW
                    lp.height = newH
                    runCatching { wm.updateViewLayout(container, lp) }
                    floatingManager.updateWindow(windowId) {
                        it.copy(
                            x = newX,
                            y = newY,
                            width = newW,
                            height = newH,
                            isMaximized = false
                        )
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    entry.cardBackground?.setStroke(dp(1), Color.parseColor("#E2E8F0"))
                    true
                }
                else -> false
            }
        }

        container.addView(touchZone, layoutParams)
    }

    private fun snapBubbleToNearestEdge(bubbleView: View, params: WindowManager.LayoutParams) {
        val wm = windowManager ?: return
        val screenW = resources.displayMetrics.widthPixels
        val targetX = if (params.x + dp(36) < screenW / 2) dp(8) else (screenW - dp(80)).coerceAtLeast(dp(8))
        ValueAnimator.ofInt(params.x, targetX).apply {
            duration = 260
            interpolator = OvershootInterpolator(0.9f)
            addUpdateListener { anim ->
                params.x = anim.animatedValue as Int
                if (bubbleView.isAttachedToWindow) {
                    runCatching { wm.updateViewLayout(bubbleView, params) }
                }
            }
            start()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createToolbarIconButton(
        resId: Int,
        tintHex: String,
        bgHex: String,
        desc: String,
        onClick: () -> Unit
    ): ImageButton {
        return ImageButton(this).apply {
            setImageResource(resId)
            ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(Color.parseColor(tintHex)))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor(bgHex))
            }
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(7), dp(7), dp(7), dp(7))
            contentDescription = desc
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.88f).scaleY(0.88f).setDuration(80L).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(110L).start()
                }
                false
            }
            setOnClickListener { onClick() }
        }
    }

    private fun overlayWindowType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    private fun defaultWindowParams(state: FloatingWindowState): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            state.width,
            state.height,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = state.x
            y = state.y
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
    }

    private fun defaultBubbleParams(state: FloatingWindowState): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            dp(72),
            dp(72),
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(10)
            y = state.y.coerceAtLeast(dp(100))
        }
    }

    private fun startOverlayForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateForegroundNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { nm.notify(NOTIFICATION_ID, buildNotification()) }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val closeAllIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingWindowService::class.java).apply { action = ACTION_STOP_ALL },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val count = floatingManager.windows.value.size
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bubble_browser)
            .setContentTitle("BA Float Browser Active")
            .setContentText("$count active floating window${if (count == 1) "" else "s"}")
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .addAction(R.drawable.ic_float_close, "Close All", closeAllIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_overlay),
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun stopSelfSafely() {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()
}
