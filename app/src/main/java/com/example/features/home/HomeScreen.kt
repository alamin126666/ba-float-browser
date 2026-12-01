package com.example.features.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Splitscreen
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.security.UrlSecurityValidator
import com.example.data.models.SearchEngine
import com.example.ui.components.MinimalWhiteCard
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBorder
import com.example.ui.theme.AccentBlueSoft
import com.example.ui.theme.CanvasBackground
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecondarySurface
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenSoft

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenBrowserUrl: (String, Boolean) -> Unit,
    onSelectExistingTab: (String) -> Unit,
    onOpenFloatingSection: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onOpenSplitView: () -> Unit,
    onOpenLibraryTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(CanvasBackground),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Brand Header + Shield Stat Pill
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "BA Float Browser",
                        style = MaterialTheme.typography.headlineMedium,
                        color = PrimaryText
                    )
                    Text(
                        text = "Multitasking workspace • Minimal Edition",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText
                    )
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = SuccessGreenSoft,
                    border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Shield,
                            contentDescription = "Blocked trackers",
                            tint = SuccessGreen,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "${state.preferences.blockedRequestsTotal} blocked",
                            style = MaterialTheme.typography.labelMedium,
                            color = SuccessGreen
                        )
                    }
                }
            }
        }

        // Welcome Hero Card with Custom Illustration
        item {
            MinimalWhiteCard(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(126.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_floating_hero),
                        contentDescription = "Floating browser workspace",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(PureWhite.copy(alpha = 0.72f))
                            .padding(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.align(Alignment.CenterStart),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Browse above any app",
                                style = MaterialTheme.typography.titleLarge,
                                color = PrimaryText
                            )
                            Text(
                                text = "${state.openTabs.size} open tab${if (state.openTabs.size == 1) "" else "s"} • ${state.activeFloatingWindows.size} active floating window${if (state.activeFloatingWindows.size == 1) "" else "s"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryText
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        val ok = viewModel.launchFloatingWindow(state.preferences.homepageUrl)
                                        if (!ok) {
                                            onRequestOverlayPermission()
                                        } else {
                                            onOpenFloatingSection()
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    modifier = Modifier.testTag("home_launch_floating_btn")
                                ) {
                                    Icon(Icons.Filled.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Launch Floating", style = MaterialTheme.typography.labelLarge)
                                }
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(onClick = onOpenSplitView)
                                        .testTag("home_open_split_btn"),
                                    shape = RoundedCornerShape(12.dp),
                                    color = PureWhite,
                                    border = BorderStroke(1.dp, HairlineBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Filled.Splitscreen, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Split View", style = MaterialTheme.typography.labelLarge, color = PrimaryText)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Search & URL Omnibox + Suggestions + Search Engine Selector
        item {
            MinimalWhiteCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp).animateContentSize(tween(200))) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(SecondarySurface)
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Search,
                            contentDescription = "Search",
                            tint = AccentBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        BasicTextField(
                            value = state.searchQuery,
                            onValueChange = viewModel::onSearchQueryChanged,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = PrimaryText),
                            cursorBrush = SolidColor(AccentBlue),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    if (state.searchQuery.isNotBlank()) {
                                        val q = state.searchQuery
                                        viewModel.onSearchQueryChanged("")
                                        onOpenBrowserUrl(q, false)
                                    }
                                }
                            ),
                            decorationBox = { innerTextField ->
                                if (state.searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search ${state.preferences.searchEngine.displayName} or enter URL",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = SecondaryText
                                    )
                                }
                                innerTextField()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_search_input")
                        )
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { viewModel.onSearchQueryChanged("") },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = SecondaryText, modifier = Modifier.size(16.dp))
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Surface(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        val q = state.searchQuery
                                        viewModel.onSearchQueryChanged("")
                                        onOpenBrowserUrl(q, false)
                                    },
                                shape = CircleShape,
                                color = AccentBlue
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "Go",
                                    tint = PureWhite,
                                    modifier = Modifier.padding(6.dp).size(16.dp)
                                )
                            }
                        }
                    }

                    // Live Search Suggestions
                    AnimatedVisibility(
                        visible = state.suggestions.isNotEmpty(),
                        enter = expandVertically(tween(200)) + fadeIn(tween(200)),
                        exit = shrinkVertically(tween(160)) + fadeOut(tween(150))
                    ) {
                        Column {
                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(color = HairlineBorder)
                            state.suggestions.forEach { (title, url) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            viewModel.onSearchQueryChanged("")
                                            onOpenBrowserUrl(url, false)
                                        }
                                        .padding(vertical = 10.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.Public, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(title, style = MaterialTheme.typography.titleSmall, color = PrimaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(url, style = MaterialTheme.typography.bodySmall, color = SecondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SearchEngine.entries.forEach { engine ->
                            val selected = state.preferences.searchEngine == engine
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable { viewModel.selectSearchEngine(engine) }
                                    .testTag("engine_chip_${engine.name.lowercase()}"),
                                shape = RoundedCornerShape(20.dp),
                                color = if (selected) AccentBlueSoft else SecondarySurface,
                                border = BorderStroke(1.dp, if (selected) AccentBlueBorder else HairlineBorder)
                            ) {
                                Text(
                                    text = engine.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) AccentBlue else SecondaryText,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quick Actions Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickAccessTile(
                    icon = Icons.Filled.VisibilityOff,
                    label = "Incognito",
                    onClick = { onOpenBrowserUrl(state.preferences.homepageUrl, true) },
                    modifier = Modifier.weight(1f).testTag("quick_incognito")
                )
                QuickAccessTile(
                    icon = Icons.Filled.Bookmark,
                    label = "Bookmarks",
                    onClick = { onOpenLibraryTab(0) },
                    modifier = Modifier.weight(1f).testTag("quick_bookmarks")
                )
                QuickAccessTile(
                    icon = Icons.Filled.Download,
                    label = "Downloads",
                    onClick = { onOpenLibraryTab(2) },
                    modifier = Modifier.weight(1f).testTag("quick_downloads")
                )
                QuickAccessTile(
                    icon = Icons.Filled.History,
                    label = "History",
                    onClick = { onOpenLibraryTab(1) },
                    modifier = Modifier.weight(1f).testTag("quick_history")
                )
            }
        }

        // Quick Bookmarks Grid/Carousel
        if (state.pinnedBookmarks.isNotEmpty()) {
            item {
                SectionHeader(title = "Quick Bookmarks", actionText = "View all", onAction = { onOpenLibraryTab(0) })
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.pinnedBookmarks, key = { it.id }) { bookmark ->
                        MinimalWhiteCard(
                            onClick = { onOpenBrowserUrl(bookmark.url, false) },
                            modifier = Modifier.width(120.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(AccentBlueSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = bookmark.title.take(1).uppercase(),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = AccentBlue
                                    )
                                }
                                Text(
                                    text = bookmark.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = PrimaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = UrlSecurityValidator.extractHost(bookmark.url),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recent Open Tabs
        if (state.openTabs.isNotEmpty()) {
            item {
                SectionHeader(title = "Recent Tabs", actionText = "${state.openTabs.size} open", onAction = {
                    state.openTabs.firstOrNull()?.let { onSelectExistingTab(it.id) }
                })
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.openTabs, key = { it.id }) { tab ->
                        MinimalWhiteCard(
                            onClick = { onSelectExistingTab(tab.id) },
                            modifier = Modifier.width(180.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (tab.isIncognito) Icons.Filled.VisibilityOff else Icons.Filled.Tab,
                                    contentDescription = null,
                                    tint = AccentBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        tab.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = PrimaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        UrlSecurityValidator.extractHost(tab.url).ifBlank { tab.url },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SecondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recent Browsing Sessions
        if (state.savedSessions.isNotEmpty()) {
            item {
                SectionHeader(title = "Saved Sessions", actionText = "Manage", onAction = { onOpenLibraryTab(3) })
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.savedSessions.take(3).forEach { session ->
                        MinimalWhiteCard(
                            onClick = {
                                viewModel.restoreSession(session)
                                state.openTabs.firstOrNull()?.let { onSelectExistingTab(it.id) }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(session.name, style = MaterialTheme.typography.titleSmall, color = PrimaryText)
                                    Text("${session.tabCount} tabs saved", style = MaterialTheme.typography.bodySmall, color = SecondaryText)
                                }
                                Text("Restore", style = MaterialTheme.typography.labelLarge, color = AccentBlue)
                            }
                        }
                    }
                }
            }
        }

        // Recently Visited Websites
        if (state.recentHistory.isNotEmpty()) {
            item {
                SectionHeader(title = "Recently Visited", actionText = "History", onAction = { onOpenLibraryTab(1) })
                Spacer(modifier = Modifier.height(8.dp))
                MinimalWhiteCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        state.recentHistory.take(5).forEachIndexed { idx, entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenBrowserUrl(entry.url, false) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.History, contentDescription = null, tint = SecondaryText, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.title, style = MaterialTheme.typography.titleSmall, color = PrimaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(entry.url, style = MaterialTheme.typography.bodySmall, color = SecondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (idx < state.recentHistory.take(5).lastIndex) {
                                HorizontalDivider(color = HairlineBorder, modifier = Modifier.padding(horizontal = 14.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickAccessTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    MinimalWhiteCard(
        onClick = onClick,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(AccentBlueSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = AccentBlue, modifier = Modifier.size(18.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = PrimaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    actionText: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = PrimaryText)
        Text(
            text = actionText,
            style = MaterialTheme.typography.labelLarge,
            color = AccentBlue,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onAction)
                .padding(horizontal = 6.dp, vertical = 4.dp)
        )
    }
}
