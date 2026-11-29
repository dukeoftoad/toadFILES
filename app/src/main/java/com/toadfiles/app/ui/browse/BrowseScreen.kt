package com.toadfiles.app.ui.browse

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarDuration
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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import android.os.Environment
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.toadfiles.app.ToadViewModelFactory
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import com.toadfiles.app.data.Clipboard
import com.toadfiles.app.ui.Routes
import com.toadfiles.app.ui.TabReselect
import com.toadfiles.app.ui.components.TransferBar
import com.toadfiles.app.ui.components.blinkTwice
import com.toadfiles.app.ui.components.ApkInstallDialog
import com.toadfiles.app.domain.ArchiveOps
import com.toadfiles.app.domain.ArchiveFormat
import com.toadfiles.app.domain.BackKeyAction
import com.toadfiles.app.domain.BrowseLayout
import com.toadfiles.app.domain.CompressLevel
import com.toadfiles.app.domain.FileItem
import com.toadfiles.app.domain.FilterMode
import com.toadfiles.app.domain.Format
import com.toadfiles.app.domain.SortMode
import com.toadfiles.app.ui.components.ConflictDialog
import com.toadfiles.app.ui.components.CompressDialog
import com.toadfiles.app.ui.components.PasswordPromptDialog
import com.toadfiles.app.ui.components.ConfirmDialog
import com.toadfiles.app.ui.components.EmptyState
import com.toadfiles.app.ui.components.FileNameText
import com.toadfiles.app.ui.components.HopIn
import com.toadfiles.app.ui.theme.LocalToadMotion
import com.toadfiles.app.ui.theme.NoResultsArt
import com.toadfiles.app.ui.components.FileActionSheet
import com.toadfiles.app.ui.components.FileGridCell
import com.toadfiles.app.ui.components.FileRow
import com.toadfiles.app.ui.components.NameInputDialog
import com.toadfiles.app.ui.components.ProgressOverlay
import com.toadfiles.app.ui.components.PropertiesSheet
import com.toadfiles.app.ui.components.ResultDialog
import com.toadfiles.app.ui.components.SortMenu
import com.toadfiles.app.util.Intents
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BrowseScreen(
    initialDir: String,
    bottomPadding: Dp,
    onNavigateUp: () -> Unit,
    revealName: String? = null,
    // v1.11: "Open with toadFILES" handoff — archive to open the extract-or-open
    // dialog for, plus (cache-copied streams only) the real folder to extract into.
    openArchivePath: String? = null,
    archiveDestPath: String? = null,
    vm: BrowseViewModel = viewModel(factory = ToadViewModelFactory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var filterMenuOpen by remember { mutableStateOf(false) }
    var moreMenuOpen by remember { mutableStateOf(false) }
    // Overflow (⋮) of the non-selection top bar: search and the hidden-files toggle
    // moved behind it so the toolbar stays minimal and the search field stops
    // permanently taking a row of space. Separate state from the selection bar's
    // moreMenuOpen — only one bar is composed at a time, but they are distinct menus.
    var browseMenuOpen by remember { mutableStateOf(false) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    val searchFocus = remember { FocusRequester() }
    // v1.7.3 abortConfirm: set when the user cancels the progress overlay while the
    // confirmation setting is on; cleared by the dialog's buttons. rememberSaveable:
    // the VM-driven dialog survives rotation, so its transient state must too —
    // a plain remember silently closed it on every configuration change.
    var pendingAbortConfirm by rememberSaveable { mutableStateOf(false) }

    // v2.1.1 (owner report): the Browse tab must reopen in the folder the user left
    // it in. A tab switch pops this entry with saveState=true — rememberSaveable UI
    // state survives, ViewModels do NOT — and the fresh screen used to re-open the
    // static start folder right over the user's drill-in, so "Browse → Home →
    // Browse" always landed back at the tab's top. Carrying the open folder in
    // saved state restores it; the start folder is handed to the ViewModel
    // separately (seedBrowseRoot) so re-tap's "back to the top" still points at
    // the tab's own root, not at wherever the user happened to be when they left.
    var lastOpenPath by rememberSaveable { mutableStateOf<String?>(null) }
    val startDir = remember {
        // Bottom-bar Browse passes an empty dir; default to the external storage root
        // so the tab opens to a real folder instead of an empty screen.
        if (initialDir.isNotBlank()) File(initialDir) else Environment.getExternalStorageDirectory()
    }
    LaunchedEffect(startDir) {
        vm.seedBrowseRoot(startDir)
        val target = lastOpenPath?.let(::File) ?: startDir
        // Skip when the ViewModel is already showing the target (rotation keeps the
        // ViewModel alive; a restored tab gets a fresh one with dir == null).
        if (state.dir?.path != target.path) vm.openDir(target)
    }
    // Keep the saved pointer in step with the user's navigation. Never writes null,
    // so a restored path cannot be wiped before the first listing lands.
    LaunchedEffect(state.dir) { state.dir?.path?.let { lastOpenPath = it } }

    // The search field only exists while it is revealed from the overflow menu;
    // focus it as soon as it composes so typing can start immediately. Waiting one
    // frame keeps the focus node attached, and requestFocus is guarded because it
    // throws when its target is not in the hierarchy yet.
    LaunchedEffect(searchOpen) {
        if (searchOpen) {
            withFrameNanos { }
            runCatching { searchFocus.requestFocus() }
        }
    }

    var pendingInstallApk by rememberSaveable { mutableStateOf<File?>(null) }
    var pendingActionSheet by remember { mutableStateOf<FileItem?>(null) }
    /** An archive (.zip/.7z) the user tapped: offered the extract-or-open dialog
     *  instead of an open-with intent (v1.7.1 fix: archives never fall through to
     *  ACTION_VIEW). v1.7.3: the dialog only shows for tap action MENU — EXTRACT and
     *  OPEN_WITH (Settings → Archive actions) are dispatched directly in openItem.
     *  v1.11 flaw fix: carries the "here" destination too — a handed-over archive
     *  that only exists in the cache extracts into [ArchiveTap.hereDest] (Download)
     *  instead of an invisible cache folder, and the dialog also offers
     *  "Extract to…" (anywhere the user navigates to). */
    var pendingArchiveTap by remember { mutableStateOf<ArchiveTap?>(null) }
    /** Archive being routed through Browse so the user can choose its destination folder. */
    var pendingExtractTo by rememberSaveable { mutableStateOf<File?>(null) }

    // ---- Incoming "Open with toadFILES" handoff (v1.11) ----
    // MainActivity resolved the handed-over uri to a real file and routed it here.
    // Flaw fix: the handoff now ALWAYS opens the extract-or-open dialog — the
    // archive_dest names what "here" means for a stream copy that only exists in
    // the cache (Download), it never auto-starts the extraction. Consumed once,
    // like the reveal pinpoint below, so rotation never replays it.
    var consumedOpenArchive by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(openArchivePath) {
        val target = openArchivePath?.takeIf { it != consumedOpenArchive } ?: return@LaunchedEffect
        consumedOpenArchive = target
        val archive = File(target)
        if (!archive.isFile) {
            vm.requestToast("That file is no longer available")
            return@LaunchedEffect
        }
        val dest = archiveDestPath?.let(::File)
        pendingArchiveTap = ArchiveTap(archive, dest)
    }
    // v2.1.0 tab re-tap: the second tap on the active Browse tab jumps back to the
    // folder this tab first opened (its top level), dropping any in-tree search.
    // Switching tabs still restores the last folder — that behavior stays.
    // v2.1.1 fix: the bus carries the tab's BASE route ("browse"), while
    // Routes.BROWSE is the full "browse?dir={dir}&…" pattern — comparing against
    // the pattern never matched, so Browse's re-tap was a silent no-op. Compare
    // base-to-base, the way the other tab collectors do.
    LaunchedEffect(Unit) {
        TabReselect.events.collect { route ->
            if (route.substringBefore('?') == Routes.BROWSE.substringBefore('?')) vm.resetToRoot()
        }
    }

    LaunchedEffect(state.toast) {
        state.toast?.let {
            snackbar.showSnackbar(it)
            vm.consumeToast()
        }
    }

    // Post-extract redirect (v1.7.1): navigate into the freshly extracted folder using
    // Browse's own internal navigation (openDir re-lists and rebuilds breadcrumbs).
    LaunchedEffect(Unit) {
        vm.events.collect { e ->
            when (e) {
                is ExtractEvent.ExtractCompleted -> vm.openDir(e.destination)
            }
        }
    }

    // Undo for deletes: trashed items go straight back to their original location.
    // The offer is consumed the moment it is shown (D2): navigating away mid-window
    // must never leave a stale offer in the retained ViewModel that resurrects an
    // ancient undo later. Keyed on the offer sequence — not on the payload — so
    // consuming (nulling lastTrashed) cannot cancel the snackbar still showing.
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

    val selectionMode = state.selection.isNotEmpty()
    // v1.11: the user's motion choice drives the transfer bar's slide and overshoot.
    val motion = LocalToadMotion.current
    BackHandler(enabled = pendingExtractTo != null) { pendingExtractTo = null }
    BackHandler(enabled = selectionMode && pendingExtractTo == null) { vm.clearSelection() }

    // ---- "Show in folder" pinpoint (owner report) ----
    // A bare folder jump left the user hunting for the file themselves; now the
    // listing scrolls to the revealed file and blinks it twice. [consumedReveal]
    // survives process death (saveable) and blocks a re-blink when the user comes
    // back to this entry; [activeReveal] drives the row flash only while the
    // blink coroutine is actually running.
    var consumedReveal by rememberSaveable { mutableStateOf<String?>(null) }
    var activeReveal by remember { mutableStateOf<String?>(null) }
    var blinkOn by remember { mutableStateOf(false) }
    val revealTarget = revealName?.takeIf { it != consumedReveal }
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    LaunchedEffect(revealTarget, state.loading, state.items) {
        val name = revealTarget ?: return@LaunchedEffect
        if (state.loading || state.items.isEmpty()) return@LaunchedEffect
        val index = state.items.filter { state.filterMode.matches(it.name) }
            .indexOfFirst { it.file.name == name }
        if (index < 0) {
            // Vanished or filtered out — consume without acting, nothing to point at.
            consumedReveal = name
            return@LaunchedEffect
        }
        try {
            activeReveal = name
            if (state.settings.browseLayout == BrowseLayout.GRID) {
                gridState.animateScrollToItem(index)
            } else {
                listState.animateScrollToItem(index)
            }
            blinkTwice { on -> blinkOn = on }
            // Consume only AFTER the pinpoint finished: writing it earlier would
            // re-key this very effect mid-scroll and cancel the work (CI-caught).
            consumedReveal = name
        } finally {
            // Cancellation-safe settle: a mid-blink re-list must never strand the row lit.
            activeReveal = null
            blinkOn = false
        }
    }
    BackHandler(enabled = !selectionMode && pendingExtractTo == null) {
        // v1.7.3 back-key setting: EXIT leaves Browse from any depth — the same thing
        // the old back-at-root behavior did (onNavigateUp → popBackStack; Browse is a
        // bottom-bar tab, so popping with an empty stack stays put, matching the
        // previous root behavior exactly). PARENT walks up one folder per press.
        if (state.settings.backKeyAction == BackKeyAction.EXIT) {
            onNavigateUp()
            return@BackHandler
        }
        val dir = state.dir
        val canGoUp = dir != null && state.breadcrumbs.size > 1 && dir.parentFile?.canRead() == true
        val parent = dir?.parentFile
        if (canGoUp && parent != null) vm.openDir(parent) else onNavigateUp()
    }
    // Registered last, so it wins: while a search is active, Back first clears the search
    // instead of jumping out of the folder.
    BackHandler(enabled = !selectionMode && pendingExtractTo == null && state.query.isNotBlank()) { vm.setQuery("") }
    // And one step further down: with the field open but the query empty, Back closes
    // the field instead of leaving the folder. (Query non-blank keeps the handler
    // above enabled and this one disabled — query clears first.)
    BackHandler(enabled = !selectionMode && pendingExtractTo == null && searchOpen && state.query.isBlank()) { searchOpen = false }

    Scaffold(
        modifier = Modifier.padding(bottom = bottomPadding),
        // Inset source of truth is the outer shell Scaffold in ToadNavHost; zeroing
        // these avoids a double status-bar pad (the v1.7.3 top "dead band").
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) { data -> Snackbar(data) } },
        topBar = {
            if (pendingExtractTo != null) {
                TopAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    title = { Text("Choose destination", maxLines = 1) },
                    navigationIcon = {
                        IconButton(onClick = { pendingExtractTo = null }) {
                            Icon(Icons.Outlined.Close, "Cancel destination selection")
                        }
                    },
                    actions = {
                        TextButton(
                            enabled = state.dirWritable,
                            onClick = {
                                val archive = pendingExtractTo ?: return@TextButton
                                val destination = state.dir ?: return@TextButton
                                pendingExtractTo = null
                                vm.extractZipInto(archive, destination)
                            },
                        ) { Text("Choose this folder") }
                    },
                )
            } else if (selectionMode) {
                TopAppBar(
            windowInsets = WindowInsets(0, 0, 0, 0),
                    title = {
                        // Selection size from the listing's cached FileItems —
                        // folders stay uncounted (a real total would need a tree
                        // walk the title bar must never trigger).
                        val selectedBytes = remember(state.selection, state.items) {
                            val chosen = state.items.filter { state.selection.contains(it.file) }
                            if (chosen.size != state.selection.size || chosen.any { it.isDir }) null
                            else chosen.sumOf { it.size }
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
                            // Real share: system share sheet via ACTION_SEND/_MULTIPLE.
                            // Folders can't be shared by Android — only the files in the selection.
                            val shareable = state.selection.filter { it.isFile }.toList()
                            if (shareable.isEmpty()) {
                                vm.requestToast("Folders can't be shared — pick files")
                            } else if (!Intents.shareFiles(context, shareable)) {
                                vm.requestToast("Could not share these files")
                            }
                            vm.clearSelection()
                        }) { Icon(Icons.Outlined.Share, "Share") }
                        IconButton(onClick = { vm.requestDelete(state.selection.toList()) }) {
                            Icon(Icons.Outlined.Delete, "Move to trash")
                        }
                        IconButton(onClick = { moreMenuOpen = true }) { Icon(Icons.Outlined.MoreVert, "More") }
                        DropdownMenu(expanded = moreMenuOpen, onDismissRequest = { moreMenuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Copy to…") },
                                onClick = {
                                    moreMenuOpen = false
                                    vm.copyToClipboard(Clipboard.Mode.COPY, state.selection.toList())
                                },
                                leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                            )
                            DropdownMenuItem(
                                text = { Text("Move to…") },
                                onClick = {
                                    moreMenuOpen = false
                                    vm.copyToClipboard(Clipboard.Mode.MOVE, state.selection.toList())
                                },
                                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.DriveFileMove, null) },
                            )
                            DropdownMenuItem(
                                text = { Text("Compress ${state.selection.size} ${Format.itemWord(state.selection.size)}…") },
                                onClick = {
                                    moreMenuOpen = false
                                    vm.requestZip(state.selection.toList())
                                },
                                leadingIcon = { Icon(Icons.Outlined.Archive, null) },
                            )
                            val single = state.selection.singleOrNull()
                            if (single != null && single.isFile && ArchiveOps.canExtract(single.name)) {
                                DropdownMenuItem(
                                    text = { Text("Extract here") },
                                    onClick = {
                                        moreMenuOpen = false
                                        vm.extractZip(single)
                                    },
                                    leadingIcon = { Icon(Icons.Outlined.FolderZip, null) },
                                )
                                DropdownMenuItem(
                                    text = { Text("Extract to…") },
                                    onClick = {
                                        moreMenuOpen = false
                                        vm.clearSelection()
                                        searchOpen = false
                                        if (state.query.isNotBlank()) vm.setQuery("")
                                        pendingExtractTo = single
                                    },
                                    leadingIcon = { Icon(Icons.Outlined.FolderOpen, null) },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Properties") },
                                onClick = {
                                    moreMenuOpen = false
                                    state.selection.firstOrNull()?.let { vm.requestProperties(it) }
                                },
                                leadingIcon = { Icon(Icons.Outlined.Info, null) },
                            )
                            val first = state.selection.firstOrNull()
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (first != null && first.path in state.favoritePaths)
                                            "Remove favorite" else "Add favorite"
                                    )
                                },
                                onClick = {
                                    moreMenuOpen = false
                                    first?.let { vm.toggleFavorite(it.path) }
                                },
                                leadingIcon = {
                                    Icon(
                                        if (first != null && first.path in state.favoritePaths)
                                            Icons.Outlined.Star else Icons.Outlined.StarBorder,
                                        null,
                                    )
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Rename") },
                                onClick = {
                                    moreMenuOpen = false
                                    if (state.selection.size == 1) {
                                        state.selection.firstOrNull()?.let { vm.requestRename(it) }
                                    } else {
                                        vm.requestToast("Select exactly one item to rename")
                                    }
                                },
                                leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, null) },
                            )
                        }
                    },
                )
            } else {
                TopAppBar(
            windowInsets = WindowInsets(0, 0, 0, 0),
                    title = { Text(state.dir?.name ?: "Browse", maxLines = 1) },
                    navigationIcon = {
                        IconButton(onClick = onNavigateUp) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back")
                        }
                    },
                    actions = {
                        IconButton(onClick = { vm.toggleLayout() }) {
                            Icon(
                                if (state.settings.browseLayout == BrowseLayout.GRID)
                                    Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.GridView,
                                "Toggle list / grid view",
                            )
                        }
                        IconButton(onClick = { sortMenuOpen = true }) { Icon(Icons.AutoMirrored.Outlined.Sort, "Sort") }
                        SortMenu(
                            expanded = sortMenuOpen,
                            current = state.settings.sortMode,
                            currentOrder = state.settings.sortOrder,
                            onSelect = { vm.setSort(it); sortMenuOpen = false },
                            onSelectOrder = { vm.setSortOrder(it); sortMenuOpen = false },
                            onDismiss = { sortMenuOpen = false },
                        )
                        IconButton(onClick = { filterMenuOpen = true }) {
                            Icon(Icons.Outlined.FilterList, "Filter")
                        }
                        FilterMenu(
                            expanded = filterMenuOpen,
                            current = state.filterMode,
                            onSelect = { vm.setFilter(it); filterMenuOpen = false },
                            onDismiss = { filterMenuOpen = false },
                        )
                        IconButton(onClick = { browseMenuOpen = true }) {
                            Icon(Icons.Outlined.MoreVert, "More")
                        }
                        DropdownMenu(
                            expanded = browseMenuOpen,
                            onDismissRequest = { browseMenuOpen = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Search") },
                                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                                onClick = {
                                    browseMenuOpen = false
                                    searchOpen = !searchOpen
                                    // Hiding the field also drops an active query — a
                                    // stale filter must not outlive the visible field.
                                    if (!searchOpen && state.query.isNotBlank()) vm.setQuery("")
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (state.settings.showHidden) "Hide hidden files"
                                        else "Show hidden files"
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        if (state.settings.showHidden) Icons.Outlined.Visibility
                                        else Icons.Outlined.VisibilityOff,
                                        null,
                                    )
                                },
                                onClick = {
                                    browseMenuOpen = false
                                    vm.toggleHiddenFiles()
                                },
                            )
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            // The armed-transfer bar docks across this same bottom edge, and Scaffold
            // draws the FAB on top of content — while a move/copy is armed the bar's
            // Paste/Cancel buttons and item count must stay visible and reachable, so
            // the FAB steps aside (owner report: it overlaid the transfer actions).
            if (!selectionMode && state.clipboard == null) {
                // v1.11: the toad hops in — entrance follows the user's motion style.
                HopIn {
                    FloatingActionButton(onClick = { vm.requestNewFolder() }) {
                        Icon(Icons.Outlined.CreateNewFolder, "New folder")
                    }
                }
            }
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
                // Pull-to-refresh (v1.7.3): drag down anywhere on the listing (or the
                // empty state) to re-list the current folder. A refresh is a plain
                // folder reload — like every other load() it clears an active search.
                PullToRefreshBox(
                    isRefreshing = state.loading,
                    onRefresh = { vm.refresh() },
                    modifier = Modifier.fillMaxSize(),
                ) {
                val visible = state.items.filter { state.filterMode.matches(it.name) }
                Column(Modifier.fillMaxSize()) {
                    if (!selectionMode) {
                        if (searchOpen) {
                            OutlinedTextField(
                                value = state.query,
                                onValueChange = { vm.setQuery(it) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                                    .focusRequester(searchFocus),
                                placeholder = { Text("Search in this folder tree") },
                                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                                trailingIcon = {
                                    if (state.searching) {
                                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                    } else if (state.query.isNotEmpty()) {
                                        IconButton(onClick = { vm.setQuery("") }) {
                                            Icon(Icons.Outlined.Close, "Clear")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = MaterialTheme.shapes.extraLarge,
                            )
                        }
                        Breadcrumbs(state.breadcrumbs) { vm.openDir(it) }
                        if (pendingExtractTo != null) {
                            Text(
                                "Navigate to the folder where you want the archive extracted, then tap “Choose this folder”.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 8.dp),
                            )
                        }
                    Text(
                        buildString {
                            append(visible.size)
                            append(if (visible.size == 1) " item" else " items")
                            if (state.filterMode != FilterMode.ALL) append(" · ${state.filterMode.label.lowercase()}")
                            if (state.query.isNotBlank()) append(" · search results")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 2.dp),
                    )
                    // The trash lives behind Home's trash button and Settings —
                    // the listing itself stays clean.
                    if (state.searchCapped) {
                        Text(
                            "Reached the ${state.settings.searchResultLimit}-result limit. " +
                                "Narrow the query, or raise the limit in Settings → Browsing.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 2.dp),
                        )
                    }
                }

                val openItem: (FileItem) -> Unit = { item ->
                    when {
                        pendingExtractTo != null && item.isDir -> vm.openDir(item.file)
                        pendingExtractTo != null -> vm.requestToast("Choose a folder as the extraction destination")
                        selectionMode -> vm.toggleSelection(item)
                        item.isDir -> vm.openDir(item.file)
                        item.name.lowercase().endsWith(".apk") -> pendingInstallApk = item.file
                        ArchiveOps.canExtract(item.name) -> when (vm.archiveTapAction(item.name)) {
                            // MENU: the v1.7.1 extract-or-open dialog (default).
                            ArchiveTapAction.SHOW_MENU -> pendingArchiveTap = ArchiveTap(item.file, null)
                            // EXTRACT: the same pipeline as the dialog / "Extract here"
                            // menu entry, including its target-exists handling.
                            ArchiveTapAction.EXTRACT -> vm.extractZip(item.file)
                            // OPEN_WITH: pre-v1.7.1 behavior — straight ACTION_VIEW.
                            ArchiveTapAction.OPEN_WITH -> if (!Intents.openFile(context, item.file)) {
                                vm.requestToast("No app can open this file")
                            }
                        }
                        else -> if (!Intents.openFile(context, item.file)) {
                            vm.requestToast("No app can open this file")
                        }
                    }
                }
                val longPressItem: (FileItem) -> Unit = { item ->
                    // Press-and-hold starts multi-select (Google Files style); while
                    // already selecting it keeps toggling rows. The per-item action
                    // sheet stays one tap away on the row's ⋮ button.
                    vm.toggleSelection(item)
                }

                when {
                    state.loading -> Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) { CircularProgressIndicator() }

                    visible.isEmpty() -> EmptyState(
                        when {
                            state.error != null -> state.error!!
                            state.query.isNotBlank() -> "No matches for \"${state.query}\""
                            else -> "Empty folder"
                        },
                        art = if (state.query.isNotBlank() && state.error == null) {
                            { NoResultsArt() }
                        } else null,
                    )

                    else -> if (state.settings.browseLayout == BrowseLayout.GRID) {
                        LazyVerticalGrid(
                            columns = if (state.settings.gridColumns > 0) GridCells.Fixed(state.settings.gridColumns) else GridCells.Adaptive(112.dp),
                            modifier = Modifier.fillMaxSize(),
                            state = gridState,
                            contentPadding = PaddingValues(horizontal = 12.dp),
                        ) {
                            gridItems(visible, key = { it.file.path }) { item ->
                                FileGridCell(
                                    item = item,
                                    selected = item.file in state.selection,
                                    isFavorite = item.file.path in state.favoritePaths,
                                    highlight = blinkOn && item.file.name == activeReveal,
                                    onClick = { openItem(item) },
                                    onLongClick = { longPressItem(item) },
                                )
                            }
                            item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(80.dp)) }
                        }
                    } else {
                        LazyColumn(Modifier.fillMaxSize(), state = listState) {
                            itemsIndexed(visible, key = { _, it -> it.file.path }) { _, item ->
                                FileRow(
                                    item = item,
                                    selected = item.file in state.selection,
                                    isFavorite = item.file.path in state.favoritePaths,
                                    highlight = blinkOn && item.file.name == activeReveal,
                                    subtitle = if (item.isDir) null else
                                        "${Format.size(item.size)} · ${Format.dateTime(item.lastModified)}",
                                    onClick = { openItem(item) },
                                    onLongClick = { longPressItem(item) },
                                    onMore = { pendingActionSheet = item },
                                )
                            }
                            item { Spacer(Modifier.height(80.dp)) }
                        }
                    }
                }
            }

            // v1.11: the armed bar slides up with the motion style's overshoot
            // (Springy toad) and slides back out on cancel/paste. The last non-null
            // clipboard is remembered so the exit animation still has content to draw.
            val lastClip = remember { mutableStateOf<com.toadfiles.app.data.Clipboard.Clip?>(null) }
            state.clipboard?.let { lastClip.value = it }
            AnimatedVisibility(
                visible = !selectionMode && state.clipboard != null,
                enter = motion.barEnter,
                exit = motion.barExit,
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                lastClip.value?.let { clip ->
                    TransferBar(
                        mode = clip.mode,
                        count = clip.files.size,
                        blockedReason = vm.transferBlockedReason(),
                        onPaste = { vm.pasteFromClipboard() },
                        onCancel = { vm.clearClipboard() },
                        modifier = Modifier.padding(bottom = 24.dp),
                    )
                }
            }
                }
        }
    }

    // ---- dialogs ----
    if (state.pendingNewFolder) {
        NameInputDialog(
            title = "New folder",
            initialValue = "",
            confirmLabel = "Create",
            onConfirm = { vm.createFolder(it) },
            onDismiss = { vm.dismissNewFolder() },
        )
    }
    state.pendingRename?.let { file ->
        NameInputDialog(
            title = "Rename",
            initialValue = file.name,
            confirmLabel = "Rename",
            onConfirm = { vm.rename(file, it) },
            onDismiss = { vm.dismissRename() },
        )
    }
    // Compress dialog (v1.8.0, ZArchiver-style): format and compression level dropdowns,
    // 7z-only data encryption with a password pair, split-into-volumes (with Custom…),
    // delete-sources and separate-archive checkboxes, target name and destination
    // (archive-folder setting or current folder) — archives are never created under a
    // silent auto name.
    state.pendingZipFiles?.let { files ->
        CompressDialog(
            count = files.size,
            name = state.pendingZipName,
            destination = state.pendingZipDestination,
            format = state.pendingZipFormat,
            level = state.pendingZipLevel,
            encrypted = state.pendingZipEncrypted,
            password = state.pendingZipPassword,
            passwordConfirm = state.pendingZipPasswordConfirm,
            volumeBytes = state.pendingZipVolumeBytes,
            volumeCustom = state.pendingZipVolumeCustom,
            volumeCustomText = state.pendingZipVolumeCustomText,
            deleteSources = state.pendingZipDeleteSources,
            separate = state.pendingZipSeparate,
            onNameChange = { vm.setZipName(it) },
            onFormatChange = { vm.setZipFormat(it) },
            onLevelChange = { vm.setZipLevel(it) },
            onEncryptedChange = { vm.setZipEncrypted(it) },
            onPasswordChange = { vm.setZipPassword(it) },
            onPasswordConfirmChange = { vm.setZipPasswordConfirm(it) },
            onVolumeChange = { vm.setZipVolume(it) },
            onVolumeCustomTextChange = { vm.setZipVolumeCustomText(it) },
            onDeleteSourcesChange = { vm.setZipDeleteSources(it) },
            onSeparateChange = { vm.setZipSeparate(it) },
            onConfirm = { vm.confirmZip(state.pendingZipName) },
            onDismiss = { vm.dismissZipDialog() },
        )
    }
    // Target archive already exists and overwriteConfirm is on: ask before replacing
    // (Cancel returns to the compress dialog so the user can pick another name).
    state.pendingZipOverwrite?.let { target ->
        ConfirmDialog(
            title = "Overwrite \"${target.name}\"?",
            message = "An archive with this name already exists in " +
                "${target.parent ?: "the destination"}. Compressing again will replace it.",
            confirmLabel = "Overwrite",
            destructive = true,
            onConfirm = { vm.confirmZipOverwrite() },
            onDismiss = { vm.dismissZipOverwrite() },
        )
    }
    // Tapping an archive (.zip/.7z) asks what to do (v1.7.1; never a silent
    // ACTION_VIEW). v1.11 flaw fix: three choices instead of two — Extract here
    // (or "Extract to <Download>" for handed-over stream copies that only exist
    // in the cache), Extract to… (pick any folder by navigating) and Open.
    pendingArchiveTap?.let { tap ->
        val hereDest = tap.hereDest
        AlertDialog(
            onDismissRequest = { pendingArchiveTap = null },
            title = { FileNameText(tap.archive.name) },
            text = {
                Text(
                    if (hereDest != null) {
                        "This archive was handed to toadFILES as a stream and only exists " +
                            "in the app cache. Extract it into a folder of your choice, " +
                            "or open it with an app."
                    } else {
                        "Extract this archive into a new folder next to it, pick a " +
                            "destination yourself, or open it with an app."
                    }
                )
            },
            confirmButton = {
                // FlowRow: three actions wrap to a second line on narrow screens
                // instead of silently clipping the primary one.
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(onClick = {
                        pendingArchiveTap = null
                        if (!Intents.openFile(context, tap.archive)) vm.requestToast("No app can open this file")
                    }) { Text("Open") }
                    TextButton(onClick = {
                        val archive = tap.archive
                        pendingArchiveTap = null
                        // Same destination-picker flow the action sheet's "Extract to…"
                        // arms: navigate anywhere, then "Choose this folder".
                        vm.clearSelection()
                        searchOpen = false
                        if (state.query.isNotBlank()) vm.setQuery("")
                        pendingExtractTo = archive
                    }) { Text("Extract to…") }
                    TextButton(onClick = {
                        pendingArchiveTap = null
                        if (hereDest != null) vm.extractZipInto(tap.archive, hereDest)
                        else vm.extractZip(tap.archive)
                    }) { Text(if (hereDest != null) "Extract to ${hereDest.name}" else "Extract here") }
                }
            },
            dismissButton = { TextButton(onClick = { pendingArchiveTap = null }) { Text("Cancel") } },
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
    pendingInstallApk?.let { apk ->
        ApkInstallDialog(
            apkName = apk.name,
            launch = { Intents.installApk(context, apk) },
            onDismiss = { pendingInstallApk = null },
            toast = vm::requestToast,
        )
    }
    state.pendingDelete?.let { files ->
        ConfirmDialog(
            title = "Move ${files.size} ${Format.itemWord(files.size)} to trash?",
            message = "Items are moved to the toadFILES trash and kept for 30 days. " +
                "You can undo right away or restore them from the Trash page.",
            confirmLabel = "Move to trash",
            destructive = true,
            onConfirm = { vm.confirmDelete() },
            onDismiss = { vm.dismissDelete() },
        )
    }
    state.pendingConflict?.let { pc ->
        ConflictDialog(
            conflicts = pc.conflicts,
            targetName = pc.targetDir.name,
            onDecide = { vm.resolveConflict(it) },
            onDismiss = { vm.dismissConflict() },
        )
    }
    state.progress?.let { (title, p) ->
        ProgressOverlay(
            text = title,
            done = p.done,
            total = p.total,
            currentItem = p.currentItem,
            bytesDone = p.bytesDone,
            bytesTotal = p.bytesTotal,
            onCancel = {
                // v1.7.3 abortConfirm: ask before killing a running archive operation
                // unless the user turned the confirmation off in Settings.
                if (state.settings.abortConfirm) {
                    pendingAbortConfirm = true
                } else {
                    vm.cancelOp()
                }
            },
        )
    }
    if (pendingAbortConfirm) {
        ConfirmDialog(
            title = "Abort operation?",
            message = "The operation will stop. Already completed items are kept.",
            confirmLabel = "Abort",
            destructive = true,
            onConfirm = { pendingAbortConfirm = false; vm.cancelOp() },
            onDismiss = { pendingAbortConfirm = false },
        )
    }
    state.result?.let { r ->
        ResultDialog(
            summary = "${state.resultTitle}: ${r.summary}",
            failures = r.failures,
            onDismiss = { vm.dismissResult() },
            resultTitle = state.resultTitle,
        )
    }
    state.pendingProperties?.let { file ->
        PropertiesSheet(
            file = file,
            detail = state.propertiesDetail,
            onDismiss = { vm.dismissProperties() },
        )
    }

    // Per-file action sheet (the row's ⋮ button). Each action reuses an existing vm
    // hook so the sheet is purely UI glue, not a new behavior path.
    pendingActionSheet?.let { item ->
        // "Open" mirrors the row-tap behaviour: directory navigates, apk shows the install
        // confirm dialog, anything else is handed to ACTION_VIEW. Inlined here because the
        // row's `openItem` lives in the Scaffold content scope, not the dialog scope.
        val openNow: () -> Unit = {
            when {
                item.isDir -> vm.openDir(item.file)
                item.name.lowercase().endsWith(".apk") -> pendingInstallApk = item.file
                else -> if (!Intents.openFile(context, item.file)) {
                    vm.requestToast("No app can open this file")
                }
            }
        }
        FileActionSheet(
            item = item,
            isFavorite = item.file.path in state.favoritePaths,
            onOpen = {
                pendingActionSheet = null
                openNow()
            },
            onShare = {
                pendingActionSheet = null
                if (!item.isDir) {
                    if (!Intents.shareFiles(context, listOf(item.file))) {
                        vm.requestToast("Could not share this file")
                    }
                } else {
                    vm.requestToast("Folders can't be shared — pick files")
                }
            },
            onRename = {
                pendingActionSheet = null
                vm.requestRename(item.file)
            },
            onCopy = {
                pendingActionSheet = null
                vm.copyToClipboard(Clipboard.Mode.COPY, listOf(item.file))
            },
            onMove = {
                pendingActionSheet = null
                vm.copyToClipboard(Clipboard.Mode.MOVE, listOf(item.file))
            },
            onDelete = {
                pendingActionSheet = null
                vm.requestDelete(listOf(item.file))
            },
            onDetails = {
                pendingActionSheet = null
                vm.requestProperties(item.file)
            },
            onZip = {
                pendingActionSheet = null
                vm.requestZip(listOf(item.file))
            },
            onExtract = if (ArchiveOps.canExtract(item.name)) {
                {
                    pendingActionSheet = null
                    vm.extractZip(item.file)
                }
            } else null,
            onExtractTo = if (ArchiveOps.canExtract(item.name)) {
                {
                    pendingActionSheet = null
                    vm.clearSelection()
                    searchOpen = false
                    if (state.query.isNotBlank()) vm.setQuery("")
                    pendingExtractTo = item.file
                }
            } else null,
            onToggleFavorite = {
                pendingActionSheet = null
                vm.toggleFavorite(item.file.path)
            },
            onCopyPath = {
                pendingActionSheet = null
                if (!Intents.copyPathToClipboard(context, item.file)) {
                    vm.requestToast("Could not copy the path")
                } else {
                    vm.requestToast("Path copied to clipboard")
                }
            },
            onOpenWith = {
                pendingActionSheet = null
                if (!Intents.openWith(context, item.file)) {
                    vm.requestToast("No app can open this file")
                }
            },
            pinnedToHome = item.file.path in state.quickPins,
            onTogglePin = if (item.isDir) {
                {
                    pendingActionSheet = null
                    vm.toggleQuickPin(item.file.path)
                }
            } else null,
            onDismiss = { pendingActionSheet = null },
        )
    }
}

/**
 * An archive awaiting the extract-or-open dialog.
 *
 * @param archive the .zip/.7z itself.
 * @param hereDest what "here" means for [BrowseViewModel.extractZipInto]: null for a
 *        normal tap (extract next to the archive); the user-visible destination
 *        (Download) for "Open with → toadFILES" handoffs whose stream copy only
 *        exists in the app cache — extracting "next to" a cache file would land
 *        the files somewhere nobody can see.
 */
private data class ArchiveTap(val archive: File, val hereDest: File?)

@Composable
private fun Breadcrumbs(path: List<File>, onOpen: (File) -> Unit) {
    // Always reveal the current folder: deep paths start scrolled to the end.
    val listState = rememberLazyListState()
    LaunchedEffect(path.size, path.lastOrNull()?.path) {
        if (path.isNotEmpty()) listState.animateScrollToItem(path.lastIndex)
    }
    LazyRow(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
    ) {
        items(path) { seg ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onOpen(seg) }) {
                    Text(
                        seg.name.ifEmpty { "/" },
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )
                }
                Text("›", color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}

/**
 * v1.7.3 compress dialog: format (ZIP / 7z), compression level ([CompressLevel] labels),
 * target name (the required extension is appended by the ViewModel per format) and the
 * destination folder (archive-folder setting or the current folder), shown under the
 * name field. All state lives in the ViewModel; the dialog is pure UI.
 */

@Composable
private fun FilterMenu(
    expanded: Boolean,
    current: FilterMode,
    onSelect: (FilterMode) -> Unit,
    onDismiss: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        FilterMode.entries.forEach { m ->
            DropdownMenuItem(
                text = { Text(m.label) },
                trailingIcon = {
                    if (m == current) {
                        Icon(Icons.Outlined.Check, contentDescription = "Selected")
                    }
                },
                onClick = { onSelect(m) },
            )
        }
    }
}
