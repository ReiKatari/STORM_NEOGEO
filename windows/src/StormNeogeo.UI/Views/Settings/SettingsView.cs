// Copyright (c) 2026 STORM TEAM. All rights reserved.

// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using System.Diagnostics;
using Avalonia;
using Avalonia.Controls;
using Avalonia.Controls.Primitives;
using Avalonia.Input;
using Avalonia.Input.Platform;
using Avalonia.Layout;
using Avalonia.Media;
using Avalonia.Platform.Storage;
using Avalonia.Threading;
using Storm.AuroraFluid.Kit.Controls;
using Storm.AuroraFluid.Kit.Icons;
using Storm.AuroraFluid.Kit.Services;
using Storm.AuroraFluid.Kit.Themes;
using StormNeogeo.Core.Configuration;
using StormNeogeo.Core.Engine;
using StormNeogeo.Core.Localization;
using StormNeogeo.Core.Native;
using StormNeogeo.Core.Paths;
using StormNeogeo.UI.Common;
using StormNeogeo.UI.Views.Emulation;

namespace StormNeogeo.UI.Views.Settings;

/// <summary>
/// Full Settings View covering Unified Core (BIOS + ROM Folders + Run-Ahead + Rewind),
/// Video (7-mode Color Correction + 28 DMG Palettes + Neo Geo Pocket Color Palettes + SGB Borders + LCD Ghosting + Filters),
/// Audio (48kHz + High-Pass + Hermite + DRC + 6-Channel Mixer),
/// Per-System 3D Skins & Overlays, Input (Keyboard with theme-aware 3D keycaps + XInput),
/// RetroAchievements, and 9 STORM Themes / 13 Accents / 10 Fonts / 11 Languages / Dual-Mirror Updater.
/// </summary>
public class SettingsView : Grid
{
    private readonly AuroraSearchBox _searchBox;
    private readonly ScrollViewer _tabsScroll;
    private readonly StackPanel _tabsRail;
    private readonly AuroraGlassCard _glassCard;
    private readonly ContentControl _contentPresenter;
    private readonly TextBlock _savedFeedbackText;
    private readonly TextBlock _savePillLabel;
    private readonly DispatcherTimer _saveDebounceTimer;
    private readonly List<(int Index, AuroraIconKind Icon, string Title, Border Button)> _tabButtons = [];

    private int _activeTabIndex;
    private string _filterQuery = string.Empty;
    private string? _listeningActionKey;
    private int _activeBindingPlayer = 1;
    private bool _pendingDebouncedBanner;
    private bool _isCompactLayout;
    private bool _isWideInputCols = true;
    private string _lastRefreshSignature = string.Empty;
    private UniformGrid? _inputBindingsGrid;

    private StormLinkMode _mpSelectedMode = StormLinkMode.LanHost;
    private readonly List<NeogeoLanRoomInfo> _discoveredRooms = [];
    private string _mpFeedback = string.Empty;
    private bool _pendingHardcoreConfirm;
    private bool _fsr3BlockedNotice;
    private TextBlock? _videoRendererTitle;
    private ScrollViewer? _activeTabScroll;

    public void FocusSearchBox() => _searchBox.Focus();

    public SettingsView()
    {
        Focusable = true;
        Margin = new Thickness(16, 8, 16, 12);
        RowDefinitions = new RowDefinitions("Auto,*");
        ColumnDefinitions = new ColumnDefinitions("268,*");

        _saveDebounceTimer = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(250) };
        _saveDebounceTimer.Tick += (_, _) =>
        {
            _saveDebounceTimer.Stop();
            CommitSave(_pendingDebouncedBanner);
            _pendingDebouncedBanner = false;
        };

        var topHeader = new Grid
        {
            ColumnDefinitions = new ColumnDefinitions("*,Auto"),
            ColumnSpacing = 14,
            Margin = new Thickness(0, 0, 0, 10)
        };

        _searchBox = new AuroraSearchBox
        {
            PlaceholderText = NeogeoLoc.T("SearchSettingsPlaceholder"),
            HotkeyHint = "Ctrl+F",
            Height = 36,
            HorizontalAlignment = HorizontalAlignment.Stretch
        };
        _searchBox.TextChanged += (_, _) =>
        {
            _filterQuery = _searchBox.Text ?? string.Empty;
            LoadTab(_activeTabIndex);
        };
        topHeader.Children.Add(_searchBox);

        var topRight = new StackPanel
        {
            Orientation = Orientation.Horizontal,
            Spacing = 12,
            HorizontalAlignment = HorizontalAlignment.Right,
            VerticalAlignment = VerticalAlignment.Center
        };
        _savedFeedbackText = new TextBlock
        {
            Text = string.Empty,
            FontSize = 11.5,
            FontWeight = FontWeight.SemiBold,
            Foreground = GetSuccessTextBrush(),
            VerticalAlignment = VerticalAlignment.Center,
            IsVisible = false
        };
        topRight.Children.Add(_savedFeedbackText);

        var savePill = new Border
        {
            Height = 36,
            CornerRadius = new CornerRadius(8),
            Background = new SolidColorBrush(Color.FromArgb(40, 16, 185, 129)),
            BorderBrush = new SolidColorBrush(Color.Parse("#10B981")),
            BorderThickness = new Thickness(1),
            Padding = new Thickness(14, 0),
            Cursor = new Cursor(StandardCursorType.Hand)
        };
        var spStack = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 6, VerticalAlignment = VerticalAlignment.Center };
        spStack.Children.Add(new AuroraVectorIcon { Kind = AuroraIconKind.CheckSuccess, Size = 14, VerticalAlignment = VerticalAlignment.Center });
        _savePillLabel = new TextBlock
        {
            Text = NeogeoLoc.T("SaveSettingsBtn"),
            FontSize = 11.5,
            FontWeight = FontWeight.Bold,
            Foreground = GetSuccessTextBrush(),
            VerticalAlignment = VerticalAlignment.Center
        };
        spStack.Children.Add(_savePillLabel);
        savePill.Child = spStack;
        savePill.PointerPressed += (_, _) =>
        {
            AuroraTactileFeedbackService.Instance.PlayAchievementChime();
            CommitSave(showBanner: true);
        };
        topRight.Children.Add(savePill);
        topHeader.Children.Add(topRight);
        Grid.SetColumn(topRight, 1);

        Children.Add(topHeader);

        Grid.SetColumnSpan(topHeader, 2);

        _tabsScroll = new ScrollViewer
        {
            Padding = new Thickness(0, 0, 10, 0),
            HorizontalScrollBarVisibility = ScrollBarVisibility.Disabled,
            VerticalScrollBarVisibility = ScrollBarVisibility.Auto
        };
        _tabsRail = new StackPanel { Spacing = 4, Orientation = Orientation.Vertical };
        AddTabHeader(0, AuroraIconKind.VulkanFlame, "TabVideo");
        AddTabHeader(1, AuroraIconKind.AudioWaveDsp, "TabAudio");
        AddTabHeader(2, AuroraIconKind.GamepadController, "TabInput");
        AddTabHeader(3, AuroraIconKind.DualScreenLayout, "TabSkins");
        AddTabHeader(4, AuroraIconKind.SettingsCore, "TabCoreOpt");
        AddTabHeader(5, AuroraIconKind.LanMesh, "TabMultiplayer");
        AddTabHeader(6, AuroraIconKind.TrophyCrown, "TabRA");
        AddTabHeader(7, AuroraIconKind.ThemePalette, "TabThemes");
        _tabsScroll.Content = _tabsRail;
        Children.Add(_tabsScroll);
        Grid.SetRow(_tabsScroll, 1);

        _glassCard = new AuroraGlassCard { SpotlightEnabled = true, Margin = new Thickness(6, 0, 0, 0) };
        _contentPresenter = new ContentControl();
        _glassCard.Content = _contentPresenter;
        Children.Add(_glassCard);
        Grid.SetRow(_glassCard, 1);
        Grid.SetColumn(_glassCard, 1);

        KeyDown += OnKeyCaptureKeyDown;
        SizeChanged += (_, e) => UpdateResponsiveLayout(e.NewSize.Width);
        NeogeoLoc.LanguageChanged += _ => Dispatcher.UIThread.Post(() => RefreshTabLabelsAndContent(force: false));
        StormThemeBrushes.BindTheme(this, () => RefreshTabLabelsAndContent(force: false));
        SkiaLcdViewportControl.RendererInfoDetected += info =>
        {
            if (_videoRendererTitle != null)
            {
                _videoRendererTitle.Text = $"{NeogeoLoc.T("GpuRendererLabel")} {info}";
            }
        };
    }

    private static IBrush GetSuccessTextBrush()

        => new SolidColorBrush(StormThemeBrushes.IsDark ? Color.Parse("#34D399") : Color.Parse("#047857"));

    private static IBrush GetDangerTextBrush()

        => new SolidColorBrush(StormThemeBrushes.IsDark ? Color.Parse("#F87171") : Color.Parse("#DC2626"));

    private static IBrush GetWarningTextBrush()

        => new SolidColorBrush(StormThemeBrushes.IsDark ? Color.Parse("#FBBF24") : Color.Parse("#B45309"));

    private void UpdateResponsiveLayout(double width)
    {
        if (width <= 0) return;

        bool compact = width < 620;
        string railCols = width < 800 ? "214,*" : "238,*";
        if (compact != _isCompactLayout)
        {
            _isCompactLayout = compact;
            if (compact)
            {
                RowDefinitions = new RowDefinitions("Auto,Auto,*");
                ColumnDefinitions = new ColumnDefinitions("*,Auto");
                _tabsRail.Orientation = Orientation.Vertical;
                _tabsRail.Spacing = 4;
                _tabsScroll.Padding = new Thickness(0, 0, 0, 8);
                _tabsScroll.MaxHeight = 160;
                _tabsScroll.HorizontalScrollBarVisibility = ScrollBarVisibility.Disabled;
                _tabsScroll.VerticalScrollBarVisibility = ScrollBarVisibility.Auto;
                Grid.SetRow(_tabsScroll, 1);
                Grid.SetColumn(_tabsScroll, 0);
                Grid.SetColumnSpan(_tabsScroll, 2);

                _glassCard.Margin = new Thickness(0, 4, 0, 0);
                Grid.SetRow(_glassCard, 2);
                Grid.SetColumn(_glassCard, 0);
                Grid.SetColumnSpan(_glassCard, 2);
            }
            else
            {
                RowDefinitions = new RowDefinitions("Auto,*");
                ColumnDefinitions = new ColumnDefinitions(railCols);
                _tabsRail.Orientation = Orientation.Vertical;
                _tabsRail.Spacing = 4;
                _tabsScroll.MaxHeight = double.PositiveInfinity;
                _tabsScroll.Padding = new Thickness(0, 0, 10, 0);
                _tabsScroll.HorizontalScrollBarVisibility = ScrollBarVisibility.Disabled;
                _tabsScroll.VerticalScrollBarVisibility = ScrollBarVisibility.Auto;
                Grid.SetRow(_tabsScroll, 1);
                Grid.SetColumn(_tabsScroll, 0);
                Grid.SetColumnSpan(_tabsScroll, 1);

                _glassCard.Margin = new Thickness(6, 0, 0, 0);
                Grid.SetRow(_glassCard, 1);
                Grid.SetColumn(_glassCard, 1);
                Grid.SetColumnSpan(_glassCard, 1);
            }
        }
        else if (!compact)
        {
            ColumnDefinitions = new ColumnDefinitions(railCols);
        }

        bool wideInput = width >= 760;
        if (wideInput != _isWideInputCols)
        {
            _isWideInputCols = wideInput;
            if (_inputBindingsGrid != null)
            {
                _inputBindingsGrid.Columns = wideInput ? 2 : 1;
            }
        }
    }

    private void CommitSave(bool showBanner = false)
    {
        _saveDebounceTimer.Stop();
        _pendingDebouncedBanner = false;
        StormNeogeoUiState.Instance.SaveSettings(showBanner);
        _savedFeedbackText.Foreground = GetSuccessTextBrush();
        _savedFeedbackText.Text = NeogeoLoc.T("SettingsSavedMsg");
        _savedFeedbackText.IsVisible = true;
        DispatcherTimer.RunOnce(() => _savedFeedbackText.IsVisible = false, TimeSpan.FromSeconds(2));
    }

    private void ScheduleDebouncedSave(bool showBanner = false)
    {
        _pendingDebouncedBanner = _pendingDebouncedBanner || showBanner;
        _saveDebounceTimer.Stop();
        _saveDebounceTimer.Start();
    }

    private void RefreshTabLabelsAndContent(bool force)
    {
        var theme = AuroraThemeManager.Instance.CurrentTheme;
        string signature = $"{theme.Id}|{AuroraThemeManager.Instance.CurrentAccentOverride}|{AuroraThemeManager.Instance.CurrentTypography}|{NeogeoLoc.CurrentLanguage}";
        if (!force && string.Equals(_lastRefreshSignature, signature, StringComparison.Ordinal))
        {
            return;
        }
        _lastRefreshSignature = signature;

        _searchBox.PlaceholderText = NeogeoLoc.T("SearchSettingsPlaceholder");
        _savePillLabel.Text = NeogeoLoc.T("SaveSettingsBtn");
        _savePillLabel.Foreground = GetSuccessTextBrush();
        _savedFeedbackText.Foreground = GetSuccessTextBrush();

        foreach (var item in _tabButtons)
        {
            if (item.Button.Child is Grid g && g.Children.Count > 1 && g.Children[1] is TextBlock tb)
            {
                tb.Text = NeogeoLoc.T(item.Title);
            }
        }
        LoadTab(_activeTabIndex, preserveScroll: true);
    }

    public void OpenTab(int index)
    {
        if (index is < 0 or > 7) return;
        _fsr3BlockedNotice = false;
        LoadTab(index, preserveScroll: false);
    }

    private void ReloadActiveTabPreservingScroll()
    {
        LoadTab(_activeTabIndex, preserveScroll: true);
    }

    private void AddTabHeader(int idx, AuroraIconKind icon, string title)
    {
        var btn = new Border
        {
            Height = 44,
            CornerRadius = new CornerRadius(10),
            Padding = new Thickness(10, 0),
            Background = Brushes.Transparent,
            Cursor = new Cursor(StandardCursorType.Hand)
        };
        var row = new Grid { ColumnDefinitions = new ColumnDefinitions("Auto,*") };
        row.Children.Add(new AuroraVectorIcon { Kind = icon, Size = 18, VerticalAlignment = VerticalAlignment.Center, Margin = new Thickness(0, 0, 10, 0) });
        var tb = new TextBlock { Text = NeogeoLoc.T(title), FontSize = 12, FontWeight = FontWeight.Medium, VerticalAlignment = VerticalAlignment.Center };
        row.Children.Add(tb);
        Grid.SetColumn(tb, 1);
        btn.Child = row;
        btn.PointerPressed += (_, _) =>
        {
            AuroraTactileFeedbackService.Instance.PlayClick();
            if (_saveDebounceTimer.IsEnabled)
            {
                CommitSave(false);
            }
            LoadTab(idx);
        };
        _tabsRail.Children.Add(btn);
        _tabButtons.Add((idx, icon, title, btn));
    }

    private void LoadTab(int index, bool preserveScroll = false)
    {
        Vector savedOffset = preserveScroll && _activeTabScroll != null ? _activeTabScroll.Offset : default;
        _activeTabIndex = index;
        _inputBindingsGrid = null;
        var primary = StormThemeBrushes.AccentPrimaryColor;

        foreach (var item in _tabButtons)
        {
            bool sel = item.Index == index;
            item.Button.Background = sel ? new SolidColorBrush(Color.FromArgb(50, primary.R, primary.G, primary.B)) : Brushes.Transparent;
            item.Button.BorderBrush = sel ? new SolidColorBrush(primary) : Brushes.Transparent;
            item.Button.BorderThickness = new Thickness(sel ? 1 : 0);
            if (item.Button.Child is Grid g && g.Children.Count > 1 && g.Children[1] is TextBlock tb)
            {
                tb.Foreground = sel ? StormThemeBrushes.PrimaryText : StormThemeBrushes.SecondaryText;
            }
        }

        var scroll = new ScrollViewer { Padding = new Thickness(18, 16, 22, 16), HorizontalScrollBarVisibility = ScrollBarVisibility.Disabled };
        _activeTabScroll = scroll;
        var container = new StackPanel { Spacing = 12 };
        string q = _filterQuery.Trim();

        if (q.Length >= 2)
        {
            var all = new StackPanel { Spacing = 12 };
            BuildVideoTab(all);
            BuildAudioTab(all);
            BuildInputTab(all);
            BuildSkinsSummaryTab(all);
            BuildCoreTab(all);
            BuildCoversBadgesTab(all);
            BuildMultiplayerTab(all);
            BuildRaTab(all);
            BuildThemesTab(all);
            foreach (var c in all.Children.ToList())
            {
                if (ControlContainsText(c, q))
                {
                    all.Children.Remove(c);
                    container.Children.Add(c);
                }
            }
            if (container.Children.Count == 0)
            {
                container.Children.Add(new TextBlock { Text = NeogeoLoc.Format("SetSearchNotFoundFmt", q), FontSize = 12, Foreground = StormThemeBrushes.SecondaryText });
            }
        }
        else
        {
            switch (index)
            {
                case 0: BuildVideoTab(container); break;
                case 1: BuildAudioTab(container); break;
                case 2: BuildInputTab(container); break;
                case 3: BuildSkinsSummaryTab(container); break;
                case 4:
                    BuildCoreTab(container);
                    BuildCoversBadgesTab(container);
                    break;
                case 5: BuildMultiplayerTab(container); break;
                case 6: BuildRaTab(container); break;
                case 7: BuildThemesTab(container); break;
            }
        }

        scroll.Content = container;
        _contentPresenter.Content = scroll;
        if (preserveScroll && savedOffset != default)
        {
            Dispatcher.UIThread.Post(() =>
            {
                if (_activeTabScroll == scroll)
                {
                    scroll.Offset = savedOffset;
                }
            }, DispatcherPriority.Loaded);
        }
    }

    private static bool ControlContainsText(Control control, string query)
    {
        if (control is TextBlock tb && tb.Text?.Contains(query, StringComparison.OrdinalIgnoreCase) == true) return true;
        if (control is AuroraNeonCheckBox cb && cb.Label?.Contains(query, StringComparison.OrdinalIgnoreCase) == true) return true;
        if (control is Panel p) return p.Children.Any(c => ControlContainsText(c, query));
        if (control is Border b && b.Child is Control bc) return ControlContainsText(bc, query);
        if (control is ContentControl cc && cc.Content is Control c2) return ControlContainsText(c2, query);
        return false;
    }

    private void BuildCoreTab(StackPanel p)
    {
        var s = StormNeogeoUiState.Instance.Settings;
        var caps = NativeCoreBindings.GetCompilerStats(StormNeogeoUiState.Instance.Emulator.NativeContext);
        string coreBrand = string.IsNullOrWhiteSpace(caps.GetCoreName()) ? "STORM CORE" : caps.GetCoreName();
        string compBrand = string.IsNullOrWhiteSpace(caps.GetCompilerName()) ? "STORM COMPILER" : caps.GetCompilerName();
        string simdBackend = string.IsNullOrWhiteSpace(caps.GetSimdBackend()) ? "SSE2" : caps.GetSimdBackend();

        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("SetSecStormCoreCompiler")));
        var coreStatusCard = new Border
        {
            Padding = new Thickness(12, 9),
            Margin = new Thickness(0, 0, 0, 8),
            CornerRadius = new CornerRadius(10),
            Background = StormThemeBrushes.RowSurface,
            BorderBrush = StormThemeBrushes.SubtleBorder,
            BorderThickness = new Thickness(1)
        };
        var coreStatusStack = new StackPanel { Spacing = 3 };
        coreStatusStack.Children.Add(new TextBlock
        {
            Text = $"{coreBrand} | {compBrand} ({simdBackend})",
            FontSize = 12,
            FontWeight = FontWeight.SemiBold,
            Foreground = StormThemeBrushes.Accent,
            TextWrapping = TextWrapping.Wrap
        });
        coreStatusStack.Children.Add(new TextBlock
        {
            Text = caps.fastmem_hits > 0
                ? $"FastMem: {caps.fastmem_hits} | Zero-Copy: {caps.zero_copy_frames} | Frame: {caps.avg_frame_time_us:0.1} us"
                : NeogeoLoc.Format("SetCpuCoresInfoFmt", Environment.ProcessorCount, Environment.Is64BitOperatingSystem, Environment.ProcessorCount <= 4 ? NeogeoLoc.T("OptLite") : NeogeoLoc.T("OptBalanced")),
            FontSize = 11,
            Foreground = StormThemeBrushes.SecondaryText,
            TextWrapping = TextWrapping.Wrap
        });
        coreStatusCard.Child = coreStatusStack;
        p.Children.Add(coreStatusCard);

        Grid? compilerCombo = null;
        p.Children.Add(CreateCheck(NeogeoLoc.T("SetEnableStormCompiler"), s.EnableStormCompiler, v =>
        {
            s.EnableStormCompiler = v;
            if (v && s.StormCompilerMode == 0) s.StormCompilerMode = 4;
            if (compilerCombo != null)
            {
                compilerCombo.IsEnabled = v;
                compilerCombo.Opacity = v ? 1.0 : 0.5;
            }
        }));
        int[] compilerProfileValues = [4, 0, 1, 2, 3];
        int initialCompilerIdx = !s.EnableStormCompiler
            ? 1
            : Array.IndexOf(compilerProfileValues, Math.Clamp(s.StormCompilerMode, 0, 4));
        if (initialCompilerIdx < 0) initialCompilerIdx = 0;
        compilerCombo = CreateComboWithDesc(
            NeogeoLoc.T("SetStormCompilerModeLabel"),
            [
                NeogeoLoc.T("StormCompilerModeAuto"),
                NeogeoLoc.T("StormCompilerModeCompatibility"),
                NeogeoLoc.T("StormCompilerModeBalanced"),
                NeogeoLoc.T("StormCompilerModePerformance"),
                NeogeoLoc.T("StormCompilerModeUltra")
            ],
            [
                NeogeoLoc.T("StormCompilerModeAutoDesc"),
                NeogeoLoc.T("StormCompilerModeCompatibilityDesc"),
                NeogeoLoc.T("StormCompilerModeBalancedDesc"),
                NeogeoLoc.T("StormCompilerModePerformanceDesc"),
                NeogeoLoc.T("StormCompilerModeUltraDesc")
            ],
            initialCompilerIdx,
            i =>
            {
                int chosen = compilerProfileValues[Math.Clamp(i, 0, compilerProfileValues.Length - 1)];
                s.EnableStormCompiler = chosen != 0;
                s.StormCompilerMode = chosen;
            });
        compilerCombo.IsEnabled = s.EnableStormCompiler;
        compilerCombo.Opacity = s.EnableStormCompiler ? 1.0 : 0.5;
        p.Children.Add(compilerCombo);

        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("OptProfileTitle")));
        p.Children.Add(CreateComboWithDesc(NeogeoLoc.T("OptProfileTitle") + ":",
        [
            NeogeoLoc.T("OptLite"),
            NeogeoLoc.T("OptBalanced"),
            NeogeoLoc.T("OptPerformance"),
            NeogeoLoc.T("OptAccuracy")
        ],
        [
            NeogeoLoc.T("OptLiteDesc"),
            NeogeoLoc.T("OptBalancedDesc"),
            NeogeoLoc.T("OptPerformanceDesc"),
            NeogeoLoc.T("OptAccuracyDesc")
        ],
        (int)s.OptimizationProfile, i =>
        {
            s.OptimizationProfile = (StormOptimizationProfile)i;
            if (s.OptimizationProfile != StormOptimizationProfile.Lite) _fsr3BlockedNotice = false;
            if (s.OptimizationProfile == StormOptimizationProfile.Lite)
            {
                s.ResolutionScale = 1;
                s.UpscaleMode = StormUpscaleMode.None;
                s.RewindEnabled = false;
                s.RunAheadFrames = 0;
                s.FrameGeneration = false;
                if (s.VideoFilter == StormVideoFilter.Fsr3) s.VideoFilter = StormVideoFilter.Bilinear;
                if (s.GbOverlayProfile.LcdFilter == StormVideoFilter.Fsr3) s.GbOverlayProfile.LcdFilter = StormVideoFilter.Bilinear;
                if (s.GbcOverlayProfile.LcdFilter == StormVideoFilter.Fsr3) s.GbcOverlayProfile.LcdFilter = StormVideoFilter.Bilinear;
                if (s.GbaOverlayProfile.LcdFilter == StormVideoFilter.Fsr3) s.GbaOverlayProfile.LcdFilter = StormVideoFilter.Bilinear;
                if (s.PokemonMiniOverlayProfile.LcdFilter == StormVideoFilter.Fsr3) s.PokemonMiniOverlayProfile.LcdFilter = StormVideoFilter.Bilinear;
            }
            else if (s.OptimizationProfile == StormOptimizationProfile.Balanced)
            {
                s.RewindEnabled = true;
            }
            else if (s.OptimizationProfile == StormOptimizationProfile.Performance)
            {
                s.RewindEnabled = true;
                s.RunAheadFrames = Math.Max(s.RunAheadFrames, 1);
            }
            else if (s.OptimizationProfile == StormOptimizationProfile.HighAccuracy)
            {
                s.AudioInterpMode = StormAudioInterpMode.Hermite;
                s.AudioHighpassMode = StormAudioHighpassMode.Accurate;
                s.RewindBufferMb = Math.Max(s.RewindBufferMb, 24);
            }
        }, reloadAfter: true));

        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("SetSecPerformanceTiming")));
        bool hcCore = StormNeogeoUiState.Instance.IsEmulationActive && StormNeogeoUiState.Instance.Emulator.IsHardcoreMode;
        var ocSlider = CreateSlider(hcCore ? NeogeoLoc.T("SetCpuOverclockHardcore") : NeogeoLoc.T("SetCpuOverclockLabel"), 50, 400, hcCore ? 100 : s.CpuOverclockPct, "%", v =>
        {
            if (!hcCore) s.CpuOverclockPct = Math.Clamp((int)v, 50, 400);
        }, v => Math.Clamp(Math.Round(v / 25.0) * 25.0, 50, 400));
        if (hcCore)
        {
            ocSlider.IsEnabled = false;
            ocSlider.Opacity = 0.5;
        }
        p.Children.Add(ocSlider);
        p.Children.Add(CreateCombo(NeogeoLoc.T("SetFrameSkipLabel"), [NeogeoLoc.T("SetFrameSkip0"), NeogeoLoc.T("SetFrameSkip1"), NeogeoLoc.T("SetFrameSkip2"), NeogeoLoc.T("SetFrameSkip3"), NeogeoLoc.T("SetFrameSkip4")], Math.Clamp(s.FrameSkip, 0, 4), i => s.FrameSkip = i));
        p.Children.Add(CreateSlider(NeogeoLoc.T("SetRunAheadLabel"), 0, 2, s.RunAheadFrames, NeogeoLoc.T("UnitFrames"), v => s.RunAheadFrames = (int)v));
        var rwCheck = CreateCheck(hcCore ? NeogeoLoc.T("SetRewindBlocked") : NeogeoLoc.T("SetRewindEnable"), hcCore ? false : s.RewindEnabled, v => { if (!hcCore) s.RewindEnabled = v; });
        if (hcCore)
        {
            rwCheck.IsEnabled = false;
            rwCheck.Opacity = 0.5;
        }
        p.Children.Add(rwCheck);
        p.Children.Add(CreateSlider(NeogeoLoc.T("SetRewindBufLabel"), 8, 64, s.RewindBufferMb, NeogeoLoc.T("UnitMb"), v => s.RewindBufferMb = (int)v));
        float[] rwSpeedOpts = [0.5f, 1.0f, 2.0f, 3.0f, 4.0f];
        string[] rwSpeedLabels = ["0.5x", "1x", "2x", "3x", "4x"];
        int rwSpeedIdx = Array.FindIndex(rwSpeedOpts, v => Math.Abs(v - s.RewindSpeedMultiplier) < 0.2f);
        if (rwSpeedIdx < 0) rwSpeedIdx = 1;
        p.Children.Add(CreateCombo(NeogeoLoc.T("RewindSpeedLabel"), rwSpeedLabels, rwSpeedIdx, idx =>
        {
            s.RewindSpeedMultiplier = rwSpeedOpts[Math.Clamp(idx, 0, rwSpeedOpts.Length - 1)];
            StormNeogeoUiState.Instance.Emulator.SetRewindSpeedMultiplier(s.RewindSpeedMultiplier);
        }));
        p.Children.Add(CreateSlider(NeogeoLoc.T("SetFastForwardLabel"), 1, 8, s.FastForwardMultiplier, "x", v => s.FastForwardMultiplier = (float)v));
        p.Children.Add(CreateCombo(NeogeoLoc.T("SetFfModeLabel"), [NeogeoLoc.T("FfModeToggle"), NeogeoLoc.T("FfModeHold")], string.Equals(s.FastForwardMode, "hold", StringComparison.OrdinalIgnoreCase) ? 1 : 0, i => s.FastForwardMode = i == 1 ? "hold" : "toggle"));
        p.Children.Add(CreateCheck(NeogeoLoc.T("SetShowTouchTitle"), s.ShowTouchControls, v => { s.ShowTouchControls = v; StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged(); }));
        p.Children.Add(CreateCheck(NeogeoLoc.T("SetHideTouchGamepadTitle"), s.HideTouchOnGamepad, v => { s.HideTouchOnGamepad = v; StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged(); }));
        p.Children.Add(CreateCheck(NeogeoLoc.T("KeyLockScreenView"), s.ScreenViewLocked, v => { s.ScreenViewLocked = v; StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged(); }));
        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("SetSecCoreBios")));
        p.Children.Add(CreateCombo(NeogeoLoc.T("SetGbHwModelLabel"), [NeogeoLoc.T("SetHwAuto"), NeogeoLoc.T("SetHwDmg"), NeogeoLoc.T("SetHwMgb"), NeogeoLoc.T("SetHwSgb"), "SGB2", "CGB (Color)", "AGB (GBA)"], (int)s.GbModel, i => s.GbModel = (StormGbModel)i));
        p.Children.Add(CreateCheck(NeogeoLoc.T("SetSkipBios"), s.SkipBiosIntro, v => s.SkipBiosIntro = v));
        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("SetSecBiosFiles")));
        p.Children.Add(CreatePathRow(NeogeoLoc.T("SetBiosGb"), s.BiosGbPath, ["*.bin"], t => { s.BiosGbPath = t; ScheduleDebouncedSave(); }, tImmediate => { s.BiosGbPath = tImmediate; CommitSave(); }));
        p.Children.Add(CreatePathRow(NeogeoLoc.T("SetBiosGbc"), s.BiosGbcPath, ["*.bin"], t => { s.BiosGbcPath = t; ScheduleDebouncedSave(); }, tImmediate => { s.BiosGbcPath = tImmediate; CommitSave(); }));
        p.Children.Add(CreatePathRow(NeogeoLoc.T("SetBiosGba"), s.BiosGbaPath, ["*.bin"], t => { s.BiosGbaPath = t; ScheduleDebouncedSave(); }, tImmediate => { s.BiosGbaPath = tImmediate; CommitSave(); }));
        p.Children.Add(CreatePathRow(NeogeoLoc.T("SetBiosSgb"), s.BiosSgbPath, ["*.bin"], t => { s.BiosSgbPath = t; ScheduleDebouncedSave(); }, tImmediate => { s.BiosSgbPath = tImmediate; CommitSave(); }));
        p.Children.Add(CreatePathRow(NeogeoLoc.T("SetBiosMin"), s.BiosMinPath, ["*.min", "*.bin"], t => { s.BiosMinPath = t; ScheduleDebouncedSave(); }, tImmediate => { s.BiosMinPath = tImmediate; CommitSave(); }));
    }

    private Border BuildRomFoldersCard(NeogeoAppSettings s)
    {
        var card = new Border
        {
            Padding = new Thickness(12, 10),
            CornerRadius = new CornerRadius(10),
            Background = StormThemeBrushes.CardSurface,
            BorderBrush = StormThemeBrushes.SubtleBorder,
            BorderThickness = new Thickness(1)
        };
        var col = new StackPanel { Spacing = 8 };
        col.Children.Add(new TextBlock
        {
            Text = $"{NeogeoLoc.T("RomFoldersDesc")} ({StormNeogeoPaths.RomsDirectory})",
            FontSize = 11,
            Foreground = StormThemeBrushes.SecondaryText,
            TextWrapping = TextWrapping.Wrap
        });

        if (s.RomDirectories.Count == 0)
        {
            col.Children.Add(new TextBlock
            {
                Text = NeogeoLoc.T("RomFoldersEmpty"),
                FontSize = 11.5,
                Foreground = StormThemeBrushes.SecondaryText
            });
        }
        else
        {
            foreach (string dir in s.RomDirectories.ToList())
            {
                string captured = dir;
                var row = new Border
                {
                    Padding = new Thickness(10, 6),
                    CornerRadius = new CornerRadius(8),
                    Background = StormThemeBrushes.RowSurface,
                    BorderBrush = StormThemeBrushes.SubtleBorder,
                    BorderThickness = new Thickness(1)
                };
                var rg = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto") };
                rg.Children.Add(new TextBlock
                {
                    Text = captured,
                    FontSize = 11.5,
                    Foreground = StormThemeBrushes.PrimaryText,
                    VerticalAlignment = VerticalAlignment.Center,
                    TextTrimming = TextTrimming.CharacterEllipsis,
                    Margin = new Thickness(0, 0, 10, 0)
                });
                var removeBtn = new AuroraVolumetricButton
                {
                    Height = 28,
                    Padding = new Thickness(10, 0)
                };
                removeBtn.Content = new TextBlock
                {
                    Text = NeogeoLoc.T("BtnRemoveFolder"),
                    FontSize = 11,
                    FontWeight = FontWeight.SemiBold,
                    Foreground = StormThemeBrushes.PrimaryText,
                    VerticalAlignment = VerticalAlignment.Center
                };
                removeBtn.Click += (_, _) =>
                {
                    s.RomDirectories.RemoveAll(d => string.Equals(d, captured, StringComparison.OrdinalIgnoreCase));
                    CommitSave();
                    _ = StormNeogeoUiState.Instance.Library.RescanAsync(s.RomDirectories);
                    LoadTab(_activeTabIndex);
                };
                rg.Children.Add(removeBtn);
                Grid.SetColumn(removeBtn, 1);
                row.Child = rg;
                col.Children.Add(row);
            }
        }

        var actions = new WrapPanel { Orientation = Orientation.Horizontal, Margin = new Thickness(0, 2, 0, 0) };
        var addBtn = new AuroraVolumetricButton
        {
            Height = 32,
            Padding = new Thickness(12, 0),
            Margin = new Thickness(0, 0, 8, 4)
        };
        addBtn.Content = new TextBlock
        {
            Text = NeogeoLoc.T("BtnAddFolder"),
            FontSize = 11.5,
            FontWeight = FontWeight.SemiBold,
            Foreground = StormThemeBrushes.PrimaryText,
            VerticalAlignment = VerticalAlignment.Center
        };
        addBtn.Click += async (_, _) =>
        {
            var top = TopLevel.GetTopLevel(this);
            if (top?.StorageProvider == null) return;
            var folders = await top.StorageProvider.OpenFolderPickerAsync(new FolderPickerOpenOptions
            {
                Title = NeogeoLoc.T("MenuScanFolder"),
                AllowMultiple = false
            });
            string? folder = folders.Count > 0 ? folders[0].TryGetLocalPath() : null;
            if (!string.IsNullOrWhiteSpace(folder) && Directory.Exists(folder))
            {
                if (!s.RomDirectories.Contains(folder, StringComparer.OrdinalIgnoreCase))
                {
                    s.RomDirectories.Add(folder);
                    CommitSave();
                    _ = StormNeogeoUiState.Instance.Library.RescanAsync(s.RomDirectories);
                    LoadTab(_activeTabIndex);
                }
            }
        };
        actions.Children.Add(addBtn);

        var rescanBtn = new AuroraVolumetricButton
        {
            Height = 32,
            Padding = new Thickness(12, 0),
            Margin = new Thickness(0, 0, 0, 4)
        };
        rescanBtn.Content = new TextBlock
        {
            Text = NeogeoLoc.T("MenuRescanLibrary"),
            FontSize = 11.5,
            FontWeight = FontWeight.SemiBold,
            Foreground = StormThemeBrushes.PrimaryText,
            VerticalAlignment = VerticalAlignment.Center
        };
        rescanBtn.Click += (_, _) =>
        {
            _ = StormNeogeoUiState.Instance.Library.RescanAsync(s.RomDirectories);
            StormNeogeoUiState.Instance.NotifyStatus(NeogeoLoc.T("MenuRescanLibrary"));
        };
        actions.Children.Add(rescanBtn);
        col.Children.Add(actions);

        card.Child = col;
        return card;
    }

    private void BuildVideoTab(StackPanel p)
    {
        var s = StormNeogeoUiState.Instance.Settings;

        var gpuCard = new Border
        {
            Padding = new Thickness(12, 9),
            Margin = new Thickness(0, 0, 0, 8),
            CornerRadius = new CornerRadius(10),
            Background = StormThemeBrushes.RowSurface,
            BorderBrush = StormThemeBrushes.SubtleBorder,
            BorderThickness = new Thickness(1)
        };
        var gpuRow = new StackPanel { Spacing = 3 };
        var rendererTitle = new TextBlock
        {
            Text = $"{NeogeoLoc.T("GpuRendererLabel")} {SkiaLcdViewportControl.ActiveRendererInfo}",
            FontSize = 12,
            FontWeight = FontWeight.SemiBold,
            Foreground = StormThemeBrushes.Accent,
            TextWrapping = TextWrapping.Wrap
        };
        _videoRendererTitle = rendererTitle;
        var (vkVer, glVer) = SkiaLcdViewportControl.ProbeGraphicsApiVersions();
        var probe = new SkiaRendererProbeControl();
        gpuRow.Children.Add(rendererTitle);
        gpuRow.Children.Add(new TextBlock
        {
            Text = string.Format(NeogeoLoc.T("RendererApiInfoFormat"), vkVer, glVer),
            FontSize = 11,
            Foreground = StormThemeBrushes.SecondaryText,
            TextWrapping = TextWrapping.Wrap
        });
        gpuRow.Children.Add(probe);
        gpuCard.Child = gpuRow;
        p.Children.Add(gpuCard);

        p.Children.Add(CreateComboWithDesc(
            NeogeoLoc.T("GpuRendererLabel"),
            ["OpenGL", "Vulkan"],
            [NeogeoLoc.T("RendererOpenGlDesc"), NeogeoLoc.T("RendererVulkanDesc")],
            Math.Clamp(s.GraphicsBackend, 0, 1),
            i => s.GraphicsBackend = Math.Clamp(i, 0, 1)));

        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("SetSecVidScale")));
        p.Children.Add(CreateCombo(NeogeoLoc.T("SetVidInternalScale"),
        [
            NeogeoLoc.T("SetScale1xLong"),
            NeogeoLoc.T("SetScale2xLong"),
            NeogeoLoc.T("SetScale3xLong"),
            NeogeoLoc.T("SetScale4xLong")
        ], Math.Clamp(s.ResolutionScale - 1, 0, 3), i =>
        {
            s.ResolutionScale = i + 1;
            if (s.ResolutionScale > 1 && s.UpscaleMode == StormUpscaleMode.None)
            {
                s.UpscaleMode = StormUpscaleMode.Xbrz;
            }
        }, reloadAfter: true));

        p.Children.Add(CreateCombo(NeogeoLoc.T("UpscalingAlgorithmLabel"),
        [
            NeogeoLoc.T("SetUpscalerNearestDesc"),
            NeogeoLoc.T("SetUpscalerXbrzDesc"),
            NeogeoLoc.T("SetUpscalerScale2xDesc"),
            NeogeoLoc.T("SetUpscalerMmpxDesc"),
            NeogeoLoc.T("SetUpscalerLcdDesc"),
            NeogeoLoc.T("SetUpscalerCrtDesc")
        ], (int)s.UpscaleMode, i =>
        {
            s.UpscaleMode = (StormUpscaleMode)i;
            if (s.UpscaleMode == StormUpscaleMode.None)
            {
                s.ResolutionScale = 1;
            }
            else if (s.ResolutionScale < 2)
            {
                s.ResolutionScale = 2;
            }
        }, reloadAfter: true));
        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("SetSecVidColor")));
        p.Children.Add(CreateCombo(NeogeoLoc.T("SetColorModesLabel"),
        [
            NeogeoLoc.T("SetColorOff"),
            NeogeoLoc.T("SetColorCurves"),
            NeogeoLoc.T("SetColorModBal"),
            NeogeoLoc.T("SetColorModBoost"),
            NeogeoLoc.T("SetColorReduce"),
            NeogeoLoc.T("SetColorLow"),
            NeogeoLoc.T("SetColorModAcc"),
            NeogeoLoc.T("SetColorGba")
        ], (int)s.ColorCorrectionMode, i => s.ColorCorrectionMode = (StormColorCorrectionMode)i));

        var palNames = NeogeoEmulatorSession.GetDmgPaletteNames().ToArray();
        p.Children.Add(CreateCombo(NeogeoLoc.Format("SetDmgPalCountFmt", palNames.Length), palNames, Math.Clamp(s.DmgPaletteIndex, 0, palNames.Length - 1), i => s.DmgPaletteIndex = i));
        string[] pmPalettes =
        [
            NeogeoLoc.T("PmPalClassicLcd"),
            NeogeoLoc.T("PmPalOldPokemini"),
            NeogeoLoc.T("PmPalBlackWhite"),
            NeogeoLoc.T("PmPalGreen"),
            NeogeoLoc.T("PmPalGreenVector"),
            NeogeoLoc.T("PmPalRed"),
            NeogeoLoc.T("PmPalRedVector"),
            NeogeoLoc.T("PmPalBlueLcd"),
            NeogeoLoc.T("PmPalLedBacklight"),
            NeogeoLoc.T("PmPalGirlish"),
            NeogeoLoc.T("PmPalBlue"),
            NeogeoLoc.T("PmPalBlueVector"),
            NeogeoLoc.T("PmPalSepia"),
            NeogeoLoc.T("PmPalInvertedBw")
        ];

        p.Children.Add(CreateCombo(NeogeoLoc.T("SetPmPaletteLabel"), pmPalettes, Math.Clamp(s.PokeminiPaletteIndex, 0, 13), i => s.PokeminiPaletteIndex = Math.Clamp(i, 0, 13)));

        bool isLiteProfile = s.OptimizationProfile == StormOptimizationProfile.Lite;
        if (isLiteProfile)
        {
            s.FrameGeneration = false;
            if (s.VideoFilter == StormVideoFilter.Fsr3)
            {
                s.VideoFilter = StormVideoFilter.Bilinear;
                s.GbOverlayProfile.LcdFilter = StormVideoFilter.Bilinear;
                s.GbcOverlayProfile.LcdFilter = StormVideoFilter.Bilinear;
                s.GbaOverlayProfile.LcdFilter = StormVideoFilter.Bilinear;
                s.PokemonMiniOverlayProfile.LcdFilter = StormVideoFilter.Bilinear;
            }
        }
        string activeShaderPath = GetActiveRetroArchShaderPath(s);
        bool hasCustomShader = !string.IsNullOrWhiteSpace(activeShaderPath);
        bool isFsrFilter = s.VideoFilter is StormVideoFilter.Fsr1 or StormVideoFilter.Fsr3;
        bool canTuneFsr = isFsrFilter && !hasCustomShader;

        p.Children.Add(BuildVideoInterlockBanner(s, isLiteProfile, activeShaderPath, canTuneFsr, out var interlockBannerText));

        string fsr3OptionLabel = isLiteProfile
            ? $"{NeogeoLoc.T("FilterFsr3")} [{NeogeoLoc.T("FsrInterlockLockedTag")}]"
            : NeogeoLoc.T("FilterFsr3");

        p.Children.Add(CreateComboWithDesc(NeogeoLoc.T("SetVideoFilterLabel"),
        [
            NeogeoLoc.T("FilterNearest"),
            NeogeoLoc.T("FilterBilinear"),
            NeogeoLoc.T("FilterLcdGrid"),
            NeogeoLoc.T("FilterRgbSubpixel"),
            NeogeoLoc.T("FilterXbrzLite"),
            NeogeoLoc.T("FilterCrtScanlines"),
            NeogeoLoc.T("FilterSharpBilinear"),
            NeogeoLoc.T("FilterFsr1"),
            fsr3OptionLabel
        ],
        [
            NeogeoLoc.T("FilterNearestDesc"),
            NeogeoLoc.T("FilterBilinearDesc"),
            NeogeoLoc.T("FilterLcdGridDesc"),
            NeogeoLoc.T("FilterRgbSubpixelDesc"),
            NeogeoLoc.T("FilterXbrzLiteDesc"),
            NeogeoLoc.T("FilterCrtScanlinesDesc"),
            NeogeoLoc.T("FilterSharpBilinearDesc"),
            NeogeoLoc.T("FilterFsr1Desc"),
            NeogeoLoc.T("FilterFsr3Desc")
        ],
        (int)s.VideoFilter, i =>
        {
            var filter = (StormVideoFilter)i;
            if (s.OptimizationProfile == StormOptimizationProfile.Lite && filter == StormVideoFilter.Fsr3)
            {
                filter = StormVideoFilter.Bilinear;
                _fsr3BlockedNotice = true;
            }
            else
            {
                _fsr3BlockedNotice = false;
            }
            s.VideoFilter = filter;
            s.GbOverlayProfile.LcdFilter = filter;
            s.GbcOverlayProfile.LcdFilter = filter;
            s.GbaOverlayProfile.LcdFilter = filter;
            s.PokemonMiniOverlayProfile.LcdFilter = filter;
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
        }, reloadAfter: true));

        if (isLiteProfile)
        {
            p.Children.Add(new TextBlock
            {
                Text = _fsr3BlockedNotice ? NeogeoLoc.T("FsrInterlockFsr3RejectedMsg") : NeogeoLoc.T("FsrInterlockFsr3LockHint"),
                FontSize = 10.5,
                FontWeight = _fsr3BlockedNotice ? FontWeight.SemiBold : FontWeight.Normal,
                Foreground = GetWarningTextBrush(),
                TextWrapping = TextWrapping.Wrap,
                Margin = new Thickness(4, 0, 0, 4)
            });
        }

        var fsrQualityRow = CreateComboWithDesc(NeogeoLoc.T("FsrQualityLabel"),
        [
            NeogeoLoc.T("FsrQuality0"),
            NeogeoLoc.T("FsrQuality1"),
            NeogeoLoc.T("FsrQuality2"),
            NeogeoLoc.T("FsrQuality3"),
            NeogeoLoc.T("FsrQuality4"),
            NeogeoLoc.T("FsrQuality5")
        ],
        [
            NeogeoLoc.T("FsrQuality0Desc"),
            NeogeoLoc.T("FsrQuality1Desc"),
            NeogeoLoc.T("FsrQuality2Desc"),
            NeogeoLoc.T("FsrQuality3Desc"),
            NeogeoLoc.T("FsrQuality4Desc"),
            NeogeoLoc.T("FsrQuality5Desc")
        ],
        Math.Clamp(s.FsrQualityMode, 0, 5), i =>
        {
            s.FsrQualityMode = i;
            if (canTuneFsr && interlockBannerText != null)
            {
                interlockBannerText.Text = FormatActiveFsrBanner(s);
            }
        });
        fsrQualityRow.IsEnabled = canTuneFsr;
        fsrQualityRow.Opacity = canTuneFsr ? 1.0 : 0.48;
        p.Children.Add(fsrQualityRow);

        var fsrSharpnessRow = CreateSlider(NeogeoLoc.T("FsrSharpnessLabel"), 0, 100, s.FsrSharpness, "%", v =>
        {
            s.FsrSharpness = Math.Clamp((int)Math.Round(v), 0, 100);
            if (canTuneFsr && interlockBannerText != null)
            {
                interlockBannerText.Text = FormatActiveFsrBanner(s);
            }
        });
        fsrSharpnessRow.IsEnabled = canTuneFsr;
        fsrSharpnessRow.Opacity = canTuneFsr ? 1.0 : 0.48;
        p.Children.Add(fsrSharpnessRow);

        if (!canTuneFsr)
        {
            p.Children.Add(new TextBlock
            {
                Text = hasCustomShader ? NeogeoLoc.T("FsrInterlockControlsShaderDisabled") : NeogeoLoc.T("FsrInterlockRequiresFsrHint"),
                FontSize = 10.5,
                Foreground = hasCustomShader ? GetWarningTextBrush() : StormThemeBrushes.SecondaryText,
                TextWrapping = TextWrapping.Wrap,
                Margin = new Thickness(4, 0, 0, 4)
            });
        }

        var fgCheck = CreateCheck(NeogeoLoc.T("FrameGenToggle"), !isLiteProfile && s.FrameGeneration, v =>
        {
            if (s.OptimizationProfile == StormOptimizationProfile.Lite)
            {
                s.FrameGeneration = false;
                return;
            }
            s.FrameGeneration = v;
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
            Dispatcher.UIThread.Post(ReloadActiveTabPreservingScroll);
        });
        fgCheck.IsEnabled = !isLiteProfile;
        fgCheck.Opacity = isLiteProfile ? 0.5 : 1.0;
        p.Children.Add(fgCheck);
        if (isLiteProfile)
        {
            p.Children.Add(new TextBlock
            {
                Text = NeogeoLoc.T("FsrInterlockFrameGenLockReason"),
                FontSize = 10.5,
                FontWeight = FontWeight.SemiBold,
                Foreground = GetWarningTextBrush(),
                TextWrapping = TextWrapping.Wrap,
                Margin = new Thickness(24, 0, 0, 2)
            });
        }
        p.Children.Add(new TextBlock
        {
            Text = NeogeoLoc.T("FrameGenNote"),
            FontSize = 10.5,
            Foreground = StormThemeBrushes.SecondaryText,
            TextWrapping = TextWrapping.Wrap,
            Margin = new Thickness(24, 0, 0, 6)
        });
        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("Depth3dSection")));
        p.Children.Add(CreateComboWithDesc(
            NeogeoLoc.T("Depth3dModeLabel"),
            [
                NeogeoLoc.T("Depth3dMode0"),
                NeogeoLoc.T("Depth3dMode1"),
                NeogeoLoc.T("Depth3dMode2"),
                NeogeoLoc.T("Depth3dMode3")
            ],
            [
                NeogeoLoc.T("Depth3dMode0Desc"),
                NeogeoLoc.T("Depth3dMode1Desc"),
                NeogeoLoc.T("Depth3dMode2Desc"),
                NeogeoLoc.T("Depth3dMode3Desc")
            ],
            Math.Clamp(s.Depth3dMode, 0, 3),
            i =>
            {
                s.Depth3dMode = Math.Clamp(i, 0, 3);
                StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
                CommitSave();
            },
            reloadAfter: true));

        var depthStrengthValues = new[] { 25, 50, 75, 100 };
        int curDepthStrengthIdx = Array.IndexOf(depthStrengthValues, s.Depth3dStrength);
        if (curDepthStrengthIdx < 0) curDepthStrengthIdx = 1;
        var depthStrengthRow = CreateCombo(
            NeogeoLoc.T("Depth3dStrengthLabel"),
            ["25%", "50%", "75%", "100%"],
            curDepthStrengthIdx,
            i =>
            {
                s.Depth3dStrength = depthStrengthValues[Math.Clamp(i, 0, 3)];
                StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
                CommitSave();
            });
        depthStrengthRow.IsEnabled = s.Depth3dMode != 0;
        depthStrengthRow.Opacity = s.Depth3dMode != 0 ? 1.0 : 0.48;
        p.Children.Add(depthStrengthRow);

        p.Children.Add(CreateComboWithDesc(
            NeogeoLoc.T("SetAspectModeLabel"),
            [NeogeoLoc.T("SetAspectKeep"), NeogeoLoc.T("SetAspectInt"), NeogeoLoc.T("SetAspectStretch")],
            [NeogeoLoc.T("SetAspectKeepDesc"), NeogeoLoc.T("SetAspectIntDesc"), NeogeoLoc.T("SetAspectStretchDesc")],
            (int)s.ScaleMode,
            i =>
            {
                s.ScaleMode = (NeogeoScaleMode)i;
                StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
            }));

        p.Children.Add(CreateSlider(NeogeoLoc.T("SetGhostingCheck"), 0, 100, s.LcdGhosting, "%", v => s.LcdGhosting = (int)v));
        p.Children.Add(CreateCheck(NeogeoLoc.T("SetSgbBorderCheck"), s.SgbBorders, v => s.SgbBorders = v));
        p.Children.Add(CreateCheck(NeogeoLoc.T("SetBoot3dCheck"), s.Show3DBootSplash, v => s.Show3DBootSplash = v));
        p.Children.Add(CreateCheck(NeogeoLoc.T("SetShowFpsOverlayChk"), s.ShowFpsOverlay, v =>
        {
            s.ShowFpsOverlay = v;
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
        }));

        // Interactive Shader Gallery + Categories + Search + Before/After Live Skia Preview + Apply/Cancel
        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("ShaderGalleryTitle")));
        var shaderPanel = new StackPanel { Spacing = 8 };
        var shaderAccent = StormThemeBrushes.AccentPrimaryColor;
        StormVideoFilter stagedFilter = s.VideoFilter;
        string stagedCustomShader = activeShaderPath;
        string activeCategory = "all";
        string shaderQuery = string.Empty;

        var previewControl = new StormShaderPreviewControl
        {
            Height = 165,
            HorizontalAlignment = HorizontalAlignment.Stretch
        };
        var previewOverlayGrid = new Grid { Height = 165, HorizontalAlignment = HorizontalAlignment.Stretch };
        previewOverlayGrid.Children.Add(previewControl);
        static Border BuildPreviewTag(string text, HorizontalAlignment align) => new()
        {
            HorizontalAlignment = align,
            VerticalAlignment = VerticalAlignment.Top,
            Margin = new Thickness(8),
            Padding = new Thickness(7, 3),
            CornerRadius = new CornerRadius(6),
            IsHitTestVisible = false,
            Background = new SolidColorBrush(Color.FromArgb(195, 7, 10, 18)),
            BorderBrush = new SolidColorBrush(Color.FromArgb(90, 255, 255, 255)),
            BorderThickness = new Thickness(1),
            Child = new TextBlock { Text = text, FontSize = 10, FontWeight = FontWeight.Bold, Foreground = Brushes.White }
        };
        previewOverlayGrid.Children.Add(BuildPreviewTag(NeogeoLoc.T("ShaderPreviewBefore"), HorizontalAlignment.Left));
        previewOverlayGrid.Children.Add(BuildPreviewTag(NeogeoLoc.T("ShaderPreviewAfter"), HorizontalAlignment.Right));
        var previewBox = new Border
        {
            CornerRadius = new CornerRadius(12),
            ClipToBounds = true,
            BorderBrush = StormThemeBrushes.SubtleBorder,
            BorderThickness = new Thickness(1),
            Background = Brushes.Black,
            Child = previewOverlayGrid
        };

        var activeShaderLabel = new TextBlock { FontSize = 11, Foreground = StormThemeBrushes.SecondaryText, TextWrapping = TextWrapping.Wrap };
        var applyShaderBtn = new AuroraVolumetricButton { IsHero = true, Height = 32, Padding = new Thickness(14, 0) };
        applyShaderBtn.Content = new TextBlock { Text = NeogeoLoc.T("ShaderApplyBtn"), FontSize = 11.5, FontWeight = FontWeight.Bold, Foreground = Brushes.White, VerticalAlignment = VerticalAlignment.Center };
        var cancelShaderBtn = new AuroraVolumetricButton { Height = 32, Padding = new Thickness(14, 0) };
        cancelShaderBtn.Content = new TextBlock { Text = NeogeoLoc.T("ActionCancel"), FontSize = 11.5, FontWeight = FontWeight.SemiBold, Foreground = StormThemeBrushes.PrimaryText, VerticalAlignment = VerticalAlignment.Center };

        var catRow = new WrapPanel { Orientation = Orientation.Horizontal };
        var shaderSearchBox = new AuroraSearchBox { PlaceholderText = NeogeoLoc.T("ShaderSearchHint"), HorizontalAlignment = HorizontalAlignment.Stretch };
        var shaderCardsHost = new StackPanel { Spacing = 4 };
        var shaderScroll = new ScrollViewer { MaxHeight = 160, Content = shaderCardsHost };

        var catalogEntries = new List<(string Id, string Category, string Title, string Desc, StormVideoFilter Filter, string CustomPath)>
        {
            ("nearest", "pixel", NeogeoLoc.T("FilterNearest"), NeogeoLoc.T("FilterNearestDesc"), StormVideoFilter.Nearest, string.Empty),
            ("bilinear", "upscale", NeogeoLoc.T("FilterBilinear"), NeogeoLoc.T("FilterBilinearDesc"), StormVideoFilter.Bilinear, string.Empty),
            ("lcd_grid", "handheld", NeogeoLoc.T("FilterLcdGrid"), NeogeoLoc.T("FilterLcdGridDesc"), StormVideoFilter.LcdGrid, string.Empty),
            ("rgb_subpixel", "handheld", NeogeoLoc.T("FilterRgbSubpixel"), NeogeoLoc.T("FilterRgbSubpixelDesc"), StormVideoFilter.RgbSubpixel, string.Empty),
            ("xbrz_lite", "upscale", NeogeoLoc.T("FilterXbrzLite"), NeogeoLoc.T("FilterXbrzLiteDesc"), StormVideoFilter.XbrzLite, string.Empty),
            ("crt_scanlines", "crt", NeogeoLoc.T("FilterCrtScanlines"), NeogeoLoc.T("FilterCrtScanlinesDesc"), StormVideoFilter.CrtScanlines, string.Empty),
            ("sharp_bilinear", "pixel", NeogeoLoc.T("FilterSharpBilinear"), NeogeoLoc.T("FilterSharpBilinearDesc"), StormVideoFilter.SharpBilinear, string.Empty),
            ("fsr1", "upscale", NeogeoLoc.T("FilterFsr1"), NeogeoLoc.T("FilterFsr1Desc"), StormVideoFilter.Fsr1, string.Empty),
            ("fsr3", "upscale", NeogeoLoc.T("FilterFsr3"), NeogeoLoc.T("FilterFsr3Desc"), StormVideoFilter.Fsr3, string.Empty),
        };
        var seenIds = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        var seenCustomPaths = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        foreach (var baseEntry in catalogEntries)
        {
            seenIds.Add(baseEntry.Id);
        }
        foreach (var shPath in RetroArchSkslShaderEngine.DiscoverAllShaders())
        {
            string normSh = RetroArchSkslShaderEngine.NormalizeShaderPath(shPath);
            if (string.IsNullOrEmpty(normSh) || !seenCustomPaths.Add(normSh)) continue;
            string id = "custom:" + normSh;
            if (!seenIds.Add(id)) continue;
            catalogEntries.Add((
                id,
                "custom",
                Path.GetFileNameWithoutExtension(shPath),
                Path.GetFileName(shPath),
                StormVideoFilter.Nearest,
                shPath));
        }

        void RefreshShaderGalleryUi()
        {
            string modeKey = StormShaderPreviewControl.ResolveModeFromPath(stagedCustomShader, stagedFilter.ToString());
            previewControl.SetPreviewState(modeKey, stagedCustomShader, shaderAccent);
            string normStaged = RetroArchSkslShaderEngine.NormalizeShaderPath(stagedCustomShader);
            string normActive = RetroArchSkslShaderEngine.NormalizeShaderPath(activeShaderPath);
            bool hasPending = stagedFilter != s.VideoFilter || !string.Equals(normStaged, normActive, StringComparison.OrdinalIgnoreCase);
            applyShaderBtn.IsEnabled = hasPending;
            applyShaderBtn.Opacity = hasPending ? 1.0 : 0.48;
            cancelShaderBtn.IsEnabled = hasPending;
            cancelShaderBtn.Opacity = hasPending ? 1.0 : 0.48;

            string? selectedEntryId = !string.IsNullOrEmpty(normStaged)
                ? catalogEntries.FirstOrDefault(e =>
                    !string.IsNullOrEmpty(e.CustomPath) &&
                    string.Equals(RetroArchSkslShaderEngine.NormalizeShaderPath(e.CustomPath), normStaged, StringComparison.OrdinalIgnoreCase)).Id
                : catalogEntries.FirstOrDefault(e =>
                    string.IsNullOrEmpty(e.CustomPath) &&
                    e.Filter == stagedFilter).Id;

            string stagedName = !string.IsNullOrWhiteSpace(stagedCustomShader)
                ? Path.GetFileName(stagedCustomShader)
                : (catalogEntries.FirstOrDefault(e => string.IsNullOrEmpty(e.CustomPath) && e.Filter == stagedFilter).Title ?? stagedFilter.ToString());
            activeShaderLabel.Text = $"{NeogeoLoc.T("SetVideoFilterLabel")} {stagedName}";

            catRow.Children.Clear();
            (string Key, string Label)[] cats =
            [
                ("all", NeogeoLoc.T("ShaderCatAll")),
                ("handheld", NeogeoLoc.T("ShaderCatHandheld")),
                ("crt", NeogeoLoc.T("ShaderCatCrt")),
                ("pixel", NeogeoLoc.T("ShaderCatPixel")),
                ("upscale", NeogeoLoc.T("ShaderCatUpscale")),
                ("custom", NeogeoLoc.T("ShaderCatCustom")),
            ];
            foreach (var (catKey, catLabel) in cats)
            {
                bool sel = string.Equals(activeCategory, catKey, StringComparison.Ordinal);
                var pill = new Border
                {
                    Margin = new Thickness(0, 0, 6, 6),
                    Padding = new Thickness(10, 4),
                    CornerRadius = new CornerRadius(14),
                    Cursor = new Cursor(StandardCursorType.Hand),
                    Background = sel ? new SolidColorBrush(Color.FromArgb(48, shaderAccent.R, shaderAccent.G, shaderAccent.B)) : StormThemeBrushes.RowSurface,
                    BorderBrush = sel ? new SolidColorBrush(shaderAccent) : StormThemeBrushes.SubtleBorder,
                    BorderThickness = new Thickness(1),
                    Child = new TextBlock { Text = catLabel, FontSize = 11, FontWeight = sel ? FontWeight.Bold : FontWeight.Medium, Foreground = sel ? StormThemeBrushes.PrimaryText : StormThemeBrushes.SecondaryText }
                };
                pill.PointerPressed += (_, _) => { activeCategory = catKey; RefreshShaderGalleryUi(); };
                catRow.Children.Add(pill);
            }

            shaderCardsHost.Children.Clear();
            string q = shaderQuery.Trim();
            foreach (var entry in catalogEntries)
            {
                if (activeCategory != "all" && !string.Equals(entry.Category, activeCategory, StringComparison.Ordinal)) continue;
                if (!string.IsNullOrEmpty(q) && !entry.Title.Contains(q, StringComparison.OrdinalIgnoreCase) && !entry.Desc.Contains(q, StringComparison.OrdinalIgnoreCase)) continue;
                bool selected = !string.IsNullOrEmpty(selectedEntryId) &&
                    string.Equals(entry.Id, selectedEntryId, StringComparison.Ordinal);
                var card = new Border
                {
                    Padding = new Thickness(10, 6),
                    CornerRadius = new CornerRadius(8),
                    Cursor = new Cursor(StandardCursorType.Hand),
                    Background = selected ? new SolidColorBrush(Color.FromArgb(36, shaderAccent.R, shaderAccent.G, shaderAccent.B)) : StormThemeBrushes.RowSurface,
                    BorderBrush = selected ? new SolidColorBrush(shaderAccent) : StormThemeBrushes.SubtleBorder,
                    BorderThickness = new Thickness(1),
                    Child = new StackPanel
                    {
                        Spacing = 2,
                        Children =
                        {
                            new TextBlock { Text = entry.Title, FontSize = 11.5, FontWeight = FontWeight.Bold, Foreground = selected ? new SolidColorBrush(shaderAccent) : StormThemeBrushes.PrimaryText },
                            new TextBlock { Text = entry.Desc, FontSize = 10.5, Foreground = StormThemeBrushes.SecondaryText, TextTrimming = TextTrimming.CharacterEllipsis }
                        }
                    }
                };
                card.PointerPressed += (_, _) =>
                {
                    stagedCustomShader = entry.CustomPath;
                    stagedFilter = entry.Filter;
                    RefreshShaderGalleryUi();
                };
                shaderCardsHost.Children.Add(card);
            }
        }

        applyShaderBtn.Click += (_, _) =>
        {
            if (!applyShaderBtn.IsEnabled) return;
            var filterToApply = stagedFilter;
            if (s.OptimizationProfile == StormOptimizationProfile.Lite && filterToApply == StormVideoFilter.Fsr3)
            {
                filterToApply = StormVideoFilter.Bilinear;
                _fsr3BlockedNotice = true;
            }
            else
            {
                _fsr3BlockedNotice = false;
            }
            s.VideoFilter = filterToApply;
            s.GbOverlayProfile.LcdFilter = filterToApply;
            s.GbcOverlayProfile.LcdFilter = filterToApply;
            s.GbaOverlayProfile.LcdFilter = filterToApply;
            s.PokemonMiniOverlayProfile.LcdFilter = filterToApply;
            s.GbOverlayProfile.RetroArchShaderPath = stagedCustomShader;
            s.GbcOverlayProfile.RetroArchShaderPath = stagedCustomShader;
            s.GbaOverlayProfile.RetroArchShaderPath = stagedCustomShader;
            s.PokemonMiniOverlayProfile.RetroArchShaderPath = stagedCustomShader;
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
            CommitSave();
            Dispatcher.UIThread.Post(ReloadActiveTabPreservingScroll);
        };
        cancelShaderBtn.Click += (_, _) =>
        {
            if (!cancelShaderBtn.IsEnabled) return;
            stagedFilter = s.VideoFilter;
            stagedCustomShader = activeShaderPath;
            RefreshShaderGalleryUi();
        };
        shaderSearchBox.TextChanged += (_, _) =>
        {
            shaderQuery = shaderSearchBox.Text ?? string.Empty;
            RefreshShaderGalleryUi();
        };

        var applyRow = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8 };
        applyRow.Children.Add(applyShaderBtn);
        applyRow.Children.Add(cancelShaderBtn);
        shaderPanel.Children.Add(catRow);
        shaderPanel.Children.Add(shaderSearchBox);
        shaderPanel.Children.Add(shaderScroll);
        shaderPanel.Children.Add(previewBox);
        shaderPanel.Children.Add(activeShaderLabel);
        shaderPanel.Children.Add(applyRow);
        RefreshShaderGalleryUi();
        p.Children.Add(shaderPanel);
    }

    private static string GetActiveRetroArchShaderPath(NeogeoAppSettings s)
    {
        if (StormNeogeoUiState.Instance.IsEmulationActive)
        {
            return s.GetOverlayProfileForPlatform(StormNeogeoUiState.Instance.Emulator.ActivePlatform).RetroArchShaderPath ?? string.Empty;
        }
        if (!string.IsNullOrWhiteSpace(s.GbaOverlayProfile.RetroArchShaderPath)) return s.GbaOverlayProfile.RetroArchShaderPath;
        if (!string.IsNullOrWhiteSpace(s.GbcOverlayProfile.RetroArchShaderPath)) return s.GbcOverlayProfile.RetroArchShaderPath;
        if (!string.IsNullOrWhiteSpace(s.GbOverlayProfile.RetroArchShaderPath)) return s.GbOverlayProfile.RetroArchShaderPath;
        if (!string.IsNullOrWhiteSpace(s.PokemonMiniOverlayProfile.RetroArchShaderPath)) return s.PokemonMiniOverlayProfile.RetroArchShaderPath;
        return string.Empty;
    }

    private static string FormatActiveFsrBanner(NeogeoAppSettings s)
    {
        string baseText = s.VideoFilter == StormVideoFilter.Fsr3
            ? NeogeoLoc.T("FsrInterlockActiveFsr3")
            : NeogeoLoc.T("FsrInterlockActiveFsr1");
        string qualityLabel = NeogeoLoc.T($"FsrQuality{Math.Clamp(s.FsrQualityMode, 0, 5)}");
        string summary = $"{baseText} | {qualityLabel} | {s.FsrSharpness}%";
        return s.FrameGeneration
            ? $"{summary} + {NeogeoLoc.T("FsrInterlockFrameGenActive")}"
            : summary;
    }

    private Border BuildVideoInterlockBanner(NeogeoAppSettings s, bool isLiteProfile, string activeShaderPath, bool canTuneFsr, out TextBlock? bannerText)
    {
        bannerText = null;
        bool hasCustomShader = !string.IsNullOrWhiteSpace(activeShaderPath);
        Color borderColor;
        Color bgColor;
        IBrush textBrush;
        string message;
        string? actionLabel = null;
        Action? actionCallback = null;

        if (isLiteProfile)
        {
            borderColor = Color.Parse("#F59E0B");
            bgColor = Color.FromArgb(42, 245, 158, 11);
            textBrush = GetWarningTextBrush();
            message = NeogeoLoc.T("FsrInterlockLiteBanner");
            actionLabel = NeogeoLoc.T("FsrInterlockSwitchBalancedBtn");
            actionCallback = () =>
            {
                s.OptimizationProfile = StormOptimizationProfile.Balanced;
                s.RewindEnabled = true;
                _fsr3BlockedNotice = false;
                StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
                CommitSave();
                Dispatcher.UIThread.Post(ReloadActiveTabPreservingScroll);
            };
        }
        else if (hasCustomShader)
        {
            borderColor = Color.Parse("#F59E0B");
            bgColor = Color.FromArgb(42, 245, 158, 11);
            textBrush = GetWarningTextBrush();
            message = string.Format(NeogeoLoc.T("FsrInterlockShaderBanner"), Path.GetFileName(activeShaderPath));
            actionLabel = NeogeoLoc.T("FsrInterlockResetShaderBtn");
            actionCallback = () =>
            {
                if (StormNeogeoUiState.Instance.IsEmulationActive)
                {
                    s.GetOverlayProfileForPlatform(StormNeogeoUiState.Instance.Emulator.ActivePlatform).RetroArchShaderPath = string.Empty;
                }
                else
                {
                    s.GbOverlayProfile.RetroArchShaderPath = string.Empty;
                    s.GbcOverlayProfile.RetroArchShaderPath = string.Empty;
                    s.GbaOverlayProfile.RetroArchShaderPath = string.Empty;
                    s.PokemonMiniOverlayProfile.RetroArchShaderPath = string.Empty;
                }
                StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
                CommitSave();
                Dispatcher.UIThread.Post(ReloadActiveTabPreservingScroll);
            };
        }
        else if (canTuneFsr)
        {
            borderColor = Color.Parse("#10B981");
            bgColor = Color.FromArgb(40, 16, 185, 129);
            textBrush = GetSuccessTextBrush();
            message = FormatActiveFsrBanner(s);
        }
        else
        {
            return new Border
            {
                Padding = new Thickness(12, 8),
                Margin = new Thickness(0, 2, 0, 4),
                CornerRadius = new CornerRadius(8),
                Background = StormThemeBrushes.RowSurface,
                BorderBrush = StormThemeBrushes.SubtleBorder,
                BorderThickness = new Thickness(1),
                Child = new TextBlock
                {
                    Text = NeogeoLoc.T("FsrInterlockSelectFsrHint"),
                    FontSize = 11,
                    Foreground = StormThemeBrushes.SecondaryText,
                    TextWrapping = TextWrapping.Wrap
                }
            };
        }

        var rowPanel = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto"), ColumnSpacing = 12 };
        bannerText = new TextBlock
        {
            Text = message,
            FontSize = 11.5,
            FontWeight = FontWeight.SemiBold,
            Foreground = textBrush,
            TextWrapping = TextWrapping.Wrap,
            VerticalAlignment = VerticalAlignment.Center
        };
        rowPanel.Children.Add(bannerText);
        if (!string.IsNullOrEmpty(actionLabel) && actionCallback != null)
        {
            var btn = new AuroraVolumetricButton
            {
                Height = 30,
                Padding = new Thickness(12, 0),
                VerticalAlignment = VerticalAlignment.Center
            };
            btn.Content = new TextBlock
            {
                Text = actionLabel,
                FontSize = 11,
                FontWeight = FontWeight.SemiBold,
                Foreground = StormThemeBrushes.PrimaryText,
                VerticalAlignment = VerticalAlignment.Center
            };
            btn.Click += (_, _) => actionCallback();
            rowPanel.Children.Add(btn);
            Grid.SetColumn(btn, 1);
        }

        return new Border
        {
            Padding = new Thickness(12, 8),
            Margin = new Thickness(0, 2, 0, 4),
            CornerRadius = new CornerRadius(10),
            Background = new SolidColorBrush(bgColor),
            BorderBrush = new SolidColorBrush(borderColor),
            BorderThickness = new Thickness(1),
            Child = rowPanel
        };
    }

    private void BuildCoversBadgesTab(StackPanel p)
    {
        var s = StormNeogeoUiState.Instance.Settings;
        var lib = StormNeogeoUiState.Instance.Library;
        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("RomFoldersTitle")));
        p.Children.Add(BuildRomFoldersCard(s));
        var sgwCard = new Border
        {
            Padding = new Thickness(12, 10),
            Margin = new Thickness(0, 6, 0, 4),
            CornerRadius = new CornerRadius(10),
            Background = StormThemeBrushes.RowSurface,
            BorderBrush = StormThemeBrushes.SubtleBorder,
            BorderThickness = new Thickness(1),
        };
        var sgwCol = new StackPanel { Spacing = 4 };
        sgwCol.Children.Add(CreateCheck(NeogeoLoc.T("SgwDirectPlayTitle"), s.SgwDirectPlayEnabled, v =>
        {
            s.SgwDirectPlayEnabled = v;
            CommitSave();
            if (v)
            {
                _ = StormNeogeoUiState.Instance.RefreshCatalogAndUpdatesAsync(forceRefresh: false);
            }
            else
            {
                StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
            }
        }));
        sgwCol.Children.Add(new TextBlock
        {
            Text = NeogeoLoc.T("SgwDirectPlayDesc"),
            FontSize = 11,
            Foreground = StormThemeBrushes.SecondaryText,
            TextWrapping = TextWrapping.Wrap,
            Margin = new Thickness(46, 0, 0, 0),
        });
        sgwCard.Child = sgwCol;
        p.Children.Add(sgwCard);
        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("SecCoversTitle")));
        p.Children.Add(CreateCheck(NeogeoLoc.T("OptLibretroCovers"), s.ShowLibretroCovers, v =>
        {
            s.ShowLibretroCovers = v;
            s.AutoFetchCovers = v;
            lib.ConfigureCoverSources(s.ShowLibretroCovers, s.ShowRaCovers, s.RetroAchievementsUsername, s.RetroAchievementsToken);
            if (v) _ = lib.PreloadAllMissingCoversAsync(s);
        }));
        p.Children.Add(CreateCheck(NeogeoLoc.T("OptRaCovers"), s.ShowRaCovers, v =>
        {
            s.ShowRaCovers = v;
            lib.ConfigureCoverSources(s.ShowLibretroCovers, s.ShowRaCovers, s.RetroAchievementsUsername, s.RetroAchievementsToken);
            if (v) _ = lib.PreloadAllMissingCoversAsync(s);
        }));

        var covActions = new WrapPanel { Orientation = Orientation.Horizontal, Margin = new Thickness(0, 6, 0, 4) };
        var fetchBtn = new AuroraVolumetricButton { IsHero = true, Height = 34, Padding = new Thickness(14, 0), Margin = new Thickness(0, 0, 10, 4) };
        fetchBtn.Content = new TextBlock { Text = NeogeoLoc.T("BtnFetchCoversNow"), FontSize = 11.5, FontWeight = FontWeight.Bold, Foreground = Brushes.White, VerticalAlignment = VerticalAlignment.Center };
        fetchBtn.Click += (_, _) =>
        {
            if (!s.ShowLibretroCovers && !s.ShowRaCovers)
            {
                s.ShowLibretroCovers = true;
                s.AutoFetchCovers = true;
            }
            lib.ConfigureCoverSources(s.ShowLibretroCovers, s.ShowRaCovers, s.RetroAchievementsUsername, s.RetroAchievementsToken);
            CommitSave();
            _ = lib.PreloadAllMissingCoversAsync(s);
            StormNeogeoUiState.Instance.NotifyStatus(NeogeoLoc.T("SetDownloadingCovers"));
            LoadTab(_activeTabIndex);
        };
        covActions.Children.Add(fetchBtn);

        var clearBtn = new AuroraVolumetricButton { Height = 34, Padding = new Thickness(14, 0), Margin = new Thickness(0, 0, 0, 4) };
        clearBtn.Content = new TextBlock { Text = NeogeoLoc.T("BtnClearCoverCache"), FontSize = 11.5, FontWeight = FontWeight.SemiBold, Foreground = StormThemeBrushes.PrimaryText, VerticalAlignment = VerticalAlignment.Center };
        clearBtn.Click += (_, _) =>
        {
            int removed = lib.ClearCoverCache();
            StormNeogeoUiState.Instance.NotifyStatus(NeogeoLoc.Format("SetCoverCacheClearedFmt", removed));
            CommitSave();
        };
        covActions.Children.Add(clearBtn);
        p.Children.Add(covActions);

        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("SecBadgesTitle")));
        p.Children.Add(CreateCheck(NeogeoLoc.T("OptRegionBadge"), s.ShowRegionBadge, v => s.ShowRegionBadge = v));
        p.Children.Add(CreateCheck(NeogeoLoc.T("OptHardwareBadges"), s.ShowHardwareBadges, v => s.ShowHardwareBadges = v));
        p.Children.Add(CreateCheck(NeogeoLoc.T("OptRaBadge"), s.ShowRaBadge, v => s.ShowRaBadge = v));
    }

    private void BuildMultiplayerTab(StackPanel p)
    {
        var s = StormNeogeoUiState.Instance.Settings;
        var emu = StormNeogeoUiState.Instance.Emulator;
        var status = emu.GetLinkStatus();

        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("MpSectionTitle")));

        var stBanner = new Border
        {
            Padding = new Thickness(12, 9),
            CornerRadius = new CornerRadius(10),
            Background = status.Connected ? new SolidColorBrush(Color.FromArgb(45, 16, 185, 129)) : StormThemeBrushes.RowSurface,
            BorderBrush = status.Connected ? new SolidColorBrush(Color.Parse("#10B981")) : StormThemeBrushes.SubtleBorder,
            BorderThickness = new Thickness(1)
        };
        var stCol = new StackPanel { Spacing = 2 };
        stCol.Children.Add(new TextBlock
        {
            Text = status.Mode == StormLinkMode.None
                ? NeogeoLoc.Format("MpUiStatusFmt", NeogeoLoc.T("MpDisconnected"))
                : NeogeoLoc.Format("MpUiActiveLineFmt", status.Mode, status.PlayerCount, status.Port, status.PingMs),
            FontSize = 12.5,
            FontWeight = FontWeight.Bold,
            Foreground = status.Connected ? GetSuccessTextBrush() : StormThemeBrushes.PrimaryText,
            TextWrapping = TextWrapping.Wrap
        });
        stCol.Children.Add(new TextBlock
        {
            Text = string.IsNullOrWhiteSpace(status.StatusText) ? NeogeoLoc.T("MpUiBannerDesc") : status.StatusText,
            FontSize = 11,
            Foreground = StormThemeBrushes.SecondaryText,
            TextWrapping = TextWrapping.Wrap
        });
        stBanner.Child = stCol;
        p.Children.Add(stBanner);

        StormLinkMode[] modes =
        [
            StormLinkMode.LanHost, StormLinkMode.LanClient,
            StormLinkMode.WirelessHost, StormLinkMode.WirelessClient,
            StormLinkMode.IrHost, StormLinkMode.IrClient,
            StormLinkMode.DolphinJoyBus, StormLinkMode.GbPrinter, StormLinkMode.LocalLoopback
        ];
        string[] modeLabels =
        [
            NeogeoLoc.T("MpModeLanHost"), NeogeoLoc.T("MpModeLanClient"),
            NeogeoLoc.T("MpModeWirelessHost"), NeogeoLoc.T("MpModeWirelessClient"),
            NeogeoLoc.T("MpModeIrHost"), NeogeoLoc.T("MpModeIrClient"),
            NeogeoLoc.T("MpModeDolphin"), NeogeoLoc.T("MpModePrinter"), NeogeoLoc.T("MpModeLoopback")
        ];
        int mIdx = Math.Max(0, Array.IndexOf(modes, _mpSelectedMode));
        p.Children.Add(CreateCombo(NeogeoLoc.T("MpUiLinkModeLabel"), modeLabels, mIdx, i => { _mpSelectedMode = modes[i]; LoadTab(_activeTabIndex); }));
        p.Children.Add(CreateTextRow(NeogeoLoc.T("MpUiRoomNameLabel"), s.MultiplayerRoomName, t => s.MultiplayerRoomName = t));
        p.Children.Add(CreateTextRow(NeogeoLoc.T("MpUiHostIpLabel"), _mpSelectedMode == StormLinkMode.DolphinJoyBus ? s.DolphinIp : s.MultiplayerLastHostIp, t =>
        {
            if (_mpSelectedMode == StormLinkMode.DolphinJoyBus) s.DolphinIp = t;
            else s.MultiplayerLastHostIp = t;
        }));
        p.Children.Add(CreateTextRow(NeogeoLoc.T("MpUiPortLabel"), (_mpSelectedMode == StormLinkMode.DolphinJoyBus ? s.DolphinDataPort : s.MultiplayerPort).ToString(), t =>
        {
            if (int.TryParse(t, out int pv) && pv is >= 1024 and <= 65535)
            {
                if (_mpSelectedMode == StormLinkMode.DolphinJoyBus) s.DolphinDataPort = pv;
                else s.MultiplayerPort = pv;
            }
        }));
        p.Children.Add(CreateTextRow(NeogeoLoc.T("MpDolphinClockPort"), s.DolphinClockPort.ToString(), t =>
        {
            if (int.TryParse(t, out int pv) && pv is >= 1024 and <= 65535)
            {
                s.DolphinClockPort = pv;
            }
        }));

        var btnWrap = new WrapPanel { Orientation = Orientation.Horizontal, Margin = new Thickness(0, 6, 0, 2) };
        var startBtn = new AuroraVolumetricButton { IsHero = true, Height = 34, Padding = new Thickness(14, 0), Margin = new Thickness(0, 0, 8, 6) };
        startBtn.Content = new TextBlock { Text = NeogeoLoc.T("MpBtnConnect"), FontSize = 11.5, FontWeight = FontWeight.Bold, Foreground = Brushes.White, VerticalAlignment = VerticalAlignment.Center };
        startBtn.Click += async (_, _) =>
        {
            CommitSave();
            string ip = _mpSelectedMode == StormLinkMode.DolphinJoyBus ? s.DolphinIp : s.MultiplayerLastHostIp;
            int port = _mpSelectedMode == StormLinkMode.DolphinJoyBus ? s.DolphinDataPort : s.MultiplayerPort;
            int clk = _mpSelectedMode == StormLinkMode.DolphinJoyBus ? s.DolphinClockPort : 0;
            _mpFeedback = NeogeoLoc.Format("MpUiConnectingFmt", _mpSelectedMode);
            LoadTab(_activeTabIndex);
            bool ok = await emu.StartLinkAsync(_mpSelectedMode, ip, port, clk, s.MultiplayerRoomName);
            await Dispatcher.UIThread.InvokeAsync(() =>
            {
                _mpFeedback = ok ? NeogeoLoc.Format("MpUiStartedFmt", _mpSelectedMode) : NeogeoLoc.T("MpUiStartHint");
                LoadTab(_activeTabIndex);
            });
        };
        btnWrap.Children.Add(startBtn);

        var stopBtn = new AuroraVolumetricButton { Height = 34, Padding = new Thickness(14, 0), Margin = new Thickness(0, 0, 8, 6) };
        stopBtn.Content = new TextBlock { Text = NeogeoLoc.T("MpBtnDisconnect"), FontSize = 11.5, FontWeight = FontWeight.SemiBold, Foreground = StormThemeBrushes.PrimaryText, VerticalAlignment = VerticalAlignment.Center };
        stopBtn.Click += (_, _) =>
        {
            emu.StopLink();
            _mpFeedback = NeogeoLoc.T("MpDisconnected");
            LoadTab(_activeTabIndex);
        };
        btnWrap.Children.Add(stopBtn);

        var scanBtn = new AuroraVolumetricButton { Height = 34, Padding = new Thickness(14, 0), Margin = new Thickness(0, 0, 0, 6) };
        scanBtn.Content = new TextBlock { Text = NeogeoLoc.T("MpBtnScanLan"), FontSize = 11.5, FontWeight = FontWeight.SemiBold, Foreground = StormThemeBrushes.PrimaryText, VerticalAlignment = VerticalAlignment.Center };
        scanBtn.Click += async (_, _) =>
        {
            _mpFeedback = NeogeoLoc.T("MpUiScanningLan");
            LoadTab(_activeTabIndex);
            var found = await Task.Run(() => emu.DiscoverLanRooms(1200));
            await Dispatcher.UIThread.InvokeAsync(() =>
            {
                _discoveredRooms.Clear();
                _discoveredRooms.AddRange(found);
                _mpFeedback = found.Count > 0 ? NeogeoLoc.Format("MpUiFoundRoomsFmt", found.Count) : NeogeoLoc.T("MpUiNoRooms");
                LoadTab(_activeTabIndex);
            });
        };
        btnWrap.Children.Add(scanBtn);
        p.Children.Add(btnWrap);

        if (!string.IsNullOrWhiteSpace(_mpFeedback))
        {
            p.Children.Add(new TextBlock { Text = _mpFeedback, FontSize = 11.5, Foreground = StormThemeBrushes.AccentSecondary, TextWrapping = TextWrapping.Wrap });
        }

        foreach (var room in _discoveredRooms)
        {
            var rBorder = new Border
            {
                Padding = new Thickness(10, 7),
                CornerRadius = new CornerRadius(8),
                Background = StormThemeBrushes.RowSurface,
                BorderBrush = StormThemeBrushes.Accent,
                BorderThickness = new Thickness(1),
                Cursor = new Cursor(StandardCursorType.Hand)
            };
            var rg = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto") };
            rg.Children.Add(new TextBlock
            {
                Text = $"{room.RoomName} ({room.HostIp}:{room.Port}) - {room.GameTitle} [{room.PlayerCount}/{room.MaxPlayers}]",
                FontSize = 11.5,
                Foreground = StormThemeBrushes.PrimaryText,
                VerticalAlignment = VerticalAlignment.Center,
                TextWrapping = TextWrapping.Wrap
            });
            var joinLbl = new TextBlock { Text = NeogeoLoc.T("MpUiJoinArrow"), FontSize = 11, FontWeight = FontWeight.Bold, Foreground = StormThemeBrushes.Accent, VerticalAlignment = VerticalAlignment.Center };
            rg.Children.Add(joinLbl);
            Grid.SetColumn(joinLbl, 1);
            rBorder.Child = rg;
            rBorder.PointerPressed += async (_, _) =>
            {
                s.MultiplayerLastHostIp = room.HostIp;
                s.MultiplayerPort = room.Port;
                _mpSelectedMode = room.Mode == StormLinkMode.WirelessHost ? StormLinkMode.WirelessClient : (room.Mode == StormLinkMode.IrHost ? StormLinkMode.IrClient : StormLinkMode.LanClient);
                CommitSave();
                await emu.StartLinkAsync(_mpSelectedMode, room.HostIp, room.Port, 0, room.RoomName);
                await Dispatcher.UIThread.InvokeAsync(() => LoadTab(_activeTabIndex));
            };
            p.Children.Add(rBorder);
        }
    }

    private void BuildAudioTab(StackPanel p)
    {
        var s = StormNeogeoUiState.Instance.Settings;
        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("AudSecDsp")));
        p.Children.Add(CreateCombo(NeogeoLoc.T("AudHpLabel"), [NeogeoLoc.T("AudHpOff"), NeogeoLoc.T("AudHpAcc"), NeogeoLoc.T("AudHpDc")], (int)s.AudioHighpassMode, i => s.AudioHighpassMode = (StormAudioHighpassMode)i));
        p.Children.Add(CreateCombo(NeogeoLoc.T("AudInterpLabel"), [NeogeoLoc.T("AudInterpNear"), NeogeoLoc.T("AudInterpLin"), NeogeoLoc.T("AudInterpHerm")], (int)s.AudioInterpMode, i => s.AudioInterpMode = (StormAudioInterpMode)i));
        p.Children.Add(CreateCheck(NeogeoLoc.T("AudDrcLabel"), s.DynamicRateControl, v => s.DynamicRateControl = v));
        p.Children.Add(CreateCheck(NeogeoLoc.T("AudMuteLabel"), s.AudioMuted, v => s.AudioMuted = v));
        p.Children.Add(CreateCheck(NeogeoLoc.T("AudMuteFfLabel"), s.MuteAudioOnFastForward, v => s.MuteAudioOnFastForward = v));
        p.Children.Add(CreateSlider(NeogeoLoc.T("AudMasterVolLabel"), 0.0, 2.0, s.MasterVolume, "x", v => s.MasterVolume = (float)v));

        string[] chLabels = [NeogeoLoc.T("AudCh1"), NeogeoLoc.T("AudCh2"), NeogeoLoc.T("AudCh3"), NeogeoLoc.T("AudCh4"), NeogeoLoc.T("AudCh5"), NeogeoLoc.T("AudCh6")];
        for (int i = 0; i < 6; i++)
        {
            int idx = i;
            p.Children.Add(CreateSlider(chLabels[idx], 0.0, 1.5, s.ChannelVolumes[idx], "x", v => s.ChannelVolumes[idx] = (float)v));
        }

                string panoTitle = NeogeoLoc.T("AudStereoPanoramaTitle");
        var panoLabel = new TextBlock
        {
            Text = s.AudioStereoPanorama <= 0
                ? $"{panoTitle}: {NeogeoLoc.T("CommonOffState")}"
                : $"{panoTitle}: {s.AudioStereoPanorama}/12",
            FontSize = 11.5,
            FontWeight = FontWeight.SemiBold,
            Foreground = StormThemeBrushes.PrimaryText,
        };
        var panoSlider = new Slider
        {
            Minimum = 0,
            Maximum = 12,
            TickFrequency = 1,
            IsSnapToTickEnabled = true,
            Value = Math.Clamp(s.AudioStereoPanorama, 0, 12),
        };
        panoSlider.PropertyChanged += (_, ch) =>
        {
            if (ch.Property == RangeBase.ValueProperty)
            {
                int lvl = Math.Clamp((int)Math.Round(panoSlider.Value), 0, 12);
                s.AudioStereoPanorama = lvl;
                panoLabel.Text = lvl <= 0
                    ? $"{panoTitle}: {NeogeoLoc.T("CommonOffState")}"
                    : $"{panoTitle}: {lvl}/12";
                ScheduleDebouncedSave();
            }
        };
        var panoCard = new Border
        {
            Padding = new Thickness(12, 10),
            CornerRadius = new CornerRadius(10),
            Background = StormThemeBrushes.RowSurface,
            BorderBrush = StormThemeBrushes.SubtleBorder,
            BorderThickness = new Thickness(1),
            Child = new StackPanel { Spacing = 6, Children = { panoLabel, panoSlider } },
        };
        p.Children.Add(panoCard);
        p.Children.Add(CreateCheck(NeogeoLoc.T("AudUiSoundsLabel"), s.UiTactileAudioEnabled, v =>
        {
            s.UiTactileAudioEnabled = v;
            AuroraTactileFeedbackService.Instance.Enabled = v;
        }));
    }

    private void BuildSkinsSummaryTab(StackPanel p)
    {
        var s = StormNeogeoUiState.Instance.Settings;
        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("SetSecSkins")));
        p.Children.Add(CreateCheck(NeogeoLoc.T("SetSkinEnable3d"), s.ConsoleSkinEnabled, v => { s.ConsoleSkinEnabled = v; if (v) { s.GetOverlayProfileForPlatform(StormPlatform.None).BezelTheme = SystemBezelTheme.None; } StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged(); }));
        p.Children.Add(CreateCombo(NeogeoLoc.T("SetSkinGbLabel"), Enum.GetNames<GbConsoleSkin>().Select(n => n == "None" ? NeogeoLoc.T("SkinNoneLabel") : n).ToArray(), (int)s.GbConsoleSkin, i => { s.GbConsoleSkin = (GbConsoleSkin)i; if (i != 0) s.ConsoleSkinEnabled = true; StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged(); }));
        p.Children.Add(CreateCombo(NeogeoLoc.T("SetSkinGbcLabel"), Enum.GetNames<GbcConsoleSkin>().Select(n => n == "None" ? NeogeoLoc.T("SkinNoneLabel") : n).ToArray(), (int)s.GbcConsoleSkin, i => { s.GbcConsoleSkin = (GbcConsoleSkin)i; if (i != 0) s.ConsoleSkinEnabled = true; StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged(); }));
        p.Children.Add(CreateCombo(NeogeoLoc.T("SetSkinGbaLabel"), Enum.GetNames<GbaConsoleSkin>().Select(n => n == "None" ? NeogeoLoc.T("SkinNoneLabel") : n).ToArray(), (int)s.GbaConsoleSkin, i => { s.GbaConsoleSkin = (GbaConsoleSkin)i; if (i != 0) s.ConsoleSkinEnabled = true; StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged(); }));
        p.Children.Add(CreateCombo(NeogeoLoc.T("SetSkinPmLabel"), Enum.GetNames<PokemonMiniConsoleSkin>().Select(n => n == "None" ? NeogeoLoc.T("SkinNoneLabel") : n).ToArray(), (int)s.PokemonMiniConsoleSkin, i => { s.PokemonMiniConsoleSkin = (PokemonMiniConsoleSkin)i; if (i != 0) s.ConsoleSkinEnabled = true; StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged(); }));
        p.Children.Add(CreateCheck(NeogeoLoc.T("SetSkinDimLabel"), s.SkinNightDimming, v => { s.SkinNightDimming = v; StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged(); }));

        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("BezelSectionTitle")));
        string[] bezelNames =
        [
            NeogeoLoc.T("BezelStyleNone"),
            NeogeoLoc.T("BezelStyleHardwareArt"),
            NeogeoLoc.T("BezelStyleCartridge"),
            NeogeoLoc.T("BezelStyleSuperBorder"),
            NeogeoLoc.T("BezelStyleCyberArcade"),
            NeogeoLoc.T("BezelStyleMuseumDark"),
            NeogeoLoc.T("BezelStyleRetroMagazine"),
            NeogeoLoc.T("BezelStyleCustom")
        ];
        var activeProf = s.GetOverlayProfileForPlatform(StormNeogeoUiState.Instance.Emulator.ActivePlatform == StormPlatform.None ? StormPlatform.Gba : StormNeogeoUiState.Instance.Emulator.ActivePlatform);
        p.Children.Add(CreateCombo(NeogeoLoc.T("BezelThemeLabel"), bezelNames, (int)activeProf.BezelTheme, i =>
        {
            var theme = (SystemBezelTheme)i;
            if (theme != SystemBezelTheme.None) { s.ConsoleSkinEnabled = false; }
            foreach (var plat in new[] { StormPlatform.Gb, StormPlatform.Gbc, StormPlatform.Gba, StormPlatform.PokemonMini })
            {
                s.GetOverlayProfileForPlatform(plat).BezelTheme = theme;
            }
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
        }));

        var openStudioBtn = new AuroraVolumetricButton { IsHero = true, Height = 38, Padding = new Thickness(18, 0), HorizontalAlignment = HorizontalAlignment.Left, Margin = new Thickness(0, 6, 0, 0) };
        openStudioBtn.Content = new TextBlock { Text = NeogeoLoc.T("SetOpenStudioBtn"), FontSize = 12, FontWeight = FontWeight.Bold, Foreground = Brushes.White, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center };
        openStudioBtn.Click += (_, _) => StormNeogeoUiState.Instance.SetNavSection(NavSectionKind.SkinsAndOverlays);
        p.Children.Add(openStudioBtn);
    }

    private void BuildInputTab(StackPanel p)
    {
        var s = StormNeogeoUiState.Instance.Settings;
        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("SetSecKeyboard")));

        var playerSwitchRow = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8, Margin = new Thickness(0, 2, 0, 6) };
        var p1BindBtn = new AuroraVolumetricButton { IsHero = _activeBindingPlayer == 1, Height = 32, Padding = new Thickness(14, 0) };
        p1BindBtn.Content = new TextBlock { Text = NeogeoLoc.T("Player1Title"), FontSize = 11.5, FontWeight = FontWeight.Bold, Foreground = _activeBindingPlayer == 1 ? Brushes.White : StormThemeBrushes.PrimaryText, VerticalAlignment = VerticalAlignment.Center };
        p1BindBtn.Click += (_, _) => { _activeBindingPlayer = 1; _listeningActionKey = null; ReloadActiveTabPreservingScroll(); };
        var p2BindBtn = new AuroraVolumetricButton { IsHero = _activeBindingPlayer == 2, Height = 32, Padding = new Thickness(14, 0) };
        p2BindBtn.Content = new TextBlock { Text = NeogeoLoc.T("Player2Title"), FontSize = 11.5, FontWeight = FontWeight.Bold, Foreground = _activeBindingPlayer == 2 ? Brushes.White : StormThemeBrushes.PrimaryText, VerticalAlignment = VerticalAlignment.Center };
        p2BindBtn.Click += (_, _) => { _activeBindingPlayer = 2; _listeningActionKey = null; ReloadActiveTabPreservingScroll(); };
        playerSwitchRow.Children.Add(p1BindBtn);
        playerSwitchRow.Children.Add(p2BindBtn);
        p.Children.Add(playerSwitchRow);

        var activeMap = _activeBindingPlayer == 2 ? s.Player2KeyBindings : s.KeyBindings;
        var grid = new UniformGrid { Columns = _isWideInputCols ? 2 : 1 };
        _inputBindingsGrid = grid;
        (string Key, string Label)[] allBindings =
        [
            ("Up", NeogeoLoc.T("KeyUpLabel")),
            ("Down", NeogeoLoc.T("KeyDownLabel")),
            ("Left", NeogeoLoc.T("KeyLeftLabel")),
            ("Right", NeogeoLoc.T("KeyRightLabel")),
            ("A", NeogeoLoc.T("KeyALabel")),
            ("B", NeogeoLoc.T("KeyBLabel")),
            ("L", NeogeoLoc.T("KeyLLabel")),
            ("R", NeogeoLoc.T("KeyRLabel")),
            ("Start", NeogeoLoc.T("KeyStartLabel")),
            ("Select", NeogeoLoc.T("KeySelectLabel")),
            ("TurboA", NeogeoLoc.T("KeyTurboALabel")),
            ("TurboB", NeogeoLoc.T("KeyTurboBLabel")),
            ("TurboL", NeogeoLoc.T("KeyTurboLLabel")),
            ("TurboR", NeogeoLoc.T("KeyTurboRLabel")),
            ("C", NeogeoLoc.T("KeyCLabel")),
            ("Power", NeogeoLoc.T("KeyPowerLabel")),
            ("Shake", NeogeoLoc.T("KeyShakeLabel")),
            ("OpenMenu", NeogeoLoc.T("KeyOpenMenu")),
            ("FastForward", NeogeoLoc.T("KeyFfLabel")),
            ("HoldFastForward", NeogeoLoc.T("KeyHoldFastForward")),
            ("ToggleTouchControls", NeogeoLoc.T("KeyToggleTouch")),
            ("LockScreenView", NeogeoLoc.T("KeyLockScreenView")),
            ("Rewind", NeogeoLoc.T("KeyRewindLabel")),
            ("QuickSave", NeogeoLoc.T("MenuQuickSave")),
            ("QuickLoad", NeogeoLoc.T("MenuQuickLoad")),
            ("SlowMotion", NeogeoLoc.T("KeySlowMotionLabel")),
            ("FrameAdvance", NeogeoLoc.T("KeyFrameAdvanceLabel"))
        ];
        var bindings = _activeBindingPlayer == 2 ? allBindings.Take(10).ToArray() : allBindings;

        foreach (var b in bindings)
        {
            string currentKey = activeMap.TryGetValue(b.Key, out string? k) ? k : "-";
            bool listening = _listeningActionKey == b.Key;

            var row = new Border
            {
                Margin = new Thickness(0, 3, 8, 3),
                Padding = new Thickness(10, 6),
                CornerRadius = new CornerRadius(10),
                Background = StormThemeBrushes.RowSurface,
                BorderBrush = listening ? StormThemeBrushes.Accent : StormThemeBrushes.SubtleBorder,
                BorderThickness = new Thickness(1),
                Cursor = new Cursor(StandardCursorType.Hand)
            };
            var rg = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto") };
            rg.Children.Add(new TextBlock
            {
                Text = b.Label,
                FontSize = 11.5,
                Foreground = StormThemeBrushes.BodyText,
                VerticalAlignment = VerticalAlignment.Center,
                TextWrapping = TextWrapping.Wrap,
                Margin = new Thickness(0, 0, 8, 0)
            });

            var keyCap = Create3DPhysicalKeyBadge(listening ? NeogeoLoc.T("SetPressKeyWait") : currentKey, listening);
            rg.Children.Add(keyCap);
            Grid.SetColumn(keyCap, 1);

            row.Child = rg;
            row.PointerPressed += (_, _) =>
            {
                AuroraTactileFeedbackService.Instance.PlayClick();
                _listeningActionKey = b.Key;
                Focus();
                ReloadActiveTabPreservingScroll();
            };
            grid.Children.Add(row);
        }
        p.Children.Add(grid);

        var resetKeysBtn = new AuroraVolumetricButton { Height = 32, Width = 240, HorizontalAlignment = HorizontalAlignment.Left, Margin = new Thickness(0, 6, 0, 4) };
        resetKeysBtn.Content = new TextBlock { Text = NeogeoLoc.T("SetResetKeysDefaultBtn"), FontSize = 11.5, FontWeight = FontWeight.SemiBold, Foreground = StormThemeBrushes.PrimaryText, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center };
        resetKeysBtn.Click += (_, _) =>
        {
            AuroraTactileFeedbackService.Instance.PlayClick();
            if (_activeBindingPlayer == 2)
            {
                var defaultsP2 = new NeogeoAppSettings().Player2KeyBindings;
                s.Player2KeyBindings.Clear();
                foreach (var kv in defaultsP2) s.Player2KeyBindings[kv.Key] = kv.Value;
            }
            else
            {
                var defaults = new NeogeoAppSettings().KeyBindings;
                s.KeyBindings.Clear();
                foreach (var kv in defaults) s.KeyBindings[kv.Key] = kv.Value;
            }
            _listeningActionKey = null;
            CommitSave(showBanner: true);
            ReloadActiveTabPreservingScroll();
        };
        p.Children.Add(resetKeysBtn);

        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("SetSecXinput")));
        var gpSvc = StormNeogeoUiState.Instance.Emulator.Gamepad;
        var connected = gpSvc.GetConnectedControllers();
        var portsGrid = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto,*"), ColumnSpacing = 10, Margin = new Thickness(0, 4, 0, 6) };
        static Border BuildPortCard(string title, int portIdx, Color accent, bool active) => new()
        {
            Padding = new Thickness(12, 10),
            CornerRadius = new CornerRadius(10),
            Background = new SolidColorBrush(Color.FromArgb(30, accent.R, accent.G, accent.B)),
            BorderBrush = new SolidColorBrush(accent),
            BorderThickness = new Thickness(1.2),
            Child = new StackPanel
            {
                Spacing = 3,
                Children =
                {
                    new TextBlock { Text = title, FontSize = 12, FontWeight = FontWeight.Bold, Foreground = new SolidColorBrush(accent) },
                    new TextBlock { Text = $"XInput #{portIdx + 1} {(active ? "(OK)" : "(-)")}", FontSize = 11, Foreground = StormThemeBrushes.PrimaryText }
                }
            }
        };
        portsGrid.Children.Add(BuildPortCard(NeogeoLoc.T("Player1Title"), s.Player1GamepadIndex, Color.Parse("#00E5FF"), connected.Contains(s.Player1GamepadIndex)));
        var swapBtn = new AuroraVolumetricButton { Height = 34, Padding = new Thickness(12, 0), VerticalAlignment = VerticalAlignment.Center };
        swapBtn.Content = new TextBlock { Text = NeogeoLoc.T("SwapPlayersP1P2"), FontSize = 11.5, FontWeight = FontWeight.Bold, Foreground = StormThemeBrushes.PrimaryText, VerticalAlignment = VerticalAlignment.Center };
        swapBtn.Click += (_, _) =>
        {
            (s.Player1GamepadIndex, s.Player2GamepadIndex) = (s.Player2GamepadIndex, s.Player1GamepadIndex);
            StormNeogeoUiState.Instance.Emulator.ApplySettings(s);
            CommitSave(showBanner: true);
            ReloadActiveTabPreservingScroll();
        };
        portsGrid.Children.Add(swapBtn);
        Grid.SetColumn(swapBtn, 1);
        var p2Card = BuildPortCard(NeogeoLoc.T("Player2Title"), s.Player2GamepadIndex, Color.Parse("#10B981"), connected.Contains(s.Player2GamepadIndex));
        portsGrid.Children.Add(p2Card);
        Grid.SetColumn(p2Card, 2);
        p.Children.Add(portsGrid);
        string[] padPorts = ["XInput #1", "XInput #2", "XInput #3", "XInput #4"];
        p.Children.Add(CreateCombo(NeogeoLoc.T("Player1Title"), padPorts, Math.Clamp(s.Player1GamepadIndex, 0, 3), i => { s.Player1GamepadIndex = i; StormNeogeoUiState.Instance.Emulator.ApplySettings(s); ReloadActiveTabPreservingScroll(); }));
        p.Children.Add(CreateCombo(NeogeoLoc.T("Player2Title"), padPorts, Math.Clamp(s.Player2GamepadIndex, 0, 3), i => { s.Player2GamepadIndex = i; StormNeogeoUiState.Instance.Emulator.ApplySettings(s); ReloadActiveTabPreservingScroll(); }));
        p.Children.Add(CreateSlider(NeogeoLoc.T("SetGamepadDeadzoneLabel"), 10, 60, Math.Clamp(s.GamepadDeadzonePercent, 10, 60), "%", v =>
        {
            s.GamepadDeadzonePercent = Math.Clamp((int)Math.Round(v), 10, 60);
            StormNeogeoUiState.Instance.Emulator.ApplySettings(s);
        }));
        p.Children.Add(new TextBlock
        {
            Text = $"{NeogeoLoc.T("ConnectedGamepads")}: {(connected.Count == 0 ? "-" : string.Join(", ", connected.Select(i => $"XInput #{i + 1}")))}",
            FontSize = 11,
            Foreground = StormThemeBrushes.SecondaryText,
            TextWrapping = TextWrapping.Wrap
        });
        p.Children.Add(new TextBlock
        {
            Text = $"{NeogeoLoc.T("SetXinputStatusLabel")} {(gpSvc.IsSupported ? NeogeoLoc.T("SetXinputActive") : NeogeoLoc.T("SetXinputUnavail"))}",
            FontSize = 11.5,
            Foreground = StormThemeBrushes.SecondaryText,
            TextWrapping = TextWrapping.Wrap
        });
        p.Children.Add(CreateCheck(NeogeoLoc.T("SetXinputRumble"), s.RumbleToXInput, v => s.RumbleToXInput = v));
        p.Children.Add(CreateCheck(NeogeoLoc.T("SetXinputXyTurbo"), s.XInputXYAsTurbo, v => { s.XInputXYAsTurbo = v; StormNeogeoUiState.Instance.Emulator.ApplySettings(s); }));
        p.Children.Add(CreateSlider(NeogeoLoc.T("SetTurboRateLabel"), 5, 30, s.TurboRateHz, "Hz", v => { s.TurboRateHz = (int)Math.Round(v); StormNeogeoUiState.Instance.Emulator.ApplySettings(s); }));

        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("SetRightStickSection")));
        string[] rsActionKeys = ["None", "Rewind", "FastForward", "QuickSave", "QuickLoad", "TurboA", "TurboB", "A", "B", "L", "R"];
        string[] rsActionLabels =
        [
            NeogeoLoc.T("RsActNone"),
            NeogeoLoc.T("KeyRewindLabel"),
            NeogeoLoc.T("KeyFfLabel"),
            NeogeoLoc.T("MenuQuickSave"),
            NeogeoLoc.T("MenuQuickLoad"),
            NeogeoLoc.T("KeyTurboALabel"),
            NeogeoLoc.T("KeyTurboBLabel"),
            NeogeoLoc.T("KeyALabel"),
            NeogeoLoc.T("KeyBLabel"),
            NeogeoLoc.T("KeyLLabel"),
            NeogeoLoc.T("KeyRLabel")
        ];
        p.Children.Add(CreateCombo(NeogeoLoc.T("SetRsLeft"), rsActionLabels, Math.Max(0, Array.IndexOf(rsActionKeys, s.RightStickLeftAction)), i => { s.RightStickLeftAction = rsActionKeys[i]; StormNeogeoUiState.Instance.Emulator.ApplySettings(s); }));
        p.Children.Add(CreateCombo(NeogeoLoc.T("SetRsRight"), rsActionLabels, Math.Max(0, Array.IndexOf(rsActionKeys, s.RightStickRightAction)), i => { s.RightStickRightAction = rsActionKeys[i]; StormNeogeoUiState.Instance.Emulator.ApplySettings(s); }));
        p.Children.Add(CreateCombo(NeogeoLoc.T("SetRsUp"), rsActionLabels, Math.Max(0, Array.IndexOf(rsActionKeys, s.RightStickUpAction)), i => { s.RightStickUpAction = rsActionKeys[i]; StormNeogeoUiState.Instance.Emulator.ApplySettings(s); }));
        p.Children.Add(CreateCombo(NeogeoLoc.T("SetRsDown"), rsActionLabels, Math.Max(0, Array.IndexOf(rsActionKeys, s.RightStickDownAction)), i => { s.RightStickDownAction = rsActionKeys[i]; StormNeogeoUiState.Instance.Emulator.ApplySettings(s); }));

        p.Children.Add(CreateCheck(NeogeoLoc.T("SetRtcSync"), s.UseHostRtc, v => s.UseHostRtc = v));
        p.Children.Add(CreateSlider(NeogeoLoc.T("SetBoktaiSolarLabel"), 0, 10, s.SolarLuxLevel, "Lux", v => s.SolarLuxLevel = (int)v));
    }

    private static Border Create3DPhysicalKeyBadge(string keyName, bool highlighted)
    {
        var accent = StormThemeBrushes.AccentPrimaryColor;
        bool isDark = StormThemeBrushes.IsDark;

        Color topColor = highlighted
            ? accent
            : (isDark ? Color.Parse("#334155") : Color.Parse("#F8FAFC"));
        Color bottomColor = highlighted
            ? Color.FromArgb(200, accent.R, accent.G, accent.B)
            : (isDark ? Color.Parse("#1E293B") : Color.Parse("#E2E8F0"));
        IBrush borderBrush = highlighted
            ? new SolidColorBrush(Colors.White)
            : (isDark
                ? new SolidColorBrush(Color.FromArgb(140, 255, 255, 255))
                : new SolidColorBrush(Color.Parse("#94A3B8")));
        IBrush textBrush = (highlighted || isDark)
            ? Brushes.White
            : new SolidColorBrush(Color.Parse("#0F172A"));
        Color shadowColor = isDark
            ? Color.FromArgb(120, 0, 0, 0)
            : Color.FromArgb(45, 15, 23, 42);

        return new Border
        {
            MinWidth = 68,
            Height = 28,
            Padding = new Thickness(10, 2),
            CornerRadius = new CornerRadius(7),
            Background = new LinearGradientBrush
            {
                StartPoint = new RelativePoint(0, 0, RelativeUnit.Relative),
                EndPoint = new RelativePoint(0, 1, RelativeUnit.Relative),
                GradientStops =
                {
                    new GradientStop(topColor, 0.0),
                    new GradientStop(bottomColor, 1.0)
                }
            },
            BorderBrush = borderBrush,
            BorderThickness = new Thickness(1, 1, 1, 3),
            BoxShadow = new BoxShadows(new BoxShadow { OffsetX = 0, OffsetY = 2, Blur = 5, Color = shadowColor }),
            Child = new TextBlock
            {
                Text = keyName,
                FontSize = 11,
                FontWeight = FontWeight.Bold,
                FontFamily = new FontFamily("Consolas, Cascadia Mono, monospace"),
                Foreground = textBrush,
                HorizontalAlignment = HorizontalAlignment.Center,
                VerticalAlignment = VerticalAlignment.Center
            }
        };
    }

    private void OnKeyCaptureKeyDown(object? sender, KeyEventArgs e)
    {
        if (string.IsNullOrWhiteSpace(_listeningActionKey)) return;
        if (e.Key != Key.Escape)
        {
            var s = StormNeogeoUiState.Instance.Settings;
            var targetMap = _activeBindingPlayer == 2 ? s.Player2KeyBindings : s.KeyBindings;
            targetMap[_listeningActionKey] = e.Key.ToString();
            CommitSave();
        }
        _listeningActionKey = null;
        e.Handled = true;
        LoadTab(_activeTabIndex, preserveScroll: true);
    }

    private void BuildRaTab(StackPanel p)
    {
        var s = StormNeogeoUiState.Instance.Settings;
        var ra = StormNeogeoUiState.Instance.RetroAchievements;
        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("SetSecRaAccount")));

        var statusBanner = new Border
        {
            Padding = new Thickness(14, 10),
            CornerRadius = new CornerRadius(10),
            Background = ra.IsLoggedIn
                ? new SolidColorBrush(Color.FromArgb(40, 16, 185, 129))
                : StormThemeBrushes.RowSurface,
            BorderBrush = ra.IsLoggedIn ? new SolidColorBrush(Color.Parse("#10B981")) : StormThemeBrushes.SubtleBorder,
            BorderThickness = new Thickness(1)
        };
        var statusCol = new StackPanel { Spacing = 4 };
        var statusTitle = new TextBlock
        {
            Text = ra.IsLoggedIn ? NeogeoLoc.Format("RaUiConnectedFmt", ra.Username) : NeogeoLoc.T("SetRaNotLinked"),
            FontSize = 13.5,
            FontWeight = FontWeight.Bold,
            Foreground = ra.IsLoggedIn ? GetSuccessTextBrush() : StormThemeBrushes.PrimaryText,
            TextWrapping = TextWrapping.Wrap
        };
        var statusSub = new TextBlock
        {
            Text = ra.IsLoggedIn
                ? $"Hardcore: {ra.Points} {NeogeoLoc.T("UnitPts")}  |  Casual: {ra.SoftcorePoints} {NeogeoLoc.T("UnitPts")}{(ra.Rank > 0 ? $"  |  {NeogeoLoc.T("SetRaRankWord")} #{ra.Rank}" : "")}"
                : NeogeoLoc.T("SetRaLoginDesc"),
            FontSize = 11.5,
            Foreground = StormThemeBrushes.SecondaryText,
            TextWrapping = TextWrapping.Wrap
        };
        statusCol.Children.Add(statusTitle);
        statusCol.Children.Add(statusSub);
        statusBanner.Child = statusCol;
        p.Children.Add(statusBanner);

        p.Children.Add(CreateTextRow(NeogeoLoc.T("SetRaUserLabel"), s.RetroAchievementsUsername, t => s.RetroAchievementsUsername = t));

        var passGrid = new Grid { ColumnDefinitions = new ColumnDefinitions("*,210"), Margin = new Thickness(0, 4) };
        passGrid.Children.Add(new TextBlock
        {
            Text = NeogeoLoc.T("SetRaPassLabel"),
            FontSize = 11.5,
            Foreground = StormThemeBrushes.BodyText,
            VerticalAlignment = VerticalAlignment.Center,
            TextWrapping = TextWrapping.Wrap,
            Margin = new Thickness(0, 0, 12, 0)
        });
        var passBox = new TextBox { PlaceholderText = NeogeoLoc.T("SetRaPassHint"), PasswordChar = '*', Height = 32, MinWidth = 0 };
        passGrid.Children.Add(passBox);
        Grid.SetColumn(passBox, 1);
        p.Children.Add(passGrid);

        var statusTxt = new TextBlock { Text = ra.LastStatusMessage, FontSize = 11.5, Foreground = StormThemeBrushes.AccentSecondary, TextWrapping = TextWrapping.Wrap };

        var btnRow = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 10, Margin = new Thickness(0, 4) };

        var loginBtn = new AuroraVolumetricButton { IsHero = true, Height = 34, Padding = new Thickness(16, 0) };
        loginBtn.Content = new TextBlock { Text = NeogeoLoc.T("SetRaBtnSignIn"), FontSize = 12, FontWeight = FontWeight.Bold, Foreground = Brushes.White, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center };
        loginBtn.Click += async (_, _) =>
        {
            statusTxt.Text = NeogeoLoc.T("SetRaAuthorizing");
            var res = await ra.LoginAsync(s.RetroAchievementsUsername, passBox.Text ?? string.Empty);
            await Dispatcher.UIThread.InvokeAsync(() =>
            {
                if (res.Success)
                {
                    s.RetroAchievementsUsername = ra.Username;
                    s.RetroAchievementsToken = ra.Token;
                    s.RetroAchievementsPoints = ra.Points;
                    s.RetroAchievementsSoftcorePoints = ra.SoftcorePoints;
                    s.RetroAchievementsRank = ra.Rank;
                    StormNeogeoUiState.Instance.Library.ConfigureCoverSources(s.ShowLibretroCovers, s.ShowRaCovers, s.RetroAchievementsUsername, s.RetroAchievementsToken);
                    CommitSave(true);
                    LoadTab(_activeTabIndex);
                }
                else
                {
                    statusTxt.Text = res.Message;
                }
            });
        };
        btnRow.Children.Add(loginBtn);

        if (ra.IsLoggedIn)
        {
            var logoutBtn = new AuroraVolumetricButton { Height = 34, Padding = new Thickness(14, 0) };
            logoutBtn.Content = new TextBlock { Text = NeogeoLoc.T("SetRaBtnSignOut"), FontSize = 11.5, FontWeight = FontWeight.SemiBold, Foreground = GetDangerTextBrush(), HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center };
            logoutBtn.Click += (_, _) =>
            {
                ra.Logout();
                s.RetroAchievementsUsername = string.Empty;
                s.RetroAchievementsToken = string.Empty;
                s.RetroAchievementsPoints = 0;
                s.RetroAchievementsSoftcorePoints = 0;
                s.RetroAchievementsRank = 0;
                StormNeogeoUiState.Instance.Library.ConfigureCoverSources(s.ShowLibretroCovers, s.ShowRaCovers, string.Empty, string.Empty);
                CommitSave(true);
                LoadTab(_activeTabIndex);
            };
            btnRow.Children.Add(logoutBtn);
        }

        p.Children.Add(btnRow);

        p.Children.Add(statusTxt);

        var hcCheck = new AuroraNeonCheckBox
        {
            Label = NeogeoLoc.T("SetRaHardcoreLong"),
            IsChecked = s.RetroAchievementsHardcoreMode,
            Margin = new Thickness(0, 2)
        };
        hcCheck.IsCheckedChanged += (_, v) =>
        {
            if (StormNeogeoUiState.Instance.IsEmulationActive && v && !StormNeogeoUiState.Instance.Emulator.IsHardcoreMode)
            {
                _pendingHardcoreConfirm = true;
                LoadTab(_activeTabIndex);
                return;
            }
            _pendingHardcoreConfirm = false;
            StormNeogeoUiState.Instance.SetHardcoreModeFromUi(v);
            LoadTab(_activeTabIndex);
        };
        p.Children.Add(hcCheck);

        if (_pendingHardcoreConfirm && StormNeogeoUiState.Instance.IsEmulationActive)
        {
            var confirmCard = new Border
            {
                Padding = new Thickness(12, 9),
                CornerRadius = new CornerRadius(10),
                Background = new SolidColorBrush(Color.FromArgb(45, 245, 158, 11)),
                BorderBrush = new SolidColorBrush(Color.Parse("#F59E0B")),
                BorderThickness = new Thickness(1)
            };
            var cCol = new StackPanel { Spacing = 8 };
            cCol.Children.Add(new TextBlock
            {
                Text = NeogeoLoc.T("SetRaConfirmTitleMsg"),
                FontSize = 11.5,
                FontWeight = FontWeight.SemiBold,
                Foreground = StormThemeBrushes.PrimaryText,
                TextWrapping = TextWrapping.Wrap
            });
            var cBtns = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8 };
            var okBtn = new AuroraVolumetricButton { IsHero = true, Height = 30, Padding = new Thickness(12, 0) };
            okBtn.Content = new TextBlock { Text = NeogeoLoc.T("SetBtnConfirmRestart"), FontSize = 11, FontWeight = FontWeight.Bold, Foreground = Brushes.White, VerticalAlignment = VerticalAlignment.Center };
            okBtn.Click += (_, _) =>
            {
                _pendingHardcoreConfirm = false;
                StormNeogeoUiState.Instance.SetHardcoreModeFromUi(true);
                LoadTab(_activeTabIndex);
            };
            var cancelBtn = new AuroraVolumetricButton { Height = 30, Padding = new Thickness(12, 0) };
            cancelBtn.Content = new TextBlock { Text = NeogeoLoc.T("ActionCancel"), FontSize = 11, FontWeight = FontWeight.SemiBold, Foreground = StormThemeBrushes.PrimaryText, VerticalAlignment = VerticalAlignment.Center };
            cancelBtn.Click += (_, _) =>
            {
                _pendingHardcoreConfirm = false;
                LoadTab(_activeTabIndex);
            };
            cBtns.Children.Add(okBtn);
            cBtns.Children.Add(cancelBtn);
            cCol.Children.Add(cBtns);
            confirmCard.Child = cCol;
            p.Children.Add(confirmCard);
        }

        bool isHardcore = s.RetroAchievementsHardcoreMode;
        var rpCheck = CreateCheck(NeogeoLoc.T("SetRaRichPres"), isHardcore || s.RetroAchievementsRichPresence, v => s.RetroAchievementsRichPresence = v);
        rpCheck.IsEnabled = !isHardcore;
        rpCheck.Opacity = isHardcore ? 0.55 : 1.0;
        p.Children.Add(rpCheck);
        p.Children.Add(CreateCheck(NeogeoLoc.T("SetRaEnableChk"), s.RetroAchievementsEnabled, v => s.RetroAchievementsEnabled = v));
        p.Children.Add(CreateCheck(NeogeoLoc.T("SetRaEncoreChk"), s.RetroAchievementsEncoreMode, v => s.RetroAchievementsEncoreMode = v));
        var unoffCheck = CreateCheck(NeogeoLoc.T("SetRaUnofficialChk"), !isHardcore && s.RetroAchievementsUnofficial, v => s.RetroAchievementsUnofficial = v);
        unoffCheck.IsEnabled = !isHardcore;
        unoffCheck.Opacity = isHardcore ? 0.55 : 1.0;
        p.Children.Add(unoffCheck);
        p.Children.Add(CreateCheck(NeogeoLoc.T("SetRaNotifPopupsChk"), s.RetroAchievementsNotifications, v => s.RetroAchievementsNotifications = v));
        var lbCheck = CreateCheck(NeogeoLoc.T("SetRaLbEvalChk"), isHardcore || s.RetroAchievementsLeaderboards, v => s.RetroAchievementsLeaderboards = v);
        lbCheck.IsEnabled = !isHardcore;
        lbCheck.Opacity = isHardcore ? 0.55 : 1.0;
        p.Children.Add(lbCheck);
        p.Children.Add(CreateCheck(NeogeoLoc.T("SetRaLbPopupsChk"), s.RetroAchievementsShowLeaderboardPopups, v => s.RetroAchievementsShowLeaderboardPopups = v));
        p.Children.Add(CreateCheck(NeogeoLoc.T("SetRaChallengeIndChk"), s.RetroAchievementsProgressIndicators, v => { s.RetroAchievementsProgressIndicators = v; s.RetroAchievementsChallengeIndicators = v; }));

        var testBtn = new AuroraVolumetricButton { Height = 34, Padding = new Thickness(16, 0), HorizontalAlignment = HorizontalAlignment.Left, Margin = new Thickness(0, 6, 0, 0) };
        testBtn.Content = new TextBlock { Text = NeogeoLoc.T("RaTestConn"), FontSize = 11.5, FontWeight = FontWeight.Bold, Foreground = StormThemeBrushes.PrimaryText, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center };
        testBtn.Click += async (_, _) =>
        {
            statusTxt.Text = NeogeoLoc.T("RaUiTestingServer");
            var (ok, _, details) = await ra.TestConnectionAsync();
            await Dispatcher.UIThread.InvokeAsync(() => statusTxt.Text = (ok ? "[OK] " : "[FAIL] ") + details);
        };
        p.Children.Add(testBtn);
    }

    private void BuildThemesTab(StackPanel p)
    {
        var s = StormNeogeoUiState.Instance.Settings;
        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("SetSecThemes9")));

        (string Id, string Title, string Sub)[] themes =
        [
            ("MIDNIGHT", "STORM MIDNIGHT", NeogeoLoc.T("ThemeSubMidnight")),
            ("NIGHT", "STORM NIGHT", NeogeoLoc.T("ThemeSubNight")),
            ("DARK", "STORM DARK", NeogeoLoc.T("ThemeSubDark")),
            ("DAY", "STORM DAY", NeogeoLoc.T("ThemeSubDay")),
            ("FANTASY", "STORM FANTASY", NeogeoLoc.T("ThemeSubFantasy")),
            ("CYBERPUNK", "STORM CYBERPUNK", NeogeoLoc.T("ThemeSubCyberpunk")),
            ("WARHAMMER 40K", "STORM WARHAMMER 40K", NeogeoLoc.T("ThemeSubWh40k")),
            ("ELEMENTAL", "STORM ELEMENTAL", NeogeoLoc.T("ThemeSubElemental")),
            ("STORM", "STORM AURORA", NeogeoLoc.T("ThemeSubStorm"))
        ];

        var themesGrid = new UniformGrid { Columns = 3 };
        foreach (var t in themes)
        {
            bool sel = string.Equals(AuroraThemeManager.Instance.CurrentTheme.Id, t.Id, StringComparison.OrdinalIgnoreCase);
            var btn = new Button
            {
                Margin = new Thickness(4),
                Padding = new Thickness(8, 6),
                Background = sel ? StormThemeBrushes.HoverSurface : StormThemeBrushes.CardSurface,
                BorderBrush = sel ? StormThemeBrushes.Accent : StormThemeBrushes.SubtleBorder,
                BorderThickness = new Thickness(1),
                CornerRadius = new CornerRadius(8),
                Cursor = new Cursor(StandardCursorType.Hand),
                HorizontalContentAlignment = HorizontalAlignment.Center
            };
            var st = new StackPanel { Spacing = 2, HorizontalAlignment = HorizontalAlignment.Center };
            st.Children.Add(new TextBlock { Text = t.Title, FontSize = 11, FontWeight = FontWeight.Bold, Foreground = StormThemeBrushes.PrimaryText, HorizontalAlignment = HorizontalAlignment.Center, TextTrimming = TextTrimming.CharacterEllipsis });
            st.Children.Add(new TextBlock { Text = t.Sub, FontSize = 9.5, Foreground = StormThemeBrushes.SecondaryText, HorizontalAlignment = HorizontalAlignment.Center, TextTrimming = TextTrimming.CharacterEllipsis });
            btn.Content = st;
            btn.Click += (_, _) =>
            {
                AuroraTactileFeedbackService.Instance.PlayClick();
                s.Theme = t.Id;
                CommitSave();
                AuroraThemeManager.Instance.ApplyTheme(t.Id);
            };
            themesGrid.Children.Add(btn);
        }
        p.Children.Add(themesGrid);

        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("SetSecAccents13")));
        var accentsWrap = new WrapPanel { Orientation = Orientation.Horizontal };
        foreach (var kind in Enum.GetValues<AuroraAccentKind>())
        {
            var (swatchColor, _) = AuroraThemeManager.ResolveAccentColors(AuroraThemeManager.Instance.CurrentTheme, kind);
            bool activeAccent = AuroraThemeManager.Instance.CurrentAccentOverride == kind;
            var swatchBtn = new Button
            {
                Margin = new Thickness(0, 0, 6, 6),
                Padding = new Thickness(8, 5),
                CornerRadius = new CornerRadius(8),
                Background = activeAccent ? StormThemeBrushes.HoverSurface : StormThemeBrushes.CardSurface,
                BorderBrush = activeAccent ? new SolidColorBrush(swatchColor) : StormThemeBrushes.SubtleBorder,
                BorderThickness = new Thickness(1),
                Cursor = new Cursor(StandardCursorType.Hand)
            };
            var row = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 6, VerticalAlignment = VerticalAlignment.Center };
            row.Children.Add(new Border { Width = 12, Height = 12, CornerRadius = new CornerRadius(6), Background = new SolidColorBrush(swatchColor) });
            row.Children.Add(new TextBlock { Text = kind == AuroraAccentKind.DefaultThemeAccent ? NeogeoLoc.T("SetAccentByTheme") : kind.ToString(), FontSize = 10.5, Foreground = StormThemeBrushes.PrimaryText });
            swatchBtn.Content = row;
            swatchBtn.Click += (_, _) =>
            {
                AuroraTactileFeedbackService.Instance.PlayClick();
                s.AccentName = kind.ToString();
                CommitSave();
                AuroraThemeManager.Instance.ApplyTheme(AuroraThemeManager.Instance.CurrentTheme.Id, kind);
            };
            accentsWrap.Children.Add(swatchBtn);
        }
        p.Children.Add(accentsWrap);

        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("SetSecFonts10")));
        var fontsGrid = new UniformGrid { Columns = 2 };
        foreach (var preset in Enum.GetValues<AuroraTypographyPreset>())
        {
            bool activeFont = AuroraThemeManager.Instance.CurrentTypography == preset;
            var fBtn = new Button
            {
                Margin = new Thickness(3),
                Padding = new Thickness(8, 5),
                CornerRadius = new CornerRadius(6),
                Background = activeFont ? StormThemeBrushes.HoverSurface : StormThemeBrushes.CardSurface,
                BorderBrush = activeFont ? StormThemeBrushes.Accent : StormThemeBrushes.SubtleBorder,
                BorderThickness = new Thickness(1),
                Cursor = new Cursor(StandardCursorType.Hand),
                HorizontalContentAlignment = HorizontalAlignment.Center,
                Content = new TextBlock { Text = preset.ToString(), FontSize = 11, FontFamily = AuroraThemeManager.ResolveFontFamily(preset), Foreground = StormThemeBrushes.PrimaryText }
            };
            fBtn.Click += (_, _) =>
            {
                AuroraTactileFeedbackService.Instance.PlayClick();
                s.TypographyName = preset.ToString();
                CommitSave();
                AuroraThemeManager.Instance.ApplyTheme(AuroraThemeManager.Instance.CurrentTheme.Id, null, preset);
            };
            fontsGrid.Children.Add(fBtn);
        }
        p.Children.Add(fontsGrid);

        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("SetSecLangUpdater")));
        var langGrid = new UniformGrid { Columns = 4 };
        foreach (var l in NeogeoLoc.SupportedLanguages)
        {
            bool activeLang = string.Equals(NeogeoLoc.CurrentLanguage, l.Code, StringComparison.OrdinalIgnoreCase);
            var lBtn = new Button
            {
                Margin = new Thickness(3),
                Padding = new Thickness(6, 5),
                Background = activeLang ? StormThemeBrushes.HoverSurface : StormThemeBrushes.CardSurface,
                BorderBrush = activeLang ? StormThemeBrushes.Accent : StormThemeBrushes.SubtleBorder,
                BorderThickness = new Thickness(1),
                CornerRadius = new CornerRadius(6),
                Cursor = new Cursor(StandardCursorType.Hand),
                HorizontalContentAlignment = HorizontalAlignment.Center
            };
            lBtn.Content = new TextBlock
            {
                Text = l.NativeName,
                FontSize = 11,
                FontWeight = activeLang ? FontWeight.Bold : FontWeight.Medium,
                HorizontalAlignment = HorizontalAlignment.Center,
                Foreground = StormThemeBrushes.PrimaryText
            };
            lBtn.Click += (_, _) =>
            {
                AuroraTactileFeedbackService.Instance.PlayClick();
                NeogeoLoc.CurrentLanguage = l.Code;
                s.Language = l.Code;
                CommitSave();
                LoadTab(_activeTabIndex);
            };
            langGrid.Children.Add(lBtn);
        }
        p.Children.Add(langGrid);
        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("TvCalSectionTitle")));
        string[] tvCardLabels =
        [
            NeogeoLoc.T("CommonOffState"),
            NeogeoLoc.T("TvCalWhiteSnow"),
            "UEIT-0167",
            "TIT-0249",
            "SMPTE",
            "Philips PM5544",
            "EBU",
            "Telefunken FuBK",
            "RCA Indian Head",
        ];
        string[] tvCardIds = ["off", "white_snow", "ueit", "tit_0249", "smpte", "pm5544", "ebu", "fubk", "indian_head"];
        int tvIdx = Math.Max(0, Array.IndexOf(tvCardIds, (s.TvCalibrationMode ?? "off").Trim().ToLowerInvariant()));
        p.Children.Add(CreateCombo(
            NeogeoLoc.T("TvCalPatternLabel"),
            tvCardLabels,
            tvIdx,
            idx =>
            {
                s.TvCalibrationMode = tvCardIds[Math.Clamp(idx, 0, tvCardIds.Length - 1)];
                if (s.TvCalibrationMode == "off") s.TvCalibrationAsBackground = false;
                StormNeogeoUiState.Instance.SaveSettings();
                StormNeogeoUiState.Instance.NotifyTvCalibrationChanged();
            }));
        p.Children.Add(CreateCheck(
            NeogeoLoc.T("TvCalUseAsBackground"),
            s.TvCalibrationAsBackground,
            v =>
            {
                if (v && string.Equals(s.TvCalibrationMode, "off", StringComparison.OrdinalIgnoreCase))
                {
                    s.TvCalibrationMode = "white_snow";
                }
                s.TvCalibrationAsBackground = v;
                StormNeogeoUiState.Instance.SaveSettings();
                StormNeogeoUiState.Instance.NotifyTvCalibrationChanged();
            }));
        var tvPreviewBtn = new AuroraVolumetricButton { Height = 36, Padding = new Thickness(16, 0), HorizontalAlignment = HorizontalAlignment.Left };
        tvPreviewBtn.Content = new TextBlock
        {
            Text = NeogeoLoc.T("TvCalOpenFullscreen"),
            FontSize = 11.5,
            FontWeight = FontWeight.SemiBold,
            Foreground = StormThemeBrushes.PrimaryText,
            VerticalAlignment = VerticalAlignment.Center,
        };
        tvPreviewBtn.Click += (_, _) => StormNeogeoUiState.Instance.RequestTvCalibrationPreview();
        p.Children.Add(tvPreviewBtn);


        var updateCard = new Border
        {
            Padding = new Thickness(14, 12),
            CornerRadius = new CornerRadius(10),
            Background = StormThemeBrushes.RowSurface,
            BorderBrush = StormThemeBrushes.SubtleBorder,
            BorderThickness = new Thickness(1)
        };
        var uStack = new StackPanel { Spacing = 8 };
        uStack.Children.Add(new TextBlock
        {
            Text = NeogeoLoc.Format("SetUpdateMirrorStatusFmt", NeogeoLoc.AppVersion),
            FontSize = 11.5,
            Foreground = StormThemeBrushes.BodyText,
            TextWrapping = TextWrapping.Wrap
        });
        uStack.Children.Add(CreateCheck(NeogeoLoc.T("SetAutoCheckUpdatesChk"), s.AutoCheckUpdates, v => s.AutoCheckUpdates = v));
        uStack.Children.Add(CreateCombo(
            NeogeoLoc.T("DefaultUpdateSourceSetting"),
            [NeogeoLoc.T("UpdateSourceAsk"), "STORM GAMES WORLD", "GitHub"],
            Math.Clamp(s.DefaultUpdateSourceSetting, 0, 2),
            idx => s.DefaultUpdateSourceSetting = Math.Clamp(idx, 0, 2)));
        uStack.Children.Add(CreateCheck(NeogeoLoc.T("AutoCheckGameUpdatesSetting"), s.AutoCheckGameUpdates, v =>
        {
            s.AutoCheckGameUpdates = v;
            if (v) _ = StormNeogeoUiState.Instance.RefreshCatalogAndUpdatesAsync(forceRefresh: false);
        }));
        uStack.Children.Add(CreateCheck(NeogeoLoc.T("SetCloseToTrayChk"), s.MinimizeToTrayOnClose, v => s.MinimizeToTrayOnClose = v));

        var updBtn = new AuroraVolumetricButton { Height = 32, Padding = new Thickness(16, 0), HorizontalAlignment = HorizontalAlignment.Left };
        var updStack = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 6, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center };
        updStack.Children.Add(new AuroraVectorIcon { Kind = AuroraIconKind.UpdateRocket, Size = 14, VerticalAlignment = VerticalAlignment.Center });
        updStack.Children.Add(new TextBlock { Text = NeogeoLoc.T("SetBtnCheckUpdatesNow"), FontSize = 11.5, FontWeight = FontWeight.Bold, Foreground = StormThemeBrushes.PrimaryText, VerticalAlignment = VerticalAlignment.Center });
        updBtn.Content = updStack;
        updBtn.Click += (_, _) => StormNeogeoUiState.Instance.RequestUpdateCheck(true);
        uStack.Children.Add(updBtn);
        updateCard.Child = uStack;
        p.Children.Add(updateCard);

        p.Children.Add(CreateSectionTitle(NeogeoLoc.T("SetSecAboutOpenSource")));
        var aboutCard = new Border
        {
            Padding = new Thickness(14, 10),
            CornerRadius = new CornerRadius(10),
            Background = StormThemeBrushes.RowSurface,
            BorderBrush = StormThemeBrushes.SubtleBorder,
            BorderThickness = new Thickness(1)
        };
        var aboutCol = new StackPanel { Spacing = 8 };
        aboutCol.Children.Add(new TextBlock
        {
            Text = NeogeoLoc.Format("SetAboutMplDescFmt", NeogeoLoc.AppVersion),
            FontSize = 11.5,
            Foreground = StormThemeBrushes.BodyText,
            TextWrapping = TextWrapping.Wrap
        });
        var (aboutVkVer, aboutGlVer) = SkiaLcdViewportControl.ProbeGraphicsApiVersions();
        aboutCol.Children.Add(new TextBlock
        {
            Text = $"{SkiaLcdViewportControl.ActiveRendererInfo} | {string.Format(NeogeoLoc.T("RendererApiInfoFormat"), aboutVkVer, aboutGlVer)}",
            FontSize = 11,
            Foreground = StormThemeBrushes.SecondaryText,
            TextWrapping = TextWrapping.Wrap
        });
        var copyDiagBtn = new AuroraVolumetricButton { Height = 30, Padding = new Thickness(12, 0), HorizontalAlignment = HorizontalAlignment.Left };
        var copyDiagLbl = new TextBlock
        {
            Text = NeogeoLoc.T("AboutDiagnosticsCopyBtn"),
            FontSize = 11,
            FontWeight = FontWeight.SemiBold,
            Foreground = StormThemeBrushes.PrimaryText,
            VerticalAlignment = VerticalAlignment.Center
        };
        copyDiagBtn.Content = copyDiagLbl;
        copyDiagBtn.Click += async (_, _) =>
        {
            string diag = string.Join("\n",
                $"App: STORM NEOGEO {NeogeoLoc.AppVersion}",
                $"OS: {Environment.OSVersion}",
                $"CPU Cores: {Environment.ProcessorCount} (64-bit: {Environment.Is64BitOperatingSystem})",
                $"Active Backend: {SkiaLcdViewportControl.ActiveRendererInfo}",
                $"Preferred Renderer: {(s.GraphicsBackend == 1 ? "Vulkan" : "OpenGL")}",
                $"Vulkan: {aboutVkVer} (min 1.1)",
                $"OpenGL: {aboutGlVer} (min 3.0)");
            var clip = TopLevel.GetTopLevel(this)?.Clipboard;
            if (clip != null)
            {
                await clip.SetTextAsync(diag);
                StormNeogeoUiState.Instance.NotifyStatus(NeogeoLoc.T("AboutDiagnosticsCopied"));
            }
        };
        aboutCol.Children.Add(copyDiagBtn);
        aboutCol.Children.Add(new TextBlock
        {
            Text = NeogeoLoc.T("AboutCreditsTitle"),
            FontSize = 12,
            FontWeight = FontWeight.Bold,
            Foreground = StormThemeBrushes.Accent,
            Margin = new Thickness(0, 4, 0, 0),
        });
        aboutCol.Children.Add(new TextBlock
        {
            Text = NeogeoLoc.T("AboutCreditsBody"),
            FontSize = 11,
            Foreground = StormThemeBrushes.SecondaryText,
            TextWrapping = TextWrapping.Wrap,
        });
        var linksWrap = new WrapPanel { Orientation = Orientation.Horizontal };
        linksWrap.Children.Add(CreateExternalLinkBtn($"{NeogeoLoc.T("PrivacyPolicyLink")} (PRIVACY_POLICY.md)", "https://github.com/ReiKatari/STORM_NEOGEO/blob/main/PRIVACY_POLICY.md"));
        linksWrap.Children.Add(CreateExternalLinkBtn($"{NeogeoLoc.T("ThirdPartyLicensesLink")} (THIRD_PARTY_LICENSES.md)", "https://github.com/ReiKatari/STORM_NEOGEO/blob/main/THIRD_PARTY_LICENSES.md"));
        linksWrap.Children.Add(CreateExternalLinkBtn(NeogeoLoc.T("SetGithubSourceBtn"), "https://github.com/ReiKatari/STORM_NEOGEO"));
        aboutCol.Children.Add(linksWrap);
        aboutCard.Child = aboutCol;
        p.Children.Add(aboutCard);
    }

    private static AuroraVolumetricButton CreateExternalLinkBtn(string label, string url)
    {
        var btn = new AuroraVolumetricButton { Height = 30, Padding = new Thickness(12, 0), Margin = new Thickness(0, 0, 8, 6) };
        btn.Content = new TextBlock
        {
            Text = label,
            FontSize = 11,
            FontWeight = FontWeight.SemiBold,
            Foreground = StormThemeBrushes.Accent,
            VerticalAlignment = VerticalAlignment.Center
        };
        btn.Click += (_, _) =>
        {
            try
            {
                Process.Start(new ProcessStartInfo(url) { UseShellExecute = true });
            }
            catch { }
        };
        return btn;
    }

    private static TextBlock CreateSectionTitle(string title) => new()
    {
        Text = title.ToUpperInvariant(),
        FontSize = 11,
        FontWeight = FontWeight.Bold,
        Foreground = StormThemeBrushes.Accent,
        Margin = new Thickness(0, 6, 0, 2),
        TextWrapping = TextWrapping.Wrap
    };

    private Control CreateCheck(string label, bool initial, Action<bool> onChange)
    {
        var cb = new AuroraNeonCheckBox { Label = label, IsChecked = initial, Margin = new Thickness(0, 2) };
        cb.IsCheckedChanged += (_, chk) =>
        {
            onChange(chk);
            CommitSave();
        };
        return cb;
    }

    private static string FormatSliderLabel(string label, double value, string unit) =>
        unit == "%" ? $"{label} {value:0.##}%" : (string.IsNullOrEmpty(unit) ? $"{label} {value:0.##}" : $"{label} {value:0.##} {unit}");

    private Grid CreateSlider(string label, double min, double max, double initial, string unit, Action<double> onChange, Func<double, double>? quantize = null)
    {
        double initVal = quantize != null ? quantize(initial) : initial;
        var g = new Grid { Margin = new Thickness(0, 4), RowDefinitions = new RowDefinitions("Auto,Auto") };
        var lbl = new TextBlock { Text = FormatSliderLabel(label, initVal, unit), FontSize = 11, Foreground = StormThemeBrushes.BodyText, TextWrapping = TextWrapping.Wrap };
        g.Children.Add(lbl);
        var slider = new AuroraVolumetricSlider { Minimum = min, Maximum = max, Value = Math.Clamp(initVal, min, max), Height = 24 };
        slider.ValueChanged += (_, val) =>
        {
            double qv = quantize != null ? quantize(val) : val;
            lbl.Text = FormatSliderLabel(label, qv, unit);
            onChange(qv);
            ScheduleDebouncedSave();
        };
        g.Children.Add(slider);
        Grid.SetRow(slider, 1);
        return g;
    }

    private Grid CreateComboWithDesc(string label, string[] options, string[] descriptions, int selectedIndex, Action<int> onSelect, bool reloadAfter = false)
    {
        int clamped = Math.Clamp(selectedIndex, 0, Math.Max(0, options.Length - 1));
        var g = new Grid
        {
            ColumnDefinitions = new ColumnDefinitions("*,Auto"),
            RowDefinitions = new RowDefinitions("Auto,Auto"),
            Margin = new Thickness(0, 4)
        };
        g.Children.Add(new TextBlock
        {
            Text = label,
            FontSize = 11.5,
            Foreground = StormThemeBrushes.BodyText,
            VerticalAlignment = VerticalAlignment.Center,
            TextWrapping = TextWrapping.Wrap,
            Margin = new Thickness(0, 0, 12, 0)
        });
        var descText = new TextBlock
        {
            Text = clamped < descriptions.Length ? descriptions[clamped] : string.Empty,
            FontSize = 10.5,
            Foreground = StormThemeBrushes.SecondaryText,
            TextWrapping = TextWrapping.Wrap,
            Margin = new Thickness(0, 2, 12, 2)
        };
        g.Children.Add(descText);
        Grid.SetRow(descText, 1);
        Grid.SetColumnSpan(descText, 2);

        var combo = new ComboBox
        {
            HorizontalAlignment = HorizontalAlignment.Right,
            MinWidth = 200,
            MaxWidth = 260,
            Width = 240,
            ItemsSource = options,
            SelectedIndex = clamped
        };
        combo.SelectionChanged += (_, _) =>
        {
            if (combo.SelectedIndex >= 0)
            {
                int idx = combo.SelectedIndex;
                descText.Text = idx < descriptions.Length ? descriptions[idx] : string.Empty;
                onSelect(idx);
                CommitSave();
                if (reloadAfter)
                {
                    Dispatcher.UIThread.Post(ReloadActiveTabPreservingScroll);
                }
            }
        };
        g.Children.Add(combo);
        Grid.SetColumn(combo, 1);
        return g;
    }

    private Grid CreateCombo(string label, string[] options, int selectedIndex, Action<int> onSelect, bool reloadAfter = false)
    {
        var g = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto"), Margin = new Thickness(0, 4) };
        g.Children.Add(new TextBlock
        {
            Text = label,
            FontSize = 11.5,
            Foreground = StormThemeBrushes.BodyText,
            VerticalAlignment = VerticalAlignment.Center,
            TextWrapping = TextWrapping.Wrap,
            Margin = new Thickness(0, 0, 12, 0)
        });
        var combo = new ComboBox
        {
            HorizontalAlignment = HorizontalAlignment.Right,
            MinWidth = 200,
            MaxWidth = 260,
            Width = 240,
            ItemsSource = options,
            SelectedIndex = Math.Clamp(selectedIndex, 0, Math.Max(0, options.Length - 1))
        };
        combo.SelectionChanged += (_, _) =>
        {
            if (combo.SelectedIndex >= 0)
            {
                onSelect(combo.SelectedIndex);
                CommitSave();
                if (reloadAfter)
                {
                    Dispatcher.UIThread.Post(ReloadActiveTabPreservingScroll);
                }
            }
        };
        g.Children.Add(combo);
        Grid.SetColumn(combo, 1);
        return g;
    }

    private Grid CreateTextRow(string label, string initial, Action<string> onChange)
    {
        var g = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto"), Margin = new Thickness(0, 4) };
        g.Children.Add(new TextBlock
        {
            Text = label,
            FontSize = 11.5,
            Foreground = StormThemeBrushes.BodyText,
            VerticalAlignment = VerticalAlignment.Center,
            TextWrapping = TextWrapping.Wrap,
            Margin = new Thickness(0, 0, 12, 0)
        });
        var tb = new TextBox { Text = initial, HorizontalAlignment = HorizontalAlignment.Right, MinWidth = 200, MaxWidth = 260, Width = 240, Height = 30 };
        tb.TextChanged += (_, _) =>
        {
            onChange(tb.Text ?? string.Empty);
            ScheduleDebouncedSave();
        };
        g.Children.Add(tb);
        Grid.SetColumn(tb, 1);
        return g;
    }

    private Grid CreatePathRow(string label, string initial, string[] patterns, Action<string> onTextChange, Action<string> onPicked)
    {
        var g = new Grid { ColumnDefinitions = new ColumnDefinitions("*,210,Auto"), Margin = new Thickness(0, 4) };
        g.Children.Add(new TextBlock
        {
            Text = label,
            FontSize = 11.5,
            Foreground = StormThemeBrushes.BodyText,
            VerticalAlignment = VerticalAlignment.Center,
            TextWrapping = TextWrapping.Wrap,
            Margin = new Thickness(0, 0, 12, 0)
        });
        var tb = new TextBox { Text = initial, Height = 30, MinWidth = 0 };
        tb.TextChanged += (_, _) => onTextChange(tb.Text ?? string.Empty);
        g.Children.Add(tb);
        Grid.SetColumn(tb, 1);
        var btn = new Button
        {
            Content = "...",
            Foreground = StormThemeBrushes.PrimaryText,
            Width = 34,
            Height = 30,
            Margin = new Thickness(6, 0, 0, 0),
            Cursor = new Cursor(StandardCursorType.Hand),
            HorizontalContentAlignment = HorizontalAlignment.Center,
            VerticalContentAlignment = VerticalAlignment.Center
        };
        btn.Click += async (_, _) =>
        {
            var top = TopLevel.GetTopLevel(this);
            if (top?.StorageProvider == null) return;
            var files = await top.StorageProvider.OpenFilePickerAsync(new FilePickerOpenOptions
            {
                Title = label,
                AllowMultiple = false,
                FileTypeFilter = [new FilePickerFileType(label) { Patterns = patterns }, FilePickerFileTypes.All]
            });
            string? path = files.Count > 0 ? files[0].TryGetLocalPath() : null;
            if (!string.IsNullOrWhiteSpace(path))
            {
                tb.Text = path;
                onPicked(path);
            }
        };
        g.Children.Add(btn);
        Grid.SetColumn(btn, 2);
        return g;
    }
}
