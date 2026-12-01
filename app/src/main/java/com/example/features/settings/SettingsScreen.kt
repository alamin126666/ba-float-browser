package com.example.features.settings

import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.security.AppLockManager
import com.example.data.models.FloatingDefaultPosition
import com.example.data.models.FloatingDefaultSize
import com.example.data.models.SearchEngine
import com.example.data.models.StartupBehavior
import com.example.data.models.UserAgentMode
import com.example.ui.components.MinimalWhiteCard
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueSoft
import com.example.ui.theme.CanvasBackground
import com.example.ui.theme.DangerRed
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecondarySurface
import com.example.ui.theme.SecondaryText

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onOpenDownloadsLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs = state.preferences

    var showHomepageDialog by remember { mutableStateOf(false) }
    var showSearchEngineDialog by remember { mutableStateOf(false) }
    var showStartupDialog by remember { mutableStateOf(false) }
    var showUaDialog by remember { mutableStateOf(false) }
    var showClearDataDialog by remember { mutableStateOf(false) }
    var showAllowlistDialog by remember { mutableStateOf(false) }
    var showSitePermissionsDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(CanvasBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.headlineMedium, color = PrimaryText)
        }

        // GENERAL
        item {
            SettingsSectionHeader("GENERAL", Icons.Filled.Public)
            Spacer(modifier = Modifier.height(8.dp))
            MinimalWhiteCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SettingsNavRow("Homepage", prefs.homepageUrl) { showHomepageDialog = true }
                    SettingsDivider()
                    SettingsNavRow("Search Engine", prefs.searchEngine.displayName) { showSearchEngineDialog = true }
                    SettingsDivider()
                    SettingsNavRow("Startup Behavior", prefs.startupBehavior.label) { showStartupDialog = true }
                    SettingsDivider()
                    SettingsNavRow("Default Browser App", "Configure in Android Settings") {
                        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
                        } else {
                            Intent(Settings.ACTION_SETTINGS)
                        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { context.startActivity(intent) }
                    }
                }
            }
        }

        // BROWSER
        item {
            SettingsSectionHeader("BROWSER & DESKTOP MODE", Icons.Filled.Public)
            Spacer(modifier = Modifier.height(8.dp))
            MinimalWhiteCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SettingsToggleRow(
                        title = "Enable JavaScript",
                        subtitle = "Required by most interactive websites",
                        checked = prefs.javaScriptEnabled,
                        onCheckedChange = viewModel::setJavaScriptEnabled
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        title = "Desktop Mode by Default",
                        subtitle = "Request desktop sites for new tabs",
                        checked = prefs.desktopModeGlobal,
                        onCheckedChange = viewModel::setDesktopModeGlobal
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        title = "User-Agent Profiles",
                        subtitle = prefs.userAgentMode.label
                    ) { showUaDialog = true }
                    SettingsDivider()
                    SettingsToggleRow(
                        title = "Open Links in New Tab",
                        subtitle = "Keep existing tabs untouched for external links",
                        checked = prefs.openExternalLinksInNewTab,
                        onCheckedChange = viewModel::setOpenExternalLinksInNewTab
                    )
                }
            }
        }

        // FLOATING
        item {
            SettingsSectionHeader("FLOATING & SMART BUBBLE", Icons.Filled.Layers)
            Spacer(modifier = Modifier.height(8.dp))
            MinimalWhiteCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(bottom = 8.dp)) {
                    SettingsOptionSelectorRow(
                        title = "Default Window Size",
                        options = FloatingDefaultSize.entries.map { it.label },
                        selected = prefs.floatingDefaultSize.label,
                        onSelect = { label ->
                            FloatingDefaultSize.entries.firstOrNull { it.label == label }?.let(viewModel::setFloatingSize)
                        }
                    )
                    SettingsDivider()
                    SettingsOptionSelectorRow(
                        title = "Default Position",
                        options = FloatingDefaultPosition.entries.map { it.label },
                        selected = prefs.floatingDefaultPosition.label,
                        onSelect = { label ->
                            FloatingDefaultPosition.entries.firstOrNull { it.label == label }?.let(viewModel::setFloatingPosition)
                        }
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        title = "Snap Bubble to Screen Edge",
                        subtitle = "Dock minimized bubbles smoothly along screen edges",
                        checked = prefs.bubbleSnapToEdge,
                        onCheckedChange = viewModel::setBubbleSnap
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        title = "Minimize to Smart Bubble",
                        subtitle = "Convert minimized floating windows into movable bubbles",
                        checked = prefs.bubbleAutoMinimizeEnabled,
                        onCheckedChange = viewModel::setBubbleAutoMinimize
                    )
                    SettingsDivider()
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(
                            "Maximum Floating Windows: ${prefs.maxFloatingWindows}",
                            style = MaterialTheme.typography.titleSmall,
                            color = PrimaryText
                        )
                        Slider(
                            value = prefs.maxFloatingWindows.toFloat(),
                            onValueChange = { viewModel.setMaxFloatingWindows(it.toInt()) },
                            valueRange = 1f..5f,
                            steps = 3,
                            colors = SliderDefaults.colors(thumbColor = AccentBlue, activeTrackColor = AccentBlue)
                        )
                        Text(
                            "Default Window Opacity: ${(prefs.floatingTransparency * 100).toInt()}%",
                            style = MaterialTheme.typography.titleSmall,
                            color = PrimaryText
                        )
                        Slider(
                            value = prefs.floatingTransparency,
                            onValueChange = { viewModel.setFloatingTransparency(it) },
                            valueRange = 0.5f..1.0f,
                            colors = SliderDefaults.colors(thumbColor = AccentBlue, activeTrackColor = AccentBlue)
                        )
                    }
                }
            }
        }

        // VIDEO
        item {
            SettingsSectionHeader("VIDEO & AUDIO PLAYBACK", Icons.Filled.PlayCircle)
            Spacer(modifier = Modifier.height(8.dp))
            MinimalWhiteCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SettingsToggleRow(
                        title = "Video Gesture Controls",
                        subtitle = "Brightness (left), Volume (right), Seek (horizontal), Double-tap",
                        checked = prefs.videoGesturesEnabled,
                        onCheckedChange = viewModel::setVideoGesturesEnabled
                    )
                    SettingsDivider()
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(
                            "Gesture Sensitivity: ${"%.1f".format(prefs.videoGestureSensitivity)}x",
                            style = MaterialTheme.typography.titleSmall,
                            color = PrimaryText
                        )
                        Slider(
                            value = prefs.videoGestureSensitivity,
                            onValueChange = { viewModel.setVideoGestureSensitivity(it) },
                            valueRange = 0.5f..2.0f,
                            colors = SliderDefaults.colors(thumbColor = AccentBlue, activeTrackColor = AccentBlue)
                        )
                    }
                    SettingsDivider()
                    SettingsOptionSelectorRow(
                        title = "Default Playback Speed",
                        options = listOf("0.75x", "1.0x", "1.25x", "1.5x", "2.0x"),
                        selected = "${prefs.videoPlaybackSpeed}x",
                        onSelect = { label ->
                            label.removeSuffix("x").toFloatOrNull()?.let(viewModel::setVideoPlaybackSpeed)
                        }
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        title = "Background Audio Playback",
                        subtitle = "Keep permitted media playing with MediaSession controls",
                        checked = prefs.backgroundAudioEnabled,
                        onCheckedChange = viewModel::setBackgroundAudioEnabled
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        title = "Media Notifications",
                        subtitle = "Show play/pause/stop notification controls",
                        checked = prefs.mediaNotificationsEnabled,
                        onCheckedChange = viewModel::setMediaNotificationsEnabled
                    )
                }
            }
        }

        // PRIVACY & SECURITY
        item {
            SettingsSectionHeader("PRIVACY & SECURITY", Icons.Filled.Security)
            Spacer(modifier = Modifier.height(8.dp))
            MinimalWhiteCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SettingsToggleRow(
                        title = "Incognito by Default",
                        subtitle = "Open new tabs in isolated private sessions",
                        checked = prefs.incognitoByDefault,
                        onCheckedChange = viewModel::setIncognitoByDefault
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        title = "Ad Blocking Filter Lists",
                        subtitle = "Block known ad network requests",
                        checked = prefs.adBlockingEnabled,
                        onCheckedChange = viewModel::setAdBlockingEnabled,
                        testTag = "settings_adblock_switch"
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        title = "Tracker Blocking",
                        subtitle = "Block known third-party analytics and trackers",
                        checked = prefs.trackerBlockingEnabled,
                        onCheckedChange = viewModel::setTrackerBlockingEnabled
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        title = "Ad-Block Allowlist",
                        subtitle = "${state.allowlistSites.size} allowlisted domain(s)"
                    ) { showAllowlistDialog = true }
                    SettingsDivider()
                    SettingsNavRow(
                        title = "Website Permissions",
                        subtitle = "${state.websitePermissions.size} site permission rule(s)"
                    ) { showSitePermissionsDialog = true }
                    SettingsDivider()
                    SettingsToggleRow(
                        title = "Biometric App Lock",
                        subtitle = if (AppLockManager.canUseBiometric(context)) {
                            "Require fingerprint, face, or device credential"
                        } else {
                            "Biometrics unavailable on this device"
                        },
                        checked = prefs.biometricLockEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && !AppLockManager.canUseBiometric(context)) {
                                Toast.makeText(context, "No biometric/device credential configured", Toast.LENGTH_SHORT).show()
                            } else {
                                viewModel.setBiometricLockEnabled(enabled)
                            }
                        },
                        leadingIcon = Icons.Filled.Fingerprint
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        title = "PIN Protection",
                        subtitle = if (prefs.pinLockHash.isNotEmpty()) "4-digit PIN active" else "Not configured",
                        leadingIcon = Icons.Filled.Lock
                    ) { showPinDialog = true }
                    SettingsDivider()
                    SettingsNavRow(
                        title = "Clear Browsing Data",
                        subtitle = "Clear history, cache, and cookies"
                    ) { showClearDataDialog = true }
                }
            }
        }

        // DOWNLOADS
        item {
            SettingsSectionHeader("DOWNLOADS", Icons.Filled.Layers)
            Spacer(modifier = Modifier.height(8.dp))
            MinimalWhiteCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SettingsNavRow("Download Location", "App Private Downloads Directory (Scoped)") {
                        onOpenDownloadsLibrary()
                    }
                    SettingsDivider()
                    SettingsToggleRow(
                        title = "Download Notifications",
                        subtitle = "Show Android system download progress & completion",
                        checked = prefs.downloadNotificationsEnabled,
                        onCheckedChange = viewModel::setDownloadNotificationsEnabled
                    )
                    SettingsDivider()
                    SettingsNavRow("Manage Downloads", "View progress, open files, or delete") {
                        onOpenDownloadsLibrary()
                    }
                }
            }
        }

        // ABOUT
        item {
            SettingsSectionHeader("ABOUT", Icons.Filled.Info)
            Spacer(modifier = Modifier.height(8.dp))
            MinimalWhiteCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SettingsNavRow("App Version", "BA Float Browser v1.0.0 (Native Kotlin/Compose)") {}
                    SettingsDivider()
                    SettingsNavRow("Privacy Policy", "On-device data, strict SSL & Safe Browsing") {
                        showAboutDialog = "privacy"
                    }
                    SettingsDivider()
                    SettingsNavRow("Open-Source Licenses", "Jetpack Compose, AndroidX Media3, Room, WebKit") {
                        showAboutDialog = "licenses"
                    }
                    SettingsDivider()
                    SettingsNavRow("Contact & Support", "support@bafloatbrowser.app") {
                        showAboutDialog = "contact"
                    }
                }
            }
        }
    }

    // Homepage Dialog
    if (showHomepageDialog) {
        var urlInput by remember { mutableStateOf(prefs.homepageUrl) }
        AlertDialog(
            onDismissRequest = { showHomepageDialog = false },
            containerColor = PureWhite,
            title = { Text("Homepage URL", color = PrimaryText) },
            text = { OutlinedTextField(value = urlInput, onValueChange = { urlInput = it }, singleLine = true) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.setHomepageUrl(urlInput)
                        showHomepageDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showHomepageDialog = false }) { Text("Cancel", color = SecondaryText) } }
        )
    }

    // Search Engine Dialog
    if (showSearchEngineDialog) {
        AlertDialog(
            onDismissRequest = { showSearchEngineDialog = false },
            containerColor = PureWhite,
            title = { Text("Search Engine", color = PrimaryText) },
            text = {
                Column {
                    SearchEngine.entries.forEach { engine ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setSearchEngine(engine)
                                    showSearchEngineDialog = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = engine.displayName,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (prefs.searchEngine == engine) AccentBlue else PrimaryText
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSearchEngineDialog = false }) { Text("Close") } }
        )
    }

    // Startup Behavior Dialog
    if (showStartupDialog) {
        AlertDialog(
            onDismissRequest = { showStartupDialog = false },
            containerColor = PureWhite,
            title = { Text("Startup Behavior", color = PrimaryText) },
            text = {
                Column {
                    StartupBehavior.entries.forEach { behavior ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setStartupBehavior(behavior)
                                    showStartupDialog = false
                                }
                                .padding(vertical = 10.dp)
                        ) {
                            Text(
                                behavior.label,
                                color = if (prefs.startupBehavior == behavior) AccentBlue else PrimaryText
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showStartupDialog = false }) { Text("Close") } }
        )
    }

    // User-Agent Profile Manager Dialog
    if (showUaDialog) {
        var customName by remember { mutableStateOf("") }
        var customUa by remember { mutableStateOf(prefs.customUserAgentString) }
        AlertDialog(
            onDismissRequest = { showUaDialog = false },
            containerColor = PureWhite,
            title = { Text("User-Agent Profiles", color = PrimaryText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        UserAgentMode.entries.forEach { mode ->
                            val selected = prefs.userAgentMode == mode
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { viewModel.setUserAgentMode(mode) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) AccentBlueSoft else SecondarySurface,
                                border = BorderStroke(1.dp, if (selected) AccentBlue else HairlineBorder)
                            ) {
                                Text(
                                    mode.label.substringBefore(" "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) AccentBlue else SecondaryText,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it },
                        label = { Text("Profile Name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = customUa,
                        onValueChange = { customUa = it },
                        label = { Text("Custom User-Agent String") },
                        maxLines = 2
                    )
                    Button(
                        onClick = {
                            if (customUa.isNotBlank()) {
                                viewModel.saveCustomUserAgent(customName, customUa, isDesktop = true)
                                viewModel.setUserAgentMode(UserAgentMode.CUSTOM, customUa)
                                customName = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                    ) { Text("Save & Apply Custom UA") }

                    state.userAgentProfiles.forEach { profile ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setUserAgentMode(
                                        if (profile.isDesktop) UserAgentMode.DESKTOP_BROWSER else UserAgentMode.ANDROID_MOBILE,
                                        profile.userAgent
                                    )
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(profile.name, style = MaterialTheme.typography.labelLarge, color = PrimaryText)
                                Text(
                                    profile.userAgent,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = SecondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!profile.isBuiltIn) {
                                IconButton(onClick = { viewModel.deleteCustomUserAgent(profile.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete profile", tint = DangerRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setUserAgentMode(UserAgentMode.ANDROID_MOBILE, "")
                    showUaDialog = false
                }) { Text("Restore Default") }
            },
            dismissButton = {
                TextButton(onClick = { showUaDialog = false }) { Text("Done", color = AccentBlue) }
            }
        )
    }

    // Clear Browsing Data Dialog
    if (showClearDataDialog) {
        var clearHistory by remember { mutableStateOf(true) }
        var clearCache by remember { mutableStateOf(true) }
        var clearCookies by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showClearDataDialog = false },
            containerColor = PureWhite,
            title = { Text("Clear Browsing Data", color = PrimaryText) },
            text = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { clearHistory = !clearHistory }) {
                        Checkbox(checked = clearHistory, onCheckedChange = { clearHistory = it })
                        Text("Browsing History", color = PrimaryText)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { clearCache = !clearCache }) {
                        Checkbox(checked = clearCache, onCheckedChange = { clearCache = it })
                        Text("WebView Cache & Storage", color = PrimaryText)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { clearCookies = !clearCookies }) {
                        Checkbox(checked = clearCookies, onCheckedChange = { clearCookies = it })
                        Text("Cookies & Site Logins", color = PrimaryText)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearBrowsingData(clearHistory, clearCache, clearCookies)
                        showClearDataDialog = false
                        Toast.makeText(context, "Selected browsing data cleared", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) { Text("Clear Now") }
            },
            dismissButton = { TextButton(onClick = { showClearDataDialog = false }) { Text("Cancel", color = SecondaryText) } }
        )
    }

    // Allowlist Manager Dialog
    if (showAllowlistDialog) {
        var newDomain by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAllowlistDialog = false },
            containerColor = PureWhite,
            title = { Text("Ad-Block Allowlist", color = PrimaryText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newDomain,
                            onValueChange = { newDomain = it },
                            label = { Text("example.com") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (newDomain.isNotBlank()) {
                                    viewModel.addAllowlistDomain(newDomain)
                                    newDomain = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                        ) { Text("Add") }
                    }
                    state.allowlistSites.forEach { site ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(site.domain, style = MaterialTheme.typography.bodyMedium, color = PrimaryText)
                            IconButton(onClick = { viewModel.removeAllowlistDomain(site.domain) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove domain", tint = DangerRed)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAllowlistDialog = false }) { Text("Close") } }
        )
    }

    // Website Permissions Dialog
    if (showSitePermissionsDialog) {
        AlertDialog(
            onDismissRequest = { showSitePermissionsDialog = false },
            containerColor = PureWhite,
            title = { Text("Website Permissions", color = PrimaryText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.websitePermissions.isEmpty()) {
                        Text("No website camera, microphone, or location decisions saved yet.", color = SecondaryText)
                    } else {
                        state.websitePermissions.forEach { perm ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(perm.origin, style = MaterialTheme.typography.titleSmall, color = PrimaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "Cam: ${perm.cameraAllowed} • Mic: ${perm.microphoneAllowed} • Loc: ${perm.locationAllowed}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SecondaryText
                                    )
                                }
                                IconButton(onClick = { viewModel.deleteWebsitePermission(perm.origin) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Revoke", tint = DangerRed)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (state.websitePermissions.isNotEmpty()) {
                    TextButton(onClick = { viewModel.clearAllWebsitePermissions() }) { Text("Reset All", color = DangerRed) }
                }
            },
            dismissButton = { TextButton(onClick = { showSitePermissionsDialog = false }) { Text("Close") } }
        )
    }

    // PIN Setup Dialog
    if (showPinDialog) {
        var pinInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            containerColor = PureWhite,
            title = { Text("4-Digit PIN Lock", color = PrimaryText) },
            text = {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { if (it.length <= 4 && it.all { ch -> ch.isDigit() }) pinInput = it },
                    label = { Text("Enter 4-digit PIN") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pinInput.length == 4) {
                            viewModel.setPinLock(pinInput)
                            showPinDialog = false
                            Toast.makeText(context, "PIN protection enabled", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                ) { Text("Save PIN") }
            },
            dismissButton = {
                Row {
                    if (prefs.pinLockHash.isNotEmpty()) {
                        TextButton(onClick = {
                            viewModel.clearPinLock()
                            showPinDialog = false
                        }) { Text("Remove PIN", color = DangerRed) }
                    }
                    TextButton(onClick = { showPinDialog = false }) { Text("Cancel", color = SecondaryText) }
                }
            }
        )
    }

    // About Info Dialog
    showAboutDialog?.let { topic ->
        val (title, body) = when (topic) {
            "privacy" -> "Privacy Policy" to "BA Float Browser stores bookmarks, history, sessions, and preferences strictly on your device using Room and DataStore. Incognito tabs isolate cookies and storage and wipe private session data when closed. SSL validation is strictly enforced."
            "licenses" -> "Open-Source Licenses" to "Built with Android Jetpack Compose, Material 3, Room, DataStore, Navigation Compose, AndroidX WebKit, AndroidX Biometric, AndroidX Media3 ExoPlayer, and Kotlin Coroutines."
            else -> "Contact & Support" to "BA Float Browser Support\nEmail: support@bafloatbrowser.app"
        }
        AlertDialog(
            onDismissRequest = { showAboutDialog = null },
            containerColor = PureWhite,
            title = { Text(title, color = PrimaryText) },
            text = { Text(body, style = MaterialTheme.typography.bodyMedium, color = SecondaryText) },
            confirmButton = { TextButton(onClick = { showAboutDialog = null }) { Text("Close") } }
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String, icon: ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
        Icon(icon, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(title, style = MaterialTheme.typography.labelMedium, color = AccentBlue)
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(color = HairlineBorder, modifier = Modifier.padding(horizontal = 16.dp))
}

@Composable
private fun SettingsNavRow(
    title: String,
    subtitle: String,
    leadingIcon: ImageVector? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = PrimaryText)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = SecondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = SecondaryText)
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    leadingIcon: ImageVector? = null,
    testTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = PrimaryText)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = SecondaryText)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = AccentBlue),
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
        )
    }
}

@Composable
private fun SettingsOptionSelectorRow(
    title: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = PrimaryText)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            options.forEach { opt ->
                val isSelected = opt == selected
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelect(opt) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) AccentBlueSoft else SecondarySurface,
                    border = BorderStroke(1.dp, if (isSelected) AccentBlue else HairlineBorder)
                ) {
                    Text(
                        text = opt,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) AccentBlue else SecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}
