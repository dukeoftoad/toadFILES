package com.toadfiles.app.ui.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.toadfiles.app.AppContainer
import com.toadfiles.app.data.MediaQuerySource
import com.toadfiles.app.data.MediaRepository
import com.toadfiles.app.data.toFileItem
import com.toadfiles.app.domain.ArchiveFormat
import com.toadfiles.app.domain.ArchiveOps
import com.toadfiles.app.domain.CompressLevel
import com.toadfiles.app.domain.BrowseLayout
import com.toadfiles.app.domain.CategorySummary
import com.toadfiles.app.domain.ConflictStrategy
import com.toadfiles.app.domain.FileCategory
import com.toadfiles.app.domain.FileOps
import com.toadfiles.app.domain.Format
import com.toadfiles.app.domain.MediaTrashOps
import com.toadfiles.app.domain.OpProgress
import com.toadfiles.app.domain.OpResult
import com.toadfiles.app.domain.PathSafety
import com.toadfiles.app.domain.PropertiesBuilder
import com.toadfiles.app.domain.SortMode
import com.toadfiles.app.domain.SortOrder
import com.toadfiles.app.domain.Sorting
import com.toadfiles.app.domain.Trash
import com.toadfiles.app.domain.undoDeleteBatch
import com.toadfiles.app.ui.components.OpRunner
import com.toadfiles.app.ui.components.PendingPasswordRetry
import com.toadfiles.app.ui.components.PropertiesDetail
import com.toadfiles.app.domain.VolumeChoice
import com.toadfiles.app.ui.components.computeFilePropertiesDetail
import com.toadfiles.app.domain.customVolumeTextToBytes
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext

/** "Extract to…" collision waiting for the user's strategy in the shared ConflictDialog. */
data class PendingExtractConflict(val archive: File, val target: File)

data class CategoriesUiState(
    val summaries: List<CategorySummary> = emptyList(),
    val loading: Boolean = false,
    val selected: FileCategory? = null,
    val entries: List<MediaRepository.MediaEntry> = emptyList(),
    val entriesLoading: Boolean = false,
    /** Multi-select inside the drill-in list, keyed by content-uri string. */
    val selection: Set<String> = emptySet(),
    /** Drill-in sort (session-local). DATE/DESC is MediaStore's own newest-first order. */
    val sortMode: SortMode = SortMode.DATE,
    val sortOrder: SortOrder = SortOrder.DESC,
    /** Drill-in layout, Browse-style. Visual categories default to GRID, others to LIST. */
    val layout: BrowseLayout = BrowseLayout.LIST,
    val pendingDelete: List<MediaRepository.MediaEntry>? = null,
    val pendingRename: MediaRepository.MediaEntry? = null,
    /** Batch waiting for the user to type an archive name in the Zip dialog. */
    val pendingZipFiles: List<File>? = null,
    val pendingZipName: String = "",
    /** Chosen archive format in the compress dialog (Browse parity, v1.7.5). */
    val pendingZipFormat: ArchiveFormat = ArchiveFormat.ZIP,
    /** Chosen compression level in the compress dialog (Browse parity, v1.7.5). */
    val pendingZipLevel: CompressLevel = CompressLevel.NORMAL,
    /** Destination shown in the compress dialog (archive-folder setting or the
     *  source's own folder) — resolved asynchronously at request time. */
    val pendingZipDestination: File? = null,
    /** "Extract to…" collision waiting for a strategy. */
    val pendingExtractConflict: PendingExtractConflict? = null,
    /** 7z data encryption (AES-256) — 7z only; ZIP creation cannot be encrypted. */
    val pendingZipEncrypted: Boolean = false,
    /** Typed password pair for the encrypted-7z flow; blanked whenever encryption turns off. */
    val pendingZipPassword: String = "",
    val pendingZipPasswordConfirm: String = "",
    /** Split-into-volumes size in bytes; null = no split (see [setZipVolume]). */
    val pendingZipVolumeBytes: Long? = null,
    /** True while the Custom… volume option is selected; [pendingZipVolumeCustomText] then holds the megabytes. */
    val pendingZipVolumeCustom: Boolean = false,
    val pendingZipVolumeCustomText: String = "",
    /** Per-run override of delete-after-compress (initialized from the persisted setting). */
    val pendingZipDeleteSources: Boolean = false,
    /** One archive per source instead of a single batch archive; offered for count > 1. */
    val pendingZipSeparate: Boolean = false,
    /** Zip target that exists and is waiting for an overwrite confirm (Browse parity).
     *  Without this, compressing to an existing name silently renamed to "name (1).zip"
     *  even with the overwrite-confirm setting on. */
    val pendingZipOverwrite: File? = null,
    /** The planned output targets captured for [pendingZipOverwrite]; confirm re-runs
     *  the compress with them. Passwords are never captured here — they are resolved
     *  from the (still-alive) dialog state at confirm time. */
    val pendingZipPlannedTargets: List<File>? = null,
    /** Encrypted archive whose extraction is waiting for a password (drives PasswordPromptDialog). */
    val pendingPasswordFor: File? = null,
    /** Retry context for [pendingPasswordFor]: same target dir / replace semantics as the original call. */
    val pendingPasswordRetry: PendingPasswordRetry? = null,
    /** Item whose read-only properties sheet is open; null when closed. */
    val pendingProperties: File? = null,
    /** Computed size/contents for the properties sheet; null while the walk is running. */
    val propertiesDetail: PropertiesDetail? = null,
    val toast: String? = null,
    /** Last delete batch (trash payload files), for the snackbar's Undo action.
     *  One-shot (D2): the screen consumes it the moment the snackbar shows it. */
    val lastTrashed: List<File>? = null,
    /** Bumped whenever a new undo offer is made; the snackbar effect keys on this id
     *  so consuming the offer (nulling [lastTrashed]) cannot cancel the showing snackbar. */
    val undoOfferSeq: Long = 0,
    // file ops (same op/progress/result model as Browse)
    val progress: Pair<String, OpProgress>? = null,
    val result: OpResult? = null,
    val resultTitle: String = "",
)

/**
 * Drives the Categories tab: a grid of media-library categories, each opening that
 * category's files. Everything comes from MediaStore on demand — the tab never walks
 * the filesystem itself, so it costs nothing until the user opens it.
 *
 * v1.7.3: the drill-in offers Browse-level per-file parity — the SAME shared rows,
 * grid cells, action sheet and properties sheet Browse renders — on top of the same
 * hardened pipelines (Trash, ArchiveOps, FileOps, Sorting). Clipboard copy/move and
 * favorites stay Browse-only: Categories has no paste target or favorites store.
 */
class CategoriesViewModel(
    private val container: AppContainer,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    /** Injectable for tests; production uses the container's MediaStore-backed repository. */
    private val media: MediaQuerySource = container.mediaRepo,
    /** Injectable for tests; production walks the real file system for contents counts. */
    private val propertiesBuilder: PropertiesBuilder = PropertiesBuilder(),
) : ViewModel() {

    private val _state = MutableStateFlow(CategoriesUiState())
    val state: StateFlow<CategoriesUiState> = _state

    /** Request ids + live jobs per query lane: the grid summaries and the drill-in entries.
     *  Atomic (audit A8): op completions bump [entriesSeq] from IO coroutines — two
     *  concurrent finishers could interleave non-atomic increments and both pass the
     *  staleness guard, letting a stale result overwrite a newer one. Browse fixed
     *  exactly this with AtomicLong and documents why. */
    private val summariesSeq = AtomicLong(0L)
    private val entriesSeq = AtomicLong(0L)
    private var summariesJob: Job? = null
    private var entriesJob: Job? = null

    /** Properties computation for the open sheet; cancelled on dismiss (see requestProperties). */
    private var propertiesJob: Job? = null

    /** Shared op plumbing (audit 7.3): launches extract/zip, owns cancel/dispose. */
    private val ops = OpRunner(viewModelScope, ioDispatcher)

    /** Monotonic id of the current undo offer; see [CategoriesUiState.undoOfferSeq]. */
    private var undoOfferId = 0L

    init {
        refresh()
    }

    fun refresh() {
        val token = summariesSeq.incrementAndGet()
        _state.update { it.copy(loading = true) }
        summariesJob?.cancel()
        summariesJob = viewModelScope.launch(ioDispatcher) {
            val summaries = runCatching { media.summaries() }.getOrDefault(emptyList())
            if (token != summariesSeq.get()) return@launch // superseded by a newer refresh
            _state.update { it.copy(summaries = summaries, loading = false) }
        }
        // Pull-to-refresh with a category open must also re-query the visible drill-in
        // list in place — the same shared entriesSeq/entriesJob race guard as open(),
        // but without clearing the rows or raising entriesLoading: the current entries
        // stay on screen until the fresh list lands. Ops re-list through here too
        // (audit A5): this leg keeps the user's layout choice and never blinks.
        val selected = _state.value.selected
        if (selected != null) {
            val entriesToken = entriesSeq.incrementAndGet()
            entriesJob?.cancel()
            entriesJob = viewModelScope.launch(ioDispatcher) {
                val entries = runCatching { media.list(selected, limit = QUERY_LIMIT) }.getOrDefault(emptyList())
                _state.update { s ->
                    // Rapid category switches can finish out of order — apply only when
                    // this is still the newest query for the category still on screen
                    // (a newer open() bumps entriesSeq and discards this result, and
                    // this leg's bump discards a still-in-flight open() query).
                    if (entriesToken != entriesSeq.get() || s.selected != selected) return@update s
                    s.copy(
                        entries = sortEntries(entries),
                        entriesLoading = false,
                        // Recent's selection prune: keep only uris that survived the refresh.
                        selection = s.selection.intersect(entries.map { it.uri.toString() }.toSet()),
                    )
                }
            }
        }
    }

    fun open(category: FileCategory) {
        // v2.5.0 most-used categories: every drill-in counts, wherever it starts —
        // the grid, the drawer's Category dropdown, or a Quick access tile. Fire-
        // and-forget: a failed recording must never block opening the category.
        viewModelScope.launch {
            runCatching { container.settingsRepo.recordCategoryUse(category.name) }
        }
        val token = entriesSeq.incrementAndGet()
        _state.update {
            it.copy(
                selected = category,
                entries = emptyList(),
                selection = emptySet(),
                entriesLoading = true,
                // Visual categories open as a thumbnail grid, like before; everything
                // else as rows. The user can flip it with the shared layout toggle.
                layout = if (category == FileCategory.IMAGES || category == FileCategory.VIDEOS) {
                    BrowseLayout.GRID
                } else BrowseLayout.LIST,
            )
        }
        entriesJob?.cancel()
        entriesJob = viewModelScope.launch(ioDispatcher) {
            val entries = runCatching { media.list(category, limit = QUERY_LIMIT) }.getOrDefault(emptyList())
            _state.update { s ->
                // Rapid category switches can finish out of order — apply only when this
                // is still the newest drill-in request for the category still on screen.
                if (token != entriesSeq.get() || s.selected != category) return@update s
                s.copy(entries = sortEntries(entries), entriesLoading = false)
            }
        }
    }

    /** Leaves the drill-in list and returns to the category grid. */
    fun close() {
        entriesJob?.cancel()
        _state.update { it.copy(selected = null, entries = emptyList(), selection = emptySet()) }
    }

    /**
     * Tab re-tap (v2.1.0): the drill-in closes onto the category grid; already on the
     * grid, it only clears the selection. Tab switching itself still restores the
     * drill-in — this is the explicit "take me back up" gesture.
     */
    fun resetToRoot() {
        if (_state.value.selected != null) close() else clearSelection()
    }

    // ---------- sort / layout (Browse parity, session-local) ----------

    fun setSort(mode: SortMode) = _state.update {
        it.copy(sortMode = mode, entries = sortEntries(it.entries, mode, it.sortOrder))
    }

    fun setSortOrder(order: SortOrder) = _state.update {
        it.copy(sortOrder = order, entries = sortEntries(it.entries, it.sortMode, order))
    }

    fun toggleLayout() = _state.update {
        it.copy(
            layout = if (it.layout == BrowseLayout.GRID) BrowseLayout.LIST else BrowseLayout.GRID,
        )
    }

    /** Client-side sort with the app's single [Sorting] engine (entries bridge to FileItem). */
    private fun sortEntries(
        entries: List<MediaRepository.MediaEntry>,
        mode: SortMode = _state.value.sortMode,
        order: SortOrder = _state.value.sortOrder,
    ): List<MediaRepository.MediaEntry> {
        val cmp = Sorting.comparator(mode, order)
        return entries
            .map { it.toFileItem() to it }
            .sortedWith { a, b -> cmp.compare(a.first, b.first) }
            .map { it.second }
    }

    // ---------- multi-select ----------

    fun toggleSelection(entry: MediaRepository.MediaEntry) {
        _state.update { s ->
            val next = s.selection.toMutableSet()
            if (!next.add(entry.uri.toString())) next.remove(entry.uri.toString())
            s.copy(selection = next)
        }
    }

    fun selectAll() = _state.update { s ->
        s.copy(selection = s.entries.map { it.uri.toString() }.toSet())
    }

    fun clearSelection() = _state.update { it.copy(selection = emptySet()) }

    fun selectedEntries(): List<MediaRepository.MediaEntry> =
        _state.value.entries.filter { it.uri.toString() in _state.value.selection }

    // ---------- delete to trash (+ undo) ----------

    fun requestDelete(entries: List<MediaRepository.MediaEntry>) {
        if (entries.isEmpty()) return
        _state.update { it.copy(pendingDelete = entries) }
    }

    fun dismissDelete() = _state.update { it.copy(pendingDelete = null) }

    /**
     * Moves the chosen media entries into the real toadFILES trash through the shared
     * [MediaTrashOps] pipeline, then drops the rows of exactly the entries that moved
     * so they disappear immediately instead of waiting for the next media scan.
     * Entries without a path, and entries whose cached path is stale (moved or renamed
     * outside the app), are skipped and reported — never trashed, never row-dropped
     * (the row's current DATA may point at a real file). Full success is reported by
     * the screen's Undo snackbar (like Browse) instead of a plain toast.
     */
    fun confirmDelete() {
        val entries = _state.value.pendingDelete ?: return
        _state.update { it.copy(pendingDelete = null, selection = emptySet()) }
        viewModelScope.launch(ioDispatcher) {
            val roots = container.fileRepo.roots().map { it.dir }
            val result = MediaTrashOps.deleteToTrash(entries, roots)
            media.deleteStale(result.movedEntries)
            _state.update {
                it.copy(
                    lastTrashed = result.movedFiles.takeIf { t -> t.isNotEmpty() },
                    undoOfferSeq = ++undoOfferId,
                    toast = MediaTrashOps.toastFor(result),
                )
            }
            // Audit A5: ops re-list through refresh() alone — its entries leg re-queries
            // the open category IN PLACE (keeps the user's layout choice, never blinks
            // the rows empty). open() here used to snap the layout back to the category
            // default and re-query the same lane twice.
            refresh()
        }
    }

    /**
     * Restores a delete batch (snackbar "Undo") from the captured payload list via the
     * shared undo engine (audit A22). Honest accounting (N5): items already gone from
     * the trash are reported as such, collision renames are counted (D4), and restored
     * files are re-scanned into the media index (D1) so they reappear here immediately.
     */
    fun undoDelete(trashed: List<File>) {
        if (trashed.isEmpty()) return
        viewModelScope.launch(ioDispatcher) {
            val outcome = undoDeleteBatch(trashed) { media.rescan(it) }
            _state.update { it.copy(toast = outcome.toastMessage()) }
            // Audit A5: re-list in place via refresh() — see confirmDelete.
            refresh()
        }
    }

    /**
     * One-shot undo offer (D2): consumed the moment the snackbar shows it, so a
     * navigation mid-window can never leave a stale offer that resurrects later.
     */
    fun consumeUndoOffer() = _state.update { it.copy(lastTrashed = null) }

    // ---------- rename (Browse parity) ----------

    fun requestRename(entry: MediaRepository.MediaEntry) =
        _state.update { it.copy(pendingRename = entry) }

    fun dismissRename() = _state.update { it.copy(pendingRename = null) }

    /**
     * Renames the entry's on-disk file with the shared [FileOps.rename] (collision-safe),
     * then drops the now-stale MediaStore row so the old name disappears immediately.
     * The renamed file joins the index on the next media scan, like any external change.
     */
    fun rename(entry: MediaRepository.MediaEntry, newName: String) {
        val path = entry.data
        if (path == null) {
            _state.update { it.copy(pendingRename = null, toast = "This file has no on-disk path to rename") }
            return
        }
        viewModelScope.launch(ioDispatcher) {
            val dest = FileOps.rename(File(path), newName)
            if (dest != null) media.deleteStale(listOf(entry))
            _state.update {
                it.copy(
                    pendingRename = null,
                    toast = if (dest == null) "Rename failed (name taken or invalid)"
                    else "Renamed to \"${dest.name}\"",
                )
            }
            // Audit A5: re-list in place via refresh() — see confirmDelete.
            refresh()
        }
    }

    // ---------- zip (Browse parity) ----------

    /**
     * Opens the compress dialog for a batch (UI flow). The delete-sources checkbox
     * starts as the persisted deleteAfterCompress setting (a per-run override from
     * there on); like the destination it is resolved asynchronously — DataStore reads
     * can't happen on the caller's thread — and only while the dialog is still open.
     */
    fun requestZip(files: List<File>) {
        if (files.isEmpty()) return
        _state.update {
            it.copy(
                pendingZipFiles = files,
                pendingZipName = suggestedZipName(files),
                pendingZipFormat = ArchiveFormat.ZIP,
                pendingZipLevel = CompressLevel.NORMAL,
                pendingZipEncrypted = false,
                pendingZipPassword = "",
                pendingZipPasswordConfirm = "",
                pendingZipVolumeBytes = null,
                pendingZipVolumeCustom = false,
                pendingZipVolumeCustomText = "",
                pendingZipDeleteSources = false, // resolved below from the persisted setting
                pendingZipSeparate = false,
            )
        }
        // Destination preview + delete-sources default: archive-folder setting when set,
        // else the source's own folder (resolved on IO — same semantics Browse shows).
        val fallbackDir = files.first().parentFile ?: return
        viewModelScope.launch {
            val s = container.settingsRepo.settings.first()
            val dest = archiveFolderOr(fallbackDir)
            _state.update {
                if (it.pendingZipFiles != null) {
                    it.copy(pendingZipDestination = dest, pendingZipDeleteSources = s.deleteAfterCompress)
                } else it
            }
        }
    }

    fun setZipName(name: String) = _state.update { it.copy(pendingZipName = name) }

    fun dismissZipDialog() = _state.update {
        it.copy(
            pendingZipFiles = null, pendingZipName = "",
            pendingZipFormat = ArchiveFormat.ZIP, pendingZipLevel = CompressLevel.NORMAL,
            pendingZipDestination = null,
            pendingZipEncrypted = false, pendingZipPassword = "", pendingZipPasswordConfirm = "",
            pendingZipVolumeBytes = null, pendingZipVolumeCustom = false, pendingZipVolumeCustomText = "",
            pendingZipDeleteSources = false, pendingZipSeparate = false,
            pendingZipOverwrite = null, pendingZipPlannedTargets = null,
        )
    }

    /** commons-compress cannot create encrypted zip: switching the format to ZIP also
     *  drops the encryption choice and both password fields. */
    fun setZipFormat(f: ArchiveFormat) = _state.update {
        if (f == ArchiveFormat.ZIP &&
            (it.pendingZipEncrypted || it.pendingZipPassword.isNotEmpty() || it.pendingZipPasswordConfirm.isNotEmpty())
        ) {
            it.copy(
                pendingZipFormat = f,
                pendingZipEncrypted = false,
                pendingZipPassword = "",
                pendingZipPasswordConfirm = "",
            )
        } else it.copy(pendingZipFormat = f)
    }

    fun setZipLevel(l: CompressLevel) = _state.update { it.copy(pendingZipLevel = l) }
    fun setZipEncrypted(on: Boolean) = _state.update { it.copy(pendingZipEncrypted = on) }
    fun setZipPassword(pw: String) = _state.update { it.copy(pendingZipPassword = pw) }
    fun setZipPasswordConfirm(pw: String) = _state.update { it.copy(pendingZipPasswordConfirm = pw) }

    /** Applies a "Split into volumes" pick: presets map straight to bytes, Custom…
     *  keeps the draft text field as the source of truth (see [resolveVolumeBytes]). */
    fun setZipVolume(choice: VolumeChoice) = _state.update {
        it.copy(
            pendingZipVolumeBytes = choice.bytes,
            pendingZipVolumeCustom = choice == VolumeChoice.CUSTOM,
            pendingZipVolumeCustomText = if (choice == VolumeChoice.CUSTOM) it.pendingZipVolumeCustomText else "",
        )
    }

    fun setZipVolumeCustomText(text: String) = _state.update { it.copy(pendingZipVolumeCustomText = text) }
    fun setZipDeleteSources(on: Boolean) = _state.update { it.copy(pendingZipDeleteSources = on) }
    fun setZipSeparate(on: Boolean) = _state.update { it.copy(pendingZipSeparate = on) }

    /** Effective volume size: the picked preset, or Custom… parsed from its megabytes
     *  text (blank/invalid/non-positive ⇒ no split). */
    fun resolveVolumeBytes(): Long? {
        val st = _state.value
        return if (st.pendingZipVolumeCustom) customVolumeTextToBytes(st.pendingZipVolumeCustomText)
        else st.pendingZipVolumeBytes
    }

    /** Suggested archive name: the single item's name, or "archive.zip" for batches. */
    fun suggestedZipName(files: List<File>): String = when (files.size) {
        1 -> {
            val n = files[0].name
            if (n.lowercase().endsWith(".zip")) n else files[0].nameWithoutExtension + ".zip"
        }
        else -> "archive.zip"
    }

    /** Zips [files] under the user-typed name — into the archive-folder setting's
     *  folder when one is set (v1.7.3 default destination, same as Browse's compress
     *  dialog), else the first file's folder (the chosen format's extension appended
     *  when missing, collisions deduped) — the same dialog flow as Browse. v1.8.0 adds
     *  the dialog's encryption (7z), volume size and delete-sources choice, plus the
     *  "separate archive for each item" mode. */
    fun confirmZip(name: String) {
        val st = _state.value
        val files = st.pendingZipFiles ?: return
        val format = st.pendingZipFormat
        val level = st.pendingZipLevel
        val fallbackDir = files.first().parentFile ?: return
        val clean = name.trim()
        if (clean.isEmpty() || clean.contains('/') || clean.contains('\\')) {
            _state.update { it.copy(toast = "Enter a valid archive name") }
            return
        }
        val encrypted = st.pendingZipEncrypted && format == ArchiveFormat.SEVEN_Z
        if (encrypted) {
            if (st.pendingZipPassword.isBlank()) {
                _state.update { it.copy(toast = "Enter a password") }
                return
            }
            if (st.pendingZipPassword != st.pendingZipPasswordConfirm) {
                _state.update { it.copy(toast = "Passwords do not match") }
                return
            }
        }
        // Resolve everything the run needs before the dialog state is cleared —
        // passwords are never left in state.
        val password: CharArray? = if (encrypted) st.pendingZipPassword.toCharArray() else null
        val volumeBytes = resolveVolumeBytes()
        val deleteSources = st.pendingZipDeleteSources
        val separate = st.pendingZipSeparate && files.size > 1
        viewModelScope.launch {
            val dir = archiveFolderOr(fallbackDir)
            val planned = if (separate) {
                // One archive per source, named after the source; same settings for each.
                files.map { src -> File(dir, "${src.nameWithoutExtension}.${format.extension}") }
            } else {
                // Extension follows the chosen format (ZIP → .zip, 7z → .7z).
                val base = if (clean.lowercase().endsWith("." + format.extension)) clean
                else "$clean.${format.extension}"
                listOf(File(dir, base))
            }
            // Overwrite confirm (Browse parity): with the setting on, an existing
            // target ASKS before being replaced. With it off, a collision renames
            // to "name (1).zip" as before.
            val hit = planned.firstOrNull { it.exists() }
            if (hit != null && container.settingsRepo.settings.first().overwriteConfirm) {
                _state.update { it.copy(pendingZipOverwrite = hit, pendingZipPlannedTargets = planned) }
                return@launch
            }
            val targets = planned.map { if (it.exists()) File(dir, PathSafety.uniqueName(dir, it.name)) else it }
            startZipRun(files, targets, format, level, password, volumeBytes, deleteSources)
        }
    }

    /** Overwrite confirmed: run the captured plan. The dialog state stayed alive, so
     *  password/level/format are still readable — but [startZipRun] received them
     *  already-resolved at capture time, so the plan is re-run with fresh values. */
    fun confirmZipOverwrite() {
        val st = _state.value
        val files = st.pendingZipFiles ?: return dismissZipOverwrite()
        val targets = st.pendingZipPlannedTargets ?: return dismissZipOverwrite()
        val format = st.pendingZipFormat
        val level = st.pendingZipLevel
        val encrypted = st.pendingZipEncrypted && format == ArchiveFormat.SEVEN_Z
        val password: CharArray? = if (encrypted) st.pendingZipPassword.toCharArray() else null
        val volumeBytes = resolveVolumeBytes()
        val deleteSources = st.pendingZipDeleteSources
        _state.update { it.copy(pendingZipOverwrite = null, pendingZipPlannedTargets = null) }
        startZipRun(files, targets, format, level, password, volumeBytes, deleteSources)
    }

    fun dismissZipOverwrite() = _state.update {
        it.copy(pendingZipOverwrite = null, pendingZipPlannedTargets = null)
    }

    /** Clears the dialog state and hands the resolved plan to the compress engine. */
    private fun startZipRun(
        files: List<File>,
        targets: List<File>,
        format: ArchiveFormat,
        level: CompressLevel,
        password: CharArray?,
        volumeBytes: Long?,
        deleteSources: Boolean,
    ) {
        _state.update {
            it.copy(
                pendingZipFiles = null, pendingZipName = "",
                pendingZipFormat = ArchiveFormat.ZIP, pendingZipLevel = CompressLevel.NORMAL,
                pendingZipDestination = null,
                pendingZipEncrypted = false, pendingZipPassword = "", pendingZipPasswordConfirm = "",
                pendingZipVolumeBytes = null, pendingZipVolumeCustom = false, pendingZipVolumeCustomText = "",
                pendingZipDeleteSources = false, pendingZipSeparate = false,
            )
        }
        zipAll(files, targets, format, level, password, volumeBytes, deleteSources)
    }

    /** Default archive destination (v1.7.3): the user's archive folder when set, else
     *  [fallback] (the source's own folder). Mirrors BrowseViewModel.archiveFolderOr. */
    private suspend fun archiveFolderOr(fallback: File): File {
        val folder = container.settingsRepo.settings.first().archiveFolder.trim()
        return if (folder.isNotEmpty()) File(folder) else fallback
    }

    /**
     * The one compress engine (v1.8.0 loop) — audit A22: the per-archive loop moved
     * into the shared [ArchiveOps.compressBatch] so Browse and Categories cannot drift
     * again. The overlay starts indeterminate (A4: real totals are per-archive file
     * counts, unknown without an IO walk) and the first tick fixes it.
     */
    private fun zipAll(
        files: List<File>,
        targets: List<File>,
        format: ArchiveFormat,
        level: CompressLevel,
        password: CharArray?,
        volumeBytes: Long?,
        deleteSources: Boolean,
    ) {
        val title = if (format == ArchiveFormat.SEVEN_Z) "Compressing" else "Zipping"
        _state.update { it.copy(progress = title to OpProgress(0, -1, "")) }
        ops.run(
            op = { onP ->
                ArchiveOps.compressBatch(
                    files = files,
                    targets = targets,
                    format = format,
                    level = level,
                    password = password,
                    volumeBytes = volumeBytes,
                    deleteSources = deleteSources,
                    onProgress = onP,
                    trashSources = { srcs -> trashSourcesAfterCompress(srcs) },
                )
            },
            onProgress = { p -> _state.update { it.copy(progress = title to p) } },
            onDone = { r ->
                _state.update { it.copy(progress = null, result = r, resultTitle = title) }
                // The new archives land outside the media index until the next scan; a
                // refresh keeps the grid honest either way (audit A5: re-list in place).
                refresh()
            },
        )
    }

    // ---------- zip extract (default + named destination + conflict) ----------

    /**
     * Extracts an archive row (.zip or .7z) — the same hardened ArchiveOps pipeline
     * (with progress + result) Browse runs, surfaced where the user found the file.
     * The default flow extracts into a sibling folder named after the archive and
     * refuses an existing destination; [targetName] ("Extract to…") extracts into a
     * folder with that name, asking via the shared conflict dialog when it exists.
     * Offered for extractable archives with an on-disk path; 7z is extract-only.
     */
    fun extractZip(file: File, targetName: String? = null) {
        if (targetName == null) {
            val dir = file.parentFile ?: run {
                requestToast("Could not extract this archive")
                return
            }
            val target = File(dir, file.nameWithoutExtension)
            if (target.exists()) {
                // Same collision flow as "Extract to…" — the user picks the strategy in
                // the shared dialog instead of a dead-end "rename it first" toast.
                _state.update { it.copy(pendingExtractConflict = PendingExtractConflict(file, target)) }
                return
            }
            startExtract(file, target)
        } else {
            // "Extract to…" defaults to the archive-folder setting when one is set,
            // else the archive's own folder — same as Browse's "Extract to…" (v1.7.3).
            val fallbackDir = file.parentFile ?: run {
                requestToast("Could not extract this archive")
                return
            }
            val clean = targetName.trim()
            if (clean.isEmpty() || clean.contains('/') || clean.contains('\\')) {
                requestToast("Enter a valid folder name")
                return
            }
            viewModelScope.launch {
                val dir = archiveFolderOr(fallbackDir)
                val target = File(dir, clean)
                if (target.exists()) {
                    // Same collision flow as Browse's "Extract to…": the user picks the strategy.
                    _state.update { it.copy(pendingExtractConflict = PendingExtractConflict(file, target)) }
                } else {
                    startExtract(file, target)
                }
            }
        }
    }

    /**
     * Resolves an "Extract to…" collision with the shared ConflictDialog semantics:
     * Keep both extracts into a uniquely named sibling, Replace overwrites colliding
     * entries, Skip merges into the existing folder without overwriting.
     */
    fun resolveExtractConflict(strategy: ConflictStrategy) {
        val pc = _state.value.pendingExtractConflict ?: return
        _state.update { it.copy(pendingExtractConflict = null) }
        val parent = pc.target.parentFile ?: return
        val target = if (strategy == ConflictStrategy.RENAME) {
            File(parent, PathSafety.uniqueName(parent, pc.target.name))
        } else pc.target
        startExtract(pc.archive, target, overwrite = strategy == ConflictStrategy.REPLACE)
    }

    fun dismissExtractConflict() = _state.update { it.copy(pendingExtractConflict = null) }

    private fun startExtract(file: File, target: File, overwrite: Boolean = false, password: CharArray? = null) {
        val progressTitle = "Extracting ${file.name}"
        // Audit A2: the header parse is disk I/O — the overlay starts indeterminate;
        // the op coroutine publishes the determinate total once the directory is read.
        _state.update { it.copy(progress = progressTitle to OpProgress(0, -1, "")) }
        ops.run(
            op = { onP ->
                onP(OpProgress(0, ArchiveOps.entryCount(file) ?: -1, ""))
                ArchiveOps.extract(file, target, overwrite, password = password, onProgress = onP)
            },
            onProgress = { p -> _state.update { it.copy(progress = progressTitle to p) } },
            onDone = { r ->
                if (r.passwordRequired) {
                    // Encrypted archive: ask for the password, don't report a failure.
                    // Nothing was extracted, so no refresh is needed either.
                    _state.update {
                        it.copy(
                            progress = null, result = null,
                            pendingPasswordFor = file,
                            pendingPasswordRetry = PendingPasswordRetry(file, target, overwrite),
                        )
                    }
                    return@run
                }
                _state.update { it.copy(progress = null, result = r, resultTitle = "Extracting") }
                if (r.fullySucceeded) trashArchiveAfterExtract(file)
                // Re-list the open category + summaries (audit A5: in place via
                // refresh()) so any newly scanned files show up where the user is looking.
                refresh()
            },
        )
    }

    /** Retry hook for [PasswordPromptDialog]: re-runs the stored extract with the typed
     *  password, keeping the original target dir / overwrite semantics. A wrong
     *  password comes back as a normal failure result through the existing result
     *  dialog, and the user can try again from the archive. */
    fun retryExtractWithPassword(password: String) {
        val ctx = _state.value.pendingPasswordRetry ?: return
        dismissPasswordPrompt()
        if (password.isBlank()) {
            requestToast("Enter a password")
            return
        }
        startExtract(ctx.archive, ctx.target, ctx.replace, password.toCharArray())
    }

    fun dismissPasswordPrompt() = _state.update {
        it.copy(pendingPasswordFor = null, pendingPasswordRetry = null)
    }

    /**
     * v1.7.3 delete-after-compress (Categories): after a fully successful compression,
     * moves the given sources into the toadFILES trash (undoable) — the same
     * convention BrowseViewModel.trashSourcesAfterArchiveOp follows. v1.8.0: the
     * caller decides (the dialog checkbox, initialized from the persisted setting)
     * — this only trashes.
     */
    private fun trashSourcesAfterCompress(files: List<File>) {
        viewModelScope.launch {
            val live = files.filter { it.exists() }
            if (live.isEmpty()) return@launch
            val roots = container.fileRepo.roots().map { it.dir }
            val result = Trash.trash(live, roots)
            if (result.failureCount > 0) {
                requestToast("Could not delete ${result.failureCount} source ${Format.itemWord(result.failureCount)}")
            }
        }
    }

    /**
     * v1.7.3 delete-after-extract (media flows): after a fully successful extraction,
     * honor the setting by moving the archive to the toadFILES trash (undoable) — the
     * same convention BrowseViewModel.trashSourcesAfterArchiveOp follows.
     */
    private fun trashArchiveAfterExtract(file: File) {
        viewModelScope.launch {
            if (!container.settingsRepo.settings.first().deleteAfterExtract) return@launch
            if (!file.exists()) return@launch
            val roots = container.fileRepo.roots().map { it.dir }
            if (Trash.trash(listOf(file), roots).failureCount > 0) {
                requestToast("Could not delete the archive")
            }
        }
    }

    fun cancelOp() = ops.cancel { _state.update { it.copy(progress = null) } }

    fun dismissResult() = _state.update { it.copy(result = null) }

    // ---------- properties (Browse parity) ----------

    /**
     * Opens the shared read-only properties sheet for the entry's on-disk file and
     * starts the computation on the IO dispatcher — the exact engine Browse runs
     * ([computeFilePropertiesDetail]). Dismissing cancels the in-flight computation.
     */
    fun requestProperties(entry: MediaRepository.MediaEntry) {
        val file = entry.data?.let(::File) ?: run {
            requestToast("This file has no on-disk path to inspect")
            return
        }
        _state.update { it.copy(pendingProperties = file, propertiesDetail = null) }
        propertiesJob?.cancel()
        propertiesJob = viewModelScope.launch(ioDispatcher) {
            val detail = computeFilePropertiesDetail(file, propertiesBuilder)
            coroutineContext.ensureActive() // dismissed/superseded mid-walk: drop the result
            _state.update {
                if (it.pendingProperties?.path == file.path) it.copy(propertiesDetail = detail) else it
            }
        }
    }

    fun dismissProperties() {
        propertiesJob?.cancel()
        _state.update { it.copy(pendingProperties = null, propertiesDetail = null) }
    }

    // ---------- misc ----------

    fun requestToast(message: String) {
        _state.update { it.copy(toast = message) }
    }

    fun consumeToast() = _state.update { it.copy(toast = null) }

    override fun onCleared() {
        summariesJob?.cancel()
        entriesJob?.cancel()
        propertiesJob?.cancel()
        ops.dispose()
        super.onCleared()
    }

    companion object {
        /** Query cap shared with the screen so it can disclose truncation honestly. */
        const val QUERY_LIMIT = 1000
    }
}
