package com.stormneogeo.emulator.ui.library

import androidx.core.app.ActivityCompat
import android.provider.Settings
import android.os.Environment
import android.os.Build
import android.content.ActivityNotFoundException
import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Save
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.stormneogeo.emulator.R
import com.stormneogeo.emulator.data.BoxArtRepository
import com.stormneogeo.emulator.data.NeogeoPrefs
import com.stormneogeo.emulator.data.RaGameSession
import com.stormneogeo.emulator.data.RetroAchievementsClient
import com.stormneogeo.emulator.data.RomRepository
import com.stormneogeo.emulator.data.RomSaveFileManager
import com.stormneogeo.emulator.data.ShaderRepository
import com.stormneogeo.emulator.model.RomEntry
import com.stormneogeo.emulator.model.RomFilter
import com.stormneogeo.emulator.model.RomModFilter
import com.stormneogeo.emulator.model.RomModTagExtractor
import com.stormneogeo.emulator.model.RomSortMode
import com.stormneogeo.emulator.model.RomViewMode
import com.stormneogeo.emulator.sgw.SgwCatalogRepository
import com.stormneogeo.emulator.sgw.SgwGameEntry
import com.stormneogeo.emulator.sgw.SgwInstalledMeta
import com.stormneogeo.emulator.sgw.SgwPlatform
import com.stormneogeo.emulator.sgw.SgwVersionMatcher
import com.stormneogeo.emulator.ui.common.StormDsCompactConfirmDialog
import com.stormneogeo.emulator.ui.common.StormDsDialogScaffold
import com.stormneogeo.emulator.ui.emulator.EmulatorActivity
import com.stormneogeo.emulator.ui.emulator.MultiplayerHubOverlay
import com.stormneogeo.emulator.ui.ra.GameAchievementsDialog
import com.stormneogeo.emulator.ui.ra.RetroAchievementsAccountDialog
import com.stormneogeo.emulator.ui.romdetails.RomDetailsActivity
import com.stormneogeo.emulator.ui.settings.SettingsActivity
import com.stormneogeo.emulator.ui.sgw.SgwStoreTab
import com.stormneogeo.emulator.ui.sgw.StormGamesWorldActivity
import com.stormneogeo.emulator.ui.theme.AppThemeManager
import com.stormneogeo.emulator.ui.theme.Manrope
import com.stormneogeo.emulator.ui.theme.SpaceGrotesk
import com.stormneogeo.emulator.ui.theme.StormTvCalibrationBackgroundLayer
import com.stormneogeo.emulator.ui.theme.StormWatermelonTheme
import com.stormneogeo.emulator.ui.theme.TvCalibrationMode
import com.stormneogeo.emulator.ui.theme.isSoftwareKeyboardVisible
import com.stormneogeo.emulator.ui.theme.watermelon
import com.stormneogeo.emulator.update.DualMirrorUpdateBundle
import com.stormneogeo.emulator.update.StormUpdateDialog
import com.stormneogeo.emulator.update.StormUpdateInfoDialog
import com.stormneogeo.emulator.update.StormUpdateInfoMode
import com.stormneogeo.emulator.update.StormUpdateMirrorClient
import com.stormneogeo.emulator.update.StormUpdateProgressDialog
import com.stormneogeo.emulator.update.StormUpdateSession
import com.stormneogeo.emulator.update.UpdateCheckResult
import com.stormneogeo.emulator.update.UpdateDownloadState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import ru.stormgames.neogeo.NativeCore
import java.util.concurrent.ConcurrentHashMap
import com.stormneogeo.emulator.data.StormUserStorage

class MainActivity : AppCompatActivity() {
    private val json = Json { encodeDefaults = true }

    private val romsState = mutableStateOf<List<RomEntry>>(emptyList())
    private val installedMetaByUriState = mutableStateOf<Map<String, SgwInstalledMeta>>(emptyMap())
    private val romsWithSavesState = mutableStateOf<Set<String>>(emptySet())
    private val boxArtMap = mutableStateMapOf<String, String>()
    private val confirmedRaHashesState = mutableStateOf<Set<String>>(emptySet())
    private val filterState = mutableStateOf(RomFilter.ALL)
    private val modFilterState = mutableStateOf<RomModFilter>(RomModFilter.NONE)
    private val sortModeState = mutableStateOf(RomSortMode.TITLE)
    private val sortAscendingState = mutableStateOf(true)
    private val viewModeState = mutableStateOf(RomViewMode.LIST)
    private val searchQueryState = mutableStateOf("")
    private val isScanningState = mutableStateOf(false)
    private val latestUpdateState = mutableStateOf<DualMirrorUpdateBundle?>(null)
    private val showUpdateDialogState = mutableStateOf(false)
    private val activeProgressVersionState = mutableStateOf<String?>(null)
    private val updateInfoDialogState = mutableStateOf<Pair<StormUpdateInfoMode, String?>?>(null)
    private val showRaAccountDialogState = mutableStateOf(false)
    private val raGameDialogRomState = mutableStateOf<RomEntry?>(null)
    private val raGameSessionState = mutableStateOf<RaGameSession?>(null)
    private val raGameLoadingState = mutableStateOf(false)

    private var coverLoadJob: Job? = null
    private var sgwUpdateCheckJob: Job? = null
    private var pendingPatchRom: RomEntry? = null
    private var pendingCoverRom: RomEntry? = null
    private var pendingImportSaveTargetRom: RomEntry? = null
    private var onCycleFocusBlock: ((Int) -> Boolean)? = null
    private val pendingImportSaveConfirmState = mutableStateOf<Pair<RomEntry, Uri>?>(null)
    private val pendingDeleteRomState = mutableStateOf<RomEntry?>(null)
    private val quickResumeHasSaveState = mutableStateOf(false)
    private val quickResumeTimestampState = mutableStateOf<Long?>(null)

    private val folderPicker = registerForActivityResult(
        com.stormneogeo.emulator.utils.DirectoryPickerContract()
    ) { uri ->
        if (uri != null) {
            com.stormneogeo.emulator.utils.DirectoryPickerContract.takePersistableUriPermissionSafe(
                contentResolver,
                uri,
            )
            NeogeoPrefs.addRomFolder(uri.toString())
            rescanLibrary()
        }
    }

    private val singleFilePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            openRomFromUri(uri)
        }
    }

    private val patchPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val rom = pendingPatchRom ?: return@registerForActivityResult
        pendingPatchRom = null
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }.onFailure {
                runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            }
            val updated = romsState.value.map {
                if (it.uriString == rom.uriString) it.copy(softPatchUri = uri.toString()) else it
            }
            romsState.value = updated
            NeogeoPrefs.saveCachedRoms(updated)
            Toast.makeText(this, getString(R.string.toast_patch_linked), Toast.LENGTH_SHORT).show()
        }
    }

    private val coverPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val rom = pendingCoverRom ?: return@registerForActivityResult
        pendingCoverRom = null
        if (uri != null) {
            lifecycleScope.launch {
                val saved = BoxArtRepository.saveCustomCover(this@MainActivity, rom, uri)
                if (saved != null) {
                    boxArtMap[rom.uriString] = saved
                    Toast.makeText(this@MainActivity, getString(R.string.custom_cover_updated), Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this@MainActivity, getString(R.string.custom_cover_error), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private val saveImportPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val rom = pendingImportSaveTargetRom ?: return@registerForActivityResult
        pendingImportSaveTargetRom = null
        if (uri != null) {
            pendingImportSaveConfirmState.value = rom to uri
        }
    }

        private var hadStoragePermissionOnPause = false
    private val REQUEST_CODE_LEGACY_STORAGE = 4201

        private val showStoragePermissionDialogState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        AppThemeManager.init(this)
        setTheme(AppThemeManager.themeState.value.getThemeResId())
        super.onCreate(savedInstanceState)
                hadStoragePermissionOnPause = StormUserStorage.hasStoragePermission(this)
supportActionBar?.hide()
        AppThemeManager.applyEdgeToEdgeTheme(this)

        checkAndRequestStoragePermission()
        lifecycleScope.launch(Dispatchers.IO) {
            ShaderRepository.ensureExtracted(this@MainActivity)
        }

        filterState.value = RomFilter.ALL
        val initialSort = NeogeoPrefs.getRomSortMode()
        sortModeState.value = initialSort
        sortAscendingState.value = initialSort == RomSortMode.TITLE || initialSort == RomSortMode.PLATFORM
        viewModeState.value = NeogeoPrefs.getRomViewMode()
        romsState.value = NeogeoPrefs.getCachedRoms()
        installedMetaByUriState.value = NeogeoPrefs.getSgwInstalledMeta()

        setContent {
            StormWatermelonTheme {
                    if (showStoragePermissionDialogState.value) {
                        val markPrompted = {
                            getSharedPreferences("storm_storage_prefs", MODE_PRIVATE)
                                .edit().putBoolean("storage_all_files_prompted", true).commit()
                            showStoragePermissionDialogState.value = false
                        }
                        StoragePermissionPromptDialog(
                            onAllow = { showStoragePermissionDialogState.value = false; launchStoragePermissionRequest() },
                            onLater = { markPrompted() },
                        )
                    }
                val coreCfg = NeogeoPrefs.coreConfigState.value
                var showMultiplayerHub by remember { mutableStateOf(false) }
                var hasNearbyRooms by remember { mutableStateOf(false) }
                LaunchedEffect(showMultiplayerHub) {
                    hasNearbyRooms = withContext(Dispatchers.IO) {
                        runCatching { NativeCore.nativeLanDiscover(250).isNotBlank() }.getOrDefault(false)
                    }
                }
                val sgwSnapshot by SgwCatalogRepository.snapshot.collectAsState()
                LaunchedEffect(coreCfg.sgwDirectPlayEnabled) {
                    if (coreCfg.sgwDirectPlayEnabled && sgwSnapshot.allMainGames.isEmpty()) {
                        SgwCatalogRepository.refreshCatalog(romsState.value, forceRefresh = false)
                    }
                }
                val displayRoms = remember(romsState.value, sgwSnapshot.allMainGames, coreCfg.sgwDirectPlayEnabled) {
                    mergeLocalAndCloudRoms(romsState.value, sgwSnapshot.allMainGames, coreCfg.sgwDirectPlayEnabled)
                }
                val sgwUpdatesMap = remember(sgwSnapshot.updates, coreCfg.autoCheckGameUpdates) {
                    if (coreCfg.autoCheckGameUpdates) {
                        sgwSnapshot.updates.associateBy { it.localRom.uriString }
                    } else {
                        emptyMap()
                    }
                }
                val continuePlayingRoms = remember(displayRoms) {
                    displayRoms
                        .filter { it.lastPlayedEpochMs > 0L }
                        .sortedByDescending { it.lastPlayedEpochMs }
                        .take(10)
                }
                val (availableModOptions, totalModRomsCount) = remember(displayRoms) {
                    RomModTagExtractor.collectAvailableModOptions(displayRoms)
                }
                val filteredRoms = remember(
                    displayRoms,
                    filterState.value,
                    modFilterState.value,
                    sortModeState.value,
                    sortAscendingState.value,
                    searchQueryState.value,
                    confirmedRaHashesState.value,
                    romsWithSavesState.value,
                    installedMetaByUriState.value,
                    coreCfg.romDisplayNameMode,
                ) {
                    val q = searchQueryState.value.trim().lowercase()
                    val useHeader = coreCfg.romDisplayNameMode == 1
                    displayRoms
                        .filter { rom ->
                            val matchesFilter = when (val activeFilter = filterState.value) {
                                RomFilter.ALL -> true
                                RomFilter.FAVORITES -> rom.isFavorite
                                RomFilter.RECENTLY_PLAYED -> rom.lastPlayedEpochMs > 0L
                                RomFilter.UNPLAYED -> rom.lastPlayedEpochMs == 0L && rom.totalPlaySeconds == 0L
                                RomFilter.HAS_SAVES -> rom.uriString in romsWithSavesState.value
                                RomFilter.RUS_TRANSLATIONS -> SgwVersionMatcher.hasTranslationMarker(rom.fileName) ||
                                    installedMetaByUriState.value[rom.uriString]?.isRussian == true
                                RomFilter.RETRO_ACHIEVEMENTS -> rom.md5.lowercase() in confirmedRaHashesState.value
                                RomFilter.NEOGEO_AES -> ((rom.hwFlags and NativeCore.HW_SGB) != 0) || rom.platform == NativeCore.PLATFORM_NEOGEO_AES
                                else -> activeFilter.matchesPlatform(rom.platform)
                            }
                            val matchesMod = RomModTagExtractor.matchesModFilter(rom, modFilterState.value)
                            val matchesQuery = q.isEmpty() ||
                                rom.displayTitle.lowercase().contains(q) ||
                                rom.internalTitle.lowercase().contains(q) ||
                                rom.gameCode.lowercase().contains(q)
                            matchesFilter && matchesMod && matchesQuery
                        }
                        .let { list ->
                            val sorted = when (sortModeState.value) {
                                RomSortMode.TITLE -> list.sortedBy { it.formattedTitle(useHeader).lowercase() }
                                RomSortMode.RECENT -> list.sortedBy { it.lastPlayedEpochMs }
                                RomSortMode.PLATFORM -> list.sortedWith(compareBy({ it.platform }, { it.formattedTitle(useHeader).lowercase() }))
                                RomSortMode.PLAY_TIME -> list.sortedBy { it.totalPlaySeconds }
                            }
                            if (sortAscendingState.value) sorted else sorted.asReversed()
                        }
                }

                // Re-evaluate covers whenever ROM list, cover toggles, or cache clear generation changes!
                val coverCacheGen = NeogeoPrefs.coverCacheGenState.value
                LaunchedEffect(romsState.value, coreCfg.showLibretroCovers, coreCfg.showRaCovers, coverCacheGen) {
                    if (coverCacheGen > 0) boxArtMap.clear()
                    preloadCovers(romsState.value, coreCfg.showLibretroCovers, coreCfg.showRaCovers)
                }

                // Refresh local saves/states index for HAS_SAVES filter + Quick Resume card metadata
                LaunchedEffect(romsState.value, continuePlayingRoms) {
                    val (savedUris, qrHasSave, qrTimestamp) = withContext(Dispatchers.IO) {
                        val set = romsState.value.filter { rom ->
                            RomRepository.getSramFile(this@MainActivity, rom).exists() ||
                                (0..10).any { slot -> RomRepository.getStateFile(this@MainActivity, rom, slot).exists() }
                        }.mapTo(HashSet()) { it.uriString }

                        val topRom = continuePlayingRoms.firstOrNull()
                        var hasQuickSave = false
                        var quickTs: Long? = null
                        if (topRom != null) {
                            val activeSlot = NeogeoPrefs.getActiveQuickSlot()
                            val candidateFiles = listOf(
                                RomRepository.getStateFile(this@MainActivity, topRom, 0),
                                RomRepository.getStateFile(this@MainActivity, topRom, activeSlot),
                            ).filter { it.isFile && it.length() > 0L }
                            val newest = candidateFiles.maxByOrNull { it.lastModified() }
                            if (newest != null) {
                                hasQuickSave = true
                                quickTs = newest.lastModified()
                            } else {
                                val sram = RomRepository.getSramFile(this@MainActivity, topRom)
                                if (sram.isFile && sram.length() > 0L) {
                                    hasQuickSave = true
                                    quickTs = sram.lastModified()
                                }
                            }
                        }
                        Triple(set, hasQuickSave, quickTs)
                    }
                    romsWithSavesState.value = savedUris
                    quickResumeHasSaveState.value = qrHasSave
                    quickResumeTimestampState.value = qrTimestamp
                }

                // Verify real RetroAchievements game support per ROM when RA badge or RA filter is used
                LaunchedEffect(romsState.value, coreCfg.showRaBadge, filterState.value) {
                    if ((coreCfg.showRaBadge || filterState.value == RomFilter.RETRO_ACHIEVEMENTS) && romsState.value.isNotEmpty()) {
                        verifyRaBadges(romsState.value)
                    }
                }

                val activeTvMode = TvCalibrationMode.fromId(coreCfg.tvCalibrationMode)
                val tvBgActive = coreCfg.tvCalibrationAsBackground && activeTvMode != TvCalibrationMode.OFF

                Box(modifier = Modifier.fillMaxSize()) {
                    if (tvBgActive) {
                        StormTvCalibrationBackgroundLayer(
                            mode = activeTvMode,
                            enabled = true,
                            opacity = if (watermelon.isDark) 0.52f else 0.38f,
                            isDarkTheme = watermelon.isDark,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    RomBrowserScreen(
                    roms = filteredRoms,
                    continuePlayingRoms = continuePlayingRoms,
                    quickResumeHasSave = quickResumeHasSaveState.value,
                    quickResumeSaveTimestampMs = quickResumeTimestampState.value,
                    boxArtMap = boxArtMap,
                    installedMetaByUri = installedMetaByUriState.value,
                    confirmedRaHashes = confirmedRaHashesState.value,
                    gameUpdatesMap = sgwUpdatesMap,
                    filter = filterState.value,
                    modFilter = modFilterState.value,
                    availableModOptions = availableModOptions,
                    totalModRomsCount = totalModRomsCount,
                    sortMode = sortModeState.value,
                    sortAscending = sortAscendingState.value,
                    viewMode = viewModeState.value,
                    searchQuery = searchQueryState.value,
                    isScanning = isScanningState.value,
                        hasConfiguredFolders = NeogeoPrefs.getRomFolders().isNotEmpty(),
                    hasUpdateAvailable = latestUpdateState.value != null,
                    onSearchQueryChange = { searchQueryState.value = it },
                    onFilterChange = { f ->
                        filterState.value = f
                        NeogeoPrefs.setRomFilter(f)
                        if (f == RomFilter.ALL) {
                            modFilterState.value = RomModFilter.NONE
                        }
                    },
                    onModFilterChange = { sel ->
                        modFilterState.value = if (modFilterState.value == sel) RomModFilter.NONE else sel
                    },
                    onSortChange = { m ->
                        if (m == sortModeState.value) {
                            sortAscendingState.value = !sortAscendingState.value
                        } else {
                            sortModeState.value = m
                            sortAscendingState.value = (m == RomSortMode.TITLE || m == RomSortMode.PLATFORM)
                            NeogeoPrefs.setRomSortMode(m)
                        }
                    },
                    onToggleViewMode = {
                        val next = if (viewModeState.value == RomViewMode.GRID) RomViewMode.LIST else RomViewMode.GRID
                        viewModeState.value = next
                        NeogeoPrefs.setRomViewMode(next)
                    },
                    onOpenCatalog = { openUpdates ->
                        openStormGamesWorld(openUpdates = openUpdates)
                    },
                    onUpdateRomFromSgw = { cand ->
                        openStormGamesWorld(
                            openUpdates = true,
                            highlightRomUri = cand.localRom.uriString,
                        )
                    },
                    onAddFolder = { folderPicker.launch(null) },
                    storageVolumes = remember { com.stormneogeo.emulator.utils.RemovableStorageHelper.listStorageVolumes(this@MainActivity) },
                    onPickStorageVolume = { vol -> folderPicker.launch(vol.rootTreeUri) },
                    onOpenSingleFile = { singleFilePicker.launch(arrayOf("*/*")) },
                    onRefresh = { rescanLibrary(forceRescan = true) },
                    onCheckUpdates = { runManualUpdateCheck() },
                    onOpenSettings = { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) },
                    onOpenUpdateDialog = {
                        val st = StormUpdateSession.state.value
                        if (st is UpdateDownloadState.Downloading || st is UpdateDownloadState.Ready) {
                            StormUpdateSession.showForeground()
                        } else {
                            showUpdateDialogState.value = true
                        }
                    },
                    onLaunchRom = { launchRom(it) },
                    onOpenRomDetails = { rom ->
                        startActivity(RomDetailsActivity.createIntent(this@MainActivity, rom))
                    },
                    onToggleFavorite = { rom ->
                        val updated = romsState.value.map {
                            if (it.uriString == rom.uriString) it.copy(isFavorite = !it.isFavorite) else it
                        }
                        romsState.value = updated
                        NeogeoPrefs.saveCachedRoms(updated)
                    },
                    onSendSaveFile = { rom ->
                        RomSaveFileManager.shareSaveFile(this@MainActivity, rom)
                    },
                    onImportSaveFile = { rom ->
                        pendingImportSaveTargetRom = rom
                        saveImportPicker.launch(arrayOf("*/*"))
                    },
                    onPickCustomCover = { rom ->
                        pendingCoverRom = rom
                        coverPicker.launch(arrayOf("image/*"))
                    },
                    onClearCustomCover = { rom ->
                        lifecycleScope.launch {
                            val removed = withContext(Dispatchers.IO) {
                                BoxArtRepository.clearCustomCover(this@MainActivity, rom)
                            }
                            val cfg = NeogeoPrefs.coreConfigState.value
                            val fallback = withContext(Dispatchers.IO) {
                                BoxArtRepository.getCachedBoxArtPath(
                                    this@MainActivity,
                                    rom,
                                    allowLibretro = cfg.showLibretroCovers,
                                    allowRa = cfg.showRaCovers,
                                )
                            }
                            if (fallback != null) {
                                boxArtMap[rom.uriString] = fallback
                            } else {
                                boxArtMap.remove(rom.uriString)
                            }
                            if (removed) {
                                Toast.makeText(this@MainActivity, getString(R.string.custom_cover_removed), Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    hasCustomCover = { rom -> BoxArtRepository.hasCustomCover(this@MainActivity, rom) },
                    onDeleteRom = { rom ->
                        if (!rom.isCloudSgw) {
                            pendingDeleteRomState.value = rom
                        }
                    },
                    onOpenMultiplayer = { showMultiplayerHub = true },
                    hasNearbyRooms = hasNearbyRooms,
                    tvBackgroundActive = tvBgActive,
                    onRegisterFocusCycle = { cb -> onCycleFocusBlock = cb },
                )
                }

                if (showMultiplayerHub) {
                    MultiplayerHubOverlay(onDismiss = { showMultiplayerHub = false })
                }

                pendingDeleteRomState.value?.let { targetRom ->
                    val colors = watermelon
                    val title = targetRom.formattedTitle(NeogeoPrefs.coreConfigState.value.romDisplayNameMode == 1)
                    StormDsCompactConfirmDialog(
                        onDismiss = { pendingDeleteRomState.value = null },
                        onConfirm = {
                            pendingDeleteRomState.value = null
                            lifecycleScope.launch {
                                val deleted = RomRepository.deleteLocalRomFile(this@MainActivity, targetRom)
                                if (deleted) {
                                    romsState.value = romsState.value.filterNot { it.uriString == targetRom.uriString }
                                    boxArtMap.remove(targetRom.uriString)
                                    installedMetaByUriState.value = NeogeoPrefs.getSgwInstalledMeta()
                                }
                                val msgRes = if (deleted) R.string.rom_deleted_toast else R.string.rom_delete_failed_toast
                                Toast.makeText(this@MainActivity, getString(msgRes), Toast.LENGTH_SHORT).show()
                            }
                        },
                        title = stringResource(R.string.rom_delete_confirm_title),
                        subtitle = title,
                        message = stringResource(R.string.rom_delete_confirm_msg, title, targetRom.fileName),
                        icon = Icons.Filled.DeleteForever,
                        iconTint = colors.red,
                        cancelLabel = stringResource(R.string.cancel),
                        confirmLabel = stringResource(R.string.rom_action_delete),
                        confirmColor = colors.red,
                    )
                }

                pendingImportSaveConfirmState.value?.let { (targetRom, importUri) ->
                    val colors = watermelon
                    val title = targetRom.formattedTitle(coreCfg.romDisplayNameMode == 1)
                    StormDsCompactConfirmDialog(
                        onDismiss = { pendingImportSaveConfirmState.value = null },
                        onConfirm = {
                            pendingImportSaveConfirmState.value = null
                            lifecycleScope.launch {
                                val res = RomSaveFileManager.validateAndImportSaveFile(this@MainActivity, targetRom, importUri)
                                val msgRes = when (res) {
                                    RomSaveFileManager.ImportResult.SUCCESS -> {
                                        romsWithSavesState.value = romsWithSavesState.value + targetRom.uriString
                                        R.string.rom_save_file_import_success
                                    }
                                    RomSaveFileManager.ImportResult.INVALID_FILE -> R.string.rom_save_file_import_invalid
                                    RomSaveFileManager.ImportResult.FAILED -> R.string.rom_save_file_import_failed
                                }
                                Toast.makeText(this@MainActivity, getString(msgRes), Toast.LENGTH_SHORT).show()
                            }
                        },
                        title = stringResource(R.string.rom_save_file_import_title),
                        subtitle = title,
                        message = stringResource(R.string.rom_save_file_import_message, title),
                        icon = Icons.Filled.Save,
                        iconTint = colors.red,
                        cancelLabel = stringResource(R.string.cancel),
                        confirmLabel = stringResource(R.string.ok),
                        confirmColor = colors.red,
                    )
                }

                if (showRaAccountDialogState.value) {
                    RetroAchievementsAccountDialog(
                        onDismiss = { showRaAccountDialogState.value = false },
                    )
                }

                raGameDialogRomState.value?.let { rom ->
                    GameAchievementsDialog(
                        gameTitleFallback = rom.displayTitle,
                        session = raGameSessionState.value,
                        isLoading = raGameLoadingState.value,
                        onOpenLogin = {
                            raGameDialogRomState.value = null
                            showRaAccountDialogState.value = true
                        },
                        onDismiss = { raGameDialogRomState.value = null },
                    )
                }

                val sessionDownloadState by StormUpdateSession.state.collectAsState()
                val sessionBackgrounded by StormUpdateSession.isBackgrounded.collectAsState()
                val updateRes = latestUpdateState.value
                val showProgModal = activeProgressVersionState.value != null &&
                    !sessionBackgrounded &&
                    sessionDownloadState !is UpdateDownloadState.Idle

                if (showProgModal) {
                    StormUpdateProgressDialog(
                        version = activeProgressVersionState.value ?: updateRes?.primary?.version.orEmpty(),
                        downloadState = sessionDownloadState,
                        onMoveToBackground = { StormUpdateSession.moveToBackground() },
                        onCancelDownload = {
                            StormUpdateSession.cancelDownload()
                            activeProgressVersionState.value = null
                        },
                        onInstallApk = { apk ->
                            StormUpdateMirrorClient.installApkWithPermissionCheck(this@MainActivity, apk)
                        },
                    )
                } else if (showUpdateDialogState.value && updateRes != null) {
                    StormUpdateDialog(
                        release = updateRes.primary,
                        stormRelease = updateRes.stormRelease,
                        githubRelease = updateRes.githubRelease,
                        preferredSource = NeogeoPrefs.coreConfigState.value.updateSourcePref,
                        downloadState = sessionDownloadState,
                        onStartDownload = { selectedRel ->
                            activeProgressVersionState.value = selectedRel.version
                            showUpdateDialogState.value = false
                            StormUpdateSession.startDownload(this@MainActivity, updateRes, selectedRel)
                        },
                        onInstallApk = { apk ->
                            StormUpdateMirrorClient.installApkWithPermissionCheck(this@MainActivity, apk)
                        },
                        onSkipVersion = {
                            NeogeoPrefs.setSkippedUpdateVersion(updateRes.primary.version)
                            showUpdateDialogState.value = false
                        },
                        onDismiss = { showUpdateDialogState.value = false },
                    )
                }

                updateInfoDialogState.value?.let { (infoMode, infoMsg) ->
                    StormUpdateInfoDialog(
                        mode = infoMode,
                        message = infoMsg,
                        onRetry = if (infoMode == StormUpdateInfoMode.ERROR) {
                            { runManualUpdateCheck() }
                        } else null,
                        onDismiss = { updateInfoDialogState.value = null },
                    )
                }
            }
        }

        if (intent?.action == Intent.ACTION_VIEW && intent.data != null) {
            openRomFromUri(intent.data!!)
        } else {
            rescanLibrary()
            checkUpdatesOnLaunch()
        }
    }

    override fun onResume() {
        super.onResume()
        val hasStoragePerm = StormUserStorage.hasStoragePermission(this)
        val storageNewlyGranted = hasStoragePerm && !hadStoragePermissionOnPause
        hadStoragePermissionOnPause = hasStoragePerm
        StormUserStorage.ensureAndMigrateAsync(this, force = true)
        if (storageNewlyGranted) { rescanLibrary(forceRescan = true) }
        supportActionBar?.hide()
        AppThemeManager.applyImmersiveFullscreen(this)
        StormUpdateSession.retryPendingInstallIfPermitted(this)
        installedMetaByUriState.value = NeogeoPrefs.getSgwInstalledMeta()
        if (NeogeoPrefs.consumeRomFoldersDirty()) {
            if (!RomRepository.hasAnyScanSource(this)) {
                NeogeoPrefs.saveCachedRoms(emptyList())
                NeogeoPrefs.saveSgwInstalledMetaMap(emptyMap())
                installedMetaByUriState.value = emptyMap()
                romsState.value = emptyList()
                sgwUpdateCheckJob?.cancel()
                sgwUpdateCheckJob = lifecycleScope.launch { SgwCatalogRepository.recomputeUpdates(emptyList()) }
            } else {
                rescanLibrary()
            }
        } else {
            val cachedInitial = NeogeoPrefs.getCachedRoms()
            romsState.value = cachedInitial
            sgwUpdateCheckJob?.cancel()
            sgwUpdateCheckJob = lifecycleScope.launch {
                val cached = withContext(Dispatchers.IO) {
                    if (!isScanningState.value) NeogeoPrefs.pruneMissingCachedRoms(this@MainActivity) else NeogeoPrefs.getCachedRoms()
                }
                romsState.value = cached
                installedMetaByUriState.value = NeogeoPrefs.getSgwInstalledMeta()
                val cfg = NeogeoPrefs.coreConfigState.value
                preloadCovers(cached, cfg.showLibretroCovers, cfg.showRaCovers)
                if (cfg.autoCheckGameUpdates && cached.isNotEmpty()) {
                    if (SgwCatalogRepository.snapshot.value.fetchedAtEpochMs == 0L) {
                        SgwCatalogRepository.refreshCatalog(cached, forceRefresh = false)
                    } else {
                        SgwCatalogRepository.recomputeUpdates(cached)
                    }
                } else if (cfg.autoCheckGameUpdates) {
                    SgwCatalogRepository.recomputeUpdates(emptyList())
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            window?.decorView?.post { AppThemeManager.applyImmersiveFullscreen(this) }
        }
    }


    private fun checkAndRequestStoragePermission() {
        if (StormUserStorage.hasStoragePermission(this)) return
        val prefs = getSharedPreferences("storm_storage_prefs", MODE_PRIVATE)
        if (!prefs.getBoolean("storage_all_files_prompted", false)) {
            window?.decorView?.post {
                if (!isFinishing && !isDestroyed && !StormUserStorage.hasStoragePermission(this)) {
                    showStoragePermissionDialogState.value = true
                }
            }
        }
    }

    private fun launchStoragePermissionRequest() {
        val prefs = getSharedPreferences("storm_storage_prefs", MODE_PRIVATE)
        prefs.edit().putBoolean("storage_all_files_prompted", true).commit()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                data = Uri.parse("package:$packageName")
                addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY)
            }
            try {
                startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                runCatching {
                    startActivity(
                        Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY)
                        },
                    )
                }
            } catch (_: Exception) {
                runCatching {
                    startActivity(
                        Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY)
                        },
                    )
                }
            }
        } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                ),
                REQUEST_CODE_LEGACY_STORAGE,
            )
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CODE_LEGACY_STORAGE && StormUserStorage.hasStoragePermission(this)) {
            hadStoragePermissionOnPause = true
            StormUserStorage.ensureAndMigrateAsync(this, force = true)
            rescanLibrary(forceRescan = true)
        }
    }

    private fun openRomAchievements(rom: RomEntry) {
        raGameDialogRomState.value = rom
        raGameSessionState.value = null
        if (NeogeoPrefs.getRaUsername().isBlank() || NeogeoPrefs.getRaToken().isBlank()) {
            raGameLoadingState.value = false
            return
        }
        raGameLoadingState.value = true
        lifecycleScope.launch {
            val hash = withContext(Dispatchers.IO) {
                val uri = runCatching { Uri.parse(rom.uriString) }.getOrNull() ?: return@withContext rom.md5
                val f = RomRepository.materializeUriToCache(this@MainActivity, uri, "ra_lookup")
                val computed = f?.let { NativeCore.nativeComputeRaHash(it.absolutePath, rom.platform) }
                f?.delete()
                computed ?: rom.md5
            }
            raGameSessionState.value = RetroAchievementsClient.lookupGameSession(hash)
            raGameLoadingState.value = false
        }
    }

    private fun rescanLibrary(forceRescan: Boolean = false) {
        if (!RomRepository.hasAnyScanSource(this)) {
            NeogeoPrefs.saveCachedRoms(emptyList())
            NeogeoPrefs.saveSgwInstalledMetaMap(emptyMap())
            installedMetaByUriState.value = emptyMap()
            romsState.value = emptyList()
            sgwUpdateCheckJob?.cancel()
            sgwUpdateCheckJob = lifecycleScope.launch { SgwCatalogRepository.recomputeUpdates(emptyList()) }
            isScanningState.value = false
            return
        }
        lifecycleScope.launch {
            isScanningState.value = true
            val scanned = RomRepository.scanFolders(this@MainActivity, forceRescan = forceRescan)
            withContext(Dispatchers.IO) {
                if (!isScanningState.value) NeogeoPrefs.pruneMissingCachedRoms(this@MainActivity) else NeogeoPrefs.getCachedRoms()
            }
            installedMetaByUriState.value = NeogeoPrefs.getSgwInstalledMeta()
            romsState.value = scanned
            isScanningState.value = false
            checkSgwGameUpdates(scanned)
        }
    }

    private fun checkSgwGameUpdates(roms: List<RomEntry>) {
        val cfg = NeogeoPrefs.coreConfigState.value
        if (!cfg.autoCheckGameUpdates && !cfg.sgwDirectPlayEnabled) {
            return
        }
        sgwUpdateCheckJob?.cancel()
        sgwUpdateCheckJob = lifecycleScope.launch {
            if (roms.isEmpty() && !cfg.sgwDirectPlayEnabled) {
                SgwCatalogRepository.recomputeUpdates(emptyList())
            } else {
                SgwCatalogRepository.refreshCatalog(roms, forceRefresh = false)
            }
        }
    }

    private fun sgwPlatformToNative(plat: SgwPlatform): Int = when (plat) {
        SgwPlatform.NEOGEO_MVS -> NativeCore.PLATFORM_NEOGEO_MVS
        SgwPlatform.NEOGEO_AES -> NativeCore.PLATFORM_NEOGEO_AES
        SgwPlatform.NEOGEO_X -> NativeCore.PLATFORM_NEOGEO_X
        SgwPlatform.NEOGEO_CD -> NativeCore.PLATFORM_NEOGEO_CD
        SgwPlatform.NGP -> NativeCore.PLATFORM_NGP
        SgwPlatform.NGPC -> NativeCore.PLATFORM_NGPC
    }

    private fun mergeLocalAndCloudRoms(
        localRoms: List<RomEntry>,
        cloudCatalog: List<SgwGameEntry>,
        directPlayEnabled: Boolean,
    ): List<RomEntry> {
        if (!directPlayEnabled || cloudCatalog.isEmpty()) return localRoms
        val localMd5s = localRoms.mapNotNull { r -> r.md5.trim().lowercase().takeIf { it.length == 32 } }.toHashSet()
        val localKeys = localRoms.map { r ->
            val group = SgwPlatform.fromNativePlatform(r.platform).linkedGroup
            val norm = SgwVersionMatcher.normalizeTitle(r.cleanTitleBeforeYear)
            "$group|$norm"
        }.toHashSet()

        val cloudEntries = ArrayList<RomEntry>(cloudCatalog.size)
        for (entry in cloudCatalog) {
            if (entry.downloadUrl.isBlank()) continue
            val md5 = entry.md5?.trim()?.lowercase().orEmpty()
            if (md5.length == 32 && md5 in localMd5s) continue
            val key = "${entry.platform.linkedGroup}|${entry.normalizedTitle.ifBlank { SgwVersionMatcher.normalizeTitle(entry.title) }}"
            if (key in localKeys) continue
            val ext = when (entry.platform) {
                SgwPlatform.NGP -> "gba"
                SgwPlatform.NEOGEO_CD -> "gbc"
                SgwPlatform.NEOGEO_AES -> "sgb"
                SgwPlatform.NGPC -> "min"
                SgwPlatform.NEOGEO_MVS, SgwPlatform.NEOGEO_X -> "gb"
            }
            val fileName = entry.fileName?.takeIf { it.isNotBlank() } ?: "${entry.title}.$ext"
            cloudEntries.add(
                RomEntry(
                    uriString = "sgw://cloud/${entry.platform.name}/${entry.id}/${entry.translationReleaseId ?: 0}",
                    fileName = fileName,
                    internalTitle = entry.title,
                    platform = sgwPlatformToNative(entry.platform),
                    gameCode = entry.serialId.orEmpty(),
                    region = entry.regions.firstOrNull().orEmpty().ifBlank { "WW" },
                    crc32 = entry.crc?.trim()?.removePrefix("0x")?.toLongOrNull(16) ?: 0L,
                    md5 = md5,
                    romSize = entry.fileSizeBytes,
                    hwFlags = 0,
                    isCloudSgw = true,
                    sgwGameId = entry.id,
                    sgwReleaseId = entry.translationReleaseId ?: 0,
                    sgwDownloadUrl = entry.downloadUrl,
                    sgwFallbackDownloadUrls = (entry.fallbackDownloadUrls + listOfNotNull(entry.fallbackDownloadUrl)).distinct(),
                    sgwCoverUrl = entry.coverUrl,
                    sgwTranslatorTeam = entry.translatorTeam,
                    sgwTranslationVersion = entry.translationVersion,
                    sgwTranslationType = entry.translationType,
                    sgwTranslationProgress = entry.translationProgress,
                    sgwIsStormTeam = entry.isStormTeam,
                )
            )
        }
        return localRoms + cloudEntries
    }

    private fun openStormGamesWorld(openUpdates: Boolean = false, highlightRomUri: String? = null) {
        val intent = Intent(this, StormGamesWorldActivity::class.java).apply {
            if (openUpdates) {
                putExtra(StormGamesWorldActivity.EXTRA_INITIAL_TAB, SgwStoreTab.UPDATES.name)
            }
            if (!highlightRomUri.isNullOrBlank()) {
                putExtra(StormGamesWorldActivity.EXTRA_HIGHLIGHT_ROM_URI, highlightRomUri)
            }
        }
        startActivity(intent)
    }

    private var raBadgeJob: Job? = null

    private fun verifyRaBadges(roms: List<RomEntry>) {
        raBadgeJob?.cancel()
        raBadgeJob = lifecycleScope.launch {
            val (initialConfirmed, toCheck) = withContext(Dispatchers.IO) {
                val cached = NeogeoPrefs.getCachedRaGameIds()
                val confirmed = HashSet<String>()
                for ((hash, id) in cached) {
                    if (id > 0) confirmed.add(hash)
                }
                val missing = roms.map { it.md5.trim().lowercase() }
                    .filter { it.length == 32 && !cached.containsKey(it) }
                    .distinct()
                confirmed.toSet() to missing
            }
            confirmedRaHashesState.value = initialConfirmed
            if (toCheck.isEmpty()) return@launch

            val sem = Semaphore(4)
            val newlyConfirmed = ConcurrentHashMap.newKeySet<String>()
            coroutineScope {
                toCheck.forEach { hash ->
                    launch(Dispatchers.IO) {
                        sem.withPermit {
                            if (RetroAchievementsClient.verifyRomHasAchievements(hash)) {
                                newlyConfirmed.add(hash)
                            }
                        }
                    }
                }
            }
            if (newlyConfirmed.isNotEmpty()) {
                confirmedRaHashesState.value = initialConfirmed + newlyConfirmed
            }
        }
    }

    private fun preloadCovers(roms: List<RomEntry>, useLibretro: Boolean, useRa: Boolean) {
        coverLoadJob?.cancel()
        if (roms.isEmpty()) {
            boxArtMap.clear()
            return
        }

        coverLoadJob = lifecycleScope.launch {
            val (cachedMap, pending) = withContext(Dispatchers.IO) {
                val found = HashMap<String, String>(roms.size)
                val toFetch = ArrayList<RomEntry>()
                for (rom in roms) {
                    val cached = BoxArtRepository.getCachedBoxArtPath(
                        this@MainActivity,
                        rom,
                        allowLibretro = useLibretro,
                        allowRa = useRa,
                    )
                    if (cached != null) {
                        found[rom.uriString] = cached
                    } else if (useLibretro || useRa) {
                        toFetch.add(rom)
                    }
                }
                found to toFetch
            }
            val activeUris = roms.mapTo(HashSet(roms.size)) { it.uriString }
            boxArtMap.keys.toList().forEach { key ->
                if (key !in activeUris) boxArtMap.remove(key)
            }
            if (cachedMap.isNotEmpty()) {
                boxArtMap.putAll(cachedMap)
            }
            if (pending.isEmpty()) return@launch

            val semaphore = Semaphore(6)
            coroutineScope {
                pending.forEach { rom ->
                    launch(Dispatchers.IO) {
                        semaphore.withPermit {
                            val fetched = BoxArtRepository.fetchOrGetBoxArt(
                                this@MainActivity,
                                rom,
                                useLibretro = useLibretro,
                                useRa = useRa,
                            )
                            if (fetched != null) {
                                withContext(Dispatchers.Main) {
                                    boxArtMap[rom.uriString] = fetched
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun openRomFromUri(uri: Uri) {
        runCatching {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }.onFailure {
            runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        lifecycleScope.launch {
            val entry = withContext(Dispatchers.IO) { RomRepository.inspectUri(this@MainActivity, uri) }
            if (entry != null) {
                launchRom(entry)
            } else {
                Toast.makeText(this@MainActivity, getString(R.string.toast_unsupported_rom), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun launchRom(rom: RomEntry) {
        if (rom.isCloudSgw) {
            Toast.makeText(this, getString(R.string.sgw_streaming_toast), Toast.LENGTH_SHORT).show()
        }
        val intent = Intent(this, EmulatorActivity::class.java).apply {
            putExtra(EmulatorActivity.EXTRA_ROM_JSON, json.encodeToString(rom))
        }
        startActivity(intent)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (isSoftwareKeyboardVisible(window?.decorView) && event.keyCode != KeyEvent.KEYCODE_BUTTON_B) {
            return super.dispatchKeyEvent(event)
        }
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_BUTTON_L1 -> if (onCycleFocusBlock?.invoke(-1) == true) return true
                KeyEvent.KEYCODE_BUTTON_R1 -> if (onCycleFocusBlock?.invoke(1) == true) return true
                KeyEvent.KEYCODE_TAB -> if (onCycleFocusBlock?.invoke(if (event.isShiftPressed) -1 else 1) == true) return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent?): Boolean {
        if (isSoftwareKeyboardVisible(window?.decorView)) {
            return super.dispatchGenericMotionEvent(event)
        }
        return super.dispatchGenericMotionEvent(event)
    }

    private fun runManualUpdateCheck() {
        lifecycleScope.launch {
            val cfg = NeogeoPrefs.coreConfigState.value
            when (
                val res = StormUpdateMirrorClient.checkLatestUpdateDetailed(
                    preferredSource = cfg.updateSourcePref,
                    updateChannel = cfg.updateChannel,
                )
            ) {
                is UpdateCheckResult.Available -> {
                    latestUpdateState.value = res.bundle
                    showUpdateDialogState.value = true
                }
                is UpdateCheckResult.UpToDate -> {
                    updateInfoDialogState.value = StormUpdateInfoMode.UP_TO_DATE to null
                }
                is UpdateCheckResult.Error -> {
                    updateInfoDialogState.value = StormUpdateInfoMode.ERROR to res.message
                }
            }
        }
    }

    private fun checkUpdatesOnLaunch() {
        val cfg = NeogeoPrefs.coreConfigState.value
        if (!cfg.autoCheckUpdates) return
        lifecycleScope.launch {
            val res = StormUpdateMirrorClient.checkLatestUpdate(
                preferredSource = cfg.updateSourcePref,
                updateChannel = cfg.updateChannel,
            )
            if (res != null && res.primary.version != NeogeoPrefs.getSkippedUpdateVersion()) {
                latestUpdateState.value = res
                // Automatically pop up the update dialog on launch when a newer release exists!
                showUpdateDialogState.value = true
            }
        }
    }
}
