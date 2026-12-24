// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using System.Text.RegularExpressions;

namespace StormNeogeo.Core.Library;

internal static class OpticalManifestHelper
{
    private static readonly HashSet<string> ManifestExtensions = new(StringComparer.OrdinalIgnoreCase)
        { ".cue", ".gdi", ".ccd", ".mds", ".m3u" };
    private static readonly HashSet<string> TrackExtensions = new(StringComparer.OrdinalIgnoreCase)
        { ".bin", ".img", ".raw", ".wav", ".mdf" };
    private static readonly Regex CueFileRegex = new(
        @"^\s*FILE\s+(?:""([^""]+)""|'([^']+)'|(\S+))",
        RegexOptions.IgnoreCase | RegexOptions.Compiled);
    private static readonly Regex QuotedRegex = new(@"""([^""]+)""", RegexOptions.Compiled);

    public static HashSet<string> ParseReferencedFiles(string manifestName, string content)
    {
        string ext = Path.GetExtension(manifestName).ToLowerInvariant();
        var refs = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        switch (ext)
        {
            case ".cue":
                foreach (string rawLine in content.Split('\n'))
                {
                    var m = CueFileRegex.Match(rawLine);
                    if (!m.Success) continue;
                    string target = m.Groups[1].Success ? m.Groups[1].Value
                        : (m.Groups[2].Success ? m.Groups[2].Value : m.Groups[3].Value);
                    AddRef(refs, target);
                }
                break;
            case ".gdi":
                foreach (string rawLine in content.Split('\n'))
                {
                    string line = rawLine.Trim();
                    if (line.Length == 0 || line.All(char.IsDigit)) continue;
                    var qm = QuotedRegex.Match(line);
                    if (qm.Success)
                    {
                        AddRef(refs, qm.Groups[1].Value);
                    }
                    else
                    {
                        string[] parts = line.Split((char[]?)null, StringSplitOptions.RemoveEmptyEntries);
                        if (parts.Length >= 5) AddRef(refs, parts[4]);
                    }
                }
                break;
            case ".m3u":
                foreach (string rawLine in content.Split('\n'))
                {
                    string line = rawLine.Trim();
                    if (line.Length == 0 || line.StartsWith('#')) continue;
                    AddRef(refs, line);
                }
                break;
            case ".ccd":
            {
                string stem = Path.GetFileNameWithoutExtension(manifestName);
                refs.Add(stem + ".img");
                refs.Add(stem + ".sub");
                break;
            }
            case ".mds":
            {
                string stem = Path.GetFileNameWithoutExtension(manifestName);
                refs.Add(stem + ".mdf");
                break;
            }
        }
        return refs;
    }

    private static void AddRef(HashSet<string> refs, string raw)
    {
        string norm = raw.Replace('\\', '/');
        int slash = norm.LastIndexOf('/');
        if (slash >= 0) norm = norm[(slash + 1)..];
        norm = norm.Trim();
        if (norm.Length > 0) refs.Add(norm);
    }

    public static List<string> FilterDiscoveredFiles(IEnumerable<string> files)
    {
        var list = files.ToList();
        var excludedFullPaths = new HashSet<string>(StringComparer.OrdinalIgnoreCase);

        // Group by directory to resolve relative manifest references cleanly
        foreach (var group in list.GroupBy(f => Path.GetDirectoryName(f) ?? string.Empty, StringComparer.OrdinalIgnoreCase))
        {
            string dir = group.Key;
            var dirExcludedNames = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
            var manifestStems = new HashSet<string>(StringComparer.OrdinalIgnoreCase);

            // Also inspect manifests on disk even if list already filtered some extensions
            IEnumerable<string> candidates = group;
            try
            {
                if (Directory.Exists(dir))
                {
                    candidates = group.Concat(Directory.EnumerateFiles(dir, "*.*", SearchOption.TopDirectoryOnly)
                        .Where(p => ManifestExtensions.Contains(Path.GetExtension(p))))
                        .Distinct(StringComparer.OrdinalIgnoreCase);
                }
            }
            catch { }

            foreach (string file in candidates)
            {
                string ext = Path.GetExtension(file).ToLowerInvariant();
                if (!ManifestExtensions.Contains(ext)) continue;
                if (ext is ".cue" or ".gdi" or ".ccd" or ".mds")
                {
                    manifestStems.Add(Path.GetFileNameWithoutExtension(file));
                }
                try
                {
                    if (ext is ".ccd" or ".mds")
                    {
                        foreach (var r in ParseReferencedFiles(Path.GetFileName(file), string.Empty))
                            dirExcludedNames.Add(r);
                    }
                    else
                    {
                        var fi = new FileInfo(file);
                        if (fi.Exists && fi.Length is > 0 and <= 512_000)
                        {
                            string text = File.ReadAllText(file);
                            foreach (var r in ParseReferencedFiles(Path.GetFileName(file), text))
                            {
                                dirExcludedNames.Add(r);
                                // Also handle m3u relative subdir paths
                                if (ext == ".m3u")
                                {
                                    string rawTrim = r;
                                    string candSub = Path.Combine(dir, rawTrim);
                                    if (File.Exists(candSub)) excludedFullPaths.Add(Path.GetFullPath(candSub));
                                }
                            }
                        }
                        // Handle multi-disc m3u referencing subdir lines directly
                        if (ext == ".m3u" && fi.Exists && fi.Length is > 0 and <= 512_000)
                        {
                            foreach (string rawLine in File.ReadAllLines(file))
                            {
                                string line = rawLine.Trim();
                                if (line.Length == 0 || line.StartsWith('#')) continue;
                                try
                                {
                                    string fullRef = Path.GetFullPath(Path.Combine(dir, line));
                                    excludedFullPaths.Add(fullRef);
                                }
                                catch { }
                            }
                        }
                    }
                }
                catch { }
            }

            foreach (string file in group)
            {
                string fn = Path.GetFileName(file);
                string ext = Path.GetExtension(file);
                string stem = Path.GetFileNameWithoutExtension(file);
                if (dirExcludedNames.Contains(fn) ||
                    (TrackExtensions.Contains(ext) && manifestStems.Contains(stem)))
                {
                    try { excludedFullPaths.Add(Path.GetFullPath(file)); }
                    catch { excludedFullPaths.Add(file); }
                }
            }
        }

        var result = new List<string>(list.Count);
        var seen = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        foreach (string file in list)
        {
            string full;
            try { full = Path.GetFullPath(file); }
            catch { full = file; }
            if (excludedFullPaths.Contains(full)) continue;
            if (seen.Add(full)) result.Add(file);
        }
        return result;
    }
}
