package com.stormneogeo.emulator.ui.emulator
import com.stormneogeo.emulator.ui.common.stormGamepadTextField
import androidx.compose.ui.focus.FocusRequester

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.BatteryManager
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.OutlinedTextField
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.Slider
import androidx.compose.material.SliderDefaults
import androidx.compose.material.Surface
import androidx.compose.material.Switch
import androidx.compose.material.SwitchDefaults
import androidx.compose.material.Text
import androidx.compose.material.TextFieldDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VideogameAsset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.stormneogeo.emulator.R
import com.stormneogeo.emulator.ui.common.POKEMINI_PALETTE_RES_IDS
import com.stormneogeo.emulator.ui.common.StormBackButtonBottomPadding
import com.stormneogeo.emulator.ui.common.StormChoiceOption
import com.stormneogeo.emulator.ui.common.StormDsDialogScaffold
import com.stormneogeo.emulator.ui.common.StormDsPreferenceCard
import com.stormneogeo.emulator.ui.common.StormDsSwitch
import com.stormneogeo.emulator.ui.common.StormHintTrigger
import com.stormneogeo.emulator.ui.common.StormModalBackBarLandscapeReservedHeight
import com.stormneogeo.emulator.ui.common.StormModalBackBarReservedHeight
import com.stormneogeo.emulator.ui.common.StormSettingsChoiceDialog
import com.stormneogeo.emulator.ui.common.stormHorizontalSafePadding
import com.stormneogeo.emulator.ui.common.stormTopSystemBarPadding
import com.stormneogeo.emulator.data.NeogeoPrefs
import com.stormneogeo.emulator.data.RaGameSession
import com.stormneogeo.emulator.data.RomRepository
import com.stormneogeo.emulator.model.CheatItem
import com.stormneogeo.emulator.model.ConsoleSystem
import com.stormneogeo.emulator.model.RomEntry
import com.stormneogeo.emulator.ui.common.ShaderGalleryCategory
import com.stormneogeo.emulator.ui.common.StormShaderGalleryDialog
import com.stormneogeo.emulator.ui.common.UnifiedBackButton
import com.stormneogeo.emulator.ui.common.WatermelonSwitch
import com.stormneogeo.emulator.ui.common.bouncingClickable
import com.stormneogeo.emulator.ui.library.formatPlayTime
import com.stormneogeo.emulator.ui.ra.GameAchievementsDialog
import com.stormneogeo.emulator.ui.ra.RaMeasuredProgress
import com.stormneogeo.emulator.ui.settings.InterlockInlineHint
import com.stormneogeo.emulator.ui.settings.VideoInterlockBanner
import com.stormneogeo.emulator.ui.settings.applyBalancedProfile
import com.stormneogeo.emulator.ui.settings.computeVideoInterlockState
import com.stormneogeo.emulator.ui.settings.readDisplayRefreshHz
import com.stormneogeo.emulator.ui.theme.Manrope
import com.stormneogeo.emulator.ui.theme.SpaceGrotesk
import com.stormneogeo.emulator.ui.theme.WatermelonMono
import com.stormneogeo.emulator.ui.theme.rememberStormBlockFocusCycle
import com.stormneogeo.emulator.ui.theme.stormBlockFocusCycle
import com.stormneogeo.emulator.ui.theme.watermelon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.stormgames.neogeo.NativeCore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

private enum class PauseSubDialog {
    NONE,
    SLOTS,
    VIDEO,
    AUDIO_MIXER,
    CHEATS,
    SENSORS,
    ACHIEVEMENTS,
    CUSTOMIZER,
    SPEED_FF,
    SPEED_REWIND,
}

private enum class ConfirmAction {
    NONE,
    RESET,
    EXIT,
}

private data class PauseTileItem(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val badge: String? = null,
    val extendedOnly: Boolean = false,
    val destructive: Boolean = false,
    val lockedInHardcore: Boolean = false,
    val hintText: String? = null,
    val onClick: () -> Unit,
)

/**
 * In-Game Pause Menu IDENTICAL in layout, telemetry banner, quick-slot strip, compact icon tile grid,
 * extended toggle, customizer and bottom-centered circular back button to STORM NEOGEO PauseMenuOverlay.kt.
 */
@Composable
fun PauseMenuOverlay(
    rom: RomEntry,
    system: ConsoleSystem,
    boxArtPath: String?,
    sessionStartMs: Long,
    activeCoreName: String,
    activeBackendLabel: String,
    fastForwardActive: Boolean,
    rewindAvailableFrames: Int,
    raSession: RaGameSession?,
    raHardcoreActive: Boolean = false,
    raRichPresence: String = "",
    raPrimedIds: Set<Int> = emptySet(),
    raMeasuredMap: Map<Int, RaMeasuredProgress> = emptyMap(),
    linkStatus: LinkStatusInfo,
    onResume: () -> Unit,
    onQuickSave: (Int) -> Unit,
    onQuickLoad: (Int) -> Unit,
    onSaveSlot: (Int) -> Unit,
    onLoadSlot: (Int) -> Unit,
    onRewindStep: () -> Unit,
    onToggleFastForward: () -> Unit,
    onToggleHardcoreMode: (Boolean) -> Unit = {},
    onHardcoreBlocked: (String) -> Unit = {},
    onOpenSkinPicker: () -> Unit,
    onOpenOverlayPicker: () -> Unit,
    onOpenLayoutEditor: () -> Unit,
    onOpenRamFinder: () -> Unit,
    onOpenMultiplayer: () -> Unit,
    onOpenRaAccount: () -> Unit,
    onConfigApplied: () -> Unit,
    onCheatsUpdated: (List<CheatItem>) -> Unit,
    onApplySoftPatch: () -> Unit,
    onTakeScreenshot: () -> Unit,
    onOpenSettings: () -> Unit,
    onReset: () -> Unit,
    onExit: () -> Unit,
    onTriggerShake: (() -> Unit)? = null,
    liveFrameBitmap: Bitmap? = null,
) {
    val colors = watermelon
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.screenWidthDp > configuration.screenHeightDp
    val cfg = NeogeoPrefs.coreConfigState.value
    @Suppress("UNUSED_VARIABLE")
    val prefsRev = NeogeoPrefs.prefsRevisionState.intValue
    val uiPrefs = remember(context) { context.getSharedPreferences("neogeo_ui_prefs", Context.MODE_PRIVATE) }

    var subDialog by remember { mutableStateOf(PauseSubDialog.NONE) }
    var confirmAction by remember { mutableStateOf(ConfirmAction.NONE) }
    var activeQuickSlot by remember { mutableIntStateOf(NeogeoPrefs.getActiveQuickSlot()) }
    val hiddenKeys = NeogeoPrefs.hiddenPauseTilesState.value
    var tileOrder by remember {
        val fromPrefs = NeogeoPrefs.pauseTileOrderState.value
        val raw = uiPrefs.getString("pause_tile_order", "") ?: ""
        val fallback = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        mutableStateOf(if (fromPrefs.isNotEmpty()) fromPrefs else fallback)
    }
    val isExtended = cfg.extendedPauseMenu

    // Live Telemetry (Clock + Battery % + Session Duration - Identical to STORM NEOGEO!)
    val batteryManager = remember(context) { context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager }
    var batteryLevel by remember { mutableStateOf<Int?>(null) }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    var currentTimeStr by remember { mutableStateOf(timeFmt.format(Date())) }
    var sessionDurationMs by remember { mutableStateOf((System.currentTimeMillis() - sessionStartMs).coerceAtLeast(0L)) }

    LaunchedEffect(batteryManager) {
        while (true) {
            val level = withContext(Dispatchers.IO) {
                batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            }
            batteryLevel = if (level in 0..100) level else null
            currentTimeStr = timeFmt.format(Date())
            sessionDurationMs = (System.currentTimeMillis() - sessionStartMs).coerceAtLeast(0L)
            delay(15_000L)
        }
    }

    val hoursUnit = stringResource(R.string.unit_hours_short)
    val minutesUnit = stringResource(R.string.unit_minutes_short)
    val formattedSession = remember(sessionDurationMs, hoursUnit, minutesUnit) {
        val secs = sessionDurationMs / 1000L
        val mins = secs / 60L
        val hrs = mins / 60L
        val rem = mins % 60L
        when {
            mins < 1L -> context.getString(R.string.pause_session_lt_min)
            hrs > 0L -> "${hrs}${hoursUnit} ${rem}${minutesUnit}"
            else -> "${mins}${minutesUnit}"
        }
    }

    BackHandler {
        when {
            subDialog != PauseSubDialog.NONE -> subDialog = PauseSubDialog.NONE
            confirmAction != ConfirmAction.NONE -> confirmAction = ConfirmAction.NONE
            else -> onResume()
        }
    }

    val ffBadge = if (fastForwardActive) com.stormneogeo.emulator.ui.common.formatFastForwardSpeedLabel(cfg.fastForwardMultiplier) else null
    val linkBadge = if (linkStatus.mode != NativeCore.LINK_NONE && linkStatus.connected) "${linkStatus.playerCount}P" else null
    val raBadge = raSession?.let {
        val unlocked = if (raHardcoreActive) it.hardcoreUnlockedCount else it.unlockedCount
        "$unlocked/${it.totalCount}"
    }
    val rwSpeedStr = com.stormneogeo.emulator.ui.common.formatRewindSpeedLabel(cfg.rewindSpeedMultiplier)
    val rwBadge = if (raHardcoreActive) "HC" else if (rewindAvailableFrames > 0) "$rwSpeedStr \u2022 ${stringResource(R.string.unit_frames_short, rewindAvailableFrames)}" else rwSpeedStr

    val allTiles = listOf(
        PauseTileItem("save_state", stringResource(R.string.pause_save_state), Icons.Filled.Download, "#$activeQuickSlot", hintText = stringResource(R.string.hint_pause_save_state)) {
            onQuickSave(activeQuickSlot); onResume()
        },
        PauseTileItem(
            key = "load_state",
            label = stringResource(R.string.pause_load_state),
            icon = Icons.Filled.Upload,
            badge = if (raHardcoreActive) "HC" else "#$activeQuickSlot",
            lockedInHardcore = raHardcoreActive,
         hintText = stringResource(R.string.hint_pause_load_state),) {
            if (raHardcoreActive) {
                onHardcoreBlocked(context.getString(R.string.ra_hardcore_blocked_load_state))
            } else {
                onQuickLoad(activeQuickSlot); onResume()
            }
        },
        PauseTileItem("fast_forward", stringResource(R.string.pause_fast_forward), Icons.Filled.FastForward, ffBadge, hintText = stringResource(R.string.hint_pause_fast_forward)) {
            onToggleFastForward()
        },
        PauseTileItem(
            key = "rewind",
            label = stringResource(R.string.pause_rewind),
            icon = Icons.Filled.History,
            badge = rwBadge,
            lockedInHardcore = raHardcoreActive,
         hintText = stringResource(R.string.hint_pause_rewind),) {
            if (raHardcoreActive) {
                onHardcoreBlocked(context.getString(R.string.ra_hardcore_blocked_rewind))
            } else {
                onRewindStep()
            }
        },
        PauseTileItem("multiplayer", stringResource(R.string.pause_multiplayer), Icons.Filled.Cable, linkBadge, hintText = stringResource(R.string.hint_pause_multiplayer)) {
            onOpenMultiplayer()
        },
        PauseTileItem("screenshot", stringResource(R.string.pause_screenshot), Icons.Filled.CameraAlt, hintText = stringResource(R.string.hint_pause_screenshot)) {
            onTakeScreenshot(); onResume()
        },
        PauseTileItem("skins", stringResource(R.string.skin_bezel_unified_title), Icons.Filled.Devices, system.label, hintText = stringResource(R.string.hint_pause_skins)) {
            onOpenSkinPicker()
        },
        PauseTileItem("overlay", stringResource(R.string.pause_overlay), Icons.Filled.Gamepad, hintText = stringResource(R.string.hint_pause_overlay)) {
            onOpenOverlayPicker()
        },
        PauseTileItem("screen", stringResource(R.string.pause_screen), Icons.Filled.AspectRatio, hintText = stringResource(R.string.hint_pause_screen)) {
            onOpenLayoutEditor()
        },
        PauseTileItem("video", stringResource(R.string.pause_video), Icons.Filled.Palette, "${cfg.resolutionScale}x", extendedOnly = true, hintText = stringResource(R.string.hint_pause_video)) {
            subDialog = PauseSubDialog.VIDEO
        },
        PauseTileItem("audio", stringResource(R.string.pause_audio), Icons.Filled.GraphicEq, extendedOnly = true, hintText = stringResource(R.string.hint_pause_audio)) {
            subDialog = PauseSubDialog.AUDIO_MIXER
        },
        PauseTileItem(
            key = "cheats",
            label = stringResource(R.string.pause_cheats),
            icon = Icons.Filled.Tune,
            badge = if (raHardcoreActive) "HC" else null,
            lockedInHardcore = raHardcoreActive,
         hintText = stringResource(R.string.hint_pause_cheats),) {
            if (raHardcoreActive) {
                onHardcoreBlocked(context.getString(R.string.ra_hardcore_blocked_cheats))
            } else {
                subDialog = PauseSubDialog.CHEATS
            }
        },
        PauseTileItem(
            key = "ram_finder",
            label = stringResource(R.string.pause_ram_finder),
            icon = Icons.Filled.Search,
            badge = if (raHardcoreActive) "HC" else null,
            extendedOnly = true,
            lockedInHardcore = raHardcoreActive,
         hintText = stringResource(R.string.hint_pause_ram_finder),) {
            if (raHardcoreActive) {
                onHardcoreBlocked(context.getString(R.string.ra_hardcore_blocked_ram_finder))
            } else {
                onOpenRamFinder()
            }
        },
PauseTileItem("sensors", stringResource(R.string.pause_sensors), Icons.Filled.Sensors, extendedOnly = true, hintText = stringResource(R.string.hint_pause_sensors)) {
            subDialog = PauseSubDialog.SENSORS
        },
        PauseTileItem("achievements", stringResource(R.string.pause_achievements), Icons.Filled.EmojiEvents, raBadge, hintText = stringResource(R.string.hint_pause_achievements)) {
            subDialog = PauseSubDialog.ACHIEVEMENTS
        },
        PauseTileItem("settings", stringResource(R.string.settings), Icons.Filled.Settings, hintText = stringResource(R.string.hint_pause_settings)) {
            onOpenSettings()
        },
        PauseTileItem("reset", stringResource(R.string.pause_reset), Icons.Filled.RestartAlt, destructive = true, hintText = stringResource(R.string.hint_pause_reset)) {
            confirmAction = ConfirmAction.RESET
        },
        PauseTileItem("exit", stringResource(R.string.pause_exit), Icons.AutoMirrored.Filled.Logout, destructive = true, hintText = stringResource(R.string.hint_pause_exit)) {
            confirmAction = ConfirmAction.EXIT
        },
    )

    val orderedTiles = remember(allTiles, tileOrder) {
        if (tileOrder.isEmpty()) {
            allTiles
        } else {
            val rank = tileOrder.withIndex().associate { it.value to it.index }
            allTiles.sortedWith(compareBy<PauseTileItem> { rank[it.key] ?: Int.MAX_VALUE })
        }
    }

    val isLandscapePauseSplit = isLandscape
    val leftPaneWeight = 0.42f
    val excludeSpeedTiles = isLandscapePauseSplit

    val displayedTiles = remember(orderedTiles, isExtended, hiddenKeys, excludeSpeedTiles) {
        orderedTiles.filter { tile ->
            val visible = tile.key == "settings" || !hiddenKeys.contains(tile.key)
            val allowSpeed = !excludeSpeedTiles || (tile.key != "fast_forward" && tile.key != "rewind")
            (isExtended || !tile.extendedOnly) && visible && allowSpeed
        }
    }

    val gridColumns = if (isLandscape) {
        when {
            displayedTiles.size <= 9 -> 3
            displayedTiles.size <= 12 -> 4
            else -> 4
        }
    } else {
        3
    }
    val panelMaxWidth = if (isLandscape) 960.dp else 460.dp
    val horizontalEdge = if (isLandscape) 16.dp else 12.dp
    val compactHeight = isLandscape || displayedTiles.size > 12

    val reservedBackH = if (isLandscape) StormModalBackBarLandscapeReservedHeight else StormModalBackBarReservedHeight
    val pauseOverlayProf = NeogeoPrefs.getOverlayProfile(system)
    val isVulkanActive = activeBackendLabel.startsWith("Vulkan", ignoreCase = true) || cfg.graphicsBackend == 1
    val pauseRefreshHz = remember { readDisplayRefreshHz(context) }
    val pauseVideoInterlock = computeVideoInterlockState(
        cfg = cfg,
        activeSlangpPath = pauseOverlayProf.retroArchShaderPath,
        effectiveFilter = pauseOverlayProf.shaderOverlay,
        isVulkan = isVulkanActive,
        displayRefreshHz = pauseRefreshHz,
        fsrQualityMode = cfg.fsrQualityMode,
        fsrSharpness = cfg.fsrSharpness,
    )
    val ffLabelText = com.stormneogeo.emulator.ui.common.formatFastForwardSpeedLabel(cfg.fastForwardMultiplier)
    val rwLabelText = com.stormneogeo.emulator.ui.common.formatRewindSpeedLabel(cfg.rewindSpeedMultiplier)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (colors.isDark) 0.84f else 0.68f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onResume() },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .stormTopSystemBarPadding()
                .stormHorizontalSafePadding()
                .padding(
                    top = if (isLandscape) 4.dp else 6.dp,
                    bottom = reservedBackH,
                ),
            contentAlignment = if (isLandscape) Alignment.TopCenter else Alignment.BottomCenter,
        ) {
            if (isLandscapePauseSplit) {
                val pauseFocusCycle = rememberStormBlockFocusCycle(2)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (isLandscape) Modifier.fillMaxHeight() else Modifier)
                        .padding(horizontal = horizontalEdge)
                        .stormBlockFocusCycle(pauseFocusCycle)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { /* consume */ },
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(leftPaneWeight)
                            .fillMaxHeight()
                            .focusRequester(pauseFocusCycle.blocks[0])
                            .onFocusChanged { if (it.hasFocus) pauseFocusCycle.syncActiveBlock(0) }
                            .focusGroup()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.surface)
                                .border(1.dp, colors.line, RoundedCornerShape(16.dp))
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(colors.surface2)
                                            .border(1.dp, colors.line, RoundedCornerShape(8.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (!boxArtPath.isNullOrBlank()) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(context).data(File(boxArtPath)).build(),
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            Icon(Icons.Filled.VideogameAsset, contentDescription = null, tint = colors.green, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    Spacer(Modifier.width(9.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = rom.displayTitle,
                                            color = colors.text,
                                            fontFamily = SpaceGrotesk,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 1.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(colors.red.copy(alpha = 0.18f))
                                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.pause_paused_label),
                                                    color = colors.red,
                                                    fontFamily = SpaceGrotesk,
                                                    fontSize = 8.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 0.5.sp,
                                                )
                                            }
                                            if (raSession != null) {
                                                Spacer(Modifier.width(5.dp))
                                                val modeCol = if (raHardcoreActive) Color(0xFFFACC15) else Color(0xFF38BDF8)
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(modeCol.copy(alpha = 0.18f))
                                                        .border(0.75.dp, modeCol.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                                                        .clickable { onToggleHardcoreMode(!raHardcoreActive) }
                                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                                ) {
                                                    Text(
                                                        text = stringResource(if (raHardcoreActive) R.string.pause_ra_hardcore else R.string.pause_ra_casual),
                                                        color = modeCol,
                                                        fontFamily = WatermelonMono,
                                                        fontSize = 8.sp,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                }
                                            }
                                            Text(
                                                text = " - $currentTimeStr" + (if (batteryLevel != null) " - $batteryLevel%" else "") + " - $formattedSession",
                                                color = colors.text2,
                                                fontFamily = WatermelonMono,
                                                fontSize = 9.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(colors.surface2)
                                            .border(1.5.dp, colors.green.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                                            .bouncingClickable(onClick = onResume)
                                            .padding(horizontal = 11.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = colors.green, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.pause_resume), color = colors.green, fontFamily = SpaceGrotesk, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                        }
                                    }
                                }
                                if (raRichPresence.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = raRichPresence,
                                        color = if (raHardcoreActive) Color(0xFFFACC15) else colors.green,
                                        fontFamily = WatermelonMono,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }


                        // Quick Speed Bars (FF & Rewind - removes duplicates from action grid)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surface2)
                                    .border(1.dp, colors.line, RoundedCornerShape(10.dp))
                                    .clickable { subDialog = PauseSubDialog.SPEED_FF }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f, fill = false)) {
                                    Icon(Icons.Filled.FastForward, contentDescription = null, tint = colors.green, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(stringResource(R.string.pause_fast_forward), color = colors.text, fontFamily = SpaceGrotesk, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Spacer(Modifier.width(4.dp))
                                Text(ffLabelText, color = colors.green, fontFamily = WatermelonMono, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surface2)
                                    .border(1.dp, colors.line, RoundedCornerShape(10.dp))
                                    .clickable {
                                        if (raHardcoreActive) onHardcoreBlocked(context.getString(R.string.ra_hardcore_blocked_rewind))
                                        else subDialog = PauseSubDialog.SPEED_REWIND
                                    }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f, fill = false)) {
                                    Icon(Icons.Filled.History, contentDescription = null, tint = Color(0xFFA855F7), modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(stringResource(R.string.pause_rewind), color = colors.text, fontFamily = SpaceGrotesk, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Spacer(Modifier.width(4.dp))
                                Text(rwLabelText, color = Color(0xFFA855F7), fontFamily = WatermelonMono, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(colors.surface2)
                                    .border(1.dp, colors.line, RoundedCornerShape(11.dp))
                                    .clickable { subDialog = PauseSubDialog.SLOTS }
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(Icons.Filled.Layers, contentDescription = null, tint = colors.green, modifier = Modifier.size(15.dp))
                                Text(stringResource(R.string.pause_quick_slot_fmt, activeQuickSlot), color = colors.green, fontFamily = WatermelonMono, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(colors.surface2)
                                    .border(1.dp, colors.line, RoundedCornerShape(11.dp))
                                    .clickable { NeogeoPrefs.updateCoreConfig { it.copy(extendedPauseMenu = !isExtended) } }
                                    .padding(horizontal = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f, fill = false)) {
                                    Icon(Icons.Filled.DashboardCustomize, contentDescription = null, tint = if (isExtended) colors.green else colors.text2, modifier = Modifier.size(15.dp))
                                    Text(stringResource(R.string.pause_extended_menu), color = colors.text, fontFamily = SpaceGrotesk, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    StormHintTrigger(
                                        title = stringResource(R.string.pause_extended_menu),
                                        message = stringResource(R.string.general_extended_pause_sub),
                                        iconSize = 14.dp,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                Switch(
                                    checked = isExtended,
                                    onCheckedChange = { v -> NeogeoPrefs.updateCoreConfig { it.copy(extendedPauseMenu = v) } },
                                    colors = SwitchDefaults.colors(checkedThumbColor = colors.green, checkedTrackColor = colors.greenDim, uncheckedThumbColor = colors.text, uncheckedTrackColor = colors.line),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(colors.surface2)
                                    .border(1.dp, colors.line, RoundedCornerShape(11.dp))
                                    .bouncingClickable { subDialog = PauseSubDialog.CUSTOMIZER }
                                    .padding(horizontal = 11.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Icon(Icons.Filled.Tune, contentDescription = null, tint = colors.green, modifier = Modifier.size(15.dp))
                                    Text(stringResource(R.string.pause_customize), color = colors.text, fontFamily = SpaceGrotesk, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                    StormHintTrigger(
                                        title = stringResource(R.string.pause_customize),
                                        message = stringResource(R.string.hint_pause_customize_btn),
                                        iconSize = 14.dp,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f - leftPaneWeight)
                            .fillMaxHeight()
                            .focusRequester(pauseFocusCycle.blocks[1])
                            .onFocusChanged { if (it.hasFocus) pauseFocusCycle.syncActiveBlock(1) }
                            .focusGroup(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.pause_landscape_actions_header),
                                color = colors.text,
                                fontFamily = SpaceGrotesk,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = stringResource(R.string.gamepad_block_switch_hint),
                                color = colors.text2,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(gridColumns),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                contentPadding = PaddingValues(bottom = 6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(vertical = 2.dp),
                        ) {
                            items(displayedTiles, key = { it.key }) { tile ->
                                PauseTileCard(tile = tile, compactHeight = compactHeight)
                            }
                        }
                    }
                }
            } else {
            Column(
                modifier = Modifier
                    .widthIn(max = panelMaxWidth)
                    .fillMaxWidth()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { /* consume */ },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
            // 1. Top Information Bar (Game Icon, Title, PAUSED badge, Play Time, Telemetry & Resume Pill - STORM NEOGEO Exact!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalEdge, vertical = if (isLandscape) 3.dp else 4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.line, RoundedCornerShape(16.dp))
                    .padding(horizontal = 11.dp, vertical = if (isLandscape) 6.dp else 7.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .size(if (isLandscape) 34.dp else 36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surface2)
                                .border(1.dp, colors.line, RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (!boxArtPath.isNullOrBlank()) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context).data(File(boxArtPath)).build(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(Icons.Filled.VideogameAsset, contentDescription = null, tint = colors.green, modifier = Modifier.size(18.dp))
                            }
                        }

                        Spacer(Modifier.width(9.dp))

                        Column(Modifier.weight(1f)) {
                            Text(
                                text = rom.displayTitle,
                                color = colors.text,
                                fontFamily = SpaceGrotesk,
                                fontSize = if (isLandscape) 13.5.sp else 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 1.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(colors.red.copy(alpha = 0.18f))
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.pause_paused_label),
                                        color = colors.red,
                                        fontFamily = SpaceGrotesk,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.5.sp,
                                    )
                                }
                                if (raSession != null) {
                                    Spacer(Modifier.width(5.dp))
                                    val modeCol = if (raHardcoreActive) Color(0xFFFACC15) else Color(0xFF38BDF8)
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(modeCol.copy(alpha = 0.18f))
                                            .border(0.75.dp, modeCol.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                                            .clickable { onToggleHardcoreMode(!raHardcoreActive) }
                                            .padding(horizontal = 5.dp, vertical = 1.dp),
                                    ) {
                                        Text(
                                            text = stringResource(if (raHardcoreActive) R.string.pause_ra_hardcore else R.string.pause_ra_casual),
                                            color = modeCol,
                                            fontFamily = WatermelonMono,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                                val pt = formatPlayTime(rom.totalPlaySeconds, hoursUnit = hoursUnit, minutesUnit = minutesUnit)
                                if (pt.isNotEmpty()) {
                                    Text(pt, color = colors.text2, fontSize = 9.5.sp, modifier = Modifier.padding(start = 6.dp))
                                }
                                if (isLandscape) {
                                    Text(
                                        text = buildString {
                                            append(" \u2022 ")
                                            append(currentTimeStr)
                                            if (batteryLevel != null) append(" \u2022 $batteryLevel%")
                                            append(" \u2022 ")
                                            append(formattedSession)
                                        },
                                        color = colors.text2,
                                        fontFamily = WatermelonMono,
                                        fontSize = 9.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.width(8.dp))

                        // Right-aligned Resume Pill Button (STORM NEOGEO signature!)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surface2)
                                .border(1.5.dp, colors.green.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                                .bouncingClickable(onClick = onResume)
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = colors.green, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.pause_resume), color = colors.green, fontFamily = SpaceGrotesk, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }

                    if (raRichPresence.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = raRichPresence,
                            color = if (raHardcoreActive) Color(0xFFFACC15) else colors.green,
                            fontFamily = WatermelonMono,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    // Portrait Telemetry Strip (Clock | Battery % | Session Duration)
                    if (!isLandscape) {
                        Spacer(Modifier.height(5.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surface2.copy(alpha = 0.78f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.AccessTime, contentDescription = null, tint = colors.text2, modifier = Modifier.size(12.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(currentTimeStr, color = colors.text, fontFamily = WatermelonMono, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            }
                            if (batteryLevel != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Filled.BatteryStd,
                                        contentDescription = null,
                                        tint = if (batteryLevel!! <= 20) colors.red else colors.green,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text("$batteryLevel%", color = colors.text, fontFamily = WatermelonMono, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.HourglassTop, contentDescription = null, tint = colors.text2, modifier = Modifier.size(12.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("$formattedSession \u2022 $activeBackendLabel", color = colors.text2, fontFamily = WatermelonMono, fontSize = 10.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // 2. Quick Save Slot Bar (Portrait - STORM NEOGEO Exact!)
            if (!isLandscape) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalEdge, vertical = 3.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(colors.surface2)
                        .border(1.dp, colors.line, RoundedCornerShape(11.dp))
                        .clickable { subDialog = PauseSubDialog.SLOTS }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Layers, contentDescription = null, tint = colors.green, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(7.dp))
                        Text(stringResource(R.string.pause_quick_slot_title), color = colors.text, fontFamily = SpaceGrotesk, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Text(stringResource(R.string.pause_quick_slot_fmt, activeQuickSlot), color = colors.green, fontFamily = WatermelonMono, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            val pauseOverlayProf = NeogeoPrefs.getOverlayProfile(system)
            val isVulkanActive = activeBackendLabel.startsWith("Vulkan", ignoreCase = true) || cfg.graphicsBackend == 1
            val pauseRefreshHz = remember { readDisplayRefreshHz(context) }
            val pauseVideoInterlock = computeVideoInterlockState(
                cfg = cfg,
                activeSlangpPath = pauseOverlayProf.retroArchShaderPath,
                effectiveFilter = pauseOverlayProf.shaderOverlay,
                isVulkan = isVulkanActive,
                displayRefreshHz = pauseRefreshHz,
                fsrQualityMode = cfg.fsrQualityMode,
                fsrSharpness = cfg.fsrSharpness,
            )

            // 3. STORM NEOGEO Compact Customizable Icon Tile Grid (Zero Section Headers!)
            LazyVerticalGrid(
                columns = GridCells.Fixed(gridColumns),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
                contentPadding = PaddingValues(bottom = 6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isLandscape) Modifier.weight(1f) else Modifier.weight(1f, fill = false).heightIn(max = 520.dp))
                    .padding(horizontal = horizontalEdge, vertical = if (isLandscape) 3.dp else 4.dp),
            ) {
                items(displayedTiles, key = { it.key }) { tile ->
                    PauseTileCard(tile = tile, compactHeight = compactHeight)
                }
            }

            // 4. Bottom Controls Row: Quick Slot (Landscape) + Extended Menu Toggle + Customize (Touch Overlay is strictly 1P)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalEdge, vertical = if (isLandscape) 3.dp else 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isLandscape) {
                    Row(
                        modifier = Modifier
                            .height(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(colors.surface2)
                            .border(1.dp, colors.line, RoundedCornerShape(11.dp))
                            .clickable { subDialog = PauseSubDialog.SLOTS }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(Icons.Filled.Layers, contentDescription = null, tint = colors.green, modifier = Modifier.size(15.dp))
                        Text(stringResource(R.string.pause_quick_slot_fmt, activeQuickSlot), color = colors.green, fontFamily = WatermelonMono, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Extended Menu Switch Pill
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(if (isLandscape) 38.dp else 40.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(colors.surface2)
                        .border(1.dp, colors.line, RoundedCornerShape(11.dp))
                        .clickable { NeogeoPrefs.updateCoreConfig { it.copy(extendedPauseMenu = !isExtended) } }
                        .padding(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f, fill = false)) {
                        Icon(Icons.Filled.DashboardCustomize, contentDescription = null, tint = if (isExtended) colors.green else colors.text2, modifier = Modifier.size(15.dp))
                        Text(
                            text = stringResource(R.string.pause_extended_menu),
                            color = colors.text,
                            fontFamily = SpaceGrotesk,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        StormHintTrigger(
                            title = stringResource(R.string.pause_extended_menu),
                            message = stringResource(R.string.general_extended_pause_sub),
                            iconSize = 14.dp,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Switch(
                        checked = isExtended,
                        onCheckedChange = { v -> NeogeoPrefs.updateCoreConfig { it.copy(extendedPauseMenu = v) } },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.green,
                            checkedTrackColor = colors.greenDim,
                            uncheckedThumbColor = colors.text,
                            uncheckedTrackColor = colors.line,
                        ),
                    )
                }

                // Customize Button
                Box(
                    modifier = Modifier
                        .height(if (isLandscape) 38.dp else 40.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(colors.surface2)
                        .border(1.dp, colors.line, RoundedCornerShape(11.dp))
                        .bouncingClickable { subDialog = PauseSubDialog.CUSTOMIZER }
                        .padding(horizontal = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(Icons.Filled.Tune, contentDescription = null, tint = colors.green, modifier = Modifier.size(15.dp))
                        Text(stringResource(R.string.pause_customize), color = colors.text, fontFamily = SpaceGrotesk, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .stormHorizontalSafePadding()
                .padding(bottom = StormBackButtonBottomPadding),
            contentAlignment = Alignment.Center,
        ) {
            UnifiedBackButton(onClick = onResume)
        }
    }

    // Confirmation Dialog for Reset / Exit (1:1 STORM NEOGEO PauseConfirmationModal)
    if (confirmAction != ConfirmAction.NONE) {
        val isReset = confirmAction == ConfirmAction.RESET
        PauseConfirmationModal(
            isReset = isReset,
            onCancel = { confirmAction = ConfirmAction.NONE },
            onConfirm = {
                val act = confirmAction
                confirmAction = ConfirmAction.NONE
                if (act == ConfirmAction.RESET) onReset() else onExit()
            },
        )
    }

    // Sub-Dialogs
    when (subDialog) {
        PauseSubDialog.SLOTS -> SaveSlotsDialog(
            rom = rom,
            activeSlot = activeQuickSlot,
            raHardcoreActive = raHardcoreActive,
            onHardcoreBlocked = onHardcoreBlocked,
            onSelectActive = { slot ->
                activeQuickSlot = slot
                NeogeoPrefs.setActiveQuickSlot(slot)
            },
            onSaveSlot = { slot ->
                activeQuickSlot = slot
                NeogeoPrefs.setActiveQuickSlot(slot)
                onSaveSlot(slot)
            },
            onLoadSlot = { slot ->
                activeQuickSlot = slot
                NeogeoPrefs.setActiveQuickSlot(slot)
                onLoadSlot(slot)
                subDialog = PauseSubDialog.NONE
                onResume()
            },
            onDismiss = { subDialog = PauseSubDialog.NONE },
        )
        PauseSubDialog.VIDEO -> VideoSettingsDialog(
            system = system,
            isVulkanActive = activeBackendLabel.startsWith("Vulkan", ignoreCase = true) || cfg.graphicsBackend == 1,
            liveFrameBitmap = liveFrameBitmap,
            onConfigApplied = onConfigApplied,
            onDismiss = { subDialog = PauseSubDialog.NONE },
        )
        PauseSubDialog.AUDIO_MIXER -> AudioMixerDialog(onConfigApplied = onConfigApplied, onDismiss = { subDialog = PauseSubDialog.NONE })
        PauseSubDialog.CHEATS -> CheatsDialog(rom = rom, onCheatsUpdated = onCheatsUpdated, onDismiss = { subDialog = PauseSubDialog.NONE })
        PauseSubDialog.SENSORS -> SensorsDialog(
            system = system,
            onTriggerShake = onTriggerShake,
            onConfigApplied = onConfigApplied,
            onDismiss = { subDialog = PauseSubDialog.NONE },
        )
        PauseSubDialog.ACHIEVEMENTS -> GameAchievementsDialog(
            gameTitleFallback = rom.displayTitle,
            session = raSession,
            raHardcoreActive = raHardcoreActive,
            richPresenceText = raRichPresence,
            primedIds = raPrimedIds,
            measuredMap = raMeasuredMap,
            onToggleHardcoreMode = onToggleHardcoreMode,
            onOpenLogin = { subDialog = PauseSubDialog.NONE; onOpenRaAccount() },
            onDismiss = { subDialog = PauseSubDialog.NONE },
        )
        PauseSubDialog.CUSTOMIZER -> PauseCustomizerDialog(
            allTiles = orderedTiles,
            hiddenKeys = hiddenKeys,
            onToggleHidden = { key ->
                if (key == "settings") return@PauseCustomizerDialog
                val next = NeogeoPrefs.hiddenPauseTilesState.value.toMutableSet()
                if (next.contains(key)) next.remove(key) else next.add(key)
                NeogeoPrefs.setHiddenPauseTiles(next.toSet())
            },
            onMoveTile = { fromIndex, delta ->
                val targetIndex = fromIndex + delta
                if (fromIndex in orderedTiles.indices && targetIndex in orderedTiles.indices) {
                    val keys = orderedTiles.map { it.key }.toMutableList()
                    val moved = keys.removeAt(fromIndex)
                    keys.add(targetIndex, moved)
                    tileOrder = keys
                    NeogeoPrefs.setPauseTileOrder(keys)
                    uiPrefs.edit().putString("pause_tile_order", keys.joinToString(",")).apply()
                }
            },
            onResetAll = {
                tileOrder = emptyList()
                NeogeoPrefs.setHiddenPauseTiles(emptySet())
                NeogeoPrefs.setPauseTileOrder(emptyList())
                uiPrefs.edit().remove("pause_tile_order").apply()
            },
            onDismiss = { subDialog = PauseSubDialog.NONE },
        )
        PauseSubDialog.NONE -> {}
        PauseSubDialog.SPEED_FF -> StormSettingsChoiceDialog(
            title = stringResource(R.string.pause_fast_forward),
            icon = Icons.Filled.FastForward,
            options = com.stormneogeo.emulator.ui.common.STORM_FAST_FORWARD_SPEED_OPTIONS.map {
                StormChoiceOption(title = com.stormneogeo.emulator.ui.common.formatFastForwardSpeedLabel(it))
            },
            selectedIndex = com.stormneogeo.emulator.ui.common.STORM_FAST_FORWARD_SPEED_OPTIONS.indexOfFirst {
                kotlin.math.abs(it - cfg.fastForwardMultiplier) < 0.2f
            }.coerceAtLeast(1),
            onSelect = { idx ->
                val chosen = com.stormneogeo.emulator.ui.common.STORM_FAST_FORWARD_SPEED_OPTIONS.getOrElse(idx) { 2.0f }
                NeogeoPrefs.updateCoreConfig { it.copy(fastForwardMultiplier = chosen) }
                onConfigApplied()
            },
            onDismiss = { subDialog = PauseSubDialog.NONE },
        )
        PauseSubDialog.SPEED_REWIND -> StormSettingsChoiceDialog(
            title = stringResource(R.string.pause_rewind),
            icon = Icons.Filled.History,
            options = com.stormneogeo.emulator.ui.common.STORM_REWIND_SPEED_OPTIONS.map {
                StormChoiceOption(title = com.stormneogeo.emulator.ui.common.formatRewindSpeedLabel(it))
            },
            selectedIndex = com.stormneogeo.emulator.ui.common.STORM_REWIND_SPEED_OPTIONS.indexOfFirst {
                kotlin.math.abs(it - cfg.rewindSpeedMultiplier) < 0.15f
            }.coerceAtLeast(1),
            onSelect = { idx ->
                val chosen = com.stormneogeo.emulator.ui.common.STORM_REWIND_SPEED_OPTIONS.getOrElse(idx) { 1.0f }
                NeogeoPrefs.updateCoreConfig { it.copy(rewindSpeedMultiplier = chosen) }
                onConfigApplied()
            },
            onDismiss = { subDialog = PauseSubDialog.NONE },
        )
    }
}

@Composable
private fun PauseTileCard(
    tile: PauseTileItem,
    compactHeight: Boolean,
) {
    val colors = watermelon
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val tileSurface = when {
        tile.lockedInHardcore -> colors.surface2.copy(alpha = 0.55f)
        tile.destructive -> lerp(colors.surface2, colors.red, if (colors.isDark) 0.16f else 0.12f)
        else -> colors.surface2
    }
    val borderCol = when {
        isFocused -> colors.green
        tile.lockedInHardcore -> Color(0xFFFACC15).copy(alpha = 0.35f)
        tile.destructive -> colors.red.copy(alpha = 0.45f)
        else -> colors.line
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (compactHeight) 68.dp else 78.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(tileSurface)
            .border(if (isFocused) 1.5.dp else 1.dp, borderCol, RoundedCornerShape(14.dp))
            .focusable(interactionSource = interactionSource)
            .bouncingClickable(onClick = tile.onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            StormPauseTileIcon(tileKey = tile.key, fallback = tile.icon, destructive = tile.destructive, locked = tile.lockedInHardcore, badgeSize = if (compactHeight) 28.dp else 32.dp, iconSize = if (compactHeight) 16.dp else 18.dp)
            Spacer(Modifier.height(4.dp))
            Text(
                text = tile.label,
                color = when {
                    tile.lockedInHardcore -> colors.text2.copy(alpha = 0.55f)
                    tile.destructive -> colors.red
                    else -> colors.text
                },
                fontFamily = Manrope,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                lineHeight = 13.sp,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
        if (!tile.hintText.isNullOrBlank()) {
            StormHintTrigger(
                title = tile.label,
                message = tile.hintText,
                iconSize = 13.dp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .size(22.dp),
            )
        }
        if (!tile.badge.isNullOrBlank()) {
            val badgeBg = if (tile.lockedInHardcore) Color(0x33FACC15) else colors.greenDim
            val badgeFg = if (tile.lockedInHardcore) Color(0xFFFACC15) else colors.green
            val badgeBorder = if (tile.lockedInHardcore) Color(0x66FACC15) else colors.greenLine
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .clip(RoundedCornerShape(5.dp))
                    .background(badgeBg)
                    .border(1.dp, badgeBorder, RoundedCornerShape(5.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            ) {
                Text(tile.badge, color = badgeFg, fontFamily = WatermelonMono, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun PauseCustomizerDialog(
    allTiles: List<PauseTileItem>,
    hiddenKeys: Set<String>,
    onToggleHidden: (String) -> Unit,
    onMoveTile: (Int, Int) -> Unit,
    onResetAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = watermelon
    StormDsDialogScaffold(
        onDismiss = onDismiss,
        title = stringResource(R.string.pause_customize),
        icon = Icons.Filled.DashboardCustomize,
        maxWidth = 760.dp,
    ) {
        Column(modifier = Modifier.weight(1f, fill = false).padding(16.dp)) {
            Column(
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                allTiles.forEachIndexed { idx, tile ->
                    val isLockedSettings = tile.key == "settings"
                    val visible = isLockedSettings || !hiddenKeys.contains(tile.key)
                    val liveHidden = NeogeoPrefs.hiddenPauseTilesState.value
                    val liveVisible = isLockedSettings || !liveHidden.contains(tile.key)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surface2)
                            .clickable(enabled = !isLockedSettings) { onToggleHidden(tile.key) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.surface)
                                .border(1.dp, colors.line, RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("#${idx + 1}", color = colors.text2, fontFamily = WatermelonMono, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(8.dp))
                        Icon(tile.icon, contentDescription = null, tint = if (tile.destructive) colors.red else colors.green, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(tile.label, color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (!tile.hintText.isNullOrBlank()) {
                            StormHintTrigger(
                                title = tile.label,
                                message = tile.hintText,
                                iconSize = 14.dp,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowUp,
                            contentDescription = null,
                            tint = if (idx > 0) colors.text else colors.text2.copy(alpha = 0.35f),
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(enabled = idx > 0) { onMoveTile(idx, -1) }
                                .padding(2.dp),
                        )
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = null,
                            tint = if (idx < allTiles.lastIndex) colors.text else colors.text2.copy(alpha = 0.35f),
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(enabled = idx < allTiles.lastIndex) { onMoveTile(idx, 1) }
                                .padding(2.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        if (isLockedSettings) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = colors.text2, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                        }
                        StormDsSwitch(
                            checked = liveVisible,
                            enabled = !isLockedSettings,
                            onCheckedChange = { if (!isLockedSettings) onToggleHidden(tile.key) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surface2)
                        .clickable(onClick = onResetAll)
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.reset), color = colors.text, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.green)
                        .clickable(onClick = onDismiss)
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.confirm), color = Color(0xFF05060A), fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                }
            }
        }
    }
}

@Composable
private fun SaveSlotsDialog(
    rom: RomEntry,
    activeSlot: Int,
    raHardcoreActive: Boolean,
    onHardcoreBlocked: (String) -> Unit,
    onSelectActive: (Int) -> Unit,
    onSaveSlot: (Int) -> Unit,
    onLoadSlot: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = watermelon
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }
    val fmt = remember { SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()) }
    val slots = remember { (1..10).toList() }

    StormDsDialogScaffold(
        onDismiss = onDismiss,
        title = stringResource(R.string.pause_slots),
        subtitle = rom.displayTitle,
        icon = Icons.Filled.Layers,
        iconTint = if (raHardcoreActive) Color(0xFFFACC15) else colors.green,
        maxWidth = 840.dp,
        maxHeightFraction = 0.85f,
        showBottomBackButton = true,
        headerAction = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (raHardcoreActive) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFFACC15).copy(alpha = 0.16f))
                            .border(1.dp, Color(0xFFFACC15).copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = Color(0xFFFACC15),
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = "HC",
                            color = Color(0xFFFACC15),
                            fontFamily = WatermelonMono,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.greenDim)
                        .border(1.dp, colors.green.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "#$activeSlot",
                        color = colors.green,
                        fontFamily = WatermelonMono,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        },
    ) {
        if (raHardcoreActive) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFFACC15).copy(alpha = 0.10f))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = Color(0xFFFACC15),
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stringResource(R.string.ra_hardcore_blocked_load_state),
                    color = Color(0xFFFACC15),
                    fontFamily = Manrope,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 160.dp),
            contentPadding = PaddingValues(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth(),
        ) {
            items(slots, key = { it }) { slot ->
                val file = remember(refreshTick, slot) { RomRepository.getStateFile(context, rom, slot) }
                val thumb = remember(refreshTick, slot) { RomRepository.getStateThumbFile(context, rom, slot) }
                val exists = file.exists() && file.length() > 0L
                val isAct = slot == activeSlot

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surface2)
                        .border(
                            width = if (isAct) 1.5.dp else 1.dp,
                            color = if (isAct) colors.green else colors.line,
                            shape = RoundedCornerShape(14.dp),
                        )
                        .clickable { onSelectActive(slot) },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3f)
                            .background(Color(0xFF0A0E17)),
                        contentAlignment = Alignment.Center,
                    ) {
                        val thumbPath = thumb.absolutePath
                        val bmp by produceState<ImageBitmap?>(initialValue = null, key1 = thumbPath, key2 = refreshTick) {
                            value = withContext(Dispatchers.IO) {
                                val thumbFile = File(thumbPath)
                                if (!thumbFile.exists() || thumbFile.length() <= 0L) return@withContext null
                                val opts = BitmapFactory.Options().apply {
                                    inPreferredConfig = Bitmap.Config.RGB_565
                                    inSampleSize = 2
                                }
                                BitmapFactory.decodeFile(thumbPath, opts)?.asImageBitmap()
                            }
                        }
                        val decodedThumb = bmp
                        if (decodedThumb != null) {
                            Image(
                                bitmap = decodedThumb,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Filled.Layers,
                                    contentDescription = null,
                                    tint = colors.text3.copy(alpha = 0.45f),
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = "#$slot",
                                    color = colors.text3,
                                    fontFamily = WatermelonMono,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        // Top-left slot pill
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(7.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color.Black.copy(alpha = 0.72f))
                                .border(
                                    1.dp,
                                    if (isAct) colors.green.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.16f),
                                    RoundedCornerShape(7.dp),
                                )
                                .padding(horizontal = 7.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = "#$slot",
                                color = if (isAct) colors.green else Color.White,
                                fontFamily = WatermelonMono,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        // Top-right Save & Delete actions
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(7.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.72f))
                                    .border(1.dp, colors.green.copy(alpha = 0.5f), CircleShape)
                                    .clickable {
                                        onSelectActive(slot)
                                        onSaveSlot(slot)
                                        refreshTick++
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Save,
                                    contentDescription = stringResource(R.string.save),
                                    tint = colors.green,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            if (exists) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.72f))
                                        .border(1.dp, colors.red.copy(alpha = 0.55f), CircleShape)
                                        .clickable {
                                            runCatching { file.delete() }
                                            runCatching { thumb.delete() }
                                            refreshTick++
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = stringResource(R.string.vk_mgr_delete),
                                        tint = colors.red,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.pause_quick_slot_fmt, slot),
                            color = colors.text,
                            fontFamily = SpaceGrotesk,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val timeText = if (exists) {
                            val mod = file.lastModified()
                            val rel = DateUtils.getRelativeTimeSpanString(
                                mod,
                                System.currentTimeMillis(),
                                DateUtils.MINUTE_IN_MILLIS,
                                DateUtils.FORMAT_ABBREV_RELATIVE,
                            ).toString()
                            "${fmt.format(Date(mod))} - $rel"
                        } else {
                            stringResource(R.string.empty_slot)
                        }
                        Text(
                            text = timeText,
                            color = colors.text2,
                            fontFamily = WatermelonMono,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.greenDim)
                                    .border(1.dp, colors.green.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                    .clickable {
                                        onSelectActive(slot)
                                        onSaveSlot(slot)
                                        refreshTick++
                                    }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.save),
                                    color = colors.green,
                                    fontFamily = SpaceGrotesk,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                            }
                            if (exists) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (raHardcoreActive) colors.surface else colors.green)
                                        .border(
                                            1.dp,
                                            if (raHardcoreActive) Color(0xFFFACC15).copy(alpha = 0.55f) else colors.green,
                                            RoundedCornerShape(8.dp),
                                        )
                                        .clickable {
                                            if (raHardcoreActive) {
                                                onHardcoreBlocked(context.getString(R.string.ra_hardcore_blocked_load_state))
                                            } else {
                                                onSelectActive(slot)
                                                onLoadSlot(slot)
                                            }
                                        }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (raHardcoreActive) "HC" else stringResource(R.string.load),
                                        color = if (raHardcoreActive) Color(0xFFFACC15) else Color(0xFF05060A),
                                        fontFamily = SpaceGrotesk,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoSettingsDialog(
    system: ConsoleSystem,
    isVulkanActive: Boolean,
    liveFrameBitmap: Bitmap? = null,
    onConfigApplied: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = watermelon
    val context = LocalContext.current
    val cfg = NeogeoPrefs.coreConfigState.value
    val overlayProf = NeogeoPrefs.getOverlayProfile(system)
    val activeFilter = overlayProf.shaderOverlay
    val displayRefreshHz = remember { readDisplayRefreshHz(context) }
    val interlock = computeVideoInterlockState(
        cfg = cfg,
        activeSlangpPath = overlayProf.retroArchShaderPath,
        effectiveFilter = activeFilter,
        isVulkan = isVulkanActive,
        displayRefreshHz = displayRefreshHz,
        fsrQualityMode = cfg.fsrQualityMode,
        fsrSharpness = cfg.fsrSharpness,
    )
    val clearSlangp: () -> Unit = {
        NeogeoPrefs.updateOverlayProfile(system) { it.copy(retroArchShaderPath = "") }
        runCatching { NativeCore.nativeSetRetroArchShader("") }
        onConfigApplied()
    }
    var showShaderGalleryCat by remember { mutableStateOf<ShaderGalleryCategory?>(null) }
    val paletteCount = remember { NativeCore.nativeGetDmgPaletteCount().coerceAtLeast(1) }
    val upscaleModes = listOf(
        NativeCore.UPSCALE_NONE to R.string.upscaler_nearest,
        NativeCore.UPSCALE_XBRZ to R.string.upscaler_xbrz,
        NativeCore.UPSCALE_SCALE_EPX to R.string.upscaler_scale2x,
        NativeCore.UPSCALE_MMPX to R.string.upscaler_mmpx,
        NativeCore.UPSCALE_LCD_HD to R.string.upscaler_lcd_hd,
        NativeCore.UPSCALE_CRT_HD to R.string.upscaler_crt_hd,
    )
    val filterModes = listOf(
        NativeCore.FILTER_RGB_SUBPIXEL to R.string.filter_rgb_subpixel,
        NativeCore.FILTER_LCD_GRID to R.string.filter_lcd_grid,
        NativeCore.FILTER_SHARP_BILINEAR to R.string.filter_sharp_bilinear,
        NativeCore.FILTER_CRT_SCANLINES to R.string.filter_crt_scanlines,
        NativeCore.FILTER_XBRZ_LITE to R.string.filter_xbrz_lite,
        NativeCore.FILTER_NEAREST to R.string.filter_nearest,
        NativeCore.FILTER_BILINEAR to R.string.filter_bilinear,
        NativeCore.FILTER_FSR1 to R.string.filter_fsr1,
        NativeCore.FILTER_FSR3 to R.string.filter_fsr3,
    )
val fsrQualities = listOf(
        NativeCore.FSR_QUALITY_NATIVE to R.string.vid_fsr_q_native,
        NativeCore.FSR_QUALITY_SUPER_QUALITY to R.string.vid_fsr_q_super,
        NativeCore.FSR_QUALITY_QUALITY to R.string.vid_fsr_q_quality,
        NativeCore.FSR_QUALITY_BALANCED to R.string.vid_fsr_q_balanced,
        NativeCore.FSR_QUALITY_PERFORMANCE to R.string.vid_fsr_q_performance,
        NativeCore.FSR_QUALITY_ULTRA_PERFORMANCE to R.string.vid_fsr_q_ultra_perf,
    )
    var showFsrQualityChoice by remember { mutableStateOf(false) }
    var showDepth3dModeChoice by remember { mutableStateOf(false) }
    var showDepth3dStrengthChoice by remember { mutableStateOf(false) }
    var showPokeMiniPaletteChoice by remember { mutableStateOf(false) }
    var showBezelPicker by remember { mutableStateOf(false) }
    val bezelCtx = LocalContext.current
    val bezelScope = rememberCoroutineScope()
    var pendingBezelSys by remember { mutableStateOf(system) }
    val bezelImportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val targetSys = pendingBezelSys
            bezelScope.launch {
                com.stormneogeo.emulator.ui.emulator.skin.BezelRepository.importCustomBezel(bezelCtx, uri, targetSys)?.let { path ->
                    NeogeoPrefs.updateOverlayProfile(targetSys) {
                        it.copy(
                            bezelStyle = com.stormneogeo.emulator.ui.emulator.skin.SystemBezelStyle.CUSTOM.key,
                            customBezelPath = path,
                        )
                    }
                    onConfigApplied()
                }
            }
        }
    }

    StormDsDialogScaffold(
        onDismiss = onDismiss,
        title = stringResource(R.string.set_video_title),
        icon = Icons.Filled.Tune,
        maxWidth = 760.dp,
    ) {
        Column(
            modifier = Modifier.weight(1f, fill = false).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {

                VideoInterlockBanner(
                    state = interlock,
                    compact = true,
                    onClearSlangp = clearSlangp,
                    onSwitchToBalanced = {
                        applyBalancedProfile()
                        onConfigApplied()
                    },
                )

                val curBezelStyle = com.stormneogeo.emulator.ui.emulator.skin.SystemBezelStyle.fromKey(
                    NeogeoPrefs.getOverlayProfile(system).bezelStyle,
                )
                val autoSB = NeogeoPrefs.autoSkinBezelOrientationState.value
                val skinSummary = when {
                    autoSB -> stringResource(R.string.auto_skin_bezel_title)
                    cfg.consoleSkinEnabled -> com.stormneogeo.emulator.ui.emulator.skin.Skin3DRepository.displayLabel(context, system, NeogeoPrefs.getSkinKey(system))
                    else -> stringResource(curBezelStyle.labelRes)
                }
                StormDsPreferenceCard(
                    title = stringResource(R.string.skin_bezel_unified_title),
                    summary = "$skinSummary - ${stringResource(R.string.skin_bezel_unified_desc)}",
                    horizontalPadding = 0.dp,
                    onClick = { showBezelPicker = true },
                )

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.vid_scale), color = colors.text, fontFamily = WatermelonMono, fontSize = 11.5.sp)
                    StormHintTrigger(title = stringResource(R.string.vid_scale), message = stringResource(R.string.hint_pause_res_scale), iconSize = 14.dp, modifier = Modifier.size(22.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(1, 2, 3, 4).forEach { sc ->
                        val sel = cfg.resolutionScale == sc
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (sel) colors.green else colors.surface2)
                                .border(1.dp, if (sel) colors.green else colors.line, RoundedCornerShape(9.dp))
                                .clickable {
                                    NeogeoPrefs.updateCoreConfig {
                                        val nextMode = if (sc > 1 && it.upscaleMode == NativeCore.UPSCALE_NONE) NativeCore.UPSCALE_XBRZ else it.upscaleMode
                                        it.copy(resolutionScale = sc, upscaleMode = nextMode)
                                    }
                                    onConfigApplied()
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("${sc}x", color = if (sel) Color(0xFF05060A) else colors.text, fontFamily = WatermelonMono, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.vid_upscaler), color = colors.text, fontFamily = WatermelonMono, fontSize = 11.5.sp)
                    StormHintTrigger(title = stringResource(R.string.vid_upscaler), message = stringResource(R.string.hint_pause_upscaler), iconSize = 14.dp, modifier = Modifier.size(22.dp))
                }
                upscaleModes.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        pair.forEach { (id, titleRes) ->
                            val sel = cfg.upscaleMode == id
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (sel) colors.greenDim else colors.surface2)
                                    .border(1.dp, if (sel) colors.green else colors.line, RoundedCornerShape(9.dp))
                                    .clickable {
                                        NeogeoPrefs.updateCoreConfig {
                                            val nextScale = if (id != NativeCore.UPSCALE_NONE && it.resolutionScale < 2) 2 else it.resolutionScale
                                            it.copy(upscaleMode = id, resolutionScale = nextScale)
                                        }
                                        onConfigApplied()
                                    }
                                    .padding(vertical = 8.dp, horizontal = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(stringResource(titleRes), color = if (sel) colors.green else colors.text, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                }

                var dmgPalSlider by remember(cfg.dmgPaletteIndex) {
                    mutableFloatStateOf(cfg.dmgPaletteIndex.toFloat())
                }
                val previewPalIndex = dmgPalSlider.roundToInt().coerceIn(0, paletteCount - 1)
                val palName = NativeCore.nativeGetDmgPaletteName(previewPalIndex) ?: "DMG Olive"
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.pause_dmg_palette_fmt, previewPalIndex + 1, paletteCount), color = colors.text, fontSize = 12.sp)
                        StormHintTrigger(title = stringResource(R.string.vid_dmg_palette_title), message = stringResource(R.string.hint_pause_palette), iconSize = 14.dp, modifier = Modifier.size(22.dp))
                    }
                    Text(palName, color = colors.green, fontFamily = WatermelonMono, fontSize = 11.sp)
                }
                Slider(
                    value = dmgPalSlider,
                    onValueChange = { v -> dmgPalSlider = v },
                    onValueChangeFinished = {
                        val clamped = dmgPalSlider.roundToInt().coerceIn(0, paletteCount - 1)
                        dmgPalSlider = clamped.toFloat()
                        NeogeoPrefs.updateCoreConfig { it.copy(dmgPaletteIndex = clamped) }
                        onConfigApplied()
                    },
                    valueRange = 0f..(paletteCount - 1).toFloat(),
                    colors = SliderDefaults.colors(thumbColor = colors.green, activeTrackColor = colors.green),
                )

                var lcdGhostSlider by remember(cfg.lcdGhosting) {
                    mutableFloatStateOf(cfg.lcdGhosting.toFloat())
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.pause_lcd_ghosting), color = colors.text, fontSize = 12.sp)
                        StormHintTrigger(title = stringResource(R.string.pause_lcd_ghosting), message = stringResource(R.string.hint_setting_lcd_ghosting), iconSize = 14.dp, modifier = Modifier.size(22.dp))
                    }
                    Text("${lcdGhostSlider.roundToInt().coerceIn(0, 100)}%", color = colors.green, fontFamily = WatermelonMono, fontSize = 11.sp)
                }
                Slider(
                    value = lcdGhostSlider,
                    onValueChange = { v -> lcdGhostSlider = v },
                    onValueChangeFinished = {
                        val clamped = lcdGhostSlider.roundToInt().coerceIn(0, 100)
                        lcdGhostSlider = clamped.toFloat()
                        NeogeoPrefs.updateCoreConfig { it.copy(lcdGhosting = clamped) }
                        onConfigApplied()
                    },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(thumbColor = colors.green, activeTrackColor = colors.green),
                )

                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.pause_sgb_borders), color = colors.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    StormHintTrigger(title = stringResource(R.string.pause_sgb_borders), message = stringResource(R.string.hint_pause_sgb_borders), iconSize = 14.dp, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(4.dp))
                    WatermelonSwitch(
                        checked = cfg.sgbBorders,
                        onCheckedChange = { c ->
                            NeogeoPrefs.updateCoreConfig { it.copy(sgbBorders = c) }
                            onConfigApplied()
                        },
                    )
                }

                // RetroArch .slangp Shader Selector & Live Preview Gallery
                val activeSlangpLabel = remember(overlayProf.retroArchShaderPath) {
                    if (overlayProf.retroArchShaderPath.isBlank()) {
                        ""
                    } else {
                        overlayProf.retroArchShaderPath.substringAfterLast('/').substringAfterLast('\\')
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.vid_shader_preset), color = colors.text, fontFamily = WatermelonMono, fontSize = 11.5.sp)
                    StormHintTrigger(title = stringResource(R.string.vid_shader_preset), message = stringResource(R.string.hint_pause_shader_preset), iconSize = 14.dp, modifier = Modifier.size(22.dp))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (interlock.hasActiveSlangp) colors.greenDim else colors.surface2)
                        .border(1.dp, if (interlock.hasActiveSlangp) colors.green else colors.line, RoundedCornerShape(10.dp))
                        .clickable { showShaderGalleryCat = ShaderGalleryCategory.ALL }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Icon(Icons.Filled.AutoFixHigh, contentDescription = null, tint = colors.green, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (activeSlangpLabel.isNotBlank()) activeSlangpLabel else stringResource(R.string.off_label),
                            color = if (interlock.hasActiveSlangp) colors.green else colors.text,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.shader_gallery_title),
                            color = colors.text2,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                        )
                    }
                    Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = colors.text3, modifier = Modifier.size(18.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.vid_builtin_filter), color = colors.text, fontFamily = WatermelonMono, fontSize = 11.5.sp)
                        StormHintTrigger(title = stringResource(R.string.vid_builtin_filter), message = stringResource(R.string.hint_pause_builtin_filter), iconSize = 14.dp, modifier = Modifier.size(22.dp))
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.greenDim)
                            .border(1.dp, colors.green.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                            .clickable { showShaderGalleryCat = ShaderGalleryCategory.BUILTIN }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(stringResource(R.string.shader_preview_mode_after), color = colors.green, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (interlock.builtinFiltersLocked) {
                    InterlockInlineHint(
                        message = stringResource(R.string.video_interlock_locked_by_slangp),
                        actionLabel = stringResource(R.string.video_interlock_clear_slangp),
                        isWarning = true,
                        onAction = clearSlangp,
                    )
                }
                filterModes.forEach { (id, titleRes) ->
                    val sel = activeFilter == id
                    val isFsr3 = id == NativeCore.FILTER_FSR3
                    val lockedByMaxPerf = isFsr3 && interlock.isMaxPerformance
                    val rowEnabled = !interlock.builtinFiltersLocked && !lockedByMaxPerf
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (rowEnabled) 1f else 0.48f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (sel) colors.greenDim else colors.surface2)
                            .border(1.dp, if (sel) colors.green else colors.line, RoundedCornerShape(9.dp))
                            .clickable(enabled = rowEnabled) {
                                NeogeoPrefs.updateOverlayProfile(system) { it.copy(shaderOverlay = id, retroArchShaderPath = "") }
                                NeogeoPrefs.updateCoreConfig { it.copy(videoFilter = id) }
                                runCatching { NativeCore.nativeSetRetroArchShader("") }
                                onConfigApplied()
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = stringResource(titleRes),
                            color = if (sel) colors.green else colors.text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        if (lockedByMaxPerf && !interlock.builtinFiltersLocked) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color(0xFFF59E0B).copy(alpha = 0.2f))
                                    .padding(horizontal = 5.dp, vertical = 2.dp),
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(10.dp))
                                Text(
                                    text = stringResource(R.string.video_interlock_locked_by_max_perf_tag),
                                    color = Color(0xFFF59E0B),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                if (interlock.hasActiveSlangp) {
                    InterlockInlineHint(
                        message = stringResource(R.string.video_interlock_locked_by_slangp),
                        actionLabel = stringResource(R.string.video_interlock_clear_slangp),
                        isWarning = true,
                        onAction = clearSlangp,
                    )
                } else if (!interlock.isFsrFilter) {
                    InterlockInlineHint(message = stringResource(R.string.fsr_interlock_requires_fsr))
                }
                val activeFsrPill = stringResource(
                    fsrQualities.getOrElse(cfg.fsrQualityMode.coerceIn(0, 5)) { fsrQualities.first() }.second,
                )
                StormDsPreferenceCard(
                    title = stringResource(R.string.vid_fsr_quality),
                    summary = activeFsrPill,
                    enabled = !interlock.fsrParamsLocked,
                    horizontalPadding = 0.dp,
                    onClick = { showFsrQualityChoice = true },
                )

                var fsrSharpnessSlider by remember(cfg.fsrSharpness) {
                    mutableFloatStateOf(cfg.fsrSharpness.toFloat())
                }
                Column(modifier = Modifier.fillMaxWidth().alpha(if (interlock.fsrParamsLocked) 0.48f else 1f)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.vid_fsr_sharpness), color = colors.text, fontSize = 12.sp)
                            StormHintTrigger(title = stringResource(R.string.vid_fsr_sharpness), message = stringResource(R.string.hint_setting_fsr_sharpness), iconSize = 14.dp, modifier = Modifier.size(22.dp))
                        }
                        Text("${fsrSharpnessSlider.roundToInt().coerceIn(0, 100)}%", color = colors.green, fontFamily = WatermelonMono, fontSize = 11.sp)
                    }
                    Slider(
                        value = fsrSharpnessSlider,
                        onValueChange = { v -> fsrSharpnessSlider = v },
                        onValueChangeFinished = {
                            val clamped = fsrSharpnessSlider.roundToInt().coerceIn(0, 100)
                            fsrSharpnessSlider = clamped.toFloat()
                            NeogeoPrefs.updateCoreConfig { it.copy(fsrSharpness = clamped) }
                            onConfigApplied()
                        },
                        enabled = !interlock.fsrParamsLocked,
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(thumbColor = colors.green, activeTrackColor = colors.green),
                    )
                }

                val frameGenEnabled = !interlock.frameGenLocked
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (frameGenEnabled) 1f else 0.48f)
                        .clickable(enabled = frameGenEnabled) {
                            NeogeoPrefs.updateCoreConfig { it.copy(frameGenerationEnabled = !cfg.frameGenerationEnabled) }
                            onConfigApplied()
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(stringResource(R.string.vid_frame_gen_title), color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = stringResource(
                                if (interlock.frameGenLocked) R.string.video_interlock_frame_gen_locked_max_perf
                                else R.string.vid_frame_gen_sub
                            ),
                            color = if (interlock.frameGenLocked) Color(0xFFF59E0B) else colors.text2,
                            fontSize = 10.5.sp,
                        )
                    }
                    StormHintTrigger(title = stringResource(R.string.vid_frame_gen_title), message = stringResource(R.string.hint_pause_frame_gen), iconSize = 14.dp, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(4.dp))
                    StormDsSwitch(
                        checked = cfg.frameGenerationEnabled && frameGenEnabled,
                        enabled = frameGenEnabled,
                        onCheckedChange = { c ->
                            NeogeoPrefs.updateCoreConfig { it.copy(frameGenerationEnabled = c) }
                            onConfigApplied()
                        },
                    )
                }
                if (interlock.showVulkanLowHzWarning) {
                    InterlockInlineHint(
                        message = stringResource(R.string.video_interlock_frame_gen_vulkan_hz_warn),
                        isWarning = true,
                    )
                }

                // 3D Depth Mode & Intensity (1:1 STORM NEOGEO)
                val depthModeResList = listOf(
                    R.string.vid_depth3d_mode_off,
                    R.string.vid_depth3d_mode_gyro,
                    R.string.vid_depth3d_mode_anaglyph,
                    R.string.vid_depth3d_mode_sbs,
                )
                Text(stringResource(R.string.vid_depth3d_section), color = colors.text2, fontFamily = WatermelonMono, fontSize = 11.sp)
                StormDsPreferenceCard(
                    title = stringResource(R.string.vid_depth3d_mode_title),
                    summary = stringResource(depthModeResList[cfg.depth3dMode.coerceIn(0, 3)]),
                    horizontalPadding = 0.dp,
                    onClick = { showDepth3dModeChoice = true },
                )
                if (cfg.depth3dMode != 0) {
                    StormDsPreferenceCard(
                        title = stringResource(R.string.vid_depth3d_strength_title),
                        summary = "${cfg.depth3dStrength}%",
                        horizontalPadding = 0.dp,
                        onClick = { showDepth3dStrengthChoice = true },
                    )
                }

                if (system == ConsoleSystem.NGPC) {
                    val pmPalIdx = cfg.pokeminiPaletteIndex.coerceIn(0, POKEMINI_PALETTE_RES_IDS.lastIndex)
                    StormDsPreferenceCard(
                        title = stringResource(R.string.pokemini_lcd_palette),
                        summary = stringResource(POKEMINI_PALETTE_RES_IDS[pmPalIdx]),
                        horizontalPadding = 0.dp,
                        onClick = { showPokeMiniPaletteChoice = true },
                    )
                }
            }
        }

    if (showPokeMiniPaletteChoice) {
        StormSettingsChoiceDialog(
            title = stringResource(R.string.pokemini_lcd_palette),
            icon = Icons.Filled.Palette,
            options = POKEMINI_PALETTE_RES_IDS.mapIndexed { idx, resId ->
                StormChoiceOption(title = "$idx - ${stringResource(resId)}")
            },
            selectedIndex = cfg.pokeminiPaletteIndex.coerceIn(0, POKEMINI_PALETTE_RES_IDS.lastIndex),
            onSelect = { idx ->
                NeogeoPrefs.updateCoreConfig { it.copy(pokeminiPaletteIndex = idx) }
                onConfigApplied()
            },
            onDismiss = { showPokeMiniPaletteChoice = false },
        )
    }

    showShaderGalleryCat?.let { galleryCat ->
        StormShaderGalleryDialog(
            initialSystem = system,
            showSystemTabs = false,
            initialCategory = galleryCat,
            liveFrameBitmap = liveFrameBitmap,
            onApplied = { _, _, _ -> onConfigApplied() },
            onDismiss = { showShaderGalleryCat = null },
        )
    }

    if (showFsrQualityChoice) {
        StormSettingsChoiceDialog(
            title = stringResource(R.string.vid_fsr_quality),
            icon = Icons.Filled.GridView,
            options = fsrQualities.map { (_, resId) -> StormChoiceOption(title = stringResource(resId)) },
            selectedIndex = cfg.fsrQualityMode.coerceIn(0, 5),
            onSelect = { idx ->
                NeogeoPrefs.updateCoreConfig { it.copy(fsrQualityMode = idx) }
                onConfigApplied()
            },
            onDismiss = { showFsrQualityChoice = false },
        )
    }

    if (showDepth3dModeChoice) {
        StormSettingsChoiceDialog(
            title = stringResource(R.string.vid_depth3d_mode_title),
            icon = Icons.Filled.GridView,
            options = listOf(
                StormChoiceOption(title = stringResource(R.string.vid_depth3d_mode_off)),
                StormChoiceOption(title = stringResource(R.string.vid_depth3d_mode_gyro)),
                StormChoiceOption(title = stringResource(R.string.vid_depth3d_mode_anaglyph)),
                StormChoiceOption(title = stringResource(R.string.vid_depth3d_mode_sbs)),
            ),
            selectedIndex = cfg.depth3dMode.coerceIn(0, 3),
            onSelect = { idx ->
                NeogeoPrefs.updateCoreConfig { it.copy(depth3dMode = idx) }
                onConfigApplied()
            },
            onDismiss = { showDepth3dModeChoice = false },
        )
    }

    if (showDepth3dStrengthChoice) {
        val strengths = listOf(25, 50, 75, 100)
        val selIdx = strengths.indexOf(cfg.depth3dStrength).let { if (it >= 0) it else 1 }
        StormSettingsChoiceDialog(
            title = stringResource(R.string.vid_depth3d_strength_title),
            icon = Icons.Filled.GridView,
            options = strengths.map { pct -> StormChoiceOption(title = "$pct%") },
            selectedIndex = selIdx,
            onSelect = { idx ->
                val chosen = strengths.getOrElse(idx) { 50 }
                NeogeoPrefs.updateCoreConfig { it.copy(depth3dStrength = chosen) }
                onConfigApplied()
            },
            onDismiss = { showDepth3dStrengthChoice = false },
        )
    }

    if (showBezelPicker) {
        com.stormneogeo.emulator.ui.emulator.skin.UnifiedSkinBezelDialog(
            initialSystem = system,
            initialSection = 0,
            onDismiss = {
                showBezelPicker = false
                onConfigApplied()
            },
            onImportCustomPng = { targetSys ->
                pendingBezelSys = targetSys
                bezelImportLauncher.launch(arrayOf("image/*"))
            },
        )
    }
}

@Composable
private fun AudioMixerDialog(
    onConfigApplied: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = watermelon
    val cfg = NeogeoPrefs.coreConfigState.value
    val chNameResIds = listOf(
        R.string.audio_ch_psg1,
        R.string.audio_ch_psg2,
        R.string.audio_ch_psg3,
        R.string.audio_ch_psg4,
        R.string.audio_ch_aux_a,
        R.string.audio_ch_aux_b,
    )

    StormDsDialogScaffold(
        onDismiss = onDismiss,
        title = stringResource(R.string.set_audio_title),
        icon = Icons.Filled.GraphicEq,
        maxWidth = 460.dp,
        fillHeight = false,
    ) {
        Column(
            modifier = Modifier.weight(1f, fill = false).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.aud_enable), color = colors.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                StormHintTrigger(title = stringResource(R.string.aud_enable), message = stringResource(R.string.hint_setting_aud_enable), iconSize = 14.dp, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(4.dp))
                StormDsSwitch(
                    checked = !cfg.audioMuted,
                    onCheckedChange = { enabled ->
                        val muted = !enabled
                        NeogeoPrefs.updateCoreConfig { it.copy(audioMuted = muted) }
                        NativeCore.nativeAudioPause(muted)
                    },
                )
            }

            var masterVolSlider by remember(cfg.masterVolume) {
                mutableFloatStateOf(cfg.masterVolume)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.aud_master), color = colors.text, fontSize = 12.5.sp)
                    StormHintTrigger(title = stringResource(R.string.aud_master), message = stringResource(R.string.hint_setting_aud_master), iconSize = 14.dp, modifier = Modifier.size(22.dp))
                }
                Text("${(masterVolSlider * 100).roundToInt()}%", color = colors.green, fontFamily = WatermelonMono, fontSize = 11.sp)
            }
            Slider(
                value = masterVolSlider,
                onValueChange = { v -> masterVolSlider = v },
                onValueChangeFinished = {
                    NeogeoPrefs.updateCoreConfig { it.copy(masterVolume = masterVolSlider) }
                    onConfigApplied()
                },
                valueRange = 0f..1.5f,
                colors = SliderDefaults.colors(thumbColor = colors.green, activeTrackColor = colors.green),
            )

            chNameResIds.forEachIndexed { idx, nameRes ->
                val vol = cfg.channelVolumes.getOrElse(idx) { 1f }
                var chVolSlider by remember(vol) { mutableFloatStateOf(vol) }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Text(stringResource(nameRes), color = colors.text2, fontSize = 12.sp)
                        StormHintTrigger(title = stringResource(nameRes), message = stringResource(R.string.hint_pause_audio_channel), iconSize = 14.dp, modifier = Modifier.size(22.dp))
                    }
                    Text("${(chVolSlider * 100).roundToInt()}%", color = colors.green, fontFamily = WatermelonMono, fontSize = 11.sp)
                }
                Slider(
                    value = chVolSlider,
                    onValueChange = { v -> chVolSlider = v },
                    onValueChangeFinished = {
                        val next = NeogeoPrefs.coreConfigState.value.channelVolumes.toMutableList()
                        while (next.size < 6) next.add(1f)
                        next[idx] = chVolSlider
                        NeogeoPrefs.updateCoreConfig { it.copy(channelVolumes = next) }
                        onConfigApplied()
                    },
                    valueRange = 0f..1.5f,
                    colors = SliderDefaults.colors(thumbColor = colors.green, activeTrackColor = colors.green),
                )
            }
        }
    }
}

@Composable
private fun CheatsDialog(
    rom: RomEntry,
    onCheatsUpdated: (List<CheatItem>) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = watermelon
    val context = LocalContext.current
    val key = remember(rom) { RomRepository.getRomStorageKey(rom) }
    var cheats by remember { mutableStateOf(NeogeoPrefs.getCheatsForRom(key)) }
    var newName by remember { mutableStateOf("") }
    val nameFocus = remember { FocusRequester() }
    val codeFocus = remember { FocusRequester() }
    var newCode by remember { mutableStateOf(TextFieldValue("")) }

    StormDsDialogScaffold(
        onDismiss = onDismiss,
        title = stringResource(R.string.pause_cheats),
        icon = Icons.Filled.Build,
        maxWidth = 760.dp,
    ) {
        Column(
            modifier = Modifier.weight(1f, fill = false).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val tfColors = TextFieldDefaults.outlinedTextFieldColors(
                textColor = colors.text,
                focusedBorderColor = colors.green,
                unfocusedBorderColor = colors.line,
                focusedLabelColor = colors.green,
                unfocusedLabelColor = colors.text2,
            )
            OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text(stringResource(R.string.cheat_name_hint)) }, singleLine = true, colors = tfColors, modifier = Modifier.fillMaxWidth().stormGamepadTextField(nameFocus, singleLine = true))
            OutlinedTextField(
                value = newCode,
                onValueChange = { newCode = it },
                label = { Text(stringResource(R.string.cheat_code_hint)) },
                singleLine = false,
                minLines = 2,
                maxLines = 8,
                textStyle = TextStyle(fontFamily = WatermelonMono, color = colors.text, fontSize = 13.sp),
                colors = tfColors,
                modifier = Modifier.fillMaxWidth().stormGamepadTextField(codeFocus, singleLine = false),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surface2)
                        .border(1.dp, colors.green.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                        .clickable {
                            val base = newCode.text.trimEnd('\r', '\n')
                            val nextText = if (base.isEmpty()) "" else "$base\n"
                            newCode = TextFieldValue(text = nextText, selection = TextRange(nextText.length))
                            runCatching { codeFocus.requestFocus() }
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.PlaylistAdd, contentDescription = null, tint = colors.green, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.cheat_add_to_code), color = colors.green, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.green)
                        .clickable {
                            val clean = newCode.text.trim()
                            if (clean.isNotBlank()) {
                                val next = cheats + CheatItem(UUID.randomUUID().toString(), newName.ifBlank { context.getString(R.string.cheat_default_name_fmt, cheats.size + 1) }, clean, true)
                                cheats = next
                                NeogeoPrefs.saveCheatsForRom(key, next)
                                onCheatsUpdated(next)
                                newName = ""; newCode = TextFieldValue("")
                            }
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = Color(0xFF05060A), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_add), color = Color(0xFF05060A), fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    }
                }
            }
            cheats.forEach { item ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(colors.surface2).padding(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.name, color = colors.text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(item.code, color = colors.text2, fontFamily = WatermelonMono, fontSize = 10.5.sp)
                    }
                    StormHintTrigger(title = item.name, message = stringResource(R.string.hint_pause_cheat_toggle), iconSize = 14.dp, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(4.dp))
                    StormDsSwitch(checked = item.enabled, onCheckedChange = { c ->
                        val next = cheats.map { if (it.id == item.id) it.copy(enabled = c) else it }
                        cheats = next; NeogeoPrefs.saveCheatsForRom(key, next); onCheatsUpdated(next)
                    })
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Filled.Delete, contentDescription = null, tint = colors.red, modifier = Modifier.size(20.dp).clickable {
                        val next = cheats.filterNot { it.id == item.id }
                        cheats = next; NeogeoPrefs.saveCheatsForRom(key, next); onCheatsUpdated(next)
                    })
                }
            }
        }
    }
}

@Composable
private fun SensorsDialog(
    system: ConsoleSystem,
    onTriggerShake: (() -> Unit)?,
    onConfigApplied: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = watermelon
    val cfg = NeogeoPrefs.coreConfigState.value
    StormDsDialogScaffold(
        onDismiss = onDismiss,
        title = stringResource(R.string.pause_sensors),
        icon = Icons.Filled.Sensors,
        maxWidth = 440.dp,
        fillHeight = false,
    ) {
        Column(modifier = Modifier.weight(1f, fill = false).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.sensor_rumble), color = colors.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                StormHintTrigger(title = stringResource(R.string.sensor_rumble), message = stringResource(R.string.hint_pause_rumble), iconSize = 14.dp, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(4.dp))
                StormDsSwitch(checked = cfg.rumbleEnabled, onCheckedChange = { c -> NeogeoPrefs.updateCoreConfig { it.copy(rumbleEnabled = c) } })
            }
        }
    }
}

@Composable
private fun PauseConfirmationModal(
    isReset: Boolean,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = watermelon
    val title = stringResource(if (isReset) R.string.pause_reset else R.string.pause_exit)
    val message = stringResource(if (isReset) R.string.pause_confirm_reset else R.string.pause_confirm_exit)

    BackHandler { onCancel() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onCancel() },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .padding(28.dp)
                .widthIn(max = 330.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surface)
                .border(1.dp, colors.line, RoundedCornerShape(20.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { }
                .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 16.dp),
        ) {
            Icon(
                imageVector = if (isReset) Icons.Filled.RestartAlt else Icons.AutoMirrored.Filled.Logout,
                contentDescription = null,
                tint = colors.red,
                modifier = Modifier.size(34.dp),
            )
            Text(
                text = title,
                color = colors.text,
                fontFamily = Manrope,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 10.dp),
            )
            Text(
                text = message,
                color = colors.text3,
                fontFamily = Manrope,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp),
            )
            Row(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(colors.surface2)
                        .clickable(onClick = onCancel)
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.cancel),
                        color = colors.text,
                        fontFamily = Manrope,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(9.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(colors.red)
                        .clickable(onClick = onConfirm)
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = title,
                        color = Color.White,
                        fontFamily = Manrope,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}


