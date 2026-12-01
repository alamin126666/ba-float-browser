package com.example.features.floating

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BubbleChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Splitscreen
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.permissions.PermissionHelper
import com.example.data.models.FloatingDefaultSize
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FloatingVideoPlayerCard
import com.example.ui.components.MinimalWhiteCard
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBorder
import com.example.ui.theme.AccentBlueSoft
import com.example.ui.theme.CanvasBackground
import com.example.ui.theme.DangerRed
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecondarySurface
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenSoft
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberSoft

@Composable
fun FloatingScreen(
    viewModel: FloatingViewModel,
    onRequestOverlayPermission: () -> Unit,
    onOpenSplitView: () -> Unit,
    onEnterPip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val floatingPlayerState by viewModel.videoPlayerManager.floatingPlayerState.collectAsStateWithLifecycle()

    var hasOverlayPermission by remember { mutableStateOf(PermissionHelper.canDrawOverlays(context)) }
    var launchUrlInput by remember { mutableStateOf("https://www.google.com") }
    var mediaStreamUrl by remember { mutableStateOf("") }

    // Re-check overlay permission whenever user returns from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPermission = PermissionHelper.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(CanvasBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text("Floating Multitasking", style = MaterialTheme.typography.headlineMedium, color = PrimaryText)
                Text(
                    "Run up to ${state.preferences.maxFloatingWindows} independent overlay windows & smart bubbles",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText
                )
            }
        }

        // Overlay Permission Status Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (hasOverlayPermission) SuccessGreenSoft else WarningAmberSoft,
                border = BorderStroke(1.dp, if (hasOverlayPermission) SuccessGreen.copy(alpha = 0.25f) else WarningAmber.copy(alpha = 0.3f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = if (hasOverlayPermission) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = if (hasOverlayPermission) SuccessGreen else WarningAmber
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (hasOverlayPermission) "Overlay Permission Granted" else "Overlay Permission Required",
                                style = MaterialTheme.typography.titleSmall,
                                color = PrimaryText
                            )
                            Text(
                                text = if (hasOverlayPermission) {
                                    "Windows can float above other apps"
                                } else {
                                    "Enable \"Display over other apps\" to launch windows"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryText
                            )
                        }
                    }
                    if (!hasOverlayPermission) {
                        Button(
                            onClick = onRequestOverlayPermission,
                            colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("floating_grant_perm_btn")
                        ) {
                            Text("Grant")
                        }
                    }
                }
            }
        }

        // Launch New Floating Window / Smart Bubble Card
        item {
            MinimalWhiteCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Launch Floating Window", style = MaterialTheme.typography.titleMedium, color = PrimaryText)
                    OutlinedTextField(
                        value = launchUrlInput,
                        onValueChange = { launchUrlInput = it },
                        label = { Text("Website URL or search query") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (!PermissionHelper.canDrawOverlays(context)) {
                                    onRequestOverlayPermission()
                                } else {
                                    val launched = viewModel.launchWindow(launchUrlInput, startMinimized = false)
                                    if (!launched) {
                                        Toast.makeText(
                                            context,
                                            "Maximum ${state.preferences.maxFloatingWindows} windows reached",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("launch_window_btn"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Window")
                        }
                        OutlinedButton(
                            onClick = {
                                if (!PermissionHelper.canDrawOverlays(context)) {
                                    onRequestOverlayPermission()
                                } else {
                                    val launched = viewModel.launchWindow(launchUrlInput, startMinimized = true)
                                    if (!launched) {
                                        Toast.makeText(
                                            context,
                                            "Maximum ${state.preferences.maxFloatingWindows} windows reached",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("launch_bubble_btn"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HairlineBorder)
                        ) {
                            Icon(Icons.Filled.BubbleChart, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Start as Bubble", color = PrimaryText)
                        }
                    }
                }
            }
        }

        // Split View & Floating Video Quick Launchers
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MinimalWhiteCard(
                    onClick = onOpenSplitView,
                    modifier = Modifier.weight(1f).testTag("floating_split_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Splitscreen, contentDescription = null, tint = AccentBlue)
                        Text("Split View Browser", style = MaterialTheme.typography.titleSmall, color = PrimaryText)
                        Text("Dual side-by-side panels", style = MaterialTheme.typography.bodySmall, color = SecondaryText)
                    }
                }
                MinimalWhiteCard(
                    onClick = onEnterPip,
                    modifier = Modifier.weight(1f).testTag("floating_pip_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.PlayCircle, contentDescription = "Picture-in-Picture", tint = AccentBlue)
                        Text("Media & PiP", style = MaterialTheme.typography.titleSmall, color = PrimaryText)
                        Text("Tap to enter PiP mode", style = MaterialTheme.typography.bodySmall, color = SecondaryText)
                    }
                }
            }
        }

        // Floating Video Player (Media3 ExoPlayer)
        item {
            MinimalWhiteCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Floating Video Player", style = MaterialTheme.typography.titleMedium, color = PrimaryText)
                    Text(
                        "Play compatible direct MP4/HLS streams in a floating Media3 player with Picture-in-Picture and background audio.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText
                    )
                    OutlinedTextField(
                        value = mediaStreamUrl,
                        onValueChange = { mediaStreamUrl = it },
                        label = { Text("Direct media URL (https://...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (mediaStreamUrl.startsWith("https://") || mediaStreamUrl.startsWith("http://")) {
                                viewModel.launchFloatingVideoStream(mediaStreamUrl.trim(), "Floating Video Stream")
                            } else {
                                Toast.makeText(context, "Enter a valid HTTP/HTTPS media URL", Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                    ) {
                        Icon(Icons.Filled.PlayCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Play in Floating Player")
                    }
                }
            }
        }

        if (floatingPlayerState.isVisible) {
            item {
                FloatingVideoPlayerCard(
                    playerState = floatingPlayerState,
                    videoPlayerManager = viewModel.videoPlayerManager,
                    onEnterPip = onEnterPip
                )
            }
        }

        // Active Floating Windows & Smart Bubbles List
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Active Windows (${state.windows.size}/${state.preferences.maxFloatingWindows})",
                    style = MaterialTheme.typography.titleMedium,
                    color = PrimaryText
                )
                if (state.windows.isNotEmpty()) {
                    TextButton(onClick = { viewModel.closeAllWindows() }) {
                        Text("Close All", color = DangerRed)
                    }
                }
            }
        }

        if (state.windows.isEmpty()) {
            item {
                MinimalWhiteCard(modifier = Modifier.fillMaxWidth()) {
                    EmptyStateView(
                        icon = Icons.Filled.Layers,
                        title = "No Active Floating Windows",
                        subtitle = "Launch a floating browser window or bubble above to multitask across any app."
                    )
                }
            }
        } else {
            items(state.windows, key = { it.id }) { win ->
                MinimalWhiteCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(AccentBlueSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (win.isMinimized) Icons.Filled.BubbleChart else Icons.Filled.Layers,
                                contentDescription = null,
                                tint = AccentBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(win.title, style = MaterialTheme.typography.titleSmall, color = PrimaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (win.isMinimized) "Minimized Bubble • ${win.url}" else win.url,
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = {
                            if (win.isMinimized) viewModel.restoreWindow(win.id)
                            else viewModel.minimizeWindow(win.id)
                        }) {
                            Icon(
                                imageVector = if (win.isMinimized) Icons.Filled.OpenInFull else Icons.Filled.CloseFullscreen,
                                contentDescription = if (win.isMinimized) "Restore window" else "Minimize to bubble",
                                tint = AccentBlue
                            )
                        }
                        IconButton(onClick = { viewModel.closeWindow(win.id) }) {
                            Icon(Icons.Filled.Close, contentDescription = "Close window", tint = DangerRed)
                        }
                    }
                }
            }
        }

        // Quick Floating Behavior Controls
        item {
            MinimalWhiteCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Window & Bubble Controls", style = MaterialTheme.typography.titleMedium, color = PrimaryText)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FloatingDefaultSize.entries.forEach { size ->
                            val selected = state.preferences.floatingDefaultSize == size
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { viewModel.setDefaultSize(size) },
                                color = if (selected) AccentBlueSoft else SecondarySurface,
                                border = BorderStroke(1.dp, if (selected) AccentBlueBorder else HairlineBorder)
                            ) {
                                Box(modifier = Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                    Text(
                                        size.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) AccentBlue else SecondaryText
                                    )
                                }
                            }
                        }
                    }

                    Column {
                        Text(
                            "Window Opacity: ${(state.preferences.floatingTransparency * 100).toInt()}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryText
                        )
                        Slider(
                            value = state.preferences.floatingTransparency,
                            onValueChange = { viewModel.setTransparency(it) },
                            valueRange = 0.5f..1.0f,
                            colors = SliderDefaults.colors(thumbColor = AccentBlue, activeTrackColor = AccentBlue)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Snap Bubbles to Screen Edge", style = MaterialTheme.typography.titleSmall, color = PrimaryText)
                            Text("Automatically dock minimized bubbles cleanly", style = MaterialTheme.typography.bodySmall, color = SecondaryText)
                        }
                        Switch(
                            checked = state.preferences.bubbleSnapToEdge,
                            onCheckedChange = { viewModel.setSnapToEdge(it) },
                            colors = SwitchDefaults.colors(checkedTrackColor = AccentBlue)
                        )
                    }
                }
            }
        }
    }
}
