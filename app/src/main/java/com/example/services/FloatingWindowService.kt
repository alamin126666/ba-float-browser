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
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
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

    private data class OverlayEntry(
        val windowId: String,
        var windowRoot: ViewGroup? = null,
        var windowParams: WindowManager.LayoutParams? = null,
        var webView: WebView? = null,
        var urlInput: EditText? = null,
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
                    lp.y = lp.y.coerceIn(0, (maxH - lp.height).coerceAtLeast(0))
                    runCatching { wm.updateViewLayout(entry.windowRoot, lp) }
                }
            }
            entry.bubbleParams?.let { bp ->
                if (entry.bubbleRoot?.isAttachedToWindow == true) {
                    bp.x = bp.x.coerceIn(0, (maxW - dp(64)).coerceAtLeast(0))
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
                runCatching { wm.addView(entry.bubbleRoot, bp) }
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
                lp.y = dp(36)
                lp.width = (dm.widthPixels - dp(16)).coerceAtLeast(dp(260))
                lp.height = (dm.heightPixels - dp(96)).coerceAtLeast(dp(320))
            } else {
                lp.x = state.x
                lp.y = state.y
                lp.width = state.width
                lp.height = state.height
            }
            entry.windowParams = lp
            if (entry.windowRoot?.isAttachedToWindow == true) {
                runCatching { wm.updateViewLayout(entry.windowRoot, lp) }
            } else {
                runCatching { wm.addView(entry.windowRoot, lp) }
            }
            entry.isCurrentlyMinimized = false
        }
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

    private enum class ResizeCorner {
        TOP_LEFT,
        TOP_RIGHT,
        BOTTOM_LEFT,
        BOTTOM_RIGHT
    }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun createOverlayEntry(state: FloatingWindowState): OverlayEntry {
        val entry = OverlayEntry(windowId = state.id)

        val overlayContainer = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
        }

        val rootCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), Color.parseColor("#E8EAED"))
            }
            elevation = dp(10).toFloat()
            clipToOutline = true
        }

        val dragHeader = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#F1F3F5"))
            setPadding(dp(28), dp(6), dp(28), dp(4))
            contentDescription = "Drag floating window"
        }

        val dragPill = View(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#9AA0A6"))
                cornerRadius = dp(3).toFloat()
            }
        }
        dragHeader.addView(
            dragPill,
            FrameLayout.LayoutParams(dp(42), dp(5), Gravity.CENTER)
        )

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(4), dp(10), dp(6))
            setBackgroundColor(Color.parseColor("#F7F8FA"))
        }

        val dragGrip = ImageView(this).apply {
            setImageResource(android.R.drawable.ic_menu_sort_by_size)
            setColorFilter(Color.parseColor("#2563EB"))
            setPadding(dp(4), dp(4), dp(4), dp(4))
            contentDescription = "Drag floating window"
        }

        val urlInput = EditText(this).apply {
            setText(state.url)
            hint = "Search or URL"
            setTextColor(Color.parseColor("#17191C"))
            setHintTextColor(Color.parseColor("#737780"))
            textSize = 12f
            typeface = Typeface.MONOSPACE
            maxLines = 1
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_GO
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), Color.parseColor("#E8EAED"))
            }
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }

        val minimizeBtn = createToolbarIconButton(android.R.drawable.arrow_down_float, "#2563EB", "Minimize") {
            floatingManager.minimizeWindow(state.id)
        }
        val maxBtn = createToolbarIconButton(android.R.drawable.ic_menu_crop, "#17191C", "Maximize") {
            floatingManager.toggleMaximize(state.id)
        }
        val closeBtn = createToolbarIconButton(android.R.drawable.ic_menu_close_clear_cancel, "#DC2626", "Close") {
            floatingManager.closeWindow(state.id)
        }

        topBar.addView(dragGrip, LinearLayout.LayoutParams(dp(28), dp(28)))
        topBar.addView(
            urlInput,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(4)
                marginEnd = dp(4)
            }
        )
        topBar.addView(minimizeBtn, LinearLayout.LayoutParams(dp(34), dp(34)))
        topBar.addView(maxBtn, LinearLayout.LayoutParams(dp(34), dp(34)))
        topBar.addView(closeBtn, LinearLayout.LayoutParams(dp(34), dp(34)))

        val navBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(2), dp(10), dp(4))
            setBackgroundColor(Color.WHITE)
        }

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
                loadWithOverviewMode = state.isDesktopMode
                userAgentString = UserAgentManager.resolveUserAgent(
                    this@FloatingWindowService,
                    browserManager.currentPreferences.userAgentMode,
                    browserManager.currentPreferences.customUserAgentString,
                    state.isDesktopMode
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    safeBrowsingEnabled = true
                }
            }
        }

        val backBtn = createToolbarIconButton(android.R.drawable.ic_media_previous, "#17191C", "Back") {
            if (webView.canGoBack()) webView.goBack()
        }
        val forwardBtn = createToolbarIconButton(android.R.drawable.ic_media_next, "#17191C", "Forward") {
            if (webView.canGoForward()) webView.goForward()
        }
        val reloadBtn = createToolbarIconButton(android.R.drawable.ic_popup_sync, "#2563EB", "Reload") {
            webView.reload()
        }
        val openMainBtn = createToolbarIconButton(android.R.drawable.ic_menu_revert, "#17191C", "Open in Full Browser") {
            val currentUrl = webView.url ?: state.url
            browserManager.createTab(url = currentUrl, makeActive = true)
            val launchIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(MainActivity.EXTRA_OPEN_BROWSER_URL, currentUrl)
            }
            startActivity(launchIntent)
        }

        navBar.addView(backBtn, LinearLayout.LayoutParams(dp(36), dp(32)))
        navBar.addView(forwardBtn, LinearLayout.LayoutParams(dp(36), dp(32)))
        navBar.addView(reloadBtn, LinearLayout.LayoutParams(dp(36), dp(32)))
        navBar.addView(openMainBtn, LinearLayout.LayoutParams(dp(36), dp(32)))
        navBar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))

        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            visibility = View.GONE
            progressDrawable.setColorFilter(Color.parseColor("#2563EB"), android.graphics.PorterDuff.Mode.SRC_IN)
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
                urlInput.setText(safeUrl)
                progressBar.visibility = View.VISIBLE
                entry.bubbleSpinner?.visibility = View.VISIBLE
                floatingManager.updateWindow(state.id) {
                    it.copy(url = safeUrl, isLoading = true, progress = 15)
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                val finalUrl = url ?: view?.url.orEmpty()
                if (finalUrl.isNotEmpty()) trackedPageUrl = finalUrl
                val title = view?.title.orEmpty().ifBlank { UrlSecurityValidator.extractHost(finalUrl) }
                urlInput.setText(finalUrl)
                progressBar.visibility = View.GONE
                entry.bubbleSpinner?.visibility = View.GONE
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
                progressBar.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
                entry.bubbleSpinner?.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
            }
        }

        urlInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                val resolved = UrlSecurityValidator.resolveInputToUrl(
                    urlInput.text.toString(),
                    browserManager.currentPreferences.searchEngine
                )
                webView.loadUrl(resolved)
                true
            } else false
        }

        attachWindowDragListener(dragHeader, entry, overlayContainer, state.id)
        attachWindowDragListener(dragGrip, entry, overlayContainer, state.id)
        attachWindowDragListener(topBar, entry, overlayContainer, state.id)

        rootCard.addView(dragHeader, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(22)))
        rootCard.addView(topBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        rootCard.addView(progressBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3)))
        rootCard.addView(navBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        rootCard.addView(webView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        overlayContainer.addView(
            rootCard,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        val cornerSize = dp(28)
        addCornerResizeHandle(
            container = overlayContainer,
            corner = ResizeCorner.TOP_LEFT,
            gravity = Gravity.TOP or Gravity.START,
            sizePx = cornerSize,
            entry = entry,
            windowId = state.id,
            description = "Resize from top-left corner"
        )
        addCornerResizeHandle(
            container = overlayContainer,
            corner = ResizeCorner.TOP_RIGHT,
            gravity = Gravity.TOP or Gravity.END,
            sizePx = cornerSize,
            entry = entry,
            windowId = state.id,
            description = "Resize from top-right corner"
        )
        addCornerResizeHandle(
            container = overlayContainer,
            corner = ResizeCorner.BOTTOM_LEFT,
            gravity = Gravity.BOTTOM or Gravity.START,
            sizePx = cornerSize,
            entry = entry,
            windowId = state.id,
            description = "Resize from bottom-left corner"
        )
        addCornerResizeHandle(
            container = overlayContainer,
            corner = ResizeCorner.BOTTOM_RIGHT,
            gravity = Gravity.BOTTOM or Gravity.END,
            sizePx = cornerSize,
            entry = entry,
            windowId = state.id,
            description = "Resize from bottom-right corner"
        )

        val bubbleContainer = FrameLayout(this).apply {
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        val bubbleCircle = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
                setStroke(dp(1), Color.parseColor("#E8EAED"))
            }
            elevation = dp(8).toFloat()
        }
        val bubbleIcon = ImageView(this).apply {
            setImageResource(R.drawable.ic_bubble_browser)
            setColorFilter(Color.parseColor("#2563EB"))
            setPadding(dp(14), dp(14), dp(14), dp(14))
            contentDescription = "Bubble"
        }
        val bubbleSpinner = ProgressBar(this).apply {
            isIndeterminate = true
            visibility = View.GONE
            indeterminateDrawable.setColorFilter(Color.parseColor("#2563EB"), android.graphics.PorterDuff.Mode.SRC_IN)
        }
        val bubbleCloseBadge = ImageView(this).apply {
            setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            setColorFilter(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#17191C"))
            }
            setPadding(dp(3), dp(3), dp(3), dp(3))
            contentDescription = "Close"
            setOnClickListener { floatingManager.closeWindow(state.id) }
        }

        bubbleCircle.addView(bubbleIcon, FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER))
        bubbleCircle.addView(bubbleSpinner, FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER))
        bubbleContainer.addView(bubbleCircle, FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER))
        bubbleContainer.addView(bubbleCloseBadge, FrameLayout.LayoutParams(dp(20), dp(20), Gravity.TOP or Gravity.END))

        var bInitX = 0
        var bInitY = 0
        var bTouchX = 0f
        var bTouchY = 0f
        var bMoved = false
        bubbleCircle.setOnTouchListener { _, event ->
            val wm = windowManager ?: return@setOnTouchListener false
            val bp = entry.bubbleParams ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    bInitX = bp.x
                    bInitY = bp.y
                    bTouchX = event.rawX
                    bTouchY = event.rawY
                    bMoved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - bTouchX).roundToInt()
                    val dy = (event.rawY - bTouchY).roundToInt()
                    if (abs(dx) > 6 || abs(dy) > 6) bMoved = true
                    if (bMoved) {
                        val dm = resources.displayMetrics
                        bp.x = (bInitX + dx).coerceIn(0, (dm.widthPixels - dp(64)).coerceAtLeast(0))
                        bp.y = (bInitY + dy).coerceIn(dp(24), (dm.heightPixels - dp(96)).coerceAtLeast(dp(24)))
                        runCatching { wm.updateViewLayout(bubbleContainer, bp) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!bMoved) {
                        floatingManager.restoreWindow(state.id)
                    } else if (floatingManager.preferences.bubbleSnapToEdge) {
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
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> true
                else -> false
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addCornerResizeHandle(
        container: FrameLayout,
        corner: ResizeCorner,
        gravity: Int,
        sizePx: Int,
        entry: OverlayEntry,
        windowId: String,
        description: String
    ) {
        val handleView = CornerResizeHandleView(this, corner).apply {
            elevation = dp(14).toFloat()
            contentDescription = description
        }

        var startX = 0
        var startY = 0
        var startW = 0
        var startH = 0
        var rightEdge = 0
        var bottomEdge = 0
        var downRawX = 0f
        var downRawY = 0f

        handleView.setOnTouchListener { view, event ->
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
                    (view as? CornerResizeHandleView)?.setActive(true)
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

                    when (corner) {
                        ResizeCorner.BOTTOM_RIGHT -> {
                            val allowedMaxW = (screenW - startX - dp(4)).coerceAtLeast(minW).coerceAtMost(maxW)
                            val allowedMaxH = (screenH - startY - dp(12)).coerceAtLeast(minH).coerceAtMost(maxH)
                            newW = (startW + dx).coerceIn(minW, allowedMaxW)
                            newH = (startH + dy).coerceIn(minH, allowedMaxH)
                        }
                        ResizeCorner.BOTTOM_LEFT -> {
                            val allowedMaxW = (rightEdge - dp(4)).coerceAtLeast(minW).coerceAtMost(maxW)
                            val allowedMaxH = (screenH - startY - dp(12)).coerceAtLeast(minH).coerceAtMost(maxH)
                            newW = (startW - dx).coerceIn(minW, allowedMaxW)
                            newX = (rightEdge - newW).coerceAtLeast(0)
                            newH = (startH + dy).coerceIn(minH, allowedMaxH)
                        }
                        ResizeCorner.TOP_RIGHT -> {
                            val allowedMaxW = (screenW - startX - dp(4)).coerceAtLeast(minW).coerceAtMost(maxW)
                            val allowedMaxH = (bottomEdge - minTopY).coerceAtLeast(minH).coerceAtMost(maxH)
                            newW = (startW + dx).coerceIn(minW, allowedMaxW)
                            newH = (startH - dy).coerceIn(minH, allowedMaxH)
                            newY = (bottomEdge - newH).coerceAtLeast(minTopY)
                        }
                        ResizeCorner.TOP_LEFT -> {
                            val allowedMaxW = (rightEdge - dp(4)).coerceAtLeast(minW).coerceAtMost(maxW)
                            val allowedMaxH = (bottomEdge - minTopY).coerceAtLeast(minH).coerceAtMost(maxH)
                            newW = (startW - dx).coerceIn(minW, allowedMaxW)
                            newX = (rightEdge - newW).coerceAtLeast(0)
                            newH = (startH - dy).coerceIn(minH, allowedMaxH)
                            newY = (bottomEdge - newH).coerceAtLeast(minTopY)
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
                    (view as? CornerResizeHandleView)?.setActive(false)
                    true
                }
                else -> false
            }
        }

        container.addView(handleView, FrameLayout.LayoutParams(sizePx, sizePx, gravity))
    }

    private inner class CornerResizeHandleView(
        context: Context,
        private val corner: ResizeCorner
    ) : View(context) {
        private var isActive = false
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = Color.parseColor("#2563EB")
            strokeWidth = dp(3).toFloat()
        }
        private val path = Path()

        fun setActive(active: Boolean) {
            if (isActive != active) {
                isActive = active
                paint.color = Color.parseColor(if (active) "#1D4ED8" else "#2563EB")
                paint.strokeWidth = dp(if (active) 4 else 3).toFloat()
                invalidate()
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val pad = dp(5).toFloat()
            val arm = dp(11).toFloat()
            val w = width.toFloat()
            val h = height.toFloat()
            path.reset()
            when (corner) {
                ResizeCorner.TOP_LEFT -> {
                    path.moveTo(pad, pad + arm)
                    path.lineTo(pad, pad)
                    path.lineTo(pad + arm, pad)
                }
                ResizeCorner.TOP_RIGHT -> {
                    path.moveTo(w - pad - arm, pad)
                    path.lineTo(w - pad, pad)
                    path.lineTo(w - pad, pad + arm)
                }
                ResizeCorner.BOTTOM_LEFT -> {
                    path.moveTo(pad, h - pad - arm)
                    path.lineTo(pad, h - pad)
                    path.lineTo(pad + arm, h - pad)
                }
                ResizeCorner.BOTTOM_RIGHT -> {
                    path.moveTo(w - pad - arm, h - pad)
                    path.lineTo(w - pad, h - pad)
                    path.lineTo(w - pad, h - pad - arm)
                }
            }
            canvas.drawPath(path, paint)
        }
    }

    private fun snapBubbleToNearestEdge(bubbleView: View, params: WindowManager.LayoutParams) {
        val wm = windowManager ?: return
        val screenW = resources.displayMetrics.widthPixels
        val targetX = if (params.x + dp(32) < screenW / 2) dp(8) else (screenW - dp(72)).coerceAtLeast(dp(8))
        ValueAnimator.ofInt(params.x, targetX).apply {
            duration = 220
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                params.x = anim.animatedValue as Int
                if (bubbleView.isAttachedToWindow) {
                    runCatching { wm.updateViewLayout(bubbleView, params) }
                }
            }
            start()
        }
    }

    private fun createToolbarIconButton(
        resId: Int,
        tintHex: String,
        desc: String,
        onClick: () -> Unit
    ): ImageButton {
        return ImageButton(this).apply {
            setImageResource(resId)
            setColorFilter(Color.parseColor(tintHex))
            setBackgroundColor(Color.TRANSPARENT)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(6), dp(6), dp(6), dp(6))
            contentDescription = desc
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
            dp(64),
            dp(64),
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12)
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
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Close All", closeAllIntent)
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
