// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using System.Collections.Concurrent;
using System.Runtime.InteropServices;
using Avalonia;
using Avalonia.Controls;
using Avalonia.Controls.Templates;
using Avalonia.Layout;
using Avalonia.Media;
using Avalonia.Media.Imaging;
using Avalonia.Platform;
using SkiaSharp;

namespace StormNeogeo.UI.Common;

public static class BitmapHelper
{
    public static WriteableBitmap? CreateBgraBitmap(byte[]? bgraPixels, int width, int height)
    {
        if (bgraPixels == null || bgraPixels.Length == 0 || width <= 0 || height <= 0) return null;
        try
        {
            var wb = new WriteableBitmap(
                new PixelSize(width, height),
                new Vector(96, 96),
                PixelFormat.Bgra8888,
                AlphaFormat.Premul);
            UpdateBgraBitmap(wb, bgraPixels, width, height);
            return wb;
        }
        catch
        {
            return null;
        }
    }

    public static void UpdateBgraBitmap(WriteableBitmap wb, byte[] bgraPixels, int width, int height)
    {
        if (bgraPixels.Length == 0 || width <= 0 || height <= 0) return;
        using var locked = wb.Lock();
        int copyBytes = Math.Min(bgraPixels.Length, locked.RowBytes * height);
        Marshal.Copy(bgraPixels, 0, locked.Address, copyBytes);
    }

    public static Bitmap? LoadBitmapCached(string? path)
    {
        if (string.IsNullOrWhiteSpace(path) || !File.Exists(path)) return null;
        try
        {
            using var fs = File.OpenRead(path);
            return new Bitmap(fs);
        }
        catch
        {
            return null;
        }
    }

    public static void SaveBgraPng(byte[] bgraPixels, int width, int height, string filePath)
    {
        if (bgraPixels == null || bgraPixels.Length < width * height * 4 || width <= 0 || height <= 0) return;
        Directory.CreateDirectory(Path.GetDirectoryName(filePath)!);
        var info = new SKImageInfo(width, height, SKColorType.Bgra8888, SKAlphaType.Premul);
        var handle = GCHandle.Alloc(bgraPixels, GCHandleType.Pinned);
        try
        {
            using var pixmap = new SKPixmap(info, handle.AddrOfPinnedObject(), width * 4);
            using var img = SKImage.FromPixels(pixmap);
            using var data = img.Encode(SKEncodedImageFormat.Png, 95);
            using var fs = File.Create(filePath);
            data.SaveTo(fs);
        }
        finally
        {
            handle.Free();
        }
    }

    private static readonly ConcurrentDictionary<string, Bitmap?> s_dropdownIconCache = new(StringComparer.OrdinalIgnoreCase);

    public static Bitmap? LoadDropdownIcon(string iconName)
    {
        if (string.IsNullOrWhiteSpace(iconName)) return null;
        return s_dropdownIconCache.GetOrAdd(iconName, name =>
        {
            try
            {
                var uri = new Uri($"avares://StormNeogeo.UI/Assets/Icons/Dropdowns/{name}.png");
                if (AssetLoader.Exists(uri))
                {
                    using var s = AssetLoader.Open(uri);
                    return new Bitmap(s);
                }
            }
            catch
            {
            }
            try
            {
                string diskPath = Path.Combine(AppContext.BaseDirectory, "assets", "icons", "dropdowns", name + ".png");
                if (File.Exists(diskPath))
                {
                    using var fs = File.OpenRead(diskPath);
                    return new Bitmap(fs);
                }
            }
            catch
            {
            }
            return null;
        });
    }

    public static string GetRegionIconName(string? regionCode) => (regionCode ?? string.Empty).Trim().ToUpperInvariant() switch
    {
        "" or "ALL" => "ic_reg_all",
        "US" or "USA" or "U" => "ic_reg_usa",
        "EU" or "EUR" or "EUROPE" or "E" => "ic_reg_eur",
        "JP" or "JPN" or "JAPAN" or "J" => "ic_reg_jpn",
        "BR" or "BRA" or "BRAZIL" => "ic_reg_bra",
        "KR" or "KOR" or "KOREA" => "ic_reg_kor",
        "WW" or "WORLD" or "WLD" or "W" => "ic_reg_ww",
        _ => "ic_reg_ww",
    };

    public static string GetSourceIconName(string? sourceKey) => (sourceKey ?? string.Empty).Trim().ToLowerInvariant() switch
    {
        "" or "all" => "ic_src_all",
        "storm_team" or "storm team" => "ic_src_storm_team",
        "translations" => "ic_cat_translations",
        "installed" => "ic_src_installed",
        _ => "ic_src_other_team",
    };

    public static string GetPlatformIconName(StormNeogeo.Core.Native.StormPlatform plat) => plat switch
    {
        StormNeogeo.Core.Native.StormPlatform.NeoGeoMvs => "ic_plat_neogeo_mvs",
        StormNeogeo.Core.Native.StormPlatform.NeoGeoAes => "ic_plat_neogeo_aes",
        StormNeogeo.Core.Native.StormPlatform.NeoGeoX => "ic_plat_neogeo_x",
        StormNeogeo.Core.Native.StormPlatform.NeoGeoCd => "ic_plat_neogeo_cd",
        StormNeogeo.Core.Native.StormPlatform.Ngp => "ic_plat_ngp",
        StormNeogeo.Core.Native.StormPlatform.Ngpc => "ic_plat_ngpc",
        _ => "ic_plat_all",
    };

    public sealed record IconDropdownItem(int Key, string Label, string IconName);

    public static ComboBox CreateIconDropdown(
        IReadOnlyList<IconDropdownItem> items,
        int selectedKey,
        Action<int> onSelected,
        double minWidth = 210)
    {
        int selIdx = 0;
        for (int i = 0; i < items.Count; i++)
        {
            if (items[i].Key == selectedKey)
            {
                selIdx = i;
                break;
            }
        }
        var combo = new ComboBox
        {
            ItemsSource = items,
            SelectedIndex = selIdx,
            MinWidth = minWidth,
            Height = 34,
            VerticalAlignment = VerticalAlignment.Center,
            ItemTemplate = new FuncDataTemplate<IconDropdownItem>((item, _) =>
            {
                var sp = new StackPanel
                {
                    Orientation = Orientation.Horizontal,
                    Spacing = 8,
                    VerticalAlignment = VerticalAlignment.Center,
                };
                if (item != null)
                {
                    var bmp = LoadDropdownIcon(item.IconName);
                    if (bmp != null)
                    {
                        sp.Children.Add(new Image
                        {
                            Source = bmp,
                            Width = 18,
                            Height = 18,
                            Stretch = Stretch.Uniform,
                            VerticalAlignment = VerticalAlignment.Center,
                        });
                    }
                    sp.Children.Add(new TextBlock
                    {
                        Text = item.Label,
                        FontSize = 12,
                        FontWeight = FontWeight.SemiBold,
                        Foreground = StormThemeBrushes.PrimaryText,
                        VerticalAlignment = VerticalAlignment.Center,
                    });
                }
                return sp;
            })
        };
        combo.SelectionChanged += (_, _) =>
        {
            if (combo.SelectedItem is IconDropdownItem chosen)
            {
                onSelected(chosen.Key);
            }
        };
        return combo;
    }
}
