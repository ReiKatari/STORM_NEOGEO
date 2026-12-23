package com.stormneogeo.emulator.model

import kotlinx.serialization.Serializable
import ru.stormgames.neogeo.NativeCore

enum class ConsoleSystem(
    val id: Int,
    val label: String,
    val fullName: String,
    val linkedGroup: String,
) {
    NEOGEO_MVS(1, "SNK Neo Geo MVS", "SNK Neo Geo MVS", "neogeo_family"),
    NEOGEO_AES(4, "SNK Neo Geo AES", "SNK Neo Geo AES", "neogeo_family"),
    NEOGEO_X(6, "SNK Neo Geo X", "SNK Neo Geo X", "neogeo_family"),
    NEOGEO_CD(2, "SNK Neo Geo CD", "SNK Neo Geo CD", "neogeo_family"),
    NGP(3, "SNK Neo Geo Pocket", "SNK Neo Geo Pocket", "neogeo_family"),
    NGPC(5, "SNK Neo Geo Pocket Color", "SNK Neo Geo Pocket Color", "neogeo_family");

    val isArcadeSystem: Boolean
        get() = this == NEOGEO_MVS

    fun supportedLeftControlModes(): List<Int> =
        if (isArcadeSystem) listOf(1, 2) else listOf(0, 1, 2)

    fun nextLeftControlMode(current: Int): Int {
        val modes = supportedLeftControlModes()
        val idx = modes.indexOf(current)
        return modes[(idx + 1) % modes.size]
    }

    fun matchesLinkedGroup(other: ConsoleSystem): Boolean =
        this == other || linkedGroup == other.linkedGroup

    companion object {
        fun fromPlatform(platform: Int): ConsoleSystem =
            entries.firstOrNull { it.id == platform } ?: NEOGEO_MVS

        fun fromString(raw: String?): ConsoleSystem {
            val k = raw?.trim()?.uppercase().orEmpty()
            if (k.isEmpty()) return NEOGEO_MVS
            entries.firstOrNull { it.name == k }?.let { return it }
            k.toIntOrNull()?.let { idVal ->
                entries.firstOrNull { it.id == idVal }?.let { return it }
            }
            return when (k) {
                "GB", "MVS" -> NEOGEO_MVS
                "SGB", "AES" -> NEOGEO_AES
                "ANALOGUE_POCKET", "NEOGEOX" -> NEOGEO_X
                "GBC", "NEOCD", "CD" -> NEOGEO_CD
                "GBA" -> NGP
                "POKEMON_MINI" -> NGPC
                else -> NEOGEO_MVS
            }
        }
    }
}

enum class RomFilter {
    ALL,
    FAVORITES,
    RECENTLY_PLAYED,
    UNPLAYED,
    HAS_SAVES,
    NEOGEO_MVS,
    NEOGEO_AES,
    NEOGEO_X,
    NEOGEO_CD,
    NGP,
    NGPC,
    RUS_TRANSLATIONS,
    RETRO_ACHIEVEMENTS;

    val targetSystem: ConsoleSystem?
        get() = when (this) {
            NEOGEO_MVS -> ConsoleSystem.NEOGEO_MVS
            NEOGEO_AES -> ConsoleSystem.NEOGEO_AES
            NEOGEO_X -> ConsoleSystem.NEOGEO_X
            NEOGEO_CD -> ConsoleSystem.NEOGEO_CD
            NGP -> ConsoleSystem.NGP
            NGPC -> ConsoleSystem.NGPC
            else -> null
        }

    val linkedGroup: String?
        get() = targetSystem?.linkedGroup

    fun matchesPlatform(platform: Int): Boolean {
        val group = linkedGroup ?: return true
        return ConsoleSystem.fromPlatform(platform).linkedGroup == group
    }

    companion object {
        fun fromString(raw: String?): RomFilter {
            val k = raw?.trim()?.uppercase().orEmpty()
            if (k.isEmpty()) return ALL
            entries.firstOrNull { it.name == k }?.let { return it }
            return when (k) {
                "GB" -> NEOGEO_MVS
                "SGB" -> NEOGEO_AES
                "ANALOGUE_POCKET" -> NEOGEO_X
                "GBC" -> NEOGEO_CD
                "GBA" -> NGP
                "POKEMON_MINI" -> NGPC
                else -> ALL
            }
        }
    }
}

enum class RomSortMode {
    TITLE,
    RECENT,
    PLATFORM,
    PLAY_TIME,
}

enum class RomViewMode {
    GRID,
    LIST,
}

enum class OverlayLayoutPreset(val key: String) {
    CLASSIC_HANDHELD("classic_handheld"),
    WIDE_GRIP("wide_grip"),
    COMPACT_MINIMAL("compact_minimal"),
    FLOATING_GLASS("floating_glass"),
    CUSTOM("custom");

    companion object {
        fun fromKey(key: String?): OverlayLayoutPreset =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: CLASSIC_HANDHELD
    }
}

enum class RightStickMapping(val key: String) {
    DPAD("dpad"),
    AB_LR("ab_lr"),
    TURBO_AB("turbo_ab"),
    HOTKEYS("hotkeys");

    companion object {
        fun fromKey(key: String?): RightStickMapping =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: AB_LR
    }
}

@Serializable
data class CustomControlPos(
    val xFraction: Float,
    val yFraction: Float,
    val scale: Float = 1.0f,
)

@Serializable
data class OrientationControlsLayout(
    val dpadPos: CustomControlPos,
    val abPos: CustomControlPos,
    val btnAPos: CustomControlPos,
    val btnBPos: CustomControlPos,
    val selectPos: CustomControlPos,
    val startPos: CustomControlPos,
    val lPos: CustomControlPos,
    val rPos: CustomControlPos,
    val menuBtnPos: CustomControlPos,
    val rewindBtnPos: CustomControlPos,
    val fastForwardBtnPos: CustomControlPos,
    val quickSaveBtnPos: CustomControlPos,
    val quickLoadBtnPos: CustomControlPos,
    val screenshotBtnPos: CustomControlPos = CustomControlPos(0.91f, 0.048f, 1.0f),
    val btnCPos: CustomControlPos = CustomControlPos(0.88f, 0.56f, 1.0f),
    val powerPos: CustomControlPos = CustomControlPos(0.20f, 0.90f, 1.0f),
    val shakePos: CustomControlPos = CustomControlPos(0.80f, 0.90f, 1.0f),
    val turboAPos: CustomControlPos = CustomControlPos(0.910f, 0.505f, 1.0f),
    val turboBPos: CustomControlPos = CustomControlPos(0.735f, 0.505f, 1.0f),
    val rightStickPos: CustomControlPos = CustomControlPos(0.640f, 0.840f, 1.0f),
) {
    companion object {
        @Suppress("UNUSED_PARAMETER")
        fun defaultPortrait(hasShoulders: Boolean = true): OrientationControlsLayout {
            val qy = 0.048f
            return OrientationControlsLayout(
                dpadPos = CustomControlPos(0.195f, 0.765f, 1.0f),
                abPos = CustomControlPos(0.815f, 0.785f, 1.0f),
                btnAPos = CustomControlPos(0.900f, 0.755f, 1.0f),
                btnBPos = CustomControlPos(0.730f, 0.815f, 1.0f),
                selectPos = CustomControlPos(0.340f, 0.925f, 1.0f),
                startPos = CustomControlPos(0.660f, 0.925f, 1.0f),
                lPos = CustomControlPos(0.170f, 0.575f, 1.0f),
                rPos = CustomControlPos(0.830f, 0.575f, 1.0f),
                rewindBtnPos = CustomControlPos(0.090f, qy, 1.0f),
                fastForwardBtnPos = CustomControlPos(0.254f, qy, 1.0f),
                menuBtnPos = CustomControlPos(0.418f, qy, 1.0f),
                quickSaveBtnPos = CustomControlPos(0.582f, qy, 1.0f),
                quickLoadBtnPos = CustomControlPos(0.746f, qy, 1.0f),
                screenshotBtnPos = CustomControlPos(0.910f, qy, 1.0f),
                btnCPos = CustomControlPos(0.88f, 0.56f, 1.0f),
                powerPos = CustomControlPos(0.20f, 0.90f, 1.0f),
                shakePos = CustomControlPos(0.80f, 0.90f, 1.0f),
                turboAPos = CustomControlPos(0.900f, 0.635f, 1.0f),
                turboBPos = CustomControlPos(0.730f, 0.690f, 1.0f),
                rightStickPos = CustomControlPos(0.640f, 0.840f, 1.0f),
            )
        }

        fun defaultLandscape(): OrientationControlsLayout = OrientationControlsLayout(
            dpadPos = CustomControlPos(0.065f, 0.665f, 0.76f),
            abPos = CustomControlPos(0.935f, 0.735f, 0.78f),
            btnAPos = CustomControlPos(0.958f, 0.695f, 0.78f),
            btnBPos = CustomControlPos(0.886f, 0.775f, 0.78f),
            selectPos = CustomControlPos(0.065f, 0.915f, 0.88f),
            startPos = CustomControlPos(0.935f, 0.915f, 0.88f),
            lPos = CustomControlPos(0.065f, 0.340f, 0.88f),
            rPos = CustomControlPos(0.935f, 0.340f, 0.88f),
            menuBtnPos = CustomControlPos(0.021f, 0.085f, 0.82f),
            rewindBtnPos = CustomControlPos(0.060f, 0.085f, 0.82f),
            fastForwardBtnPos = CustomControlPos(0.099f, 0.085f, 0.82f),
            quickSaveBtnPos = CustomControlPos(0.868f, 0.085f, 0.82f),
            quickLoadBtnPos = CustomControlPos(0.918f, 0.085f, 0.82f),
            screenshotBtnPos = CustomControlPos(0.968f, 0.085f, 0.82f),
            btnCPos = CustomControlPos(0.938f, 0.340f, 0.85f),
            powerPos = CustomControlPos(0.062f, 0.905f, 0.88f),
            shakePos = CustomControlPos(0.938f, 0.905f, 0.88f),
            turboAPos = CustomControlPos(0.958f, 0.535f, 0.78f),
            turboBPos = CustomControlPos(0.886f, 0.615f, 0.78f),
            rightStickPos = CustomControlPos(0.880f, 0.420f, 0.85f),
        )

        fun defaultPortraitPokemonMini(): OrientationControlsLayout {
            val qy = 0.048f
            return OrientationControlsLayout(
                dpadPos = CustomControlPos(0.195f, 0.740f, 1.0f),
                abPos = CustomControlPos(0.810f, 0.755f, 1.0f),
                btnAPos = CustomControlPos(0.900f, 0.725f, 1.0f),
                btnBPos = CustomControlPos(0.725f, 0.785f, 1.0f),
                selectPos = CustomControlPos(0.280f, 0.920f, 1.0f),
                startPos = CustomControlPos(0.720f, 0.920f, 1.0f),
                lPos = CustomControlPos(0.170f, 0.575f, 1.0f),
                rPos = CustomControlPos(0.830f, 0.575f, 1.0f),
                rewindBtnPos = CustomControlPos(0.090f, qy, 1.0f),
                fastForwardBtnPos = CustomControlPos(0.254f, qy, 1.0f),
                menuBtnPos = CustomControlPos(0.418f, qy, 1.0f),
                quickSaveBtnPos = CustomControlPos(0.582f, qy, 1.0f),
                quickLoadBtnPos = CustomControlPos(0.746f, qy, 1.0f),
                screenshotBtnPos = CustomControlPos(0.910f, qy, 1.0f),
                btnCPos = CustomControlPos(0.835f, 0.595f, 1.0f),
                powerPos = CustomControlPos(0.280f, 0.920f, 1.0f),
                shakePos = CustomControlPos(0.720f, 0.920f, 1.0f),
                turboAPos = CustomControlPos(0.915f, 0.490f, 1.0f),
                turboBPos = CustomControlPos(0.700f, 0.610f, 1.0f),
                rightStickPos = CustomControlPos(0.640f, 0.840f, 1.0f),
            )
        }

        fun defaultLandscapePokemonMini(): OrientationControlsLayout = OrientationControlsLayout(
            dpadPos = CustomControlPos(0.065f, 0.620f, 0.76f),
            abPos = CustomControlPos(0.935f, 0.735f, 0.78f),
            btnAPos = CustomControlPos(0.958f, 0.695f, 0.78f),
            btnBPos = CustomControlPos(0.886f, 0.775f, 0.78f),
            selectPos = CustomControlPos(0.065f, 0.905f, 0.88f),
            startPos = CustomControlPos(0.935f, 0.905f, 0.88f),
            lPos = CustomControlPos(0.065f, 0.340f, 0.88f),
            rPos = CustomControlPos(0.935f, 0.340f, 0.88f),
            menuBtnPos = CustomControlPos(0.021f, 0.085f, 0.82f),
            rewindBtnPos = CustomControlPos(0.060f, 0.085f, 0.82f),
            fastForwardBtnPos = CustomControlPos(0.099f, 0.085f, 0.82f),
            quickSaveBtnPos = CustomControlPos(0.868f, 0.085f, 0.82f),
            quickLoadBtnPos = CustomControlPos(0.918f, 0.085f, 0.82f),
            screenshotBtnPos = CustomControlPos(0.968f, 0.085f, 0.82f),
            btnCPos = CustomControlPos(0.938f, 0.340f, 0.85f),
            powerPos = CustomControlPos(0.062f, 0.905f, 0.88f),
            shakePos = CustomControlPos(0.938f, 0.905f, 0.88f),
            turboAPos = CustomControlPos(0.958f, 0.535f, 0.78f),
            turboBPos = CustomControlPos(0.886f, 0.615f, 0.78f),
            rightStickPos = CustomControlPos(0.880f, 0.420f, 0.85f),
        )
    }
}

@Serializable
data class ScreenRectConfig(
    val useCustom: Boolean = false,
    val screenPreset: Int = 0, // 0=Inside 3D Skin/Bezel, 1=Max Aspect Fit, 2=Fullscreen Edge-to-Edge, 3=Integer Pixel-Perfect, 4=Free Custom
    val hideSkinInFullscreen: Boolean = true,
    val centerX: Float = 0.50f,
    val centerY: Float = 0.30f,
    val widthFraction: Float = 0.92f,
    val heightFraction: Float = 0.46f,
    val aspectMode: Int = 0, // 0=Fit Original, 1=Integer, 2=Stretch, 3=Free Custom
    val rotationDeg: Int = 0, // 0, 90, 180, 270
)

@Serializable
data class SystemOverlayProfile(
    val layoutVersion: Int = 8, // 7 = flexible per-element visibility/scale + configurable RIGHT_STICK
    val layoutPreset: String = OverlayLayoutPreset.CLASSIC_HANDHELD.key,
    val buttonStyle: String = "storm_neon",
    val customAccentColorHex: String = "",
    val stickStyle: String = "classic",
    val hotkeyStyle: String = "circle",
    val buttonIconOverrides: Map<String, String> = emptyMap(),
    val uiThemeKey: String = "", // "" = follow app theme, or any Theme.preferenceValue per GB/GBC/GBA!
    val shaderOverlay: Int = NativeCore.FILTER_NEAREST,
    val retroArchShaderPath: String = "",
    val bezelStyle: String = "none",
    val customBezelPath: String = "",
    val bezelDimmingPercent: Int = 100,
    val opacityPercent: Int = 78,
    val scalePercent: Int = 100,
    val hapticsEnabled: Boolean = true,
    val showDpad: Boolean = true,
    val showABButtons: Boolean = true,
    val showStartSelect: Boolean = true,
    val showShoulders: Boolean = false,
    val showQuickStrip: Boolean = true,
    // Individual Quick Action Button toggles (STORM NEOGEO parity)
    val showMenuBtn: Boolean = true,
    val showRewindBtn: Boolean = true,
    val showFastForwardBtn: Boolean = true,
    val showQuickSaveBtn: Boolean = true,
    val showQuickLoadBtn: Boolean = true,
    val showScreenshotBtn: Boolean = true,
    val separateABButtons: Boolean = false,
    val abSpacingPercent: Int = 132, // 100..180% ergonomic thumb gap so A/B & TA/TB never collide
    val useAnalogStick: Boolean = false,
    val leftControlMode: Int = 0, // 0=D-Pad, 1=Virtual Stick, 2=Invisible Floating Stick
    val swapDpadAndStick: Boolean = false,
    val showRightStick: Boolean = false,
    val rightStickMapping: String = RightStickMapping.AB_LR.key,
    val showTurboButtons: Boolean = true,
    val portraitScreen: ScreenRectConfig = ScreenRectConfig(
        useCustom = false, screenPreset = 0, hideSkinInFullscreen = true, centerX = 0.50f, centerY = 0.30f, widthFraction = 0.94f, heightFraction = 0.43f, aspectMode = 0, rotationDeg = 0,
    ),
    val landscapeScreen: ScreenRectConfig = ScreenRectConfig(
        useCustom = false, screenPreset = 0, hideSkinInFullscreen = true, centerX = 0.50f, centerY = 0.50f, widthFraction = 1.0f, heightFraction = 1.0f, aspectMode = 0, rotationDeg = 0,
    ),
    val portraitControls: OrientationControlsLayout = OrientationControlsLayout.defaultPortrait(true),
    val landscapeControls: OrientationControlsLayout = OrientationControlsLayout.defaultLandscape(),
    // Legacy version 1 fields preserved for seamless JSON deserialization
    val dpadPos: CustomControlPos = CustomControlPos(0.102f, 0.665f, 1.0f),
    val abPos: CustomControlPos = CustomControlPos(0.895f, 0.725f, 1.0f),
    val btnAPos: CustomControlPos = CustomControlPos(0.938f, 0.682f, 1.0f),
    val btnBPos: CustomControlPos = CustomControlPos(0.852f, 0.768f, 1.0f),
    val startSelectPos: CustomControlPos = CustomControlPos(0.500f, 0.922f, 1.0f),
    val lPos: CustomControlPos = CustomControlPos(0.095f, 0.340f, 1.0f),
    val rPos: CustomControlPos = CustomControlPos(0.905f, 0.340f, 1.0f),
    val quickStripPos: CustomControlPos = CustomControlPos(0.500f, 0.068f, 1.0f),
)

@Serializable
data class CheatItem(
    val id: String,
    val name: String,
    val code: String,
    val enabled: Boolean = true,
)

private val YEAR_TAG_REGEX = Regex("""\s*[\(\[]\s*(?:19|20)\d{2}\b.*""")
private val BRACKET_TAG_REGEX = Regex("""\s*[\(\[].*""")

@Serializable
data class RomEntry(
    val uriString: String,
    val fileName: String,
    val internalTitle: String,
    val platform: Int,
    val gameCode: String,
    val region: String,
    val crc32: Long,
    val md5: String,
    val romSize: Long,
    val hwFlags: Int,
    val isFavorite: Boolean = false,
    val coreOverride: Int = -1, // -1 = unified core default
    val softPatchUri: String = "",
    val customName: String = "",
    val lastPlayedEpochMs: Long = 0L,
    val totalPlaySeconds: Long = 0L,
    val isCloudSgw: Boolean = false,
    val sgwGameId: Int = 0,
    val sgwReleaseId: Int = 0,
    val sgwDownloadUrl: String = "",
    val sgwFallbackDownloadUrls: List<String> = emptyList(),
    val sgwCoverUrl: String? = null,
    val sgwTranslatorTeam: String? = null,
    val sgwTranslationVersion: String? = null,
    val sgwTranslationType: String? = null,
    val sgwTranslationProgress: Int? = null,
    val sgwIsStormTeam: Boolean = false,
) {
    val consoleSystem: ConsoleSystem get() = ConsoleSystem.fromPlatform(platform)

    val platformLabel: String get() = ConsoleSystem.fromPlatform(platform).fullName

    val fileExtension: String get() {
        val ext = fileName.substringAfterLast('.', "").trim()
        return if (ext.isNotBlank() && ext.length <= 8) ".${ext.uppercase()}" else "-"
    }

    val displayTitle: String get() {
        val base = fileName.substringBeforeLast('.').replace('_', ' ').replace(Regex("""\s+"""), " ").trim()
        return if (base.isNotBlank()) base else internalTitle.ifBlank { fileName.replace('_', ' ') }
    }

    val cleanTitleBeforeYear: String get() {
        val raw = displayTitle
        val yearMatch = YEAR_TAG_REGEX.find(raw)
        val cut = if (yearMatch != null) {
            raw.substring(0, yearMatch.range.first)
        } else {
            raw.replace(BRACKET_TAG_REGEX, "")
        }
        val trimmed = cut.trim().trimEnd('-', '_').trim()
        return trimmed.ifBlank { raw }
    }

    fun formattedTitle(useInternalTitle: Boolean): String =
        customName.trim().ifBlank {
            if (useInternalTitle && internalTitle.isNotBlank()) internalTitle else displayTitle
        }

    val hasRtc: Boolean get() = (hwFlags and NativeCore.HW_RTC) != 0
    val hasRumble: Boolean get() = (hwFlags and NativeCore.HW_RUMBLE) != 0
    val hasSolar: Boolean get() = (hwFlags and NativeCore.HW_SOLAR) != 0
    val hasGyro: Boolean get() = (hwFlags and NativeCore.HW_GYRO) != 0
    val hasTilt: Boolean get() = (hwFlags and NativeCore.HW_TILT) != 0
}

@Serializable
data class NeogeoCoreConfig(
    val preferredCoreGb: Int = NativeCore.CORE_MGBA,
    val preferredCoreGbc: Int = NativeCore.CORE_MGBA,
    val preferredCoreGba: Int = NativeCore.CORE_MGBA,
    val gbModel: Int = NativeCore.GB_MODEL_AUTO,
    val sgbBorders: Boolean = true,
    val colorCorrectionMode: Int = NativeCore.CC_DISABLED,
    val dmgPaletteIndex: Int = 0,
    val lcdGhosting: Int = 18,
    val videoFilter: Int = NativeCore.FILTER_RGB_SUBPIXEL,
    val aspectMode: Int = 0, // 0=Fit Aspect, 1=Integer, 2=Stretch
    val audioHighpassMode: Int = NativeCore.HIGHPASS_ACCURATE,
    val audioInterpMode: Int = NativeCore.INTERP_HERMITE,
    val channelVolumes: List<Float> = listOf(1f, 1f, 1f, 1f, 1f, 1f),
    val masterVolume: Float = 1.0f,
    val audioMuted: Boolean = false,
    val runAheadFrames: Int = 0,
    val rewindEnabled: Boolean = true,
    val rewindBufferMb: Int = 16,
    val rewindInterval: Int = 1,
    val rewindSpeedMultiplier: Float = 1.0f,
    val biosGbPath: String = "",
    val biosGbcPath: String = "",
    val biosGbaPath: String = "",
    val biosSgbPath: String = "",
    val skipBiosIntro: Boolean = true,
    val dynamicRateControl: Boolean = true,
    val drcMaxSkew: Float = 0.005f,
    val fastForwardMultiplier: Float = 2.0f,
    val sensorTiltEnabled: Boolean = true,
    val sensorGyroEnabled: Boolean = true,
    val rumbleEnabled: Boolean = true,
    val solarLux: Int = 5,
    val showBootSplash: Boolean = false,

    // Separate Cover & Badge toggles (informational badges ON by default, identical to STORM NEOGEO!)
    val showLibretroCovers: Boolean = true,
    val showRaCovers: Boolean = false,
    val showPlatformBadge: Boolean = false,
    val showRegionBadge: Boolean = true,
    val showHardwareBadges: Boolean = true,
    val showRaBadge: Boolean = true,
    val romDisplayNameMode: Int = 0, // 0=File name, 1=Internal ROM header

    // Graphics, Vulkan, Upscaling, AMD FSR & Device Optimization (Old + New devices)
    val graphicsBackend: Int = 1, // 0=OpenGL, 1=Vulkan (default with safe OpenGL fallback)
    val customVulkanDriverPath: String = "",
    val resolutionScale: Int = 1, // 1..4x internal upscaling
    val upscaleMode: Int = NativeCore.UPSCALE_NONE,
    val fsrSharpness: Int = 65, // 0..100 RCAS sharpness
    val fsrQualityMode: Int = 1, // 0=Ultra Quality 3.0x, 1=Quality 2.5x, 2=Balanced 2.0x, 3=Performance 1.5x
    val frameGenerationEnabled: Boolean = false, // Optional 60 -> 120 FPS optical-flow interpolation
    val depth3dMode: Int = 0, // 0=Off, 1=GyroParallax, 2=Anaglyph, 3=SideBySide XR/VR
    val depth3dStrength: Int = 50, // 25, 50, 75, 100
    val cpuOverclockPct: Int = 100, // 50..400%
    val frameSkip: Int = 0, // 0..4
    val optimizationProfile: Int = -1, // -1=Auto-detect hardware, 0=Lite, 1=Balanced, 2=Performance, 3=High Accuracy
    val enableStormCompiler: Boolean = true,
    val stormCompilerMode: Int = NativeCore.COMPILER_AUTO,

    // App language, Orientation, Pause Menu, Auto-Update
    val appLanguage: String = "system",
    val appOrientation: String = "auto",
    val extendedPauseMenu: Boolean = false,
    val autoCheckUpdates: Boolean = true,
    val updateChannel: String = "stable", // "stable" | "beta"
    val updateSourcePref: String = "auto", // "auto" | "storm" | "github"
    val autoCheckGameUpdates: Boolean = true,
    val sgwDirectPlayEnabled: Boolean = false,

    // Multiplayer defaults
    val mpRoomName: String = "STORM NEOGEO Room",
    val mpPort: Int = 54320,
    val mpLastHostIp: String = "192.168.1.2",
    val mpDolphinIp: String = "127.0.0.1",
    val mpDolphinDataPort: Int = 54970,
    val mpDolphinClockPort: Int = 49420,

    // Phase 2: Neo Geo Pocket Color, HUD, Audio & Auto-save defaults
    val biosMinPath: String = "",
    val pokeminiPaletteIndex: Int = 0,
    val showFpsCounter: Boolean = false,
    val fpsCounterPosition: Int = 0,
    val muteAudioOnFastForward: Boolean = false,
    val audioLatencyMs: Int = 48,
    val audioStereoPanorama: Int = 0,
    val tvCalibrationMode: String = "off",
    val tvCalibrationAsBackground: Boolean = false,
    val autoSaveOnExit: Boolean = true,
    val autoLoadOnStart: Boolean = false,
    val periodicAutoSaveMin: Int = 0,
    val consoleSkinEnabled: Boolean = false, // 3D console chassis shell OFF by default (shown only when enabled)
    val turboRateHz: Int = 15, // 5..30 Hz autofire frequency
    // 2.8.0 N1 / N2 / N3 / ScreenViewLock parity with STORM NEOGEO
    val showTouchControls: Boolean = true,
    val hideTouchOnGamepad: Boolean = true,
    val keepHotkeysOnGamepad: Boolean = false,
    val gamepadDeadzonePercent: Int = 25,
    val fastForwardMode: String = FastForwardMode.TOGGLE.prefValue, // "toggle" | "hold"
    val screenViewLocked: Boolean = false,
)

enum class FastForwardMode(val prefValue: String) {
    TOGGLE("toggle"),
    HOLD("hold");

    companion object {
        fun fromPrefValue(value: String?): FastForwardMode =
            entries.firstOrNull { it.prefValue.equals(value?.trim(), ignoreCase = true) } ?: TOGGLE
    }
}

object GamepadAxisBinding {
    const val AXIS_FLAG: Int = 0x40000000
    const val NEGATIVE_FLAG: Int = 0x20000000
    private const val AXIS_MASK: Int = 0x0000FFFF

    fun encode(axis: Int, positive: Boolean): Int {
        val sign = if (positive) 0 else NEGATIVE_FLAG
        return AXIS_FLAG or sign or (axis and AXIS_MASK)
    }

    fun isAxis(code: Int): Boolean = code != 0 && (code and AXIS_FLAG) != 0

    fun axisCode(code: Int): Int = code and AXIS_MASK

    fun isPositive(code: Int): Boolean = (code and NEGATIVE_FLAG) == 0

    fun formatAxisChip(code: Int): String {
        if (!isAxis(code)) return ""
        val axis = axisCode(code)
        val pos = isPositive(code)
        return when (axis) {
            android.view.MotionEvent.AXIS_Z -> if (pos) "RS →" else "RS ←"
            android.view.MotionEvent.AXIS_RZ -> if (pos) "RS ↓" else "RS ↑"
            android.view.MotionEvent.AXIS_RX -> if (pos) "RX →" else "RX ←"
            android.view.MotionEvent.AXIS_RY -> if (pos) "RY ↓" else "RY ↑"
            android.view.MotionEvent.AXIS_X -> if (pos) "LS →" else "LS ←"
            android.view.MotionEvent.AXIS_Y -> if (pos) "LS ↓" else "LS ↑"
            android.view.MotionEvent.AXIS_HAT_X -> if (pos) "HAT →" else "HAT ←"
            android.view.MotionEvent.AXIS_HAT_Y -> if (pos) "HAT ↓" else "HAT ↑"
            android.view.MotionEvent.AXIS_LTRIGGER,
            android.view.MotionEvent.AXIS_BRAKE -> "LT"
            android.view.MotionEvent.AXIS_RTRIGGER,
            android.view.MotionEvent.AXIS_GAS -> "RT"
            else -> {
                val name = android.view.MotionEvent.axisToString(axis).removePrefix("AXIS_")
                if (pos) "$name +" else "$name -"
            }
        }
    }
}

enum class PhysicalAction(val defaultKeyCode: Int, val coreKeyMask: Int = 0, val isTurbo: Boolean = false) {
    UP(android.view.KeyEvent.KEYCODE_DPAD_UP, NativeCore.KEY_UP),
    DOWN(android.view.KeyEvent.KEYCODE_DPAD_DOWN, NativeCore.KEY_DOWN),
    LEFT(android.view.KeyEvent.KEYCODE_DPAD_LEFT, NativeCore.KEY_LEFT),
    RIGHT(android.view.KeyEvent.KEYCODE_DPAD_RIGHT, NativeCore.KEY_RIGHT),
    A(android.view.KeyEvent.KEYCODE_BUTTON_A, NativeCore.KEY_A),
    B(android.view.KeyEvent.KEYCODE_BUTTON_B, NativeCore.KEY_B),
    TURBO_A(android.view.KeyEvent.KEYCODE_BUTTON_X, NativeCore.KEY_A, isTurbo = true),
    TURBO_B(android.view.KeyEvent.KEYCODE_BUTTON_Y, NativeCore.KEY_B, isTurbo = true),
    TURBO_L(0, NativeCore.KEY_L, isTurbo = true),
    TURBO_R(0, NativeCore.KEY_R, isTurbo = true),
    C(android.view.KeyEvent.KEYCODE_BUTTON_R1, NativeCore.KEY_C),
    L(android.view.KeyEvent.KEYCODE_BUTTON_L1, NativeCore.KEY_L),
    R(android.view.KeyEvent.KEYCODE_BUTTON_R1, NativeCore.KEY_R),
    START(android.view.KeyEvent.KEYCODE_BUTTON_START, NativeCore.KEY_START),
    SELECT(android.view.KeyEvent.KEYCODE_BUTTON_SELECT, NativeCore.KEY_SELECT),
    POWER(android.view.KeyEvent.KEYCODE_BUTTON_START, NativeCore.KEY_POWER),
    SHAKE(android.view.KeyEvent.KEYCODE_BUTTON_L1, NativeCore.KEY_SHAKE),
    FAST_FORWARD(android.view.KeyEvent.KEYCODE_BUTTON_R2),
    HOLD_FAST_FORWARD(0),
    REWIND(android.view.KeyEvent.KEYCODE_BUTTON_L2),
    SLOW_MOTION(0),
    FRAME_ADVANCE(0),
    QUICK_SAVE(0),
    QUICK_LOAD(0),
    SAVE_SLOT_PREV(0),
    SAVE_SLOT_NEXT(0),
    TAKE_SCREENSHOT(0),
    OPEN_MENU(0),
    PAUSE_TOGGLE(0),
    TOGGLE_SOFT_INPUT(0),
    SCREEN_VIEW_LOCK(0),
    LOCK_ROTATION(0),
    CYCLE_LAYOUT(0),
    SOLAR_UP(android.view.KeyEvent.KEYCODE_PLUS),
    SOLAR_DOWN(android.view.KeyEvent.KEYCODE_MINUS),
    RESET_ROM(0),
}
