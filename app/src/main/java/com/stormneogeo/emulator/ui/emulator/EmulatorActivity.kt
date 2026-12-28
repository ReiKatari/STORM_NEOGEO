package com.stormneogeo.emulator.ui.emulator

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.stormneogeo.emulator.R
import com.stormneogeo.emulator.data.BoxArtRepository
import com.stormneogeo.emulator.data.NeogeoPrefs
import com.stormneogeo.emulator.data.RaAchievementBadge
import com.stormneogeo.emulator.data.RaGameSession
import com.stormneogeo.emulator.data.RetroAchievementsClient
import com.stormneogeo.emulator.data.RomRepository
import com.stormneogeo.emulator.data.ShaderRepository
import com.stormneogeo.emulator.model.CheatItem
import com.stormneogeo.emulator.model.ConsoleSystem
import com.stormneogeo.emulator.model.GamepadAxisBinding
import com.stormneogeo.emulator.model.PhysicalAction
import com.stormneogeo.emulator.model.RomEntry
import com.stormneogeo.emulator.ui.common.stormBottomSystemBarPadding
import com.stormneogeo.emulator.ui.common.stormHorizontalSafePadding
import com.stormneogeo.emulator.ui.common.stormTopSystemBarPadding
import com.stormneogeo.emulator.ui.emulator.overlay.LayoutEditorActivity
import com.stormneogeo.emulator.ui.emulator.overlay.OverlayPickerDialog
import com.stormneogeo.emulator.ui.emulator.overlay.VirtualGamepadOverlay
import com.stormneogeo.emulator.ui.emulator.skin.ConsoleSkinOverlayView
import com.stormneogeo.emulator.ui.emulator.skin.NeogeoSkinId
import com.stormneogeo.emulator.ui.emulator.skin.UnifiedSkinBezelDialog
import com.stormneogeo.emulator.ui.emulator.skin.computeGameViewportRect
import com.stormneogeo.emulator.ui.ra.RaActiveLeaderboardData
import com.stormneogeo.emulator.ui.ra.RaChallengeOverlayStrip
import com.stormneogeo.emulator.ui.ra.RaLeaderboardTrackerPill
import com.stormneogeo.emulator.ui.ra.RaMeasuredPill
import com.stormneogeo.emulator.ui.ra.RaMeasuredProgress
import com.stormneogeo.emulator.ui.ra.RaStartupSessionBanner
import com.stormneogeo.emulator.ui.ra.RaSwitchToHardcoreConfirmDialog
import com.stormneogeo.emulator.ui.ra.RaUnlockToastCard
import com.stormneogeo.emulator.ui.ra.RaUnlockToastData
import com.stormneogeo.emulator.ui.ra.RetroAchievementsAccountDialog
import com.stormneogeo.emulator.ui.settings.SettingsActivity
import com.stormneogeo.emulator.ui.theme.AppOrientationManager
import com.stormneogeo.emulator.ui.theme.AppThemeManager
import com.stormneogeo.emulator.ui.theme.StormWatermelonTheme
import com.stormneogeo.emulator.ui.theme.Theme
import com.stormneogeo.emulator.ui.theme.WatermelonMono
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import ru.stormgames.neogeo.NativeCore
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.LockSupport
import java.util.concurrent.locks.ReentrantLock
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.concurrent.withLock
import kotlin.math.roundToInt
import androidx.compose.animation.core.tween

class EmulatorActivity : AppCompatActivity(), SensorEventListener {
    companion object {
        const val EXTRA_ROM_JSON = "extra_rom_json"
        private const val FRAME_DURATION_NS = 16_895_999L // 59.185606 Hz Neo Geo refresh
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val activityExceptionHandler = kotlinx.coroutines.CoroutineExceptionHandler { _, throwable ->
        android.util.Log.e("StormEmu", "Uncaught coroutine error", throwable)
    }
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main + activityExceptionHandler)
    private val coreLock = ReentrantLock()
    private val vkLock = ReentrantLock()

    private var nativeHandle: Long = 0L
    private var romEntry: RomEntry? = null
    private var activeSystem: ConsoleSystem = ConsoleSystem.NEOGEO_MVS
    private var glView: GLSurfaceView? = null
    private var vkView: SurfaceView? = null
    private var shaderSource: String = ""

    private val useVulkanState = androidx.compose.runtime.mutableStateOf(false)
    private val vulkanReady = AtomicBoolean(false)
    private val pendingVkRender = AtomicBoolean(false)
    private val vkRenderFailures = java.util.concurrent.atomic.AtomicInteger(0)
    @Volatile private var displayRefreshHz: Float = 60f
    @Volatile private var lastPauseToggleMs: Long = 0L
    @Volatile private var targetFrameDurationNs: Long = FRAME_DURATION_NS
    @Volatile private var activeGraphicsBackend: Int = 0
    @Volatile private var activeCustomDriverPath: String = ""

    private val isPaused = AtomicBoolean(false)
    private val isGamepadConnectedState = androidx.compose.runtime.mutableStateOf(false)
    private var inputManagerRef: android.hardware.input.InputManager? = null
    private var inputDeviceListener: android.hardware.input.InputManager.InputDeviceListener? = null

    private fun refreshConnectedGamepadState() {
        val im = inputManagerRef ?: getSystemService(android.hardware.input.InputManager::class.java) ?: return
        var connected = false
        for (id in im.inputDeviceIds) {
            val dev = im.getInputDevice(id) ?: continue
            if (com.stormneogeo.emulator.ui.settings.isPhysicalGamepadDevice(dev)) {
                connected = true
                break
            }
        }
        isGamepadConnectedState.value = connected
    }
    private val isRunning = AtomicBoolean(false)
    private val fastForward = AtomicBoolean(false)
    private val fastForwardActiveState = androidx.compose.runtime.mutableStateOf(false)
    private val touchKeyMask = AtomicInteger(0)
    private val touchTurboMask = AtomicInteger(0)
    private val physicalKeyMask = AtomicInteger(0)
    private val physicalTurboMask = AtomicInteger(0)
    private val axisKeyMask = AtomicInteger(0)
    private val axisTurboMask = AtomicInteger(0)
    private val physicalKeyMaskP2 = AtomicInteger(0)
    private val physicalTurboMaskP2 = AtomicInteger(0)
    private val axisKeyMaskP2 = AtomicInteger(0)
    private val axisTurboMaskP2 = AtomicInteger(0)
    private val sensorKeyMask = AtomicInteger(0)
    private val rewindHeld = AtomicBoolean(false)
    private val rewindActiveState = androidx.compose.runtime.mutableStateOf(false)
    private val slowMotionActive = AtomicBoolean(false)
    private val activeAxisActionsP1 = HashSet<PhysicalAction>()
    private val activeAxisActionsP2 = HashSet<PhysicalAction>()
    private val axisBaselineByDevice = HashMap<Int, MutableMap<Int, Float>>()
    private val activeDpadAxisByDevice = HashMap<Int, Int>()

    private var emuThread: Thread? = null
    private var sensorManager: SensorManager? = null
    private var powerManager: PowerManager? = null
    private var thermalListenerObj: Any? = null
    private var vibrator: Vibrator? = null
    private var lastRumbleTimeMs = 0L
    @Volatile private var lastShakeTriggerMs = 0L
    private var shakeReleaseJob: Job? = null
    private var sessionStartMs = 0L
    private val isThermalThrottled = AtomicBoolean(false)
    @Volatile private var romSupportsTilt = false
    @Volatile private var romSupportsGyro = false
    @Volatile private var isActivityResumed = false
    @Volatile private var activeDepth3dMode = 0
    @Volatile private var depthUsesRotationVector = false
    @Volatile private var hasDepthBaseline = false
    @Volatile private var baseDepthPitch = 0f
    @Volatile private var baseDepthRoll = 0f
    @Volatile private var smoothDepthTiltX = 0f
    @Volatile private var smoothDepthTiltY = 0f
    private val depthRotMatrix = FloatArray(9)
    private val depthRemappedMatrix = FloatArray(9)
    private val depthOrientAngles = FloatArray(3)

    private val showPauseMenuState = androidx.compose.runtime.mutableStateOf(false)
    private val showSkinPickerState = androidx.compose.runtime.mutableStateOf(false)
    private val showOverlayPickerState = androidx.compose.runtime.mutableStateOf(false)
    private val livePauseFrameState = androidx.compose.runtime.mutableStateOf<Bitmap?>(null)
    private val showRamFinderState = androidx.compose.runtime.mutableStateOf(false)
    private val showMultiplayerState = androidx.compose.runtime.mutableStateOf(false)
    private val showRaAccountState = androidx.compose.runtime.mutableStateOf(false)
    private val linkStatusState = androidx.compose.runtime.mutableStateOf(LinkStatusInfo())
    private val activeCoreLabelState = androidx.compose.runtime.mutableStateOf(NativeCore.CORE_BRAND_NAME)
    private val activeBackendLabelState = androidx.compose.runtime.mutableStateOf("GLES")
    private val rewindFramesState = androidx.compose.runtime.mutableIntStateOf(0)
    private val statusToastState = androidx.compose.runtime.mutableStateOf<String?>(null)
    private val raSessionState = androidx.compose.runtime.mutableStateOf<RaGameSession?>(null)
    private val raHardcoreActive = AtomicBoolean(false)
    private val isBootCompleted = AtomicBoolean(false)
    private val raHardcoreActiveState = androidx.compose.runtime.mutableStateOf(false)
    private val showSwitchToHardcoreDialogState = androidx.compose.runtime.mutableStateOf(false)
    private val raStartupBannerState = androidx.compose.runtime.mutableStateOf<Pair<RaGameSession, Boolean>?>(null)
    private val raUnlockToastState = androidx.compose.runtime.mutableStateOf<RaUnlockToastData?>(null)
    private val raMeasuredPillState = androidx.compose.runtime.mutableStateOf<String?>(null)
    private val raActiveLeaderboardState = androidx.compose.runtime.mutableStateOf<RaActiveLeaderboardData?>(null)
    private val raPrimedMapState = androidx.compose.runtime.mutableStateOf<Map<Int, RaAchievementBadge>>(emptyMap())
    private val raMeasuredMapState = androidx.compose.runtime.mutableStateOf<Map<Int, RaMeasuredProgress>>(emptyMap())
    private val raRichPresenceState = androidx.compose.runtime.mutableStateOf("")
    @Volatile private var activeRaHash: String = ""
    @Volatile private var lastRaLoggedInState = false
    private var raPollJob: Job? = null
    private var raPingJob: Job? = null
    private var raBannerJob: Job? = null
    private var raUnlockToastJob: Job? = null
    private var raMeasuredPillJob: Job? = null
    private var periodicAutoSaveJob: Job? = null
    private val videoWidthState = androidx.compose.runtime.mutableIntStateOf(320)
    private val videoHeightState = androidx.compose.runtime.mutableIntStateOf(224)
    private val fpsValueState = androidx.compose.runtime.mutableIntStateOf(60)

    private val patchPickerLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) applySoftPatchFromUri(uri)
    }

    @Volatile private var glVpX = 0
    @Volatile private var glVpY = 0
    @Volatile private var vkVpY = 0
    @Volatile private var glVpW = 1
    @Volatile private var glVpH = 1
    @Volatile private var glSurfaceW = 1
    @Volatile private var glSurfaceH = 1
    @Volatile private var activeRotationDeg = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        if (AppOrientationManager.isLocked()) {
            AppOrientationManager.applyToActivity(this)
        }
        AppThemeManager.applyEdgeToEdgeTheme(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        inputManagerRef = getSystemService(android.hardware.input.InputManager::class.java)
        refreshConnectedGamepadState()
        val devListener = object : android.hardware.input.InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) = refreshConnectedGamepadState()
            override fun onInputDeviceRemoved(deviceId: Int) = refreshConnectedGamepadState()
            override fun onInputDeviceChanged(deviceId: Int) = refreshConnectedGamepadState()
        }
        inputDeviceListener = devListener
        inputManagerRef?.registerInputDeviceListener(devListener, android.os.Handler(android.os.Looper.getMainLooper()))
        AppThemeManager.applyImmersiveFullscreen(this)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    showSkinPickerState.value -> showSkinPickerState.value = false
                    showOverlayPickerState.value -> showOverlayPickerState.value = false
                    showRamFinderState.value -> showRamFinderState.value = false
                    showMultiplayerState.value -> showMultiplayerState.value = false
                    showRaAccountState.value -> showRaAccountState.value = false
                    else -> togglePauseMenu()
                }
            }
        })

        val rawJson = intent.getStringExtra(EXTRA_ROM_JSON)
        romEntry = rawJson?.let { runCatching { json.decodeFromString<RomEntry>(it) }.getOrNull() }
        val rom = romEntry ?: run {
            Toast.makeText(this, getString(R.string.toast_open_rom_fail), Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        activeSystem = rom.consoleSystem
        videoWidthState.intValue = if (activeSystem == ConsoleSystem.NGP || activeSystem == ConsoleSystem.NGPC) 160 else 320
        videoHeightState.intValue = if (activeSystem == ConsoleSystem.NGP || activeSystem == ConsoleSystem.NGPC) 152 else 224

        ShaderRepository.ensureExtracted(this)
        shaderSource = runCatching {
            assets.open("storm_neogeo_lcd.glsl").bufferedReader().use { it.readText() }
        }.getOrDefault("")

        // Apply active per-system RetroArch .slangp shader immediately before renderer creation
        val initOverlay = NeogeoPrefs.getOverlayProfile(activeSystem)
        NativeCore.nativeSetRetroArchShader(
            ShaderRepository.resolvePlayableSlangpPath(this, initOverlay.retroArchShaderPath),
        )

        refreshDisplayHz()
        val initCfg = NeogeoPrefs.coreConfigState.value
        val vkSupported = packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_VULKAN_HARDWARE_VERSION) ||
            packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL) ||
            java.io.File("/system/lib64/libvulkan.so").exists() ||
            java.io.File("/system/lib/libvulkan.so").exists() ||
            java.io.File("/vendor/lib64/libvulkan.so").exists()
        activeGraphicsBackend = initCfg.graphicsBackend
        activeCustomDriverPath = initCfg.customVulkanDriverPath
        val wantVulkan = initCfg.graphicsBackend == 1 && vkSupported
        useVulkanState.value = wantVulkan
        activeBackendLabelState.value = if (wantVulkan) "Vulkan" else "OpenGL"
        refreshTelemetryAsync(wantVulkan)

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        romSupportsTilt = rom.hasTilt
        romSupportsGyro = rom.hasGyro
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

        // Single active video surface allocation: create GL or Vulkan view lazily on demand
        // (avoids allocating both EGL and Vulkan surfaces concurrently on Android 13 / Mali TV boxes).

        setContent {
            val initOverlayForTheme = NeogeoPrefs.getOverlayProfile(activeSystem)
            val systemThemeOverride = remember(initOverlayForTheme.uiThemeKey) {
                initOverlayForTheme.uiThemeKey.takeIf { it.isNotBlank() }?.let { Theme.fromPreference(it) }
            }
            StormWatermelonTheme(themeOverride = systemThemeOverride) {
                val skinKey = NeogeoPrefs.getSkinKey(activeSystem)
                val skinDim = NeogeoPrefs.getSkinDimming(activeSystem)
                val overlayProfile = NeogeoPrefs.getOverlayProfile(activeSystem)
                val coreCfg = NeogeoPrefs.coreConfigState.value
                val autoSkinBezel = NeogeoPrefs.autoSkinBezelOrientationState.value
                val skinId = remember(skinKey, activeSystem, coreCfg.consoleSkinEnabled) {
                    if (coreCfg.consoleSkinEnabled) NeogeoSkinId.fromKey(skinKey, activeSystem) else NeogeoSkinId.NONE
                }
                val aspectMode = coreCfg.aspectMode
                val isVulkanActive = useVulkanState.value

                LaunchedEffect(overlayProfile.retroArchShaderPath) {
                    val playable = com.stormneogeo.emulator.data.ShaderRepository.resolvePlayableSlangpPath(
                        this@EmulatorActivity,
                        overlayProfile.retroArchShaderPath,
                    )
                    NativeCore.nativeSetRetroArchShader(playable)
                    requestVideoRender()
                }

                LaunchedEffect(
                    overlayProfile.shaderOverlay,
                    coreCfg.fsrSharpness,
                    coreCfg.fsrQualityMode,
                    coreCfg.frameGenerationEnabled,
                ) {
                    syncPostProcessConfig()
                    requestVideoRender()
                }

                BackHandler {
                    togglePauseMenu()
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                ) {
                    val density = LocalDensity.current
                    val wPx = with(density) { maxWidth.toPx() }.roundToInt().coerceAtLeast(1)
                    val hPx = with(density) { maxHeight.toPx() }.roundToInt().coerceAtLeast(1)
                    val isLandscape = wPx > hPx
                    val activeScreenCfg = if (isLandscape) overlayProfile.landscapeScreen else overlayProfile.portraitScreen
                    val orientationSkinId = remember(skinKey, activeSystem, coreCfg.consoleSkinEnabled, autoSkinBezel, isLandscape) {
                        val skinOn = if (autoSkinBezel) !isLandscape else coreCfg.consoleSkinEnabled
                        if (skinOn) NeogeoSkinId.fromKey(skinKey, activeSystem) else NeogeoSkinId.NONE
                    }

                    LaunchedEffect(activeScreenCfg.rotationDeg) {
                        activeRotationDeg = activeScreenCfg.rotationDeg
                        NativeCore.nativeGlesSetRotation(activeScreenCfg.rotationDeg)
                        requestVideoRender()
                    }

                    val vpDensity = androidx.compose.ui.platform.LocalDensity.current
                    val vpLayoutDir = androidx.compose.ui.platform.LocalLayoutDirection.current
                    val vpSafeInsets = WindowInsets.safeDrawing
                    val vpSafeL = vpSafeInsets.getLeft(vpDensity, vpLayoutDir).toFloat()
                    val vpSafeT = vpSafeInsets.getTop(vpDensity).toFloat()
                    val vpSafeR = vpSafeInsets.getRight(vpDensity, vpLayoutDir).toFloat()
                    val vpSafeB = vpSafeInsets.getBottom(vpDensity).toFloat()
                    val screenRect = remember(
                        wPx, hPx, activeSystem, orientationSkinId, aspectMode,
                        videoWidthState.intValue, videoHeightState.intValue, activeScreenCfg,
                        vpSafeL, vpSafeT, vpSafeR, vpSafeB,
                    ) {
                        computeGameViewportRect(
                            containerW = wPx,
                            containerH = hPx,
                            system = activeSystem,
                            skinId = orientationSkinId,
                            aspectMode = aspectMode,
                            nativeW = videoWidthState.intValue,
                            nativeH = videoHeightState.intValue,
                            customScreen = activeScreenCfg,
                            safeLeftPx = vpSafeL,
                            safeTopPx = vpSafeT,
                            safeRightPx = vpSafeR,
                            safeBottomPx = vpSafeB,
                        )
                    }

                    SideEffect {
                        glVpX = screenRect.left.roundToInt()
                        glVpY = (hPx - screenRect.bottom).roundToInt().coerceAtLeast(0)
                        vkVpY = screenRect.top.roundToInt().coerceAtLeast(0)
                        glVpW = screenRect.width.roundToInt().coerceAtLeast(1)
                        glVpH = screenRect.height.roundToInt().coerceAtLeast(1)
                    }

                    if (isVulkanActive) {
                        AndroidView(
                            factory = { ensureVkView() },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        AndroidView(
                            factory = { ensureGlView() },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    val effectiveSkinId = remember(orientationSkinId, activeScreenCfg, screenRect, wPx, hPx) {
                        val isFullscreenMode = activeScreenCfg.screenPreset == 1 ||
                            activeScreenCfg.screenPreset == 2 ||
                            (activeScreenCfg.useCustom && activeScreenCfg.widthFraction >= 0.96f && activeScreenCfg.heightFraction >= 0.88f)
                        if (isFullscreenMode && activeScreenCfg.hideSkinInFullscreen) NeogeoSkinId.NONE else orientationSkinId
                    }

                    ConsoleSkinOverlayView(
                        skinId = effectiveSkinId,
                        screenRect = screenRect,
                        dimmingPercent = skinDim,
                        modifier = Modifier.fillMaxSize(),
                        skinKeyOverride = if (effectiveSkinId != NeogeoSkinId.NONE) skinKey else null,
                    )
                    val effectiveBezelStyle = if (autoSkinBezel && isLandscape) {
                        if (overlayProfile.bezelStyle.isBlank() || overlayProfile.bezelStyle.equals("none", ignoreCase = true)) {
                            "hardware_art"
                        } else {
                            overlayProfile.bezelStyle
                        }
                    } else {
                        overlayProfile.bezelStyle
                    }
                    val showBezel = if (autoSkinBezel) isLandscape else (effectiveSkinId == NeogeoSkinId.NONE)
                    if (showBezel &&
                        com.stormneogeo.emulator.ui.emulator.skin.SystemBezelStyle.fromKey(effectiveBezelStyle) !=
                        com.stormneogeo.emulator.ui.emulator.skin.SystemBezelStyle.NONE
                    ) {
                        val isFullscreenMode = activeScreenCfg.screenPreset == 1 ||
                            activeScreenCfg.screenPreset == 2 ||
                            (activeScreenCfg.useCustom && activeScreenCfg.widthFraction >= 0.96f && activeScreenCfg.heightFraction >= 0.88f)
                        if (!isFullscreenMode || !activeScreenCfg.hideSkinInFullscreen) {
                            com.stormneogeo.emulator.ui.emulator.skin.ConsoleBezelOverlayView(
                                system = activeSystem,
                                profile = overlayProfile.copy(bezelStyle = effectiveBezelStyle),
                                screenRect = screenRect,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    val isGamepadConn = isGamepadConnectedState.value
                    val hideGameplayForGamepad = coreCfg.hideTouchOnGamepad && isGamepadConn
                    LaunchedEffect(hideGameplayForGamepad) {
                        if (hideGameplayForGamepad) {
                            touchKeyMask.set(0)
                            touchTurboMask.set(0)
                            pushCombinedKeys()
                        }
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = coreCfg.showTouchControls && (!hideGameplayForGamepad || coreCfg.keepHotkeysOnGamepad),
                        enter = androidx.compose.animation.fadeIn(tween(200)),
                        exit = androidx.compose.animation.fadeOut(tween(200)),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                    VirtualGamepadOverlay(
                        system = activeSystem,
                        profile = overlayProfile,
                        fastForwardActive = fastForwardActiveState.value,
                        onKeyMaskChanged = { mask ->
                            touchKeyMask.set(mask)
                            pushCombinedKeys()
                        },
                        onQuickSave = { saveStateSlot(0) },
                        onQuickLoad = { loadStateSlot(0) },
                        onToggleFastForward = {
                            val next = !fastForward.get()
                            val mult = applyFastForwardState(next)
                            val label = com.stormneogeo.emulator.ui.common.formatFastForwardSpeedLabel(mult)
                            showToast(if (next) getString(R.string.toast_ff_speed_fmt, label) else getString(R.string.toast_ff_off))
                        },
                        onRewindTap = { performRewindStep() },
                        onOpenMenu = { togglePauseMenu() },
                        onTakeScreenshot = { captureScreenshot() },
                        onTurboMaskChanged = { mask ->
                            touchTurboMask.set(mask)
                        },
                        hideGameplayControls = hideGameplayForGamepad,
                        rewindActive = rewindActiveState.value,
                        rewindSpeedMultiplier = coreCfg.rewindSpeedMultiplier,
                        onRewindSpeedSelected = { spd ->
                            NeogeoPrefs.updateCoreConfig { it.copy(rewindSpeedMultiplier = spd) }
                            showToast(getString(R.string.toast_rewind_speed_fmt, com.stormneogeo.emulator.ui.common.formatRewindSpeedLabel(spd)))
                        },
                        onSetFastForwardActive = { enabled ->
                            applyFastForwardState(enabled)
                        },
                        fastForwardSpeedMultiplier = coreCfg.fastForwardMultiplier,
                        onFastForwardSpeedSelected = { spd ->
                            NeogeoPrefs.updateCoreConfig { it.copy(fastForwardMultiplier = spd) }
                            if (fastForward.get()) {
                                applyFastForwardState(true)
                            }
                            showToast(getString(R.string.toast_ff_speed_fmt, com.stormneogeo.emulator.ui.common.formatFastForwardSpeedLabel(spd)))
                        },
                        onSetRewindActive = { enabled ->
                            applyRewindState(enabled)
                        },
                        screenRect = screenRect,
                    )
                    }

                    if (coreCfg.showFpsCounter) {
                        val fpsAlign = when (coreCfg.fpsCounterPosition) {
                            1 -> Alignment.TopEnd
                            2 -> Alignment.BottomStart
                            3 -> Alignment.BottomEnd
                            else -> Alignment.TopStart
                        }
                        val isTop = coreCfg.fpsCounterPosition == 0 || coreCfg.fpsCounterPosition == 1
                        EmulatorFpsBadge(
                            fpsState = fpsValueState,
                            modifier = Modifier
                                .align(fpsAlign)
                                .then(if (isTop) Modifier.stormTopSystemBarPadding() else Modifier.stormBottomSystemBarPadding())
                                .stormHorizontalSafePadding()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }

                    // RetroAchievements Section E Startup Mode Banner
                    AnimatedVisibility(
                        visible = raStartupBannerState.value != null,
                        enter = fadeIn() + slideInVertically { -it },
                        exit = fadeOut() + slideOutVertically { -it },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .stormTopSystemBarPadding()
                            .stormHorizontalSafePadding()
                            .padding(top = 12.dp, start = 16.dp, end = 16.dp),
                    ) {
                        raStartupBannerState.value?.let { (sess, hc) ->
                            RaStartupSessionBanner(session = sess, hardcore = hc)
                        }
                    }

                    // RetroAchievements Achievement Unlocked Toast
                    val notifAlign = if (NeogeoPrefs.getRaNotifPosition() == "bottom") Alignment.BottomCenter else Alignment.TopCenter
                    AnimatedVisibility(
                        visible = raUnlockToastState.value != null,
                        enter = fadeIn() + slideInVertically { if (notifAlign == Alignment.TopCenter) -it else it },
                        exit = fadeOut() + slideOutVertically { if (notifAlign == Alignment.TopCenter) -it else it },
                        modifier = Modifier
                            .align(notifAlign)
                            .then(
                                if (notifAlign == Alignment.TopCenter) Modifier.stormTopSystemBarPadding()
                                else Modifier.stormBottomSystemBarPadding()
                            )
                            .stormHorizontalSafePadding()
                            .padding(horizontal = 16.dp, vertical = 18.dp),
                    ) {
                        raUnlockToastState.value?.let { toast ->
                            RaUnlockToastCard(toast = toast)
                        }
                    }

                    // RetroAchievements Primed Challenge Indicators
                    if (NeogeoPrefs.isRaChallengeIndicators() && raPrimedMapState.value.isNotEmpty()) {
                        RaChallengeOverlayStrip(
                            primed = raPrimedMapState.value.values.toList(),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .stormTopSystemBarPadding()
                                .stormHorizontalSafePadding()
                                .padding(top = 12.dp, end = 12.dp),
                        )
                    }

                    // RetroAchievements Measured Progress Pill
                    if (NeogeoPrefs.isRaProgressIndicators()) {
                        raMeasuredPillState.value?.let { pillText ->
                            RaMeasuredPill(
                                text = pillText,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .stormTopSystemBarPadding()
                                    .stormHorizontalSafePadding()
                                    .padding(top = 12.dp, start = 12.dp),
                            )
                        }
                    }

                    // RetroAchievements Active Leaderboard Tracker Pill
                    if (RetroAchievementsClient.isLeaderboardPopupsEnabled()) {
                        raActiveLeaderboardState.value?.let { lbData ->
                            RaLeaderboardTrackerPill(
                                lb = lbData,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .stormBottomSystemBarPadding()
                                    .stormHorizontalSafePadding()
                                    .padding(end = 12.dp, bottom = 14.dp),
                            )
                        }
                    }

                    statusToastState.value?.let { msg ->
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .stormBottomSystemBarPadding()
                                .stormHorizontalSafePadding()
                                .padding(bottom = 22.dp, start = 16.dp, end = 16.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color(0xEB1D5FD6), Color(0xEB2563EB))))
                                .border(1.5.dp, Color(0xCC60A5FA), RoundedCornerShape(14.dp))
                                .padding(horizontal = 18.dp, vertical = 9.dp),
                        ) {
                            Text(msg, color = Color.White, fontSize = 13.5.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        }
                    }


                    // Wave 2: Floating In-Game SGW Walkthrough Overlay (never pauses gameplay)
                    StormWalkthroughHudHost(
                        gameTitle = rom.displayTitle,
                        platformName = "Neo Geo AES",
                        sgwPlatformId = 272,
                        isRaHardcore = raHardcoreActiveState.value,
                        onApplyCheat = { chTitle, chCode ->
                            if (raHardcoreActive.get()) false
                            else {
                                val rKey = RomRepository.getRomStorageKey(rom)
                                val list = NeogeoPrefs.getCheatsForRom(rKey).toMutableList()
                                val existingIdx = list.indexOfFirst { it.code.trim().equals(chCode.trim(), ignoreCase = true) }
                                if (existingIdx >= 0) {
                                    list[existingIdx] = list[existingIdx].copy(enabled = true)
                                } else {
                                    list.add(CheatItem(id = "wt_${System.currentTimeMillis()}", name = chTitle, code = chCode.trim(), enabled = true))
                                }
                                NeogeoPrefs.saveCheatsForRom(rKey, list)
                                applyCheats(list)
                                true
                            }
                        },
                    )

                    if (showPauseMenuState.value) {
                        val coverPath = remember(rom) {
                            BoxArtRepository.getCachedBoxArtPath(this@EmulatorActivity, rom, allowLibretro = true, allowRa = true)
                        }
                        PauseMenuOverlay(
                            rom = rom,
                            system = activeSystem,
                            boxArtPath = coverPath,
                            sessionStartMs = sessionStartMs,
                            activeCoreName = activeCoreLabelState.value,
                            activeBackendLabel = activeBackendLabelState.value,
                            fastForwardActive = fastForwardActiveState.value,
                            rewindAvailableFrames = rewindFramesState.intValue,
                            raSession = raSessionState.value,
                            raHardcoreActive = raHardcoreActiveState.value,
                            raRichPresence = raRichPresenceState.value,
                            raPrimedIds = raPrimedMapState.value.keys,
                            raMeasuredMap = raMeasuredMapState.value,
                            linkStatus = linkStatusState.value,
                            onResume = { setPaused(false) },
                            onQuickSave = { slot -> saveStateSlot(slot) },
                            onQuickLoad = { slot -> loadStateSlot(slot) },
                            onSaveSlot = { slot -> saveStateSlot(slot) },
                            onLoadSlot = { slot -> loadStateSlot(slot) },
                            onRewindStep = { performRewindStep() },
                            onToggleFastForward = {
                                val next = !fastForward.get()
                                applyFastForwardState(next)
                            },
                            onToggleHardcoreMode = { targetHc -> requestRaModeSwitch(targetHc) },
                            onHardcoreBlocked = { msg -> showToast(msg) },
                            onOpenSkinPicker = { showSkinPickerState.value = true },
                            onOpenOverlayPicker = { showOverlayPickerState.value = true },
                            onOpenLayoutEditor = {
                                val intent = Intent(this@EmulatorActivity, LayoutEditorActivity::class.java).apply {
                                    putExtra("system", activeSystem.name)
                                }
                                startActivity(intent)
                            },
                            onOpenRamFinder = {
                                if (raHardcoreActive.get()) {
                                    showToast(getString(R.string.ra_hardcore_blocked_ram_finder))
                                } else {
                                    showRamFinderState.value = true
                                }
                            },
                            onOpenMultiplayer = { showMultiplayerState.value = true },
                            onOpenRaAccount = { showRaAccountState.value = true },
                            onTriggerShake = null,
                            onConfigApplied = { applyCoreConfig() },
                            onCheatsUpdated = { list -> applyCheats(list) },
                            onApplySoftPatch = {
                                if (raHardcoreActive.get()) {
                                    showToast(getString(R.string.ra_hardcore_blocked_patch))
                                } else {
                                    patchPickerLauncher.launch(arrayOf("*/*"))
                                }
                            },
                            onTakeScreenshot = { captureScreenshot() },
                            onOpenSettings = {
                                startActivity(
                                    Intent(this@EmulatorActivity, SettingsActivity::class.java).apply {
                                        putExtra("in_game", true)
                                    }
                                )
                            },
                            onReset = {
                                coreLock.withLock {
                                    if (nativeHandle != 0L) {
                                        NativeCore.nativeReset(nativeHandle)
                                        NativeCore.raReset(nativeHandle)
                                    }
                                }
                                raPrimedMapState.value = emptyMap()
                                raMeasuredMapState.value = emptyMap()
                                raActiveLeaderboardState.value = null
                                setPaused(false)
                            },
                            onExit = {
                                flushSram()
                                finish()
                            },
                            liveFrameBitmap = livePauseFrameState.value,
                        )
                    }

                    if (showMultiplayerState.value) {
                        MultiplayerDialog(
                            nativeHandle = nativeHandle,
                            onStartLink = { mode, ip, port, clockPort, rname ->
                                if (raHardcoreActive.get() && mode != NativeCore.LINK_SNAPSHOT && mode != NativeCore.LINK_NONE) {
                                    showToast(getString(R.string.ra_hardcore_blocked_link))
                                    NativeCore.STORM_ERR_HARDCORE_BLOCKED
                                } else {
                                    val rc = coreLock.withLock {
                                        if (nativeHandle != 0L) {
                                            NativeCore.nativeLinkStart(nativeHandle, mode, ip, port, clockPort, rname)
                                        } else -1
                                    }
                                    refreshLinkStatus()
                                    rc
                                }
                            },
                            onStopLink = {
                                coreLock.withLock {
                                    if (nativeHandle != 0L) NativeCore.nativeLinkStop(nativeHandle)
                                }
                                refreshLinkStatus()
                            },
                            onStatusRefresh = { refreshLinkStatus() },
                            onDismiss = { showMultiplayerState.value = false },
                        )
                    }

                    if (showSkinPickerState.value) {
                        UnifiedSkinBezelDialog(
                            initialSystem = activeSystem,
                            initialSection = 0,
                            onDismiss = { showSkinPickerState.value = false },
                        )
                    }

                    if (showOverlayPickerState.value) {
                        OverlayPickerDialog(
                            initialSystem = activeSystem,
                            liveFrameBitmap = livePauseFrameState.value,
                            onShaderChanged = { sys, path ->
                                if (sys == activeSystem) {
                                    NativeCore.nativeSetRetroArchShader(path)
                                    requestVideoRender()
                                }
                            },
                            onDismiss = { showOverlayPickerState.value = false },
                        )
                    }

                    if (showRamFinderState.value) {
                        val romKey = remember(rom) { RomRepository.getRomStorageKey(rom) }
                        RamCheatFinderDialog(
                            system = activeSystem,
                            onResetSearch = { region, size ->
                                coreLock.withLock {
                                    if (nativeHandle != 0L) NativeCore.nativeMemSearchReset(nativeHandle, region, size) else 0
                                }
                            },
                            onFilterSearch = { op, target ->
                                coreLock.withLock {
                                    if (nativeHandle != 0L) NativeCore.nativeMemSearchFilter(nativeHandle, op, target) else 0
                                }
                            },
                            onFetchResults = {
                                coreLock.withLock {
                                    if (nativeHandle == 0L) emptyList() else {
                                        val addrs = IntArray(64)
                                        val vals = IntArray(64)
                                        val n = NativeCore.nativeMemSearchGetResults(nativeHandle, addrs, vals)
                                        (0 until n).map { idx -> RamSearchHit(addrs[idx], vals[idx]) }
                                    }
                                }
                            },
                            onWriteValue = { region, offset, value, size ->
                                coreLock.withLock {
                                    nativeHandle != 0L && NativeCore.nativeWriteMemory(nativeHandle, region, offset, value, size) == 0
                                }
                            },
                            onAddAsCheat = { name, code ->
                                val cur = NeogeoPrefs.getCheatsForRom(romKey)
                                val next = cur + CheatItem(UUID.randomUUID().toString(), name, code, true)
                                NeogeoPrefs.saveCheatsForRom(romKey, next)
                                applyCheats(next)
                            },
                            onDismiss = { showRamFinderState.value = false },
                        )
                    }

                    if (showRaAccountState.value) {
                        RetroAchievementsAccountDialog(
                            onHardcoreChanged = { wantsHardcore ->
                                if (raSessionState.value != null || RetroAchievementsClient.isLoggedIn()) {
                                    requestRaModeSwitch(wantsHardcore)
                                } else {
                                    NeogeoPrefs.setRaHardcore(wantsHardcore)
                                    if (wantsHardcore) NeogeoPrefs.setRaRichPresence(true)
                                }
                            },
                            onDismiss = {
                                showRaAccountState.value = false
                                refreshRaSessionAsync()
                            },
                        )
                    }

                    if (showSwitchToHardcoreDialogState.value) {
                        RaSwitchToHardcoreConfirmDialog(
                            onConfirm = {
                                showSwitchToHardcoreDialogState.value = false
                                executeSwitchToHardcore()
                            },
                            onDismiss = {
                                showSwitchToHardcoreDialogState.value = false
                                NeogeoPrefs.setRaHardcore(false)
                            },
                        )
                    }
                }
            }
        }

        bootNativeCore(rom)
    }

    private fun ensureGlView(): GLSurfaceView = glView ?: createGlSurfaceView().also { glView = it }

    private fun ensureVkView(): SurfaceView = vkView ?: createVulkanSurfaceView().also { vkView = it }

    private fun createGlSurfaceView(): GLSurfaceView = GLSurfaceView(this).apply {
        setEGLContextClientVersion(3)
        preserveEGLContextOnPause = true
        setRenderer(object : GLSurfaceView.Renderer {
            override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
                NativeCore.nativeGlesInit(shaderSource)
                val playable = ShaderRepository.resolvePlayableSlangpPath(
                    this@EmulatorActivity,
                    NeogeoPrefs.getOverlayProfile(activeSystem).retroArchShaderPath,
                )
                NativeCore.nativeSetRetroArchShader(playable)
                syncPostProcessConfig()
            }

            override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
                glSurfaceW = width.coerceAtLeast(1)
                glSurfaceH = height.coerceAtLeast(1)
                syncViewportForSurface(glSurfaceW, glSurfaceH)
                NativeCore.nativeGlesResize(glSurfaceW, glSurfaceH)
                updateSurfaceFrameRateHint(NeogeoPrefs.coreConfigState.value.frameGenerationEnabled)
            }

            override fun onDrawFrame(gl: GL10?) {
                val h = nativeHandle
                if (h == 0L) return
                val cfg = NeogeoPrefs.coreConfigState.value
                val overlayProf = NeogeoPrefs.getOverlayProfile(activeSystem)
                val displayMode = overlayProf.shaderOverlay
                val ghosting = if (isThermalThrottled.get()) 0f else cfg.lcdGhosting / 100f
                val ccStrength = if (cfg.colorCorrectionMode == NativeCore.CC_DISABLED) 0f else 1f
                val isGray = false
                val intScale = cfg.aspectMode == 1
                NativeCore.nativeGlesRender(
                    h, glVpX, glVpY, glVpW, glVpH,
                    displayMode, ghosting, ccStrength, isGray, intScale,
                )
            }
        })
        renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
    }

    private fun createVulkanSurfaceView(): SurfaceView = SurfaceView(this).apply {
        holder.addCallback(object : SurfaceHolder.Callback {
            private fun tryInitVulkanSurface(holder: SurfaceHolder, fallbackOnFail: Boolean) {
                val driverPath = NeogeoPrefs.coreConfigState.value.customVulkanDriverPath
                val ok = vkLock.withLock {
                    NativeCore.nativeVkInit(
                        holder.surface,
                        driverPath,
                        applicationInfo.nativeLibraryDir,
                        cacheDir.absolutePath,
                    )
                }
                if (ok) {
                    vkRenderFailures.set(0)
                    vulkanReady.set(true)
                    activeBackendLabelState.value = "Vulkan"
                    val playable = ShaderRepository.resolvePlayableSlangpPath(
                        this@EmulatorActivity,
                        NeogeoPrefs.getOverlayProfile(activeSystem).retroArchShaderPath,
                    )
                    NativeCore.nativeSetRetroArchShader(playable)
                    syncPostProcessConfig()
                    pendingVkRender.set(true)
                    refreshTelemetryAsync(true)
                } else if (fallbackOnFail) {
                    vkRenderFailures.set(0)
                    vulkanReady.set(false)
                    useVulkanState.value = false
                    activeBackendLabelState.value = "GLES"
                    glView?.onResume()
                    showToast(getString(R.string.toast_vulkan_fallback))
                    refreshTelemetryAsync(false)
                }
            }

            override fun surfaceCreated(holder: SurfaceHolder) {
                val frame = holder.surfaceFrame
                if (frame != null && frame.width() > 0 && frame.height() > 0) {
                    tryInitVulkanSurface(holder, fallbackOnFail = false)
                }
            }

            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                glSurfaceW = width.coerceAtLeast(1)
                glSurfaceH = height.coerceAtLeast(1)
                syncViewportForSurface(glSurfaceW, glSurfaceH)
                refreshDisplayHz()
                if (!vulkanReady.get() && useVulkanState.value && width > 0 && height > 0) {
                    tryInitVulkanSurface(holder, fallbackOnFail = true)
                }
                if (vulkanReady.get()) {
                    vkLock.withLock { NativeCore.nativeVkResize(glSurfaceW, glSurfaceH) }
                    updateSurfaceFrameRateHint(NeogeoPrefs.coreConfigState.value.frameGenerationEnabled)
                    pendingVkRender.set(true)
                }
            }

            override fun surfaceDestroyed(holder: SurfaceHolder) {
                vulkanReady.set(false)
                vkLock.withLock { NativeCore.nativeVkDestroy() }
            }
        })
    }


    private fun syncViewportForSurface(width: Int, height: Int) {
        val cw = width.coerceAtLeast(1)
        val ch = height.coerceAtLeast(1)
        val isLand = cw > ch
        val cfg = NeogeoPrefs.coreConfigState.value
        val ov = NeogeoPrefs.getOverlayProfile(activeSystem)
        val activeScreen = if (isLand) ov.landscapeScreen else ov.portraitScreen
        val skinKey = NeogeoPrefs.getSkinKey(activeSystem)
        val autoSkinBezel = NeogeoPrefs.autoSkinBezelOrientationState.value
        val skinOn = if (autoSkinBezel) !isLand else cfg.consoleSkinEnabled
        val skinId = if (skinOn) com.stormneogeo.emulator.ui.emulator.skin.NeogeoSkinId.fromKey(skinKey, activeSystem) else com.stormneogeo.emulator.ui.emulator.skin.NeogeoSkinId.NONE
        val rootInsets = ViewCompat.getRootWindowInsets(window.decorView)
        val safeInsets = rootInsets?.getInsets(WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.systemBars())
        val rect = com.stormneogeo.emulator.ui.emulator.skin.computeGameViewportRect(
            containerW = cw,
            containerH = ch,
            system = activeSystem,
            skinId = skinId,
            aspectMode = cfg.aspectMode,
            nativeW = videoWidthState.intValue,
            nativeH = videoHeightState.intValue,
            customScreen = activeScreen,
            safeLeftPx = (safeInsets?.left ?: 0).toFloat(),
            safeTopPx = (safeInsets?.top ?: 0).toFloat(),
            safeRightPx = (safeInsets?.right ?: 0).toFloat(),
            safeBottomPx = (safeInsets?.bottom ?: 0).toFloat(),
        )
        glVpX = kotlin.math.round(rect.left).toInt()
        glVpY = kotlin.math.round(ch - rect.bottom).toInt().coerceAtLeast(0)
        vkVpY = kotlin.math.round(rect.top).toInt().coerceAtLeast(0)
        glVpW = kotlin.math.round(rect.width).toInt().coerceAtLeast(1)
        glVpH = kotlin.math.round(rect.height).toInt().coerceAtLeast(1)
    }

    private fun refreshDisplayHz(): Float {
        val hz = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display?.refreshRate ?: 60f
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay?.refreshRate ?: 60f
            }
        }.getOrDefault(60f)
        displayRefreshHz = hz
        return hz
    }

    private fun refreshTelemetryAsync(@Suppress("UNUSED_PARAMETER") expectVulkan: Boolean) {
        activityScope.launch(Dispatchers.IO) {
            val tel = com.stormneogeo.emulator.vulkandriver.VulkanDriverRepository.readGraphicsTelemetry(this@EmulatorActivity)
            val vkLabel = tel.vulkanDeviceApi.ifBlank { tel.vulkanInstanceApi }.let { ver ->
                if (ver.isNotBlank()) "Vulkan $ver" else "Vulkan"
            }
            val glesLabel = if (tel.glesVersion.isNotBlank()) "GLES ${tel.glesVersion}" else "GLES"
            withContext(Dispatchers.Main) {
                activeBackendLabelState.value = if (useVulkanState.value) vkLabel else glesLabel
            }
        }
    }

    private fun fallbackToOpenGlFromVulkan() {
        vulkanReady.set(false)
        vkRenderFailures.set(0)
        vkLock.withLock { NativeCore.nativeVkDestroy() }
        runOnUiThread {
            if (useVulkanState.value) {
                useVulkanState.value = false
                activeBackendLabelState.value = "GLES"
                glView?.let { gl -> gl.post { gl.onResume() } }
                showToast(getString(R.string.toast_vulkan_fallback))
                refreshTelemetryAsync(false)
            }
        }
    }

    private fun renderVulkanFrame() {
        if (!vulkanReady.get() || nativeHandle == 0L) return
        val cfg = NeogeoPrefs.coreConfigState.value
        val overlayProf = NeogeoPrefs.getOverlayProfile(activeSystem)
        val displayMode = overlayProf.shaderOverlay
        val ghosting = if (isThermalThrottled.get()) 0f else cfg.lcdGhosting / 100f
        val ccStrength = if (cfg.colorCorrectionMode == NativeCore.CC_DISABLED) 0f else 1f
        val isGray = false
        val intScale = cfg.aspectMode == 1
        var rendered = true
        vkLock.withLock {
            if (vulkanReady.get()) {
                val h = nativeHandle
                if (h != 0L) {
                    rendered = NativeCore.nativeVkRender(
                        h,
                        glVpX,
                        vkVpY,
                        glVpW,
                        glVpH,
                        displayMode,
                        activeRotationDeg,
                        ghosting,
                        ccStrength,
                        isGray,
                        intScale,
                    )
                }
            }
        }
        if (rendered) {
            vkRenderFailures.set(0)
        } else if (vkRenderFailures.incrementAndGet() >= 45) {
            fallbackToOpenGlFromVulkan()
        }
    }

    private fun requestVideoRender() {
        if (useVulkanState.value) {
            if (Thread.currentThread() === emuThread) {
                renderVulkanFrame()
            } else {
                pendingVkRender.set(true)
            }
        } else {
            glView?.requestRender()
        }
    }

    private fun bootNativeCore(rom: RomEntry) {
        isBootCompleted.set(false)
        val seedLoggedIn = RetroAchievementsClient.isLoggedIn()
        val seedHc = seedLoggedIn && NeogeoPrefs.isRaHardcore()
        lastRaLoggedInState = seedLoggedIn
        raHardcoreActive.set(seedHc)
        raHardcoreActiveState.value = seedHc
        activityScope.launch(Dispatchers.IO) {
            val cachedRom = RomRepository.materializeRomToCache(this@EmulatorActivity, rom)
            if (cachedRom == null) {
                activityScope.launch(Dispatchers.Main) {
                    Toast.makeText(this@EmulatorActivity, getString(R.string.toast_rom_read_error), Toast.LENGTH_LONG).show()
                    finish()
                }
                return@launch
            }

            val patchFile = if (rom.softPatchUri.isNotBlank()) {
                RomRepository.materializeUriToCache(
                    this@EmulatorActivity,
                    Uri.parse(rom.softPatchUri),
                    "patches",
                )
            } else null

            val h = NativeCore.nativeCreate()
            if (h == 0L) {
                activityScope.launch(Dispatchers.Main) { finish() }
                return@launch
            }

            val raActiveHardcore = RetroAchievementsClient.isLoggedIn() && RetroAchievementsClient.isHardcore()
            raHardcoreActive.set(raActiveHardcore)
            runOnUiThread { raHardcoreActiveState.value = raActiveHardcore }

            coreLock.withLock {
                nativeHandle = h
                applyCoreConfigLocked(h, rom)
                val rc = NativeCore.nativeLoadRomFile(h, cachedRom.absolutePath)
                if (rc != 0) {
                    NativeCore.nativeDestroy(h)
                    nativeHandle = 0L
                    activityScope.launch(Dispatchers.Main) {
                        Toast.makeText(this@EmulatorActivity, getString(R.string.toast_core_start_fail), Toast.LENGTH_LONG).show()
                        finish()
                    }
                    return@launch
                }

                if (patchFile != null) {
                    NativeCore.nativeApplyPatchFile(h, patchFile.absolutePath)
                }

                val sramFile = RomRepository.getSramFile(this@EmulatorActivity, rom)
                if (sramFile.exists() && sramFile.length() > 0L) {
                    NativeCore.nativeLoadSramFile(h, sramFile.absolutePath)
                }

                val wh = IntArray(2)
                val nativeFps = NativeCore.nativeGetVideoInfo(h, wh)
                if (wh[0] > 0 && wh[1] > 0) {
                    videoWidthState.intValue = wh[0]
                    videoHeightState.intValue = wh[1]
                }
                if (nativeFps in 30f..120f) {
                    targetFrameDurationNs = (1_000_000_000.0 / nativeFps.toDouble()).toLong()
                } else {
                    targetFrameDurationNs = FRAME_DURATION_NS
                }

                NativeCore.getRomInfo(h)?.let { info ->
                    val coreName = info.activeCore.ifBlank { NativeCore.CORE_BRAND_NAME }
                    activeCoreLabelState.value = coreName
                    RetroAchievementsClient.currentCoreName = coreName
                    val newTilt = romSupportsTilt || info.hasTilt
                    val newGyro = romSupportsGyro || info.hasGyro
                    if (newTilt != romSupportsTilt || newGyro != romSupportsGyro) {
                        romSupportsTilt = newTilt
                        romSupportsGyro = newGyro
                        if (isActivityResumed) {
                            runOnUiThread {
                                if (isActivityResumed) registerMotionSensorsIfNeeded()
                            }
                        }
                    }
                }

                // Sync Hardcore gatekeeper BEFORE running any frames (never load save states or cheats in Hardcore)
                NativeCore.setHardcoreMode(h, raActiveHardcore)
                if (raActiveHardcore) {
                    NativeCore.nativeCheatsClear(h)
                } else {
                    val cheats = NeogeoPrefs.getCheatsForRom(RomRepository.getRomStorageKey(rom))
                    applyCheatsLocked(h, cheats)
                }

                NativeCore.nativeSetRtc(h, true, System.currentTimeMillis() / 1000L)
                NativeCore.nativeAudioStart(h)
                NativeCore.nativeSetAudioLatencyMs(h, NeogeoPrefs.coreConfigState.value.audioLatencyMs)
                NativeCore.nativeSetAudioStereoPanorama(h, NeogeoPrefs.coreConfigState.value.audioStereoPanorama)
                if (NeogeoPrefs.coreConfigState.value.audioMuted) {
                    NativeCore.nativeAudioPause(true)
                }
            }

            val postBootCfg = NeogeoPrefs.coreConfigState.value
            if (postBootCfg.autoLoadOnStart && !raActiveHardcore) {
                val autoFile = RomRepository.getStateFile(this@EmulatorActivity, rom, 0)
                if (autoFile.isFile && autoFile.length() > 0L) {
                    coreLock.withLock {
                        if (nativeHandle != 0L) {
                            NativeCore.nativeLoadStateFile(nativeHandle, autoFile.absolutePath)
                        }
                    }
                }
            }
            sessionStartMs = System.currentTimeMillis()
            syncPostProcessConfig()
            startEmulationLoop()
            startPeriodicAutoSaveLoopIfNeeded(rom)
                isBootCompleted.set(true)

            // Lookup RetroAchievements & activate live rcheevos runtime if signed in
            lastRaLoggedInState = RetroAchievementsClient.isLoggedIn()
            if (lastRaLoggedInState) {
                val loadedHash = coreLock.withLock {
                    if (nativeHandle != 0L) NativeCore.raGetLoadedRomHash(nativeHandle) else null
                }
                val raHash = loadedHash?.takeIf { it.isNotBlank() }
                    ?: NativeCore.nativeComputeRaHash(cachedRom.absolutePath, rom.platform)
                if (!raHash.isNullOrBlank()) {
                    activeRaHash = raHash
                    val session = RetroAchievementsClient.lookupGameSession(raHash)
                    if (session != null) {
                        raSessionState.value = session
                        val activeHc = raHardcoreActive.get()
                        RetroAchievementsClient.startSession(session.gameId, raHash, activeHc)
                        coreLock.withLock {
                            if (nativeHandle != 0L) {
                                activateRaRuntimeLocked(nativeHandle, session, activeHc)
                            }
                        }
                        showRaStartupBanner(session, activeHc)
                        startRaLoops()
                    }
                }
            }
        }
    }

    private fun refreshRaSessionAsync() {
        val rom = romEntry ?: return
        if (!RetroAchievementsClient.isLoggedIn()) {
            raPollJob?.cancel()
            raPingJob?.cancel()
            raSessionState.value = null
            if (raHardcoreActive.get()) {
                raHardcoreActive.set(false)
                runOnUiThread { raHardcoreActiveState.value = false }
                coreLock.withLock {
                    if (nativeHandle != 0L) {
                        NativeCore.setHardcoreMode(nativeHandle, false)
                        NativeCore.raClearAll(nativeHandle)
                    }
                }
            }
            return
        }
        activityScope.launch(Dispatchers.IO) {
            val loadedHash = coreLock.withLock {
                if (nativeHandle != 0L) NativeCore.raGetLoadedRomHash(nativeHandle) else null
            }
            val raHash = loadedHash?.takeIf { it.isNotBlank() }
                ?: RomRepository.materializeRomToCache(this@EmulatorActivity, rom)?.let { cachedRom ->
                    NativeCore.nativeComputeRaHash(cachedRom.absolutePath, rom.platform)
                }
                ?: return@launch
            activeRaHash = raHash
            val session = RetroAchievementsClient.lookupGameSession(raHash) ?: return@launch
            val wasNull = raSessionState.value == null
            raSessionState.value = session
            if (wasNull) {
                val activeHc = RetroAchievementsClient.isHardcore()
                raHardcoreActive.set(activeHc)
                runOnUiThread { raHardcoreActiveState.value = activeHc }
                RetroAchievementsClient.startSession(session.gameId, raHash, activeHc)
                coreLock.withLock {
                    if (nativeHandle != 0L) {
                        NativeCore.setHardcoreMode(nativeHandle, activeHc)
                        applyCoreConfigLocked(nativeHandle, rom)
                        if (activeHc) NativeCore.nativeCheatsClear(nativeHandle)
                        activateRaRuntimeLocked(nativeHandle, session, activeHc)
                    }
                }
                showRaStartupBanner(session, activeHc)
                startRaLoops()
            }
        }
    }

    private fun sleepUntilNs(targetNs: Long, thermalThrottle: Boolean) {
        var remainingNs = targetNs - System.nanoTime()
        if (remainingNs <= 0L) return
        if (thermalThrottle) {
            LockSupport.parkNanos(remainingNs)
            return
        }
        if (remainingNs > 2_000_000L) {
            LockSupport.parkNanos(remainingNs - 1_500_000L)
        }
        while (isRunning.get() && !isPaused.get()) {
            remainingNs = targetNs - System.nanoTime()
            if (remainingNs <= 0L) break
            if (remainingNs > 400_000L) {
                Thread.yield()
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Thread.onSpinWait()
            } else {
                Thread.yield()
            }
        }
    }

    @Volatile private var lastHintedFrameRate: Float = -1f

    private fun updateSurfaceFrameRateHint(frameGenEnabled: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || displayRefreshHz < 75f) return
        val targetRate = if (frameGenEnabled) 120f else 60f
        if (lastHintedFrameRate == targetRate) return
        runOnUiThread {
            val activeSurface = if (useVulkanState.value) {
                vkView?.holder?.surface
            } else {
                glView?.holder?.surface
            }
            if (activeSurface != null && activeSurface.isValid) {
                runCatching {
                    activeSurface.setFrameRate(targetRate, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
                    lastHintedFrameRate = targetRate
                }
            }
        }
    }

    private fun syncPostProcessConfig() {
        val cfg = NeogeoPrefs.coreConfigState.value
        val overlayProf = NeogeoPrefs.getOverlayProfile(activeSystem)
        val effectiveFilter = overlayProf.shaderOverlay
        val fsrMode = when (effectiveFilter) {
            NativeCore.FILTER_FSR1 -> 1
            NativeCore.FILTER_FSR3 -> 2
            else -> 0
        }
        runCatching {
            NativeCore.nativeSetPostProcess(
                fsrMode,
                cfg.fsrSharpness.coerceIn(0, 100) / 100f,
                cfg.fsrQualityMode.coerceIn(0, 5),
                cfg.frameGenerationEnabled,
            )
        }
        if (!cfg.frameGenerationEnabled) {
            runCatching { NativeCore.nativeSetFrameGenAlpha(0.0f) }
        }
        val dMode = cfg.depth3dMode.coerceIn(0, 3)
        val dStrength = cfg.depth3dStrength.coerceIn(25, 100) / 100f
        runCatching { NativeCore.nativeSetDepth3d(dMode, dStrength) }
        if (dMode != NativeCore.DEPTH_3D_GYRO_PARALLAX) {
            smoothDepthTiltX = 0f
            smoothDepthTiltY = 0f
            hasDepthBaseline = false
            runCatching { NativeCore.nativeSetDepth3dTilt(0f, 0f) }
        }
        if (dMode != activeDepth3dMode) {
            activeDepth3dMode = dMode
            if (isActivityResumed) {
                registerMotionSensorsIfNeeded()
            }
        }
        updateSurfaceFrameRateHint(cfg.frameGenerationEnabled)
    }

    private fun startEmulationLoop() {
        isRunning.set(true)
        emuThread = Thread({
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_DISPLAY)
            var nextTickNs = System.nanoTime()
            var frameCounter = 0
            var fpsFrameCount = 0
            var fpsLastMs = System.currentTimeMillis()
            var wasRewinding = false
            var lastFastForwardMult = 1.0f

            while (isRunning.get()) {
                if (isPaused.get() || nativeHandle == 0L) {
                    if (nativeHandle != 0L && useVulkanState.value && pendingVkRender.compareAndSet(true, false)) {
                        renderVulkanFrame()
                    }
                    try {
                        Thread.sleep(16)
                    } catch (_: InterruptedException) {
                        break
                    }
                    nextTickNs = System.nanoTime()
                    continue
                }

                val ff = fastForward.get()
                val cfg = NeogeoPrefs.coreConfigState.value
                val isSlowFf = ff && cfg.fastForwardMultiplier > 0.01f && cfg.fastForwardMultiplier < 0.98f
                val isMaxFf = ff && (cfg.fastForwardMultiplier <= 0.01f || cfg.fastForwardMultiplier >= 10.0f)
                val mult = when {
                    !ff -> 1
                    isSlowFf -> 1
                    isMaxFf -> 8
                    cfg.fastForwardMultiplier <= 1.25f -> 1
                    else -> cfg.fastForwardMultiplier.roundToInt().coerceIn(2, 6)
                }
                var rumble = 0f
                val isRewindingHeld = rewindHeld.get() && !raHardcoreActive.get()

                if (isRewindingHeld) {
                    if (!wasRewinding) {
                        wasRewinding = true
                        NativeCore.nativeSetRewindActive(nativeHandle, true)
                        NativeCore.nativeAudioPause(shouldMuteAudio())
                    }
                    var didRewind = false
                    var bufferEmptied = false
                    coreLock.withLock {
                        if (nativeHandle != 0L) {
                            val m = cfg.rewindSpeedMultiplier.coerceIn(0.5f, 4.0f)
                            val rwRate = when {
                                m <= 0.55f -> 0.10f
                                m <= 1.05f -> 0.25f
                                m <= 1.55f -> 0.50f
                                m <= 2.05f -> 1.00f
                                m <= 3.05f -> 2.00f
                                else -> 3.50f
                            }
                            val effInterval = cfg.rewindInterval.coerceAtLeast(1).toFloat()
                            val rc = NativeCore.nativeRewindStepSpeed(nativeHandle, rwRate / effInterval)
                            val avail = NativeCore.nativeRewindAvailableFrames(nativeHandle)
                            runOnUiThread { rewindFramesState.intValue = avail }
                            if (rc == 0) {
                                didRewind = true
                            }
                            if (rc != 0 || avail <= 0) {
                                bufferEmptied = true
                            }
                        } else {
                            bufferEmptied = true
                        }
                    }
                    if (didRewind) {
                        requestVideoRender()
                    }
                    if (bufferEmptied) {
                        rewindHeld.set(false)
                        rewindActiveState.value = false
                    }
                    frameCounter++
                    val remainingNs = nextTickNs + targetFrameDurationNs - System.nanoTime()
                    if (remainingNs > 0L) {
                        sleepUntilNs(System.nanoTime() + remainingNs.coerceAtMost(targetFrameDurationNs), isThermalThrottled.get())
                    }
                    nextTickNs = System.nanoTime()
                    continue
                }
                if (wasRewinding) {
                    wasRewinding = false
                    NativeCore.nativeSetRewindActive(nativeHandle, false)
                    NativeCore.nativeAudioPause(shouldMuteAudio())
                }

                val effFfMult = when {
                    isMaxFf -> 16.0f
                    isSlowFf -> cfg.fastForwardMultiplier.coerceIn(0.25f, 0.95f)
                    ff -> if (cfg.fastForwardMultiplier <= 0f) 16.0f else cfg.fastForwardMultiplier.coerceIn(0.5f, 16.0f)
                    slowMotionActive.get() -> 0.5f
                    else -> 1.0f
                }
                if (effFfMult != lastFastForwardMult) {
                    lastFastForwardMult = effFfMult
                    coreLock.withLock {
                        if (nativeHandle != 0L) NativeCore.nativeSetFastForward(nativeHandle, effFfMult)
                    }
                }

                val turboHz = cfg.turboRateHz.coerceIn(5, 30)
                val halfPeriod = (30 / turboHz).coerceAtLeast(1)
                val turboPulse = ((frameCounter / halfPeriod) % 2) == 0
                val activeTurboP1 = if (turboPulse) {
                    touchTurboMask.get() or physicalTurboMask.get() or axisTurboMask.get()
                } else 0
                val activeTurboP2 = if (turboPulse) {
                    physicalTurboMaskP2.get() or axisTurboMaskP2.get()
                } else 0
                val combinedP1 = touchKeyMask.get() or physicalKeyMask.get() or sensorKeyMask.get() or axisKeyMask.get() or activeTurboP1
                val combinedP2 = physicalKeyMaskP2.get() or axisKeyMaskP2.get() or activeTurboP2

                coreLock.withLock {
                    if (nativeHandle != 0L) {
                        NativeCore.nativeSetPlayerKeys(nativeHandle, 0, combinedP1)
                        NativeCore.nativeSetPlayerKeys(nativeHandle, 1, combinedP2)
                        for (i in 0 until mult) {
                            NativeCore.nativeRunFrame(nativeHandle)
                        }
                        rumble = NativeCore.nativeGetRumble(nativeHandle)
                    }
                }

                if (rumble > 0.25f && cfg.rumbleEnabled) {
                    val now = System.currentTimeMillis()
                    if (now - lastRumbleTimeMs > 60L) {
                        lastRumbleTimeMs = now
                        runCatching {
                            vibrator?.let { v ->
                                if (v.hasVibrator()) {
                                    val amp = (rumble * 255).roundToInt().coerceIn(40, 255)
                                    v.vibrate(VibrationEffect.createOneShot(32L, amp))
                                }
                            }
                        }
                    }
                }

                val skip = cfg.frameSkip.coerceIn(0, 4)
                val thermalThrottle = isThermalThrottled.get()
                val shouldRender = skip == 0 || (frameCounter % (skip + 1)) == 0
                val canHalfFrameGen = !useVulkanState.value || displayRefreshHz >= 85f
                val frameGenActive = cfg.frameGenerationEnabled && canHalfFrameGen && !ff && !thermalThrottle && skip == 0

                if (shouldRender) {
                    pendingVkRender.set(false)
                    NativeCore.nativeSetFrameGenAlpha(0.0f)
                    requestVideoRender()
                } else if (useVulkanState.value && pendingVkRender.compareAndSet(true, false)) {
                    NativeCore.nativeSetFrameGenAlpha(0.0f)
                    renderVulkanFrame()
                } else if (!frameGenActive) {
                    NativeCore.nativeSetFrameGenAlpha(0.0f)
                }

                frameCounter++
                fpsFrameCount++
                val nowFpsMs = System.currentTimeMillis()
                val elapsedFpsMs = nowFpsMs - fpsLastMs
                if (elapsedFpsMs >= 500L) {
                    val measured = ((fpsFrameCount * 1000L) / elapsedFpsMs).toInt().coerceAtLeast(0)
                    fpsValueState.intValue = measured
                    fpsFrameCount = 0
                    fpsLastMs = nowFpsMs
                }
                if (frameCounter % 30 == 0 && linkStatusState.value.mode == NativeCore.LINK_SNAPSHOT) {
                    pollAndSavePrinterImage()
                }
                if (frameCounter % 120 == 0 && linkStatusState.value.mode != NativeCore.LINK_NONE) {
                    refreshLinkStatus()
                }
                if (frameCounter % 300 == 0) {
                    flushSramIfDirty()
                }

                val stepDurationNs = if (isSlowFf || (!ff && slowMotionActive.get())) {
                    (targetFrameDurationNs.toDouble() / effFfMult.coerceIn(0.25f, 0.95f)).toLong()
                } else {
                    targetFrameDurationNs
                }
                if (!ff || isSlowFf || cfg.fastForwardMultiplier <= 1.25f) {
                    nextTickNs += stepDurationNs
                    val remainingBefore = nextTickNs - System.nanoTime()
                    if (remainingBefore < -stepDurationNs * 4) {
                        nextTickNs = System.nanoTime()
                    } else if (remainingBefore > 0L) {
                        if (frameGenActive) {
                            val midTickNs = nextTickNs - (stepDurationNs / 2L)
                            sleepUntilNs(midTickNs, thermalThrottle)
                            if (isRunning.get() && !isPaused.get() && !fastForward.get()) {
                                NativeCore.nativeSetFrameGenAlpha(0.5f)
                                requestVideoRender()
                            }
                        }
                        sleepUntilNs(nextTickNs, thermalThrottle)
                    }
                } else {
                    NativeCore.nativeSetFrameGenAlpha(0.0f)
                    nextTickNs = System.nanoTime()
                }
            }
        }, "StormNeogeoEmuThread").apply { start() }
    }

    private fun applyCoreConfig() {
        val rom = romEntry ?: return
        coreLock.withLock {
            if (nativeHandle != 0L) applyCoreConfigLocked(nativeHandle, rom)
        }
        NativeCore.nativeAudioPause(shouldMuteAudio())
        syncPostProcessConfig()
        requestVideoRender()
    }

    private fun applyCoreConfigLocked(h: Long, @Suppress("UNUSED_PARAMETER") rom: RomEntry) {
        val cfg = NeogeoPrefs.coreConfigState.value
        val overlayProf = NeogeoPrefs.getOverlayProfile(activeSystem)
        val effFilter = overlayProf.shaderOverlay
        val hc = raHardcoreActive.get()
        val unifiedCore = NativeCore.CORE_UNIFIED
        val thermalThrottle = isThermalThrottled.get()
        val effLcdGhosting = if (thermalThrottle) 0 else cfg.lcdGhosting
        val effRunAhead = if (thermalThrottle) 0 else cfg.runAheadFrames
        val effResScale = if (thermalThrottle) 1 else cfg.resolutionScale
        val effUpscaleMode = if (thermalThrottle) NativeCore.UPSCALE_NONE else cfg.upscaleMode
        val effRewindEnabled = if (hc) false else cfg.rewindEnabled
        val effOverclockPct = if (hc) 100 else cfg.cpuOverclockPct

        NativeCore.nativeSetConfig(
            h,
            unifiedCore, unifiedCore, unifiedCore,
            cfg.hwModel, cfg.sgbBorders, cfg.colorCorrectionMode,
            cfg.dmgPaletteIndex, null, effLcdGhosting, effFilter,
            cfg.audioHighpassMode, cfg.audioInterpMode,
            cfg.channelVolumes.toFloatArray(), cfg.masterVolume,
            effRunAhead, effRewindEnabled, cfg.rewindBufferMb, cfg.rewindInterval,
            cfg.biosPrimaryPath.ifBlank { com.stormneogeo.emulator.data.StormUserStorage.resolveSubdir(this, "bios").apply { mkdirs() }.absolutePath },
            cfg.biosSecondaryPath.ifBlank { com.stormneogeo.emulator.data.StormUserStorage.resolveSubdir(this, "saves").apply { mkdirs() }.absolutePath },
            cfg.biosHandheldPath, cfg.biosAddonPath,
            cfg.skipBiosIntro, cfg.dynamicRateControl, cfg.drcMaxSkew,
        )
        NativeCore.nativeSetPokemonMiniConfig(h, cfg.biosExtraPath, cfg.pokeminiPaletteIndex)
        NativeCore.nativeSetUpscale(h, effResScale, effUpscaleMode)
        NativeCore.nativeSetPerformance(h, effOverclockPct, cfg.frameSkip)
        NativeCore.nativeSetOptimizationProfile(h, NeogeoPrefs.getEffectiveOptimizationProfile())
        NativeCore.nativeSetCompilerConfig(h, cfg.enableStormCompiler, cfg.stormCompilerMode)
        NativeCore.nativeSetSolarLux(h, cfg.solarLux)
        NativeCore.nativeSetAudioLatencyMs(h, cfg.audioLatencyMs)
        NativeCore.nativeSetAudioStereoPanorama(h, cfg.audioStereoPanorama)
        val wh = IntArray(2)
        val nativeFps = NativeCore.nativeGetVideoInfo(h, wh)
        if (nativeFps in 30f..120f) {
            targetFrameDurationNs = (1_000_000_000.0 / nativeFps.toDouble()).toLong()
        }
        NativeCore.getRomInfo(h)?.let { info ->
            val coreName = info.activeCore.ifBlank { NativeCore.CORE_BRAND_NAME }
            activeCoreLabelState.value = coreName
            RetroAchievementsClient.currentCoreName = coreName
        }
    }

    private fun refreshLinkStatus(): LinkStatusInfo {
        val st = coreLock.withLock {
            if (nativeHandle != 0L) parseLinkStatus(NativeCore.nativeLinkGetStatus(nativeHandle)) else LinkStatusInfo()
        }
        linkStatusState.value = st
        return st
    }

    private fun pollAndSavePrinterImage() {
        val wh = IntArray(2)
        val pixels = coreLock.withLock {
            if (nativeHandle != 0L) NativeCore.nativePollPrinterImage(nativeHandle, wh) else null
        } ?: return
        val w = wh[0]
        val h = wh[1]
        if (w <= 0 || h <= 0 || pixels.size < w * h) return

        for (i in pixels.indices) {
            val v = pixels[i]
            val r = v and 0xFF
            val g = (v ushr 8) and 0xFF
            val b = (v ushr 16) and 0xFF
            pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, w, 0, 0, w, h)
        runCatching {
            val dir = java.io.File(getExternalFilesDir(Environment.DIRECTORY_PICTURES), "Snapshots").apply { mkdirs() }
            val out = java.io.File(dir, "snapshot_${System.currentTimeMillis()}.png")
            FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        bmp.recycle()
        showToast(getString(R.string.mp_printer_saved))
    }

    private fun applyCheats(cheats: List<CheatItem>) {
        if (raHardcoreActive.get()) {
            coreLock.withLock {
                if (nativeHandle != 0L) NativeCore.nativeCheatsClear(nativeHandle)
            }
            showToast(getString(R.string.ra_hardcore_blocked_cheats))
            return
        }
        coreLock.withLock {
            if (nativeHandle != 0L) applyCheatsLocked(nativeHandle, cheats)
        }
    }

    private fun applyCheatsLocked(h: Long, cheats: List<CheatItem>) {
        NativeCore.nativeCheatsClear(h)
        cheats.forEach { c ->
            if (c.enabled) {
                NativeCore.nativeCheatAdd(h, c.name, c.code, true)
            }
        }
    }

    private fun saveStateSlot(slot: Int) {
        val rom = romEntry ?: return
        val file = RomRepository.getStateFile(this, rom, slot)
        val thumbFile = RomRepository.getStateThumbFile(this, rom, slot)
        coreLock.withLock {
            if (nativeHandle == 0L) return
            val rc = NativeCore.nativeSaveStateFile(nativeHandle, file.absolutePath)
            if (rc == 0) {
                val progFile = java.io.File("${file.absolutePath}.raprog")
                if (raSessionState.value != null) {
                    val progBytes = NativeCore.raSerializeProgress(nativeHandle)
                    if (progBytes != null && progBytes.isNotEmpty()) {
                        runCatching { progFile.writeBytes(progBytes) }
                    } else if (progFile.exists()) {
                        progFile.delete()
                    }
                }
                val wh = IntArray(2)
                NativeCore.nativeGetVideoInfo(nativeHandle, wh)
                val w = wh[0].coerceAtLeast(160)
                val h = wh[1].coerceAtLeast(144)
                val px = IntArray(w * h)
                if (NativeCore.nativeCopyFrame(nativeHandle, px, w, NativeCore.PIXEL_FORMAT_RGBA8888) == 0) {
                    for (i in px.indices) {
                        val v = px[i]
                        val r = v and 0xFF
                        val g = (v ushr 8) and 0xFF
                        val b = (v ushr 16) and 0xFF
                        px[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                    }
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.setPixels(px, 0, w, 0, 0, w, h)
                    runCatching {
                        FileOutputStream(thumbFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
                    }
                    bmp.recycle()
                }
                showToast(if (slot == 0) getString(R.string.toast_quicksave_ok) else getString(R.string.toast_slot_saved_fmt, slot))
            }
        }
    }

    private fun captureLiveFrameBitmap(): Bitmap? {
        return coreLock.withLock {
            if (nativeHandle == 0L) return@withLock null
            val wh = IntArray(2)
            NativeCore.nativeGetVideoInfo(nativeHandle, wh)
            val w = wh[0].coerceAtLeast(160)
            val h = wh[1].coerceAtLeast(144)
            val px = IntArray(w * h)
            if (NativeCore.nativeCopyFrame(nativeHandle, px, w, NativeCore.PIXEL_FORMAT_RGBA8888) != 0) {
                return@withLock null
            }
            for (i in px.indices) {
                val v = px[i]
                val r = v and 0xFF
                val g = (v ushr 8) and 0xFF
                val b = (v ushr 16) and 0xFF
                px[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
            runCatching {
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                    setPixels(px, 0, w, 0, 0, w, h)
                }
            }.getOrNull()
        }
    }

    private fun captureScreenshot() {
        val rom = romEntry ?: return
        coreLock.withLock {
            if (nativeHandle == 0L) return
            val wh = IntArray(2)
            NativeCore.nativeGetVideoInfo(nativeHandle, wh)
            val w = wh[0].coerceAtLeast(160)
            val h = wh[1].coerceAtLeast(144)
            val px = IntArray(w * h)
            if (NativeCore.nativeCopyFrame(nativeHandle, px, w, NativeCore.PIXEL_FORMAT_RGBA8888) == 0) {
                for (i in px.indices) {
                    val v = px[i]
                    val r = v and 0xFF
                    val g = (v ushr 8) and 0xFF
                    val b = (v ushr 16) and 0xFF
                    px[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                bmp.setPixels(px, 0, w, 0, 0, w, h)
                val dir = com.stormneogeo.emulator.data.StormUserStorage.resolveSubdir(this, "screenshots")
                val safeTitle = rom.displayTitle.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "shot" }
                val outFile = java.io.File(dir, "${safeTitle}_${System.currentTimeMillis()}.png")
                val saved = runCatching {
                    FileOutputStream(outFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    true
                }.getOrDefault(false)
                bmp.recycle()
                showToast(if (saved) getString(R.string.toast_screenshot_saved_fmt, outFile.name) else getString(R.string.toast_screenshot_fail))
            }
        }
    }

    private fun applySoftPatchFromUri(uri: Uri) {
        if (raHardcoreActive.get()) {
            showToast(getString(R.string.ra_hardcore_blocked_patch))
            return
        }
        val cachePatch = java.io.File(cacheDir, "active_soft_patch_${System.currentTimeMillis()}.patch")
        val copied = runCatching {
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(cachePatch).use { output -> input.copyTo(output) }
            }
            cachePatch.exists() && cachePatch.length() > 4L
        }.getOrDefault(false)
        if (!copied) {
            cachePatch.delete()
            showToast(getString(R.string.toast_patch_read_fail))
            return
        }
        val rc = coreLock.withLock {
            if (nativeHandle == 0L) -1 else NativeCore.nativeApplyPatchFile(nativeHandle, cachePatch.absolutePath)
        }
        cachePatch.delete()
        if (rc == 0) {
            setPaused(false)
            showToast(getString(R.string.toast_patch_applied))
        } else {
            showToast(getString(R.string.toast_patch_incompatible))
        }
    }

    private fun loadStateSlot(slot: Int) {
        if (raHardcoreActive.get()) {
            showToast(getString(R.string.ra_hardcore_blocked_load_state))
            return
        }
        val rom = romEntry ?: return
        val file = RomRepository.getStateFile(this, rom, slot)
        if (!file.exists()) {
            showToast(getString(R.string.toast_slot_empty_fmt, slot))
            return
        }
        coreLock.withLock {
            if (nativeHandle == 0L) return
            val rc = NativeCore.nativeLoadStateFile(nativeHandle, file.absolutePath)
            if (rc == NativeCore.STORM_ERR_HARDCORE_BLOCKED) {
                showToast(getString(R.string.ra_hardcore_blocked_load_state))
            } else if (rc == 0) {
                val progFile = java.io.File("${file.absolutePath}.raprog")
                if (progFile.exists() && raSessionState.value != null) {
                    runCatching {
                        val bytes = progFile.readBytes()
                        if (bytes.isNotEmpty()) {
                            NativeCore.raDeserializeProgress(nativeHandle, bytes)
                        }
                    }
                }
                requestVideoRender()
                showToast(if (slot == 0) getString(R.string.toast_quickload_ok) else getString(R.string.toast_slot_loaded_fmt, slot))
            }
        }
    }

    private fun performRewindStep() {
        if (raHardcoreActive.get()) {
            showToast(getString(R.string.ra_hardcore_blocked_rewind))
            return
        }
        coreLock.withLock {
            if (nativeHandle == 0L) return
            NativeCore.nativeFlushRewindAudio(nativeHandle)
            val rc = NativeCore.nativeRewindStep(nativeHandle)
            if (rc == NativeCore.STORM_ERR_HARDCORE_BLOCKED) {
                showToast(getString(R.string.ra_hardcore_blocked_rewind))
            } else if (rc == 0) {
                rewindFramesState.intValue = NativeCore.nativeRewindAvailableFrames(nativeHandle)
                requestVideoRender()
            } else {
                showToast(getString(R.string.toast_rewind_empty))
            }
        }
    }

    private fun shouldMuteAudio(): Boolean {
        val cfg = NeogeoPrefs.coreConfigState.value
        return isPaused.get() || cfg.audioMuted || rewindHeld.get() || (fastForward.get() && cfg.muteAudioOnFastForward)
    }

    private fun applyFastForwardState(enabled: Boolean): Float {
        if (enabled && rewindHeld.get()) {
            applyRewindState(false)
        }
        fastForward.set(enabled)
        fastForwardActiveState.value = enabled
        val cfg = NeogeoPrefs.coreConfigState.value
        val rawMult = if (enabled) cfg.fastForwardMultiplier else 1.0f
        val mult = if (raHardcoreActive.get()) rawMult.coerceAtLeast(1.0f) else rawMult
        val nativeMult = if (enabled) (if (mult <= 0.01f || mult >= 10.0f) 16.0f else mult.coerceIn(0.25f, 8.0f)) else 1.0f
        coreLock.withLock {
            if (nativeHandle != 0L) NativeCore.nativeSetFastForward(nativeHandle, nativeMult)
        }
        NativeCore.nativeAudioPause(shouldMuteAudio())
        return mult
    }

    private fun applyRewindState(enabled: Boolean): Boolean {
        if (!enabled) {
            rewindHeld.set(false)
            rewindActiveState.value = false
            coreLock.withLock {
                if (nativeHandle != 0L) NativeCore.nativeSetRewindActive(nativeHandle, false)
            }
            NativeCore.nativeAudioPause(shouldMuteAudio())
            return false
        }
        if (raHardcoreActive.get()) {
            showToast(getString(R.string.ra_hardcore_blocked_rewind))
            rewindHeld.set(false)
            rewindActiveState.value = false
            return false
        }
        var avail = 0
        coreLock.withLock {
            if (nativeHandle != 0L) {
                avail = NativeCore.nativeRewindAvailableFrames(nativeHandle)
                runOnUiThread { rewindFramesState.intValue = avail }
            }
        }
        if (avail <= 0) {
            showToast(getString(R.string.toast_rewind_empty))
            rewindHeld.set(false)
            rewindActiveState.value = false
            return false
        }
        if (fastForward.get()) {
            applyFastForwardState(false)
        }
        rewindHeld.set(true)
        rewindActiveState.value = true
        coreLock.withLock {
            if (nativeHandle != 0L) NativeCore.nativeSetRewindActive(nativeHandle, true)
        }
        NativeCore.nativeAudioPause(shouldMuteAudio())
        return true
    }

    private fun togglePauseMenu() {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastPauseToggleMs < 280L) return
        lastPauseToggleMs = now
        setPaused(!showPauseMenuState.value)
    }

    private fun setPaused(paused: Boolean) {
        if (paused && rewindHeld.get()) {
            applyRewindState(false)
        }
        isPaused.set(paused)
        showPauseMenuState.value = paused
        NativeCore.nativeAudioPause(shouldMuteAudio())
        if (paused) {
            coreLock.withLock {
                if (nativeHandle != 0L) {
                    rewindFramesState.intValue = NativeCore.nativeRewindAvailableFrames(nativeHandle)
                }
            }
            livePauseFrameState.value = captureLiveFrameBitmap()
            flushSramIfDirty()
        } else if (!showOverlayPickerState.value) {
            livePauseFrameState.value = null
        }
    }

    private fun pushCombinedKeys() {
        val h = nativeHandle
        if (h == 0L) return
        val p1 = touchKeyMask.get() or physicalKeyMask.get() or sensorKeyMask.get() or axisKeyMask.get()
        val p2 = physicalKeyMaskP2.get() or axisKeyMaskP2.get()
        NativeCore.nativeSetPlayerKeys(h, 0, p1)
        NativeCore.nativeSetPlayerKeys(h, 1, p2)
    }

    private fun flushSramIfDirty() {
        val rom = romEntry ?: return
        coreLock.withLock {
            if (nativeHandle != 0L && NativeCore.nativeIsSramDirty(nativeHandle)) {
                val sramFile = RomRepository.getSramFile(this, rom)
                NativeCore.nativeSaveSramFile(nativeHandle, sramFile.absolutePath)
            }
        }
    }

    private fun flushSram() {
        val rom = romEntry ?: return
        coreLock.withLock {
            if (nativeHandle != 0L) {
                val sramFile = RomRepository.getSramFile(this, rom)
                NativeCore.nativeSaveSramFile(nativeHandle, sramFile.absolutePath)
            }
        }
        if (sessionStartMs > 0L) {
            val deltaSec = ((System.currentTimeMillis() - sessionStartMs) / 1000L).coerceAtLeast(0L)
            sessionStartMs = System.currentTimeMillis()
            val list = NeogeoPrefs.getCachedRoms().map {
                if (it.uriString == rom.uriString) {
                    it.copy(
                        lastPlayedEpochMs = System.currentTimeMillis(),
                        totalPlaySeconds = it.totalPlaySeconds + deltaSec,
                    )
                } else it
            }
            NeogeoPrefs.saveCachedRoms(list)
        }
    }

    private fun showToast(msg: String) {
        activityScope.launch(Dispatchers.Main) {
            statusToastState.value = msg
            kotlinx.coroutines.delay(1800)
            if (statusToastState.value == msg) statusToastState.value = null
        }
    }

    private fun registerMotionSensorsIfNeeded() {
        val mgr = sensorManager ?: return
        mgr.unregisterListener(this)
        depthUsesRotationVector = false
        hasDepthBaseline = false
        smoothDepthTiltX = 0f
        smoothDepthTiltY = 0f
        val wantDepthParallax = NeogeoPrefs.coreConfigState.value.depth3dMode == NativeCore.DEPTH_3D_GYRO_PARALLAX

        val rotSensor = if (wantDepthParallax) {
            mgr.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
                ?: mgr.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        } else null
        if (rotSensor != null) {
            depthUsesRotationVector = true
            mgr.registerListener(this, rotSensor, SensorManager.SENSOR_DELAY_GAME)
        }

        if (romSupportsTilt || activeSystem == ConsoleSystem.NGPC || (wantDepthParallax && !depthUsesRotationVector)) {
            mgr.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
                mgr.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            }
        }
        if (romSupportsGyro) {
            mgr.getDefaultSensor(Sensor.TYPE_GYROSCOPE)?.let {
                mgr.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun registerThermalListenerApi29() {
        val pm = powerManager ?: return
        val initialThrottled = pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE
        if (isThermalThrottled.getAndSet(initialThrottled) != initialThrottled) {
            applyCoreConfig()
        }
        val listener = (thermalListenerObj as? PowerManager.OnThermalStatusChangedListener)
            ?: PowerManager.OnThermalStatusChangedListener { status ->
                val throttle = status >= PowerManager.THERMAL_STATUS_MODERATE
                if (isThermalThrottled.getAndSet(throttle) != throttle) {
                    activityScope.launch(Dispatchers.IO) { applyCoreConfig() }
                }
            }.also { thermalListenerObj = it }
        runCatching { pm.addThermalStatusListener(listener) }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun unregisterThermalListenerApi29() {
        val pm = powerManager ?: return
        val listener = thermalListenerObj as? PowerManager.OnThermalStatusChangedListener ?: return
        runCatching { pm.removeThermalStatusListener(listener) }
    }

    override fun onResume() {
        super.onResume()
        refreshConnectedGamepadState()
        isActivityResumed = true
        supportActionBar?.hide()
        if (AppOrientationManager.isLocked()) {
            AppOrientationManager.applyToActivity(this)
        }
        AppThemeManager.applyImmersiveFullscreen(this)
        refreshDisplayHz()
        val resumeCfg = NeogeoPrefs.coreConfigState.value
        val vkSupported = packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_VULKAN_HARDWARE_VERSION) ||
            packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL) ||
            java.io.File("/system/lib64/libvulkan.so").exists() ||
            java.io.File("/system/lib/libvulkan.so").exists() ||
            java.io.File("/vendor/lib64/libvulkan.so").exists()
        val wantVulkanResume = resumeCfg.graphicsBackend == 1 && vkSupported
        val backendChanged = resumeCfg.graphicsBackend != activeGraphicsBackend
        val driverChanged = resumeCfg.customVulkanDriverPath != activeCustomDriverPath
        if (backendChanged || driverChanged) {
            activeGraphicsBackend = resumeCfg.graphicsBackend
            activeCustomDriverPath = resumeCfg.customVulkanDriverPath
            if (wantVulkanResume) {
                if (!useVulkanState.value) {
                    glView?.onPause()
                    useVulkanState.value = true
                    activeBackendLabelState.value = "Vulkan"
                    refreshTelemetryAsync(true)
                } else if (driverChanged) {
                    val surface = vkView?.holder?.surface
                    if (surface != null && surface.isValid) {
                        val ok = vkLock.withLock {
                            NativeCore.nativeVkDestroy()
                            NativeCore.nativeVkInit(
                                surface,
                                resumeCfg.customVulkanDriverPath,
                                applicationInfo.nativeLibraryDir,
                                cacheDir.absolutePath,
                            )
                        }
                        vkRenderFailures.set(0)
                        vulkanReady.set(ok)
                        if (ok) {
                            vkLock.withLock { NativeCore.nativeVkResize(glSurfaceW, glSurfaceH) }
                            pendingVkRender.set(true)
                            refreshTelemetryAsync(true)
                        } else {
                            useVulkanState.value = false
                            activeBackendLabelState.value = "GLES"
                            showToast(getString(R.string.toast_vulkan_fallback))
                            refreshTelemetryAsync(false)
                        }
                    } else {
                        showToast(getString(R.string.toast_vulkan_fallback))
                    }
                }
            } else if (useVulkanState.value) {
                vulkanReady.set(false)
                vkLock.withLock { NativeCore.nativeVkDestroy() }
                useVulkanState.value = false
                activeBackendLabelState.value = "GLES"
                refreshTelemetryAsync(false)
            }
        }
        if (!useVulkanState.value) glView?.onResume()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            registerThermalListenerApi29()
        }
        if (isBootCompleted.get() && nativeHandle != 0L) {
            val isLoggedInNow = RetroAchievementsClient.isLoggedIn()
            val wantHardcore = isLoggedInNow && NeogeoPrefs.isRaHardcore()
            val wasHardcore = raHardcoreActive.get()
            if (wantHardcore && !wasHardcore) {
                executeSwitchToHardcore()
            } else if (!wantHardcore && wasHardcore) {
                performSwitchToCasual(persistPref = false)
            } else if (!isLoggedInNow && raSessionState.value != null) {
                refreshRaSessionAsync()
            } else if (isLoggedInNow && !lastRaLoggedInState && raSessionState.value == null) {
                refreshRaSessionAsync()
            }
            lastRaLoggedInState = isLoggedInNow
        }
        val playableResumeShader = ShaderRepository.resolvePlayableSlangpPath(
            this,
            NeogeoPrefs.getOverlayProfile(activeSystem).retroArchShaderPath,
        )
        NativeCore.nativeSetRetroArchShader(playableResumeShader)
        applyCoreConfig()
        requestVideoRender()
        if (!showPauseMenuState.value) {
            isPaused.set(false)
            NativeCore.nativeAudioPause(shouldMuteAudio())
        }
        registerMotionSensorsIfNeeded()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            AppThemeManager.applyImmersiveFullscreen(this)
        }
    }

    private fun startPeriodicAutoSaveLoopIfNeeded(rom: RomEntry) {
        periodicAutoSaveJob?.cancel()
        val mins = NeogeoPrefs.coreConfigState.value.periodicAutoSaveMin
        if (mins <= 0) return
        val intervalMs = mins * 60_000L
        periodicAutoSaveJob = activityScope.launch(Dispatchers.IO) {
            while (isRunning.get()) {
                delay(intervalMs)
                if (isRunning.get() && !isPaused.get()) {
                    saveAutoStateSilent(rom)
                }
            }
        }
    }

    private fun saveAutoStateSilent(rom: RomEntry? = romEntry) {
        val target = rom ?: return
        if (!isBootCompleted.get() || raHardcoreActive.get()) return
        val file = RomRepository.getStateFile(this, target, 0)
        file.parentFile?.mkdirs()
        coreLock.withLock {
            if (nativeHandle == 0L) return
            val rc = NativeCore.nativeSaveStateFile(nativeHandle, file.absolutePath)
            if (rc == 0 && raSessionState.value != null) {
                val progFile = java.io.File("${file.absolutePath}.raprog")
                val progBytes = NativeCore.raSerializeProgress(nativeHandle)
                if (progBytes != null && progBytes.isNotEmpty()) {
                    runCatching { progFile.writeBytes(progBytes) }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        isActivityResumed = false
        isPaused.set(true)
        shakeReleaseJob?.cancel()
        sensorKeyMask.set(0)
        pushCombinedKeys()
        NativeCore.nativeAudioPause(true)
        if (NeogeoPrefs.coreConfigState.value.autoSaveOnExit) {
            saveAutoStateSilent()
        }
        flushSram()
        sensorManager?.unregisterListener(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            unregisterThermalListenerApi29()
        }
        if (!useVulkanState.value) glView?.onPause()
    }

    override fun onStop() {
        super.onStop()
        flushSram()
    }

    override fun onDestroy() {
        periodicAutoSaveJob?.cancel()
        shakeReleaseJob?.cancel()
        sensorKeyMask.set(0)
        isRunning.set(false)
        isPaused.set(false)
        pendingVkRender.set(false)
        vulkanReady.set(false)
        val thread = emuThread
        emuThread = null
        thread?.interrupt()
        val rom = romEntry
        val glRef = glView
        RetroAchievementsClient.currentCoreName = null
        com.stormneogeo.emulator.netplay.StormNetplaySessionManager.relayClient.stopRelayLoop()
        activityScope.cancel()
        inputDeviceListener?.let { l -> inputManagerRef?.unregisterInputDeviceListener(l) }
        Thread({
            runCatching { thread?.join(2500L) }
            if (rom != null) {
                coreLock.withLock {
                    if (nativeHandle != 0L) {
                        val sramFile = RomRepository.getSramFile(applicationContext, rom)
                        NativeCore.nativeSaveSramFile(nativeHandle, sramFile.absolutePath)
                    }
                }
            }
            coreLock.withLock {
                if (nativeHandle != 0L) {
                    NativeCore.nativeDestroy(nativeHandle)
                    nativeHandle = 0L
                }
            }
            vkLock.withLock { NativeCore.nativeVkDestroy() }
            if (glRef != null) {
                val latch = java.util.concurrent.CountDownLatch(1)
                glRef.queueEvent {
                    runCatching { NativeCore.nativeGlesDestroy() }
                    latch.countDown()
                }
                runCatching { latch.await(800L, java.util.concurrent.TimeUnit.MILLISECONDS) }
            }
        }, "StormNeogeoTeardown").apply {
            isDaemon = false
            start()
        }
        super.onDestroy()
    }

    private fun updateDepthParallaxTilt(rawRoll: Float, rawPitch: Float) {
        if (!hasDepthBaseline) {
            baseDepthRoll = rawRoll
            baseDepthPitch = rawPitch
            hasDepthBaseline = true
            return
        }
        val targetX = ((rawRoll - baseDepthRoll) / 0.42f).coerceIn(-1f, 1f)
        val targetY = ((rawPitch - baseDepthPitch) / 0.42f).coerceIn(-1f, 1f)
        smoothDepthTiltX += (targetX - smoothDepthTiltX) * 0.18f
        smoothDepthTiltY += (targetY - smoothDepthTiltY) * 0.18f
        NativeCore.nativeSetDepth3dTilt(
            smoothDepthTiltX.coerceIn(-1f, 1f),
            smoothDepthTiltY.coerceIn(-1f, 1f),
        )
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || nativeHandle == 0L) return
        val cfg = NeogeoPrefs.coreConfigState.value
        val wantDepthParallax = cfg.depth3dMode == NativeCore.DEPTH_3D_GYRO_PARALLAX
        when (event.sensor.type) {
            Sensor.TYPE_GAME_ROTATION_VECTOR,
            Sensor.TYPE_ROTATION_VECTOR -> if (wantDepthParallax) {
                SensorManager.getRotationMatrixFromVector(depthRotMatrix, event.values)
                val dispRot = @Suppress("DEPRECATION") windowManager?.defaultDisplay?.rotation ?: Surface.ROTATION_0
                val (axisX, axisY) = when (dispRot) {
                    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                }
                SensorManager.remapCoordinateSystem(depthRotMatrix, axisX, axisY, depthRemappedMatrix)
                SensorManager.getOrientation(depthRemappedMatrix, depthOrientAngles)
                updateDepthParallaxTilt(depthOrientAngles[2], depthOrientAngles[1])
            }
            Sensor.TYPE_ACCELEROMETER -> {
                if (romSupportsTilt && cfg.sensorTiltEnabled) {
                    val tx = (event.values[0] / 9.81f).coerceIn(-2f, 2f)
                    val ty = (event.values[1] / 9.81f).coerceIn(-2f, 2f)
                    NativeCore.nativeSetTilt(nativeHandle, tx, ty)
                }
                if (activeSystem == ConsoleSystem.NGPC && !isPaused.get()) {
                    val ax = event.values[0]
                    val ay = event.values[1]
                    val az = event.values[2]
                    val mag = kotlin.math.sqrt(ax * ax + ay * ay + az * az)
                    val nowMs = System.currentTimeMillis()
                    if (mag > 14.5f && nowMs - lastShakeTriggerMs > 220L) {
                        lastShakeTriggerMs = nowMs
                        sensorKeyMask.updateAndGet { it or NativeCore.KEY_SERVICE }
                        pushCombinedKeys()
                        if (cfg.rumbleEnabled) {
                            runCatching {
                                vibrator?.let { v ->
                                    if (v.hasVibrator()) {
                                        v.vibrate(VibrationEffect.createOneShot(24L, 120))
                                    }
                                }
                            }
                        }
                        shakeReleaseJob?.cancel()
                        shakeReleaseJob = activityScope.launch(Dispatchers.Main) {
                            delay(180L)
                            sensorKeyMask.updateAndGet { it and NativeCore.KEY_SERVICE.inv() }
                            pushCombinedKeys()
                        }
                    }
                }
                if (wantDepthParallax && !depthUsesRotationVector) {
                    val dispRot = @Suppress("DEPRECATION") windowManager?.defaultDisplay?.rotation ?: Surface.ROTATION_0
                    val ax = event.values[0] / 9.81f
                    val ay = event.values[1] / 9.81f
                    val (rx, ry) = when (dispRot) {
                        Surface.ROTATION_90 -> -ay to ax
                        Surface.ROTATION_180 -> -ax to -ay
                        Surface.ROTATION_270 -> ay to -ax
                        else -> ax to ay
                    }
                    updateDepthParallaxTilt(rx.coerceIn(-1f, 1f), ry.coerceIn(-1f, 1f))
                }
            }
            Sensor.TYPE_GYROSCOPE -> if (romSupportsGyro && cfg.sensorGyroEnabled) {
                NativeCore.nativeSetGyro(nativeHandle, event.values[2].coerceIn(-4f, 4f))
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun resolvePlayerForDevice(device: InputDevice?): Int {
        if (!com.stormneogeo.emulator.ui.settings.isPhysicalGamepadDevice(device)) return 1
        val dev = device ?: return 1
        val key = dev.descriptor.takeIf { !it.isNullOrBlank() } ?: "dev_${dev.vendorId}_${dev.productId}_${dev.name}"
        NeogeoPrefs.getDevicePortAssignment(key)?.let { return it }
        val im = inputManagerRef ?: getSystemService(android.hardware.input.InputManager::class.java) ?: return 1
        var idx = 0
        for (id in im.inputDeviceIds) {
            val d = im.getInputDevice(id) ?: continue
            if (com.stormneogeo.emulator.ui.settings.isPhysicalGamepadDevice(d)) {
                if (d.id == dev.id) return if (idx == 1) 2 else 1
                idx++
            }
        }
        return 1
    }

    private fun keyMatchesMapping(keyCode: Int, mapped: Int): Boolean {
        if (mapped == 0 || GamepadAxisBinding.isAxis(mapped)) return false
        return mapped == keyCode
    }

    private fun triggerAxisMatchesKeyCode(mapped: Int, ev: MotionEvent): Boolean {
        if (mapped == KeyEvent.KEYCODE_BUTTON_L2) {
            return maxOf(ev.getAxisValue(MotionEvent.AXIS_LTRIGGER), ev.getAxisValue(MotionEvent.AXIS_BRAKE)) > 0.45f
        }
        if (mapped == KeyEvent.KEYCODE_BUTTON_R2) {
            return maxOf(ev.getAxisValue(MotionEvent.AXIS_RTRIGGER), ev.getAxisValue(MotionEvent.AXIS_GAS)) > 0.45f
        }
        return false
    }

    private fun keyCodeMatchesTriggerAxis(keyCode: Int, mappedAxisBinding: Int): Boolean {
        if (!GamepadAxisBinding.isAxis(mappedAxisBinding)) return false
        return when (GamepadAxisBinding.axisCode(mappedAxisBinding)) {
            MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_BRAKE -> keyCode == KeyEvent.KEYCODE_BUTTON_L2
            MotionEvent.AXIS_RTRIGGER, MotionEvent.AXIS_GAS -> keyCode == KeyEvent.KEYCODE_BUTTON_R2
            else -> false
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_UNKNOWN) return super.onKeyDown(keyCode, event)
        if (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_BUTTON_MODE) {
            if (event?.repeatCount == 0) togglePauseMenu()
            return true
        }
        val player = resolvePlayerForDevice(event?.device)
        val matches = PhysicalAction.entries.filter { action ->
            val mapped = NeogeoPrefs.getKeyCodeForAction(action, player)
            keyMatchesMapping(keyCode, mapped) || keyCodeMatchesTriggerAxis(keyCode, mapped)
        }
        if (matches.isNotEmpty()) {
            var updatedMask = false
            val targetMask = if (player == 2) physicalKeyMaskP2 else physicalKeyMask
            val targetTurbo = if (player == 2) physicalTurboMaskP2 else physicalTurboMask
            matches.forEach { matched ->
                if (matched.isTurbo && matched.coreKeyMask != 0) {
                    targetTurbo.updateAndGet { it or matched.coreKeyMask }
                    updatedMask = true
                } else if (matched.coreKeyMask != 0) {
                    targetMask.updateAndGet { it or matched.coreKeyMask }
                    updatedMask = true
                } else if (event?.repeatCount == 0) {
                    handleHotkey(matched, pressed = true)
                }
            }
            if (updatedMask) pushCombinedKeys()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_UNKNOWN) return super.onKeyUp(keyCode, event)
        val player = resolvePlayerForDevice(event?.device)
        val matches = PhysicalAction.entries.filter { action ->
            val mapped = NeogeoPrefs.getKeyCodeForAction(action, player)
            keyMatchesMapping(keyCode, mapped) || keyCodeMatchesTriggerAxis(keyCode, mapped)
        }
        if (matches.isNotEmpty()) {
            var updatedMask = false
            val targetMask = if (player == 2) physicalKeyMaskP2 else physicalKeyMask
            val targetTurbo = if (player == 2) physicalTurboMaskP2 else physicalTurboMask
            matches.forEach { matched ->
                if (matched.isTurbo && matched.coreKeyMask != 0) {
                    targetTurbo.updateAndGet { it and matched.coreKeyMask.inv() }
                    updatedMask = true
                } else if (matched.coreKeyMask != 0) {
                    targetMask.updateAndGet { it and matched.coreKeyMask.inv() }
                    updatedMask = true
                } else {
                    handleHotkey(matched, pressed = false)
                }
            }
            if (updatedMask) pushCombinedKeys()
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (com.stormneogeo.emulator.ui.theme.isSoftwareKeyboardVisible(window?.decorView)) {
            return super.dispatchKeyEvent(event)
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if (com.stormneogeo.emulator.ui.theme.isSoftwareKeyboardVisible(window?.decorView)) {
            return super.dispatchGenericMotionEvent(ev)
        }
        if (!showPauseMenuState.value &&
            !showSkinPickerState.value &&
            !showOverlayPickerState.value &&
            !showRamFinderState.value &&
            !showMultiplayerState.value &&
            !showRaAccountState.value &&
            handleGamepadMotionEvent(ev)
        ) {
            return true
        }
        return super.dispatchGenericMotionEvent(ev)
    }

    override fun onGenericMotionEvent(event: MotionEvent?): Boolean {
        if (event != null && handleGamepadMotionEvent(event)) {
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    private fun readAxisWithFallback(ev: MotionEvent, axis: Int): Float {
        val primary = ev.getAxisValue(axis)
        return when (axis) {
            MotionEvent.AXIS_LTRIGGER -> maxOf(primary, ev.getAxisValue(MotionEvent.AXIS_BRAKE))
            MotionEvent.AXIS_BRAKE -> maxOf(primary, ev.getAxisValue(MotionEvent.AXIS_LTRIGGER))
            MotionEvent.AXIS_RTRIGGER -> maxOf(primary, ev.getAxisValue(MotionEvent.AXIS_GAS))
            MotionEvent.AXIS_GAS -> maxOf(primary, ev.getAxisValue(MotionEvent.AXIS_RTRIGGER))
            MotionEvent.AXIS_Z -> if (kotlin.math.abs(primary) >= 0.08f) primary else ev.getAxisValue(MotionEvent.AXIS_RX)
            MotionEvent.AXIS_RX -> if (kotlin.math.abs(primary) >= 0.08f) primary else ev.getAxisValue(MotionEvent.AXIS_Z)
            MotionEvent.AXIS_RZ -> if (kotlin.math.abs(primary) >= 0.08f) primary else ev.getAxisValue(MotionEvent.AXIS_RY)
            MotionEvent.AXIS_RY -> if (kotlin.math.abs(primary) >= 0.08f) primary else ev.getAxisValue(MotionEvent.AXIS_RZ)
            else -> primary
        }
    }

    private fun handleGamepadMotionEvent(event: MotionEvent): Boolean {
        if ((event.source and InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK &&
            (event.source and InputDevice.SOURCE_GAMEPAD) != InputDevice.SOURCE_GAMEPAD
        ) {
            return false
        }
        val player = resolvePlayerForDevice(event.device)
        val devBaselines = axisBaselineByDevice.getOrPut(event.deviceId) { HashMap() }
        val activeActions = if (player == 2) activeAxisActionsP2 else activeAxisActionsP1

        var customKeyBits = 0
        var customTurboBits = 0
        val boundAxes = HashSet<Int>()

        PhysicalAction.entries.forEach { action ->
            val mapped = NeogeoPrefs.getKeyCodeForAction(action, player)
            if (mapped == 0) return@forEach

            val pressed: Boolean = if (GamepadAxisBinding.isAxis(mapped)) {
                val axis = GamepadAxisBinding.axisCode(mapped)
                val positive = GamepadAxisBinding.isPositive(mapped)
                boundAxes.add(axis)
                val rawVal = readAxisWithFallback(event, axis)
                val isTrig = axis in intArrayOf(MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_RTRIGGER, MotionEvent.AXIS_BRAKE, MotionEvent.AXIS_GAS)
                val baseline = devBaselines.getOrPut(axis) {
                    if (isTrig && rawVal < 0.25f) 0f else if (kotlin.math.abs(rawVal) < 0.35f) rawVal else 0f
                }
                val v = rawVal - baseline
                val wasActive = action in activeActions
                val threshold = if (wasActive) 0.28f else 0.50f
                if (isTrig) rawVal >= threshold && v >= (threshold - 0.15f)
                else if (positive) v > threshold else v < -threshold
            } else {
                triggerAxisMatchesKeyCode(mapped, event)
            }

            if (action.isTurbo && action.coreKeyMask != 0) {
                if (pressed) customTurboBits = customTurboBits or action.coreKeyMask
            } else if (action.coreKeyMask != 0) {
                if (pressed) customKeyBits = customKeyBits or action.coreKeyMask
            } else {
                val wasPressed = action in activeActions
                if (pressed && !wasPressed) {
                    activeActions.add(action)
                    handleHotkey(action, pressed = true)
                } else if (!pressed && wasPressed) {
                    activeActions.remove(action)
                    handleHotkey(action, pressed = false)
                }
            }
        }

        if (player == 2) {
            axisKeyMaskP2.set(customKeyBits)
            axisTurboMaskP2.set(customTurboBits)
        } else {
            axisKeyMask.set(customKeyBits)
            axisTurboMask.set(customTurboBits)
        }

        val hatX = if (MotionEvent.AXIS_HAT_X in boundAxes) 0f else event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = if (MotionEvent.AXIS_HAT_Y in boundAxes) 0f else event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        val stickX = if (MotionEvent.AXIS_X in boundAxes) 0f else event.getAxisValue(MotionEvent.AXIS_X)
        val stickY = if (MotionEvent.AXIS_Y in boundAxes) 0f else event.getAxisValue(MotionEvent.AXIS_Y)
        val ax = if (kotlin.math.abs(hatX) > 0.30f) hatX else stickX
        val ay = if (kotlin.math.abs(hatY) > 0.30f) hatY else stickY

        val dzPress = (NeogeoPrefs.coreConfigState.value.gamepadDeadzonePercent.coerceIn(10, 60) / 100f).coerceAtLeast(0.15f)
        val dzRelease = (dzPress * 0.56f).coerceAtLeast(0.08f)
        var dpadBits = activeDpadAxisByDevice[event.deviceId] ?: 0
        dpadBits = if (ax < -dzPress) dpadBits or NativeCore.KEY_LEFT else if (ax > -dzRelease) dpadBits and NativeCore.KEY_LEFT.inv() else dpadBits
        dpadBits = if (ax > dzPress) dpadBits or NativeCore.KEY_RIGHT else if (ax < dzRelease) dpadBits and NativeCore.KEY_RIGHT.inv() else dpadBits
        dpadBits = if (ay < -dzPress) dpadBits or NativeCore.KEY_UP else if (ay > -dzRelease) dpadBits and NativeCore.KEY_UP.inv() else dpadBits
        dpadBits = if (ay > dzPress) dpadBits or NativeCore.KEY_DOWN else if (ay < dzRelease) dpadBits and NativeCore.KEY_DOWN.inv() else dpadBits
        activeDpadAxisByDevice[event.deviceId] = dpadBits

        var maskBits = dpadBits
        val lTrig = if (MotionEvent.AXIS_LTRIGGER in boundAxes || MotionEvent.AXIS_BRAKE in boundAxes) 0f else maxOf(
            event.getAxisValue(MotionEvent.AXIS_LTRIGGER),
            event.getAxisValue(MotionEvent.AXIS_BRAKE),
        )
        val rTrig = if (MotionEvent.AXIS_RTRIGGER in boundAxes || MotionEvent.AXIS_GAS in boundAxes) 0f else maxOf(
            event.getAxisValue(MotionEvent.AXIS_RTRIGGER),
            event.getAxisValue(MotionEvent.AXIS_GAS),
        )
        if (lTrig > 0.38f) maskBits = maskBits or NativeCore.KEY_L
        if (rTrig > 0.38f) maskBits = maskBits or NativeCore.KEY_R

        val axisControlled = NativeCore.KEY_LEFT or NativeCore.KEY_RIGHT or
            NativeCore.KEY_UP or NativeCore.KEY_DOWN or
            NativeCore.KEY_L or NativeCore.KEY_R
        val targetMask = if (player == 2) physicalKeyMaskP2 else physicalKeyMask
        targetMask.updateAndGet { (it and axisControlled.inv()) or maskBits }
        pushCombinedKeys()
        return true
    }

    private fun handleHotkey(action: PhysicalAction, pressed: Boolean) {
        val cfg = NeogeoPrefs.coreConfigState.value
        when (action) {
            PhysicalAction.FAST_FORWARD -> {
                if (cfg.fastForwardMode == com.stormneogeo.emulator.model.FastForwardMode.HOLD.prefValue) {
                    applyFastForwardState(pressed)
                } else if (pressed) {
                    val next = !fastForward.get()
                    val mult = applyFastForwardState(next)
                    showToast(if (next) getString(R.string.toast_ff_on_fmt, mult.toInt()) else getString(R.string.toast_ff_off))
                }
            }
            PhysicalAction.HOLD_FAST_FORWARD -> applyFastForwardState(pressed)
            PhysicalAction.OPEN_MENU, PhysicalAction.PAUSE_TOGGLE -> if (pressed) togglePauseMenu()
            PhysicalAction.TOGGLE_SOFT_INPUT -> if (pressed) {
                NeogeoPrefs.updateCoreConfig { it.copy(showTouchControls = !it.showTouchControls) }
            }
            PhysicalAction.SCREEN_VIEW_LOCK -> if (pressed) {
                NeogeoPrefs.updateCoreConfig { it.copy(screenViewLocked = !it.screenViewLocked) }
                showToast(getString(if (NeogeoPrefs.coreConfigState.value.screenViewLocked) R.string.screen_view_locked_toast else R.string.screen_view_unlocked_toast))
            }
            PhysicalAction.TAKE_SCREENSHOT -> if (pressed) captureScreenshot()
            PhysicalAction.RESET_ROM -> if (pressed) {
                val h = nativeHandle
                if (h != 0L) NativeCore.nativeReset(h)
            }
            PhysicalAction.REWIND -> {
                if (applyRewindState(pressed) && pressed) {
                    performRewindStep()
                }
            }
            PhysicalAction.SLOW_MOTION -> if (pressed) {
                val next = !slowMotionActive.get()
                slowMotionActive.set(next)
                if (next && fastForward.get()) applyFastForwardState(false)
                coreLock.withLock {
                    if (nativeHandle != 0L) NativeCore.nativeSetFastForward(nativeHandle, if (next) 0.5f else 1.0f)
                }
                showToast(getString(if (next) R.string.toast_slow_motion_on else R.string.toast_slow_motion_off))
            }
            PhysicalAction.FRAME_ADVANCE -> if (pressed) {
                if (!isPaused.get()) setPaused(true)
                coreLock.withLock {
                    if (nativeHandle != 0L) {
                        NativeCore.nativeRunFrame(nativeHandle)
                        requestVideoRender()
                    }
                }
                showToast(getString(R.string.toast_frame_advance))
            }
            PhysicalAction.QUICK_SAVE -> if (pressed) saveStateSlot(NeogeoPrefs.getActiveQuickSlot())
            PhysicalAction.QUICK_LOAD -> if (pressed) loadStateSlot(NeogeoPrefs.getActiveQuickSlot())
            PhysicalAction.SAVE_SLOT_PREV -> if (pressed) {
                val cur = NeogeoPrefs.getActiveQuickSlot()
                val next = if (cur <= 1) 10 else cur - 1
                NeogeoPrefs.setActiveQuickSlot(next)
                showToast(getString(R.string.pause_quick_slot_fmt, next))
            }
            PhysicalAction.SAVE_SLOT_NEXT -> if (pressed) {
                val cur = NeogeoPrefs.getActiveQuickSlot()
                val next = if (cur >= 10) 1 else cur + 1
                NeogeoPrefs.setActiveQuickSlot(next)
                showToast(getString(R.string.pause_quick_slot_fmt, next))
            }
            PhysicalAction.LOCK_ROTATION -> if (pressed) {
                val cur = NeogeoPrefs.getAppOrientation()
                val next = if (cur == com.stormneogeo.emulator.model.AppOrientation.AUTO) {
                    val isLand = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                    if (isLand) com.stormneogeo.emulator.model.AppOrientation.LANDSCAPE else com.stormneogeo.emulator.model.AppOrientation.PORTRAIT
                } else {
                    com.stormneogeo.emulator.model.AppOrientation.AUTO
                }
                AppOrientationManager.applyAll(next)
                showToast(getString(if (next == com.stormneogeo.emulator.model.AppOrientation.AUTO) R.string.toast_rotation_unlocked else R.string.toast_rotation_locked))
            }
            PhysicalAction.CYCLE_LAYOUT -> if (pressed) {
                val presets = com.stormneogeo.emulator.model.OverlayLayoutPreset.entries.filter { it != com.stormneogeo.emulator.model.OverlayLayoutPreset.CUSTOM }
                val ov = NeogeoPrefs.getOverlayProfile(activeSystem)
                val curIdx = presets.indexOfFirst { it.key.equals(ov.layoutPreset, ignoreCase = true) }.coerceAtLeast(0)
                val nextPreset = presets[(curIdx + 1) % presets.size]
                NeogeoPrefs.updateOverlayProfile(activeSystem) { it.copy(layoutPreset = nextPreset.key) }
                showToast(getString(R.string.toast_layout_fmt, nextPreset.key.replace('_', ' ')))
            }
            PhysicalAction.SOLAR_UP -> if (pressed) {
                NeogeoPrefs.updateCoreConfig { it.copy(solarLux = (it.solarLux + 1).coerceAtMost(10)) }
                applyCoreConfig()
                showToast(getString(R.string.toast_solar_fmt, NeogeoPrefs.coreConfigState.value.solarLux))
            }
            PhysicalAction.SOLAR_DOWN -> if (pressed) {
                NeogeoPrefs.updateCoreConfig { it.copy(solarLux = (it.solarLux - 1).coerceAtLeast(0)) }
                applyCoreConfig()
                showToast(getString(R.string.toast_solar_fmt, NeogeoPrefs.coreConfigState.value.solarLux))
            }
            else -> {}
        }
    }

    private fun activateRaRuntimeLocked(h: Long, session: RaGameSession, hardcore: Boolean) {
        NativeCore.raClearAll(h)
        for (ach in session.achievements) {
            val alreadyUnlocked = if (hardcore) ach.unlockedHardcore else ach.unlocked
            if (ach.flags == 3 && ach.memAddr.isNotBlank() && !alreadyUnlocked) {
                NativeCore.raActivateAchievement(h, ach.id, ach.memAddr)
            }
        }
        for (lb in session.leaderboards) {
            if (!lb.hidden && lb.mem.isNotBlank()) {
                NativeCore.raActivateLeaderboard(h, lb.id, lb.mem, lb.format)
            }
        }
        if (session.richPresencePatch.isNotBlank() && (hardcore || NeogeoPrefs.isRaRichPresence())) {
            NativeCore.raActivateRichPresence(h, session.richPresencePatch)
        }
    }

    private fun showRaStartupBanner(session: RaGameSession, hardcore: Boolean) {
        raBannerJob?.cancel()
        raBannerJob = activityScope.launch(Dispatchers.Main) {
            raStartupBannerState.value = session to hardcore
            delay(4000L)
            raStartupBannerState.value = null
        }
    }

    private fun showRaUnlockToast(ach: RaAchievementBadge, hardcore: Boolean) {
        if (!NeogeoPrefs.isRaNotifications()) return
        raUnlockToastJob?.cancel()
        raUnlockToastJob = activityScope.launch(Dispatchers.Main) {
            raUnlockToastState.value = RaUnlockToastData(ach, hardcore)
            delay(5000L)
            raUnlockToastState.value = null
        }
    }

    private fun showRaMeasuredPill(text: String) {
        if (!NeogeoPrefs.isRaProgressIndicators()) return
        raMeasuredPillJob?.cancel()
        raMeasuredPillJob = activityScope.launch(Dispatchers.Main) {
            raMeasuredPillState.value = text
            delay(2800L)
            raMeasuredPillState.value = null
        }
    }

    private fun startRaLoops() {
        raPollJob?.cancel()
        raPingJob?.cancel()

        raPollJob = activityScope.launch(Dispatchers.Default) {
            while (isActive && isRunning.get()) {
                delay(100L)
                if (isPaused.get() || nativeHandle == 0L) continue
                val events = mutableListOf<String>()
                var rpText = ""
                coreLock.withLock {
                    if (nativeHandle != 0L) {
                        while (true) {
                            val ev = NativeCore.raPollEvent(nativeHandle) ?: break
                            events.add(ev)
                        }
                        rpText = NativeCore.raGetRichPresence(nativeHandle)
                    }
                }
                if (rpText.isNotBlank() || events.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        if (rpText.isNotBlank()) {
                            raRichPresenceState.value = rpText
                        }
                        for (ev in events) {
                            handleRaEvent(ev)
                        }
                    }
                }
            }
        }

        raPingJob = activityScope.launch(Dispatchers.IO) {
            delay(5_000L)
            while (isActive && isRunning.get()) {
                val sess = raSessionState.value
                val hash = activeRaHash
                if (sess != null && hash.isNotBlank() && nativeHandle != 0L) {
                    val rp = coreLock.withLock {
                        if (nativeHandle != 0L) NativeCore.raGetRichPresence(nativeHandle) else ""
                    }
                    if (rp.isNotBlank()) {
                        runOnUiThread { raRichPresenceState.value = rp }
                    }
                    runCatching { RetroAchievementsClient.sendPing(sess.gameId, hash, rp, raHardcoreActive.get()) }
                }
                delay(120_000L)
            }
        }
    }

    private fun handleRaEvent(rawEvent: String) {
        val parts = rawEvent.split('|', limit = 5)
        val type = parts.getOrNull(0)?.toIntOrNull() ?: return
        val id = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val value = parts.getOrNull(2)?.toLongOrNull() ?: 0L
        val target = parts.getOrNull(3)?.toLongOrNull() ?: 0L
        val formatted = parts.getOrNull(4) ?: ""
        val sess = raSessionState.value ?: return
        val isHc = raHardcoreActive.get()

        when (type) {
            NativeCore.RA_EVT_ACH_TRIGGERED -> {
                val ach = sess.achievements.firstOrNull { it.id == id } ?: return
                val updatedList = sess.achievements.map {
                    if (it.id == id) {
                        it.copy(
                            unlocked = true,
                            unlockedCasual = true,
                            unlockedHardcore = it.unlockedHardcore || isHc,
                        )
                    } else it
                }
                raSessionState.value = sess.copy(achievements = updatedList)
                raPrimedMapState.value = raPrimedMapState.value - id
                raMeasuredMapState.value = raMeasuredMapState.value - id
                coreLock.withLock {
                    if (nativeHandle != 0L) NativeCore.raDeactivateAchievement(nativeHandle, id)
                }
                showRaUnlockToast(ach, isHc)
                val hash = activeRaHash.ifBlank { sess.gameHash }
                activityScope.launch(Dispatchers.IO) {
                    RetroAchievementsClient.awardAchievement(id, isHc, hash)
                }
            }
            NativeCore.RA_EVT_ACH_PRIMED -> {
                val ach = sess.achievements.firstOrNull { it.id == id } ?: return
                raPrimedMapState.value = raPrimedMapState.value + (id to ach)
            }
            NativeCore.RA_EVT_ACH_UNPRIMED, NativeCore.RA_EVT_ACH_RESET -> {
                raPrimedMapState.value = raPrimedMapState.value - id
            }
            NativeCore.RA_EVT_ACH_MEASURED -> {
                val ach = sess.achievements.firstOrNull { it.id == id }
                raMeasuredMapState.value = raMeasuredMapState.value + (id to RaMeasuredProgress(value, target, formatted))
                val label = formatted.ifBlank { "$value/$target" }
                showRaMeasuredPill(if (ach != null) "${ach.title}: $label" else label)
            }
            NativeCore.RA_EVT_LBOARD_STARTED, NativeCore.RA_EVT_LBOARD_UPDATED -> {
                if (RetroAchievementsClient.isLeaderboardPopupsEnabled()) {
                    val lb = sess.leaderboards.firstOrNull { it.id == id }
                    val scoreLabel = formatted.ifBlank { value.toString() }
                    raActiveLeaderboardState.value = RaActiveLeaderboardData(
                        id = id,
                        title = lb?.title ?: getString(R.string.ra_leaderboard_fallback_fmt, id),
                        scoreText = scoreLabel,
                    )
                }
            }
            NativeCore.RA_EVT_LBOARD_CANCELED -> {
                if (raActiveLeaderboardState.value?.id == id) {
                    raActiveLeaderboardState.value = null
                }
            }
            NativeCore.RA_EVT_LBOARD_TRIGGERED -> {
                if (raActiveLeaderboardState.value?.id == id) {
                    raActiveLeaderboardState.value = null
                }
                val lb = sess.leaderboards.firstOrNull { it.id == id }
                val scoreLabel = formatted.ifBlank { value.toString() }
                if (isHc) {
                    val hash = activeRaHash.ifBlank { sess.gameHash }
                    activityScope.launch(Dispatchers.IO) {
                        RetroAchievementsClient.submitLeaderboard(id, value.toInt(), hash, true)
                    }
                    if (RetroAchievementsClient.isLeaderboardPopupsEnabled()) {
                        showToast(getString(R.string.ra_lb_submitted_fmt, lb?.title ?: getString(R.string.ra_leaderboard_fallback_fmt, id), scoreLabel))
                    }
                }
            }
        }
    }

    private fun requestRaModeSwitch(targetHardcore: Boolean) {
        if (targetHardcore == raHardcoreActive.get()) {
            NeogeoPrefs.setRaHardcore(targetHardcore)
            return
        }
        if (!targetHardcore) {
            // Hardcore -> Casual allowed immediately without console reset
            performSwitchToCasual(persistPref = true)
        } else {
            // Casual -> Hardcore MUST confirm full console reset
            showSwitchToHardcoreDialogState.value = true
        }
    }

    private fun performSwitchToCasual(persistPref: Boolean = true) {
        if (persistPref) {
            NeogeoPrefs.setRaHardcore(false)
        }
        raHardcoreActive.set(false)
        raHardcoreActiveState.value = false
        coreLock.withLock {
            if (nativeHandle != 0L) {
                NativeCore.setHardcoreMode(nativeHandle, false)
                romEntry?.let { rom ->
                    applyCoreConfigLocked(nativeHandle, rom)
                    val cheats = NeogeoPrefs.getCheatsForRom(RomRepository.getRomStorageKey(rom))
                    applyCheatsLocked(nativeHandle, cheats)
                }
                raSessionState.value?.let { activateRaRuntimeLocked(nativeHandle, it, false) }
            }
        }
        showToast(getString(R.string.ra_switched_casual_toast))
        val sess = raSessionState.value
        if (RetroAchievementsClient.isLoggedIn()) {
            if (sess != null) {
                showRaStartupBanner(sess, false)
                val hash = activeRaHash.ifBlank { sess.gameHash }
                if (hash.isNotBlank()) {
                    activityScope.launch(Dispatchers.IO) {
                        RetroAchievementsClient.startSession(sess.gameId, hash, false)
                    }
                }
            } else {
                refreshRaSessionAsync()
            }
        } else {
            refreshRaSessionAsync()
        }
    }

    private fun executeSwitchToHardcore() {
        NeogeoPrefs.setRaHardcore(true)
        NeogeoPrefs.setRaRichPresence(true)
        raHardcoreActive.set(true)
        raHardcoreActiveState.value = true
        raPrimedMapState.value = emptyMap()
        raMeasuredMapState.value = emptyMap()
        raActiveLeaderboardState.value = null

        coreLock.withLock {
            if (nativeHandle != 0L) {
                NativeCore.nativeCheatsClear(nativeHandle)
                val currentLinkMode = parseLinkStatus(NativeCore.nativeLinkGetStatus(nativeHandle)).mode
                if (currentLinkMode != NativeCore.LINK_NONE && currentLinkMode != NativeCore.LINK_SNAPSHOT) {
                    NativeCore.nativeLinkStop(nativeHandle)
                }
                if (fastForward.get()) {
                    val clamped = NeogeoPrefs.coreConfigState.value.fastForwardMultiplier.coerceAtLeast(1.0f)
                    NativeCore.nativeSetFastForward(nativeHandle, clamped)
                }
                romEntry?.let { applyCoreConfigLocked(nativeHandle, it) }
                NativeCore.setHardcoreMode(nativeHandle, true)
                NativeCore.nativeReset(nativeHandle)
                NativeCore.raReset(nativeHandle)
                raSessionState.value?.let { activateRaRuntimeLocked(nativeHandle, it, true) }
            }
        }

        refreshLinkStatus()
        requestVideoRender()
        showToast(getString(R.string.ra_switched_hardcore_toast))
        val sess = raSessionState.value
        if (sess != null) {
            showRaStartupBanner(sess, true)
            val hash = activeRaHash.ifBlank { sess.gameHash }
            if (hash.isNotBlank()) {
                activityScope.launch(Dispatchers.IO) {
                    RetroAchievementsClient.startSession(sess.gameId, hash, true)
                }
            }
            startRaLoops()
        } else if (RetroAchievementsClient.isLoggedIn()) {
            refreshRaSessionAsync()
        }
    }
}

@Composable
private fun EmulatorFpsBadge(
    fpsState: androidx.compose.runtime.IntState,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xAA05070E))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = "${fpsState.intValue} FPS",
            color = Color(0xFF00E5FF),
            fontFamily = WatermelonMono,
            fontSize = 11.sp,
        )
    }
}
