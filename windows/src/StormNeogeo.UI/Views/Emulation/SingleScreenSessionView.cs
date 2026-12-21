// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using Avalonia;
using Avalonia.Controls;
using Avalonia.Input;
using Avalonia.Interactivity;
using Avalonia.Layout;
using Avalonia.Media;
using Avalonia.Media.Imaging;
using Avalonia.Platform;
using Avalonia.Threading;
using Storm.AuroraFluid.Kit.Icons;
using Storm.AuroraFluid.Kit.Services;
using StormNeogeo.Core.Configuration;
using StormNeogeo.Core.Engine;
using StormNeogeo.Core.Localization;
using StormNeogeo.Core.Native;
using StormNeogeo.Core.Paths;
using StormNeogeo.Core.Subsystems;
using StormNeogeo.UI.Common;

namespace StormNeogeo.UI.Views.Emulation;

/// <summary>
/// Single-screen GB / GBC / GBA emulation viewport with zero-alloc WriteableBitmap rendering,
/// SkiaSharp 3D console skin frame, per-system interactive button overlay, 3D boot splash,
/// keyboard + XInput + touch/pointer merging, and quick-action HUD bar.
/// </summary>
public class SingleScreenSessionView : Grid
{
    private readonly Border _hudBar;
    private readonly TextBlock _statsText;
    private readonly TextBlock _ffText;
    private readonly Button _ffBtn;
    private readonly TextBlock _skinLabel;
    private readonly Button _skinBtn;
    private readonly TextBlock _ovLabel;
    private readonly Button _ovBtn;
    private readonly TextBlock _rwLabel;
    private readonly Button _rwBtn;
    private readonly TextBlock _fsLabel;
    private readonly Button _fsBtn;
    private readonly TextBlock _svLabel;
    private readonly Button _svBtn;
    private readonly TextBlock _ldLabel;
    private readonly Button _ldBtn;
    private readonly TextBlock _ssLabel;
    private readonly Button _ssBtn;
    private readonly TextBlock _psLabel;
    private readonly Button _psBtn;
    private readonly TextBlock _exLabel;
    private readonly Button _exBtn;
    private readonly TextBlock _shakeLabel;
    private readonly Button _shakeBtn;
    private readonly List<TextBlock> _collapsibleHudLabels = [];
    private readonly Grid _stageHost;
    private readonly Image _chassisImage;
    private readonly SkiaLcdViewportControl _lcdViewport;
    private readonly Image _overlayImage;
    private readonly Border _fpsHudOverlay;
    private readonly TextBlock _fpsHudText;
    private readonly Border _fsExitBanner;
    private readonly TextBlock _fsExitBannerLabel;
    private readonly Neogeo3DBootOverlay _bootSplash;
    private readonly EmulationPauseOverlay _pauseOverlay;
    private readonly DispatcherTimer _uiTimer;
    private readonly DispatcherTimer _shakePulseTimer;
    private bool _fgLoopActive;
    private bool _fgLoopScheduled;

    // Live RetroAchievements HUD overlays
    private readonly Border _raBannerCard;
    private readonly TextBlock _raBannerTitle;
    private readonly TextBlock _raBannerSub;
    private readonly DispatcherTimer _raBannerTimer;

    private readonly Border _raToastCard;
    private readonly TextBlock _raToastBadge;
    private readonly TextBlock _raToastTitle;
    private readonly TextBlock _raToastDesc;
    private readonly DispatcherTimer _raToastTimer;

    private readonly Border _raChallengePill;
    private readonly TextBlock _raChallengeText;
    private readonly Border _raMeasuredPill;
    private readonly TextBlock _raMeasuredText;
    private readonly DispatcherTimer _raMeasuredTimer;
    private readonly Border _raLeaderboardPill;
    private readonly TextBlock _raLeaderboardText;
    private readonly DispatcherTimer _raLeaderboardTimer;

    private int _lcdW;
    private int _lcdH;
    private Rect _lastViewportRect;

    private StormPlatform _lastSkinPlatform = StormPlatform.None;
    private string _lastSkinKey = string.Empty;
    private uint _lastOverlayMask = uint.MaxValue;
    private string _lastOverlayKey = string.Empty;
    private List<OverlayHitbox> _hitboxes = [];
    private uint _keyboardMask;
    private uint _p2KeyboardMask;
    private uint _pointerOverlayMask;
    private uint _keyboardTurboMask;
    private uint _pointerOverlayTurboMask;
    private uint _hudShakeMask;
    private int _activeSlot;
    private bool _isPointerDownOnOverlay;
    private bool _lastHideTouchForGamepad;
    private SpeedHotkeyGestureHandler? _rwGesture;
    private SpeedHotkeyGestureHandler? _ffGesture;
    private Border? _speedRadialOverlay;
    private bool _lastSyncedRwActive;
    private bool _lastSyncedFfActive;

    public SingleScreenSessionView()
    {
        Background = Brushes.Black;
        Focusable = true;
        RowDefinitions = new RowDefinitions("Auto,*");

        // Top HUD Bar (responsive WrapPanel + collapsible labels below 1060px)
        _hudBar = new Border
        {
            MinHeight = 38,
            Background = new SolidColorBrush(Color.FromArgb(230, 12, 16, 28)),
            BorderBrush = new SolidColorBrush(Color.FromArgb(55, 255, 255, 255)),
            BorderThickness = new Thickness(0, 0, 0, 1),
            Padding = new Thickness(10, 4)
        };
        var hudGrid = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto"), ColumnSpacing = 10 };

        var actionsWrap = new WrapPanel { Orientation = Orientation.Horizontal, VerticalAlignment = VerticalAlignment.Center };
        var skinBtn = CreateHudPill(AuroraIconKind.ShaderPrism, NeogeoLoc.T("HudSkinBtn"), Color.Parse("#8BAC0F"), CyclePlatformSkin);
        _skinBtn = skinBtn.Btn;
        _skinLabel = skinBtn.Label;
        actionsWrap.Children.Add(skinBtn.Btn);

        var ovBtn = CreateHudPill(AuroraIconKind.DualScreenLayout, NeogeoLoc.T("HudOverlayBtn"), Color.Parse("#7B42F6"), ToggleControlsDeck);
        _ovBtn = ovBtn.Btn;
        _ovLabel = ovBtn.Label;
        _collapsibleHudLabels.Add(ovBtn.Label);
        actionsWrap.Children.Add(ovBtn.Btn);

        var rwBtn = CreateHudPill(AuroraIconKind.RewindVortex, $"{NeogeoLoc.T("HudRewindBtn")} ({StormNeogeoUiState.Instance.Settings.RewindSpeedMultiplier:0.#}x)", Color.Parse("#38BDF8"), () => { });
        _rwBtn = rwBtn.Btn;
        _rwLabel = rwBtn.Label;
        _rwGesture = new SpeedHotkeyGestureHandler(
            () => StormNeogeoUiState.Instance.Emulator.IsHoldRewind,
            SetRewindActive,
            () => ShowSpeedRadialOverlay(isFastForward: false));
        AttachSpeedHotkeyGestures(_rwBtn, _rwGesture, () => ShowSpeedRadialOverlay(isFastForward: false));
        _collapsibleHudLabels.Add(rwBtn.Label);
        actionsWrap.Children.Add(rwBtn.Btn);

        var ffPair = CreateHudPill(AuroraIconKind.FastForwardBolt, NeogeoLoc.Format("HudFastForwardFmt", 1.0f), Color.Parse("#F59E0B"), () => { });
        _ffBtn = ffPair.Btn;
        _ffText = ffPair.Label;
        _ffGesture = new SpeedHotkeyGestureHandler(
            () => StormNeogeoUiState.Instance.Emulator.IsFastForward,
            SetFastForwardActive,
            () => ShowSpeedRadialOverlay(isFastForward: true));
        AttachSpeedHotkeyGestures(_ffBtn, _ffGesture, () => ShowSpeedRadialOverlay(isFastForward: true));
        actionsWrap.Children.Add(ffPair.Btn);

        var shakeBtn = CreateHudPill(AuroraIconKind.Slot2Motion, NeogeoLoc.T("HudShakeBtn"), Color.Parse("#3B82F6"), TriggerPokemonMiniShake);
        _shakeBtn = shakeBtn.Btn;
        _shakeLabel = shakeBtn.Label;
        _shakeBtn.IsVisible = false;
        _collapsibleHudLabels.Add(shakeBtn.Label);
        actionsWrap.Children.Add(shakeBtn.Btn);

        var fsBtn = CreateHudPill(AuroraIconKind.FullScreenExpand, NeogeoLoc.T("HudFullscreenBtn"), Color.Parse("#06B6D4"), () => StormNeogeoUiState.Instance.RequestToggleFullscreen());
        _fsBtn = fsBtn.Btn;
        _fsLabel = fsBtn.Label;
        _collapsibleHudLabels.Add(fsBtn.Label);
        actionsWrap.Children.Add(fsBtn.Btn);

        var svBtn = CreateHudPill(AuroraIconKind.SaveSlotRibbon, NeogeoLoc.T("HudSaveStateBtn"), Color.Parse("#10B981"), () => PerformQuickSave(_activeSlot));
        _svBtn = svBtn.Btn;
        _svLabel = svBtn.Label;
        _collapsibleHudLabels.Add(svBtn.Label);
        actionsWrap.Children.Add(svBtn.Btn);

        var ldBtn = CreateHudPill(AuroraIconKind.LoadSlotArrow, NeogeoLoc.T("HudLoadStateBtn"), Color.Parse("#38BDF8"), () => PerformQuickLoad(_activeSlot));
        _ldBtn = ldBtn.Btn;
        _ldLabel = ldBtn.Label;
        _collapsibleHudLabels.Add(ldBtn.Label);
        actionsWrap.Children.Add(ldBtn.Btn);

        var ssBtn = CreateHudPill(AuroraIconKind.ScreenshotCamera, NeogeoLoc.T("HudScreenshotBtn"), Color.Parse("#EC4899"), TakeScreenshot);
        _ssBtn = ssBtn.Btn;
        _ssLabel = ssBtn.Label;
        _collapsibleHudLabels.Add(ssBtn.Label);
        actionsWrap.Children.Add(ssBtn.Btn);

        var psBtn = CreateHudPill(AuroraIconKind.PauseTwin, NeogeoLoc.T("HudPauseBtn"), Color.Parse("#F59E0B"), TogglePauseMenu);
        _psBtn = psBtn.Btn;
        _psLabel = psBtn.Label;
        _collapsibleHudLabels.Add(psBtn.Label);
        actionsWrap.Children.Add(psBtn.Btn);

        var exBtn = CreateHudPill(AuroraIconKind.StopOctagon, NeogeoLoc.T("HudExitBtn"), Color.Parse("#EF4444"), () => StormNeogeoUiState.Instance.StopEmulation());
        _exBtn = exBtn.Btn;
        _exLabel = exBtn.Label;
        _collapsibleHudLabels.Add(exBtn.Label);
        actionsWrap.Children.Add(exBtn.Btn);

        hudGrid.Children.Add(actionsWrap);

        _statsText = new TextBlock
        {
            Text = "59.7 FPS",
            FontSize = 11,
            FontWeight = FontWeight.SemiBold,
            Foreground = new SolidColorBrush(Color.Parse("#CBD5E1")),
            HorizontalAlignment = HorizontalAlignment.Right,
            VerticalAlignment = VerticalAlignment.Center
        };
        hudGrid.Children.Add(_statsText);
        Grid.SetColumn(_statsText, 1);

        _hudBar.Child = hudGrid;
        Children.Add(_hudBar);

        PropertyChanged += (_, ch) =>
        {
            if (ch.Property == BoundsProperty && Bounds.Width > 0)
            {
                bool compact = Bounds.Width < 1060;
                foreach (var lbl in _collapsibleHudLabels) lbl.IsVisible = !compact;
            }
        };

        // Stage Viewport
        _stageHost = new Grid { ClipToBounds = true, Background = new SolidColorBrush(Color.Parse("#070911")) };
        _chassisImage = new Image { Stretch = Stretch.Fill, IsHitTestVisible = false };
        _lcdViewport = new SkiaLcdViewportControl
        {
            HorizontalAlignment = HorizontalAlignment.Left,
            VerticalAlignment = VerticalAlignment.Top,
            IsHitTestVisible = false
        };
        _overlayImage = new Image { Stretch = Stretch.Fill, Cursor = new Cursor(StandardCursorType.Hand) };

        _overlayImage.PointerPressed += OnOverlayPointerPressed;
        _overlayImage.PointerMoved += OnOverlayPointerMoved;
        _overlayImage.PointerReleased += OnOverlayPointerReleased;
        _overlayImage.PointerCaptureLost += (_, _) => ReleaseOverlayButtons();

        _stageHost.Children.Add(_chassisImage);
        _stageHost.Children.Add(_lcdViewport);
        _stageHost.Children.Add(_overlayImage);

        // Toggleable FPS / Frame-Time HUD Overlay (F3 + Settings.ShowFpsOverlay)
        _fpsHudText = new TextBlock
        {
            Text = "59.7 FPS  |  16.7 ms",
            FontSize = 11.5,
            FontWeight = FontWeight.Bold,
            FontFamily = new FontFamily("Consolas, Cascadia Mono, monospace"),
            Foreground = new SolidColorBrush(Color.Parse("#38BDF8"))
        };
        _fpsHudOverlay = new Border
        {
            IsVisible = StormNeogeoUiState.Instance.Settings.ShowFpsOverlay,
            IsHitTestVisible = false,
            HorizontalAlignment = HorizontalAlignment.Left,
            VerticalAlignment = VerticalAlignment.Top,
            Margin = new Thickness(14, 14, 0, 0),
            Padding = new Thickness(10, 5),
            CornerRadius = new CornerRadius(8),
            Background = new SolidColorBrush(Color.FromArgb(205, 10, 14, 24)),
            BorderBrush = new SolidColorBrush(Color.FromArgb(95, 56, 189, 248)),
            BorderThickness = new Thickness(1),
            Child = _fpsHudText
        };
        _stageHost.Children.Add(_fpsHudOverlay);

        // Fullscreen Top-Center Hover-Reveal Exit Banner (STORM NEOGEO Parity #15)
        _fsExitBannerLabel = new TextBlock
        {
            Text = NeogeoLoc.T("HudExitFullscreenBanner"),
            FontSize = 12,
            FontWeight = FontWeight.SemiBold,
            Foreground = Brushes.White,
            VerticalAlignment = VerticalAlignment.Center
        };
        var fsExitRow = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8, VerticalAlignment = VerticalAlignment.Center };
        fsExitRow.Children.Add(new AuroraVectorIcon { Kind = AuroraIconKind.FullScreenExpand, Size = 14, VerticalAlignment = VerticalAlignment.Center });
        fsExitRow.Children.Add(_fsExitBannerLabel);
        _fsExitBanner = new Border
        {
            IsVisible = false,
            HorizontalAlignment = HorizontalAlignment.Center,
            VerticalAlignment = VerticalAlignment.Top,
            Margin = new Thickness(0, 12, 0, 0),
            Padding = new Thickness(16, 8),
            CornerRadius = new CornerRadius(10),
            Background = new SolidColorBrush(Color.FromArgb(232, 12, 16, 28)),
            BorderBrush = new SolidColorBrush(Color.FromArgb(140, 56, 189, 248)),
            BorderThickness = new Thickness(1),
            Cursor = new Cursor(StandardCursorType.Hand),
            Child = fsExitRow
        };
        _fsExitBanner.PointerPressed += (_, e) =>
        {
            e.Handled = true;
            AuroraTactileFeedbackService.Instance.PlayClick();
            _fsExitBanner.IsVisible = false;
            StormNeogeoUiState.Instance.RequestToggleFullscreen();
        };
        _stageHost.Children.Add(_fsExitBanner);

        _stageHost.AddHandler(PointerMovedEvent, OnStagePointerMoved, RoutingStrategies.Tunnel);
        _stageHost.PointerExited += (_, _) => _fsExitBanner.IsVisible = false;

        // Live RetroAchievements HUD Layer
        var raHudLayer = new Grid { IsHitTestVisible = false, Margin = new Thickness(14) };

        _raBannerTitle = new TextBlock { FontSize = 13, FontWeight = FontWeight.Black, Foreground = Brushes.White, HorizontalAlignment = HorizontalAlignment.Center };
        _raBannerSub = new TextBlock { FontSize = 11.5, FontWeight = FontWeight.SemiBold, Foreground = new SolidColorBrush(Color.Parse("#E2E8F0")), HorizontalAlignment = HorizontalAlignment.Center };
        _raBannerCard = new Border
        {
            IsVisible = false,
            HorizontalAlignment = HorizontalAlignment.Center,
            VerticalAlignment = VerticalAlignment.Top,
            Padding = new Thickness(18, 9),
            CornerRadius = new CornerRadius(12),
            Background = new SolidColorBrush(Color.FromArgb(230, 11, 15, 25)),
            BorderThickness = new Thickness(1.5),
            Child = new StackPanel
            {
                Spacing = 2,
                Children = { _raBannerTitle, _raBannerSub }
            }
        };
        raHudLayer.Children.Add(_raBannerCard);

        _raToastBadge = new TextBlock { FontSize = 10, FontWeight = FontWeight.Black };
        _raToastTitle = new TextBlock { FontSize = 12.5, FontWeight = FontWeight.Bold, Foreground = Brushes.White, TextWrapping = TextWrapping.Wrap };
        _raToastDesc = new TextBlock { FontSize = 11, Foreground = new SolidColorBrush(Color.Parse("#CBD5E1")), TextWrapping = TextWrapping.Wrap };
        _raToastCard = new Border
        {
            IsVisible = false,
            MaxWidth = 340,
            HorizontalAlignment = HorizontalAlignment.Right,
            VerticalAlignment = VerticalAlignment.Top,
            Padding = new Thickness(14, 10),
            CornerRadius = new CornerRadius(12),
            Background = new SolidColorBrush(Color.FromArgb(236, 15, 23, 42)),
            BorderBrush = new SolidColorBrush(Color.Parse("#FACC15")),
            BorderThickness = new Thickness(1.5),
            Child = new StackPanel
            {
                Spacing = 3,
                Children =
                {
                    new StackPanel
                    {
                        Orientation = Orientation.Horizontal,
                        Spacing = 6,
                        Children =
                        {
                            new AuroraVectorIcon { Kind = AuroraIconKind.TrophyCrown, Size = 15, VerticalAlignment = VerticalAlignment.Center },
                            _raToastBadge
                        }
                    },
                    _raToastTitle,
                    _raToastDesc
                }
            }
        };
        raHudLayer.Children.Add(_raToastCard);

        var statusBottomStack = new StackPanel
        {
            Spacing = 6,
            HorizontalAlignment = HorizontalAlignment.Left,
            VerticalAlignment = VerticalAlignment.Bottom
        };

        _raChallengeText = new TextBlock { FontSize = 11, FontWeight = FontWeight.Bold, Foreground = new SolidColorBrush(Color.Parse("#FDE047")) };
        _raChallengePill = new Border
        {
            IsVisible = false,
            Padding = new Thickness(10, 5),
            CornerRadius = new CornerRadius(8),
            Background = new SolidColorBrush(Color.FromArgb(220, 30, 27, 15)),
            BorderBrush = new SolidColorBrush(Color.Parse("#FACC15")),
            BorderThickness = new Thickness(1),
            Child = _raChallengeText
        };
        statusBottomStack.Children.Add(_raChallengePill);

        _raMeasuredText = new TextBlock { FontSize = 11, FontWeight = FontWeight.SemiBold, Foreground = new SolidColorBrush(Color.Parse("#BAE6FD")) };
        _raMeasuredPill = new Border
        {
            IsVisible = false,
            Padding = new Thickness(10, 5),
            CornerRadius = new CornerRadius(8),
            Background = new SolidColorBrush(Color.FromArgb(220, 12, 24, 38)),
            BorderBrush = new SolidColorBrush(Color.Parse("#38BDF8")),
            BorderThickness = new Thickness(1),
            Child = _raMeasuredText
        };
        statusBottomStack.Children.Add(_raMeasuredPill);

        _raLeaderboardText = new TextBlock { FontSize = 11, FontWeight = FontWeight.SemiBold, Foreground = new SolidColorBrush(Color.Parse("#DDD6FE")) };
        _raLeaderboardPill = new Border
        {
            IsVisible = false,
            Padding = new Thickness(10, 5),
            CornerRadius = new CornerRadius(8),
            Background = new SolidColorBrush(Color.FromArgb(220, 24, 16, 42)),
            BorderBrush = new SolidColorBrush(Color.Parse("#A855F7")),
            BorderThickness = new Thickness(1),
            Child = _raLeaderboardText
        };
        statusBottomStack.Children.Add(_raLeaderboardPill);

        raHudLayer.Children.Add(statusBottomStack);
        _stageHost.Children.Add(raHudLayer);

        _raBannerTimer = new DispatcherTimer { Interval = TimeSpan.FromSeconds(4) };
        _raBannerTimer.Tick += (_, _) => { _raBannerTimer.Stop(); _raBannerCard.IsVisible = false; };

        _raToastTimer = new DispatcherTimer { Interval = TimeSpan.FromSeconds(4.5) };
        _raToastTimer.Tick += (_, _) => { _raToastTimer.Stop(); _raToastCard.IsVisible = false; };

        _raMeasuredTimer = new DispatcherTimer { Interval = TimeSpan.FromSeconds(4) };
        _raMeasuredTimer.Tick += (_, _) => { _raMeasuredTimer.Stop(); _raMeasuredPill.IsVisible = false; };

        _raLeaderboardTimer = new DispatcherTimer { Interval = TimeSpan.FromSeconds(4) };
        _raLeaderboardTimer.Tick += (_, _) => { _raLeaderboardTimer.Stop(); _raLeaderboardPill.IsVisible = false; };

        _stageHost.PropertyChanged += (_, ch) =>
        {
            if (ch.Property == BoundsProperty) InvalidateStageVisuals(force: true);
        };
        Children.Add(_stageHost);
        Grid.SetRow(_stageHost, 1);

        // 3D Boot Splash
        _bootSplash = new Neogeo3DBootOverlay();
        Children.Add(_bootSplash);
        Grid.SetRowSpan(_bootSplash, 2);

        // Pause Overlay
        _pauseOverlay = new EmulationPauseOverlay { IsVisible = false };
        _pauseOverlay.ResumeRequested += () => SetPauseOverlay(false);
        _pauseOverlay.StopRequested += () => StormNeogeoUiState.Instance.StopEmulation();
        _pauseOverlay.SaveSlotRequested += PerformQuickSave;
        _pauseOverlay.LoadSlotRequested += PerformQuickLoad;
        _pauseOverlay.RewindRequested += PerformRewind;
        _pauseOverlay.ResetRequested += () =>
        {
            StormNeogeoUiState.Instance.Emulator.Reset();
            SetPauseOverlay(false);
        };
        Children.Add(_pauseOverlay);
        Grid.SetRowSpan(_pauseOverlay, 2);

        _uiTimer = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(16) };
        _uiTimer.Tick += OnUiTick;

        _shakePulseTimer = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(220) };
        _shakePulseTimer.Tick += (_, _) =>
        {
            _shakePulseTimer.Stop();
            _hudShakeMask = 0;
            PushMasks();
        };

        StormNeogeoUiState.Instance.EmulationStarted += OnEmulationStarted;
        StormNeogeoUiState.Instance.EmulationStopped += OnEmulationStopped;
        NeogeoLoc.LanguageChanged += _ => Dispatcher.UIThread.Post(RefreshLocalization);
        StormNeogeoUiState.Instance.SettingsSaved += () => Dispatcher.UIThread.Post(() =>
        {
            _fpsHudOverlay.IsVisible = StormNeogeoUiState.Instance.Settings.ShowFpsOverlay;
            UpdateHardcoreHudButtons();
            EnsureFrameGenLoop();
        });
        StormNeogeoUiState.Instance.SkinOrOverlayChanged += () =>
        {
            InvalidateStageVisuals(force: true);
            EnsureFrameGenLoop();
        };
        StormNeogeoUiState.Instance.FullscreenChanged += fs =>
        {
            _hudBar.IsVisible = !fs;
            if (!fs) _fsExitBanner.IsVisible = false;
            InvalidateStageVisuals(force: true);
        };

        var emu = StormNeogeoUiState.Instance.Emulator;
        emu.RaSessionActivated += (session, hardcore) => Dispatcher.UIThread.Post(() =>
        {
            UpdateHardcoreHudButtons();
            ShowStartupBanner(session, hardcore);
        });
        emu.RaAchievementUnlocked += (ach, hardcore) => Dispatcher.UIThread.Post(() => ShowUnlockToast(ach, hardcore));
        emu.RaChallengePrimedChanged += (_, title, isPrimed) => Dispatcher.UIThread.Post(() => UpdateChallengePill(title, isPrimed));
        emu.RaMeasuredProgressUpdated += (_, title, val, target, fmt) => Dispatcher.UIThread.Post(() => ShowMeasuredPill(title, val, target, fmt));
        emu.RaLeaderboardUpdated += (_, title, score, fmt, type) => Dispatcher.UIThread.Post(() => UpdateLeaderboardPill(title, score, fmt, type));

        KeyDown += OnViewKeyDown;
        KeyUp += OnViewKeyUp;
        LostFocus += (_, _) =>
        {
            _keyboardMask = 0;
            _pointerOverlayMask = 0;
            _hudShakeMask = 0;
            _shakePulseTimer.Stop();
            PushMasks();
        };
    }

    private void OnEmulationStarted(NeogeoRomRecord rom)
    {
        _pauseOverlay.IsVisible = false;
        _keyboardMask = 0;
        _pointerOverlayMask = 0;
        _hudShakeMask = 0;
        _shakePulseTimer.Stop();
        _shakeBtn.IsVisible = rom.Platform == StormPlatform.PokemonMini;
        _fpsHudOverlay.IsVisible = StormNeogeoUiState.Instance.Settings.ShowFpsOverlay;
        _fsExitBanner.IsVisible = false;
        UpdateFastForwardLabel();
        _raBannerCard.IsVisible = false;
        _raToastCard.IsVisible = false;
        _raChallengePill.IsVisible = false;
        _raMeasuredPill.IsVisible = false;
        _raLeaderboardPill.IsVisible = false;
        UpdateHardcoreHudButtons();
        InvalidateStageVisuals(force: true);
        if (StormNeogeoUiState.Instance.Settings.Show3DBootSplash)
        {
            _bootSplash.PlayForPlatform(rom.Platform, "STORM CORE");
        }
        if (!_uiTimer.IsEnabled) _uiTimer.Start();
        EnsureFrameGenLoop();
        Focus();
    }

    private void OnEmulationStopped()
    {
        _fgLoopActive = false;
        _fgLoopScheduled = false;
        _uiTimer.Stop();
        _shakePulseTimer.Stop();
        _hudShakeMask = 0;
        _fsExitBanner.IsVisible = false;
        _fpsHudOverlay.IsVisible = false;
        _lcdViewport.ResetHistory();
        _raBannerTimer.Stop();
        _raToastTimer.Stop();
        _raMeasuredTimer.Stop();
        _raLeaderboardTimer.Stop();
        _raBannerCard.IsVisible = false;
        _raToastCard.IsVisible = false;
        _raChallengePill.IsVisible = false;
        _raMeasuredPill.IsVisible = false;
        _raLeaderboardPill.IsVisible = false;
        _bootSplash.Dismiss();
        _pauseOverlay.IsVisible = false;
    }

    private void RefreshLocalization()
    {
        ToolTip.SetTip(_skinBtn, NeogeoLoc.T("HudSkinBtn"));
        if (!StormNeogeoUiState.Instance.IsEmulationActive)
        {
            _skinLabel.Text = NeogeoLoc.T("HudSkinBtn");
        }
        else
        {
            var plat = StormNeogeoUiState.Instance.Emulator.ActivePlatform;
            if (plat == StormPlatform.None) plat = StormPlatform.Gba;
            var palette = NeogeoConsoleSkinRenderer.ResolvePalette(plat, StormNeogeoUiState.Instance.Settings);
            _skinLabel.Text = palette.DisplayName == "None" ? NeogeoLoc.T("SkinNoneLabel") : palette.DisplayName;
        }

        _ovLabel.Text = NeogeoLoc.T("HudOverlayBtn");
        ToolTip.SetTip(_ovBtn, _ovLabel.Text);
        _rwLabel.Text = $"{NeogeoLoc.T("HudRewindBtn")} ({StormNeogeoUiState.Instance.Settings.RewindSpeedMultiplier:0.#}x)";
        UpdateRewindVisualState();
        UpdateFastForwardLabel();
        _fsLabel.Text = NeogeoLoc.T("HudFullscreenBtn");
        ToolTip.SetTip(_fsBtn, _fsLabel.Text);
        _svLabel.Text = NeogeoLoc.T("HudSaveStateBtn");
        ToolTip.SetTip(_svBtn, _svLabel.Text);
        _ldLabel.Text = NeogeoLoc.T("HudLoadStateBtn");
        _ssLabel.Text = NeogeoLoc.T("HudScreenshotBtn");
        ToolTip.SetTip(_ssBtn, _ssLabel.Text);
        _psLabel.Text = NeogeoLoc.T("HudPauseBtn");
        ToolTip.SetTip(_psBtn, _psLabel.Text);
        _exLabel.Text = NeogeoLoc.T("HudExitBtn");
        ToolTip.SetTip(_exBtn, _exLabel.Text);
        _shakeLabel.Text = NeogeoLoc.T("HudShakeBtn");
        ToolTip.SetTip(_shakeBtn, _shakeLabel.Text);
        _fsExitBannerLabel.Text = NeogeoLoc.T("HudExitFullscreenBanner");
        UpdateHardcoreHudButtons();
    }

    private void UpdateFastForwardLabel()
    {
        var emu = StormNeogeoUiState.Instance.Emulator;
        string txt = NeogeoLoc.Format("HudFastForwardFmt", emu.IsFastForward ? emu.FastForwardMultiplier : 1.0f);
        _ffText.Text = txt;
        ToolTip.SetTip(_ffBtn, txt);
        Color accent = Color.Parse("#F59E0B");
        _ffBtn.Background = new SolidColorBrush(emu.IsFastForward
            ? Color.FromArgb(128, accent.R, accent.G, accent.B)
            : Color.FromArgb(40, accent.R, accent.G, accent.B));
        _ffBtn.BorderBrush = new SolidColorBrush(emu.IsFastForward
            ? accent
            : Color.FromArgb(100, accent.R, accent.G, accent.B));
        _lastSyncedFfActive = emu.IsFastForward;
    }

    private void UpdateRewindVisualState()
    {
        var emu = StormNeogeoUiState.Instance.Emulator;
        bool active = emu.IsHoldRewind;
        Color accent = Color.Parse("#38BDF8");
        _rwBtn.Background = new SolidColorBrush(active
            ? Color.FromArgb(128, accent.R, accent.G, accent.B)
            : Color.FromArgb(40, accent.R, accent.G, accent.B));
        _rwBtn.BorderBrush = new SolidColorBrush(active
            ? accent
            : Color.FromArgb(100, accent.R, accent.G, accent.B));
        _lastSyncedRwActive = active;
    }

    private void UpdateHardcoreHudButtons()
    {
        bool hc = StormNeogeoUiState.Instance.Emulator.IsHardcoreMode;
        _rwBtn.IsEnabled = !hc;
        _rwBtn.Opacity = hc ? 0.42 : 1.0;
        ToolTip.SetTip(_rwBtn, hc ? NeogeoLoc.T("CoreRewindHardcoreBlocked") : NeogeoLoc.T("HudRewindBtn"));

        _ldBtn.IsEnabled = !hc;
        _ldBtn.Opacity = hc ? 0.42 : 1.0;
        ToolTip.SetTip(_ldBtn, hc ? NeogeoLoc.T("CoreLoadHardcoreBlocked") : NeogeoLoc.T("HudLoadStateBtn"));
    }

    private void ShowStartupBanner(RaGameSessionInfo session, bool hardcore)
    {
        Color accent = hardcore ? Color.Parse("#FACC15") : Color.Parse("#38BDF8");
        _raBannerCard.BorderBrush = new SolidColorBrush(accent);
        _raBannerTitle.Foreground = new SolidColorBrush(accent);
        _raBannerTitle.Text = hardcore ? NeogeoLoc.T("RaBannerHardcore") : NeogeoLoc.T("RaBannerCasual");
        _raBannerSub.Text = $"{session.GameTitle}  |  {session.UnlockedCount} / {session.TotalCount}";
        _raBannerCard.IsVisible = true;
        _raBannerTimer.Stop();
        _raBannerTimer.Start();
    }

    private void ShowUnlockToast(RaAchievementInfo ach, bool hardcore)
    {
        if (!StormNeogeoUiState.Instance.Settings.RetroAchievementsNotifications) return;
        Color accent = hardcore ? Color.Parse("#FACC15") : Color.Parse("#38BDF8");
        _raToastCard.BorderBrush = new SolidColorBrush(accent);
        _raToastBadge.Foreground = new SolidColorBrush(accent);
        string modeTag = hardcore ? NeogeoLoc.T("RaBadgeHardcore") : NeogeoLoc.T("RaBadgeCasual");
        _raToastBadge.Text = NeogeoLoc.Format("RaTrophyUnlockedFmt", modeTag, ach.Points);
        _raToastTitle.Text = ach.Title;
        _raToastDesc.Text = ach.Description;
        _raToastCard.IsVisible = true;
        _raToastTimer.Stop();
        _raToastTimer.Start();
        AuroraTactileFeedbackService.Instance.PlayAchievementChime();
    }

    private void UpdateChallengePill(string title, bool isPrimed)
    {
        if (!StormNeogeoUiState.Instance.Settings.RetroAchievementsChallengeIndicators)
        {
            _raChallengePill.IsVisible = false;
            return;
        }
        var primed = StormNeogeoUiState.Instance.Emulator.GetPrimedAchievementsSnapshot();
        if (primed.Count == 0 && !isPrimed)
        {
            _raChallengePill.IsVisible = false;
            return;
        }
        _raChallengeText.Text = primed.Count > 1
            ? NeogeoLoc.Format("RaChallengeManyFmt", primed.Count, title)
            : NeogeoLoc.Format("RaChallengeSingleFmt", title);
        _raChallengePill.IsVisible = true;
    }

    private void ShowMeasuredPill(string title, int val, int target, string fmt)
    {
        if (!StormNeogeoUiState.Instance.Settings.RetroAchievementsProgressIndicators) return;
        string progress = !string.IsNullOrWhiteSpace(fmt) ? fmt : $"{val}/{target}";
        _raMeasuredText.Text = $"{title}: {progress}";
        _raMeasuredPill.IsVisible = true;
        _raMeasuredTimer.Stop();
        _raMeasuredTimer.Start();
    }

    private void UpdateLeaderboardPill(string title, int score, string fmt, StormRaEventType type)
    {
        if (!StormNeogeoUiState.Instance.Settings.RetroAchievementsShowLeaderboardPopups) return;
        string valText = !string.IsNullOrWhiteSpace(fmt) ? fmt : score.ToString();
        _raLeaderboardText.Text = type switch
        {
            StormRaEventType.LboardStarted => NeogeoLoc.Format("RaLbBannerFmt", title),
            StormRaEventType.LboardUpdated => $"{title}: {valText}",
            StormRaEventType.LboardTriggered => NeogeoLoc.Format("RaLbSubmittedFmt", title, valText),
            StormRaEventType.LboardCanceled => NeogeoLoc.Format("RaLbCanceledFmt", title),
            _ => $"{title}: {valText}",
        };
        _raLeaderboardPill.IsVisible = true;
        _raLeaderboardTimer.Stop();
        if (type is StormRaEventType.LboardTriggered or StormRaEventType.LboardCanceled)
        {
            _raLeaderboardTimer.Start();
        }
    }

    private void OnUiTick(object? sender, EventArgs e)
    {
        if (!StormNeogeoUiState.Instance.IsEmulationActive || StormNeogeoUiState.Instance.IsPaused) return;

        var emu = StormNeogeoUiState.Instance.Emulator;
        emu.PollRaEvents();

        if (ShouldRunFgLoop())
        {
            EnsureFrameGenLoop();
        }
        else
        {
            _fgLoopActive = false;
        }

        if (!_fgLoopActive && !_fgLoopScheduled)
        {
            PushFrameToViewport();
        }

        var settings = StormNeogeoUiState.Instance.Settings;
        if (emu.IsHoldRewind != _lastSyncedRwActive)
        {
            UpdateRewindVisualState();
        }
        if (emu.IsFastForward != _lastSyncedFfActive)
        {
            UpdateFastForwardLabel();
        }
        bool hideForPad = settings.HideTouchOnGamepad && emu.Gamepad.IsAnyControllerConnected();
        if (hideForPad != _lastHideTouchForGamepad)
        {
            _lastHideTouchForGamepad = hideForPad;
            if (hideForPad && (_pointerOverlayMask != 0 || _pointerOverlayTurboMask != 0))
            {
                ReleaseOverlayButtons();
            }
            else
            {
                RefreshOverlayBitmapOnly(_lastOverlayMask == uint.MaxValue ? 0 : _lastOverlayMask);
            }
        }

        var gpPoll = emu.Gamepad.PollFullState(settings.XInputXYAsTurbo, settings.Player1GamepadIndex);
        uint gpMask = gpPoll.ButtonMask;
        uint visualMask = _keyboardMask | _pointerOverlayMask | _hudShakeMask | gpMask;
        if (visualMask != _lastOverlayMask)
        {
            _lastOverlayMask = visualMask;
            RefreshOverlayBitmapOnly(visualMask);
        }

        var metrics = StormNeogeoUiState.Instance.LastMetrics;
        if (metrics.Width > 0)
        {
            string rumbleTxt = metrics.RumbleIntensity > 0.05f ? NeogeoLoc.T("HudRumbleSuffix") : string.Empty;
            string fgTxt = StormNeogeoUiState.Instance.Settings.FrameGeneration ? " | FG 120" : string.Empty;
            _statsText.Text = $"{metrics.MeasuredFps:0.0} FPS{fgTxt} | {metrics.ActiveCore} ({metrics.Width}x{metrics.Height}){rumbleTxt}";
            if (_fpsHudOverlay.IsVisible)
            {
                _fpsHudText.Text = $"{metrics.MeasuredFps:0.0} FPS{fgTxt}  |  {metrics.FrameTimeMs:0.0} ms  |  {metrics.ActiveCore}";
            }
        }
    }

    private static bool ShouldRunFgLoop()
    {
        var st = StormNeogeoUiState.Instance;
        return st.Settings.FrameGeneration &&
               st.IsEmulationActive &&
               !st.IsPaused &&
               st.Emulator.IsRunning &&
               !st.Emulator.IsPaused;
    }

    private void EnsureFrameGenLoop()
    {
        if (!ShouldRunFgLoop())
        {
            _fgLoopActive = false;
            return;
        }

        if (_fgLoopScheduled) return;
        if (TopLevel.GetTopLevel(this) == null) return;

        _fgLoopActive = true;
        ScheduleNextFgFrame();
    }

    private void ScheduleNextFgFrame()
    {
        if (_fgLoopScheduled) return;
        if (!ShouldRunFgLoop())
        {
            _fgLoopActive = false;
            return;
        }

        var top = TopLevel.GetTopLevel(this);
        if (top == null)
        {
            _fgLoopActive = false;
            return;
        }

        _fgLoopScheduled = true;
        top.RequestAnimationFrame(_ =>
        {
            _fgLoopScheduled = false;
            if (!ShouldRunFgLoop())
            {
                _fgLoopActive = false;
                return;
            }

            _fgLoopActive = true;
            PushFrameToViewport();
            ScheduleNextFgFrame();
        });
    }

    private void PushFrameToViewport()
    {
        var emu = StormNeogeoUiState.Instance.Emulator;
        var settings = StormNeogeoUiState.Instance.Settings;
        var effectiveFilter = settings.VideoFilter;

        var plat = emu.ActivePlatform == StormPlatform.None ? StormPlatform.Gba : emu.ActivePlatform;
        var activeProf = settings.GetOverlayProfileForPlatform(plat);
        _lcdViewport.UpdateFromSession(
            emu,
            effectiveFilter,
            settings.FsrSharpness,
            settings.FsrQualityMode,
            settings.FrameGeneration,
            settings.Depth3dMode,
            settings.Depth3dStrength,
            activeProf.RetroArchShaderPath);

        if (_lcdViewport.SourceWidth > 0 && _lcdViewport.SourceHeight > 0 &&
            (_lcdW != _lcdViewport.SourceWidth || _lcdH != _lcdViewport.SourceHeight))
        {
            _lcdW = _lcdViewport.SourceWidth;
            _lcdH = _lcdViewport.SourceHeight;
            InvalidateStageVisuals(force: true);
        }
    }

    protected override void OnDetachedFromVisualTree(VisualTreeAttachmentEventArgs e)
    {
        _fgLoopActive = false;
        _fgLoopScheduled = false;
        base.OnDetachedFromVisualTree(e);
    }

    private void InvalidateStageVisuals(bool force)
    {
        int w = (int)Math.Round(_stageHost.Bounds.Width);
        int h = (int)Math.Round(_stageHost.Bounds.Height);
        if (w < 64 || h < 64) return;

        var settings = StormNeogeoUiState.Instance.Settings;
        var plat = StormNeogeoUiState.Instance.Emulator.ActivePlatform;
        if (plat == StormPlatform.None) plat = StormPlatform.Gba;
        _shakeBtn.IsVisible = plat == StormPlatform.PokemonMini;

        int natW = _lcdW > 0 ? _lcdW : (plat == StormPlatform.Gba ? 240 : (plat == StormPlatform.PokemonMini ? 96 : 160));
        int natH = _lcdH > 0 ? _lcdH : (plat == StormPlatform.Gba ? 160 : (plat == StormPlatform.PokemonMini ? 64 : 144));

        var palette = NeogeoConsoleSkinRenderer.ResolvePalette(plat, settings);
        _skinLabel.Text = palette.DisplayName == "None" ? NeogeoLoc.T("SkinNoneLabel") : palette.DisplayName;

        var vp = NeogeoConsoleSkinRenderer.ComputeScreenViewport(w, h, natW, natH, plat, settings);
        _lastViewportRect = vp;
        var activeProf = settings.GetOverlayProfileForPlatform(plat);
        int rot = activeProf.ScreenRect?.RotationDeg ?? 0;
        bool rotSwap = rot == 90 || rot == 270;
        double imgW = rotSwap ? vp.Height : vp.Width;
        double imgH = rotSwap ? vp.Width : vp.Height;
        double imgX = vp.X + (vp.Width - imgW) * 0.5;
        double imgY = vp.Y + (vp.Height - imgH) * 0.5;

        _lcdViewport.Width = imgW;
        _lcdViewport.Height = imgH;
        _lcdViewport.Margin = new Thickness(imgX, imgY, 0, 0);
        _lcdViewport.RenderTransformOrigin = new RelativePoint(0.5, 0.5, RelativeUnit.Relative);
        _lcdViewport.RenderTransform = rot != 0 ? new RotateTransform(rot) : null;
        _lcdViewport.InvalidateVisual();

        var prof = settings.GetOverlayProfileForPlatform(plat);
        bool hideSkin = NeogeoConsoleSkinRenderer.ShouldHideSkinForScreen(plat, settings);
        bool showBezel = hideSkin &&
                         prof.BezelTheme != SystemBezelTheme.None &&
                         (prof.ScreenRect?.ScreenPreset ?? 0) != 2 &&
                         !(StormNeogeoUiState.Instance.IsFullscreen && (prof.ScreenRect?.HideSkinInFullscreen ?? true));

        _chassisImage.IsVisible = !hideSkin || showBezel;
        string skinKey = $"{w}x{h}|{plat}|{settings.ConsoleSkinEnabled}|{palette.DisplayName}|{settings.SkinNightDimming}|{hideSkin}|{showBezel}|{prof.BezelTheme}|{prof.CustomBezelPath}|{prof.BezelDimmingPercent}|{vp.X},{vp.Y},{vp.Width},{vp.Height}";
        if ((!hideSkin || showBezel) && (force || skinKey != _lastSkinKey || _lastSkinPlatform != plat))
        {
            _lastSkinKey = skinKey;
            _lastSkinPlatform = plat;
            _chassisImage.Source = !hideSkin
                ? NeogeoConsoleSkinRenderer.RenderChassisBitmap(w, h, vp, plat, palette, settings.SkinNightDimming)
                : NeogeoBezelRenderer.RenderBezelBitmap(w, h, vp, plat, prof);
        }

        string ovKey = $"{w}x{h}|{plat}|{prof.OverlayLayout}|{prof.ButtonStyle}|{prof.LeftControlMode}|{prof.Opacity:0.00}|{prof.Scale:0.00}|{prof.ShowControlsDeck}|{prof.ShowLR}|{prof.ShowTurboButtons}|{prof.SeparateABButtons}|{prof.AbSpacingPercent}|{prof.BezelTheme}|{vp.X},{vp.Y}";
        if (force || ovKey != _lastOverlayKey)
        {
            _lastOverlayKey = ovKey;
            _hitboxes = NeogeoOverlayRenderer.ComputeHitboxes(w, h, prof, plat);
            RefreshOverlayBitmapOnly(_lastOverlayMask == uint.MaxValue ? 0 : _lastOverlayMask);
        }
    }

    private void RefreshOverlayBitmapOnly(uint pressedMask)
    {
        int w = (int)Math.Round(_stageHost.Bounds.Width);
        int h = (int)Math.Round(_stageHost.Bounds.Height);
        if (w < 64 || h < 64) return;

        var settings = StormNeogeoUiState.Instance.Settings;
        var plat = StormNeogeoUiState.Instance.Emulator.ActivePlatform;
        if (plat == StormPlatform.None) plat = StormPlatform.Gba;
        var prof = settings.GetOverlayProfileForPlatform(plat);
        var vp = _lastViewportRect.Width > 0
            ? _lastViewportRect
            : new Rect(_lcdViewport.Margin.Left, _lcdViewport.Margin.Top, _lcdViewport.Width, _lcdViewport.Height);
        bool hideForGamepad = settings.HideTouchOnGamepad && StormNeogeoUiState.Instance.Emulator.Gamepad.IsAnyControllerConnected();
        _lastHideTouchForGamepad = hideForGamepad;
        _overlayImage.Source = NeogeoOverlayRenderer.RenderOverlayBitmap(w, h, vp, plat, prof, pressedMask, _pointerOverlayTurboMask, hideControlsDeck: !settings.ShowTouchControls || hideForGamepad);
    }

    private void OnOverlayPointerPressed(object? sender, PointerPressedEventArgs e)
    {
        Focus();
        var settings = StormNeogeoUiState.Instance.Settings;
        if (!settings.ShowTouchControls || (settings.HideTouchOnGamepad && StormNeogeoUiState.Instance.Emulator.Gamepad.IsAnyControllerConnected()))
        {
            return;
        }
        _isPointerDownOnOverlay = true;
        e.Pointer.Capture(_overlayImage);
        UpdatePointerHit(e.GetPosition(_overlayImage));
    }

    private void OnOverlayPointerMoved(object? sender, PointerEventArgs e)
    {
        if (_isPointerDownOnOverlay) UpdatePointerHit(e.GetPosition(_overlayImage));
    }

    private void OnOverlayPointerReleased(object? sender, PointerReleasedEventArgs e)
    {
        if (e.Pointer.Captured == _overlayImage)
        {
            e.Pointer.Capture(null);
        }
        ReleaseOverlayButtons();
    }

    private void ReleaseOverlayButtons()
    {
        _isPointerDownOnOverlay = false;
        _pointerOverlayMask = 0;
        _pointerOverlayTurboMask = 0;
        PushMasks();
        RefreshOverlayBitmapOnly(_lastOverlayMask == uint.MaxValue ? 0 : _lastOverlayMask);
    }

    private void UpdatePointerHit(Point p)
    {
        uint mask = 0;
        uint turboMask = 0;
        foreach (var hb in _hitboxes)
        {
            if (hb.Bounds.Contains(p))
            {
                if (hb.IsTurbo) turboMask |= (uint)hb.Key;
                else mask |= (uint)hb.Key;
            }
        }
        if (mask != _pointerOverlayMask || turboMask != _pointerOverlayTurboMask)
        {
            _pointerOverlayMask = mask;
            _pointerOverlayTurboMask = turboMask;
            PushMasks();
            RefreshOverlayBitmapOnly(_lastOverlayMask == uint.MaxValue ? 0 : _lastOverlayMask);
        }
    }

    private void OnStagePointerMoved(object? sender, PointerEventArgs e)
    {
        if (!StormNeogeoUiState.Instance.IsFullscreen)
        {
            if (_fsExitBanner.IsVisible) _fsExitBanner.IsVisible = false;
            return;
        }

        Point pos = e.GetPosition(_stageHost);
        if (pos.Y <= 54)
        {
            if (!_fsExitBanner.IsVisible) _fsExitBanner.IsVisible = true;
        }
        else if (pos.Y > 74 && _fsExitBanner.IsVisible)
        {
            _fsExitBanner.IsVisible = false;
        }
    }

    private void PushMasks()
    {
        var emu = StormNeogeoUiState.Instance.Emulator;
        emu.SetKeyboardMask(_keyboardMask);
        emu.SetP2KeyboardMask(_p2KeyboardMask);
        emu.SetOverlayMask(_pointerOverlayMask | _hudShakeMask);
        emu.SetKeyboardTurboMask(_keyboardTurboMask);
        emu.SetOverlayTurboMask(_pointerOverlayTurboMask);
    }

    private void TriggerPokemonMiniShake()
    {
        _hudShakeMask = (uint)StormKeyMask.Shake;
        PushMasks();
        _shakePulseTimer.Stop();
        _shakePulseTimer.Start();
        Focus();
    }

    private void OnViewKeyDown(object? sender, KeyEventArgs e)
    {
        if (e.Source is TextBox || TopLevel.GetTopLevel(this)?.FocusManager?.GetFocusedElement() is TextBox)
        {
            return;
        }

        var settings = StormNeogeoUiState.Instance.Settings;
        if (e.Key == Key.Escape || MatchesBindingOrDefault(e.Key, settings.KeyBindings, "Pause", Key.P))
        {
            TogglePauseMenu();
            e.Handled = true;
            return;
        }
        if (_pauseOverlay.IsVisible)
        {
            return;
        }

        if (MatchesBindingOrDefault(e.Key, settings.KeyBindings, "ShowFps", Key.F3))
        {
            settings.ShowFpsOverlay = !settings.ShowFpsOverlay;
            _fpsHudOverlay.IsVisible = settings.ShowFpsOverlay;
            StormNeogeoUiState.Instance.SaveSettings();
            StormNeogeoUiState.Instance.NotifyStatus(NeogeoLoc.T(settings.ShowFpsOverlay ? "HudFpsOverlayOn" : "HudFpsOverlayOff"));
            e.Handled = true;
            return;
        }
        if (MatchesBindingOrDefault(e.Key, settings.KeyBindings, "QuickSave", Key.F5))
        {
            PerformQuickSave(_activeSlot);
            e.Handled = true;
            return;
        }
        if (MatchesBindingOrDefault(e.Key, settings.KeyBindings, "SlotPrev", Key.F6))
        {
            _activeSlot = (_activeSlot + NeogeoEmulatorSession.SavestateSlotCount - 1) % NeogeoEmulatorSession.SavestateSlotCount;
            StormNeogeoUiState.Instance.NotifyStatus(NeogeoLoc.Format("HudSlotSelectedFmt", _activeSlot + 1));
            e.Handled = true;
            return;
        }
        if (MatchesBindingOrDefault(e.Key, settings.KeyBindings, "SlotNext", Key.F7))
        {
            _activeSlot = (_activeSlot + 1) % NeogeoEmulatorSession.SavestateSlotCount;
            StormNeogeoUiState.Instance.NotifyStatus(NeogeoLoc.Format("HudSlotSelectedFmt", _activeSlot + 1));
            e.Handled = true;
            return;
        }
        if (MatchesBindingOrDefault(e.Key, settings.KeyBindings, "QuickLoad", Key.F8))
        {
            PerformQuickLoad(_activeSlot);
            e.Handled = true;
            return;
        }
        if (MatchesBindingOrDefault(e.Key, settings.KeyBindings, "Reset", Key.F9))
        {
            StormNeogeoUiState.Instance.Emulator.Reset();
            e.Handled = true;
            return;
        }
        if (MatchesBindingOrDefault(e.Key, settings.KeyBindings, "Screenshot", Key.F12))
        {
            TakeScreenshot();
            e.Handled = true;
            return;
        }
        if (MatchesBindingOrDefault(e.Key, settings.KeyBindings, "Mute", Key.M))
        {
            settings.AudioMuted = !settings.AudioMuted;
            StormNeogeoUiState.Instance.SaveSettings();
            StormNeogeoUiState.Instance.NotifyStatus(NeogeoLoc.T(settings.AudioMuted ? "HudAudioMuted" : "HudAudioUnmuted"));
            e.Handled = true;
            return;
        }
        if (MatchesBinding(e.Key, settings.KeyBindings, "VolumeUp") ||
            ((e.KeyModifiers & KeyModifiers.Control) == 0 && e.Key is Key.VolumeUp or Key.OemPlus or Key.Add))
        {
            settings.MasterVolume = Math.Clamp((float)Math.Round(settings.MasterVolume + 0.1f, 2), 0.0f, 2.0f);
            settings.AudioMuted = false;
            StormNeogeoUiState.Instance.SaveSettings();
            StormNeogeoUiState.Instance.NotifyStatus(NeogeoLoc.Format("HudVolumeFmt", (int)Math.Round(settings.MasterVolume * 100)));
            e.Handled = true;
            return;
        }
        if (MatchesBinding(e.Key, settings.KeyBindings, "VolumeDown") ||
            ((e.KeyModifiers & KeyModifiers.Control) == 0 && e.Key is Key.VolumeDown or Key.OemMinus or Key.Subtract))
        {
            settings.MasterVolume = Math.Clamp((float)Math.Round(settings.MasterVolume - 0.1f, 2), 0.0f, 2.0f);
            StormNeogeoUiState.Instance.SaveSettings();
            StormNeogeoUiState.Instance.NotifyStatus(NeogeoLoc.Format("HudVolumeFmt", (int)Math.Round(settings.MasterVolume * 100)));
            e.Handled = true;
            return;
        }

        bool isPmShakeKey = StormNeogeoUiState.Instance.Emulator.ActivePlatform == StormPlatform.PokemonMini &&
                            MatchesBinding(e.Key, settings.KeyBindings, "Shake");

        if (MatchesBinding(e.Key, settings.KeyBindings, "OpenMenu"))
        {
            TogglePauseMenu();
            e.Handled = true;
            return;
        }
        if (MatchesBinding(e.Key, settings.KeyBindings, "ToggleTouchControls"))
        {
            settings.ShowTouchControls = !settings.ShowTouchControls;
            RefreshOverlayBitmapOnly(0);
            e.Handled = true;
            return;
        }
        if (MatchesBinding(e.Key, settings.KeyBindings, "LockScreenView"))
        {
            settings.ScreenViewLocked = !settings.ScreenViewLocked;
            e.Handled = true;
            return;
        }
        if (!isPmShakeKey && MatchesBinding(e.Key, settings.KeyBindings, "HoldFastForward"))
        {
            var emu = StormNeogeoUiState.Instance.Emulator;
            if (!emu.IsFastForward) { emu.SetFastForward(true, settings.FastForwardMultiplier); UpdateFastForwardLabel(); }
            e.Handled = true;
            return;
        }
        if (!isPmShakeKey && MatchesBinding(e.Key, settings.KeyBindings, "FastForward"))
        {
            var emu = StormNeogeoUiState.Instance.Emulator;
            if (string.Equals(settings.FastForwardMode, "hold", StringComparison.OrdinalIgnoreCase))
            {
                if (!emu.IsFastForward) { emu.SetFastForward(true, settings.FastForwardMultiplier); UpdateFastForwardLabel(); }
            }
            else
            {
                ToggleFastForward();
            }
            e.Handled = true;
            return;
        }
        if (MatchesBinding(e.Key, settings.KeyBindings, "SlowMotion"))
        {
            var emu = StormNeogeoUiState.Instance.Emulator;
            emu.SetSlowMotion(!emu.IsSlowMotion);
            e.Handled = true;
            return;
        }
        if (MatchesBinding(e.Key, settings.KeyBindings, "FrameAdvance"))
        {
            StormNeogeoUiState.Instance.Emulator.StepSingleFrame();
            PushFrameToViewport();
            e.Handled = true;
            return;
        }
        if (MatchesBinding(e.Key, settings.KeyBindings, "Rewind"))
        {
            StormNeogeoUiState.Instance.Emulator.SetHoldRewind(true);
            PerformRewind();
            e.Handled = true;
            return;
        }

        uint bit = MapKeyToMask(e.Key, settings.KeyBindings);
        uint turboBit = MapKeyToTurboMask(e.Key, settings.KeyBindings);
        uint p2Bit = MapKeyToMask(e.Key, settings.Player2KeyBindings);
        if (bit != 0 || turboBit != 0 || p2Bit != 0)
        {
            _keyboardMask |= bit;
            _keyboardTurboMask |= turboBit;
            _p2KeyboardMask |= p2Bit;
            PushMasks();
            e.Handled = true;
        }
    }

    private void OnViewKeyUp(object? sender, KeyEventArgs e)
    {
        if (_pauseOverlay.IsVisible || e.Source is TextBox || TopLevel.GetTopLevel(this)?.FocusManager?.GetFocusedElement() is TextBox)
        {
            return;
        }
        var settings = StormNeogeoUiState.Instance.Settings;
        bool isPmShakeKey = StormNeogeoUiState.Instance.Emulator.ActivePlatform == StormPlatform.PokemonMini &&
                            MatchesBinding(e.Key, settings.KeyBindings, "Shake");

        if (!isPmShakeKey && MatchesBinding(e.Key, settings.KeyBindings, "HoldFastForward"))
        {
            StormNeogeoUiState.Instance.Emulator.SetFastForward(false, 1.0f);
            UpdateFastForwardLabel();
            e.Handled = true;
            return;
        }
        if (!isPmShakeKey && MatchesBinding(e.Key, settings.KeyBindings, "FastForward") &&
            string.Equals(settings.FastForwardMode, "hold", StringComparison.OrdinalIgnoreCase))
        {
            StormNeogeoUiState.Instance.Emulator.SetFastForward(false, 1.0f);
            UpdateFastForwardLabel();
            e.Handled = true;
            return;
        }

        if (MatchesBinding(e.Key, settings.KeyBindings, "Rewind"))
        {
            StormNeogeoUiState.Instance.Emulator.SetHoldRewind(false);
            e.Handled = true;
            return;
        }

        uint bit = MapKeyToMask(e.Key, settings.KeyBindings);
        uint turboBit = MapKeyToTurboMask(e.Key, settings.KeyBindings);
        uint p2Bit = MapKeyToMask(e.Key, settings.Player2KeyBindings);
        if (bit != 0 || turboBit != 0 || p2Bit != 0)
        {
            _keyboardMask &= ~bit;
            _keyboardTurboMask &= ~turboBit;
            _p2KeyboardMask &= ~p2Bit;
            PushMasks();
            e.Handled = true;
        }
    }

    private static uint MapKeyToTurboMask(Key key, Dictionary<string, string> map)
    {
        if (MatchesBinding(key, map, "TurboA")) return (uint)StormKeyMask.A;
        if (MatchesBinding(key, map, "TurboB")) return (uint)StormKeyMask.B;
        if (MatchesBinding(key, map, "TurboL")) return (uint)StormKeyMask.L;
        if (MatchesBinding(key, map, "TurboR")) return (uint)StormKeyMask.R;
        return 0;
    }

    private static bool MatchesBinding(Key key, Dictionary<string, string> map, string action)
    {
        return map.TryGetValue(action, out string? name) &&
               Enum.TryParse<Key>(name, true, out var parsed) &&
               parsed == key;
    }

    private static bool MatchesBindingOrDefault(Key key, Dictionary<string, string> map, string action, Key fallback)
    {
        if (map.TryGetValue(action, out string? name) && Enum.TryParse<Key>(name, true, out var parsed))
        {
            return parsed == key;
        }
        return key == fallback;
    }

    private static uint MapKeyToMask(Key key, Dictionary<string, string> map)
    {
        if (MatchesBinding(key, map, "Up")) return (uint)StormKeyMask.Up;
        if (MatchesBinding(key, map, "Down")) return (uint)StormKeyMask.Down;
        if (MatchesBinding(key, map, "Left")) return (uint)StormKeyMask.Left;
        if (MatchesBinding(key, map, "Right")) return (uint)StormKeyMask.Right;
        if (MatchesBinding(key, map, "A")) return (uint)StormKeyMask.A;
        if (MatchesBinding(key, map, "B")) return (uint)StormKeyMask.B;
        if (MatchesBinding(key, map, "C")) return (uint)StormKeyMask.C;
        if (MatchesBinding(key, map, "L")) return (uint)StormKeyMask.L;
        if (MatchesBinding(key, map, "R")) return (uint)StormKeyMask.R;
        if (MatchesBinding(key, map, "Start")) return (uint)StormKeyMask.Start;
        if (MatchesBinding(key, map, "Select")) return (uint)StormKeyMask.Select;
        if (MatchesBinding(key, map, "Power")) return (uint)StormKeyMask.Power;
        if (MatchesBinding(key, map, "Shake")) return (uint)StormKeyMask.Shake;
        return 0;
    }

    private void CyclePlatformSkin()
    {
        var s = StormNeogeoUiState.Instance.Settings;
        var plat = StormNeogeoUiState.Instance.Emulator.ActivePlatform;
        if (!s.ConsoleSkinEnabled)
        {
            s.ConsoleSkinEnabled = true;
            if (plat is StormPlatform.Gb or StormPlatform.Sgb && s.GbConsoleSkin == GbConsoleSkin.None)
                s.GbConsoleSkin = GbConsoleSkin.DmgClassicGray;
            else if (plat == StormPlatform.Gbc && s.GbcConsoleSkin == GbcConsoleSkin.None)
                s.GbcConsoleSkin = GbcConsoleSkin.AtomicPurple;
            else if (plat == StormPlatform.PokemonMini && s.PokemonMiniConsoleSkin == PokemonMiniConsoleSkin.None)
                s.PokemonMiniConsoleSkin = PokemonMiniConsoleSkin.WooperBlue;
            else if (plat == StormPlatform.Gba && s.GbaConsoleSkin == GbaConsoleSkin.None)
                s.GbaConsoleSkin = GbaConsoleSkin.GbaIndigo;
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
            Focus();
            return;
        }

        bool turnedOff = false;
        if (plat is StormPlatform.Gb or StormPlatform.Sgb)
        {
            int n = Enum.GetValues<GbConsoleSkin>().Length;
            s.GbConsoleSkin = (GbConsoleSkin)(((int)s.GbConsoleSkin + 1) % n);
            turnedOff = s.GbConsoleSkin == GbConsoleSkin.None;
        }
        else if (plat == StormPlatform.Gbc)
        {
            int n = Enum.GetValues<GbcConsoleSkin>().Length;
            s.GbcConsoleSkin = (GbcConsoleSkin)(((int)s.GbcConsoleSkin + 1) % n);
            turnedOff = s.GbcConsoleSkin == GbcConsoleSkin.None;
        }
        else if (plat == StormPlatform.PokemonMini)
        {
            int n = Enum.GetValues<PokemonMiniConsoleSkin>().Length;
            s.PokemonMiniConsoleSkin = (PokemonMiniConsoleSkin)(((int)s.PokemonMiniConsoleSkin + 1) % n);
            turnedOff = s.PokemonMiniConsoleSkin == PokemonMiniConsoleSkin.None;
        }
        else
        {
            int n = Enum.GetValues<GbaConsoleSkin>().Length;
            s.GbaConsoleSkin = (GbaConsoleSkin)(((int)s.GbaConsoleSkin + 1) % n);
            turnedOff = s.GbaConsoleSkin == GbaConsoleSkin.None;
        }
        if (turnedOff) s.ConsoleSkinEnabled = false;
        StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
        Focus();
    }

    private void ToggleControlsDeck()
    {
        var plat = StormNeogeoUiState.Instance.Emulator.ActivePlatform;
        if (plat == StormPlatform.None) plat = StormPlatform.Gba;
        var prof = StormNeogeoUiState.Instance.Settings.GetOverlayProfileForPlatform(plat);
        prof.ShowControlsDeck = !prof.ShowControlsDeck;
        StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
        Focus();
    }

    private void ToggleFastForward()
    {
        var emu = StormNeogeoUiState.Instance.Emulator;
        SetFastForwardActive(!emu.IsFastForward);
        Focus();
    }

    private void SetFastForwardActive(bool enabled)
    {
        var emu = StormNeogeoUiState.Instance.Emulator;
        float mult = StormNeogeoUiState.Instance.Settings.FastForwardMultiplier;
        emu.SetFastForward(enabled, mult);
        UpdateFastForwardLabel();
        UpdateRewindVisualState();
    }

    private void SetRewindActive(bool enabled)
    {
        var emu = StormNeogeoUiState.Instance.Emulator;
        if (enabled && (emu.IsHardcoreMode || !StormNeogeoUiState.Instance.RetroAchievements.IsFeatureAllowedInCurrentMode("rewind")))
        {
            StormNeogeoUiState.Instance.NotifyStatus(NeogeoLoc.T("CoreRewindHardcoreBlocked"));
            emu.SetHoldRewind(false);
            UpdateRewindVisualState();
            return;
        }
        emu.SetHoldRewind(enabled);
        UpdateRewindVisualState();
        UpdateFastForwardLabel();
    }

    private void AttachSpeedHotkeyGestures(Button btn, SpeedHotkeyGestureHandler controller, Action onRightClick)
    {
        DispatcherTimer? holdTimer = null;
        btn.AddHandler(InputElement.PointerPressedEvent, (_, ev) =>
        {
            var props = ev.GetCurrentPoint(btn).Properties;
            if (props.IsRightButtonPressed)
            {
                onRightClick();
                ev.Handled = true;
                return;
            }
            if (!props.IsLeftButtonPressed) return;
            long token = controller.OnPressDown(Environment.TickCount64);
            holdTimer?.Stop();
            holdTimer = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(SpeedHotkeyGestureHandler.HoldThresholdMs) };
            holdTimer.Tick += (_, _) =>
            {
                holdTimer.Stop();
                controller.OnHoldTimeout(token);
            };
            holdTimer.Start();
            AuroraTactileFeedbackService.Instance.PlayClick();
        }, RoutingStrategies.Tunnel);

        btn.AddHandler(InputElement.PointerReleasedEvent, (_, ev) =>
        {
            holdTimer?.Stop();
            if (ev.InitialPressMouseButton == MouseButton.Left)
            {
                controller.OnRelease(Environment.TickCount64);
            }
        }, RoutingStrategies.Tunnel);

        btn.PointerCaptureLost += (_, _) =>
        {
            holdTimer?.Stop();
            controller.OnCancel();
        };
    }

    private void ShowSpeedRadialOverlay(bool isFastForward)
    {
        CloseSpeedRadialOverlay();
        var st = StormNeogeoUiState.Instance.Settings;
        var emu = StormNeogeoUiState.Instance.Emulator;
        float[] opts = isFastForward
            ? [1.5f, 2.0f, 3.0f, 4.0f, 6.0f, 8.0f]
            : [0.5f, 1.0f, 2.0f, 3.0f, 4.0f];
        float current = isFastForward ? st.FastForwardMultiplier : st.RewindSpeedMultiplier;
        Color accent = isFastForward ? Color.Parse("#F59E0B") : Color.Parse("#38BDF8");
        string title = isFastForward ? NeogeoLoc.T("FastForwardSpeedLabel").TrimEnd(':') : NeogeoLoc.T("RewindSpeedLabel").TrimEnd(':');

        const double wheelSize = 250;
        const double ringRadius = 86;
        const double nodeSize = 50;
        var wheelCanvas = new Canvas { Width = wheelSize, Height = wheelSize };

        wheelCanvas.Children.Add(new Border
        {
            Width = wheelSize,
            Height = wheelSize,
            CornerRadius = new CornerRadius(wheelSize * 0.5),
            Background = new SolidColorBrush(Color.FromArgb(235, 13, 18, 32)),
            BorderBrush = new SolidColorBrush(Color.FromArgb(140, accent.R, accent.G, accent.B)),
            BorderThickness = new Thickness(1.5),
        });

        var hub = new Border
        {
            Width = 86,
            Height = 86,
            CornerRadius = new CornerRadius(43),
            Background = new SolidColorBrush(Color.FromArgb(245, 22, 29, 48)),
            BorderBrush = new SolidColorBrush(accent),
            BorderThickness = new Thickness(1.5),
            Child = new StackPanel
            {
                VerticalAlignment = VerticalAlignment.Center,
                HorizontalAlignment = HorizontalAlignment.Center,
                Spacing = 2,
                Children =
                {
                    new TextBlock
                    {
                        Text = $"{current:0.#}x",
                        FontSize = 16,
                        FontWeight = FontWeight.Black,
                        Foreground = new SolidColorBrush(accent),
                        HorizontalAlignment = HorizontalAlignment.Center,
                    },
                    new TextBlock
                    {
                        Text = title,
                        FontSize = 9.5,
                        FontWeight = FontWeight.SemiBold,
                        Foreground = StormThemeBrushes.SecondaryText,
                        TextWrapping = TextWrapping.Wrap,
                        TextAlignment = TextAlignment.Center,
                        MaxWidth = 74,
                        HorizontalAlignment = HorizontalAlignment.Center,
                    },
                },
            },
        };
        Canvas.SetLeft(hub, (wheelSize - 86) * 0.5);
        Canvas.SetTop(hub, (wheelSize - 86) * 0.5);
        wheelCanvas.Children.Add(hub);

        for (int i = 0; i < opts.Length; i++)
        {
            float spd = opts[i];
            double angle = (-Math.PI * 0.5) + (2.0 * Math.PI * i / opts.Length);
            double cx = (wheelSize * 0.5) + ringRadius * Math.Cos(angle) - (nodeSize * 0.5);
            double cy = (wheelSize * 0.5) + ringRadius * Math.Sin(angle) - (nodeSize * 0.5);
            bool selected = Math.Abs(current - spd) < 0.25f;
            var node = new Border
            {
                Width = nodeSize,
                Height = nodeSize,
                CornerRadius = new CornerRadius(nodeSize * 0.5),
                Cursor = new Cursor(StandardCursorType.Hand),
                Background = new SolidColorBrush(selected ? accent : Color.FromArgb(245, 24, 32, 54)),
                BorderBrush = new SolidColorBrush(selected ? Colors.White : Color.FromArgb(140, accent.R, accent.G, accent.B)),
                BorderThickness = new Thickness(selected ? 2 : 1.2),
                Child = new TextBlock
                {
                    Text = $"{spd:0.#}x",
                    FontSize = 12,
                    FontWeight = FontWeight.Bold,
                    Foreground = selected ? Brushes.Black : Brushes.White,
                    HorizontalAlignment = HorizontalAlignment.Center,
                    VerticalAlignment = VerticalAlignment.Center,
                },
            };
            node.PointerPressed += (_, ev) =>
            {
                AuroraTactileFeedbackService.Instance.PlayClick();
                if (isFastForward)
                {
                    st.FastForwardMultiplier = spd;
                    if (emu.IsFastForward) emu.SetFastForward(true, spd);
                    UpdateFastForwardLabel();
                }
                else
                {
                    st.RewindSpeedMultiplier = spd;
                    emu.SetRewindSpeedMultiplier(spd);
                    _rwLabel.Text = $"{NeogeoLoc.T("HudRewindBtn")} ({spd:0.#}x)";
                }
                StormNeogeoUiState.Instance.SaveSettings();
                CloseSpeedRadialOverlay();
                ev.Handled = true;
            };
            Canvas.SetLeft(node, cx);
            Canvas.SetTop(node, cy);
            wheelCanvas.Children.Add(node);
        }

        var contentCol = new StackPanel
        {
            Spacing = 10,
            HorizontalAlignment = HorizontalAlignment.Center,
            VerticalAlignment = VerticalAlignment.Center,
            Children =
            {
                wheelCanvas,
                new Border
                {
                    Padding = new Thickness(12, 6),
                    CornerRadius = new CornerRadius(10),
                    Background = new SolidColorBrush(Color.FromArgb(230, 13, 18, 32)),
                    BorderBrush = StormThemeBrushes.SubtleBorder,
                    BorderThickness = new Thickness(1),
                    Child = new TextBlock
                    {
                        Text = NeogeoLoc.T("SpeedRadialHint"),
                        FontSize = 11,
                        Foreground = StormThemeBrushes.SecondaryText,
                        HorizontalAlignment = HorizontalAlignment.Center,
                    },
                },
            },
        };

        _speedRadialOverlay = new Border
        {
            Background = new SolidColorBrush(Color.FromArgb(160, 4, 6, 12)),
            Child = contentCol,
        };
        _speedRadialOverlay.PointerPressed += (_, ev) =>
        {
            if (ReferenceEquals(ev.Source, _speedRadialOverlay))
            {
                CloseSpeedRadialOverlay();
                ev.Handled = true;
            }
        };
        _stageHost.Children.Add(_speedRadialOverlay);
    }

    private void CloseSpeedRadialOverlay()
    {
        if (_speedRadialOverlay != null)
        {
            _stageHost.Children.Remove(_speedRadialOverlay);
            _speedRadialOverlay = null;
        }
    }

    private sealed class SpeedHotkeyGestureHandler(
        Func<bool> isActiveProvider,
        Action<bool> onSetActive,
        Action onOpenRadialWheel)
    {
        public const long HoldThresholdMs = 260;
        public const long DoubleTapWindowMs = 280;

        private bool _isPressed;
        private long _pressStartMs;
        private long _pressToken;
        private bool _holdActivated;
        private bool _stateBeforePress;
        private bool _preFirstTapActive;
        private long _lastTapUpMs = -1;
        private bool _isSecondTapCandidate;

        public long OnPressDown(long nowMs)
        {
            _pressToken++;
            _isPressed = true;
            _holdActivated = false;
            _pressStartMs = nowMs;
            _stateBeforePress = isActiveProvider();
            _isSecondTapCandidate = _lastTapUpMs >= 0 && (nowMs - _lastTapUpMs) <= DoubleTapWindowMs;
            return _pressToken;
        }

        public void OnHoldTimeout(long token)
        {
            if (!_isPressed || token != _pressToken || _holdActivated) return;
            _holdActivated = true;
            _isSecondTapCandidate = false;
            _lastTapUpMs = -1;
            onSetActive(true);
        }

        public void OnRelease(long nowMs)
        {
            if (!_isPressed) return;
            _isPressed = false;
            _pressToken++;
            long heldMs = Math.Max(0, nowMs - _pressStartMs);
            if (_holdActivated || heldMs >= HoldThresholdMs)
            {
                _holdActivated = false;
                _isSecondTapCandidate = false;
                _lastTapUpMs = -1;
                onSetActive(false);
                return;
            }
            if (_isSecondTapCandidate)
            {
                _isSecondTapCandidate = false;
                _lastTapUpMs = -1;
                onSetActive(_preFirstTapActive);
                onOpenRadialWheel();
                return;
            }
            _preFirstTapActive = _stateBeforePress;
            onSetActive(!_stateBeforePress);
            _lastTapUpMs = nowMs;
        }

        public void OnCancel()
        {
            if (_isPressed && _holdActivated)
            {
                onSetActive(false);
            }
            _isPressed = false;
            _holdActivated = false;
            _isSecondTapCandidate = false;
            _pressToken++;
        }
    }

    private void TogglePauseMenu() => SetPauseOverlay(!_pauseOverlay.IsVisible);

    private void SetPauseOverlay(bool open)
    {
        _pauseOverlay.IsVisible = open;
        if (open)
        {
            _keyboardMask = 0;
            _pointerOverlayMask = 0;
            PushMasks();
        }
        StormNeogeoUiState.Instance.SetPaused(open);
        UpdateRewindVisualState();
        if (open)
        {
            _fgLoopActive = false;
            _pauseOverlay.RefreshOnOpen();
        }
        else
        {
            EnsureFrameGenLoop();
            Focus();
        }
    }

    private void PerformQuickSave(int slot)
    {
        _activeSlot = slot;
        var emu = StormNeogeoUiState.Instance.Emulator;
        if (emu.SaveState(slot))
        {
            byte[] snap = [];
            emu.CopyCurrentFrameBgra(ref snap, out int w, out int h);
            if (snap.Length > 0)
            {
                string thumbPath = StormNeogeoPaths.GetSaveStateThumbnailPath(emu.ActiveRomKey, slot);
                BitmapHelper.SaveBgraPng(snap, w, h, thumbPath);
            }
            AuroraTactileFeedbackService.Instance.PlayAchievementChime();
        }
    }

    private void PerformQuickLoad(int slot)
    {
        if (StormNeogeoUiState.Instance.Emulator.IsHardcoreMode ||
            !StormNeogeoUiState.Instance.RetroAchievements.IsFeatureAllowedInCurrentMode("loadstate"))
        {
            StormNeogeoUiState.Instance.NotifyStatus(NeogeoLoc.T("CoreLoadHardcoreBlocked"));
            return;
        }
        _activeSlot = slot;
        if (StormNeogeoUiState.Instance.Emulator.LoadState(slot))
        {
            PushFrameToViewport();
            if (_pauseOverlay.IsVisible)
            {
                SetPauseOverlay(false);
            }
            AuroraTactileFeedbackService.Instance.PlayClick();
        }
    }

    private void PerformRewind()
    {
        if (StormNeogeoUiState.Instance.Emulator.IsHardcoreMode ||
            !StormNeogeoUiState.Instance.RetroAchievements.IsFeatureAllowedInCurrentMode("rewind"))
        {
            StormNeogeoUiState.Instance.NotifyStatus(NeogeoLoc.T("CoreRewindHardcoreBlocked"));
            return;
        }
        if (StormNeogeoUiState.Instance.Emulator.RewindStep())
        {
            PushFrameToViewport();
            StormNeogeoUiState.Instance.NotifyStatus(NeogeoLoc.T("HudRewindDone"));
        }
    }

    private void TakeScreenshot()
    {
        try
        {
            byte[] snap = [];
            int bytes = StormNeogeoUiState.Instance.Emulator.CopyCurrentFrameBgra(ref snap, out int w, out int h);
            if (bytes <= 0) return;
            string key = StormNeogeoPaths.SanitizeFileKey(StormNeogeoUiState.Instance.Emulator.ActiveRomKey);
            string file = Path.Combine(StormNeogeoPaths.ScreenshotsDirectory, $"{key}_{DateTime.Now:yyyyMMdd_HHmmss}.png");
            BitmapHelper.SaveBgraPng(snap, w, h, file);
            AuroraTactileFeedbackService.Instance.PlayAchievementChime();
            StormNeogeoUiState.Instance.NotifyStatus(NeogeoLoc.Format("HudScreenshotSavedFmt", Path.GetFileName(file)));
        }
        catch (Exception ex)
        {
            StormNeogeoUiState.Instance.NotifyStatus(NeogeoLoc.Format("HudScreenshotErrFmt", ex.Message));
        }
    }

    private static (TextBlock Label, Button Btn) CreateHudPill(AuroraIconKind icon, string text, Color accent, Action onClick)
    {
        var btn = new Button
        {
            Height = 28,
            Margin = new Thickness(0, 2, 6, 2),
            Padding = new Thickness(8, 2),
            Background = new SolidColorBrush(Color.FromArgb(40, accent.R, accent.G, accent.B)),
            BorderBrush = new SolidColorBrush(Color.FromArgb(100, accent.R, accent.G, accent.B)),
            BorderThickness = new Thickness(1),
            CornerRadius = new CornerRadius(7),
            Cursor = new Cursor(StandardCursorType.Hand),
            VerticalAlignment = VerticalAlignment.Center
        };
        ToolTip.SetTip(btn, text);
        var s = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 5, VerticalAlignment = VerticalAlignment.Center };
        s.Children.Add(new AuroraVectorIcon { Kind = icon, Size = 13, VerticalAlignment = VerticalAlignment.Center });
        var tb = new TextBlock { Text = text, FontSize = 11, FontWeight = FontWeight.Medium, Foreground = Brushes.White, VerticalAlignment = VerticalAlignment.Center };
        s.Children.Add(tb);
        btn.Content = s;
        btn.Click += (_, _) =>
        {
            AuroraTactileFeedbackService.Instance.PlayClick();
            onClick();
        };
        return (tb, btn);
    }
}
