package com.toadfiles.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.toadfiles.app.AppContainer
import com.toadfiles.app.domain.DateFormat
import com.toadfiles.app.data.ToadSettings
import com.toadfiles.app.domain.AccentColor
import com.toadfiles.app.domain.AppIconColor
import com.toadfiles.app.domain.AppIconDesign
import com.toadfiles.app.domain.AppFont
import com.toadfiles.app.domain.AppTheme
import com.toadfiles.app.domain.BackKeyAction
import com.toadfiles.app.domain.MotionStyle
import com.toadfiles.app.domain.NavStyle
import com.toadfiles.app.domain.SevenZipOpenAction
import com.toadfiles.app.domain.SortMode
import com.toadfiles.app.domain.SortOrder
import com.toadfiles.app.domain.TextScale
import com.toadfiles.app.domain.ZipOpenAction
import com.toadfiles.app.data.ThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    val settings: StateFlow<ToadSettings> = container.settingsRepo.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, ToadSettings())

    /** v2.5.0: live folder-visit counts — the drawer's Most-used section reads these. */
    val folderUses: StateFlow<Map<String, Int>> = container.settingsRepo.folderUses

    /** v2.5.0: live category-open counts — the drawer's Most-used section reads these. */
    val categoryUses: StateFlow<Map<String, Int>> = container.settingsRepo.categoryUses

    fun setTheme(mode: ThemeMode) = viewModelScope.launch { container.settingsRepo.setThemeMode(mode) }
    fun setAppTheme(theme: AppTheme) = viewModelScope.launch { container.settingsRepo.setAppTheme(theme) }
    fun setMotionStyle(style: MotionStyle) = viewModelScope.launch { container.settingsRepo.setMotionStyle(style) }
    fun setAppFont(font: AppFont) = viewModelScope.launch { container.settingsRepo.setAppFont(font) }
    fun setTextScale(scale: TextScale) = viewModelScope.launch { container.settingsRepo.setTextScale(scale) }
    fun setDynamic(enabled: Boolean) = viewModelScope.launch { container.settingsRepo.setDynamicColor(enabled) }
    fun setAccent(accent: AccentColor) = viewModelScope.launch { container.settingsRepo.setAccentColor(accent) }
    fun setShowHidden(enabled: Boolean) = viewModelScope.launch { container.settingsRepo.setShowHidden(enabled) }
    fun setSort(mode: SortMode) = viewModelScope.launch {
        container.settingsRepo.setSortMode(mode)
        container.settingsRepo.setSortOrder(SortOrder.ASC)
    }
    fun setContentSearch(enabled: Boolean) = viewModelScope.launch { container.settingsRepo.setContentSearch(enabled) }
    fun setSearchResultLimit(limit: Int) = viewModelScope.launch { container.settingsRepo.setSearchResultLimit(limit) }

    // ---- v1.7.3: archive behavior + navigation UX ----

    fun setZipOpenAction(action: ZipOpenAction) =
        viewModelScope.launch { container.settingsRepo.setZipOpenAction(action) }
    fun setSevenZipOpenAction(action: SevenZipOpenAction) =
        viewModelScope.launch { container.settingsRepo.setSevenZipOpenAction(action) }
    fun setNavStyle(style: NavStyle) =
        viewModelScope.launch { container.settingsRepo.setNavStyle(style) }
    fun setBackKeyAction(action: BackKeyAction) =
        viewModelScope.launch { container.settingsRepo.setBackKeyAction(action) }
    fun setDeleteAfterCompress(enabled: Boolean) =
        viewModelScope.launch { container.settingsRepo.setDeleteAfterCompress(enabled) }
    fun setDeleteAfterExtract(enabled: Boolean) =
        viewModelScope.launch { container.settingsRepo.setDeleteAfterExtract(enabled) }
    fun setAbortConfirm(enabled: Boolean) =
        viewModelScope.launch { container.settingsRepo.setAbortConfirm(enabled) }
    fun setOverwriteConfirm(enabled: Boolean) =
        viewModelScope.launch { container.settingsRepo.setOverwriteConfirm(enabled) }
    fun setPerformanceMode(enabled: Boolean) =
        viewModelScope.launch { container.settingsRepo.setPerformanceMode(enabled) }
    fun setHapticsEnabled(enabled: Boolean) =
        viewModelScope.launch { container.settingsRepo.setHapticsEnabled(enabled) }
    fun setDateFormat(format: DateFormat) =
        viewModelScope.launch { container.settingsRepo.setDateFormat(format) }
    fun setGridColumns(columns: Int) =
        viewModelScope.launch { container.settingsRepo.setGridColumns(columns) }
    fun setInkBorders(enabled: Boolean?) =
        viewModelScope.launch { container.settingsRepo.setInkBorders(enabled) }
    fun setArchiveFolder(path: String) =
        viewModelScope.launch { container.settingsRepo.setArchiveFolder(path) }

    fun removeFavorite(path: String) = viewModelScope.launch { container.settingsRepo.toggleFavorite(path) }

    // ---- v1.9: app icon ----

    /** Persists the design, then re-applies the launcher alias so the home screen picks it up. */
    fun setAppIconDesign(design: AppIconDesign) = viewModelScope.launch {
        container.settingsRepo.setAppIconDesign(design)
        val s = container.settingsRepo.settings.first()
        container.iconSwitcher.apply(s.appIconDesign, s.appIconColor)
    }

    /** Persists the background tint, then re-applies the launcher alias. */
    fun setAppIconColor(color: AppIconColor) = viewModelScope.launch {
        container.settingsRepo.setAppIconColor(color)
        val s = container.settingsRepo.settings.first()
        container.iconSwitcher.apply(s.appIconDesign, s.appIconColor)
    }
}
