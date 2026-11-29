package com.toadfiles.app.ui.recent

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.toadfiles.app.ToadViewModelFactory
import com.toadfiles.app.ui.Routes
import com.toadfiles.app.ui.TabReselect
import com.toadfiles.app.data.MediaRepository
import com.toadfiles.app.domain.BrowseLayout
import com.toadfiles.app.domain.FileCategory
import com.toadfiles.app.domain.Format
import com.toadfiles.app.ui.components.ApkInstallDialog
import com.toadfiles.app.ui.components.ConflictDialog
import com.toadfiles.app.ui.components.EmptyState
import com.toadfiles.app.ui.components.FileNameText
import com.toadfiles.app.ui.theme.toadFileIconFor
import com.toadfiles.app.ui.components.MediaEntryActionSheet
import com.toadfiles.app.ui.components.MediaOpOverlays
import com.toadfiles.app.ui.components.MediaTapRoute
import com.toadfiles.app.ui.components.PasswordPromptDialog
import com.toadfiles.app.ui.components.routeMediaTap
import com.toadfiles.app.util.Intents
import java.io.File

/**
 * Recent files from the OS media library. Each row is fully actionable: tap opens the
 * file, long-press opens the action sheet (open, open with, share, show in folder,
 * delete to trash, details, copy path), and long-press in selection mode builds a
 * multi-select batch. Trashed files are hidden by the repository.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun RecentScreen(
    bottomPadding: Dp,
    onBack: () -> Unit,
    onShowInFolder: (String) -> Unit,
    onOpenDrawer: (() -> Unit)? = null,
    /** Flaw fix: extractable archives route into Browse's extract-or-open dialog
     *  instead of a bare ACTION_VIEW that bounces back into toadFILES itself. */
    onOpenArchive: (File) -> Unit = {},
    vm: RecentViewModel = viewModel(factory = ToadViewModelFactory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var actionSheetFor by remember { mutableStateOf<MediaRepository.MediaEntry?>(null) }
    /** APK awaiting the shared install-confirm dialog (row tap or sheet "Open"). */
    var pendingInstallApk by remember { mutableStateOf<MediaRepository.MediaEntry?>(null) }
    // Grouping is derived per state emission; grouping timestamps are only meaningful
    // to a second, so a stable key of (filter, entries, day bucket) is not needed.
    val grouped = remember(state.entries) { RecentGrouping.grouped(state.entries) }

    LaunchedEffect(state.toast) {
        state.toast?.let {
            snackbar.showSnackbar(it)
            vm.consumeToast()
        }
    }

    // v2.1.0 tab re-tap: the second tap on the active Recent tab drops back to the
    // tab's top level — type filter to All, selection cleared. Switching tabs still
    // restores the filtered view — that behavior stays.
    LaunchedEffect(Unit) {
        TabReselect.events.collect { route ->
            if (route == Routes.RECENT) vm.resetToRoot()
        }
    }

    // Media data can change while the user is in another tab (new screenshots, files
    // deleted in Browse) — refresh every time this screen re-enters composition, the
    // same rule HomeScreen applies. The ViewModel is retained across tab switches, so
    // without this the entry list is whatever MediaStore said when the tab first opened.
    LaunchedEffect(Unit) { vm.refresh() }

    // Undo for deletes, exactly like Browse/Categories: trashed items go straight back.
    // The offer is consumed the moment it is shown (D2) so navigating away mid-window
    // can never resurrect an ancient undo later; keyed on the offer sequence so
    // consuming cannot cancel the snackbar that is still showing.
    LaunchedEffect(state.undoOfferSeq) {
        val trashed = state.lastTrashed ?: return@LaunchedEffect
        vm.consumeUndoOffer()
        val result = snackbar.showSnackbar(
            message = "Moved ${trashed.size} ${Format.itemWord(trashed.size)} to trash",
            actionLabel = "Undo",
            duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) vm.undoDelete(trashed)
    }

    val inSelection = state.selection.isNotEmpty()
    BackHandler(enabled = inSelection) { vm.clearSelection() }

    // The ONE tap-routing rule for this screen (see routeMediaTap): the system
    // package installer for APKs (a notes app was hijacking plain ACTION_VIEWs),
    // toadFILES' own extract flow for archives, an external viewer otherwise.
    val openEntry: (MediaRepository.MediaEntry) -> Unit = { e ->
        when (val route = routeMediaTap(e)) {
            is MediaTapRoute.InstallApk -> pendingInstallApk = e
            is MediaTapRoute.OpenArchive -> onOpenArchive(route.archive)
            is MediaTapRoute.OpenExternal ->
                if (!Intents.openContent(context, route.uri, route.mime)) {
                    vm.requestToast("No app can open this file")
                }
        }
    }

    Scaffold(
        modifier = Modifier.padding(bottom = bottomPadding),
        // Inset source of truth is the outer shell Scaffold in ToadNavHost; zeroing
        // these avoids a double status-bar pad (the v1.7.3 top "dead band").
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) { data -> Snackbar(data) } },
        topBar = {
            if (inSelection) {
                TopAppBar(
            windowInsets = WindowInsets(0, 0, 0, 0),
                    title = {
                        // MediaStore rows carry their own size; sum the selected
                        // ones from the cached entries (no re-query, no IO).
                        val selectedBytes = remember(state.selection, state.entries) {
                            val chosen = state.entries.filter { state.selection.contains(it.uri.toString()) }
                            if (chosen.isEmpty()) null else chosen.sumOf { it.size }
                        }
                        Text(Format.selectionLabel(state.selection.size, selectedBytes))
                    },
                    navigationIcon = {
                        IconButton(onClick = { vm.clearSelection() }) {
                            Icon(Icons.Outlined.Close, "Clear selection")
                        }
                    },
                    actions = {
                        IconButton(onClick = { vm.selectAll() }) {
                            Icon(Icons.Outlined.SelectAll, "Select all")
                        }
                        IconButton(onClick = {
                            val picked = vm.selectedEntries()
                            if (picked.isNotEmpty()) {
                                val mime = if (picked.size == 1) picked.first().mime else "*/*"
                                if (!Intents.shareUris(context, picked.map { it.uri }, mime)) {
                                    vm.requestToast("Could not share these items")
                                }
                            }
                            vm.clearSelection()
                        }) { Icon(Icons.Outlined.Share, "Share") }
                        IconButton(onClick = { vm.requestDelete(vm.selectedEntries()) }) {
                            Icon(Icons.Outlined.Delete, "Move to trash")
                        }
                    },
                )
            } else {
                TopAppBar(
            windowInsets = WindowInsets(0, 0, 0, 0),
                    title = { Text("Recent") },
                    navigationIcon = {
                        if (onOpenDrawer != null) {
                            IconButton(onClick = onOpenDrawer) { Icon(Icons.Outlined.Menu, "Open navigation menu") }
                        } else {
                            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
                        }
                    },
                    // v1.8.1: list ⇄ grid, same affordance as Browse and Categories.
                    actions = {
                        IconButton(onClick = { vm.toggleLayout() }) {
                            Icon(
                                if (state.layout == BrowseLayout.GRID)
                                    Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.GridView,
                                "Toggle list / grid view",
                            )
                        }
                    },
                    // v1.7.3: the toolbar Refresh button was replaced by pull-to-refresh
                    // on the list below (works on the empty state too).
                )
            }
        },
    ) { padding ->
        // Pull-to-refresh (v1.7.3) replaces the old toolbar Refresh button: drag down
        // on the list — or the empty state — to re-query the media library.
        PullToRefreshBox(
            isRefreshing = state.loading,
            onRefresh = { vm.refresh() },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
        Column(
            Modifier
                .fillMaxSize()
        ) {
            // Type filter tabs (All + every category) render independently of the result
            // state: picking a filter with no results must never hide the only way back
            // to "All" (the old empty state swallowed the whole filter row).
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 6.dp),
            ) {
                item {
                    FilterChip(
                        selected = state.filter == null,
                        onClick = { vm.setFilter(null) },
                        label = { Text("All") },
                    )
                }
                items(FileCategory.entries) { c ->
                    FilterChip(
                        selected = state.filter == c,
                        onClick = { vm.setFilter(c) },
                        label = { Text(c.label) },
                    )
                }
            }
            when {
                state.loading && state.entries.isEmpty() -> Row(
                    Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) { CircularProgressIndicator() }

                state.entries.isEmpty() -> EmptyState(
                    if (state.filter == null) {
                        "No recent files reported by the system media library"
                    } else {
                        "No recent ${state.filter!!.label.lowercase()} found"
                    },
                    Modifier.fillMaxSize(),
                )

                else -> if (state.layout == BrowseLayout.GRID) {
                    RecentGrid(
                        grouped = grouped,
                        state = state,
                        onEntryTap = { e ->
                            if (inSelection) vm.toggleSelection(e) else openEntry(e)
                        },
                        onEntryLongPress = { e -> vm.toggleSelection(e) },
                        onEntryMore = { e -> actionSheetFor = e },
                    )
                } else LazyColumn(Modifier.fillMaxSize()) {
                    grouped.forEach { (group, groupEntries) ->
                        stickyHeader(key = "header#${group.name}") {
                            Text(
                                group.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                        items(groupEntries, key = { "${it.category.name}#${it.id}" }) { e ->
                        RecentRow(
                            e = e,
                            selected = e.uri.toString() in state.selection,
                            onClick = {
                                if (inSelection) {
                                    vm.toggleSelection(e)
                                } else {
                                    openEntry(e)
                                }
                            },
                            // Press-and-hold starts multi-select, like Browse; the row's
                            // ⋮ keeps the action sheet one tap away.
                            onLongClick = { vm.toggleSelection(e) },
                            onMore = { actionSheetFor = e },
                        )
                        }
                    }
                    if (state.entries.size >= RecentViewModel.QUERY_LIMIT) {
                        item {
                            Text(
                                "Showing the first ${RecentViewModel.QUERY_LIMIT} results — narrow it with the filters above",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
        }
    }

    // Long-press action sheet — the same one the Categories drill-in uses, with the
    // shared wiring from ui/components (audit 7.3). "Open" follows the same routing
    // as a row tap: installer for APKs, the extract flow for archives.
    MediaEntryActionSheet(
        entry = actionSheetFor,
        onDismiss = { actionSheetFor = null },
        open = { e ->
            when (val route = routeMediaTap(e)) {
                is MediaTapRoute.InstallApk -> {
                    pendingInstallApk = e
                    true
                }
                is MediaTapRoute.OpenArchive -> {
                    onOpenArchive(route.archive)
                    true
                }
                is MediaTapRoute.OpenExternal ->
                    Intents.openContent(context, route.uri, route.mime)
            }
        },
        onShowInFolder = onShowInFolder,
        toast = vm::requestToast,
        requestDelete = { e -> vm.requestDelete(listOf(e)) },
        onDetails = vm::requestDetails,
        onExtract = vm::extractZip,
    )

    // APK install confirm: the shared dialog Browse shows, over the MediaStore uri —
    // the package installer gets the handoff, never a generic VIEW resolver.
    pendingInstallApk?.let { e ->
        ApkInstallDialog(
            apkName = e.name,
            launch = { Intents.installApkFromUri(context, e.uri) },
            onDismiss = { pendingInstallApk = null },
            toast = vm::requestToast,
        )
    }

    state.pendingDelete?.let { entries ->
        AlertDialog(
            onDismissRequest = { vm.dismissDelete() },
            title = { Text("Move ${entries.size} ${Format.itemWord(entries.size)} to trash?") },
            text = {
                Text("Items are moved to the toadFILES trash and kept for 30 days. " +
                    "You can restore them from the Trash page.")
            },
            confirmButton = {
                TextButton(onClick = { vm.confirmDelete() }) { Text("Move to trash") }
            },
            dismissButton = { TextButton(onClick = { vm.dismissDelete() }) { Text("Cancel") } },
        )
    }

    state.detailsOf?.let { e ->
        AlertDialog(
            onDismissRequest = { vm.dismissDetails() },
            title = { FileNameText(e.name) },
            text = {
                Column {
                    if (e.data != null) Text("Path: ${e.data}", style = MaterialTheme.typography.labelMedium)
                    Text("Type: ${e.mime}")
                    Text("Size: ${Format.size(e.size)}")
                    Text("Modified: ${Format.dateTime(e.dateModified)}")
                }
            },
            confirmButton = { TextButton(onClick = { vm.dismissDetails() }) { Text("Close") } },
        )
    }

    // Extract progress + result: the same op model Browse shows, shared wiring (audit 7.3).
    MediaOpOverlays(
        progress = state.progress,
        result = state.result,
        resultTitle = state.resultTitle,
        onCancel = { vm.cancelOp() },
        onDismissResult = { vm.dismissResult() },
    )

    // "Extract here" collision: the shared conflict dialog with Browse/Categories
    // semantics (keep both / replace / skip) — no more dead-end refusal toast.
    state.pendingExtractConflict?.let { pc ->
        ConflictDialog(
            conflicts = listOf(pc.target.name),
            targetName = pc.target.name,
            onDecide = { vm.resolveExtractConflict(it) },
            onDismiss = { vm.dismissExtractConflict() },
        )
    }

    // Encrypted archive: the extract came back passwordRequired — ask, then retry
    // with the same target dir / replace semantics (v1.8.0).
    state.pendingPasswordFor?.let { archive ->
        PasswordPromptDialog(
            archiveName = archive.name,
            onRetry = { pw -> vm.retryExtractWithPassword(pw) },
            onCancel = { vm.dismissPasswordPrompt() },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentRow(
    e: MediaRepository.MediaEntry,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMore: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    Surface(color = bg, shape = RoundedCornerShape(12.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (e.category == FileCategory.IMAGES || e.category == FileCategory.VIDEOS) {
                AsyncImage(
                    model = e.data?.let { java.io.File(it) } ?: e.uri,
                    contentDescription = e.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant,
                            RoundedCornerShape(10.dp),
                        ),
                )
            } else {
                Box(
                    Modifier
                        .size(48.dp)
                        .background(
                            MaterialTheme.colorScheme.primaryContainer,
                            RoundedCornerShape(10.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        toadFileIconFor(e.name.substringAfterLast('.', "")),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                FileNameText(e.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                    "${Format.size(e.size)} · ${Format.dateTime(e.dateModified)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // Row overflow: the action sheet lives here because long-press
            // is reserved for starting multi-select.
            if (!selected) {
                IconButton(onClick = onMore) {
                    Icon(
                        Icons.Outlined.MoreVert,
                        contentDescription = "More actions",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (selected) {
                Icon(Icons.Outlined.Check, "Selected", tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/**
 * v1.8.1: grid layout for Recent — the same toggle Browse and Categories have. Group
 * headers span the full width; each cell shows the media thumbnail (or an extension
 * badge), the name and the date. Long-press still starts multi-select, the ⋮ keeps the
 * action sheet one tap away, and the selected state mirrors the list's check mark.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentGrid(
    grouped: List<Pair<RecentGroup, List<MediaRepository.MediaEntry>>>,
    state: RecentUiState,
    onEntryTap: (MediaRepository.MediaEntry) -> Unit,
    onEntryLongPress: (MediaRepository.MediaEntry) -> Unit,
    onEntryMore: (MediaRepository.MediaEntry) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 112.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        grouped.forEach { (group, groupEntries) ->
            item(key = "header#${group.name}", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    group.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            gridItems(groupEntries, key = { "${it.category.name}#${it.id}" }) { e ->
                RecentGridCell(
                    e = e,
                    selected = e.uri.toString() in state.selection,
                    onClick = { onEntryTap(e) },
                    onLongClick = { onEntryLongPress(e) },
                    onMore = { onEntryMore(e) },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentGridCell(
    e: MediaRepository.MediaEntry,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMore: () -> Unit,
) {
    Card(
        modifier = Modifier
            .padding(4.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(14.dp),
        colors = if (selected) CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ) else CardDefaults.cardColors(),
    ) {
        Column(Modifier.padding(8.dp)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(96.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (e.category == FileCategory.IMAGES || e.category == FileCategory.VIDEOS) {
                    AsyncImage(
                        model = e.data?.let { java.io.File(it) } ?: e.uri,
                        contentDescription = e.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(96.dp)
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(10.dp),
                            ),
                    )
                } else {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(96.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            toadFileIconFor(e.name.substringAfterLast('.', "")),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                }
                if (selected) {
                    Icon(
                        Icons.Outlined.Check,
                        "Selected",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(20.dp)
                            .background(
                                MaterialTheme.colorScheme.surface,
                                CircleShape,
                            )
                            .padding(2.dp),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                FileNameText(
                    e.name,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f),
                )
                if (!selected) {
                    Icon(
                        Icons.Outlined.MoreVert,
                        contentDescription = "More actions",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(24.dp)
                            .combinedClickable(onClick = onMore, onLongClick = onMore),
                    )
                }
            }
            Text(
                Format.date(e.dateModified),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
