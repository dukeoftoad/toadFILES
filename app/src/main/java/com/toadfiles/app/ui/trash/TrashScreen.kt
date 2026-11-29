package com.toadfiles.app.ui.trash

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.toadfiles.app.ToadViewModelFactory
import com.toadfiles.app.ui.Routes
import com.toadfiles.app.ui.TabReselect
import com.toadfiles.app.domain.Format
import com.toadfiles.app.domain.Trash
import com.toadfiles.app.domain.TrashEntry
import com.toadfiles.app.ui.components.ConfirmDialog
import com.toadfiles.app.ui.components.EmptyState
import com.toadfiles.app.ui.components.FileNameText
import com.toadfiles.app.ui.theme.EmptyTrashArt
import com.toadfiles.app.ui.components.ProgressOverlay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(
    bottomPadding: Dp,
    onBack: () -> Unit,
    onOpenDrawer: (() -> Unit)? = null,
    vm: TrashViewModel = viewModel(factory = ToadViewModelFactory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.toast) {
        state.toast?.let {
            snackbar.showSnackbar(it)
            vm.consumeToast()
        }
    }

    // v2.1.0 tab re-tap: the second tap on the active Trash tab clears the selection
    // (Trash has no deeper hierarchy to unwind — that IS its top level).
    LaunchedEffect(Unit) {
        TabReselect.events.collect { route ->
            if (route == Routes.TRASH) vm.clearSelection()
        }
    }

    Scaffold(
        modifier = Modifier.padding(bottom = bottomPadding),
        // Inset source of truth is the outer shell Scaffold in ToadNavHost; zeroing
        // these avoids a double status-bar pad (the v1.7.3 top "dead band").
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) { data -> Snackbar(data) } },
        topBar = {
            TopAppBar(
            windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Text(if (state.selection.isEmpty()) "Trash" else "${state.selection.size} selected")
                },
                navigationIcon = {
                    if (state.selection.isNotEmpty()) {
                        IconButton(onClick = { vm.clearSelection() }) {
                            Icon(Icons.Outlined.Close, "Clear selection")
                        }
                    } else if (onOpenDrawer != null) {
                        IconButton(onClick = onOpenDrawer) { Icon(Icons.Outlined.Menu, "Open navigation menu") }
                    } else {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
                    }
                },
                actions = {
                    if (state.selection.isNotEmpty()) {
                        // Batch restore never destroys data — no confirmation needed.
                        IconButton(onClick = { vm.requestBatchRestore() }) {
                            Icon(Icons.Outlined.Restore, "Restore selected")
                        }
                        IconButton(onClick = { vm.requestBatchDeleteForever() }) {
                            Icon(Icons.Outlined.DeleteForever, "Delete selected forever")
                        }
                    } else {
                        IconButton(onClick = { vm.requestEmpty() }, enabled = state.entries.isNotEmpty()) {
                            Icon(Icons.Outlined.DeleteSweep, "Empty trash")
                        }
                    }
                },
            )
        },
    ) { padding ->
        // Pull-to-refresh (v1.7.3): re-reads the trash folders (same reload the screen
        // runs after restore/delete/empty). Works on the empty state too.
        PullToRefreshBox(
            isRefreshing = state.loading,
            onRefresh = { vm.refresh() },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
        when {
            state.loading && state.entries.isEmpty() -> Row(
                Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) { CircularProgressIndicator() }

            state.entries.isEmpty() -> Column(
                Modifier
                    .fillMaxSize()
            ) {
                EmptyState("Trash is empty", art = { EmptyTrashArt() })
                Text(
                    "Deleted items are kept for ${Trash.RETENTION_DAYS} days, then removed automatically.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 32.dp),
                )
            }

            else -> LazyColumn(
                Modifier
                    .fillMaxSize()
            ) {
                item {
                    TrashSummaryCard(
                        count = state.entries.size,
                        totalBytes = state.totalBytes,
                        computingSizes = state.computingSizes,
                        perVolume = state.perVolume,
                        onEmpty = { vm.requestEmpty() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                    Text(
                        "Deleted items are kept for ${Trash.RETENTION_DAYS} days, then removed automatically. " +
                            "You can also undo a deletion right after it happens in Browse.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                }
                items(state.entries, key = { it.file.absolutePath }) { e ->
                    TrashRow(
                        e = e,
                        sizeText = state.sizes[e.file.absolutePath]?.let(Format::size)
                            ?: if (e.file.isFile) Format.size(e.file.length()) else null,
                        selected = e.file.absolutePath in state.selection,
                        selectionMode = state.selection.isNotEmpty(),
                        canRestore = e.originPath.isNotEmpty(),
                        onRestore = { vm.restore(e) },
                        onDelete = { vm.requestDeleteForever(e) },
                        onToggle = { vm.toggleSelection(e) },
                    )
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
        }
    }

    if (state.confirmingEmpty) {
        ConfirmDialog(
            title = "Empty trash?",
            message = "Permanently delete all ${state.entries.size} ${Format.itemWord(state.entries.size)}" +
                freedClause(state.totalBytes, state.computingSizes) + "? This cannot be undone.",
            confirmLabel = "Delete forever",
            destructive = true,
            onConfirm = { vm.emptyNow() },
            onDismiss = { vm.dismissEmpty() },
        )
    }

    // Permanent single-item deletion gets the same respect: confirm before destroying.
    state.confirmingDelete?.let { e ->
        ConfirmDialog(
            title = "Delete forever?",
            message = "Permanently delete \"" +
                (e.originPath.substringAfterLast('/').ifEmpty { e.file.name }) +
                "\"? This cannot be undone.",
            confirmLabel = "Delete forever",
            destructive = true,
            onConfirm = { vm.confirmDeleteForever() },
            onDismiss = { vm.dismissDeleteForever() },
        )
    }

    // Batch delete forever: same respect, applied to the whole selection (v1.7.5).
    if (state.confirmingBatchDelete) {
        val selectedBytes = state.selection.sumOf { state.sizes[it] ?: 0L }
        ConfirmDialog(
            title = "Delete ${state.selection.size} ${Format.itemWord(state.selection.size)} forever?",
            message = "Permanently delete the ${state.selection.size} selected ${Format.itemWord(state.selection.size)}" +
                freedClause(selectedBytes, false) + "? This cannot be undone.",
            confirmLabel = "Delete forever",
            destructive = true,
            onConfirm = { vm.confirmBatchDeleteForever() },
            onDismiss = { vm.dismissBatchDeleteForever() },
        )
    }

    // Shared progress overlay (owner report): the multi-item trash flows used to run
    // blind — no bar, no count, no way out. Same overlay Browse shows for its ops;
    // Cancel stops at the next item boundary, keeping what is already done.
    state.progress?.let { (title, p) ->
        ProgressOverlay(
            text = title,
            done = p.done,
            total = p.total,
            currentItem = p.currentItem,
            onCancel = { vm.cancelBatch() },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrashRow(
    e: TrashEntry,
    /** Size from the ViewModel's walk (v2.9); null while unknown (directories mid-walk). */
    sizeText: String?,
    selected: Boolean,
    selectionMode: Boolean,
    /** False when the entry lost its metadata: restore can never succeed (there is
     *  no origin to return to), so the affordance is not even offered (D6). Delete
     *  forever stays available. */
    canRestore: Boolean,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    onToggle: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(
                // Long-press enters selection mode (same affordance as Browse/Recent).
                onLongClick = onToggle,
                onClick = { if (selectionMode) onToggle() else if (canRestore) onRestore() },
            )
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selectionMode) {
            Checkbox(checked = selected, onCheckedChange = { onToggle() })
        } else {
            Icon(
                Icons.Outlined.Delete,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            FileNameText(
                e.originPath.substringAfterLast('/').ifEmpty { e.file.name },
                style = MaterialTheme.typography.bodyLarge,
                isDirectory = e.file.isDirectory,
            )
            Text(
                e.originPath.ifEmpty { "Original location unknown" },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(
                    sizeText,
                    "deleted ${Format.date(e.trashedAt)}",
                    purgeNote(e.trashedAt),
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!selectionMode) {
            if (canRestore) {
                IconButton(onClick = onRestore) { Icon(Icons.Outlined.Restore, "Restore") }
            }
            IconButton(onClick = onDelete) { Icon(Icons.Outlined.DeleteForever, "Delete forever") }
        } else if (selected) {
            Icon(
                Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** " freeing 1.2 GB" for the destructive-delete dialogs; "" while sizes are unknown. */
private fun freedClause(bytes: Long, computing: Boolean): String = when {
    computing -> ""
    bytes > 0L -> " — this frees ${Format.size(bytes)}"
    else -> ""
}

/** "auto-deletes in N days" per row; null when the trash time is unknown (never purged). */
private fun purgeNote(trashedAt: Long): String? {
    if (trashedAt <= 0L) return null
    val daysLeft = Trash.RETENTION_DAYS -
        ((System.currentTimeMillis() - trashedAt) / (24L * 60 * 60 * 1000)).toInt()
    return if (daysLeft > 0) "gone in $daysLeft" else "auto-delete due"
}

/**
 * v2.9 "how much can be freed" summary card: what the trash holds, how much disk
 * emptying it would return, and the per-volume breakdown. While the size walk is
 * still running the total shows a measuring state instead of a wrong number.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrashSummaryCard(
    count: Int,
    totalBytes: Long,
    computingSizes: Boolean,
    perVolume: List<TrashVolumeUsage>,
    onEmpty: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (computingSizes) "Measuring…" else Format.size(totalBytes),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        "held by ${count} ${Format.itemWord(count)} in trash",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onEmpty) { Text("Empty") }
            }
            if (perVolume.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    perVolume.forEach { v ->
                        androidx.compose.material3.SuggestionChip(
                            onClick = {},
                            enabled = false,
                            label = { Text("${v.volumeName}: ${Format.size(v.bytes)} · ${v.count}") },
                        )
                    }
                }
            }
            Text(
                "Emptying the trash frees ${if (computingSizes) "…" else Format.size(totalBytes)} of disk space.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}
