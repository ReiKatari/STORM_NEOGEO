// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using System.Buffers.Binary;
using System.Diagnostics;
using System.IO.Compression;
using System.Net.Sockets;
using StormNeogeo.Core.Audio;
using StormNeogeo.Core.Configuration;
using StormNeogeo.Core.Input;
using StormNeogeo.Core.Library;
using StormNeogeo.Core.Localization;
using StormNeogeo.Core.Native;
using StormNeogeo.Core.Paths;
using StormNeogeo.Core.Subsystems;

namespace StormNeogeo.Core.Engine;

public readonly record struct NeogeoLinkStatusInfo(
    StormLinkMode Mode,
    bool Connected,
    int PlayerId,
    int PlayerCount,
    int PingMs,
    int Port,
    string RoomName,
    string PeerInfo,
    string StatusText
);

public readonly record struct NeogeoLanRoomInfo(
    string HostIp,
    int Port,
    StormLinkMode Mode,
    StormPlatform Platform,
    int PlayerCount,
    int MaxPlayers,
    string RoomName,
    string GameTitle
);

public readonly record struct NeogeoFrameMetrics(
    int Width,
    int Height,
    float TargetFps,
    double MeasuredFps,
    double FrameTimeMs,
    float RumbleIntensity,
    int RewindAvailableFrames,
    string ActiveCore
);

/// <summary>
/// Thread-safe emulation session driving storm_neogeo_core.dll at 59.7275 Hz with Stopwatch frame pacing,
/// WinMM 48kHz audio output, XInput gamepad + rumble forwarding, 10 savestate slots, auto-SRAM flush,
/// IPS/UPS/BPS soft patching, rewind, run-ahead, fast-forward 1x..8x, and sensors.
/// </summary>
public sealed unsafe class NeogeoEmulatorSession : IDisposable
{
    public const double NominalGbaFps = 59.7275;
    public const int SavestateSlotCount = 10;

    private readonly object _coreLock = new();
    private readonly object _frameLock = new();
    private readonly WinMmAudioOutput _audioOut = new();
    private readonly XInputGamepadService _gamepad = new();
    private readonly short[] _audioScratch = new short[4096 * 2];

    private nint _ctx;
    private Thread? _runnerThread;
    private volatile bool _stopRequested;
    private volatile bool _isPaused;
    private volatile bool _isRunning;

    private uint _keyboardMask;
    private uint _p2KeyboardMask;
    private uint _overlayMask;
    private uint _keyboardTurboMask;
    private uint _overlayTurboMask;
    private volatile int _activeVirtualPort = 1;
    private volatile int _p1GamepadIdx = 0;
    private volatile int _p2GamepadIdx = 1;
    private volatile float _rewindSpeedMult = 1.0f;
    private volatile bool _holdRewind;
    private volatile bool _slowMotionActive;
    private int _turboRateHz = 15;
    private bool _xInputXyAsTurbo = true;
    private string _rsLeftAction = "Rewind";
    private string _rsRightAction = "FastForward";
    private string _rsUpAction = "None";
    private string _rsDownAction = "None";
    private bool _rsFastForwardActive;
    private bool _rsQuickSaveLatch;
    private bool _rsQuickLoadLatch;
    private float _fastForwardMult = 1.0f;
    private bool _fastForwardActive;
    private volatile bool _muteAudioOnFastForward;

    private byte[] _frameBgra = new byte[240 * 160 * 4];
    private byte[] _prevFrameBgra = new byte[240 * 160 * 4];
    private int _frameWidth = 240;
    private int _frameHeight = 160;
    private float _targetFps = (float)NominalGbaFps;
    private long _frameCounter;
    private long _frameSeq;
    private long _lastFrameTicks;
    private long _framePeriodTicks = (long)Math.Round(Stopwatch.Frequency / NominalGbaFps);
    private double _measuredFps = NominalGbaFps;
    private double _lastFrameMs = 16.74;
    private float _lastRumble;
    private string _activeCoreName = "STORM CORE";
    private volatile StormLinkMode _activeLinkMode = StormLinkMode.None;
    private string _activeRomKey = string.Empty;
    private string _activeSramPath = string.Empty;
    private bool _sramLoaded;

    private bool _hardcoreMode;
    private RetroAchievementsService? _raService;
    private RaGameSessionInfo? _activeRaSession;
    private string _activeGameHash = string.Empty;
    private string _currentRichPresence = string.Empty;
    private Timer? _raPingTimer;
    private readonly Dictionary<uint, (int Value, int Target, string Formatted)> _measuredProgress = new();
    private readonly HashSet<uint> _primedAchievements = [];
    private readonly object _raStateLock = new();

    public bool IsRunning => _isRunning;
    public bool IsPaused => _isPaused;
    public bool IsFastForward => _fastForwardActive;
    public bool IsHardcoreMode => _hardcoreMode;
    public float FastForwardMultiplier => _fastForwardMult;
    public nint NativeContext => _ctx;
    public StormPlatform ActivePlatform { get; private set; } = StormPlatform.None;
    public StormHwFlags ActiveHardwareFlags { get; private set; } = StormHwFlags.None;
    public string ActiveRomKey => _activeRomKey;
    public string LoadedRaHash { get; private set; } = string.Empty;
    public string CurrentRichPresence => _currentRichPresence;
    public XInputGamepadService Gamepad => _gamepad;

    public event Action<NeogeoFrameMetrics>? FrameCompleted;
    public event Action<string>? StatusMessage;
    public event Action<RaAchievementInfo, bool>? RaAchievementUnlocked;
    public event Action<uint, string, bool>? RaChallengePrimedChanged;
    public event Action<uint, string, int, int, string>? RaMeasuredProgressUpdated;
    public event Action<uint, string, int, string, StormRaEventType>? RaLeaderboardUpdated;
    public event Action<string>? RaRichPresenceUpdated;
    public event Action<RaGameSessionInfo, bool>? RaSessionActivated;

    public IReadOnlyDictionary<uint, (int Value, int Target, string Formatted)> GetMeasuredProgressSnapshot()
    {
        lock (_raStateLock) return new Dictionary<uint, (int, int, string)>(_measuredProgress);
    }

    public IReadOnlySet<uint> GetPrimedAchievementsSnapshot()
    {
        lock (_raStateLock) return new HashSet<uint>(_primedAchievements);
    }

    public NeogeoEmulatorSession()
    {
        if (NativeCoreBindings.IsAvailable)
        {
            _ctx = NativeCoreBindings.storm_neogeo_create();
        }
    }

    public static IReadOnlyList<string> GetDmgPaletteNames()
    {
        var list = new List<string>();
        if (!NativeCoreBindings.IsAvailable)
        {
            list.Add("DMG Olive (Classic)");
            return list;
        }
        int count = NativeCoreBindings.storm_neogeo_get_dmg_palette_count();
        for (int i = 0; i < count; i++)
        {
            string name = NativeCoreBindings.GetDmgPaletteNameString(i);
            list.Add(string.IsNullOrWhiteSpace(name) ? $"Palette {i + 1}" : name);
        }
        return list;
    }

    public void ApplySettings(NeogeoAppSettings settings, bool hardcoreActive = false)
    {
        if (_ctx == nint.Zero || !NativeCoreBindings.IsAvailable) return;

        StormNeogeoConfig cfg = default;
        NativeCoreBindings.storm_neogeo_get_default_config(&cfg);

        cfg.preferred_core_gb = (int)settings.PreferredCoreGb;
        cfg.preferred_core_gbc = (int)settings.PreferredCoreGbc;
        cfg.preferred_core_gba = (int)settings.PreferredCoreGba;
        cfg.gb_model = (int)settings.GbModel;
        cfg.sgb_borders = settings.SgbBorders ? 1 : 0;
        cfg.color_correction_mode = (int)settings.ColorCorrectionMode;
        cfg.dmg_palette_index = settings.DmgPaletteIndex;
        for (int i = 0; i < 4; i++)
        {
            cfg.custom_dmg_palette[i] = settings.CustomDmgPalette[i];
        }
        cfg.lcd_ghosting = Math.Clamp(settings.LcdGhosting, 0, 100);
        cfg.video_filter = (int)settings.VideoFilter;
        cfg.audio_highpass_mode = (int)settings.AudioHighpassMode;
        cfg.audio_interp_mode = (int)settings.AudioInterpMode;
        for (int i = 0; i < 6; i++)
        {
            cfg.channel_volumes[i] = Math.Clamp(settings.ChannelVolumes[i], 0f, 1.5f);
        }
        cfg.master_volume = Math.Clamp(settings.MasterVolume, 0f, 2.0f);
        bool effHardcore = hardcoreActive || _hardcoreMode;
        cfg.run_ahead_frames = Math.Clamp(settings.RunAheadFrames, 0, 2);
        cfg.rewind_enabled = (settings.RewindEnabled && !effHardcore) ? 1 : 0;
        cfg.rewind_buffer_mb = Math.Clamp(settings.RewindBufferMb, 4, 128);
        cfg.rewind_interval = Math.Clamp(settings.RewindInterval, 1, 10);
        cfg.skip_bios_intro = settings.SkipBiosIntro ? 1 : 0;
        cfg.dynamic_rate_control = settings.DynamicRateControl ? 1 : 0;
        cfg.drc_max_skew = Math.Clamp(settings.DrcMaxSkew, 0.001f, 0.05f);
        cfg.pokemini_palette_index = Math.Clamp(settings.PokeminiPaletteIndex, 0, 13);

        NeogeoSettingsStore.SeedBundledBiosIfEmpty(settings);
        string effectiveGbBios = ResolveEffectiveBiosPath(settings.BiosGbPath, "gb_bios.bin");
        string effectiveGbcBios = ResolveEffectiveBiosPath(settings.BiosGbcPath, "gbc_bios.bin");
        string effectiveGbaBios = ResolveEffectiveBiosPath(settings.BiosGbaPath, "gba_bios.bin");
        string effectiveSgbBios = ResolveEffectiveBiosPath(settings.BiosSgbPath, "sgb_bios.bin", "sgb2_bios.bin", "sgb1.boot.rom", "sgb2.boot.rom");
        string effectiveMinBios = ResolveEffectiveBiosPath(settings.BiosMinPath, "bios.min");

        if (!string.IsNullOrEmpty(effectiveGbBios)) cfg.SetBiosGbPath(effectiveGbBios);
        if (!string.IsNullOrEmpty(effectiveGbcBios)) cfg.SetBiosGbcPath(effectiveGbcBios);
        if (!string.IsNullOrEmpty(effectiveGbaBios)) cfg.SetBiosGbaPath(effectiveGbaBios);
        if (!string.IsNullOrEmpty(effectiveSgbBios)) cfg.SetBiosSgbPath(effectiveSgbBios);
        if (!string.IsNullOrEmpty(effectiveMinBios)) cfg.SetBiosMinPath(effectiveMinBios);

        int effectiveOverclock = effHardcore ? 100 : Math.Clamp(settings.CpuOverclockPct, 50, 400);

        lock (_coreLock)
        {
            NativeCoreBindings.storm_neogeo_set_config(_ctx, &cfg);
            NativeCoreBindings.storm_neogeo_set_pokemini_config(_ctx, effectiveMinBios, cfg.pokemini_palette_index);
            NativeCoreBindings.storm_neogeo_set_optimization_profile(_ctx, (int)settings.OptimizationProfile);
            NativeCoreBindings.storm_neogeo_set_compiler_config(
                _ctx,
                settings.EnableStormCompiler ? 1 : 0,
                settings.EnableStormCompiler ? Math.Clamp(settings.StormCompilerMode, 0, 4) : 0);
            NativeCoreBindings.storm_neogeo_set_upscale(_ctx, Math.Clamp(settings.ResolutionScale, 1, 4), (int)settings.UpscaleMode);
            NativeCoreBindings.storm_neogeo_set_performance(_ctx, effectiveOverclock, Math.Clamp(settings.FrameSkip, 0, 4));
            NativeCoreBindings.storm_neogeo_set_solar_lux(_ctx, settings.SolarLuxLevel);
            NativeCoreBindings.storm_neogeo_set_rtc(_ctx, settings.UseHostRtc ? 1 : 0, 0);
            RefreshVideoInfoLocked();
        }

        _muteAudioOnFastForward = settings.MuteAudioOnFastForward;
        _audioOut.IsMuted = settings.AudioMuted;
        _audioOut.Volume = 1.0f;
        _audioOut.StereoPanoramaLevel = Math.Clamp(settings.AudioStereoPanorama, 0, 12);
        _turboRateHz = Math.Clamp(settings.TurboRateHz, 5, 30);
        _xInputXyAsTurbo = settings.XInputXYAsTurbo;
        _rsLeftAction = string.IsNullOrWhiteSpace(settings.RightStickLeftAction) ? "Rewind" : settings.RightStickLeftAction;
        _rsRightAction = string.IsNullOrWhiteSpace(settings.RightStickRightAction) ? "FastForward" : settings.RightStickRightAction;
        _rsUpAction = string.IsNullOrWhiteSpace(settings.RightStickUpAction) ? "None" : settings.RightStickUpAction;
        _rsDownAction = string.IsNullOrWhiteSpace(settings.RightStickDownAction) ? "None" : settings.RightStickDownAction;
        _fastForwardMult = effHardcore
            ? Math.Clamp(settings.FastForwardMultiplier, 1f, 8f)
            : Math.Clamp(settings.FastForwardMultiplier, 1f, 8f);
        _rewindSpeedMult = Math.Clamp(settings.RewindSpeedMultiplier <= 0f ? 1.0f : settings.RewindSpeedMultiplier, 0.5f, 4.0f);
        _activeVirtualPort = 1;
        _p1GamepadIdx = Math.Clamp(settings.Player1GamepadIndex, 0, 3);
        _p2GamepadIdx = Math.Clamp(settings.Player2GamepadIndex, 0, 3);
        _gamepad.StickDeadzone = Math.Clamp(settings.GamepadDeadzonePercent, 10, 60) * 32767 / 100;
    }

    public bool IsHoldRewind => _holdRewind;
    public bool IsSlowMotion => _slowMotionActive;
    public float RewindSpeedMultiplier => _rewindSpeedMult;
    public int ActiveVirtualPort => _activeVirtualPort;

    public void SetHoldRewind(bool active)
    {
        if (!active || _hardcoreMode)
        {
            _holdRewind = false;
            return;
        }
        if (GetRewindAvailableFrames() <= 0)
        {
            _holdRewind = false;
            StatusMessage?.Invoke(NeogeoLoc.T("CoreRewindEmpty"));
            return;
        }
        if (_fastForwardActive)
        {
            SetFastForward(false, _fastForwardMult);
        }
        _holdRewind = true;
    }
    public void SetSlowMotion(bool active) => _slowMotionActive = active;
    public void SetP2KeyboardMask(uint mask) => _p2KeyboardMask = mask;
    public void SetRewindSpeedMultiplier(float speed) => _rewindSpeedMult = Math.Clamp(speed, 0.5f, 4.0f);
    public void SetActiveVirtualPort(int port) => _activeVirtualPort = Math.Clamp(port, 1, 2);
    public void StepSingleFrame()
    {
        lock (_coreLock)
        {
            if (_ctx != nint.Zero && _isRunning)
            {
                NativeCoreBindings.storm_neogeo_run_frame(_ctx);
                CopyFrameLocked();
            }
        }
    }

    private static string ResolveEffectiveBiosPath(string configuredPath, params string[] bundledFileNames)
    {
        if (!string.IsNullOrWhiteSpace(configuredPath) &&
            File.Exists(configuredPath) &&
            new FileInfo(configuredPath).Length > 0)
        {
            return configuredPath;
        }
        return StormNeogeoPaths.ResolveBundledBiosPath(bundledFileNames) ?? string.Empty;
    }

    public bool LoadAndStartRom(
        NeogeoRomRecord rom,
        NeogeoAppSettings settings,
        NeogeoCheatService cheatService,
        RetroAchievementsService raService)
    {
        Stop();
        if (_ctx == nint.Zero || !File.Exists(rom.FilePath)) return false;

        _raService = raService;
        _hardcoreMode = raService.IsEnabled && raService.IsHardcoreMode;
        LoadedRaHash = string.Empty;
        ApplySettings(settings, _hardcoreMode);

        int rc = -1;
        StormNeogeoRomInfo info = default;
        bool is7z = string.Equals(Path.GetExtension(rom.FilePath), ".7z", StringComparison.OrdinalIgnoreCase);
        bool isZip = is7z || string.Equals(Path.GetExtension(rom.FilePath), ".zip", StringComparison.OrdinalIgnoreCase);

        lock (_coreLock)
        {
            NativeCoreBindings.storm_neogeo_ra_clear_all(_ctx);
            NativeCoreBindings.storm_neogeo_set_hardcore_mode(_ctx, 0);

            if (isZip)
            {
                bool okArch = is7z ? NeogeoRomLibrary.TryExtractRomFrom7z(rom.FilePath, out byte[] zipRomBytes, out string innerEntryName) : NeogeoRomLibrary.TryExtractRomFromZip(rom.FilePath, out zipRomBytes, out innerEntryName);
                if (!okArch)
                {
                    return false;
                }
                fixed (byte* p = zipRomBytes)
                {
                    rc = NativeCoreBindings.storm_neogeo_load_rom_buffer(_ctx, p, (nuint)zipRomBytes.Length, innerEntryName);
                }
            }
            else
            {
                rc = NativeCoreBindings.storm_neogeo_load_rom_file(_ctx, rom.FilePath);
                if (rc != 0)
                {
                    byte[] raw = File.ReadAllBytes(rom.FilePath);
                    fixed (byte* p = raw)
                    {
                        rc = NativeCoreBindings.storm_neogeo_load_rom_buffer(_ctx, p, (nuint)raw.Length, rom.FileName);
                    }
                }
            }
            if (rc != 0) return false;

            // Auto-apply matching .ips / .ups / .bps soft patch if present alongside ROM (pre-boot only, before Hardcore lock)
            TryAutoApplyAdjacentPatchLocked(rom.FilePath);

            NativeCoreBindings.storm_neogeo_set_hardcore_mode(_ctx, _hardcoreMode ? 1 : 0);

            NativeCoreBindings.storm_neogeo_get_rom_info(_ctx, &info);
            ActivePlatform = (StormPlatform)info.platform;
            ActiveHardwareFlags = (StormHwFlags)info.hw_flags;
            _gamepad.CurrentPlatform = ActivePlatform;
            string activeCore = info.GetActiveCore();
            _activeCoreName = string.IsNullOrWhiteSpace(activeCore) ? "STORM NEOGEO" : activeCore;
            _activeLinkMode = StormLinkMode.None;
            _raService.SetActiveCore(_activeCoreName);

            string? loadedHash = NativeCoreBindings.GetLoadedRaHash(_ctx);
            LoadedRaHash = !string.IsNullOrWhiteSpace(loadedHash)
                ? loadedHash
                : raService.ComputeRomHash(rom.FilePath, ActivePlatform);
            _activeRomKey = !string.IsNullOrWhiteSpace(rom.FileName) ? rom.FileName : rom.GameCode;
            _activeSramPath = StormNeogeoPaths.GetSaveFilePath(_activeRomKey);

            if (File.Exists(_activeSramPath))
            {
                _sramLoaded = NativeCoreBindings.storm_neogeo_load_sram_file(_ctx, _activeSramPath) == 0;
            }
            else
            {
                _sramLoaded = false;
            }

            RefreshVideoInfoLocked();
            NativeCoreBindings.storm_neogeo_set_solar_lux(_ctx, settings.SolarLuxLevel);
            NativeCoreBindings.storm_neogeo_set_rtc(_ctx, settings.UseHostRtc ? 1 : 0, 0);

            bool cheatsAllowed = !_hardcoreMode && raService.IsFeatureAllowedInCurrentMode("cheats");
            cheatService.LoadCheatsForRom(_activeRomKey);
            cheatService.ApplyToNative(_ctx, cheatsAllowed);
        }

        _frameCounter = 0;
        _isPaused = false;
        _fastForwardActive = false;
        _stopRequested = false;
        _isRunning = true;
        _audioOut.BeginHighResTimer();

        _runnerThread = new Thread(EmulationLoop)
        {
            IsBackground = true,
            Name = "STORM_NEOGEO_EmuLoop",
            Priority = ThreadPriority.AboveNormal
        };
        _runnerThread.Start();
        return true;
    }

    public bool LoadRomBufferForTest(byte[] romBytes, string virtualName, StormCoreBackend preferredCore = StormCoreBackend.Geolith)
    {
        if (_ctx == nint.Zero || romBytes.Length == 0) return false;
        lock (_coreLock)
        {
            StormNeogeoConfig cfg = default;
            NativeCoreBindings.storm_neogeo_get_default_config(&cfg);
            cfg.preferred_core_gb = (int)preferredCore;
            cfg.preferred_core_gbc = (int)preferredCore;
            cfg.preferred_core_gba = (int)preferredCore;
            cfg.rewind_enabled = 1;
            NativeCoreBindings.storm_neogeo_set_config(_ctx, &cfg);

            int rc;
            fixed (byte* p = romBytes)
            {
                rc = NativeCoreBindings.storm_neogeo_load_rom_buffer(_ctx, p, (nuint)romBytes.Length, virtualName);
            }
            if (rc != 0) return false;

            StormNeogeoRomInfo info = default;
            NativeCoreBindings.storm_neogeo_get_rom_info(_ctx, &info);
            ActivePlatform = (StormPlatform)info.platform;
            _gamepad.CurrentPlatform = ActivePlatform;
            _activeCoreName = info.GetActiveCore();
            RefreshVideoInfoLocked();
            return true;
        }
    }

    public bool RunSingleFrameForTest(out int width, out int height)
    {
        width = _frameWidth;
        height = _frameHeight;
        if (_ctx == nint.Zero) return false;

        lock (_coreLock)
        {
            if (NativeCoreBindings.storm_neogeo_run_frame(_ctx) != 0) return false;
            RefreshVideoInfoLocked();
            CopyFrameLocked();
            width = _frameWidth;
            height = _frameHeight;
            return true;
        }
    }

    public void Stop()
    {
        StopRaPingTimer();
        _stopRequested = true;
        _isRunning = false;
        if (_runnerThread != null && _runnerThread.IsAlive)
        {
            _runnerThread.Join(1500);
        }
        _runnerThread = null;
        _gamepad.CurrentPlatform = StormPlatform.None;
        _gamepad.StopRumble();
        _audioOut.ResetQueue();
        _audioOut.EndHighResTimer();

        lock (_raStateLock)
        {
            _activeRaSession = null;
            _activeGameHash = string.Empty;
            _currentRichPresence = string.Empty;
            _measuredProgress.Clear();
            _primedAchievements.Clear();
        }
        LoadedRaHash = string.Empty;

        lock (_coreLock)
        {
            FlushSramLocked();
            if (_ctx != nint.Zero)
            {
                NativeCoreBindings.storm_neogeo_ra_clear_all(_ctx);
                NativeCoreBindings.storm_neogeo_unload_rom(_ctx);
            }
        }
    }

    public void SetPaused(bool paused)
    {
        _isPaused = paused;
        if (paused)
        {
            _holdRewind = false;
            _gamepad.StopRumble();
            _audioOut.ResetQueue();
            lock (_coreLock)
            {
                FlushSramLocked();
            }
        }
    }

    public void Reset()
    {
        lock (_coreLock)
        {
            if (_ctx != nint.Zero && _isRunning)
            {
                FlushSramLocked();
                NativeCoreBindings.storm_neogeo_reset(_ctx);
                NativeCoreBindings.storm_neogeo_ra_reset(_ctx);
            }
        }
        lock (_raStateLock)
        {
            _measuredProgress.Clear();
            _primedAchievements.Clear();
        }
        StatusMessage?.Invoke(NeogeoLoc.T("CoreConsoleReset"));
    }

    public void SetKeyboardMask(uint mask) => _keyboardMask = mask;
    public void SetOverlayMask(uint mask) => _overlayMask = mask;
    public void SetKeyboardTurboMask(uint mask) => _keyboardTurboMask = mask;
    public void SetOverlayTurboMask(uint mask) => _overlayTurboMask = mask;

    public void SetFastForward(bool enabled, float multiplier = 3.0f)
    {
        if (_hardcoreMode && enabled && multiplier < 1.0f)
        {
            StatusMessage?.Invoke(NeogeoLoc.T("CoreSlowdownHardcoreBlocked"));
            multiplier = 1.0f;
            enabled = false;
        }
        if (enabled && _holdRewind)
        {
            _holdRewind = false;
        }
        _fastForwardActive = enabled;
        _fastForwardMult = _hardcoreMode
            ? Math.Clamp(multiplier, 1.0f, 8.0f)
            : Math.Clamp(multiplier, 0.25f, 8.0f);
        lock (_coreLock)
        {
            if (_ctx != nint.Zero)
            {
                NativeCoreBindings.storm_neogeo_set_fast_forward(_ctx, enabled ? _fastForwardMult : 1.0f);
            }
        }
    }

    public bool StepFrame()
    {
        if (_hardcoreMode)
        {
            StatusMessage?.Invoke(NeogeoLoc.T("CoreStepHardcoreBlocked"));
            return false;
        }
        lock (_coreLock)
        {
            if (_ctx == nint.Zero || !_isRunning) return false;
            int rc = NativeCoreBindings.storm_neogeo_run_frame(_ctx);
            if (rc == 0)
            {
                CopyFrameLocked();
                return true;
            }
            return false;
        }
    }

    public void SetSolarLux(int lux0To10)
    {
        lock (_coreLock)
        {
            if (_ctx != nint.Zero) NativeCoreBindings.storm_neogeo_set_solar_lux(_ctx, Math.Clamp(lux0To10, 0, 10));
        }
    }

    public void SetTilt(float x, float y)
    {
        lock (_coreLock)
        {
            if (_ctx != nint.Zero) NativeCoreBindings.storm_neogeo_set_tilt(_ctx, x, y);
        }
    }

    public void SetGyro(float z)
    {
        lock (_coreLock)
        {
            if (_ctx != nint.Zero) NativeCoreBindings.storm_neogeo_set_gyro(_ctx, z);
        }
    }

    public bool ApplyPatchFile(string patchPath)
    {
        if (_hardcoreMode)
        {
            StatusMessage?.Invoke(NeogeoLoc.T("CorePatchHardcoreBlocked"));
            return false;
        }
        if (string.IsNullOrWhiteSpace(patchPath) || !File.Exists(patchPath)) return false;
        lock (_coreLock)
        {
            if (_ctx == nint.Zero || !_isRunning) return false;
            int rc = NativeCoreBindings.storm_neogeo_apply_patch_file(_ctx, patchPath);
            if (rc == 0)
            {
                RefreshVideoInfoLocked();
                StatusMessage?.Invoke(NeogeoLoc.Format("CorePatchAppliedFmt", Path.GetFileName(patchPath)));
                return true;
            }
            return false;
        }
    }

    public bool SaveState(int slot)
    {
        if (slot < 0 || slot >= SavestateSlotCount || string.IsNullOrWhiteSpace(_activeRomKey)) return false;
        Directory.CreateDirectory(StormNeogeoPaths.StatesDirectory);
        string path = StormNeogeoPaths.GetSaveStateFilePath(_activeRomKey, slot);
        bool ok;
        byte[]? raProg = null;
        lock (_coreLock)
        {
            if (_ctx == nint.Zero || !_isRunning) return false;
            ok = NativeCoreBindings.storm_neogeo_save_state_file(_ctx, path) == 0;
            FlushSramLocked();
            if (ok)
            {
                if (!_hardcoreMode)
                {
                    raProg = NativeCoreBindings.SerializeRaProgress(_ctx);
                }
                CopyFrameLocked();
                try
                {
                    string thumbPath = StormNeogeoPaths.GetSaveStateThumbnailPath(_activeRomKey, slot);
                    lock (_frameLock)
                    {
                        if (_frameBgra.Length >= _frameWidth * _frameHeight * 4 && _frameWidth > 0 && _frameHeight > 0)
                        {
                            WriteBgraPng(thumbPath, _frameBgra, _frameWidth, _frameHeight);
                        }
                    }
                }
                catch
                {
                }
            }
        }
        if (ok && !_hardcoreMode && raProg is { Length: > 0 })
        {
            try { File.WriteAllBytes(path + ".raprog", raProg); } catch { }
        }
        if (ok) StatusMessage?.Invoke(NeogeoLoc.Format("CoreStateSavedFmt", slot + 1));
        return ok;
    }

    public bool LoadState(int slot)
    {
        if (_hardcoreMode)
        {
            StatusMessage?.Invoke(NeogeoLoc.T("CoreLoadHardcoreBlocked"));
            return false;
        }
        if (slot < 0 || slot >= SavestateSlotCount || string.IsNullOrWhiteSpace(_activeRomKey)) return false;
        string path = StormNeogeoPaths.GetSaveStateFilePath(_activeRomKey, slot);
        if (!File.Exists(path)) return false;
        lock (_coreLock)
        {
            if (_ctx == nint.Zero || !_isRunning) return false;
            bool ok = NativeCoreBindings.storm_neogeo_load_state_file(_ctx, path) == 0;
            if (ok)
            {
                string progPath = path + ".raprog";
                if (File.Exists(progPath))
                {
                    try
                    {
                        byte[] progBytes = File.ReadAllBytes(progPath);
                        NativeCoreBindings.DeserializeRaProgress(_ctx, progBytes);
                    }
                    catch { }
                }
                CopyFrameLocked();
                StatusMessage?.Invoke(NeogeoLoc.Format("CoreStateLoadedFmt", slot + 1));
            }
            return ok;
        }
    }

    public bool RewindStep(float speedOverride = -1f)
    {
        if (_hardcoreMode)
        {
            StatusMessage?.Invoke(NeogeoLoc.T("CoreRewindHardcoreBlocked"));
            return false;
        }
        float spd = speedOverride > 0f ? Math.Clamp(speedOverride, 0.5f, 4.0f) : _rewindSpeedMult;
        lock (_coreLock)
        {
            if (_ctx == nint.Zero || !_isRunning) return false;
            NativeCoreBindings.storm_neogeo_flush_rewind_audio(_ctx);
            _audioOut.ResetQueue();
            if (NativeCoreBindings.storm_neogeo_rewind_step_speed(_ctx, spd) == 0)
            {
                CopyFrameLocked();
                return true;
            }
            return false;
        }
    }

    public int GetRewindAvailableFrames()
    {
        lock (_coreLock)
        {
            return _ctx != nint.Zero ? NativeCoreBindings.storm_neogeo_rewind_available_frames(_ctx) : 0;
        }
    }

    public int CopyCurrentFrameBgra(ref byte[] dst, out int width, out int height)
    {
        lock (_frameLock)
        {
            width = _frameWidth;
            height = _frameHeight;
            int need = width * height * 4;
            if (dst.Length != need) dst = new byte[need];
            Buffer.BlockCopy(_frameBgra, 0, dst, 0, Math.Min(need, _frameBgra.Length));
            return need;
        }
    }

    public bool CopyFramePairBgra(ref byte[] prevDst, ref byte[] currDst, out int width, out int height, out long seq, out float progress)
    {
        lock (_frameLock)
        {
            width = _frameWidth;
            height = _frameHeight;
            seq = _frameSeq;
            int need = width * height * 4;
            if (need <= 0 || _frameBgra.Length < need || _frameSeq <= 0)
            {
                progress = 0f;
                return false;
            }

            if (currDst.Length != need) currDst = new byte[need];
            if (prevDst.Length != need) prevDst = new byte[need];

            Buffer.BlockCopy(_frameBgra, 0, currDst, 0, need);
            if (_prevFrameBgra.Length >= need)
            {
                Buffer.BlockCopy(_prevFrameBgra, 0, prevDst, 0, need);
            }
            else
            {
                Buffer.BlockCopy(_frameBgra, 0, prevDst, 0, need);
            }

            if (_isPaused || _fastForwardActive || !_isRunning)
            {
                progress = 0f;
            }
            else
            {
                long now = Stopwatch.GetTimestamp();
                long period = Math.Max(1L, _framePeriodTicks);
                progress = Math.Clamp((float)((now - _lastFrameTicks) / (double)period), 0f, 1f);
            }
            return true;
        }
    }

    private static void ApplyRightStickAction(
        string action,
        ref bool rsRewind,
        ref bool rsFf,
        ref bool rsQuickSave,
        ref bool rsQuickLoad,
        ref uint rsKeyMask,
        ref uint rsTurboMask)
    {
        switch (action)
        {
            case "Rewind": rsRewind = true; break;
            case "FastForward": rsFf = true; break;
            case "QuickSave": rsQuickSave = true; break;
            case "QuickLoad": rsQuickLoad = true; break;
            case "TurboA": rsTurboMask |= (uint)StormKeyMask.A; break;
            case "TurboB": rsTurboMask |= (uint)StormKeyMask.B; break;
            case "TurboL": rsTurboMask |= (uint)StormKeyMask.L; break;
            case "TurboR": rsTurboMask |= (uint)StormKeyMask.R; break;
            case "A": rsKeyMask |= (uint)StormKeyMask.A; break;
            case "B": rsKeyMask |= (uint)StormKeyMask.B; break;
            case "L": rsKeyMask |= (uint)StormKeyMask.L; break;
            case "R": rsKeyMask |= (uint)StormKeyMask.R; break;
            case "Start": rsKeyMask |= (uint)StormKeyMask.Start; break;
            case "Select": rsKeyMask |= (uint)StormKeyMask.Select; break;
        }
    }

    private void EmulationLoop()
    {
        var sw = Stopwatch.StartNew();
        double nextFrameDueSec = sw.Elapsed.TotalSeconds;
        long fpsSampleStartTicks = sw.ElapsedTicks;
        int fpsSampleFrames = 0;
        int sramFlushTick = 0;
        bool wasRewinding = false;

        while (!_stopRequested)
        {
            if (_isPaused)
            {
                Thread.Sleep(16);
                nextFrameDueSec = sw.Elapsed.TotalSeconds;
                continue;
            }

            double frameStartMs = sw.Elapsed.TotalMilliseconds;
            int p1Idx = _p1GamepadIdx;
            int p2Idx = _p2GamepadIdx;
            var gp = _gamepad.PollFullState(_xInputXyAsTurbo, p1Idx);
            var gp2 = (p2Idx != p1Idx && _gamepad.IsControllerConnected(p2Idx))
                ? _gamepad.PollFullState(_xInputXyAsTurbo, p2Idx)
                : default;
            float stickX = gp.LeftThumbX;
            float stickY = gp.LeftThumbY;

            bool rsRewind = _holdRewind;
            bool rsFf = false;
            bool rsQuickSave = false;
            bool rsQuickLoad = false;
            uint rsKeyMask = 0;
            uint rsTurboMask = 0;

            if (_gamepad.IsControllerConnected(p1Idx) && (Math.Abs(gp.RightThumbX) > 0.45f || Math.Abs(gp.RightThumbY) > 0.45f))
            {
                if (gp.RightThumbX < -0.45f) ApplyRightStickAction(_rsLeftAction, ref rsRewind, ref rsFf, ref rsQuickSave, ref rsQuickLoad, ref rsKeyMask, ref rsTurboMask);
                if (gp.RightThumbX > 0.45f) ApplyRightStickAction(_rsRightAction, ref rsRewind, ref rsFf, ref rsQuickSave, ref rsQuickLoad, ref rsKeyMask, ref rsTurboMask);
                if (gp.RightThumbY > 0.45f) ApplyRightStickAction(_rsUpAction, ref rsRewind, ref rsFf, ref rsQuickSave, ref rsQuickLoad, ref rsKeyMask, ref rsTurboMask);
                if (gp.RightThumbY < -0.45f) ApplyRightStickAction(_rsDownAction, ref rsRewind, ref rsFf, ref rsQuickSave, ref rsQuickLoad, ref rsKeyMask, ref rsTurboMask);
            }

            if (rsQuickSave && !_rsQuickSaveLatch) SaveState(0);
            _rsQuickSaveLatch = rsQuickSave;

            if (rsQuickLoad && !_rsQuickLoadLatch) LoadState(0);
            _rsQuickLoadLatch = rsQuickLoad;

            if (rsFf && !_rsFastForwardActive)
            {
                SetFastForward(true, Math.Max(_fastForwardMult, 2.0f));
                _rsFastForwardActive = true;
            }
            else if (!rsFf && _rsFastForwardActive)
            {
                SetFastForward(false, _fastForwardMult);
                _rsFastForwardActive = false;
            }

            int steps = !_fastForwardActive
                ? 1
                : (_fastForwardMult <= 1.75f && _fastForwardMult > 1.05f
                    ? (((_frameCounter & 1) == 0) ? 2 : 1)
                    : Math.Clamp((int)Math.Round(_fastForwardMult), 2, 8));
            uint turboSources = _keyboardTurboMask | _overlayTurboMask | gp.TurboMask | rsTurboMask;
            double turboPeriodMs = 1000.0 / Math.Clamp(_turboRateHz, 5, 30);
            bool turboOn = turboSources != 0 && ((sw.Elapsed.TotalMilliseconds % turboPeriodMs) < (turboPeriodMs * 0.5));
            uint virtualMask = _keyboardMask | _overlayMask | (turboOn ? (_keyboardTurboMask | _overlayTurboMask) : 0u);
            uint gp1Extra = gp.ButtonMask | rsKeyMask | (turboOn ? (gp.TurboMask | rsTurboMask) : 0u);
            uint combinedMask = virtualMask | gp1Extra;
            uint p2Turbo = turboOn ? gp2.TurboMask : 0u;
            uint p2Mask = _p2KeyboardMask | gp2.ButtonMask | p2Turbo;

            int rwAvail = 0;
            float rumble = 0f;

            lock (_coreLock)
            {
                if (_ctx == nint.Zero || _stopRequested) break;

                if (rsRewind && !_hardcoreMode)
                {
                    if (!wasRewinding)
                    {
                        wasRewinding = true;
                        NativeCoreBindings.storm_neogeo_set_rewind_active(_ctx, 1);
                        NativeCoreBindings.storm_neogeo_flush_rewind_audio(_ctx);
                        _audioOut.ResetQueue();
                    }
                    float rwM = Math.Clamp(_rewindSpeedMult, 0.5f, 4.0f);
                    float rwRate = rwM <= 0.55f ? 0.10f
                        : rwM <= 1.05f ? 0.25f
                        : rwM <= 1.55f ? 0.50f
                        : rwM <= 2.05f ? 1.00f
                        : rwM <= 3.05f ? 2.00f
                        : 3.50f;
                    int rwRc = NativeCoreBindings.storm_neogeo_rewind_step_speed(_ctx, rwRate);
                    if (rwRc == 0)
                    {
                        CopyFrameLocked();
                    }
                    rumble = 0f;
                    _lastRumble = 0f;
                    _gamepad.SetRumble(0f);
                    rwAvail = NativeCoreBindings.storm_neogeo_rewind_available_frames(_ctx);
                    if (rwRc != 0 || rwAvail <= 0)
                    {
                        _holdRewind = false;
                    }
                }
                else
                {
                    if (wasRewinding)
                    {
                        wasRewinding = false;
                        NativeCoreBindings.storm_neogeo_set_rewind_active(_ctx, 0);
                    }
                    NativeCoreBindings.storm_neogeo_set_player_keys(_ctx, 0, combinedMask);
                    NativeCoreBindings.storm_neogeo_set_player_keys(_ctx, 1, p2Mask);
                    if (_gamepad.IsConnected && (Math.Abs(stickX) > 0.1f || Math.Abs(stickY) > 0.1f))
                    {
                        NativeCoreBindings.storm_neogeo_set_tilt(_ctx, stickX, -stickY);
                    }

                    for (int s = 0; s < steps; s++)
                    {
                        NativeCoreBindings.storm_neogeo_run_frame(_ctx);
                    }

                    // Drain audio & push to WinMM (1x..4x uses WSOLA time-stretch in AudioDsp; >4x fades cleanly to silence)
                    NativeCoreBindings.storm_neogeo_set_audio_buffer_level(_ctx, _audioOut.GetQueueFillRatio());
                    fixed (short* aPtr = _audioScratch)
                    {
                        bool submitAudio = !_fastForwardActive || (!_muteAudioOnFastForward && steps <= 4);
                        while (true)
                        {
                            int gotFrames = NativeCoreBindings.storm_neogeo_read_audio(_ctx, aPtr, 4096);
                            if (gotFrames <= 0) break;
                            if (submitAudio)
                            {
                                _audioOut.SubmitSamples(_audioScratch.AsSpan(0, gotFrames * 2), gotFrames);
                            }
                            if (gotFrames < 4096) break;
                        }
                    }

                    CopyFrameLocked();
                    rumble = NativeCoreBindings.storm_neogeo_get_rumble(_ctx);
                    _lastRumble = rumble;
                    _gamepad.SetRumble(rumble);

                    rwAvail = NativeCoreBindings.storm_neogeo_rewind_available_frames(_ctx);

                    sramFlushTick++;
                    if (sramFlushTick % 30 == 0 && _activeLinkMode == StormLinkMode.GbPrinter)
                    {
                        PollGbPrinterLocked();
                    }
                    if (sramFlushTick >= 180)
                    {
                        sramFlushTick = 0;
                        FlushSramLocked();
                    }
                }
            }

            _frameCounter++;
            fpsSampleFrames++;
            _lastFrameMs = sw.Elapsed.TotalMilliseconds - frameStartMs;

            double elapsedFpsWindow = (double)(sw.ElapsedTicks - fpsSampleStartTicks) / Stopwatch.Frequency;
            if (elapsedFpsWindow >= 0.5)
            {
                _measuredFps = fpsSampleFrames / elapsedFpsWindow;
                fpsSampleFrames = 0;
                fpsSampleStartTicks = sw.ElapsedTicks;
            }

            FrameCompleted?.Invoke(new NeogeoFrameMetrics(
                _frameWidth,
                _frameHeight,
                _targetFps,
                _measuredFps,
                _lastFrameMs,
                rumble,
                rwAvail,
                _activeCoreName));

            // High-precision Stopwatch 59.7275 Hz frame pacing
            double effectiveFps = _slowMotionActive ? Math.Max(15.0, _targetFps * 0.5) : Math.Max(30.0, _targetFps);
            double stepPeriod = 1.0 / effectiveFps;
            nextFrameDueSec += stepPeriod;
            double now = sw.Elapsed.TotalSeconds;
            if (now - nextFrameDueSec > 0.1)
            {
                nextFrameDueSec = now;
            }

            while (true)
            {
                double rem = nextFrameDueSec - sw.Elapsed.TotalSeconds;
                if (rem <= 0 || _stopRequested) break;
                if (rem > 0.0025)
                {
                    Thread.Sleep(1);
                }
                else
                {
                    Thread.SpinWait(64);
                }
            }
        }
    }


    // -----------------------------------------------------------------------
    // Multiplayer / Link Cable / Wireless RFU / IR / Dolphin JoyBus / GB Printer
    // -----------------------------------------------------------------------
    public Task<bool> StartLinkAsync(StormLinkMode mode, string hostIp, int port, int clockPort, string roomName)
        => Task.Run(() => StartLink(mode, hostIp, port, clockPort, roomName));

    public bool StartLink(StormLinkMode mode, string hostIp, int port, int clockPort, string roomName)
    {
        if (_hardcoreMode && mode != StormLinkMode.None && mode != StormLinkMode.GbPrinter)
        {
            StatusMessage?.Invoke(NeogeoLoc.T("CoreLinkHardcoreBlocked"));
            return false;
        }

        if (mode is StormLinkMode.LanClient or StormLinkMode.WirelessClient or StormLinkMode.IrClient or StormLinkMode.DolphinJoyBus)
        {
            string targetIp = string.IsNullOrWhiteSpace(hostIp) ? "127.0.0.1" : hostIp.Trim();
            int targetPort = port is > 0 and < 65535 ? port : (mode == StormLinkMode.DolphinJoyBus ? 54970 : 54320);
            if (!ProbeTcpEndpoint(targetIp, targetPort, 450))
            {
                StatusMessage?.Invoke(NeogeoLoc.Format("CoreLinkTimeoutFmt", targetIp, targetPort));
                return false;
            }
        }

        lock (_coreLock)
        {
            if (_ctx == nint.Zero || !NativeCoreBindings.IsAvailable) return false;
            int rc = NativeCoreBindings.storm_neogeo_link_start(
                _ctx,
                (int)mode,
                hostIp ?? string.Empty,
                port,
                clockPort,
                roomName ?? "STORM NEOGEO Room");
            if (rc == 0)
            {
                _activeLinkMode = mode;
                StormNeogeoRomInfo info = default;
                if (NativeCoreBindings.storm_neogeo_get_rom_info(_ctx, &info) == 0)
                {
                    string nextCore = info.GetActiveCore();
                    if (!string.IsNullOrWhiteSpace(nextCore))
                    {
                        _activeCoreName = nextCore;
                        _raService?.SetActiveCore(_activeCoreName);
                    }
                }
                StatusMessage?.Invoke(NeogeoLoc.Format("CoreLinkActiveFmt", mode));
                return true;
            }
            StatusMessage?.Invoke(NeogeoLoc.Format("CoreLinkErrorFmt", rc, mode));
            return false;
        }
    }

    private static bool ProbeTcpEndpoint(string hostIp, int port, int timeoutMs)
    {
        try
        {
            using var client = new TcpClient();
            var ar = client.BeginConnect(hostIp, port, null, null);
            if (!ar.AsyncWaitHandle.WaitOne(timeoutMs))
            {
                return false;
            }
            client.EndConnect(ar);
            return true;
        }
        catch
        {
            return false;
        }
    }

    public void StopLink()
    {
        lock (_coreLock)
        {
            _activeLinkMode = StormLinkMode.None;
            if (_ctx != nint.Zero && NativeCoreBindings.IsAvailable)
            {
                NativeCoreBindings.storm_neogeo_link_stop(_ctx);
            }
        }
        StatusMessage?.Invoke(NeogeoLoc.T("CoreLinkDisconnected"));
    }

    public NeogeoLinkStatusInfo GetLinkStatus()
    {
        lock (_coreLock)
        {
            if (_ctx == nint.Zero || !NativeCoreBindings.IsAvailable)
            {
                return new NeogeoLinkStatusInfo(StormLinkMode.None, false, 0, 0, 0, 0, "", "", NeogeoLoc.T("MpDisconnected"));
            }
            StormNeogeoLinkStatus st = default;
            if (NativeCoreBindings.storm_neogeo_link_get_status(_ctx, &st) == 0)
            {
                return new NeogeoLinkStatusInfo(
                    (StormLinkMode)st.mode,
                    st.connected != 0,
                    st.player_id,
                    st.player_count,
                    st.ping_ms,
                    st.port,
                    st.GetRoomName(),
                    st.GetPeerInfo(),
                    st.GetStatusText());
            }
            return new NeogeoLinkStatusInfo(StormLinkMode.None, false, 0, 0, 0, 0, "", "", NeogeoLoc.T("MpDisconnected"));
        }
    }

    public List<NeogeoLanRoomInfo> DiscoverLanRooms(int timeoutMs = 1200)
    {
        var result = new List<NeogeoLanRoomInfo>();
        if (!NativeCoreBindings.IsAvailable) return result;
        StormNeogeoLanRoom[] rooms = new StormNeogeoLanRoom[16];
        fixed (StormNeogeoLanRoom* p = rooms)
        {
            int count = NativeCoreBindings.storm_neogeo_lan_discover(p, rooms.Length, Math.Clamp(timeoutMs, 200, 4000));
            for (int i = 0; i < count; i++)
            {
                result.Add(new NeogeoLanRoomInfo(
                    rooms[i].GetHostIp(),
                    rooms[i].port,
                    (StormLinkMode)rooms[i].mode,
                    (StormPlatform)rooms[i].platform,
                    rooms[i].player_count,
                    rooms[i].max_players,
                    rooms[i].GetRoomName(),
                    rooms[i].GetGameTitle()));
            }
        }
        return result;
    }

    private uint[]? _printerBuf;
    private void PollGbPrinterLocked()
    {
        if (_ctx == nint.Zero || !NativeCoreBindings.IsAvailable) return;
        _printerBuf ??= new uint[160 * 512];
        int w = 0, h = 0;
        fixed (uint* p = _printerBuf)
        {
            int got = NativeCoreBindings.storm_neogeo_printer_poll_image(_ctx, p, _printerBuf.Length, &w, &h);
            if (got > 0 && w > 0 && h > 0 && w * h <= _printerBuf.Length)
            {
                try
                {
                    string dir = Path.Combine(StormNeogeoPaths.ScreenshotsDirectory, "GBPrinter");
                    Directory.CreateDirectory(dir);
                    string file = Path.Combine(dir, $"gb_printer_{DateTime.Now:yyyyMMdd_HHmmss_fff}.png");
                    WriteRgbaPng(file, _printerBuf, w, h);
                    StatusMessage?.Invoke(NeogeoLoc.Format("CorePrinterSavedFmt", Path.GetFileName(file)));
                }
                catch { }
            }
        }
    }

    private static void WriteRgbaPng(string path, uint[] rgbaPixels, int w, int h)
    {
        WritePngCore(path, w, h, (raw, y) =>
        {
            int rowOff = y * (1 + w * 4);
            raw[rowOff] = 0; // filter None
            for (int x = 0; x < w; x++)
            {
                uint px = rgbaPixels[y * w + x];
                int o = rowOff + 1 + x * 4;
                raw[o] = (byte)(px & 0xFF);
                raw[o + 1] = (byte)((px >> 8) & 0xFF);
                raw[o + 2] = (byte)((px >> 16) & 0xFF);
                raw[o + 3] = (byte)((px >> 24) & 0xFF);
            }
        });
    }

    private static void WriteBgraPng(string path, byte[] bgraPixels, int w, int h)
    {
        WritePngCore(path, w, h, (raw, y) =>
        {
            int rowOff = y * (1 + w * 4);
            raw[rowOff] = 0;
            for (int x = 0; x < w; x++)
            {
                int srcOff = (y * w + x) * 4;
                int o = rowOff + 1 + x * 4;
                raw[o] = bgraPixels[srcOff + 2];     // R
                raw[o + 1] = bgraPixels[srcOff + 1]; // G
                raw[o + 2] = bgraPixels[srcOff];     // B
                raw[o + 3] = bgraPixels[srcOff + 3]; // A
            }
        });
    }

    private static void WritePngCore(string path, int w, int h, Action<byte[], int> fillRow)
    {
        using var fs = File.Create(path);
        fs.Write([0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A]);

        byte[] ihdr = new byte[13];
        BinaryPrimitives.WriteInt32BigEndian(ihdr.AsSpan(0, 4), w);
        BinaryPrimitives.WriteInt32BigEndian(ihdr.AsSpan(4, 4), h);
        ihdr[8] = 8; // bit depth
        ihdr[9] = 6; // RGBA
        WritePngChunk(fs, "IHDR", ihdr);

        byte[] raw = new byte[h * (1 + w * 4)];
        for (int y = 0; y < h; y++)
        {
            fillRow(raw, y);
        }
        using var compMs = new MemoryStream();
        using (var zs = new ZLibStream(compMs, CompressionLevel.Fastest, leaveOpen: true))
        {
            zs.Write(raw, 0, raw.Length);
        }
        WritePngChunk(fs, "IDAT", compMs.ToArray());
        WritePngChunk(fs, "IEND", []);
    }

    private static void WritePngChunk(Stream s, string type, byte[] data)
    {
        Span<byte> len = stackalloc byte[4];
        BinaryPrimitives.WriteInt32BigEndian(len, data.Length);
        s.Write(len);
        byte[] t = System.Text.Encoding.ASCII.GetBytes(type);
        s.Write(t);
        if (data.Length > 0) s.Write(data);
        uint crc = 0xFFFFFFFFu;
        crc = UpdateCrc32(crc, t);
        crc = UpdateCrc32(crc, data);
        crc ^= 0xFFFFFFFFu;
        Span<byte> cb = stackalloc byte[4];
        BinaryPrimitives.WriteUInt32BigEndian(cb, crc);
        s.Write(cb);
    }

    private static uint UpdateCrc32(uint crc, ReadOnlySpan<byte> buf)
    {
        foreach (byte b in buf)
        {
            crc ^= b;
            for (int k = 0; k < 8; k++)
            {
                crc = (crc & 1) != 0 ? (crc >> 1) ^ 0xEDB88320u : (crc >> 1);
            }
        }
        return crc;
    }

    public int MemSearchReset(StormMemoryRegion region, int valueSizeBytes)
    {
        if (_hardcoreMode)
        {
            StatusMessage?.Invoke(NeogeoLoc.T("CoreRamHardcoreBlocked"));
            return 0;
        }
        lock (_coreLock)
        {
            return _ctx != nint.Zero ? NativeCoreBindings.storm_neogeo_mem_search_reset(_ctx, (int)region, valueSizeBytes) : 0;
        }
    }

    public int MemSearchFilter(StormSearchCmp cmpOp, uint targetValue)
    {
        if (_hardcoreMode) return 0;
        lock (_coreLock)
        {
            return _ctx != nint.Zero ? NativeCoreBindings.storm_neogeo_mem_search_filter(_ctx, (int)cmpOp, targetValue) : 0;
        }
    }

    public List<(uint Offset, uint Value)> MemSearchGetResults(int maxResults = 64)
    {
        var list = new List<(uint, uint)>();
        if (_hardcoreMode) return list;
        lock (_coreLock)
        {
            if (_ctx == nint.Zero) return list;
            int cap = Math.Clamp(maxResults, 1, 256);
            uint* addrs = stackalloc uint[cap];
            uint* vals = stackalloc uint[cap];
            int count = NativeCoreBindings.storm_neogeo_mem_search_get_results(_ctx, addrs, vals, cap);
            for (int i = 0; i < count; i++) list.Add((addrs[i], vals[i]));
        }
        return list;
    }

    public bool WriteMemoryValue(StormMemoryRegion region, uint offset, uint value, int sizeBytes)
    {
        if (_hardcoreMode)
        {
            StatusMessage?.Invoke(NeogeoLoc.T("CoreWriteRamHardcoreBlocked"));
            return false;
        }
        lock (_coreLock)
        {
            if (_ctx == nint.Zero) return false;
            int sz = Math.Clamp(sizeBytes, 1, 4);
            byte* buf = stackalloc byte[4];
            buf[0] = (byte)(value & 0xFF);
            buf[1] = (byte)((value >> 8) & 0xFF);
            buf[2] = (byte)((value >> 16) & 0xFF);
            buf[3] = (byte)((value >> 24) & 0xFF);
            return NativeCoreBindings.storm_neogeo_write_memory(_ctx, (int)region, offset, buf, (nuint)sz) == 0;
        }
    }

    // -----------------------------------------------------------------------
    // Live RetroAchievements Runtime & Hardcore Mode Control
    // -----------------------------------------------------------------------
    public void SetHardcoreMode(bool enabled, NeogeoAppSettings settings, NeogeoCheatService cheatService, RetroAchievementsService raService)
    {
        _raService = raService;
        bool wasHardcore = _hardcoreMode;
        _hardcoreMode = enabled && raService.IsEnabled;
        raService.IsHardcoreMode = enabled;
        settings.RetroAchievementsHardcoreMode = enabled;

        if (_ctx == nint.Zero || !NativeCoreBindings.IsAvailable)
        {
            return;
        }

        if (_hardcoreMode)
        {
            bool needsReset = false;
            lock (_coreLock)
            {
                if (_isRunning)
                {
                    NativeCoreBindings.storm_neogeo_cheats_clear(_ctx);
                    if (_fastForwardActive && _fastForwardMult < 1.0f)
                    {
                        _fastForwardActive = false;
                        _fastForwardMult = 1.0f;
                        NativeCoreBindings.storm_neogeo_set_fast_forward(_ctx, 1.0f);
                    }
                }
                int rc = NativeCoreBindings.storm_neogeo_set_hardcore_mode(_ctx, 1);
                needsReset = _isRunning && (rc == 1 || !wasHardcore);
                if (needsReset)
                {
                    FlushSramLocked();
                    NativeCoreBindings.storm_neogeo_reset(_ctx);
                    NativeCoreBindings.storm_neogeo_ra_reset(_ctx);
                }
            }
            ApplySettings(settings, hardcoreActive: true);
            if (needsReset)
            {
                lock (_raStateLock)
                {
                    _measuredProgress.Clear();
                    _primedAchievements.Clear();
                }
                if (_activeRaSession != null && !string.IsNullOrWhiteSpace(_activeGameHash))
                {
                    _ = ActivateRaSessionAsync(_activeRaSession, _activeGameHash);
                }
                StatusMessage?.Invoke(NeogeoLoc.T("CoreHardcoreActivated"));
            }
        }
        else
        {
            lock (_coreLock)
            {
                NativeCoreBindings.storm_neogeo_set_hardcore_mode(_ctx, 0);
                if (_isRunning)
                {
                    cheatService.ApplyToNative(_ctx, cheatsAllowed: true);
                }
            }
            ApplySettings(settings, hardcoreActive: false);
            if (_activeRaSession != null && !string.IsNullOrWhiteSpace(_activeGameHash))
            {
                _ = ActivateRaSessionAsync(_activeRaSession, _activeGameHash);
            }
            if (wasHardcore && _isRunning)
            {
                StatusMessage?.Invoke(NeogeoLoc.T("CoreSwitchedCasual"));
            }
        }
    }

    public Task ActivateRaSessionAsync(RaGameSessionInfo session, string gameHash, CancellationToken ct = default)
    {
        var raService = _raService;
        if (_ctx == nint.Zero || !_isRunning || raService == null || !raService.IsEnabled)
        {
            return Task.CompletedTask;
        }

        bool hardcore = _hardcoreMode;
        lock (_raStateLock)
        {
            _activeRaSession = session;
            _activeGameHash = gameHash;
            _measuredProgress.Clear();
            _primedAchievements.Clear();
            _currentRichPresence = string.Empty;
        }

        lock (_coreLock)
        {
            if (_ctx == nint.Zero || !_isRunning) return Task.CompletedTask;
            NativeCoreBindings.storm_neogeo_ra_clear_all(_ctx);
            NativeCoreBindings.storm_neogeo_set_hardcore_mode(_ctx, hardcore ? 1 : 0);

            foreach (var ach in session.Achievements)
            {
                bool isCore = ach.Flags == 3 || ach.Flags == 0;
                if (!isCore && (hardcore || !raService.IsUnofficialEnabled)) continue;

                bool alreadyEarned = hardcore ? ach.UnlockedHardcore : (ach.Unlocked || ach.UnlockedHardcore);
                if (alreadyEarned && !raService.IsEncoreMode) continue;
                if (string.IsNullOrWhiteSpace(ach.MemAddr)) continue;

                NativeCoreBindings.storm_neogeo_ra_activate_achievement(_ctx, (uint)ach.Id, ach.MemAddr);
            }

            if (hardcore || raService.LeaderboardsEnabled)
            {
                foreach (var lb in session.Leaderboards)
                {
                    if (string.IsNullOrWhiteSpace(lb.Mem)) continue;
                    NativeCoreBindings.storm_neogeo_ra_activate_leaderboard(_ctx, (uint)lb.Id, lb.Mem, lb.Format);
                }
            }

            if ((hardcore || raService.IsRichPresenceEnabled) && !string.IsNullOrWhiteSpace(session.RichPresencePatch))
            {
                NativeCoreBindings.storm_neogeo_ra_activate_rich_presence(_ctx, session.RichPresencePatch);
            }
        }

        return raService.StartSessionAsync(session.GameId, gameHash, hardcore, ct).ContinueWith(_ =>
        {
            RaSessionActivated?.Invoke(session, hardcore);
            StartRaPingTimer();
        }, TaskScheduler.Default);
    }

    public void PollRaEvents()
    {
        if (_ctx == nint.Zero || !_isRunning || _isPaused || _raService == null || !_raService.IsEnabled) return;

        List<StormNeogeoRaEvent>? events = null;
        string? rpSnapshot = null;

        lock (_coreLock)
        {
            if (_ctx == nint.Zero || !_isRunning) return;
            for (int i = 0; i < 32; i++)
            {
                if (!NativeCoreBindings.PollRaEvent(_ctx, out var ev)) break;
                events ??= [];
                events.Add(ev);
            }

            if ((_frameCounter % 120) == 0)
            {
                string rp = NativeCoreBindings.GetRichPresence(_ctx);
                if (!string.Equals(rp, _currentRichPresence, StringComparison.Ordinal))
                {
                    _currentRichPresence = rp;
                    rpSnapshot = rp;
                }
            }
        }

        if (rpSnapshot != null)
        {
            RaRichPresenceUpdated?.Invoke(rpSnapshot);
        }

        if (events == null) return;

        RaGameSessionInfo? session;
        string gameHash;
        lock (_raStateLock)
        {
            session = _activeRaSession;
            gameHash = _activeGameHash;
        }

        foreach (var ev in events)
        {
            var type = (StormRaEventType)ev.type;
            string fmt = ev.GetFormatted();
            switch (type)
            {
                case StormRaEventType.AchTriggered:
                {
                    var ach = session?.Achievements.FirstOrDefault(a => a.Id == (int)ev.id)
                        ?? new RaAchievementInfo((int)ev.id, NeogeoLoc.Format("CoreAchFallbackFmt", ev.id), string.Empty, 0, string.Empty, string.Empty, false, false);
                    bool hc = _hardcoreMode;
                    if (hc && ach.Flags != 3 && ach.Flags != 0) break;
                    bool alreadyEarned = hc ? ach.UnlockedHardcore : (ach.Unlocked || ach.UnlockedHardcore);
                    lock (_raStateLock)
                    {
                        _primedAchievements.Remove(ev.id);
                    }
                    RaChallengePrimedChanged?.Invoke(ev.id, ach.Title, false);
                    RaAchievementUnlocked?.Invoke(ach, hc);
                    if (!alreadyEarned)
                    {
                        _ = Task.Run(() => _raService.AwardAchievementAsync((int)ev.id, hc, gameHash));
                    }
                    break;
                }
                case StormRaEventType.AchPrimed:
                {
                    string title = session?.Achievements.FirstOrDefault(a => a.Id == (int)ev.id)?.Title ?? NeogeoLoc.Format("CoreChallengeFallbackFmt", ev.id);
                    lock (_raStateLock) _primedAchievements.Add(ev.id);
                    RaChallengePrimedChanged?.Invoke(ev.id, title, true);
                    break;
                }
                case StormRaEventType.AchUnprimed:
                case StormRaEventType.AchReset:
                {
                    string title = session?.Achievements.FirstOrDefault(a => a.Id == (int)ev.id)?.Title ?? NeogeoLoc.Format("CoreChallengeFallbackFmt", ev.id);
                    lock (_raStateLock) _primedAchievements.Remove(ev.id);
                    RaChallengePrimedChanged?.Invoke(ev.id, title, false);
                    break;
                }
                case StormRaEventType.AchMeasured:
                {
                    string title = session?.Achievements.FirstOrDefault(a => a.Id == (int)ev.id)?.Title ?? NeogeoLoc.Format("CoreAchFallbackFmt", ev.id);
                    lock (_raStateLock)
                    {
                        _measuredProgress[ev.id] = (ev.value, ev.target, fmt);
                    }
                    RaMeasuredProgressUpdated?.Invoke(ev.id, title, ev.value, ev.target, fmt);
                    break;
                }
                case StormRaEventType.LboardStarted:
                case StormRaEventType.LboardUpdated:
                case StormRaEventType.LboardCanceled:
                case StormRaEventType.LboardTriggered:
                {
                    string title = session?.Leaderboards.FirstOrDefault(l => l.Id == (int)ev.id)?.Title ?? NeogeoLoc.Format("CoreLbFallbackFmt", ev.id);
                    RaLeaderboardUpdated?.Invoke(ev.id, title, ev.value, fmt, type);
                    if (type == StormRaEventType.LboardTriggered && _hardcoreMode)
                    {
                        int score = ev.value;
                        uint lbId = ev.id;
                        _ = Task.Run(() => _raService.SubmitLeaderboardAsync((int)lbId, score, gameHash, true));
                    }
                    break;
                }
            }
        }
    }

    private void StartRaPingTimer()
    {
        StopRaPingTimer();
        _raPingTimer = new Timer(_ => _ = SendRaPingTickAsync(), null, TimeSpan.FromSeconds(5), TimeSpan.FromMinutes(2));
    }

    private void StopRaPingTimer()
    {
        _raPingTimer?.Dispose();
        _raPingTimer = null;
    }

    private Task SendRaPingTickAsync()
    {
        var raService = _raService;
        if (!_isRunning || raService == null || !raService.IsLoggedIn) return Task.CompletedTask;
        RaGameSessionInfo? session;
        string gameHash;
        lock (_raStateLock)
        {
            session = _activeRaSession;
            gameHash = _activeGameHash;
        }
        if (session == null || session.GameId <= 0) return Task.CompletedTask;

        string rp = string.Empty;
        lock (_coreLock)
        {
            if (_ctx != nint.Zero && _isRunning)
            {
                rp = NativeCoreBindings.GetRichPresence(_ctx);
                _currentRichPresence = rp;
            }
        }
        if (!string.IsNullOrEmpty(rp)) RaRichPresenceUpdated?.Invoke(rp);
        return raService.SendPingAsync(session.GameId, gameHash, rp, _hardcoreMode);
    }

    private void RefreshVideoInfoLocked()
    {
        if (_ctx == nint.Zero) return;
        int w = 0, h = 0;
        float fps = 0f;
        if (NativeCoreBindings.storm_neogeo_get_video_info(_ctx, &w, &h, &fps) == 0 && w > 0 && h > 0)
        {
            int upW = w, upH = h;
            NativeCoreBindings.storm_neogeo_get_upscaled_size(_ctx, &upW, &upH);
            if (upW > 0 && upH > 0) { w = upW; h = upH; }
            lock (_frameLock)
            {
                _frameWidth = w;
                _frameHeight = h;
                _targetFps = fps > 10f ? fps : (float)NominalGbaFps;
                _framePeriodTicks = (long)Math.Round(Stopwatch.Frequency / Math.Max(30.0, _targetFps));
                int bytes = w * h * 4;
                if (_frameBgra.Length != bytes)
                {
                    _frameBgra = new byte[bytes];
                    _prevFrameBgra = new byte[bytes];
                    _frameSeq = 0;
                }
                else if (_prevFrameBgra.Length != bytes)
                {
                    _prevFrameBgra = new byte[bytes];
                }
            }
        }
    }

    private void CopyFrameLocked()
    {
        if (_ctx == nint.Zero) return;
        int upW = 0, upH = 0;
        NativeCoreBindings.storm_neogeo_get_upscaled_size(_ctx, &upW, &upH);
        lock (_frameLock)
        {
            int w = upW > 0 ? upW : _frameWidth;
            int h = upH > 0 ? upH : _frameHeight;
            _frameWidth = w;
            _frameHeight = h;
            int need = w * h * 4;
            if (_frameBgra.Length == need)
            {
                if (_prevFrameBgra.Length != need)
                {
                    _prevFrameBgra = new byte[need];
                }
                if (_frameSeq > 0)
                {
                    (_prevFrameBgra, _frameBgra) = (_frameBgra, _prevFrameBgra);
                }
            }
            else
            {
                _frameBgra = new byte[need];
                _prevFrameBgra = new byte[need];
                _frameSeq = 0;
            }
            fixed (byte* dst = _frameBgra)
            {
                int outW = w, outH = h;
                NativeCoreBindings.storm_neogeo_copy_upscaled_frame(_ctx, (uint*)dst, w, (int)StormPixelFormat.Bgra8888, &outW, &outH);
            }
            if (_frameSeq == 0)
            {
                Buffer.BlockCopy(_frameBgra, 0, _prevFrameBgra, 0, need);
            }
            _frameSeq++;
            _lastFrameTicks = Stopwatch.GetTimestamp();
        }
    }

    private void FlushSramLocked()
    {
        if (_ctx == nint.Zero || string.IsNullOrWhiteSpace(_activeSramPath)) return;
        if (NativeCoreBindings.storm_neogeo_is_sram_dirty(_ctx) != 0 || !_sramLoaded)
        {
            Directory.CreateDirectory(StormNeogeoPaths.SavesDirectory);
            if (NativeCoreBindings.storm_neogeo_save_sram_file(_ctx, _activeSramPath) == 0)
            {
                _sramLoaded = true;
            }
        }
    }

    private void TryAutoApplyAdjacentPatchLocked(string romPath)
    {
        string dir = Path.GetDirectoryName(romPath) ?? string.Empty;
        string stem = Path.GetFileNameWithoutExtension(romPath);
        string[] exts = [".bps", ".ups", ".ips"];
        foreach (string ext in exts)
        {
            string candidate = Path.Combine(dir, stem + ext);
            if (File.Exists(candidate))
            {
                NativeCoreBindings.storm_neogeo_apply_patch_file(_ctx, candidate);
                return;
            }
        }
    }

    public void Dispose()
    {
        Stop();
        _audioOut.Dispose();
        lock (_coreLock)
        {
            if (_ctx != nint.Zero)
            {
                NativeCoreBindings.storm_neogeo_destroy(_ctx);
                _ctx = nint.Zero;
            }
        }
    }
}
