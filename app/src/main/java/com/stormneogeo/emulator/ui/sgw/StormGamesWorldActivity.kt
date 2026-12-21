package com.stormneogeo.emulator.ui.sgw

import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.stormneogeo.emulator.data.NeogeoPrefs
import com.stormneogeo.emulator.ui.theme.AppThemeManager
import com.stormneogeo.emulator.ui.theme.StormTvCalibrationBackgroundLayer
import com.stormneogeo.emulator.ui.theme.StormWatermelonTheme
import com.stormneogeo.emulator.ui.theme.TvCalibrationMode
import com.stormneogeo.emulator.ui.theme.isSoftwareKeyboardVisible
import com.stormneogeo.emulator.ui.theme.watermelon

class StormGamesWorldActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_INITIAL_TAB = "sgw_initial_tab"
        const val EXTRA_HIGHLIGHT_ROM_URI = "sgw_highlight_rom_uri"
    }

    private val viewModel by viewModels<StormGamesWorldViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        AppThemeManager.applyEdgeToEdgeTheme(this)
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        AppThemeManager.applyImmersiveFullscreen(this)

        if (savedInstanceState == null) {
            intent?.getStringExtra(EXTRA_INITIAL_TAB)?.let { tabName ->
                runCatching { SgwStoreTab.valueOf(tabName) }.getOrNull()?.let(viewModel::selectTab)
            }
            intent?.getStringExtra(EXTRA_HIGHLIGHT_ROM_URI)?.takeIf { it.isNotBlank() }?.let { uri ->
                viewModel.setHighlightedRomUri(uri)
            }
        }

        setContent {
            StormWatermelonTheme {
                val snapshot by viewModel.snapshot.collectAsState()
                val isLoading by viewModel.isLoading.collectAsState()
                val selectedTab by viewModel.selectedTab.collectAsState()
                val searchQuery by viewModel.searchQuery.collectAsState()
                val downloadProgress by viewModel.downloadProgress.collectAsState()
                val isBusy by viewModel.isBusy.collectAsState()
                val highlightedRomUri by viewModel.highlightedRomUri.collectAsState()
                val lastReplaceResult by viewModel.lastReplaceResult.collectAsState()
                val installedRoms by viewModel.installedRoms.collectAsState()
                val installedMetaByUri by viewModel.installedMetaByUri.collectAsState()
                val coverFilesByKey by viewModel.coverFilesByKey.collectAsState()

                BackHandler { finish() }

                val coreCfg = NeogeoPrefs.coreConfigState.value
                val activeTvMode = TvCalibrationMode.fromId(coreCfg.tvCalibrationMode)
                val tvBgActive = coreCfg.tvCalibrationAsBackground && activeTvMode != TvCalibrationMode.OFF

                Box(modifier = Modifier.fillMaxSize()) {
                    if (tvBgActive) {
                        StormTvCalibrationBackgroundLayer(
                            mode = activeTvMode,
                            enabled = true,
                            opacity = 0.28f,
                            isDarkTheme = watermelon.isDark,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    StormGamesWorldScreen(
                        snapshot = snapshot,
                        isLoading = isLoading,
                        selectedTab = selectedTab,
                        searchQuery = searchQuery,
                        downloadProgress = downloadProgress,
                        isBusy = isBusy,
                        highlightedRomUri = highlightedRomUri,
                        lastReplaceResult = lastReplaceResult,
                        installedRoms = installedRoms,
                        installedMetaByUri = installedMetaByUri,
                        coverFilesByKey = coverFilesByKey,
                        onResolveCover = viewModel::resolveCoverForEntry,
                        onBack = { finish() },
                        onSelectTab = viewModel::selectTab,
                        onSearchChange = viewModel::updateSearchQuery,
                        onRefresh = { viewModel.refreshCatalog(force = true) },
                        onDownloadEntry = viewModel::downloadGame,
                        onUpdateRom = viewModel::updateInstalledRom,
                        onCancelDownload = viewModel::cancelDownload,
                        onDismissResult = viewModel::clearLastResult,
                        tvBackgroundActive = tvBgActive,
                    )
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (isSoftwareKeyboardVisible(window?.decorView) && event.keyCode != KeyEvent.KEYCODE_BUTTON_B) {
            return super.dispatchKeyEvent(event)
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent?): Boolean {
        if (isSoftwareKeyboardVisible(window?.decorView)) {
            return super.dispatchGenericMotionEvent(event)
        }
        return super.dispatchGenericMotionEvent(event)
    }

    override fun onResume() {
        super.onResume()
        supportActionBar?.hide()
        AppThemeManager.applyImmersiveFullscreen(this)
        viewModel.onResume()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            AppThemeManager.applyImmersiveFullscreen(this)
        }
    }
}
