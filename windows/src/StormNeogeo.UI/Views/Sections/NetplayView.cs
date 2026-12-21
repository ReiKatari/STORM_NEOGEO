// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using System.Globalization;
using Avalonia;
using Avalonia.Controls;
using Avalonia.Input;
using Avalonia.Layout;
using Avalonia.Media;
using Avalonia.Threading;
using Storm.AuroraFluid.Kit.Controls;
using Storm.AuroraFluid.Kit.Icons;
using Storm.AuroraFluid.Kit.Services;
using StormNeogeo.Core.Engine;
using StormNeogeo.Core.Localization;
using StormNeogeo.Core.Native;
using StormNeogeo.UI.Common;

namespace StormNeogeo.UI.Views.Sections;

/// <summary>
/// Netplay, Link Cable, Wireless RFU, IR, Dolphin JoyBus and GB Printer control panel section.
/// 1:1 twin of STORM NEOGEO NetplayView with two AuroraGlassCard blocks inside a ScrollViewer.
/// </summary>
public class NetplayView : ScrollViewer
{
    private static readonly StormLinkMode[] LinkModes =
    [
        StormLinkMode.LanHost,
        StormLinkMode.LanClient,
        StormLinkMode.WirelessHost,
        StormLinkMode.WirelessClient,
        StormLinkMode.IrHost,
        StormLinkMode.IrClient,
        StormLinkMode.DolphinJoyBus,
        StormLinkMode.GbPrinter,
        StormLinkMode.LocalLoopback
    ];

    private static readonly string[] LinkModeLocKeys =
    [
        "MpModeLanHost",
        "MpModeLanClient",
        "MpModeWirelessHost",
        "MpModeWirelessClient",
        "MpModeIrHost",
        "MpModeIrClient",
        "MpModeDolphin",
        "MpModePrinter",
        "MpModeLoopback"
    ];

    private readonly TextBlock _titleBlock;
    private readonly TextBlock _linkStatusText;
    private readonly TextBlock _modeSummaryText;
    private readonly TextBlock _actionNoteText;
    private readonly TextBlock _roomsHeader;
    private readonly TextBlock _modeLabel;
    private readonly TextBlock _roomLabel;
    private readonly TextBlock _hostIpLabel;
    private readonly TextBlock _portLabel;
    private readonly TextBlock _clockPortLabel;
    private readonly ComboBox _modeCombo;
    private readonly TextBox _roomBox;
    private readonly TextBox _hostIpBox;
    private readonly TextBox _portBox;
    private readonly TextBox _clockPortBox;
    private readonly Grid _clockPortRow;
    private readonly StackPanel _roomsStack;
    private readonly List<TextBlock> _btnLabels = [];
    private static readonly string[] BtnKeys = ["MpBtnConnect", "MpBtnDisconnect", "MpBtnScanLan", "NavSettings"];

    private readonly List<NeogeoLanRoomInfo> _discoveredRooms = [];
    private StormLinkMode _selectedMode = StormLinkMode.LanHost;
    private bool _suppressInputEvents;

    public NetplayView()
    {
        Margin = new Thickness(16, 8, 16, 8);
        Padding = new Thickness(0, 0, 14, 0);

        var rootStack = new StackPanel { Spacing = 14 };
        rootStack.Children.Add(new UnifiedNetplay4ModeCard());

        // Card 1: Link Status, Configuration Inputs & Actions
        var card = new AuroraGlassCard { Padding = new Thickness(18), SpotlightEnabled = true };
        var stack = new StackPanel { Spacing = 10 };

        var titleRow = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8, VerticalAlignment = VerticalAlignment.Center };
        titleRow.Children.Add(new AuroraVectorIcon { Kind = AuroraIconKind.WifiGlobe, Size = 22, VerticalAlignment = VerticalAlignment.Center });
        _titleBlock = new TextBlock { Text = NeogeoLoc.T("MpSectionTitle"), FontSize = 15, FontWeight = FontWeight.Bold, TextWrapping = TextWrapping.Wrap };
        titleRow.Children.Add(_titleBlock);
        stack.Children.Add(titleRow);

        _linkStatusText = new TextBlock { FontSize = 12.5, FontWeight = FontWeight.SemiBold, TextWrapping = TextWrapping.Wrap };
        _modeSummaryText = new TextBlock { FontSize = 11.5, TextWrapping = TextWrapping.Wrap };
        _actionNoteText = new TextBlock { FontSize = 11.5, TextWrapping = TextWrapping.Wrap };
        stack.Children.Add(_linkStatusText);
        stack.Children.Add(_modeSummaryText);

        var inputsPanel = new StackPanel { Spacing = 6, Margin = new Thickness(0, 4, 0, 2) };

        _modeCombo = new ComboBox
        {
            HorizontalAlignment = HorizontalAlignment.Right,
            MinWidth = 220,
            MaxWidth = 340,
            Width = 300
        };
        inputsPanel.Children.Add(CreateInputRow(NeogeoLoc.T("MpUiLinkModeLabel"), _modeCombo, out _modeLabel));
        _modeCombo.SelectionChanged += (_, _) =>
        {
            if (_suppressInputEvents || _modeCombo.SelectedIndex < 0 || _modeCombo.SelectedIndex >= LinkModes.Length) return;
            _selectedMode = LinkModes[_modeCombo.SelectedIndex];
            SyncInputsFromSettings();
        };

        _roomBox = new TextBox { HorizontalAlignment = HorizontalAlignment.Right, MinWidth = 220, MaxWidth = 340, Width = 300, Height = 30 };
        _roomBox.LostFocus += (_, _) => PersistInputs();
        inputsPanel.Children.Add(CreateInputRow(NeogeoLoc.T("MpUiRoomNameLabel"), _roomBox, out _roomLabel));

        _hostIpBox = new TextBox { HorizontalAlignment = HorizontalAlignment.Right, MinWidth = 220, MaxWidth = 340, Width = 300, Height = 30 };
        _hostIpBox.LostFocus += (_, _) => PersistInputs();
        inputsPanel.Children.Add(CreateInputRow(NeogeoLoc.T("MpUiHostIpLabel"), _hostIpBox, out _hostIpLabel));

        _portBox = new TextBox { HorizontalAlignment = HorizontalAlignment.Right, MinWidth = 220, MaxWidth = 340, Width = 300, Height = 30 };
        _portBox.LostFocus += (_, _) => PersistInputs();
        inputsPanel.Children.Add(CreateInputRow(NeogeoLoc.T("MpUiPortLabel"), _portBox, out _portLabel));

        _clockPortBox = new TextBox { HorizontalAlignment = HorizontalAlignment.Right, MinWidth = 220, MaxWidth = 340, Width = 300, Height = 30 };
        _clockPortBox.LostFocus += (_, _) => PersistInputs();
        _clockPortRow = CreateInputRow(NeogeoLoc.T("MpDolphinClockPort"), _clockPortBox, out _clockPortLabel);
        inputsPanel.Children.Add(_clockPortRow);

        stack.Children.Add(inputsPanel);

        var btnRow = new WrapPanel { Orientation = Orientation.Horizontal, Margin = new Thickness(0, 4, 0, 0) };
        btnRow.Children.Add(CreateBtn(AuroraIconKind.LanMesh, NeogeoLoc.T("MpBtnConnect"), async () =>
        {
            PersistInputs();
            StormNeogeoUiState.Instance.SaveSettings();
            var s = StormNeogeoUiState.Instance.Settings;
            string ip = _selectedMode == StormLinkMode.DolphinJoyBus ? s.DolphinIp : s.MultiplayerLastHostIp;
            int port = _selectedMode == StormLinkMode.DolphinJoyBus ? s.DolphinDataPort : s.MultiplayerPort;
            int clk = _selectedMode == StormLinkMode.DolphinJoyBus ? s.DolphinClockPort : 0;

            _actionNoteText.Text = NeogeoLoc.Format("MpUiConnectingFmt", _selectedMode);
            bool ok = await StormNeogeoUiState.Instance.Emulator.StartLinkAsync(_selectedMode, ip, port, clk, s.MultiplayerRoomName);
            await Dispatcher.UIThread.InvokeAsync(() =>
            {
                _actionNoteText.Text = ok ? NeogeoLoc.Format("MpUiStartedFmt", _selectedMode) : NeogeoLoc.T("MpUiStartHint");
                RefreshData();
            });
        }, isHero: true));

        btnRow.Children.Add(CreateBtn(AuroraIconKind.StopOctagon, NeogeoLoc.T("MpBtnDisconnect"), () =>
        {
            StormNeogeoUiState.Instance.Emulator.StopLink();
            _actionNoteText.Text = NeogeoLoc.T("MpDisconnected");
            RefreshData();
        }));

        btnRow.Children.Add(CreateBtn(AuroraIconKind.ResetCycle, NeogeoLoc.T("MpBtnScanLan"), async () =>
        {
            _actionNoteText.Text = NeogeoLoc.T("MpUiScanningLan");
            var found = await Task.Run(() => StormNeogeoUiState.Instance.Emulator.DiscoverLanRooms(1200));
            await Dispatcher.UIThread.InvokeAsync(() =>
            {
                _discoveredRooms.Clear();
                _discoveredRooms.AddRange(found);
                _actionNoteText.Text = found.Count > 0 ? NeogeoLoc.Format("MpUiFoundRoomsFmt", found.Count) : NeogeoLoc.T("MpUiNoRooms");
                RefreshData();
            });
        }));

        btnRow.Children.Add(CreateBtn(AuroraIconKind.SettingsCore, NeogeoLoc.T("NavSettings"), () =>
        {
            StormNeogeoUiState.Instance.RequestSettingsTab(5);
        }));

        stack.Children.Add(btnRow);
        stack.Children.Add(_actionNoteText);

        card.Content = stack;
        rootStack.Children.Add(card);

        // Card 2: Discovered LAN Rooms
        var roomsCard = new AuroraGlassCard { Padding = new Thickness(16), SpotlightEnabled = true };
        var roomsRoot = new StackPanel { Spacing = 8 };
        _roomsHeader = new TextBlock { Text = NeogeoLoc.T("NetplayRoomsHeader"), FontSize = 11, FontWeight = FontWeight.Bold };
        roomsRoot.Children.Add(_roomsHeader);
        _roomsStack = new StackPanel { Spacing = 6 };
        roomsRoot.Children.Add(_roomsStack);
        roomsCard.Content = roomsRoot;
        rootStack.Children.Add(roomsCard);

        Content = rootStack;

        NeogeoLoc.LanguageChanged += _ => Dispatcher.UIThread.Post(ApplyLocalization);
        StormNeogeoUiState.Instance.SettingsSaved += () => Dispatcher.UIThread.Post(RefreshData);
        StormNeogeoUiState.Instance.StateChanged += () => Dispatcher.UIThread.Post(RefreshData);
        StormThemeBrushes.BindTheme(this, ApplyThemeAndRefresh);

        ApplyLocalization();
        SyncInputsFromSettings();
        RefreshData();
    }

    private void ApplyThemeAndRefresh()
    {
        _titleBlock.Foreground = StormThemeBrushes.Accent;
        _linkStatusText.Foreground = StormThemeBrushes.PrimaryText;
        _modeSummaryText.Foreground = StormThemeBrushes.SecondaryText;
        _actionNoteText.Foreground = StormThemeBrushes.AccentSecondary;
        _roomsHeader.Foreground = StormThemeBrushes.SecondaryText;
        _modeLabel.Foreground = StormThemeBrushes.BodyText;
        _roomLabel.Foreground = StormThemeBrushes.BodyText;
        _hostIpLabel.Foreground = StormThemeBrushes.BodyText;
        _portLabel.Foreground = StormThemeBrushes.BodyText;
        _clockPortLabel.Foreground = StormThemeBrushes.BodyText;
        for (int i = 0; i < _btnLabels.Count; i++)
        {
            _btnLabels[i].Foreground = i == 0 ? Brushes.White : StormThemeBrushes.PrimaryText;
        }
        RefreshData();
    }

    private void ApplyLocalization()
    {
        _titleBlock.Text = NeogeoLoc.T("MpSectionTitle");
        _roomsHeader.Text = NeogeoLoc.T("NetplayRoomsHeader");
        _modeLabel.Text = NeogeoLoc.T("MpUiLinkModeLabel");
        _roomLabel.Text = NeogeoLoc.T("MpUiRoomNameLabel");
        _hostIpLabel.Text = NeogeoLoc.T("MpUiHostIpLabel");
        _portLabel.Text = NeogeoLoc.T("MpUiPortLabel");
        _clockPortLabel.Text = NeogeoLoc.T("MpDolphinClockPort");

        for (int i = 0; i < _btnLabels.Count && i < BtnKeys.Length; i++)
        {
            _btnLabels[i].Text = NeogeoLoc.T(BtnKeys[i]);
        }

        _suppressInputEvents = true;
        int curIdx = Math.Max(0, Array.IndexOf(LinkModes, _selectedMode));
        _modeCombo.ItemsSource = LinkModeLocKeys.Select(NeogeoLoc.T).ToArray();
        _modeCombo.SelectedIndex = curIdx;
        _suppressInputEvents = false;

        RefreshData();
    }

    private void SyncInputsFromSettings()
    {
        var s = StormNeogeoUiState.Instance.Settings;
        _suppressInputEvents = true;
        _modeCombo.SelectedIndex = Math.Max(0, Array.IndexOf(LinkModes, _selectedMode));
        _roomBox.Text = s.MultiplayerRoomName;
        _hostIpBox.Text = _selectedMode == StormLinkMode.DolphinJoyBus ? s.DolphinIp : s.MultiplayerLastHostIp;
        _portBox.Text = (_selectedMode == StormLinkMode.DolphinJoyBus ? s.DolphinDataPort : s.MultiplayerPort).ToString(CultureInfo.InvariantCulture);
        _clockPortBox.Text = s.DolphinClockPort.ToString(CultureInfo.InvariantCulture);
        _clockPortRow.IsVisible = _selectedMode == StormLinkMode.DolphinJoyBus;
        _suppressInputEvents = false;
    }

    private void PersistInputs()
    {
        var s = StormNeogeoUiState.Instance.Settings;
        if (!string.IsNullOrWhiteSpace(_roomBox.Text))
        {
            s.MultiplayerRoomName = _roomBox.Text.Trim();
        }
        string ip = (_hostIpBox.Text ?? string.Empty).Trim();
        if (!string.IsNullOrWhiteSpace(ip))
        {
            if (_selectedMode == StormLinkMode.DolphinJoyBus) s.DolphinIp = ip;
            else s.MultiplayerLastHostIp = ip;
        }
        if (int.TryParse(_portBox.Text, out int pv) && pv is >= 1024 and <= 65535)
        {
            if (_selectedMode == StormLinkMode.DolphinJoyBus) s.DolphinDataPort = pv;
            else s.MultiplayerPort = pv;
        }
        if (int.TryParse(_clockPortBox.Text, out int cv) && cv is >= 1024 and <= 65535)
        {
            s.DolphinClockPort = cv;
        }
    }

    public void RefreshData()
    {
        if (!Dispatcher.UIThread.CheckAccess())
        {
            Dispatcher.UIThread.Post(RefreshData);
            return;
        }

        var status = StormNeogeoUiState.Instance.Emulator.GetLinkStatus();
        _linkStatusText.Text = status.Mode == StormLinkMode.None
            ? NeogeoLoc.Format("MpUiStatusFmt", NeogeoLoc.T("MpDisconnected"))
            : NeogeoLoc.Format("MpUiActiveLineFmt", status.Mode, status.PlayerCount, status.Port, status.PingMs);
        _linkStatusText.Foreground = status.Connected
            ? new SolidColorBrush(StormThemeBrushes.IsDark ? Color.Parse("#34D399") : Color.Parse("#047857"))
            : StormThemeBrushes.PrimaryText;

        _modeSummaryText.Text = string.IsNullOrWhiteSpace(status.StatusText)
            ? NeogeoLoc.T("MpUiBannerDesc")
            : status.StatusText;

        _roomsStack.Children.Clear();
        if (_discoveredRooms.Count == 0)
        {
            _roomsStack.Children.Add(new TextBlock
            {
                Text = NeogeoLoc.T("MpUiNoRooms"),
                FontSize = 12,
                Foreground = StormThemeBrushes.SecondaryText,
                TextWrapping = TextWrapping.Wrap
            });
            return;
        }

        foreach (var room in _discoveredRooms)
        {
            var captured = room;
            var row = new Border
            {
                Padding = new Thickness(12, 8),
                CornerRadius = new CornerRadius(8),
                Background = StormThemeBrushes.RowSurface,
                BorderBrush = StormThemeBrushes.SubtleBorder,
                BorderThickness = new Thickness(1),
                Cursor = new Cursor(StandardCursorType.Hand)
            };

            var rg = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto"), ColumnSpacing = 10 };
            rg.Children.Add(new TextBlock
            {
                Text = $"{captured.RoomName} ({captured.HostIp}:{captured.Port}) - {captured.GameTitle} [{captured.PlayerCount}/{captured.MaxPlayers}]",
                FontSize = 12,
                FontWeight = FontWeight.SemiBold,
                Foreground = StormThemeBrushes.PrimaryText,
                VerticalAlignment = VerticalAlignment.Center,
                TextWrapping = TextWrapping.Wrap
            });
            var joinLbl = new TextBlock
            {
                Text = NeogeoLoc.T("MpUiJoinArrow"),
                FontSize = 11.5,
                FontWeight = FontWeight.Bold,
                Foreground = StormThemeBrushes.Accent,
                VerticalAlignment = VerticalAlignment.Center
            };
            rg.Children.Add(joinLbl);
            Grid.SetColumn(joinLbl, 1);

            row.Child = rg;
            row.PointerEntered += (_, _) =>
            {
                row.Background = StormThemeBrushes.HoverSurface;
                AuroraTactileFeedbackService.Instance.PlayHoverTick();
            };
            row.PointerExited += (_, _) => row.Background = StormThemeBrushes.RowSurface;
            row.PointerPressed += async (_, _) =>
            {
                AuroraTactileFeedbackService.Instance.PlayClick();
                var s = StormNeogeoUiState.Instance.Settings;
                s.MultiplayerLastHostIp = captured.HostIp;
                s.MultiplayerPort = captured.Port;
                _selectedMode = captured.Mode == StormLinkMode.WirelessHost
                    ? StormLinkMode.WirelessClient
                    : (captured.Mode == StormLinkMode.IrHost ? StormLinkMode.IrClient : StormLinkMode.LanClient);
                SyncInputsFromSettings();
                StormNeogeoUiState.Instance.SaveSettings();
                bool ok = await StormNeogeoUiState.Instance.Emulator.StartLinkAsync(_selectedMode, captured.HostIp, captured.Port, 0, captured.RoomName);
                await Dispatcher.UIThread.InvokeAsync(() =>
                {
                    _actionNoteText.Text = ok ? NeogeoLoc.Format("MpUiStartedFmt", _selectedMode) : NeogeoLoc.T("MpUiStartHint");
                    RefreshData();
                });
            };
            _roomsStack.Children.Add(row);
        }
    }

    private static Grid CreateInputRow(string labelText, Control inputCtrl, out TextBlock labelBlock)
    {
        var g = new Grid
        {
            ColumnDefinitions = new ColumnDefinitions("*,Auto"),
            ColumnSpacing = 12
        };
        labelBlock = new TextBlock
        {
            Text = labelText,
            FontSize = 11.5,
            Foreground = StormThemeBrushes.BodyText,
            VerticalAlignment = VerticalAlignment.Center,
            TextWrapping = TextWrapping.Wrap
        };
        g.Children.Add(labelBlock);
        g.Children.Add(inputCtrl);
        Grid.SetColumn(inputCtrl, 1);
        return g;
    }

    private AuroraVolumetricButton CreateBtn(AuroraIconKind icon, string text, Action onClick, bool isHero = false)
    {
        var btn = new AuroraVolumetricButton
        {
            IsHero = isHero,
            Height = 32,
            Padding = new Thickness(12, 2),
            Margin = new Thickness(0, 0, 8, 6)
        };
        var sp = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 6, VerticalAlignment = VerticalAlignment.Center };
        sp.Children.Add(new AuroraVectorIcon { Kind = icon, Size = 14, VerticalAlignment = VerticalAlignment.Center });
        var tb = new TextBlock
        {
            Text = text,
            FontSize = 11.5,
            FontWeight = FontWeight.SemiBold,
            Foreground = isHero ? Brushes.White : StormThemeBrushes.PrimaryText,
            VerticalAlignment = VerticalAlignment.Center
        };
        _btnLabels.Add(tb);
        sp.Children.Add(tb);
        btn.Content = sp;
        btn.Click += (_, _) =>
        {
            AuroraTactileFeedbackService.Instance.PlayClick();
            onClick();
        };
        return btn;
    }
}
