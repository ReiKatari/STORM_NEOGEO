// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using Avalonia;
using Avalonia.Controls;
using Avalonia.Controls.Primitives;
using Avalonia.Input;
using Avalonia.Layout;
using Avalonia.Media;
using Avalonia.Platform.Storage;
using Avalonia.Threading;
using Storm.AuroraFluid.Kit.Controls;
using Storm.AuroraFluid.Kit.Icons;
using Storm.AuroraFluid.Kit.Services;
using StormNeogeo.Core.Configuration;
using StormNeogeo.Core.Localization;
using StormNeogeo.Core.Native;
using StormNeogeo.UI.Common;
using StormNeogeo.UI.Views.Emulation;

namespace StormNeogeo.UI.Views.Skins;

/// <summary>
/// Dedicated per-system [GB] / [GBC] / [GBA] 3D Skin and Overlay customization studio
/// with live SkiaSharp mini-renders for every chassis skin and button/bezel overlay profile.
/// </summary>
public class NeogeoSkinAndOverlayViews : Grid
{
    private readonly WrapPanel _tabsRow;
    private readonly StackPanel _bodyStack;
    private readonly TextBlock _titleText;
    private readonly TextBlock _subtitleText;
    private Image? _overlayLivePreview;
    private Grid? _ovGrid;
    private Border? _previewFrame;
    private int _selectedSystemTab; // 0 = GB, 1 = GBC, 2 = GBA, 3 = Neo Geo Pocket Color

    public NeogeoSkinAndOverlayViews()
    {
        Margin = new Thickness(16, 8, 16, 12);
        RowDefinitions = new RowDefinitions("Auto,*");

        var headerCard = new AuroraGlassCard { Padding = new Thickness(16, 12), Margin = new Thickness(0, 0, 0, 10), SpotlightEnabled = true };
        var hGrid = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto"), ColumnSpacing = 12, RowSpacing = 8 };
        var titleCol = new StackPanel { Spacing = 3 };
        _titleText = new TextBlock { Text = NeogeoLoc.T("StudioTitle"), FontSize = 14.5, FontWeight = FontWeight.Bold, Foreground = StormThemeBrushes.Accent, TextWrapping = TextWrapping.Wrap };
        _subtitleText = new TextBlock { Text = NeogeoLoc.T("StudioSubtitle"), FontSize = 11.5, Foreground = StormThemeBrushes.SecondaryText, TextWrapping = TextWrapping.Wrap };
        titleCol.Children.Add(_titleText);
        titleCol.Children.Add(_subtitleText);
        hGrid.Children.Add(titleCol);

        _tabsRow = new WrapPanel { Orientation = Orientation.Horizontal, VerticalAlignment = VerticalAlignment.Center };
        _tabsRow.Children.Add(BitmapHelper.CreateIconDropdown(
        [
            new(0, StormPlatform.NeoGeoMvs.GetDisplayName(), "ic_plat_neogeo_mvs"),
            new(4, StormPlatform.NeoGeoAes.GetDisplayName(), "ic_plat_neogeo_aes"),
            new(5, StormPlatform.NeoGeoX.GetDisplayName(), "ic_plat_neogeo_x"),
            new(1, StormPlatform.NeoGeoCd.GetDisplayName(), "ic_plat_neogeo_cd"),
            new(2, StormPlatform.Ngp.GetDisplayName(), "ic_plat_ngp"),
            new(3, StormPlatform.Ngpc.GetDisplayName(), "ic_plat_ngpc"),
        ], _selectedSystemTab, idx =>
        {
            _selectedSystemTab = idx;
            RefreshBody();
        }, minWidth: 240));
        hGrid.Children.Add(_tabsRow);
        Grid.SetColumn(_tabsRow, 1);

        headerCard.Content = hGrid;
        Children.Add(headerCard);

        var scroll = new ScrollViewer
        {
            Padding = new Thickness(0, 0, 14, 0),
            HorizontalScrollBarVisibility = ScrollBarVisibility.Disabled
        };
        _bodyStack = new StackPanel { Spacing = 14 };
        scroll.Content = _bodyStack;
        Children.Add(scroll);
        Grid.SetRow(scroll, 1);

        PropertyChanged += (_, ch) =>
        {
            if (ch.Property == BoundsProperty && Bounds.Width > 0)
            {
                bool narrowHeader = Bounds.Width < 700;
                if (narrowHeader)
                {
                    hGrid.ColumnDefinitions = new ColumnDefinitions("*");
                    hGrid.RowDefinitions = new RowDefinitions("Auto,Auto");
                    Grid.SetColumn(_tabsRow, 0);
                    Grid.SetRow(_tabsRow, 1);
                }
                else
                {
                    hGrid.ColumnDefinitions = new ColumnDefinitions("*,Auto");
                    hGrid.RowDefinitions = new RowDefinitions("Auto");
                    Grid.SetColumn(_tabsRow, 1);
                    Grid.SetRow(_tabsRow, 0);
                }
                ApplyOvGridLayout();
            }
        };

        NeogeoLoc.LanguageChanged += _ => Dispatcher.UIThread.Post(() =>
        {
            _titleText.Text = NeogeoLoc.T("StudioTitle");
            _subtitleText.Text = NeogeoLoc.T("StudioSubtitle");
            RefreshBody();
        });
        StormThemeBrushes.BindTheme(this, RefreshBody);
        RefreshBody();
    }

    private void ApplyOvGridLayout()
    {
        if (_ovGrid == null || _previewFrame == null) return;
        bool stackVert = Bounds.Width > 0 && Bounds.Width < 860;
        if (stackVert)
        {
            _ovGrid.ColumnDefinitions = new ColumnDefinitions("*");
            _ovGrid.RowDefinitions = new RowDefinitions("Auto,Auto");
            Grid.SetColumn(_previewFrame, 0);
            Grid.SetRow(_previewFrame, 1);
        }
        else
        {
            _ovGrid.ColumnDefinitions = new ColumnDefinitions("*,300");
            _ovGrid.RowDefinitions = new RowDefinitions("Auto");
            Grid.SetColumn(_previewFrame, 1);
            Grid.SetRow(_previewFrame, 0);
        }
    }

    private void AddSystemTab(int idx, string code, Color color)
    {
        var b = new Border
        {
            Height = 36,
            Margin = new Thickness(0, 0, 6, 6),
            Padding = new Thickness(14, 4),
            CornerRadius = new CornerRadius(10),
            BorderThickness = new Thickness(1.5),
            Cursor = new Cursor(StandardCursorType.Hand),
            Child = new TextBlock { Text = code, FontSize = 12, FontWeight = FontWeight.Bold, Foreground = Brushes.White, VerticalAlignment = VerticalAlignment.Center, HorizontalAlignment = HorizontalAlignment.Center }
        };
        b.PointerPressed += (_, _) =>
        {
            AuroraTactileFeedbackService.Instance.PlayClick();
            _selectedSystemTab = idx;
            RefreshBody();
        };
        _tabsRow.Children.Add(b);
    }

    public void RefreshBody()
    {
        _titleText.Foreground = StormThemeBrushes.Accent;
        _subtitleText.Foreground = StormThemeBrushes.SecondaryText;
        Color[] tabColors =
        [
            Color.Parse("#8BAC0F"),
            Color.Parse("#7B42F6"),
            Color.Parse("#4F46E5"),
            Color.Parse("#3B82F6")
        ];
        for (int i = 0; i < _tabsRow.Children.Count; i++)
        {
            if (_tabsRow.Children[i] is Border b)
            {
                bool sel = i == _selectedSystemTab;
                Color c = tabColors[i];
                b.Background = sel ? new SolidColorBrush(Color.FromArgb(200, c.R, c.G, c.B)) : StormThemeBrushes.RowSurface;
                b.BorderBrush = new SolidColorBrush(sel ? c : Color.FromArgb(80, c.R, c.G, c.B));
                if (b.Child is TextBlock tb) tb.Foreground = sel ? Brushes.White : StormThemeBrushes.BodyText;
            }
        }

        _bodyStack.Children.Clear();
        var s = StormNeogeoUiState.Instance.Settings;
        StormPlatform plat = _selectedSystemTab switch
        {
            0 => StormPlatform.NeoGeoMvs,
            1 => StormPlatform.NeoGeoCd,
            2 => StormPlatform.Ngp,
            4 => StormPlatform.NeoGeoAes,
            5 => StormPlatform.NeoGeoX,
            _ => StormPlatform.Ngpc,
        };

        // 1. 3D Console Skins Catalog with Live SkiaSharp Mini-Renders
        var skinCard = new AuroraGlassCard { Padding = new Thickness(16), SpotlightEnabled = true };
        var skinStack = new StackPanel { Spacing = 10 };
        skinStack.Children.Add(new TextBlock
        {
            Text = NeogeoLoc.Format("StudioPickSkinFmt", plat),
            FontSize = 11.5,
            FontWeight = FontWeight.Bold,
            Foreground = StormThemeBrushes.Accent
        });

        var enable3dCheck = new AuroraNeonCheckBox { Label = NeogeoLoc.T("SetSkinEnable3d"), IsChecked = s.ConsoleSkinEnabled };
        enable3dCheck.IsCheckedChanged += (_, v) =>
        {
            s.ConsoleSkinEnabled = v;
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
            RefreshBody();
        };
        skinStack.Children.Add(enable3dCheck);

        var skinsWrap = new WrapPanel { Orientation = Orientation.Horizontal };
        if (_selectedSystemTab is 0 or 4 or 5)
        {
            foreach (var skin in Enum.GetValues<GbConsoleSkin>())
            {
                var pal = NeogeoConsoleSkinRenderer.GetGbPalette(skin);
                bool active = skin == GbConsoleSkin.None ? !s.ConsoleSkinEnabled : (s.ConsoleSkinEnabled && s.GbConsoleSkin == skin);
                skinsWrap.Children.Add(CreateSkinTile(plat, pal, active, () =>
                {
                    s.GbConsoleSkin = skin;
                    s.ConsoleSkinEnabled = skin != GbConsoleSkin.None;
                    StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
                    RefreshBody();
                }));
            }
        }
        else if (_selectedSystemTab == 1)
        {
            foreach (var skin in Enum.GetValues<GbcConsoleSkin>())
            {
                var pal = NeogeoConsoleSkinRenderer.GetGbcPalette(skin);
                bool active = skin == GbcConsoleSkin.None ? !s.ConsoleSkinEnabled : (s.ConsoleSkinEnabled && s.GbcConsoleSkin == skin);
                skinsWrap.Children.Add(CreateSkinTile(plat, pal, active, () =>
                {
                    s.GbcConsoleSkin = skin;
                    s.ConsoleSkinEnabled = skin != GbcConsoleSkin.None;
                    StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
                    RefreshBody();
                }));
            }
        }
        else if (_selectedSystemTab == 2)
        {
            foreach (var skin in Enum.GetValues<GbaConsoleSkin>())
            {
                var pal = NeogeoConsoleSkinRenderer.GetGbaPalette(skin);
                bool active = skin == GbaConsoleSkin.None ? !s.ConsoleSkinEnabled : (s.ConsoleSkinEnabled && s.GbaConsoleSkin == skin);
                skinsWrap.Children.Add(CreateSkinTile(plat, pal, active, () =>
                {
                    s.GbaConsoleSkin = skin;
                    s.ConsoleSkinEnabled = skin != GbaConsoleSkin.None;
                    StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
                    RefreshBody();
                }));
            }
        }
        else
        {
            foreach (var skin in Enum.GetValues<PokemonMiniConsoleSkin>())
            {
                var pal = NeogeoConsoleSkinRenderer.GetPokemonMiniPalette(skin);
                bool active = skin == PokemonMiniConsoleSkin.None ? !s.ConsoleSkinEnabled : (s.ConsoleSkinEnabled && s.PokemonMiniConsoleSkin == skin);
                skinsWrap.Children.Add(CreateSkinTile(plat, pal, active, () =>
                {
                    s.PokemonMiniConsoleSkin = skin;
                    s.ConsoleSkinEnabled = skin != PokemonMiniConsoleSkin.None;
                    StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
                    RefreshBody();
                }));
            }
        }
        skinStack.Children.Add(skinsWrap);

        var nightCheck = new AuroraNeonCheckBox { Label = NeogeoLoc.T("StudioSkinDimmingLong"), IsChecked = s.SkinNightDimming };
        nightCheck.IsCheckedChanged += (_, v) =>
        {
            s.SkinNightDimming = v;
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
        };
        skinStack.Children.Add(nightCheck);
        skinCard.Content = skinStack;
        _bodyStack.Children.Add(skinCard);

        // 1b. Per-System Auto-Adapting Bezels & Custom PNG Import
        var prof = s.GetOverlayProfileForPlatform(plat);
        var bezelCard = new AuroraGlassCard { Padding = new Thickness(16), SpotlightEnabled = true };
        var bezelStack = new StackPanel { Spacing = 10 };
        var bezelHeader = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto") };
        bezelHeader.Children.Add(new TextBlock
        {
            Text = NeogeoLoc.Format("StudioPickBezelFmt", plat),
            FontSize = 11.5,
            FontWeight = FontWeight.Bold,
            Foreground = StormThemeBrushes.Accent,
            VerticalAlignment = VerticalAlignment.Center
        });
        var importBezelBtn = new AuroraVolumetricButton { Height = 30, Padding = new Thickness(12, 0) };
        importBezelBtn.Content = new TextBlock { Text = NeogeoLoc.T("BezelImportPngBtn"), FontSize = 11, FontWeight = FontWeight.Bold, Foreground = StormThemeBrushes.PrimaryText };
        importBezelBtn.Click += async (_, _) =>
        {
            var top = TopLevel.GetTopLevel(this);
            if (top?.StorageProvider == null) return;
            var picked = await top.StorageProvider.OpenFilePickerAsync(new Avalonia.Platform.Storage.FilePickerOpenOptions
            {
                AllowMultiple = false,
                Title = NeogeoLoc.T("BezelImportPngBtn"),
                FileTypeFilter = [new Avalonia.Platform.Storage.FilePickerFileType("PNG / Image") { Patterns = ["*.png", "*.jpg", "*.jpeg", "*.webp"] }]
            });
            if (picked.Count > 0)
            {
                string? localPath = picked[0].TryGetLocalPath();
                string? imported = localPath != null ? NeogeoBezelRenderer.ImportCustomBezelPng(localPath, plat) : null;
                if (imported != null)
                {
                    prof.CustomBezelPath = imported;
                    prof.BezelTheme = SystemBezelTheme.CustomPng;
                    StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
                    RefreshBody();
                }
            }
        };
        bezelHeader.Children.Add(importBezelBtn);
        Grid.SetColumn(importBezelBtn, 1);
        bezelStack.Children.Add(bezelHeader);

        var bezelWrap = new WrapPanel { Orientation = Orientation.Horizontal };
        foreach (var bTheme in Enum.GetValues<SystemBezelTheme>())
        {
            if (bTheme == SystemBezelTheme.CustomPng && string.IsNullOrWhiteSpace(prof.CustomBezelPath)) continue;
            bool bActive = prof.BezelTheme == bTheme;
            bezelWrap.Children.Add(CreateBezelTile(plat, bTheme, prof.CustomBezelPath, bActive, () =>
            {
                prof.BezelTheme = bTheme;
                StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
                RefreshBody();
            }));
        }
        bezelStack.Children.Add(bezelWrap);
        bezelStack.Children.Add(CreateSlider(NeogeoLoc.T("BezelDimmingSlider"), 30, 100, prof.BezelDimmingPercent, "%", v =>
        {
            prof.BezelDimmingPercent = (int)Math.Round(v);
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
        }));
        bezelCard.Content = bezelStack;
        _bodyStack.Children.Add(bezelCard);

        // 2. Per-System Overlay Profile & Live SkiaSharp Preview
        var overlayCard = new AuroraGlassCard { Padding = new Thickness(16), SpotlightEnabled = true };
        _ovGrid = new Grid { ColumnDefinitions = new ColumnDefinitions("*,300"), ColumnSpacing = 16, RowSpacing = 12 };

        var controlsCol = new StackPanel { Spacing = 8 };
        controlsCol.Children.Add(new TextBlock
        {
            Text = NeogeoLoc.Format("StudioOverlayProfileFmt", plat),
            FontSize = 11.5,
            FontWeight = FontWeight.Bold,
            Foreground = StormThemeBrushes.Accent
        });

        controlsCol.Children.Add(CreateCombo(NeogeoLoc.T("StudioOverlayLayoutLabel"), Enum.GetNames<OverlayBezelStyle>(), (int)prof.OverlayLayout, idx =>
        {
            prof.OverlayLayout = (OverlayBezelStyle)idx;
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
            UpdateOverlayPreview(plat, prof);
        }));

        controlsCol.Children.Add(CreateCombo(NeogeoLoc.T("StudioBtnStyleLabel"), Enum.GetNames<OverlayButtonStyle>(), (int)prof.ButtonStyle, idx =>
        {
            prof.ButtonStyle = (OverlayButtonStyle)idx;
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
            UpdateOverlayPreview(plat, prof);
        }));

        controlsCol.Children.Add(CreateCombo(NeogeoLoc.T("SystemLcdFilterLabel"),
        [
            NeogeoLoc.T("FilterNearest"),
            NeogeoLoc.T("FilterBilinear"),
            NeogeoLoc.T("FilterLcdGrid"),
            NeogeoLoc.T("FilterRgbSubpixel"),
            NeogeoLoc.T("FilterXbrzLite"),
            NeogeoLoc.T("FilterCrtScanlines"),
            NeogeoLoc.T("FilterSharpBilinear"),
            NeogeoLoc.T("FilterFsr1"),
            NeogeoLoc.T("FilterFsr3")
        ], (int)prof.LcdFilter, idx =>
        {
            prof.LcdFilter = (StormVideoFilter)idx;
            s.VideoFilter = prof.LcdFilter;
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
        }));

        controlsCol.Children.Add(CreateSlider(NeogeoLoc.T("StudioOverlayOpacityLabel"), 0.15, 1.0, prof.Opacity, "", v =>
        {
            prof.Opacity = (float)v;
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
            UpdateOverlayPreview(plat, prof);
        }));

        controlsCol.Children.Add(CreateSlider(NeogeoLoc.T("StudioOverlayScaleLabel"), 0.6, 1.6, prof.Scale, "x", v =>
        {
            prof.Scale = (float)v;
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
            UpdateOverlayPreview(plat, prof);
        }));

        var deckCheck = new AuroraNeonCheckBox { Label = NeogeoLoc.T("StudioShowButtonsChk"), IsChecked = prof.ShowControlsDeck };
        deckCheck.IsCheckedChanged += (_, v) =>
        {
            prof.ShowControlsDeck = v;
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
            UpdateOverlayPreview(plat, prof);
        };
        controlsCol.Children.Add(deckCheck);

        controlsCol.Children.Add(CreateCombo(
            NeogeoLoc.T("StudioLeftControlLabel"),
            [NeogeoLoc.T("LeftModeDpad"), NeogeoLoc.T("LeftModeStick"), NeogeoLoc.T("LeftModeFloatingStick")],
            Math.Clamp(prof.LeftControlMode, 0, 2),
            idx =>
            {
                prof.LeftControlMode = Math.Clamp(idx, 0, 2);
                StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
                UpdateOverlayPreview(plat, prof);
            }));

        var lrCheck = new AuroraNeonCheckBox { Label = NeogeoLoc.T("StudioShowShouldersChk"), IsChecked = prof.ShowLR };
        lrCheck.IsCheckedChanged += (_, v) =>
        {
            prof.ShowLR = v;
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
            UpdateOverlayPreview(plat, prof);
        };
        controlsCol.Children.Add(lrCheck);

        var turboCheck = new AuroraNeonCheckBox { Label = NeogeoLoc.T("StudioShowTurboChk"), IsChecked = prof.ShowTurboButtons };
        turboCheck.IsCheckedChanged += (_, v) =>
        {
            prof.ShowTurboButtons = v;
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
            UpdateOverlayPreview(plat, prof);
        };
        controlsCol.Children.Add(turboCheck);

        var sepAbCheck = new AuroraNeonCheckBox { Label = NeogeoLoc.T("StudioSeparateABChk"), IsChecked = prof.SeparateABButtons };
        sepAbCheck.IsCheckedChanged += (_, v) =>
        {
            prof.SeparateABButtons = v;
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
            UpdateOverlayPreview(plat, prof);
        };
        controlsCol.Children.Add(sepAbCheck);

        controlsCol.Children.Add(CreateSlider(NeogeoLoc.T("StudioAbSpacingLabel"), 95, 200, prof.AbSpacingPercent, "%", v =>
        {
            prof.AbSpacingPercent = (int)Math.Round(v);
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
            UpdateOverlayPreview(plat, prof);
        }));

        _ovGrid.Children.Add(controlsCol);

        _overlayLivePreview = new Image { Width = 280, Height = 165, Stretch = Stretch.Uniform };
        _previewFrame = new Border
        {
            CornerRadius = new CornerRadius(12),
            Background = StormThemeBrushes.RowSurface,
            BorderBrush = StormThemeBrushes.StrongBorder,
            BorderThickness = new Thickness(1),
            Padding = new Thickness(10),
            VerticalAlignment = VerticalAlignment.Center,
            Child = new StackPanel
            {
                Spacing = 8,
                HorizontalAlignment = HorizontalAlignment.Center,
                Children =
                {
                    new TextBlock { Text = NeogeoLoc.T("StudioOverlayPreviewHdr"), FontSize = 10, FontWeight = FontWeight.Bold, Foreground = StormThemeBrushes.SecondaryText, HorizontalAlignment = HorizontalAlignment.Center },
                    _overlayLivePreview
                }
            }
        };
        _ovGrid.Children.Add(_previewFrame);
        Grid.SetColumn(_previewFrame, 1);
        ApplyOvGridLayout();

        overlayCard.Content = _ovGrid;
        _bodyStack.Children.Add(overlayCard);
        UpdateOverlayPreview(plat, prof);

        // 3. Per-System Screen Size, Position, Rotation & RetroArch Shader Preset
        var scr = prof.ScreenRect ?? new ScreenRectSettings();
        prof.ScreenRect = scr;

        var screenCard = new AuroraGlassCard { Padding = new Thickness(16), SpotlightEnabled = true };
        var screenStack = new StackPanel { Spacing = 8 };
        screenStack.Children.Add(new TextBlock
        {
            Text = NeogeoLoc.Format("StudioScreenShaderHdrFmt", plat),
            FontSize = 11.5,
            FontWeight = FontWeight.Bold,
            Foreground = StormThemeBrushes.Accent
        });

        var presetRow = new WrapPanel { Orientation = Orientation.Horizontal, Margin = new Thickness(0, 2, 0, 4) };
        (int Id, string Label)[] screenPresets =
        [
            (0, NeogeoLoc.T("StudioPresetInsideSkin")),
            (1, NeogeoLoc.T("StudioPresetMaxAspect")),
            (2, NeogeoLoc.T("StudioPresetFullscreen")),
            (3, NeogeoLoc.T("StudioPresetPixelPerfect"))
        ];
        foreach (var pr in screenPresets)
        {
            bool activePreset = !scr.UseCustom && scr.ScreenPreset == pr.Id;
            var pBtn = new AuroraVolumetricButton { IsHero = activePreset, Height = 30, Margin = new Thickness(0, 0, 8, 6), Padding = new Thickness(12, 0) };
            pBtn.Content = new TextBlock
            {
                Text = pr.Label,
                FontSize = 11,
                FontWeight = activePreset ? FontWeight.Bold : FontWeight.SemiBold,
                Foreground = activePreset ? Brushes.White : StormThemeBrushes.PrimaryText,
                VerticalAlignment = VerticalAlignment.Center
            };
            pBtn.Click += (_, _) =>
            {
                scr.UseCustom = false;
                scr.ScreenPreset = pr.Id;
                StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
                RefreshBody();
            };
            presetRow.Children.Add(pBtn);
        }
        screenStack.Children.Add(presetRow);

        var hideSkinFs = new AuroraNeonCheckBox { Label = NeogeoLoc.T("StudioAutoHideSkinFs"), IsChecked = scr.HideSkinInFullscreen };
        hideSkinFs.IsCheckedChanged += (_, v) =>
        {
            scr.HideSkinInFullscreen = v;
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
        };
        screenStack.Children.Add(hideSkinFs);

        var customCheck = new AuroraNeonCheckBox { Label = NeogeoLoc.T("StudioCustomRectChk"), IsChecked = scr.UseCustom };
        customCheck.IsCheckedChanged += (_, v) =>
        {
            scr.UseCustom = v;
            if (v) scr.ScreenPreset = 4;
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
        };
        screenStack.Children.Add(customCheck);

        screenStack.Children.Add(CreateSlider(NeogeoLoc.T("StudioScreenW"), 25, 100, Math.Round(scr.WidthFraction * 100), "%", v =>
        {
            scr.UseCustom = true;
            scr.WidthFraction = (float)(v / 100.0);
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
        }));
        screenStack.Children.Add(CreateSlider(NeogeoLoc.T("StudioScreenH"), 20, 100, Math.Round(scr.HeightFraction * 100), "%", v =>
        {
            scr.UseCustom = true;
            scr.HeightFraction = (float)(v / 100.0);
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
        }));
        screenStack.Children.Add(CreateSlider(NeogeoLoc.T("StudioScreenPosX"), 10, 90, Math.Round(scr.CenterX * 100), "%", v =>
        {
            scr.UseCustom = true;
            scr.CenterX = (float)(v / 100.0);
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
        }));
        screenStack.Children.Add(CreateSlider(NeogeoLoc.T("StudioScreenPosY"), 10, 90, Math.Round(scr.CenterY * 100), "%", v =>
        {
            scr.UseCustom = true;
            scr.CenterY = (float)(v / 100.0);
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
        }));

        int[] rotAngles = [0, 90, 180, 270];
        int rotIdx = Math.Max(0, Array.IndexOf(rotAngles, scr.RotationDeg));
        screenStack.Children.Add(CreateCombo(NeogeoLoc.T("StudioScreenRotLabel"), [NeogeoLoc.T("StudioDeg0"), NeogeoLoc.T("StudioDeg90"), NeogeoLoc.T("StudioDeg180"), NeogeoLoc.T("StudioDeg270")], rotIdx, idx =>
        {
            scr.RotationDeg = rotAngles[Math.Clamp(idx, 0, rotAngles.Length - 1)];
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
        }));

        // RetroArch shaders (.slangp / .glslp / .slang / .glsl + dot.glsl + custom packs)
        var shaderFiles = DiscoverRetroArchShaders();
        var shaderLabels = new List<string> { NeogeoLoc.T("StudioShaderOffBuiltin") };
        shaderLabels.AddRange(shaderFiles.Select(f =>
        {
            string fn = Path.GetFileName(f);
            return fn.Equals("dot.slangp", StringComparison.OrdinalIgnoreCase)
                ? "dot.glsl (Dot Matrix LCD)"
                : Path.GetFileNameWithoutExtension(f);
        }));
        int shaderIdx = 0;
        if (!string.IsNullOrWhiteSpace(prof.RetroArchShaderPath))
        {
            int found = shaderFiles.FindIndex(f => string.Equals(f, prof.RetroArchShaderPath, StringComparison.OrdinalIgnoreCase)
                || string.Equals(Path.GetFileName(f), Path.GetFileName(prof.RetroArchShaderPath), StringComparison.OrdinalIgnoreCase));
            if (found >= 0) shaderIdx = found + 1;
        }
        screenStack.Children.Add(CreateCombo(NeogeoLoc.T("StudioShaderLabel"), shaderLabels.ToArray(), shaderIdx, idx =>
        {
            prof.RetroArchShaderPath = idx == 0 ? string.Empty : shaderFiles[idx - 1];
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
        }));

        var importShaderBtn = new AuroraVolumetricButton { Height = 32, Padding = new Thickness(14, 0), HorizontalAlignment = HorizontalAlignment.Left };
        importShaderBtn.Content = new TextBlock { Text = NeogeoLoc.T("StudioImportShaderBtn"), FontSize = 11.5, FontWeight = FontWeight.SemiBold, Foreground = StormThemeBrushes.PrimaryText, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center };
        importShaderBtn.Click += async (_, _) =>
        {
            var top = TopLevel.GetTopLevel(this);
            if (top?.StorageProvider == null) return;
            var picked = await top.StorageProvider.OpenFilePickerAsync(new FilePickerOpenOptions
            {
                AllowMultiple = false,
                Title = NeogeoLoc.T("StudioImportShaderBtn"),
                FileTypeFilter = [new FilePickerFileType("RetroArch Shader") { Patterns = ["*.glsl", "*.glslp", "*.slang", "*.slangp", "*.zip"] }]
            });
            if (picked.Count > 0)
            {
                string? localPath = picked[0].TryGetLocalPath();
                string? imported = localPath != null ? RetroArchSkslShaderEngine.ImportCustomShader(localPath) : null;
                if (imported != null)
                {
                    prof.RetroArchShaderPath = imported;
                    StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
                    RefreshBody();
                }
            }
        };
        screenStack.Children.Add(importShaderBtn);

        var resetBtn = new AuroraVolumetricButton { Height = 32, Width = 240, HorizontalAlignment = HorizontalAlignment.Left };
        resetBtn.Content = new TextBlock { Text = NeogeoLoc.T("StudioResetGeoBtn"), FontSize = 11.5, FontWeight = FontWeight.SemiBold, Foreground = StormThemeBrushes.PrimaryText, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center };
        resetBtn.Click += (_, _) =>
        {
            prof.ScreenRect = new ScreenRectSettings();
            StormNeogeoUiState.Instance.NotifySkinOrOverlayChanged();
            RefreshBody();
        };
        screenStack.Children.Add(resetBtn);

        screenCard.Content = screenStack;
        _bodyStack.Children.Add(screenCard);
    }

    private static List<string> DiscoverRetroArchShaders() => RetroArchSkslShaderEngine.DiscoverAllShaders();

    private void UpdateOverlayPreview(StormPlatform plat, SystemOverlayProfile prof)
    {
        if (_overlayLivePreview != null)
        {
            _overlayLivePreview.Source = NeogeoOverlayRenderer.RenderPreviewBitmap(280, 165, plat, prof);
        }
    }

    private static Border CreateSkinTile(StormPlatform plat, ConsoleSkinPalette pal, bool isSelected, Action onSelect)
    {
        var accent = StormThemeBrushes.AccentPrimaryColor;
        var tile = new Border
        {
            Width = 176,
            Margin = new Thickness(0, 0, 10, 10),
            Padding = new Thickness(8),
            CornerRadius = new CornerRadius(12),
            Background = isSelected ? StormThemeBrushes.HoverSurface : StormThemeBrushes.RowSurface,
            BorderBrush = isSelected ? new SolidColorBrush(accent) : StormThemeBrushes.SubtleBorder,
            BorderThickness = new Thickness(isSelected ? 2 : 1),
            Cursor = new Cursor(StandardCursorType.Hand)
        };

        var stack = new StackPanel { Spacing = 6 };
        var imgBorder = new Border
        {
            Width = 158,
            Height = 108,
            CornerRadius = new CornerRadius(8),
            ClipToBounds = true,
            Child = new Image
            {
                Width = 158,
                Height = 108,
                Stretch = Stretch.UniformToFill,
                Source = NeogeoConsoleSkinRenderer.RenderPreviewBitmap(158, 108, plat, pal)
            }
        };
        stack.Children.Add(imgBorder);
        stack.Children.Add(new TextBlock
        {
            Text = pal.DisplayName == "None" ? NeogeoLoc.T("SkinNoneLabel") : pal.DisplayName,
            FontSize = 11.5,
            FontWeight = isSelected ? FontWeight.Bold : FontWeight.SemiBold,
            Foreground = StormThemeBrushes.PrimaryText,
            HorizontalAlignment = HorizontalAlignment.Center,
            TextTrimming = TextTrimming.CharacterEllipsis
        });

        tile.Child = stack;
        tile.PointerPressed += (_, _) =>
        {
            AuroraTactileFeedbackService.Instance.PlayClick();
            onSelect();
        };
        return tile;
    }

    private static Border CreateBezelTile(StormPlatform plat, SystemBezelTheme bTheme, string customPath, bool isSelected, Action onSelect)
    {
        var accent = StormThemeBrushes.AccentPrimaryColor;
        var tile = new Border
        {
            Width = 176,
            Margin = new Thickness(0, 0, 10, 10),
            Padding = new Thickness(8),
            CornerRadius = new CornerRadius(12),
            Background = isSelected ? StormThemeBrushes.HoverSurface : StormThemeBrushes.RowSurface,
            BorderBrush = isSelected ? new SolidColorBrush(accent) : StormThemeBrushes.SubtleBorder,
            BorderThickness = new Thickness(isSelected ? 2 : 1),
            Cursor = new Cursor(StandardCursorType.Hand)
        };
        var stack = new StackPanel { Spacing = 6 };
        stack.Children.Add(new Border
        {
            Width = 158,
            Height = 96,
            CornerRadius = new CornerRadius(8),
            ClipToBounds = true,
            Child = new Image
            {
                Width = 158,
                Height = 96,
                Stretch = Stretch.UniformToFill,
                Source = NeogeoBezelRenderer.RenderPreviewBitmap(158, 96, plat, bTheme, customPath)
            }
        });
        string bLabel = bTheme switch
        {
            SystemBezelTheme.None => NeogeoLoc.T("BezelStyleNone"),
            SystemBezelTheme.HardwareArt => NeogeoLoc.T("BezelStyleHardwareArt"),
            SystemBezelTheme.ClassicCartridge => NeogeoLoc.T("BezelStyleCartridge"),
            SystemBezelTheme.SuperBorder => NeogeoLoc.T("BezelStyleSuperBorder"),
            SystemBezelTheme.CyberArcade => NeogeoLoc.T("BezelStyleCyberArcade"),
            SystemBezelTheme.MuseumDark => NeogeoLoc.T("BezelStyleMuseumDark"),
            SystemBezelTheme.RetroMagazine => NeogeoLoc.T("BezelStyleRetroMagazine"),
            _ => NeogeoLoc.T("BezelStyleCustom"),
        };
        stack.Children.Add(new TextBlock
        {
            Text = bLabel,
            FontSize = 11.5,
            FontWeight = isSelected ? FontWeight.Bold : FontWeight.SemiBold,
            Foreground = StormThemeBrushes.PrimaryText,
            HorizontalAlignment = HorizontalAlignment.Center,
            TextAlignment = TextAlignment.Center,
            TextWrapping = TextWrapping.Wrap,
            MaxLines = 2
        });
        tile.Child = stack;
        tile.PointerPressed += (_, _) =>
        {
            AuroraTactileFeedbackService.Instance.PlayClick();
            onSelect();
        };
        return tile;
    }

    private static Grid CreateCombo(string label, string[] options, int selectedIdx, Action<int> onChanged)
    {
        var g = new Grid { ColumnDefinitions = new ColumnDefinitions("*,220"), Margin = new Thickness(0, 2) };
        g.Children.Add(new TextBlock { Text = label, FontSize = 11.5, Foreground = StormThemeBrushes.BodyText, VerticalAlignment = VerticalAlignment.Center });
        var combo = new ComboBox { ItemsSource = options, SelectedIndex = Math.Clamp(selectedIdx, 0, Math.Max(0, options.Length - 1)), HorizontalAlignment = HorizontalAlignment.Stretch };
        combo.SelectionChanged += (_, _) =>
        {
            if (combo.SelectedIndex >= 0) onChanged(combo.SelectedIndex);
        };
        g.Children.Add(combo);
        Grid.SetColumn(combo, 1);
        return g;
    }

    private static Grid CreateSlider(string label, double min, double max, double val, string unit, Action<double> onChanged)
    {
        var g = new Grid { RowDefinitions = new RowDefinitions("Auto,Auto"), Margin = new Thickness(0, 2) };
        var lbl = new TextBlock { Text = $"{label} {val:0.00} {unit}".Trim(), FontSize = 11, Foreground = StormThemeBrushes.BodyText };
        g.Children.Add(lbl);
        var sld = new AuroraVolumetricSlider { Minimum = min, Maximum = max, Value = Math.Clamp(val, min, max), Height = 22 };
        sld.ValueChanged += (_, v) =>
        {
            lbl.Text = $"{label} {v:0.00} {unit}".Trim();
            onChanged(v);
        };
        g.Children.Add(sld);
        Grid.SetRow(sld, 1);
        return g;
    }
}
