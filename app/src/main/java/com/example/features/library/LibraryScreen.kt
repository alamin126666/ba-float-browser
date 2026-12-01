package com.example.features.library

import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.models.BookmarkEntity
import com.example.data.models.DownloadStatus
import com.example.data.models.HistoryEntity
import com.example.data.models.SavedSessionEntity
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MinimalWhiteCard
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBorder
import com.example.ui.theme.AccentBlueSoft
import com.example.ui.theme.CanvasBackground
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedSoft
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecondarySurface
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenSoft
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onOpenUrl: (String) -> Unit,
    onSessionRestored: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTabIndex.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var selectedFolder by remember { mutableStateOf("All") }
    var editingBookmark by remember { mutableStateOf<BookmarkEntity?>(null) }
    var showAddBookmarkDialog by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var renamingSession by remember { mutableStateOf<SavedSessionEntity?>(null) }
    var showSaveSessionDialog by remember { mutableStateOf(false) }

    LaunchedEffect(selectedTab) {
        if (selectedTab == 2) {
            while (true) {
                viewModel.syncDownloads()
                delay(2000)
            }
        }
    }

    val tabTitles = listOf("Bookmarks", "History", "Downloads", "Sessions")

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CanvasBackground)
    ) {
        Surface(color = PureWhite) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Library", style = MaterialTheme.typography.headlineMedium, color = PrimaryText)
                    when (selectedTab) {
                        0 -> Button(
                            onClick = { showAddBookmarkDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add")
                        }
                        1 -> if (state.history.isNotEmpty()) {
                            TextButton(onClick = { showClearHistoryDialog = true }) {
                                Text("Clear All", color = DangerRed)
                            }
                        }
                        3 -> Button(
                            onClick = { showSaveSessionDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Save Tabs")
                        }
                    }
                }

                PrimaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = PureWhite,
                    contentColor = AccentBlue
                ) {
                    tabTitles.forEachIndexed { idx, label ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { viewModel.selectTab(idx) },
                            text = { Text(label, maxLines = 1) },
                            selectedContentColor = AccentBlue,
                            unselectedContentColor = SecondaryText,
                            modifier = Modifier.testTag("library_tab_$idx")
                        )
                    }
                }
            }
        }

        if (selectedTab == 0 || selectedTab == 1) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(if (selectedTab == 0) "Search bookmarks..." else "Search history...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = SecondaryText) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }

        when (selectedTab) {
            // 1. BOOKMARKS
            0 -> {
                val folders = remember(state.bookmarks) {
                    listOf("All") + state.bookmarks.map { it.folder }.distinct().sorted()
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    folders.forEach { folder ->
                        val active = selectedFolder == folder
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { selectedFolder = folder },
                            color = if (active) AccentBlueSoft else PureWhite,
                            border = BorderStroke(1.dp, if (active) AccentBlueBorder else HairlineBorder)
                        ) {
                            Text(
                                text = folder,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) AccentBlue else SecondaryText,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                val filteredBookmarks = state.bookmarks.filter { bm ->
                    (selectedFolder == "All" || bm.folder == selectedFolder) &&
                        (searchQuery.isBlank() ||
                            bm.title.contains(searchQuery, ignoreCase = true) ||
                            bm.url.contains(searchQuery, ignoreCase = true))
                }

                if (filteredBookmarks.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Filled.Bookmark,
                        title = "No Bookmarks Found",
                        subtitle = "Save your favorite websites and organize them by folder."
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredBookmarks, key = { it.id }) { bm ->
                            MinimalWhiteCard(
                                onClick = {
                                    viewModel.openUrlInBrowser(bm.url)
                                    onOpenUrl(bm.url)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(bm.title, style = MaterialTheme.typography.titleSmall, color = PrimaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${bm.folder} • ${bm.url}", style = MaterialTheme.typography.bodySmall, color = SecondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(onClick = { editingBookmark = bm }) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Edit bookmark", tint = AccentBlue)
                                    }
                                    IconButton(onClick = { viewModel.deleteBookmark(bm.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete bookmark", tint = DangerRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. HISTORY (Date-grouped)
            1 -> {
                val filteredHistory = state.history.filter {
                    searchQuery.isBlank() ||
                        it.title.contains(searchQuery, ignoreCase = true) ||
                        it.url.contains(searchQuery, ignoreCase = true)
                }
                if (filteredHistory.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Filled.History,
                        title = "Browsing History is Empty",
                        subtitle = "Websites you visit outside Incognito tabs appear here grouped by date."
                    )
                } else {
                    val grouped = remember(filteredHistory) { groupHistoryByDate(filteredHistory) }
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        grouped.forEach { (dateLabel, entries) ->
                            item(key = "header_$dateLabel") {
                                Text(
                                    text = dateLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = SecondaryText,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            }
                            items(entries, key = { it.id }) { entry ->
                                MinimalWhiteCard(
                                    onClick = {
                                        viewModel.openUrlInBrowser(entry.url)
                                        onOpenUrl(entry.url)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(entry.title, style = MaterialTheme.typography.titleSmall, color = PrimaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(entry.url, style = MaterialTheme.typography.bodySmall, color = SecondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        IconButton(onClick = { viewModel.deleteHistoryItem(entry.id) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete history entry", tint = SecondaryText)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. DOWNLOADS
            2 -> {
                if (state.downloads.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Filled.Download,
                        title = "No Downloads Yet",
                        subtitle = "Files downloaded via BA Float Browser appear here with live progress."
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(state.downloads, key = { it.id }) { item ->
                            val status = runCatching { DownloadStatus.valueOf(item.status) }.getOrDefault(DownloadStatus.PENDING)
                            MinimalWhiteCard(
                                onClick = {
                                    if (status == DownloadStatus.COMPLETED) {
                                        val opened = viewModel.openDownload(item)
                                        if (!opened) {
                                            Toast.makeText(context, "No app available to open this file", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.fileName, style = MaterialTheme.typography.titleSmall, color = PrimaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(item.url, style = MaterialTheme.typography.bodySmall, color = SecondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = when (status) {
                                                DownloadStatus.COMPLETED -> SuccessGreenSoft
                                                DownloadStatus.FAILED -> DangerRedSoft
                                                else -> AccentBlueSoft
                                            }
                                        ) {
                                            Text(
                                                text = status.name.lowercase().replaceFirstChar { it.uppercase() },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = when (status) {
                                                    DownloadStatus.COMPLETED -> SuccessGreen
                                                    DownloadStatus.FAILED -> DangerRed
                                                    else -> AccentBlue
                                                },
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                        IconButton(onClick = { viewModel.deleteDownload(item) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete download", tint = DangerRed)
                                        }
                                    }
                                    if (status == DownloadStatus.RUNNING || status == DownloadStatus.PENDING) {
                                        LinearProgressIndicator(
                                            progress = { (item.progress / 100f).coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth(),
                                            color = AccentBlue
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. SAVED SESSIONS
            3 -> {
                if (state.sessions.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Filled.Tab,
                        title = "No Saved Sessions",
                        subtitle = "Tap \"Save Tabs\" to store your current browser workspace for one-tap restoration."
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(state.sessions, key = { it.id }) { session ->
                            MinimalWhiteCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(session.name, style = MaterialTheme.typography.titleSmall, color = PrimaryText)
                                        Text("${session.tabCount} tabs", style = MaterialTheme.typography.bodySmall, color = SecondaryText)
                                    }
                                    IconButton(onClick = {
                                        viewModel.restoreSession(session)
                                        onSessionRestored()
                                    }) {
                                        Icon(Icons.Filled.Restore, contentDescription = "Restore session", tint = AccentBlue)
                                    }
                                    IconButton(onClick = { renamingSession = session }) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Rename session", tint = PrimaryText)
                                    }
                                    IconButton(onClick = { viewModel.deleteSession(session.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete session", tint = DangerRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Add / Edit Bookmark Dialog
    if (showAddBookmarkDialog || editingBookmark != null) {
        val target = editingBookmark
        var title by remember(target) { mutableStateOf(target?.title.orEmpty()) }
        var url by remember(target) { mutableStateOf(target?.url ?: "https://") }
        var folder by remember(target) { mutableStateOf(target?.folder ?: "General") }

        AlertDialog(
            onDismissRequest = {
                showAddBookmarkDialog = false
                editingBookmark = null
            },
            containerColor = PureWhite,
            title = { Text(if (target == null) "Add Bookmark" else "Edit Bookmark", color = PrimaryText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("URL") }, singleLine = true)
                    OutlinedTextField(value = folder, onValueChange = { folder = it }, label = { Text("Folder") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (url.isNotBlank()) {
                            viewModel.saveBookmark(
                                (target ?: BookmarkEntity(title = title, url = url)).copy(
                                    title = title.ifBlank { url },
                                    url = url.trim(),
                                    folder = folder.ifBlank { "General" },
                                    isPinnedOnHome = true
                                )
                            )
                        }
                        showAddBookmarkDialog = false
                        editingBookmark = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAddBookmarkDialog = false
                    editingBookmark = null
                }) {
                    Text("Cancel", color = SecondaryText)
                }
            }
        )
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            containerColor = PureWhite,
            title = { Text("Clear All History?", color = PrimaryText) },
            text = { Text("This permanently deletes all recorded browsing history entries.", color = SecondaryText) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllHistory()
                        showClearHistoryDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) {
                    Text("Clear All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) {
                    Text("Cancel", color = SecondaryText)
                }
            }
        )
    }

    renamingSession?.let { session ->
        var newName by remember(session) { mutableStateOf(session.name) }
        AlertDialog(
            onDismissRequest = { renamingSession = null },
            containerColor = PureWhite,
            title = { Text("Rename Session", color = PrimaryText) },
            text = {
                OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("Session name") }, singleLine = true)
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.renameSession(session, newName)
                        renamingSession = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                ) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renamingSession = null }) { Text("Cancel", color = SecondaryText) }
            }
        )
    }

    if (showSaveSessionDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveSessionDialog = false },
            containerColor = PureWhite,
            title = { Text("Save Current Tabs", color = PrimaryText) },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Session name") }, singleLine = true)
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveCurrentTabsAsSession(name)
                        showSaveSessionDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveSessionDialog = false }) { Text("Cancel", color = SecondaryText) }
            }
        )
    }
}

private fun groupHistoryByDate(entries: List<HistoryEntity>): List<Pair<String, List<HistoryEntity>>> {
    val formatter = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
    val groups = linkedMapOf<String, MutableList<HistoryEntity>>()
    entries.forEach { entry ->
        val label = when {
            DateUtils.isToday(entry.visitedAt) -> "Today"
            DateUtils.isToday(entry.visitedAt + DateUtils.DAY_IN_MILLIS) -> "Yesterday"
            else -> formatter.format(Date(entry.visitedAt))
        }
        groups.getOrPut(label) { mutableListOf() }.add(entry)
    }
    return groups.entries.map { it.key to it.value }
}
