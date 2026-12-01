package com.example.features.splitview

import android.content.res.Configuration
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.models.SplitPanelState
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueSoft
import com.example.ui.theme.CanvasBackground
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecondarySurface
import com.example.ui.theme.SecondaryText

@Composable
fun SplitViewScreen(
    viewModel: SplitViewViewModel,
    onBackToBrowser: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBackToBrowser() }

    val leftState by viewModel.leftPanel.collectAsStateWithLifecycle()
    val rightState by viewModel.rightPanel.collectAsStateWithLifecycle()
    val ratio by viewModel.splitRatio.collectAsStateWithLifecycle()
    val leftVisible by viewModel.leftVisible.collectAsStateWithLifecycle()
    val rightVisible by viewModel.rightVisible.collectAsStateWithLifecycle()

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CanvasBackground)
    ) {
        // Split View Header Controls
        Surface(color = PureWhite) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBackToBrowser) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PrimaryText)
                        }
                        Text("Split View", style = MaterialTheme.typography.titleMedium, color = PrimaryText)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        RatioChip("50/50", selected = ratio in 0.48f..0.52f) { viewModel.setSplitRatio(0.5f) }
                        RatioChip("35/65", selected = ratio < 0.42f) { viewModel.setSplitRatio(0.35f) }
                        IconButton(
                            onClick = { viewModel.swapPanels() },
                            modifier = Modifier.testTag("split_swap_btn")
                        ) {
                            Icon(Icons.Filled.SwapHoriz, contentDescription = "Swap panels", tint = AccentBlue)
                        }
                        if (!leftVisible || !rightVisible) {
                            TextButton(onClick = { viewModel.restoreBothPanels() }) {
                                Icon(Icons.Filled.Restore, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Restore", color = AccentBlue)
                            }
                        }
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = HairlineBorder)
            }
        }

        // Responsive Split Viewport (Side-by-Side in Landscape, Top/Bottom in Portrait)
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val totalWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val totalHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

            if (leftVisible && rightVisible) {
                if (isLandscape) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        SplitPanelCard(
                            state = leftState,
                            canClose = true,
                            onNavigate = { viewModel.navigate("split_left", it) },
                            onBack = { viewModel.goBack("split_left") },
                            onForward = { viewModel.goForward("split_left") },
                            onReload = { viewModel.reload("split_left") },
                            onClose = { viewModel.closePanel("split_left") },
                            webViewProvider = { viewModel.getWebView("split_left") },
                            modifier = Modifier.weight(ratio).fillMaxHeight()
                        )
                        // Draggable vertical divider
                        Box(
                            modifier = Modifier
                                .width(14.dp)
                                .fillMaxHeight()
                                .background(SecondarySurface)
                                .pointerInput(Unit) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        viewModel.setSplitRatio(ratio + (dragAmount.x / totalWidthPx))
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(AccentBlue)
                            )
                        }
                        SplitPanelCard(
                            state = rightState,
                            canClose = true,
                            onNavigate = { viewModel.navigate("split_right", it) },
                            onBack = { viewModel.goBack("split_right") },
                            onForward = { viewModel.goForward("split_right") },
                            onReload = { viewModel.reload("split_right") },
                            onClose = { viewModel.closePanel("split_right") },
                            webViewProvider = { viewModel.getWebView("split_right") },
                            modifier = Modifier.weight(1f - ratio).fillMaxHeight()
                        )
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        SplitPanelCard(
                            state = leftState,
                            canClose = true,
                            onNavigate = { viewModel.navigate("split_left", it) },
                            onBack = { viewModel.goBack("split_left") },
                            onForward = { viewModel.goForward("split_left") },
                            onReload = { viewModel.reload("split_left") },
                            onClose = { viewModel.closePanel("split_left") },
                            webViewProvider = { viewModel.getWebView("split_left") },
                            modifier = Modifier.weight(ratio).fillMaxWidth()
                        )
                        // Draggable horizontal divider
                        Box(
                            modifier = Modifier
                                .height(18.dp)
                                .fillMaxWidth()
                                .background(SecondarySurface)
                                .pointerInput(Unit) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        viewModel.setSplitRatio(ratio + (dragAmount.y / totalHeightPx))
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.DragHandle,
                                contentDescription = "Resize split divider",
                                tint = AccentBlue,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        SplitPanelCard(
                            state = rightState,
                            canClose = true,
                            onNavigate = { viewModel.navigate("split_right", it) },
                            onBack = { viewModel.goBack("split_right") },
                            onForward = { viewModel.goForward("split_right") },
                            onReload = { viewModel.reload("split_right") },
                            onClose = { viewModel.closePanel("split_right") },
                            webViewProvider = { viewModel.getWebView("split_right") },
                            modifier = Modifier.weight(1f - ratio).fillMaxWidth()
                        )
                    }
                }
            } else if (leftVisible) {
                SplitPanelCard(
                    state = leftState,
                    canClose = false,
                    onNavigate = { viewModel.navigate("split_left", it) },
                    onBack = { viewModel.goBack("split_left") },
                    onForward = { viewModel.goForward("split_left") },
                    onReload = { viewModel.reload("split_left") },
                    onClose = {},
                    webViewProvider = { viewModel.getWebView("split_left") },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                SplitPanelCard(
                    state = rightState,
                    canClose = false,
                    onNavigate = { viewModel.navigate("split_right", it) },
                    onBack = { viewModel.goBack("split_right") },
                    onForward = { viewModel.goForward("split_right") },
                    onReload = { viewModel.reload("split_right") },
                    onClose = {},
                    webViewProvider = { viewModel.getWebView("split_right") },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun SplitPanelCard(
    state: SplitPanelState,
    canClose: Boolean,
    onNavigate: (String) -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
    onClose: () -> Unit,
    webViewProvider: () -> android.webkit.WebView,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    var address by remember(state.panelId, state.url) { mutableStateOf(state.url) }

    Column(modifier = modifier.background(PureWhite)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PureWhite)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, enabled = state.canGoBack, modifier = Modifier.size(30.dp)) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = if (state.canGoBack) PrimaryText else SecondaryText.copy(alpha = 0.35f),
                    modifier = Modifier.size(16.dp)
                )
            }
            IconButton(onClick = onForward, enabled = state.canGoForward, modifier = Modifier.size(30.dp)) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Forward",
                    tint = if (state.canGoForward) PrimaryText else SecondaryText.copy(alpha = 0.35f),
                    modifier = Modifier.size(16.dp)
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SecondarySurface)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                BasicTextField(
                    value = address,
                    onValueChange = { address = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        color = PrimaryText,
                        fontFamily = JetBrainsMonoFamily
                    ),
                    cursorBrush = SolidColor(AccentBlue),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = {
                        focusManager.clearFocus()
                        onNavigate(address)
                    }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            IconButton(onClick = onReload, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Filled.Refresh, contentDescription = "Reload", tint = AccentBlue, modifier = Modifier.size(16.dp))
            }
            if (canClose) {
                IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Close panel", tint = SecondaryText, modifier = Modifier.size(16.dp))
                }
            }
        }
        if (state.isLoading) {
            LinearProgressIndicator(
                progress = { (state.progress / 100f).coerceIn(0.05f, 1f) },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = AccentBlue
            )
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            key(state.panelId) {
                AndroidView(
                    factory = {
                        webViewProvider().also { wv ->
                            (wv.parent as? ViewGroup)?.removeView(wv)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun RatioChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) AccentBlueSoft else SecondarySurface,
        border = BorderStroke(1.dp, if (selected) AccentBlue else HairlineBorder)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) AccentBlue else SecondaryText,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
        )
    }
}
