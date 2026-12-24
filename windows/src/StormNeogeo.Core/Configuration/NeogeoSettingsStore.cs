// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using System.Text.Json;
using System.Text.Json.Serialization;
using System.Text.RegularExpressions;
using StormNeogeo.Core.Native;
using StormNeogeo.Core.Paths;

namespace StormNeogeo.Core.Configuration;

public enum GbConsoleSkin
{
    None = 0,
    DmgClassicGray = 1,
    DmgPlayItLoudBlack = 2,
    DmgPlayItLoudRed = 3,
    DmgPlayItLoudYellow = 4,
    DmgPlayItLoudGreen = 5,
    DmgClearSkeleton = 6,
    PocketSilver = 7,
    PocketIceBlue = 8,
    PocketExtremeGreen = 9,
    GameBoyLightGold = 10,
    SuperGameBoyFrame = 11,
    StormAuroraGb = 12,
}

public enum GbcConsoleSkin
{
    None = 0,
    AtomicPurple = 1,
    Berry = 2,
    Teal = 3,
    Kiwi = 4,
    Dandelion = 5,
    Grape = 6,
    MidnightBlue = 7,
    ClearIce = 8,
    ClearGreen = 9,
    PokemonPikachu = 10,
    PokemonGoldSilver = 11,
    StormAuroraGbc = 12,
}

public enum GbaConsoleSkin
{
    None = 0,
    GbaIndigo = 1,
    GbaGlacier = 2,
    GbaArcticWhite = 3,
    GbaSpiceOrange = 4,
    GbaFuchsia = 5,
    GbaMidnightBlue = 6,
    GbaSpCobalt = 7,
    GbaSpOnyx = 8,
    GbaSpPlatinum = 9,
    GbaSpFlameRed = 10,
    GbaSpPearlBlue = 11,
    GbaSpNesClassic = 12,
    GbaSpZeldaGold = 13,
    GbmFamicom = 14,
    GbmSilver = 15,
    StormAuroraGba = 16,
}

public enum PokemonMiniConsoleSkin
{
    None = 0,
    WooperBlue = 1,
    ChikoritaGreen = 2,
    SmoochumPurple = 3,
    StormAurora = 4,
    SmoochumPink = 5,
    PichuGold = 6,
    TogepiPearl = 7,
    ClearIndigo = 8,
    MidnightCarbon = 9,
    StormCyberNeon = 10,
    StormObsidianGold = 11,
}

public enum OverlayBezelStyle
{
    None = 0,
    MinimalFrame = 1,
    ClassicBezel = 2,
    GlassDeck = 3,
    RetroPlastic = 4,
    StormNeonDeck = 5,
    CyberGrid = 6,
    PocketMono = 7,
}

public enum SystemBezelTheme
{
    None = 0,
    HardwareArt = 1,
    ClassicCartridge = 2,
    SuperBorder = 3,
    CyberArcade = 4,
    MuseumDark = 5,
    RetroMagazine = 6,
    CustomPng = 7,
}

public enum OverlayButtonStyle
{
    DmgMagenta = 0,
    GbcAtomicPurple = 1,
    GbaIndigo = 2,
    GbaGlacier = 3,
    GbaSpCobalt = 4,
    GbmFamicom = 5,
    StormNeon = 6,
    MatteDark = 7,
    CrystalGlass = 8,
    Cyberpunk = 9,
    Sakura = 10,
    PmWooperBlue = 11,
    PmChikoritaLeaf = 12,
    PocketMinimalBlack = 13,
    PocketSmokedGlass = 14,
    GbsStudioCyan = 15,
}

public enum NeogeoScaleMode
{
    AspectFit = 0,
    IntegerPixelPerfect = 1,
    StretchFill = 2,
}

public sealed class ScreenRectSettings
{
    public bool UseCustom { get; set; } = false;
    // 0 = Inside 3D Skin, 1 = Max Aspect Fit, 2 = Fullscreen 100% Stretch, 3 = Integer Pixel-Perfect, 4 = Free Custom
    public int ScreenPreset { get; set; } = 0;
    public bool HideSkinInFullscreen { get; set; } = true;
    public float CenterX { get; set; } = 0.50f;
    public float CenterY { get; set; } = 0.46f;
    public float WidthFraction { get; set; } = 0.84f;
    public float HeightFraction { get; set; } = 0.80f;
    public int RotationDeg { get; set; } = 0; // 0, 90, 180, 270
}

public sealed class SystemOverlayProfile
{
    public OverlayBezelStyle OverlayLayout { get; set; } = OverlayBezelStyle.GlassDeck;
    public OverlayButtonStyle ButtonStyle { get; set; } = OverlayButtonStyle.StormNeon;
    public StormVideoFilter LcdFilter { get; set; } = StormVideoFilter.LcdGrid;
    public string RetroArchShaderPath { get; set; } = string.Empty;
    public float Opacity { get; set; } = 0.88f;
    public float Scale { get; set; } = 1.0f;
    public bool ShowControlsDeck { get; set; } = true;
    public bool ShowLR { get; set; } = false;
    public bool SeparateABButtons { get; set; } = false;
    public int AbSpacingPercent { get; set; } = 128; // 95..200%
    public bool ShowTurboButtons { get; set; } = false;
    public int LeftControlMode { get; set; } = 0; // 0=D-Pad, 1=Virtual Stick, 2=Invisible Floating Stick
    public SystemBezelTheme BezelTheme { get; set; } = SystemBezelTheme.None;
    public string CustomBezelPath { get; set; } = string.Empty;
    public int BezelDimmingPercent { get; set; } = 100;
    public ScreenRectSettings ScreenRect { get; set; } = new();
}

public sealed class NeogeoAppSettings
{
    // Appearance & Window
    public string Theme { get; set; } = "STORM MIDNIGHT";
    public string AccentName { get; set; } = "DefaultThemeAccent";
    public string TypographyName { get; set; } = "Inter";
    public string Language { get; set; } = "ru";
    public double UiScaleFactor { get; set; } = 0.0;
    public double WindowWidth { get; set; } = 1320;
    public double WindowHeight { get; set; } = 840;
    public bool WindowMaximized { get; set; } = false;
    public bool UiTactileAudioEnabled { get; set; } = true;
    public bool MinimizeToTrayOnClose { get; set; } = true;
    public bool AutoCheckUpdates { get; set; } = true;
    public string DefaultUpdateSource { get; set; } = "ask";
    [JsonIgnore]
    public int DefaultUpdateSourceSetting
    {
        get => string.Equals(DefaultUpdateSource, "github", StringComparison.OrdinalIgnoreCase)
            ? 2
            : (string.Equals(DefaultUpdateSource, "ask", StringComparison.OrdinalIgnoreCase) ? 0 : 1);
        set => DefaultUpdateSource = value switch
        {
            0 => "ask",
            2 => "github",
            _ => "storm",
        };
    }
    public bool AutoCheckGameUpdates { get; set; } = true;
    public string SkippedUpdateVersion { get; set; } = string.Empty;
    public bool Show3DBootSplash { get; set; } = false;
    public bool AutoFetchCovers { get; set; } = false;

    // Separate Cover & Badge toggles (Covers OFF by default; Badges ON by default, matching STORM NEOGEO!)
    public bool ShowLibretroCovers { get; set; } = true;
    public bool ShowRaCovers { get; set; } = false;
    public bool ShowPlatformBadge { get; set; } = false;
    public bool ShowRegionBadge { get; set; } = true;
    public bool ShowHardwareBadges { get; set; } = true;
    public bool ShowRaBadge { get; set; } = true;
    public int UiBadgeDefaultsVersion { get; set; } = 0;
    public string UpdateChannel { get; set; } = "stable";
    public bool SgwDirectPlayEnabled { get; set; } = false;

    // Hardware Optimization Profile (Old & New PCs)
    public StormOptimizationProfile OptimizationProfile { get; set; } = StormOptimizationProfile.Balanced;

    // Network & Local Multiplayer (Link Cable, Wireless RFU, IR, Dolphin JoyBus, GB Printer)
    public string MultiplayerRoomName { get; set; } = "STORM NEOGEO Room";
    public int MultiplayerPort { get; set; } = 54320;
    public string MultiplayerLastHostIp { get; set; } = "192.168.1.2";
    public string DolphinIp { get; set; } = "127.0.0.1";
    public int DolphinDataPort { get; set; } = 54970;
    public int DolphinClockPort { get; set; } = 49420;

    // Emulation Engine (Unified STORM CORE & STORM COMPILER pipeline)
    public bool EnableStormCompiler { get; set; } = true;
    public int StormCompilerMode { get; set; } = 4; // 0=Compatibility, 1=Balanced, 2=Performance, 3=Ultra, 4=Auto
    public StormCoreBackend PreferredCoreGb { get; set; } = StormCoreBackend.Geolith;
    public StormCoreBackend PreferredCoreGbc { get; set; } = StormCoreBackend.Geolith;
    public StormCoreBackend PreferredCoreGba { get; set; } = StormCoreBackend.Geolith;
    public StormGbModel GbModel { get; set; } = StormGbModel.Auto;
    public bool SgbBorders { get; set; } = true;
    public bool SkipBiosIntro { get; set; } = true;
    public int RunAheadFrames { get; set; } = 0;
    public bool RewindEnabled { get; set; } = true;
    public int RewindBufferMb { get; set; } = 16;
    public int RewindInterval { get; set; } = 1;
    public float RewindSpeedMultiplier { get; set; } = 1.0f;
    public float FastForwardMultiplier { get; set; } = 3.0f;
    public int ActiveVirtualPort { get; set; } = 1;
    public int Player1GamepadIndex { get; set; } = 0;
    public int Player2GamepadIndex { get; set; } = 1;
    public int GamepadDeadzonePercent { get; set; } = 25;
    public bool ShowTouchControls { get; set; } = true;
    public bool HideTouchOnGamepad { get; set; } = true;
    public string FastForwardMode { get; set; } = "toggle"; // "toggle" | "hold"
    public bool ScreenViewLocked { get; set; } = false;

    // BIOS Files
    public string BiosGbPath { get; set; } = string.Empty;
    public string BiosGbcPath { get; set; } = string.Empty;
    public string BiosGbaPath { get; set; } = string.Empty;
    public string BiosSgbPath { get; set; } = string.Empty;
    public string BiosMinPath { get; set; } = string.Empty;
    public int PokeminiPaletteIndex { get; set; } = 0;

    // Video & Color
    public int GraphicsBackend { get; set; } = 1; // 0=OpenGL, 1=Vulkan (default with safe OpenGL fallback)
    public StormColorCorrectionMode ColorCorrectionMode { get; set; } = StormColorCorrectionMode.Disabled;
    public int DmgPaletteIndex { get; set; } = 0;
    public uint[] CustomDmgPalette { get; set; } = [0x9BBC0F, 0x8BAC0F, 0x306230, 0x0F380F];
    public int LcdGhosting { get; set; } = 15;
    public StormVideoFilter VideoFilter { get; set; } = StormVideoFilter.LcdGrid;
    public int FsrSharpness { get; set; } = 65;
    public int FsrQualityMode { get; set; } = 1; // 0=Ultra Quality 3.0x, 1=Quality 2.5x, 2=Balanced 2.0x, 3=Performance 1.5x
    public bool FrameGeneration { get; set; } = false;
    public int Depth3dMode { get; set; } = 0; // 0=Off, 1=Parallax, 2=Anaglyph, 3=SBS XR/VR
    public int Depth3dStrength { get; set; } = 50; // 25, 50, 75, 100
    public NeogeoScaleMode ScaleMode { get; set; } = NeogeoScaleMode.AspectFit;
    public int ResolutionScale { get; set; } = 1; // 1..4x internal upscaling
    public StormUpscaleMode UpscaleMode { get; set; } = StormUpscaleMode.None;
    public int CpuOverclockPct { get; set; } = 100; // 50..400%
    public int FrameSkip { get; set; } = 0; // 0..4
    public bool ShowFpsOverlay { get; set; } = false;

    // Audio & 6-Channel Mixer
    public StormAudioHighpassMode AudioHighpassMode { get; set; } = StormAudioHighpassMode.Accurate;
    public StormAudioInterpMode AudioInterpMode { get; set; } = StormAudioInterpMode.Hermite;
    public float MasterVolume { get; set; } = 1.0f;
    public float[] ChannelVolumes { get; set; } = [1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f];
    public bool DynamicRateControl { get; set; } = true;
    public float DrcMaxSkew { get; set; } = 0.005f;
    public bool AudioMuted { get; set; } = false;
    public int AudioStereoPanorama { get; set; } = 0;
    public string TvCalibrationMode { get; set; } = "off";
    public bool TvCalibrationAsBackground { get; set; } = false;
    public bool MuteAudioOnFastForward { get; set; } = false;

    // Independent Per-System 3D Console Skins (OFF by default)
    public bool ConsoleSkinEnabled { get; set; } = false;
    public GbConsoleSkin GbConsoleSkin { get; set; } = GbConsoleSkin.DmgClassicGray;
    public GbcConsoleSkin GbcConsoleSkin { get; set; } = GbcConsoleSkin.AtomicPurple;
    public GbaConsoleSkin GbaConsoleSkin { get; set; } = GbaConsoleSkin.GbaIndigo;
    public PokemonMiniConsoleSkin PokemonMiniConsoleSkin { get; set; } = PokemonMiniConsoleSkin.WooperBlue;
    public bool SkinNightDimming { get; set; } = false;

    // Independent Per-System Overlay Profiles
    public SystemOverlayProfile GbOverlayProfile { get; set; } = new()
    {
        OverlayLayout = OverlayBezelStyle.ClassicBezel,
        ButtonStyle = OverlayButtonStyle.DmgMagenta,
        LcdFilter = StormVideoFilter.Nearest,
        Opacity = 0.90f,
        Scale = 1.0f,
        ShowControlsDeck = true,
        ShowLR = false,
    };

    public SystemOverlayProfile GbcOverlayProfile { get; set; } = new()
    {
        OverlayLayout = OverlayBezelStyle.GlassDeck,
        ButtonStyle = OverlayButtonStyle.GbcAtomicPurple,
        LcdFilter = StormVideoFilter.Nearest,
        Opacity = 0.90f,
        Scale = 1.0f,
        ShowControlsDeck = true,
        ShowLR = false,
    };

    public SystemOverlayProfile GbaOverlayProfile { get; set; } = new()
    {
        OverlayLayout = OverlayBezelStyle.StormNeonDeck,
        ButtonStyle = OverlayButtonStyle.GbaIndigo,
        LcdFilter = StormVideoFilter.Nearest,
        Opacity = 0.90f,
        Scale = 1.0f,
        ShowControlsDeck = true,
        ShowLR = true,
    };

    public SystemOverlayProfile PokemonMiniOverlayProfile { get; set; } = new()
    {
        OverlayLayout = OverlayBezelStyle.PocketMono,
        ButtonStyle = OverlayButtonStyle.PmWooperBlue,
        LcdFilter = StormVideoFilter.Nearest,
        Opacity = 0.92f,
        Scale = 1.0f,
        ShowControlsDeck = true,
        ShowLR = false,
    };

    // Peripherals, Turbo & Right Stick
    public int SolarLuxLevel { get; set; } = 5;
    public bool UseHostRtc { get; set; } = true;
    public bool RumbleToXInput { get; set; } = true;
    public float GyroSensitivity { get; set; } = 1.0f;
    public int TurboRateHz { get; set; } = 15; // 5..30 Hz
    public bool XInputXYAsTurbo { get; set; } = true;
    public string RightStickLeftAction { get; set; } = "Rewind";
    public string RightStickRightAction { get; set; } = "FastForward";
    public string RightStickUpAction { get; set; } = "None";
    public string RightStickDownAction { get; set; } = "None";

    // Keyboard Mappings (Avalonia Key enum string names)
    public Dictionary<string, string> KeyBindings { get; set; } = new()
    {
        ["Up"] = "Up",
        ["Down"] = "Down",
        ["Left"] = "Left",
        ["Right"] = "Right",
        ["A"] = "X",
        ["B"] = "Z",
        ["L"] = "A",
        ["R"] = "S",
        ["TurboA"] = "V",
        ["TurboB"] = "B",
        ["TurboL"] = "Q",
        ["TurboR"] = "E",
        ["Start"] = "Return",
        ["Select"] = "Back",
        ["C"] = "C",
        ["Power"] = "Enter",
        ["Shake"] = "Space",
        ["FastForward"] = "Space",
        ["HoldFastForward"] = "Tab",
        ["OpenMenu"] = "F1",
        ["ToggleTouchControls"] = "F2",
        ["LockScreenView"] = "F3",
        ["Rewind"] = "R",
        ["QuickSave"] = "F5",
        ["QuickLoad"] = "F8",
        ["SlowMotion"] = "F4",
        ["FrameAdvance"] = "F10",
        ["SlotPrev"] = "F6",
        ["SlotNext"] = "F7",
        ["LockRotation"] = "F11",
        ["CycleLayout"] = "L",
    };

    public Dictionary<string, string> Player2KeyBindings { get; set; } = new()
    {
        ["Up"] = "I",
        ["Down"] = "K",
        ["Left"] = "J",
        ["Right"] = "L",
        ["A"] = "O",
        ["B"] = "U",
        ["L"] = "D7",
        ["R"] = "D9",
        ["Start"] = "P",
        ["Select"] = "Y",
    };

    // RetroAchievements
    public string RetroAchievementsUsername { get; set; } = string.Empty;
    public string RetroAchievementsToken { get; set; } = string.Empty;
    public bool RetroAchievementsHardcoreMode { get; set; } = false;
    public bool RetroAchievementsEnabled { get; set; } = true;
    public bool RetroAchievementsRichPresence { get; set; } = true;
    public bool RetroAchievementsEncoreMode { get; set; } = false;
    public bool RetroAchievementsUnofficial { get; set; } = false;
    public bool RetroAchievementsNotifications { get; set; } = true;
    public bool RetroAchievementsLeaderboards { get; set; } = true;
    public bool RetroAchievementsShowLeaderboardPopups { get; set; } = true;
    public bool RetroAchievementsProgressIndicators { get; set; } = true;
    public bool RetroAchievementsChallengeIndicators { get; set; } = true;
    public int RetroAchievementsPoints { get; set; } = 0;
    public int RetroAchievementsSoftcorePoints { get; set; } = 0;
    public int RetroAchievementsRank { get; set; } = 0;

    // Library
    public List<string> RomDirectories { get; set; } = [];
    public List<string> FavoriteRoms { get; set; } = [];
    public List<string> RecentRoms { get; set; } = [];

    public SystemOverlayProfile GetOverlayProfileForPlatform(StormPlatform platform) => platform switch
    {
        StormPlatform.NeoGeoMvs or StormPlatform.NeoGeoAes => GbOverlayProfile,
        StormPlatform.NeoGeoCd => GbcOverlayProfile,
        StormPlatform.Ngpc => PokemonMiniOverlayProfile,
        _ => GbaOverlayProfile,
    };
}

public sealed class NeogeoRomRecord
{
    public string FilePath { get; set; } = string.Empty;
    public string FileName { get; set; } = string.Empty;
    public StormPlatform Platform { get; set; } = StormPlatform.Ngp;
    public string Title { get; set; } = string.Empty;
    public string GameCode { get; set; } = string.Empty;
    public string Maker { get; set; } = string.Empty;
    public string Region { get; set; } = "WW";
    public uint Crc32 { get; set; }
    public string Md5 { get; set; } = string.Empty;
    public uint RomSize { get; set; }
    public StormHwFlags HardwareFlags { get; set; } = StormHwFlags.None;
    public string ActiveCoreHint { get; set; } = string.Empty;
    public string RaHash { get; set; } = string.Empty;
    public int RaGameId { get; set; }
    public string? CoverLocalPath { get; set; }
    public bool IsFavorite { get; set; }
    public int PlayCount { get; set; }
    public long PlayTimeSeconds { get; set; }
    public DateTime? LastPlayedUtc { get; set; }
    public bool IsCloudSgw { get; set; }
    public int SgwGameId { get; set; }
    public int SgwReleaseId { get; set; }
    public string SgwDownloadUrl { get; set; } = string.Empty;
    public List<string> SgwFallbackUrls { get; set; } = [];
    public string SgwCoverUrl { get; set; } = string.Empty;

    [JsonIgnore]
    public string Crc32Hex => $"{Crc32:X8}";

    [JsonIgnore]
    public string PlatformShortName => Platform.GetDisplayName();

    [JsonIgnore]
    public string RegionBadgeCode => (Region ?? string.Empty).Trim().ToUpperInvariant() switch
    {
        "USA" or "US" or "U" => "USA",
        "EUROPE" or "EUR" or "EU" or "E" => "EUR",
        "JAPAN" or "JPN" or "JP" or "J" => "JPN",
        "RUSSIA" or "RUS" or "RU" or "R" => "RUS",
        "KOREA" or "KOR" or "KR" => "KOR",
        "CHINA" or "CHN" or "CN" => "CHN",
        "GERMANY" or "GER" or "DE" => "GER",
        "FRANCE" or "FRA" or "FR" => "FRA",
        "ITALY" or "ITA" or "IT" => "ITA",
        "SPAIN" or "SPA" or "ES" => "SPA",
        "AUSTRALIA" or "AUS" or "AU" => "AUS",
        "TAIWAN" or "TWN" or "TW" => "TWN",
        _ => "WW",
    };

    private static readonly Regex s_yearTagRegex = new(@"\s*[\(\[]\s*(?:19|20)\d{2}\b.*", RegexOptions.Compiled);
    private static readonly Regex s_metaTagRegex = new(@"\s*[\(\[].*", RegexOptions.Compiled);

    public string GetDisplayTitle()
    {
        string fileTitle = Path.GetFileNameWithoutExtension(FileName);
        if (!string.IsNullOrWhiteSpace(fileTitle)) return fileTitle;
        return !string.IsNullOrWhiteSpace(Title) ? Title : GameCode;
    }

    public string GetCleanTitleBeforeYear()
    {
        string raw = GetDisplayTitle();
        if (string.IsNullOrWhiteSpace(raw)) return raw;

        string cleaned = s_yearTagRegex.IsMatch(raw)
            ? s_yearTagRegex.Replace(raw, string.Empty)
            : s_metaTagRegex.Replace(raw, string.Empty);

        cleaned = cleaned.Trim().TrimEnd('-', '_').Trim();
        return string.IsNullOrWhiteSpace(cleaned) ? raw : cleaned;
    }
}

public sealed class NeogeoCheatEntry
{
    public string Name { get; set; } = string.Empty;
    public string Code { get; set; } = string.Empty;
    public bool Enabled { get; set; } = true;
}

public sealed class RetroAchievementsQueueItem
{
    public string ItemType { get; set; } = "achievement"; // "achievement" | "leaderboard"
    public int AchievementId { get; set; }
    public int LeaderboardId { get; set; }
    public int Score { get; set; }
    public bool Hardcore { get; set; }
    public string GameHash { get; set; } = string.Empty;
    public string Username { get; set; } = string.Empty;
    public DateTime TimestampUtc { get; set; } = DateTime.UtcNow;
}

[JsonSourceGenerationOptions(WriteIndented = true)]
[JsonSerializable(typeof(NeogeoAppSettings))]
[JsonSerializable(typeof(SystemOverlayProfile))]
[JsonSerializable(typeof(ScreenRectSettings))]
[JsonSerializable(typeof(PokemonMiniConsoleSkin))]
[JsonSerializable(typeof(OverlayButtonStyle))]
[JsonSerializable(typeof(List<NeogeoRomRecord>))]
[JsonSerializable(typeof(List<NeogeoCheatEntry>))]
[JsonSerializable(typeof(List<RetroAchievementsQueueItem>))]
internal partial class NeogeoJsonContext : JsonSerializerContext
{
}

public static class NeogeoSettingsStore
{
    public static NeogeoAppSettings Load()
    {
        StormNeogeoPaths.EnsureDirectories();
        StormNeogeoPaths.EnsureBundledBiosExtracted();
        string path = StormNeogeoPaths.SettingsFilePath;
        if (File.Exists(path))
        {
            try
            {
                string json = File.ReadAllText(path);
                var loaded = JsonSerializer.Deserialize(json, NeogeoJsonContext.Default.NeogeoAppSettings);
                if (loaded != null)
                {
                    Normalize(loaded);
                    bool seededBios = SeedBundledBiosIfEmpty(loaded);
                    MigrateBadgeDefaultsIfNeeded(loaded);
                    if (seededBios)
                    {
                        Save(loaded);
                    }
                    return loaded;
                }
            }
            catch (Exception ex)
            {
                Console.Error.WriteLine($"[NeogeoSettingsStore] Notice: Failed reading settings.json: {ex.Message}");
            }
        }

        var fresh = new NeogeoAppSettings();
        Normalize(fresh);
        SeedBundledBiosIfEmpty(fresh);
        MigrateBadgeDefaultsIfNeeded(fresh);
        return fresh;
    }

    public static bool SeedBundledBiosIfEmpty(NeogeoAppSettings settings)
    {
        StormNeogeoPaths.EnsureBundledBiosExtracted();
        bool changed = false;

        string? WireIfEmpty(string current, params string[] candidates)
        {
            if (!string.IsNullOrWhiteSpace(current)) return null;
            string? resolved = StormNeogeoPaths.ResolveBundledBiosPath(candidates);
            if (!string.IsNullOrWhiteSpace(resolved))
            {
                changed = true;
                return resolved;
            }
            return null;
        }

        if (WireIfEmpty(settings.BiosGbPath, "gb_bios.bin") is { } gb) settings.BiosGbPath = gb;
        if (WireIfEmpty(settings.BiosGbcPath, "gbc_bios.bin") is { } gbc) settings.BiosGbcPath = gbc;
        if (WireIfEmpty(settings.BiosGbaPath, "gba_bios.bin") is { } gba) settings.BiosGbaPath = gba;
        if (WireIfEmpty(settings.BiosSgbPath, "sgb_bios.bin", "sgb2_bios.bin", "sgb1.boot.rom", "sgb2.boot.rom") is { } sgb) settings.BiosSgbPath = sgb;
        if (WireIfEmpty(settings.BiosMinPath, "bios.min") is { } min) settings.BiosMinPath = min;

        return changed;
    }

    private static void MigrateBadgeDefaultsIfNeeded(NeogeoAppSettings settings)
    {
        bool changed = false;
        if (settings.UiBadgeDefaultsVersion < 2)
        {
            settings.ShowPlatformBadge = false;
            settings.ShowRegionBadge = true;
            settings.ShowHardwareBadges = true;
            settings.ShowRaBadge = true;
            settings.UiBadgeDefaultsVersion = 2;
            changed = true;
        }
        if (settings.UiBadgeDefaultsVersion < 3)
        {
            if (settings.GbOverlayProfile != null) settings.GbOverlayProfile.ShowTurboButtons = false;
            if (settings.GbcOverlayProfile != null) settings.GbcOverlayProfile.ShowTurboButtons = false;
            if (settings.GbaOverlayProfile != null) settings.GbaOverlayProfile.ShowTurboButtons = false;
            if (settings.PokemonMiniOverlayProfile != null) settings.PokemonMiniOverlayProfile.ShowTurboButtons = false;
            settings.UiBadgeDefaultsVersion = 3;
            changed = true;
        }
        if (changed) Save(settings);
    }

    public static void Save(NeogeoAppSettings settings)
    {
        try
        {
            Normalize(settings);
            StormNeogeoPaths.EnsureDirectories();
            string json = JsonSerializer.Serialize(settings, NeogeoJsonContext.Default.NeogeoAppSettings);
            File.WriteAllText(StormNeogeoPaths.SettingsFilePath, json);
        }
        catch (Exception ex)
        {
            Console.Error.WriteLine($"[NeogeoSettingsStore] Warning: Failed saving settings.json: {ex.Message}");
        }
    }

    private static void Normalize(NeogeoAppSettings s)
    {
        if (s.CustomDmgPalette == null || s.CustomDmgPalette.Length != 4)
        {
            s.CustomDmgPalette = [0x9BBC0F, 0x8BAC0F, 0x306230, 0x0F380F];
        }
        if (s.ChannelVolumes == null || s.ChannelVolumes.Length != 6)
        {
            s.ChannelVolumes = [1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f];
        }
        s.GbOverlayProfile ??= new SystemOverlayProfile { ButtonStyle = OverlayButtonStyle.DmgMagenta, ShowLR = false };
        s.GbcOverlayProfile ??= new SystemOverlayProfile { ButtonStyle = OverlayButtonStyle.GbcAtomicPurple, ShowLR = false };
        s.GbaOverlayProfile ??= new SystemOverlayProfile { ButtonStyle = OverlayButtonStyle.GbaIndigo, ShowLR = true };
        s.PokemonMiniOverlayProfile ??= new SystemOverlayProfile { OverlayLayout = OverlayBezelStyle.PocketMono, ButtonStyle = OverlayButtonStyle.PmWooperBlue, ShowLR = false };
        s.GbOverlayProfile.ScreenRect ??= new ScreenRectSettings();
        s.GbcOverlayProfile.ScreenRect ??= new ScreenRectSettings();
        s.GbaOverlayProfile.ScreenRect ??= new ScreenRectSettings();
        s.PokemonMiniOverlayProfile.ScreenRect ??= new ScreenRectSettings();
        s.GraphicsBackend = Math.Clamp(s.GraphicsBackend, 0, 1);
        s.PokeminiPaletteIndex = Math.Clamp(s.PokeminiPaletteIndex, 0, 13);
        s.ResolutionScale = Math.Clamp(s.ResolutionScale, 1, 4);
        s.FsrSharpness = Math.Clamp(s.FsrSharpness, 0, 100);
        s.FsrQualityMode = Math.Clamp(s.FsrQualityMode, 0, 3);
        s.Depth3dMode = Math.Clamp(s.Depth3dMode, 0, 3);
        s.Depth3dStrength = s.Depth3dStrength <= 37 ? 25 : s.Depth3dStrength <= 62 ? 50 : s.Depth3dStrength <= 87 ? 75 : 100;
        s.CpuOverclockPct = Math.Clamp(s.CpuOverclockPct, 50, 400);
        s.FrameSkip = Math.Clamp(s.FrameSkip, 0, 4);
        s.StormCompilerMode = s.EnableStormCompiler ? Math.Clamp(s.StormCompilerMode, 0, 4) : 0;
        s.KeyBindings ??= new Dictionary<string, string>();
        s.KeyBindings.TryAdd("C", "C");
        s.KeyBindings.TryAdd("Power", "Enter");
        s.KeyBindings.TryAdd("Shake", "Space");
        s.KeyBindings.TryAdd("TurboA", "V");
        s.KeyBindings.TryAdd("TurboB", "B");
        s.KeyBindings.TryAdd("TurboL", "Q");
        s.KeyBindings.TryAdd("TurboR", "E");
        s.KeyBindings.TryAdd("SlowMotion", "F4");
        s.KeyBindings.TryAdd("FrameAdvance", "F10");
        s.KeyBindings.TryAdd("SlotPrev", "F6");
        s.KeyBindings.TryAdd("SlotNext", "F7");
        s.KeyBindings.TryAdd("LockRotation", "F11");
        s.KeyBindings.TryAdd("CycleLayout", "L");
        s.Player2KeyBindings ??= new Dictionary<string, string>();
        s.Player2KeyBindings.TryAdd("Up", "I");
        s.Player2KeyBindings.TryAdd("Down", "K");
        s.Player2KeyBindings.TryAdd("Left", "J");
        s.Player2KeyBindings.TryAdd("Right", "L");
        s.Player2KeyBindings.TryAdd("A", "O");
        s.Player2KeyBindings.TryAdd("B", "U");
        s.Player2KeyBindings.TryAdd("L", "D7");
        s.Player2KeyBindings.TryAdd("R", "D9");
        s.Player2KeyBindings.TryAdd("Start", "P");
        s.Player2KeyBindings.TryAdd("Select", "Y");
        s.ShowPlatformBadge = false;
        s.UpdateChannel = "stable";
        s.RewindSpeedMultiplier = Math.Clamp(s.RewindSpeedMultiplier <= 0f ? 1.0f : s.RewindSpeedMultiplier, 0.5f, 4.0f);
        s.ActiveVirtualPort = Math.Clamp(s.ActiveVirtualPort, 1, 2);
        s.Player1GamepadIndex = Math.Clamp(s.Player1GamepadIndex, 0, 3);
        s.Player2GamepadIndex = Math.Clamp(s.Player2GamepadIndex, 0, 3);
        s.TurboRateHz = Math.Clamp(s.TurboRateHz, 5, 30);
        if (string.IsNullOrWhiteSpace(s.RightStickLeftAction)) s.RightStickLeftAction = "Rewind";
        if (string.IsNullOrWhiteSpace(s.RightStickRightAction)) s.RightStickRightAction = "FastForward";
        if (string.IsNullOrWhiteSpace(s.RightStickUpAction)) s.RightStickUpAction = "None";
        if (string.IsNullOrWhiteSpace(s.RightStickDownAction)) s.RightStickDownAction = "None";
        s.AudioStereoPanorama = Math.Clamp(s.AudioStereoPanorama, 0, 12);
        s.TvCalibrationMode = string.IsNullOrWhiteSpace(s.TvCalibrationMode) ? "off" : s.TvCalibrationMode.Trim().ToLowerInvariant();
        s.RomDirectories ??= [];
        s.FavoriteRoms ??= [];
        s.RecentRoms ??= [];
        s.DefaultUpdateSource = string.Equals(s.DefaultUpdateSource, "github", StringComparison.OrdinalIgnoreCase)
            ? "github"
            : (string.Equals(s.DefaultUpdateSource, "ask", StringComparison.OrdinalIgnoreCase) ? "ask" : "storm");
    }
}
