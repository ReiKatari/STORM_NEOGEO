package com.stormneogeo.emulator.data

import android.content.Context
import androidx.documentfile.provider.DocumentFile
import java.io.File

internal object OpticalManifestHelper {
    private val MANIFEST_EXTS = setOf("cue", "gdi", "ccd", "mds", "m3u")
    private val CUE_FILE_REGEX = Regex("""^\s*FILE\s+(?:"([^"]+)"|'([^']+)'|(\S+))""", RegexOption.IGNORE_CASE)

    fun parseReferencedFiles(manifestName: String, content: String): Set<String> {
        val ext = manifestName.substringAfterLast('.', "").lowercase()
        val refs = LinkedHashSet<String>()
        when (ext) {
            "cue" -> {
                for (line in content.lineSequence()) {
                    val m = CUE_FILE_REGEX.find(line) ?: continue
                    val raw = m.groups[1]?.value ?: m.groups[2]?.value ?: m.groups[3]?.value ?: continue
                    addRef(refs, raw)
                }
            }
            "gdi" -> {
                for (line in content.lineSequence()) {
                    val trimmed = line.trim()
                    if (trimmed.isEmpty() || trimmed.all { it.isDigit() }) continue
                    val quoted = Regex(""""([^"]+)"""").find(trimmed)?.groupValues?.getOrNull(1)
                    if (quoted != null) {
                        addRef(refs, quoted)
                    } else {
                        val parts = trimmed.split(Regex("""\s+"""))
                        if (parts.size >= 5) addRef(refs, parts[4])
                    }
                }
            }
            "m3u" -> {
                for (line in content.lineSequence()) {
                    val trimmed = line.trim()
                    if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
                    addRef(refs, trimmed)
                }
            }
            "ccd", "mds" -> {
                // Companion image/data files share the same stem
                val stem = manifestName.substringBeforeLast('.').lowercase()
                if (ext == "ccd") {
                    refs.add("$stem.img")
                    refs.add("$stem.sub")
                } else {
                    refs.add("$stem.mdf")
                }
            }
        }
        return refs
    }

    private fun addRef(refs: MutableSet<String>, raw: String) {
        val normalized = raw.replace('\\', '/').substringAfterLast('/').trim().lowercase()
        if (normalized.isNotEmpty()) refs.add(normalized)
    }

    fun collectExcludedLocalFileNames(children: Array<File>): Set<String> {
        val excluded = HashSet<String>()
        for (f in children) {
            if (!f.isFile) continue
            val ext = f.extension.lowercase()
            if (ext !in MANIFEST_EXTS) continue
            if (ext == "ccd" || ext == "mds") {
                excluded.addAll(parseReferencedFiles(f.name, ""))
            } else if (f.length() in 1L..512_000L) {
                val text = runCatching { f.readText(Charsets.UTF_8) }.getOrNull() ?: continue
                excluded.addAll(parseReferencedFiles(f.name, text))
            }
        }
        // If a .cue/.gdi/.m3u exists alongside a matching single .bin/.img/.iso with the same stem, keep the manifest only
        val manifestStems = children.asSequence()
            .filter { it.isFile && it.extension.lowercase() in setOf("cue", "gdi", "ccd", "mds") }
            .map { it.nameWithoutExtension.lowercase() }
            .toSet()
        for (f in children) {
            if (!f.isFile) continue
            val e = f.extension.lowercase()
            if (e in setOf("bin", "img", "raw", "wav", "mdf") && f.nameWithoutExtension.lowercase() in manifestStems) {
                excluded.add(f.name.lowercase())
            }
        }
        return excluded
    }

    fun collectExcludedDocFileNames(context: Context, children: Array<DocumentFile>): Set<String> {
        val excluded = HashSet<String>()
        for (f in children) {
            if (!f.isFile) continue
            val name = f.name ?: continue
            val ext = name.substringAfterLast('.', "").lowercase()
            if (ext !in MANIFEST_EXTS) continue
            if (ext == "ccd" || ext == "mds") {
                excluded.addAll(parseReferencedFiles(name, ""))
            } else if (f.length() in 0L..512_000L) {
                val text = runCatching {
                    context.contentResolver.openInputStream(f.uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                }.getOrNull() ?: continue
                excluded.addAll(parseReferencedFiles(name, text))
            }
        }
        val manifestStems = children.asSequence()
            .filter { it.isFile }
            .mapNotNull { it.name }
            .filter { it.substringAfterLast('.', "").lowercase() in setOf("cue", "gdi", "ccd", "mds") }
            .map { it.substringBeforeLast('.').lowercase() }
            .toSet()
        for (f in children) {
            if (!f.isFile) continue
            val name = f.name ?: continue
            val e = name.substringAfterLast('.', "").lowercase()
            if (e in setOf("bin", "img", "raw", "wav", "mdf") && name.substringBeforeLast('.').lowercase() in manifestStems) {
                excluded.add(name.lowercase())
            }
        }
        return excluded
    }

    fun filterReferencedTracksFromEntries(
        manifestPairs: List<Pair<String, String>>,
        entries: List<String>,
    ): Set<String> {
        // For flat/dedup fallback: returns lowercase basenames referenced by any manifest
        val out = HashSet<String>()
        for ((mName, body) in manifestPairs) {
            out.addAll(parseReferencedFiles(mName, body))
        }
        return out
    }

    fun isCompanionTrackForDirectory(file: File): Boolean {
        val ext = file.extension.lowercase()
        if (ext !in setOf("bin", "img", "raw", "wav", "mdf", "iso", "chd")) return false
        val parent = file.parentFile ?: return false
        val siblings = parent.listFiles() ?: return false
        return file.name.lowercase() in collectExcludedLocalFileNames(siblings)
    }
}
