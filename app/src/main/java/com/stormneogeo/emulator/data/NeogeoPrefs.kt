package com.stormneogeo.emulator.data

import android.app.ActivityManager
import android.content.Context
import java.io.File
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.documentfile.provider.DocumentFile
import android.provider.DocumentsContract
import android.net.Uri
import android.content.SharedPreferences
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.os.LocaleListCompat
import androidx.preference.PreferenceManager
import com.stormneogeo.emulator.model.AppOrientation
import com.stormneogeo.emulator.model.CheatItem
import com.stormneogeo.emulator.model.ConsoleSystem
import com.stormneogeo.emulator.model.CustomControlPos
import com.stormneogeo.emulator.model.NeogeoCoreConfig
import kotlin.math.abs
import com.stormneogeo.emulator.model.OrientationControlsLayout
import com.stormneogeo.emulator.model.OverlayLayoutPreset
import com.stormneogeo.emulator.model.PhysicalAction
import com.stormneogeo.emulator.model.RomEntry
import com.stormneogeo.emulator.model.RomFilter
import com.stormneogeo.emulator.model.RomSortMode
import com.stormneogeo.emulator.model.RomViewMode
import com.stormneogeo.emulator.model.SystemOverlayProfile
import com.stormneogeo.emulator.sgw.SgwInstalledMeta
import com.stormneogeo.emulator.vulkandriver.InstalledVulkanDriver
import kotlinx.serialization.json.Json
import ru.stormgames.neogeo.NativeCore

object NeogeoPrefs {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private lateinit var prefs: SharedPreferences
    private val romCacheLock = Any()
    private val _cachedRomsFlow = MutableStateFlow<List<RomEntry>>(emptyList())
    val cachedRomsFlow: StateFlow<List<RomEntry>> = _cachedRomsFlow.asStateFlow()
    private val _sgwInstalledMetaFlow = MutableStateFlow<Map<String, SgwInstalledMeta>>(emptyMap())
    val sgwInstalledMetaFlow: StateFlow<Map<String, SgwInstalledMeta>> = _sgwInstalledMetaFlow.asStateFlow()

    val autoSkinBezelOrientationState = mutableStateOf(false)
    val coreConfigState = mutableStateOf(NeogeoCoreConfig())
    val mvsSkinState = mutableStateOf("neogeo_mvs_red")
    val cdSkinState = mutableStateOf("neocd_toploader")
    val ngpSkinState = mutableStateOf("ngp_carbon")
    val ngpcSkinState = mutableStateOf("ngpc_ocean_blue")
    val mvsSkinDimmingState = mutableIntStateOf(100)
    val cdSkinDimmingState = mutableIntStateOf(100)
    val ngpSkinDimmingState = mutableIntStateOf(100)
    val ngpcSkinDimmingState = mutableIntStateOf(100)

    val mvsOverlayState = mutableStateOf(defaultOverlayFor(ConsoleSystem.NEOGEO_MVS))
    val cdOverlayState = mutableStateOf(defaultOverlayFor(ConsoleSystem.NEOGEO_CD))
    val ngpOverlayState = mutableStateOf(defaultOverlayFor(ConsoleSystem.NGP))
    val ngpcOverlayState = mutableStateOf(defaultOverlayFor(ConsoleSystem.NGPC))
    val romFoldersState = mutableStateOf<List<String>>(emptyList())
    val raHardcoreState = mutableStateOf(false)
    val installedVulkanDriversState = mutableStateOf<List<InstalledVulkanDriver>>(emptyList())
    val coverCacheGenState = mutableStateOf(0)
    val prefsRevisionState = mutableIntStateOf(0)
    val hiddenPauseTilesState = mutableStateOf<Set<String>>(emptySet())
    val pauseTileOrderState = mutableStateOf<List<String>>(emptyList())
    val activeVirtualPortState = mutableIntStateOf(1)
    val devicePortAssignmentsState = mutableStateOf<Map<String, Int>>(emptyMap())
    private var romFoldersDirty: Boolean = false

    fun consumeRomFoldersDirty(): Boolean {
        val d = romFoldersDirty
        romFoldersDirty = false
        return d
    }

    var detectedTotalRamMb: Long = 4096L
        private set
    var detectedPrimaryAbi: String = "arm64-v8a"
        private set
    var isLowEndDevice: Boolean = false
        private set

    fun defaultOverlayFor(system: ConsoleSystem): SystemOverlayProfile = when (system) {
        ConsoleSystem.NEOGEO_MVS, ConsoleSystem.NEOGEO_AES, ConsoleSystem.NEOGEO_X -> SystemOverlayProfile(
            layoutVersion = 12,
            buttonStyle = "dmg_magenta",
            shaderOverlay = NativeCore.FILTER_NEAREST,
            showShoulders = false,
            portraitControls = OrientationControlsLayout.defaultPortrait(hasShoulders = false),
            landscapeControls = OrientationControlsLayout.defaultLandscape(),
        )
        ConsoleSystem.NEOGEO_CD -> SystemOverlayProfile(
            layoutVersion = 12,
            buttonStyle = "gbc_atomic_purple",
            shaderOverlay = NativeCore.FILTER_NEAREST,
            showShoulders = false,
            portraitControls = OrientationControlsLayout.defaultPortrait(hasShoulders = false),
            landscapeControls = OrientationControlsLayout.defaultLandscape(),
        )
        ConsoleSystem.NGP -> SystemOverlayProfile(
            layoutVersion = 12,
            buttonStyle = "gba_indigo",
            shaderOverlay = NativeCore.FILTER_NEAREST,
            showShoulders = true,
            portraitControls = OrientationControlsLayout.defaultPortrait(hasShoulders = true),
            landscapeControls = OrientationControlsLayout.defaultLandscape(),
        )
        ConsoleSystem.NGPC -> SystemOverlayProfile(
            layoutVersion = 12,
            buttonStyle = "pm_wooper_blue",
            shaderOverlay = NativeCore.FILTER_NEAREST,
            showShoulders = false,
            portraitControls = OrientationControlsLayout.defaultPortrait(hasShoulders = false),
            landscapeControls = OrientationControlsLayout.defaultLandscape(),
        )
    }

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        val appCtx = context.applicationContext
        prefs = PreferenceManager.getDefaultSharedPreferences(appCtx)

        detectDeviceCapabilities(appCtx)
        ensureBundledBiosExtracted(appCtx)

        autoSkinBezelOrientationState.value = prefs.getBoolean("auto_skin_bezel_orientation", false)
        var loaded = loadCoreConfig()
        // Auto-select optimal profile on first run for old vs modern devices
        if (loaded.optimizationProfile < 0) {
            val autoProfile = if (isLowEndDevice) NativeCore.OPT_LITE else NativeCore.OPT_BALANCED
            loaded = if (autoProfile == NativeCore.OPT_LITE) {
                loaded.copy(
                    optimizationProfile = NativeCore.OPT_LITE,
                    rewindBufferMb = 4,
                    rewindInterval = 2,
                    audioInterpMode = NativeCore.INTERP_NEAREST,
                    lcdGhosting = 0,
                    runAheadFrames = 0,
                    resolutionScale = 1,
                )
            } else {
                loaded.copy(optimizationProfile = NativeCore.OPT_BALANCED)
            }
            prefs.edit().putString("core_config_json", json.encodeToString(loaded)).apply()
        }
        // Populate default turnkey BIOS paths if still unconfigured on first run (HLE fallback remains intact if cleared)
        if (!prefs.getBoolean("bios_turnkey_seeded_v1", false)) {
            val biosDir = bundledBiosDir(appCtx)
            fun seed(cur: String, fileName: String): String {
                if (cur.isNotBlank() && java.io.File(cur).isFile) return cur
                val f = java.io.File(biosDir, fileName)
                return if (f.isFile) f.absolutePath else cur
            }
            loaded = loaded.copy(
                biosPrimaryPath = seed(loaded.biosPrimaryPath, "neogeo.zip"),
                biosSecondaryPath = seed(loaded.biosSecondaryPath, "uni-bios.rom"),
                biosHandheldPath = seed(loaded.biosHandheldPath, "neocdz.zip"),
                biosAddonPath = seed(loaded.biosAddonPath, "ngp_bios.bin"),
                biosExtraPath = seed(loaded.biosExtraPath, "ngp_bios.bin"),
            )
            prefs.edit()
                .putString("core_config_json", json.encodeToString(loaded))
                .putBoolean("bios_turnkey_seeded_v1", true)
                .apply()
        }
        // One-time migration: enable informational badges by default (STORM NEOGEO parity)
        if (prefs.getInt("ui_badge_defaults_version", 0) < 2) {
            loaded = loaded.copy(
                showPlatformBadge = false,
                showRegionBadge = true,
                showHardwareBadges = true,
                showRaBadge = true,
            )
            prefs.edit()
                .putString("core_config_json", json.encodeToString(loaded))
                .putInt("ui_badge_defaults_version", 2)
                .apply()
        }
        if (prefs.getInt("ui_cover_defaults_version", 0) < 1) {
            loaded = loaded.copy(showLibretroCovers = true)
            prefs.edit()
                .putString("core_config_json", json.encodeToString(loaded))
                .putInt("ui_cover_defaults_version", 1)
                .apply()
        }
        coreConfigState.value = loaded

        // Apply saved app language immediately
        applyAppLanguage(loaded.appLanguage)

        mvsSkinState.value = prefs.getString("neogeo_mvs_skin", "neogeo_mvs_red") ?: "neogeo_mvs_red"
        cdSkinState.value = prefs.getString("neogeo_cd_skin", "neocd_toploader") ?: "neocd_toploader"
        ngpSkinState.value = prefs.getString("ngp_skin", "ngp_carbon") ?: "ngp_carbon"
        ngpcSkinState.value = prefs.getString("ngpc_skin", "ngpc_ocean_blue") ?: "ngpc_ocean_blue"

        mvsSkinDimmingState.intValue = prefs.getInt("neogeo_mvs_dimming", 100).coerceIn(30, 100)
        cdSkinDimmingState.intValue = prefs.getInt("neogeo_cd_dimming", 100).coerceIn(30, 100)
        ngpSkinDimmingState.intValue = prefs.getInt("ngp_dimming", 100).coerceIn(30, 100)
        ngpcSkinDimmingState.intValue = prefs.getInt("ngpc_dimming", 100).coerceIn(30, 100)

        mvsOverlayState.value = loadOverlayProfile(ConsoleSystem.NEOGEO_MVS)
        cdOverlayState.value = loadOverlayProfile(ConsoleSystem.NEOGEO_CD)
        ngpOverlayState.value = loadOverlayProfile(ConsoleSystem.NGP)
        ngpcOverlayState.value = loadOverlayProfile(ConsoleSystem.NGPC)
        romFoldersState.value = loadRomFolders()
        raHardcoreState.value = prefs.getBoolean("ra_hardcore", false)
        installedVulkanDriversState.value = loadInstalledVulkanDrivers()
        _cachedRomsFlow.value = getCachedRoms()
        _sgwInstalledMetaFlow.value = getSgwInstalledMeta()
        hiddenPauseTilesState.value = loadHiddenPauseTilesInternal()
        pauseTileOrderState.value = loadPauseTileOrderInternal()
        activeVirtualPortState.intValue = prefs.getInt("active_virtual_port", 1).coerceIn(1, 2)
        devicePortAssignmentsState.value = loadDevicePortAssignmentsInternal()
    }

    private fun bundledBiosDir(context: Context): java.io.File =
        java.io.File(context.filesDir, "bios").apply { mkdirs() }

    fun ensureBundledBiosExtracted(context: Context) {
        val dir = bundledBiosDir(context)
        fun walk(assetRel: String) {
            val children = runCatching { context.assets.list(assetRel) }.getOrNull() ?: return
            if (children.isEmpty()) {
                val rel = assetRel.removePrefix("bios/").trimStart('/')
                if (rel.isEmpty()) return
                val dst = java.io.File(dir, rel)
                if (dst.isFile && dst.length() > 0L) return
                dst.parentFile?.mkdirs()
                runCatching {
                    context.assets.open(assetRel).use { input ->
                        dst.outputStream().use { output -> input.copyTo(output) }
                    }
                }
                return
            }
            for (child in children) {
                walk("$assetRel/$child")
            }
        }
        walk("bios")
    }

    private fun detectDeviceCapabilities(context: Context) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo()
        if (am != null) {
            am.getMemoryInfo(mi)
            detectedTotalRamMb = (mi.totalMem / (1024L * 1024L)).coerceAtLeast(512L)
        }
        detectedPrimaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        val profile = runCatching {
            com.stormneogeo.emulator.impl.DevicePerformanceProfiler.inspectDevice(context)
        }.getOrNull()
        val is32BitOnly = Build.SUPPORTED_64_BIT_ABIS.isEmpty()
        isLowEndDevice = profile?.recommendsLiteMode ?: (is32BitOnly || detectedTotalRamMb < 3200L || (am?.isLowRamDevice == true))
    }

    fun applyAppLanguage(tag: String) {
        val locales = if (tag.isBlank() || tag == "system") {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(tag)
        }
        if (AppCompatDelegate.getApplicationLocales() != locales) {
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }

    fun getAppOrientation(): AppOrientation {
        if (!::prefs.isInitialized) return AppOrientation.AUTO
        return AppOrientation.fromPrefValue(coreConfigState.value.appOrientation)
    }

    fun setAppOrientation(orientation: AppOrientation) {
        if (!::prefs.isInitialized) return
        updateCoreConfig { it.copy(appOrientation = orientation.prefValue) }
    }

    fun getEffectiveOptimizationProfile(): Int {
        val p = coreConfigState.value.optimizationProfile
        return if (p in 0..3) p else if (isLowEndDevice) NativeCore.OPT_LITE else NativeCore.OPT_BALANCED
    }

    private fun sanitizeCoreConfig(cfg: NeogeoCoreConfig): NeogeoCoreConfig {
        val allowedStrength = when {
            cfg.depth3dStrength <= 37 -> 25
            cfg.depth3dStrength <= 62 -> 50
            cfg.depth3dStrength <= 87 -> 75
            else -> 100
        }
        return cfg.copy(
            fsrQualityMode = cfg.fsrQualityMode.coerceIn(0, 5),
            depth3dMode = cfg.depth3dMode.coerceIn(0, 3),
            depth3dStrength = allowedStrength,
            turboRateHz = cfg.turboRateHz.coerceIn(5, 30),
            audioStereoPanorama = cfg.audioStereoPanorama.coerceIn(0, 12),
            gamepadDeadzonePercent = cfg.gamepadDeadzonePercent.coerceIn(10, 60),
            rewindSpeedMultiplier = when {
                cfg.rewindSpeedMultiplier <= 0.75f -> 0.5f
                cfg.rewindSpeedMultiplier <= 1.5f -> 1.0f
                cfg.rewindSpeedMultiplier <= 2.5f -> 2.0f
                cfg.rewindSpeedMultiplier <= 3.5f -> 3.0f
                else -> 4.0f
            },
            updateChannel = "stable",
            stormCompilerMode = if (cfg.enableStormCompiler) {
                cfg.stormCompilerMode.coerceIn(NativeCore.COMPILER_COMPATIBILITY, NativeCore.COMPILER_AUTO)
            } else {
                NativeCore.COMPILER_OFF
            },
        )
    }

    fun setAutoSkinBezelOrientation(enabled: Boolean) {
        autoSkinBezelOrientationState.value = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean("auto_skin_bezel_orientation", enabled).apply()
        }
        if (enabled) {
            enableAutoSkinBezelDefaults()
        } else {
            val bezelDisabledKey = "none"
            updateCoreConfig { it.copy(consoleSkinEnabled = false) }
            ConsoleSystem.entries.forEach { sys ->
                val cur = getOverlayProfile(sys)
                if (!cur.bezelStyle.equals(bezelDisabledKey, ignoreCase = true)) {
                    saveOverlayProfile(sys, cur.copy(bezelStyle = bezelDisabledKey))
                }
            }
        }
    }

    private fun enableAutoSkinBezelDefaults() {
        ConsoleSystem.entries.forEach { sys ->
            val cur = getOverlayProfile(sys)
            if (cur.bezelStyle.isBlank() || cur.bezelStyle.equals("none", ignoreCase = true)) {
                saveOverlayProfile(sys, cur.copy(bezelStyle = "hardware_art"))
            }
        }
        updateCoreConfig {
            it.copy(
                consoleSkinEnabled = true,
                aspectMode = if (it.aspectMode == 2) 0 else it.aspectMode,
                depth3dMode = 0,
            )
        }
    }

    fun setConsoleSkinEnabled(enabled: Boolean) {
        if (enabled) {
            if (!autoSkinBezelOrientationState.value) {
                ConsoleSystem.entries.forEach { sys ->
                    val cur = getOverlayProfile(sys)
                    if (!cur.bezelStyle.equals("none", ignoreCase = true)) {
                        saveOverlayProfile(sys, cur.copy(bezelStyle = "none"))
                    }
                }
            }
            updateCoreConfig {
                it.copy(
                    consoleSkinEnabled = true,
                    aspectMode = if (it.aspectMode == 2) 0 else it.aspectMode,
                    depth3dMode = 0,
                )
            }
        } else {
            updateCoreConfig { it.copy(consoleSkinEnabled = false) }
        }
    }

    private fun loadCoreConfig(): NeogeoCoreConfig {
        val raw = prefs.getString("core_config_json", null)
        if (!raw.isNullOrBlank()) {
            runCatching { return sanitizeCoreConfig(json.decodeFromString<NeogeoCoreConfig>(raw)) }
        }
        return NeogeoCoreConfig()
    }

    fun updateCoreConfig(transform: (NeogeoCoreConfig) -> NeogeoCoreConfig) {
        val next = sanitizeCoreConfig(transform(coreConfigState.value))
        coreConfigState.value = next
        prefs.edit().putString("core_config_json", json.encodeToString(next)).commit()
        prefsRevisionState.intValue++
    }

    fun getSkinKey(system: ConsoleSystem): String = when (system) {
        ConsoleSystem.NEOGEO_MVS, ConsoleSystem.NEOGEO_AES, ConsoleSystem.NEOGEO_X -> mvsSkinState.value
        ConsoleSystem.NEOGEO_CD -> cdSkinState.value
        ConsoleSystem.NGP -> ngpSkinState.value
        ConsoleSystem.NGPC -> ngpcSkinState.value
    }

    fun setSkinKey(system: ConsoleSystem, key: String) {
        when (system) {
            ConsoleSystem.NEOGEO_MVS, ConsoleSystem.NEOGEO_AES, ConsoleSystem.NEOGEO_X -> {
                mvsSkinState.value = key
                prefs.edit().putString("neogeo_mvs_skin", key).apply()
            }
            ConsoleSystem.NEOGEO_CD -> {
                cdSkinState.value = key
                prefs.edit().putString("neogeo_cd_skin", key).apply()
            }
            ConsoleSystem.NGP -> {
                ngpSkinState.value = key
                prefs.edit().putString("ngp_skin", key).apply()
            }
            ConsoleSystem.NGPC -> {
                ngpcSkinState.value = key
                prefs.edit().putString("ngpc_skin", key).apply()
            }
        }
    }

    fun getSkinDimming(system: ConsoleSystem): Int = when (system) {
        ConsoleSystem.NEOGEO_MVS, ConsoleSystem.NEOGEO_AES, ConsoleSystem.NEOGEO_X -> mvsSkinDimmingState.intValue
        ConsoleSystem.NEOGEO_CD -> cdSkinDimmingState.intValue
        ConsoleSystem.NGP -> ngpSkinDimmingState.intValue
        ConsoleSystem.NGPC -> ngpcSkinDimmingState.intValue
    }

    fun setSkinDimming(system: ConsoleSystem, percent: Int) {
        val clamped = percent.coerceIn(30, 100)
        when (system) {
            ConsoleSystem.NEOGEO_MVS, ConsoleSystem.NEOGEO_AES, ConsoleSystem.NEOGEO_X -> {
                mvsSkinDimmingState.intValue = clamped
                prefs.edit().putInt("neogeo_mvs_dimming", clamped).apply()
            }
            ConsoleSystem.NEOGEO_CD -> {
                cdSkinDimmingState.intValue = clamped
                prefs.edit().putInt("neogeo_cd_dimming", clamped).apply()
            }
            ConsoleSystem.NGP -> {
                ngpSkinDimmingState.intValue = clamped
                prefs.edit().putInt("ngp_dimming", clamped).apply()
            }
            ConsoleSystem.NGPC -> {
                ngpcSkinDimmingState.intValue = clamped
                prefs.edit().putInt("ngpc_dimming", clamped).apply()
            }
        }
    }

    private fun overlayPrefKey(system: ConsoleSystem): String = when (system) {
        ConsoleSystem.NEOGEO_MVS, ConsoleSystem.NEOGEO_AES, ConsoleSystem.NEOGEO_X -> "gb_overlay_profile_v1"
        ConsoleSystem.NEOGEO_CD -> "gbc_overlay_profile_v1"
        ConsoleSystem.NGP -> "gba_overlay_profile_v1"
        ConsoleSystem.NGPC -> "pm_overlay_profile_v1"
    }

    fun loadOverlayProfile(system: ConsoleSystem): SystemOverlayProfile {
        val raw = prefs.getString(overlayPrefKey(system), null)
        if (!raw.isNullOrBlank()) {
            val decoded = runCatching { json.decodeFromString<SystemOverlayProfile>(raw) }.getOrNull()
            if (decoded != null) {
                if (decoded.layoutVersion < 12) {
                    val hasLR = system != ConsoleSystem.NGPC && (decoded.showShoulders || system == ConsoleSystem.NGP)
                    val baseMigrated = if (decoded.layoutVersion >= 9) {
                        decoded.copy(layoutVersion = 12, showTurboButtons = false)
                    } else if (decoded.layoutVersion < 6) {
                        val isCustom = decoded.layoutPreset.equals(OverlayLayoutPreset.CUSTOM.key, ignoreCase = true)
                        val nextPortraitScreen = if (!decoded.portraitScreen.useCustom) {
                            decoded.portraitScreen.copy(centerY = 0.30f, widthFraction = 0.94f, heightFraction = 0.43f)
                        } else {
                            decoded.portraitScreen
                        }
                        val nextLandscapeScreen = if (!decoded.landscapeScreen.useCustom) {
                            decoded.landscapeScreen.copy(widthFraction = 1.0f, heightFraction = 1.0f)
                        } else {
                            decoded.landscapeScreen
                        }
                        if (decoded.layoutVersion < 2 || !isCustom) {
                            decoded.copy(
                                layoutVersion = 12,
                                showShoulders = hasLR,
                                abSpacingPercent = 132,
                                portraitScreen = nextPortraitScreen,
                                landscapeScreen = nextLandscapeScreen,
                                portraitControls = OrientationControlsLayout.defaultPortrait(hasShoulders = hasLR),
                                landscapeControls = OrientationControlsLayout.defaultLandscape(),
                            )
                        } else {
                            val ls = decoded.landscapeControls
                            val oldMenu = ls.menuBtnPos
                            val nextLandscape = if (oldMenu.xFraction in 0.42f..0.58f && oldMenu.yFraction < 0.14f) {
                                fun collides(a: CustomControlPos, b: CustomControlPos): Boolean =
                                    abs(a.xFraction - b.xFraction) < 0.055f && abs(a.yFraction - b.yFraction) < 0.065f

                                val newMenu = oldMenu.copy(xFraction = 0.050f, yFraction = 0.105f)
                                val newRewind = if (collides(ls.rewindBtnPos, newMenu)) {
                                    ls.rewindBtnPos.copy(xFraction = 0.112f, yFraction = 0.105f)
                                } else {
                                    ls.rewindBtnPos
                                }
                                val newFf = if (collides(ls.fastForwardBtnPos, newMenu) || collides(ls.fastForwardBtnPos, newRewind)) {
                                    ls.fastForwardBtnPos.copy(xFraction = 0.174f, yFraction = 0.105f)
                                } else {
                                    ls.fastForwardBtnPos
                                }
                                ls.copy(
                                    menuBtnPos = newMenu,
                                    rewindBtnPos = newRewind,
                                    fastForwardBtnPos = newFf,
                                )
                            } else {
                                ls
                            }
                            decoded.copy(
                                layoutVersion = 12,
                                showShoulders = hasLR,
                                portraitScreen = nextPortraitScreen,
                                landscapeScreen = nextLandscapeScreen,
                                landscapeControls = nextLandscape,
                            )
                        }
                    } else if (system == ConsoleSystem.NGPC && !decoded.layoutPreset.equals(OverlayLayoutPreset.CUSTOM.key, ignoreCase = true)) {
                        decoded.copy(
                            layoutVersion = 12,
                            showShoulders = false,
                            portraitControls = OrientationControlsLayout.defaultPortrait(hasShoulders = false),
                            landscapeControls = OrientationControlsLayout.defaultLandscape(),
                        )
                    } else {
                        decoded.copy(
                            layoutVersion = 12,
                            showShoulders = hasLR,
                            portraitControls = decoded.portraitControls.copy(
                                rewindBtnPos = CustomControlPos(0.090f, 0.048f, 1.0f),
                                fastForwardBtnPos = CustomControlPos(0.254f, 0.048f, 1.0f),
                                menuBtnPos = CustomControlPos(0.418f, 0.048f, 1.0f),
                                quickSaveBtnPos = CustomControlPos(0.582f, 0.048f, 1.0f),
                                quickLoadBtnPos = CustomControlPos(0.746f, 0.048f, 1.0f),
                                screenshotBtnPos = CustomControlPos(0.910f, 0.048f, 1.0f),
                            ),
                            landscapeControls = decoded.landscapeControls.copy(
                                menuBtnPos = CustomControlPos(0.046f, 0.105f, 1.0f),
                                rewindBtnPos = CustomControlPos(0.105f, 0.105f, 1.0f),
                                fastForwardBtnPos = CustomControlPos(0.164f, 0.105f, 1.0f),
                                quickSaveBtnPos = CustomControlPos(0.836f, 0.105f, 1.0f),
                                quickLoadBtnPos = CustomControlPos(0.895f, 0.105f, 1.0f),
                                screenshotBtnPos = CustomControlPos(0.954f, 0.105f, 1.0f),
                            ),
                        )
                    }

                    val migrated = baseMigrated.copy(layoutVersion = 12, showTurboButtons = false)
                    prefs.edit().putString(overlayPrefKey(system), json.encodeToString(migrated)).apply()
                    return migrated
                }
                return decoded
            }
        }
        return defaultOverlayFor(system)
    }

    fun getOverlayProfile(system: ConsoleSystem): SystemOverlayProfile = when (system) {
        ConsoleSystem.NEOGEO_MVS, ConsoleSystem.NEOGEO_AES, ConsoleSystem.NEOGEO_X -> mvsOverlayState.value
        ConsoleSystem.NEOGEO_CD -> cdOverlayState.value
        ConsoleSystem.NGP -> ngpOverlayState.value
        ConsoleSystem.NGPC -> ngpcOverlayState.value
    }

    fun saveOverlayProfile(system: ConsoleSystem, profile: SystemOverlayProfile) {
        when (system) {
            ConsoleSystem.NEOGEO_MVS, ConsoleSystem.NEOGEO_AES, ConsoleSystem.NEOGEO_X -> mvsOverlayState.value = profile
            ConsoleSystem.NEOGEO_CD -> cdOverlayState.value = profile
            ConsoleSystem.NGP -> ngpOverlayState.value = profile
            ConsoleSystem.NGPC -> ngpcOverlayState.value = profile
        }
        prefs.edit().putString(overlayPrefKey(system), json.encodeToString(profile)).apply()
        prefsRevisionState.intValue++
    }

    fun updateOverlayProfile(system: ConsoleSystem, transform: (SystemOverlayProfile) -> SystemOverlayProfile) {
        val next = transform(getOverlayProfile(system))
        if (!autoSkinBezelOrientationState.value && !next.bezelStyle.equals("none", ignoreCase = true) && coreConfigState.value.consoleSkinEnabled) {
            updateCoreConfig { it.copy(consoleSkinEnabled = false) }
        }
        val supportedModes = system.supportedLeftControlModes()
        val syncedMode = if (next.leftControlMode != getOverlayProfile(system).leftControlMode) {
            next.leftControlMode.coerceIn(0, 2)
        } else if (next.useAnalogStick != getOverlayProfile(system).useAnalogStick) {
            if (next.useAnalogStick) 1 else 0
        } else {
            next.leftControlMode.coerceIn(0, 2)
        }.let { m -> if (m in supportedModes) m else supportedModes.first() }
        val finalProfile = next.copy(
            leftControlMode = syncedMode,
            useAnalogStick = syncedMode != 0,
        )
        saveOverlayProfile(system, finalProfile)
    }

    fun resetAllSettings() {
        val defaultCfg = sanitizeCoreConfig(
            NeogeoCoreConfig(
                optimizationProfile = if (isLowEndDevice) NativeCore.OPT_LITE else NativeCore.OPT_BALANCED,
            ),
        )
        coreConfigState.value = defaultCfg
        prefs.edit().putString("core_config_json", json.encodeToString(defaultCfg)).apply()

        setSkinKey(ConsoleSystem.NEOGEO_MVS, "dmg_classic")
        setSkinKey(ConsoleSystem.NEOGEO_CD, "gbc_atomic_purple")
        setSkinKey(ConsoleSystem.NGP, "gba_indigo")
        setSkinKey(ConsoleSystem.NGPC, "pm_wooper_blue")
        ConsoleSystem.entries.forEach { sys ->
            setSkinDimming(sys, 100)
            saveOverlayProfile(sys, defaultOverlayFor(sys))
        }
        resetKeyMappings()
        setHiddenPauseTiles(emptySet())
        setActiveQuickSlot(1)
        setAutoSkinBezelOrientation(false)
        applyAppLanguage(defaultCfg.appLanguage)
    }

    private fun loadRomFolders(): List<String> {
        val raw = prefs.getString("rom_folder_uris_json", null)
        if (!raw.isNullOrBlank()) {
            val parsed = runCatching { json.decodeFromString<List<String>>(raw) }.getOrNull()
            if (parsed != null) {
                return parsed.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            }
        }
        val legacy = prefs.getStringSet("rom_folder_uris", null)
        if (!legacy.isNullOrEmpty()) {
            val migrated = legacy.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            saveRomFolders(migrated)
            return migrated
        }
        return emptyList()
    }

    private fun saveRomFolders(list: List<String>) {
        val clean = list.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        prefs.edit()
            .putString("rom_folder_uris_json", json.encodeToString(clean))
            .putStringSet("rom_folder_uris", HashSet(clean))
            .apply()
    }

    fun getRomFolders(): Set<String> = romFoldersState.value.toSet()

    fun getRomFoldersList(): List<String> = romFoldersState.value

    fun addRomFolder(uriString: String) {
        val trimmed = uriString.trim()
        if (trimmed.isBlank()) return
        val current = romFoldersState.value
        if (trimmed in current) return
        val next = current + trimmed
        saveRomFolders(next)
        romFoldersState.value = next
        romFoldersDirty = true
    }

    fun removeRomFolder(uriString: String) {
        val current = romFoldersState.value
        if (uriString !in current) return
        val next = current.filterNot { it == uriString }
        saveRomFolders(next)
        romFoldersState.value = next
        romFoldersDirty = true
    }

    private val ALLOWED_ROM_EXTS = setOf("neo", "chd", "cue", "iso", "ngp", "ngc", "ngpc", "npc", "zip", "7z")

    fun getCachedRoms(): List<RomEntry> {
        if (!::prefs.isInitialized) return emptyList()
        synchronized(romCacheLock) {
            val raw = prefs.getString("cached_roms_json", null) ?: return emptyList()
            val decoded = runCatching { json.decodeFromString<List<RomEntry>>(raw) }.getOrDefault(emptyList())
            val filtered = decoded.filter { entry ->
                val ext = entry.fileName.substringAfterLast('.', "").lowercase()
                ext.isEmpty() || ext in ALLOWED_ROM_EXTS
            }
            if (filtered.size != decoded.size) {
                prefs.edit().putString("cached_roms_json", json.encodeToString(filtered)).apply()
            }
            return filtered
        }
    }

    fun saveCachedRoms(roms: List<RomEntry>) {
        if (!::prefs.isInitialized) return
        val localOnly = roms.filterNot { it.isCloudSgw }
        synchronized(romCacheLock) {
            prefs.edit().putString("cached_roms_json", json.encodeToString(localOnly)).apply()
            _cachedRomsFlow.value = localOnly
        }
    }

    fun pruneMissingCachedRoms(context: Context): List<RomEntry> {
        if (!::prefs.isInitialized) return emptyList()
        val cached = getCachedRoms()
        val meta = getSgwInstalledMeta()
        val existingRoms = cached.filter { doesRomExistOnDisk(context, it.uriString) }
        if (existingRoms.size != cached.size) {
            saveCachedRoms(existingRoms)
        }
        val existingUris = existingRoms.mapTo(HashSet(existingRoms.size)) { it.uriString }
        val staleMetaKeys = meta.keys.filter { key ->
            key !in existingUris && !doesRomExistOnDisk(context, key)
        }
        if (staleMetaKeys.isNotEmpty()) {
            val cleaned = meta.toMutableMap()
            staleMetaKeys.forEach { cleaned.remove(it) }
            saveSgwInstalledMetaMap(cleaned)
        }
        return existingRoms
    }

    private fun doesRomExistOnDisk(context: Context, uriStr: String): Boolean {
        if (uriStr.isBlank()) return false
        if (uriStr.startsWith("sgw://")) return false
        val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: return false
        val scheme = uri.scheme
        if (scheme == null || scheme == "file") {
            val path = uri.path ?: uriStr
            val f = File(path)
            return f.exists() && f.isFile && f.length() > 0L
        }
        val docExists = runCatching {
            DocumentFile.fromSingleUri(context, uri)?.let { it.exists() && it.isFile }
        }.getOrNull()
        if (docExists == true) return true
        val fdExists = runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize > 0L } ?: false
        }.getOrDefault(false)
        if (fdExists) return true
        if (scheme == "content" && uri.authority == "com.android.externalstorage.documents") {
            val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
            if (docId != null && docId.contains(':')) {
                val volId = docId.substringBefore(':')
                val rel = docId.substringAfter(':').trimStart('/')
                val basePath = com.stormneogeo.emulator.utils.RemovableStorageHelper.getRemovableStoragePath(context, volId)
                if (!basePath.isNullOrBlank()) {
                    val f = File(basePath, rel)
                    return f.exists() && f.isFile && f.length() > 0L
                }
            }
        }
        return false
    }

    // Persistent cache mapping MD5/RA hash -> RA GameID (0 = verified no RA set, >0 = verified RA set)
    fun getCachedRaGameIds(): MutableMap<String, Int> {
        val raw = prefs.getString("ra_hash_gameid_cache_v1", null) ?: return mutableMapOf()
        return runCatching { json.decodeFromString<Map<String, Int>>(raw).toMutableMap() }.getOrDefault(mutableMapOf())
    }

    fun saveCachedRaGameIds(map: Map<String, Int>) {
        prefs.edit().putString("ra_hash_gameid_cache_v1", json.encodeToString(map)).apply()
    }

    fun getCheatsForRom(romKey: String): List<CheatItem> {
        val raw = prefs.getString("cheats_$romKey", null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<CheatItem>>(raw) }.getOrDefault(emptyList())
    }

    fun saveCheatsForRom(romKey: String, cheats: List<CheatItem>) {
        prefs.edit().putString("cheats_$romKey", json.encodeToString(cheats)).apply()
    }

    fun getRomFilter(): RomFilter {
        val name = prefs.getString("rom_filter", RomFilter.ALL.name) ?: RomFilter.ALL.name
        return runCatching { RomFilter.fromString(name) }.getOrDefault(RomFilter.ALL)
    }

    fun setRomFilter(filter: RomFilter) {
        prefs.edit().putString("rom_filter", filter.name).apply()
    }

    fun getRomSortMode(): RomSortMode {
        val name = prefs.getString("rom_sort_mode", RomSortMode.TITLE.name) ?: RomSortMode.TITLE.name
        return runCatching { RomSortMode.valueOf(name) }.getOrDefault(RomSortMode.TITLE)
    }

    fun setRomSortMode(mode: RomSortMode) {
        prefs.edit().putString("rom_sort_mode", mode.name).apply()
    }

    fun getRomViewMode(): RomViewMode {
        val name = prefs.getString("rom_view_mode", RomViewMode.LIST.name) ?: RomViewMode.LIST.name
        return runCatching { RomViewMode.valueOf(name) }.getOrDefault(RomViewMode.LIST)
    }

    fun setRomViewMode(mode: RomViewMode) {
        prefs.edit().putString("rom_view_mode", mode.name).apply()
    }

    private fun keyPrefName(action: PhysicalAction, player: Int): String =
        if (player == 2) "key_map_p2_${action.name}" else "key_map_${action.name}"

    fun getKeyCodeForAction(action: PhysicalAction, player: Int = 1): Int =
        prefs.getInt(keyPrefName(action, player), if (player == 2) 0 else action.defaultKeyCode)

    fun setKeyCodeForAction(action: PhysicalAction, keyCode: Int, player: Int = 1) {
        prefs.edit().putInt(keyPrefName(action, player), keyCode).apply()
        prefsRevisionState.intValue++
    }

    fun clearKeyCodeForAction(action: PhysicalAction, player: Int = 1) {
        prefs.edit().putInt(keyPrefName(action, player), 0).apply()
        prefsRevisionState.intValue++
    }

    fun clearAllKeyMappings(player: Int = 1) {
        val edit = prefs.edit()
        PhysicalAction.entries.forEach { edit.putInt(keyPrefName(it, player), 0) }
        edit.apply()
        prefsRevisionState.intValue++
    }

    fun resetKeyMappings(player: Int = 1) {
        val edit = prefs.edit()
        PhysicalAction.entries.forEach { edit.remove(keyPrefName(it, player)) }
        edit.apply()
        prefsRevisionState.intValue++
    }

    fun swapPlayerKeyMappings() {
        val edit = prefs.edit()
        PhysicalAction.entries.forEach { action ->
            val p1 = getKeyCodeForAction(action, 1)
            val p2 = getKeyCodeForAction(action, 2)
            edit.putInt(keyPrefName(action, 1), p2)
            edit.putInt(keyPrefName(action, 2), p1)
        }
        edit.apply()
        swapDevicePortAssignments()
        prefsRevisionState.intValue++
    }

    fun setActiveVirtualPort(port: Int) {
        val clamped = port.coerceIn(1, 2)
        activeVirtualPortState.intValue = clamped
        prefs.edit().putInt("active_virtual_port", clamped).apply()
        prefsRevisionState.intValue++
    }

    private fun loadDevicePortAssignmentsInternal(): Map<String, Int> {
        val raw = prefs.getString("device_port_assignments_json", null) ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, Int>>(raw) }.getOrDefault(emptyMap())
    }

    fun getDevicePortAssignment(deviceKey: String): Int? =
        devicePortAssignmentsState.value[deviceKey]?.takeIf { it == 1 || it == 2 }

    fun setDevicePortAssignment(deviceKey: String, port: Int) {
        val p = port.coerceIn(1, 2)
        val next = devicePortAssignmentsState.value.toMutableMap()
        next[deviceKey] = p
        devicePortAssignmentsState.value = next
        prefs.edit().putString("device_port_assignments_json", json.encodeToString(next)).apply()
        prefsRevisionState.intValue++
    }

    fun swapDevicePortAssignments() {
        val cur = devicePortAssignmentsState.value
        if (cur.isEmpty()) return
        val next = cur.mapValues { (_, p) -> if (p == 2) 1 else 2 }
        devicePortAssignmentsState.value = next
        prefs.edit().putString("device_port_assignments_json", json.encodeToString(next)).apply()
    }

    // --- Pause Menu Tile Customization (STORM NEOGEO parity, reactive JSON + StringSet backed) ---
    private fun loadHiddenPauseTilesInternal(): Set<String> {
        val rawJson = prefs.getString("pause_menu_hidden_tiles_json", null)
        if (!rawJson.isNullOrBlank()) {
            runCatching { return json.decodeFromString<List<String>>(rawJson).toSet() }
        }
        return (prefs.getStringSet("pause_menu_hidden_tiles", emptySet()) ?: emptySet()).toSet()
    }

    fun getHiddenPauseTiles(): Set<String> = hiddenPauseTilesState.value.ifEmpty { loadHiddenPauseTilesInternal() }

    fun setHiddenPauseTiles(keys: Set<String>) {
        val immutable = keys.filter { it != "settings" }.toSet()
        hiddenPauseTilesState.value = immutable
        prefs.edit()
            .putStringSet("pause_menu_hidden_tiles", HashSet(immutable))
            .putString("pause_menu_hidden_tiles_json", json.encodeToString(immutable.toList()))
            .apply()
        prefsRevisionState.intValue++
    }

    private fun loadPauseTileOrderInternal(): List<String> {
        val raw = prefs.getString("pause_tile_order_json", null)
        if (!raw.isNullOrBlank()) {
            runCatching { return json.decodeFromString<List<String>>(raw) }
        }
        return emptyList()
    }

    fun setPauseTileOrder(order: List<String>) {
        val clean = order.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        pauseTileOrderState.value = clean
        prefs.edit().putString("pause_tile_order_json", json.encodeToString(clean)).apply()
        prefsRevisionState.intValue++
    }
    fun getActiveQuickSlot(): Int = prefs.getInt("active_quick_slot", 1).coerceIn(1, 10)
    fun setActiveQuickSlot(slot: Int) {
        prefs.edit().putInt("active_quick_slot", slot.coerceIn(1, 10)).apply()
    }

    // --- RetroAchievements full settings (STORM NEOGEO parity) ---
    fun getRaUsername(): String = prefs.getString("ra_username", "") ?: ""
    fun getRaToken(): String = prefs.getString("ra_token", "") ?: ""
    fun isRaEnabled(): Boolean = prefs.getBoolean("ra_enabled", true)
    fun isRaHardcore(): Boolean = prefs.getBoolean("ra_hardcore", false)
    fun isRaRichPresence(): Boolean = prefs.getBoolean("ra_rich_presence", true)
    fun isRaEncore(): Boolean = prefs.getBoolean("ra_encore", false)
    fun isRaUnofficial(): Boolean = prefs.getBoolean("ra_unofficial", false)
    fun isRaNotifications(): Boolean = prefs.getBoolean("ra_notifications", true)
    fun isRaOfflineSoftcore(): Boolean = prefs.getBoolean("ra_offline_softcore", true)
    fun isRaChallengeIndicators(): Boolean = prefs.getBoolean("ra_challenge_indicators", true)
    fun isRaProgressIndicators(): Boolean = prefs.getBoolean("ra_progress_indicators", true)
    fun isRaLeaderboardIndicators(): Boolean = prefs.getBoolean("ra_leaderboard_indicators", true)
    fun isLeaderboardPopupsEnabled(): Boolean = isRaLeaderboardIndicators()
    fun getRaNotifPosition(): String = prefs.getString("ra_notif_position", "top") ?: "top"
    fun getRaNotifStyle(): String = prefs.getString("ra_notif_style", "detailed") ?: "detailed"
    fun getRaNotifSound(): String = prefs.getString("ra_notif_sound", "chime") ?: "chime"
    fun getRaPendingQueueCount(): Int {
        val raw = getRaPendingQueueJson()
        return runCatching { org.json.JSONArray(raw).length() }.getOrDefault(0)
    }
    fun getRaPoints(): Int = prefs.getInt("ra_points", 0)
    fun getRaSoftcorePoints(): Int = prefs.getInt("ra_softcore_points", 0)
    fun getRaRank(): Int = prefs.getInt("ra_rank", 0)
    fun getRaMotto(): String = prefs.getString("ra_motto", "") ?: ""

    fun setRaCredentials(username: String, token: String) {
        prefs.edit().putString("ra_username", username).putString("ra_token", token).apply()
    }
    fun setRaProfileStats(points: Int, softcorePoints: Int, rank: Int, motto: String) {
        prefs.edit()
            .putInt("ra_points", points)
            .putInt("ra_softcore_points", softcorePoints)
            .putInt("ra_rank", rank)
            .putString("ra_motto", motto)
            .apply()
    }
    fun setRaEnabled(v: Boolean) { prefs.edit().putBoolean("ra_enabled", v).apply() }
    fun setRaHardcore(v: Boolean) {
        raHardcoreState.value = v
        prefs.edit().putBoolean("ra_hardcore", v).apply()
    }
    fun setRaRichPresence(v: Boolean) { prefs.edit().putBoolean("ra_rich_presence", v).apply() }
    fun setRaEncore(v: Boolean) { prefs.edit().putBoolean("ra_encore", v).apply() }
    fun setRaUnofficial(v: Boolean) { prefs.edit().putBoolean("ra_unofficial", v).apply() }
    fun setRaNotifications(v: Boolean) { prefs.edit().putBoolean("ra_notifications", v).apply() }
    fun setRaOfflineSoftcore(v: Boolean) { prefs.edit().putBoolean("ra_offline_softcore", v).apply() }
    fun setRaChallengeIndicators(v: Boolean) { prefs.edit().putBoolean("ra_challenge_indicators", v).apply() }
    fun setRaProgressIndicators(v: Boolean) { prefs.edit().putBoolean("ra_progress_indicators", v).apply() }
    fun setRaLeaderboardIndicators(v: Boolean) { prefs.edit().putBoolean("ra_leaderboard_indicators", v).apply() }
    fun setLeaderboardPopupsEnabled(v: Boolean) { setRaLeaderboardIndicators(v) }
    fun setRaNotifPosition(v: String) { prefs.edit().putString("ra_notif_position", v).apply() }
    fun setRaNotifStyle(v: String) { prefs.edit().putString("ra_notif_style", v).apply() }
    fun setRaNotifSound(v: String) { prefs.edit().putString("ra_notif_sound", v).apply() }

    fun getRaPendingQueueJson(): String {
        return try {
            prefs.getString("ra_pending_queue", "[]")?.takeIf { it.isNotBlank() } ?: "[]"
        } catch (_: ClassCastException) {
            // Migrate legacy StringSet queue to JSON array format
            val legacy = runCatching { prefs.getStringSet("ra_pending_queue", emptySet()) }.getOrNull().orEmpty()
            val arr = org.json.JSONArray()
            for (item in legacy) {
                val id = item.toIntOrNull() ?: continue
                arr.put(org.json.JSONObject().apply {
                    put("kind", "achievement")
                    put("id", id)
                    put("hardcore", false)
                    put("score", 0)
                    put("hash", "")
                    put("timestamp", System.currentTimeMillis())
                })
            }
            val migrated = arr.toString()
            prefs.edit().remove("ra_pending_queue").putString("ra_pending_queue", migrated).apply()
            migrated
        }
    }

    fun saveRaPendingQueueJson(jsonArrayStr: String) {
        prefs.edit().putString("ra_pending_queue", jsonArrayStr).apply()
    }

    fun clearRaPendingQueue() { prefs.edit().remove("ra_pending_queue").apply() }

    fun clearRaAccount() {
        prefs.edit()
            .remove("ra_username")
            .remove("ra_token")
            .remove("ra_points")
            .remove("ra_softcore_points")
            .remove("ra_rank")
            .remove("ra_motto")
            .apply()
    }

    fun getSkippedUpdateVersion(): String = prefs.getString("skipped_update_version", "") ?: ""
    fun setSkippedUpdateVersion(ver: String) {
        prefs.edit().putString("skipped_update_version", ver).apply()
    }

    fun getSgwInstalledMeta(): Map<String, SgwInstalledMeta> {
        if (!::prefs.isInitialized) return emptyMap()
        synchronized(romCacheLock) {
            val raw = prefs.getString("sgw_installed_meta_v1", null) ?: return emptyMap()
            return runCatching { json.decodeFromString<Map<String, SgwInstalledMeta>>(raw) }.getOrDefault(emptyMap())
        }
    }

    fun putSgwInstalledMeta(meta: SgwInstalledMeta) {
        saveSgwInstalledMeta(meta)
    }

    fun saveSgwInstalledMeta(meta: SgwInstalledMeta) {
        if (!::prefs.isInitialized) return
        synchronized(romCacheLock) {
            val map = getSgwInstalledMeta().toMutableMap()
            map[meta.uriString] = meta
            prefs.edit().putString("sgw_installed_meta_v1", json.encodeToString(map)).apply()
            _sgwInstalledMetaFlow.value = map.toMap()
        }
    }

    fun saveSgwInstalledMetaMap(map: Map<String, SgwInstalledMeta>) {
        if (!::prefs.isInitialized) return
        synchronized(romCacheLock) {
            val copy = map.toMap()
            prefs.edit().putString("sgw_installed_meta_v1", json.encodeToString(copy)).apply()
            _sgwInstalledMetaFlow.value = copy
        }
    }

    fun removeSgwInstalledMeta(uriString: String) {
        if (!::prefs.isInitialized) return
        synchronized(romCacheLock) {
            val map = getSgwInstalledMeta().toMutableMap()
            if (map.remove(uriString) != null) {
                prefs.edit().putString("sgw_installed_meta_v1", json.encodeToString(map)).apply()
                _sgwInstalledMetaFlow.value = map.toMap()
            }
        }
    }

    private fun loadInstalledVulkanDrivers(): List<InstalledVulkanDriver> {
        val raw = prefs.getString("installed_vulkan_drivers", null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<InstalledVulkanDriver>>(raw) }
            .getOrDefault(emptyList())
            .filter { java.io.File(it.soPath).isFile }
    }

    fun getInstalledVulkanDrivers(): List<InstalledVulkanDriver> {
        if (!::prefs.isInitialized) return emptyList()
        return installedVulkanDriversState.value
    }

    fun saveInstalledVulkanDrivers(drivers: List<InstalledVulkanDriver>) {
        installedVulkanDriversState.value = drivers
        prefs.edit().putString("installed_vulkan_drivers", json.encodeToString(drivers)).commit()
    }

    fun getFsrSharpness(): Int = coreConfigState.value.fsrSharpness.coerceIn(0, 100)
    fun getFsrQualityMode(): Int = coreConfigState.value.fsrQualityMode.coerceIn(0, 5)
    fun isFrameGenerationEnabled(): Boolean = coreConfigState.value.frameGenerationEnabled

    fun exportAllPrefsJson(): String = buildString {
        appendLine("{")
        appendLine("  \"mvsSkin\": \"${mvsSkinState.value}\",")
        appendLine("  \"cdSkin\": \"${cdSkinState.value}\",")
        appendLine("  \"ngpSkin\": \"${ngpSkinState.value}\",")
        appendLine("  \"ngpcSkin\": \"${ngpcSkinState.value}\",")
        appendLine("  \"coreConfig\": ${json.encodeToString(coreConfigState.value)},")
        appendLine("  \"mvsOverlay\": ${json.encodeToString(mvsOverlayState.value)},")
        appendLine("  \"cdOverlay\": ${json.encodeToString(cdOverlayState.value)},")
        appendLine("  \"ngpOverlay\": ${json.encodeToString(ngpOverlayState.value)},")
        appendLine("  \"ngpcOverlay\": ${json.encodeToString(ngpcOverlayState.value)}")
        append("}")
    }
}
