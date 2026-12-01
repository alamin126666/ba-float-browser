package com.example.features.browser

import android.Manifest
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Splitscreen
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.browser.BrowserEvent
import com.example.core.permissions.PermissionHelper
import com.example.core.security.UrlSecurityValidator
import com.example.ui.components.ScreenshotPreviewDialog
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueSoft
import com.example.ui.theme.CanvasBackground
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.IncognitoContainer
import com.example.ui.theme.IncognitoSurface
import com.example.ui.theme.IncognitoText
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecondarySurface
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenSoft
import com.example.ui.theme.WarningAmber

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    viewModel: BrowserViewModel,
    onRequestOverlayPermission: () -> Unit,
    onNavigateToSplitView: () -> Unit,
    onNavigateToHome: () -> Unit,
    onEnterPip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val capturedScreenshot by viewModel.capturedScreenshot.collectAsStateWithLifecycle()
    val activeTab = state.activeTab

    var addressText by remember(activeTab?.id, activeTab?.url) {
        mutableStateOf(activeTab?.url.orEmpty())
    }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showTabsSheet by remember { mutableStateOf(false) }
    var showUserAgentSheet by remember { mutableStateOf(false) }
    var showAdBlockDialog by remember { mutableStateOf(false) }
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var showSaveSessionDialog by remember { mutableStateOf(false) }
    var sessionNameInput by remember { mutableStateOf("") }
    var longPressEvent by remember { mutableStateOf<BrowserEvent.LongPressLink?>(null) }
    var pendingSitePerm by remember { mutableStateOf<BrowserEvent.WebsitePermissionPrompt?>(null) }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        if (uri != null) {
            viewModel.saveScreenshotToUri(uri) { ok ->
                Toast.makeText(context, if (ok) "Screenshot saved" else "Save failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val runtimePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val prompt = pendingSitePerm
        if (prompt != null) {
            val allGranted = results.values.all { it }
            viewModel.persistSitePermission(prompt.origin, prompt.resources, allGranted)
            prompt.onResult(allGranted)
            pendingSitePerm = null
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is BrowserEvent.DownloadStarted ->
                    Toast.makeText(context, event.fileName, Toast.LENGTH_SHORT).show()
                is BrowserEvent.DownloadFailed ->
                    Toast.makeText(context, event.reason, Toast.LENGTH_SHORT).show()
                is BrowserEvent.ToastMessage ->
                    Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
                is BrowserEvent.LongPressLink -> longPressEvent = event
                is BrowserEvent.WebsitePermissionPrompt -> pendingSitePerm = event
                is BrowserEvent.EnterCustomView -> {
                    viewModel.videoPlayerManager.enterFullScreen(
                        event.view,
                        event.callback,
                        activeTab?.title ?: "Video"
                    )
                }
                is BrowserEvent.ExitCustomView -> {
                    viewModel.videoPlayerManager.exitFullScreen()
                }
            }
        }
    }

    // Handle Android system back button inside WebView history before leaving Browser screen
    BackHandler(enabled = activeTab?.canGoBack == true || showFindBar) {
        if (showFindBar) {
            showFindBar = false
            findQuery = ""
            viewModel.findInPage("")
        } else {
            viewModel.goBack()
        }
    }

    val isIncognito = activeTab?.isIncognito == true
    val barBg = if (isIncognito) IncognitoSurface else PureWhite
    val fieldBg = if (isIncognito) IncognitoContainer else SecondarySurface
    val barTextColor = if (isIncognito) IncognitoText else PrimaryText

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CanvasBackground)
    ) {
        // Top Omnibox Bar
        Surface(
            color = barBg,
            shadowElevation = 2.dp
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Shield / Security Indicator
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showAdBlockDialog = true }
                            .testTag("browser_shield_btn"),
                        shape = RoundedCornerShape(10.dp),
                        color = if (state.isSiteAllowlisted) WarningAmber.copy(alpha = 0.14f) else SuccessGreenSoft
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isIncognito) Icons.Filled.VisibilityOff else Icons.Filled.Shield,
                                contentDescription = "Privacy & Ad Blocker",
                                tint = if (state.isSiteAllowlisted) WarningAmber else SuccessGreen,
                                modifier = Modifier.size(16.dp)
                            )
                            val blocked = activeTab?.blockedCount ?: 0
                            if (blocked > 0) {
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "$blocked",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SuccessGreen
                                )
                            }
                        }
                    }

                    // Omnibox URL Input
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(fieldBg)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (activeTab?.favicon != null) {
                            Image(
                                bitmap = activeTab.favicon.asImageBitmap(),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp).clip(RoundedCornerShape(4.dp))
                            )
                        } else {
                            val isHttps = UrlSecurityValidator.isSecureHttps(activeTab?.url)
                            Icon(
                                imageVector = if (isHttps) Icons.Filled.Lock else Icons.Filled.WarningAmber,
                                contentDescription = if (isHttps) "HTTPS Secure" else "Connection info",
                                tint = if (isHttps) SuccessGreen else WarningAmber,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        BasicTextField(
                            value = addressText,
                            onValueChange = { addressText = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = barTextColor,
                                fontFamily = JetBrainsMonoFamily
                            ),
                            cursorBrush = SolidColor(AccentBlue),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    focusManager.clearFocus()
                                    viewModel.navigate(addressText)
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("browser_address_input")
                        )
                        if (activeTab?.isDesktopMode == true) {
                            Icon(
                                Icons.Filled.DesktopWindows,
                                contentDescription = "Desktop Mode Active",
                                tint = AccentBlue,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }

                    // Tab Switcher Counter Button
                    Surface(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showTabsSheet = true }
                            .testTag("browser_tabs_btn"),
                        shape = RoundedCornerShape(10.dp),
                        color = fieldBg,
                        border = BorderStroke(1.dp, HairlineBorder)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "${state.tabs.size}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = barTextColor
                            )
                        }
                    }

                    // Overflow Menu Button
                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("browser_more_btn")
                        ) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Browser Menu", tint = barTextColor)
                        }

                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                            containerColor = PureWhite
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (state.isBookmarked) "Remove Bookmark" else "Add Bookmark") },
                                leadingIcon = {
                                    Icon(
                                        if (state.isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                        contentDescription = null,
                                        tint = AccentBlue
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.toggleBookmark()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Launch in Floating Window") },
                                leadingIcon = { Icon(Icons.Filled.Layers, contentDescription = null, tint = AccentBlue) },
                                onClick = {
                                    showOverflowMenu = false
                                    val ok = viewModel.launchUrlInFloating(activeTab?.url ?: state.preferences.homepageUrl)
                                    if (!ok) onRequestOverlayPermission()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Open in Split View") },
                                leadingIcon = { Icon(Icons.Filled.Splitscreen, contentDescription = null, tint = AccentBlue) },
                                onClick = {
                                    showOverflowMenu = false
                                    activeTab?.url?.let { viewModel.openUrlInSplitPanel("split_left", it) }
                                    onNavigateToSplitView()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (activeTab?.isDesktopMode == true) "Switch to Mobile Site" else "Request Desktop Site") },
                                leadingIcon = {
                                    Icon(
                                        if (activeTab?.isDesktopMode == true) Icons.Filled.Smartphone else Icons.Filled.DesktopWindows,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.toggleDesktopMode()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("User-Agent Profiles") },
                                leadingIcon = { Icon(Icons.Filled.DesktopWindows, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showUserAgentSheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Find in Page") },
                                leadingIcon = { Icon(Icons.Filled.FindInPage, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showFindBar = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Full Page Screenshot") },
                                leadingIcon = { Icon(Icons.Filled.Screenshot, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.captureFullPageScreenshot()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Background Audio") },
                                leadingIcon = { Icon(Icons.Filled.Headphones, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.startBackgroundAudioForCurrentTab()
                                    Toast.makeText(context, "Background audio controls enabled", Toast.LENGTH_SHORT).show()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Picture-in-Picture") },
                                leadingIcon = { Icon(Icons.Filled.PictureInPictureAlt, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onEnterPip()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Copy URL") },
                                leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    activeTab?.url?.let {
                                        viewModel.copyUrl(it)
                                        Toast.makeText(context, "URL copied", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Share Page") },
                                leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    activeTab?.let { viewModel.shareUrl(it.url, it.title) }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Save Tab Session") },
                                leadingIcon = { Icon(Icons.Filled.Save, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showSaveSessionDialog = true
                                }
                            )
                        }
                    }
                }

                // Loading Progress Bar
                if (activeTab?.isLoading == true) {
                    LinearProgressIndicator(
                        progress = { (activeTab.progress / 100f).coerceIn(0.05f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(2.5.dp),
                        color = AccentBlue,
                        trackColor = HairlineBorder
                    )
                } else {
                    HorizontalDivider(thickness = 1.dp, color = HairlineBorder)
                }
            }
        }

        // Find in Page Bar
        AnimatedVisibility(visible = showFindBar) {
            Surface(color = PureWhite, border = BorderStroke(1.dp, HairlineBorder)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = findQuery,
                        onValueChange = {
                            findQuery = it
                            viewModel.findInPage(it)
                        },
                        placeholder = { Text("Find in page") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { viewModel.findNext(false) }) {
                        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Previous match")
                    }
                    IconButton(onClick = { viewModel.findNext(true) }) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Next match")
                    }
                    IconButton(onClick = {
                        showFindBar = false
                        findQuery = ""
                        viewModel.findInPage("")
                    }) {
                        Icon(Icons.Filled.Close, contentDescription = "Close find bar")
                    }
                }
            }
        }

        // Persistent WebView Viewport
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (activeTab != null) {
                key(activeTab.id) {
                    AndroidView(
                        factory = {
                            viewModel.getWebView(activeTab.id).also { wv ->
                                (wv.parent as? ViewGroup)?.removeView(wv)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Compact Browser Action Bar
        Surface(color = barBg) {
            Column {
                HorizontalDivider(thickness = 1.dp, color = HairlineBorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { viewModel.goBack() },
                        enabled = activeTab?.canGoBack == true,
                        modifier = Modifier.testTag("browser_back_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = if (activeTab?.canGoBack == true) barTextColor else SecondaryText.copy(alpha = 0.4f)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.goForward() },
                        enabled = activeTab?.canGoForward == true,
                        modifier = Modifier.testTag("browser_forward_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Forward",
                            tint = if (activeTab?.canGoForward == true) barTextColor else SecondaryText.copy(alpha = 0.4f)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.reloadOrStop() },
                        modifier = Modifier.testTag("browser_reload_btn")
                    ) {
                        Icon(
                            imageVector = if (activeTab?.isLoading == true) Icons.Filled.Close else Icons.Filled.Refresh,
                            contentDescription = if (activeTab?.isLoading == true) "Stop loading" else "Reload",
                            tint = barTextColor
                        )
                    }
                    IconButton(
                        onClick = {
                            viewModel.goHome()
                            onNavigateToHome()
                        },
                        modifier = Modifier.testTag("browser_home_btn")
                    ) {
                        Icon(Icons.Filled.Home, contentDescription = "Home", tint = barTextColor)
                    }
                    IconButton(
                        onClick = {
                            val ok = viewModel.launchUrlInFloating(activeTab?.url ?: state.preferences.homepageUrl)
                            if (!ok) onRequestOverlayPermission()
                        },
                        modifier = Modifier.testTag("browser_float_btn")
                    ) {
                        Icon(Icons.Filled.Layers, contentDescription = "Float current page", tint = AccentBlue)
                    }
                    IconButton(
                        onClick = {
                            activeTab?.url?.let { viewModel.openUrlInSplitPanel("split_left", it) }
                            onNavigateToSplitView()
                        },
                        modifier = Modifier.testTag("browser_split_btn")
                    ) {
                        Icon(Icons.Filled.Splitscreen, contentDescription = "Open in Split View", tint = barTextColor)
                    }
                }
            }
        }
    }

    // Tab Switcher Bottom Sheet
    if (showTabsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTabsSheet = false },
            containerColor = PureWhite
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Open Tabs (${state.tabs.size})", style = MaterialTheme.typography.titleLarge, color = PrimaryText)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.closedTabsCount > 0) {
                            TextButton(onClick = {
                                viewModel.restoreLastClosedTab()
                                showTabsSheet = false
                            }) {
                                Icon(Icons.Filled.Restore, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Reopen", color = AccentBlue)
                            }
                        }
                        Button(
                            onClick = {
                                viewModel.createNewTab(incognito = true)
                                showTabsSheet = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SecondarySurface, contentColor = PrimaryText),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Filled.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Private")
                        }
                        Button(
                            onClick = {
                                viewModel.createNewTab(incognito = false)
                                showTabsSheet = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("New Tab")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(340.dp)
                ) {
                    items(state.tabs, key = { it.id }) { tab ->
                        val isActive = tab.id == activeTab?.id
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    viewModel.selectTab(tab.id)
                                    showTabsSheet = false
                                },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isActive) AccentBlueSoft else SecondarySurface,
                            border = BorderStroke(1.dp, if (isActive) AccentBlue else HairlineBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (tab.isIncognito) {
                                    Icon(Icons.Filled.VisibilityOff, contentDescription = "Private tab", tint = PrimaryText, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tab.title, style = MaterialTheme.typography.titleSmall, color = PrimaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(tab.url, style = MaterialTheme.typography.bodySmall, color = SecondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { viewModel.closeTab(tab.id) }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Close tab", tint = SecondaryText)
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // User-Agent Quick Picker Bottom Sheet
    if (showUserAgentSheet) {
        ModalBottomSheet(
            onDismissRequest = { showUserAgentSheet = false },
            containerColor = PureWhite
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("User-Agent Profile", style = MaterialTheme.typography.titleLarge, color = PrimaryText)
                Text(
                    "Note: Some websites inspect viewport size or touch capabilities and may still enforce mobile layouts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText
                )
                state.userAgentProfiles.forEach { profile ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                viewModel.applyUserAgentProfile(profile)
                                showUserAgentSheet = false
                            },
                        color = SecondarySurface,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(profile.name, style = MaterialTheme.typography.titleSmall, color = PrimaryText)
                            Text(
                                profile.userAgent,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = SecondaryText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Ad Blocker & Site Shield Dialog
    if (showAdBlockDialog && activeTab != null) {
        val host = UrlSecurityValidator.extractHost(activeTab.url).ifBlank { activeTab.url }
        AlertDialog(
            onDismissRequest = { showAdBlockDialog = false },
            containerColor = PureWhite,
            title = { Text("Privacy Shield", style = MaterialTheme.typography.titleLarge, color = PrimaryText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Site: $host", style = MaterialTheme.typography.titleSmall, color = PrimaryText)
                    Text(
                        "Blocked in this tab: ${activeTab.blockedCount} ad & tracker requests",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SecondaryText
                    )
                    Text(
                        "Filter lists block known ad & tracker domains while preserving essential website resources.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.toggleSiteAllowlist()
                        showAdBlockDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                ) {
                    Text(if (state.isSiteAllowlisted) "Re-enable Protection" else "Allowlist This Site")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAdBlockDialog = false }) {
                    Text("Close", color = SecondaryText)
                }
            }
        )
    }

    // Save Session Dialog
    if (showSaveSessionDialog) {
        AlertDialog(
            onDismissRequest = { showSaveSessionDialog = false },
            containerColor = PureWhite,
            title = { Text("Save Browsing Session", color = PrimaryText) },
            text = {
                OutlinedTextField(
                    value = sessionNameInput,
                    onValueChange = { sessionNameInput = it },
                    label = { Text("Session Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveCurrentSession(sessionNameInput)
                        sessionNameInput = ""
                        showSaveSessionDialog = false
                        Toast.makeText(context, "Session saved to Library", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveSessionDialog = false }) {
                    Text("Cancel", color = SecondaryText)
                }
            }
        )
    }

    // Long-Press Link Bottom Sheet
    longPressEvent?.let { link ->
        ModalBottomSheet(
            onDismissRequest = { longPressEvent = null },
            containerColor = PureWhite
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(link.url, style = MaterialTheme.typography.bodySmall, color = SecondaryText, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(modifier = Modifier.height(8.dp))
                SheetActionRow(Icons.Filled.OpenInNew, "Open in New Tab") {
                    viewModel.createNewTab(url = link.url, incognito = activeTab?.isIncognito == true)
                    longPressEvent = null
                }
                SheetActionRow(Icons.Filled.Layers, "Open in Floating Window") {
                    val ok = viewModel.launchUrlInFloating(link.url)
                    longPressEvent = null
                    if (!ok) onRequestOverlayPermission()
                }
                SheetActionRow(Icons.Filled.Splitscreen, "Open in Split View Panel") {
                    viewModel.openUrlInSplitPanel("split_right", link.url)
                    longPressEvent = null
                    onNavigateToSplitView()
                }
                SheetActionRow(Icons.Filled.ContentCopy, "Copy Link Address") {
                    viewModel.copyUrl(link.url)
                    Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
                    longPressEvent = null
                }
                SheetActionRow(Icons.Filled.Share, "Share Link") {
                    viewModel.shareUrl(link.url, "Shared Link")
                    longPressEvent = null
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    // Website Permission Prompt (Camera / Microphone / Location)
    pendingSitePerm?.let { prompt ->
        AlertDialog(
            onDismissRequest = {
                prompt.onResult(false)
                pendingSitePerm = null
            },
            containerColor = PureWhite,
            title = { Text("Website Permission Request", color = PrimaryText) },
            text = {
                Text(
                    "${prompt.origin} is requesting access to: ${prompt.resources.joinToString()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SecondaryText
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val needed = buildList {
                            if (prompt.resources.any { it.contains("VIDEO", true) } && !PermissionHelper.hasCameraPermission(context)) {
                                add(Manifest.permission.CAMERA)
                            }
                            if (prompt.resources.any { it.contains("AUDIO", true) } && !PermissionHelper.hasAudioPermission(context)) {
                                add(Manifest.permission.RECORD_AUDIO)
                            }
                            if (prompt.resources.any { it.contains("LOCATION", true) } && !PermissionHelper.hasLocationPermission(context)) {
                                add(Manifest.permission.ACCESS_FINE_LOCATION)
                            }
                        }
                        if (needed.isEmpty()) {
                            viewModel.persistSitePermission(prompt.origin, prompt.resources, true)
                            prompt.onResult(true)
                            pendingSitePerm = null
                        } else {
                            runtimePermLauncher.launch(needed.toTypedArray())
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                ) {
                    Text("Allow")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.persistSitePermission(prompt.origin, prompt.resources, false)
                    prompt.onResult(false)
                    pendingSitePerm = null
                }) {
                    Text("Deny", color = SecondaryText)
                }
            }
        )
    }

    // Full Page Screenshot Preview Dialog
    capturedScreenshot?.let { shot ->
        ScreenshotPreviewDialog(
            screenshot = shot,
            onSaveToGallery = {
                viewModel.saveScreenshotToGallery { ok ->
                    Toast.makeText(context, if (ok) "Saved to Pictures/BA Float Browser" else "Save failed", Toast.LENGTH_SHORT).show()
                }
            },
            onSaveAsDocument = {
                createDocumentLauncher.launch("BAFloat_${System.currentTimeMillis()}.png")
            },
            onShare = { viewModel.shareCurrentScreenshot() },
            onDismiss = { viewModel.dismissScreenshotPreview() }
        )
    }
}

@Composable
private fun SheetActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = PrimaryText)
    }
}
