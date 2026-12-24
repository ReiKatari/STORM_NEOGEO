package com.stormneogeo.emulator.data

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.documentfile.provider.DocumentFile
import com.stormneogeo.emulator.R
import com.stormneogeo.emulator.StormNeogeoApplication
import com.stormneogeo.emulator.model.RomEntry
import com.stormneogeo.emulator.sgw.SgwApiClient
import com.stormneogeo.emulator.sgw.SgwGameEntry
import com.stormneogeo.emulator.sgw.SgwPlatform
import com.stormneogeo.emulator.sgw.SgwSourceKind
import com.stormneogeo.emulator.sgw.SgwVersionMatcher
import com.stormneogeo.emulator.utils.RemovableStorageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import ru.stormgames.neogeo.NativeCore
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

object RomRepository {
    private val ROM_EXTENSIONS = setOf("neo", "cue", "bin", "chd", "iso", "ccd", "img", "mds", "mdf", "m3u", "ngp", "ngc", "ngpc", "npc")
    private val GENERIC_ROM_BASENAMES = setOf("disc", "disk", "game", "rom", "cdrom", "track01", "track 01", "image", "data")
    private val ARCHIVE_EXTENSIONS = setOf("zip", "7z")
    private val AUTO_DISCOVERY_SUBDIRS = listOf(
        "ARCADES/SNK Neo Geo MVS",
        "CONSOLES/SNK Neo Geo MVS",
        "CONSOLES/SNK Neo Geo AES",
        "CONSOLES/SNK Neo Geo CD",
        "CONSOLES/SNK Neo Geo X",
        "HANDHELDS/SNK Neo Geo Pocket",
        "HANDHELDS/SNK Neo Geo Pocket Color",
    )
    private const val SGW_STREAM_CACHE_MAX_BYTES = 128L * 1024L * 1024L
    private val VALID_PLATFORMS = setOf(1, 2, 3, 4, 5, 6, 7)

    fun getDefaultFallbackRomsDir(context: Context): File =
        StormUserStorage.resolveSubdir(context, "roms").apply { mkdirs() }

    fun hasLocalFallbackRoms(context: Context): Boolean {
        val dirs = listOf(getDefaultFallbackRomsDir(context), File(context.getExternalFilesDir(null) ?: context.filesDir, "roms"))
        return dirs.any { dir -> dir.isDirectory && dir.listFiles()?.any { f -> f.isFile && f.extension.lowercase() in (ROM_EXTENSIONS + ARCHIVE_EXTENSIONS) } == true }
    }

    fun getAutoDiscoveredDirs(context: Context? = null): List<File> {
        val gamesRoots = buildList {
            add(File("/storage/emulated/0/GAMES"))
            runCatching { Environment.getExternalStorageDirectory() }.getOrNull()?.let { ext ->
                add(File(ext, "GAMES"))
            }
            if (context != null) {
                for (remRoot in RemovableStorageHelper.getReadableVolumeRoots(context)) {
                    add(File(remRoot, "GAMES"))
                }
            }
        }.distinctBy { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }

        val out = mutableListOf<File>()
        val seenPaths = HashSet<String>()
        for (root in gamesRoots) {
            if (!root.isDirectory || !root.canRead()) continue
            for (rel in AUTO_DISCOVERY_SUBDIRS) {
                val dir = File(root, rel)
                if (dir.isDirectory && dir.canRead()) {
                    val key = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
                    if (seenPaths.add(key)) {
                        out.add(dir)
                    }
                }
            }
        }
        return out
    }

    fun hasAnyScanSource(context: Context): Boolean =
        NeogeoPrefs.getRomFolders().isNotEmpty() ||
            hasLocalFallbackRoms(context) ||
            getAutoDiscoveredDirs(context).isNotEmpty()

    suspend fun scanFolders(context: Context, forceRescan: Boolean = false): List<RomEntry> = withContext(Dispatchers.IO) {
        val existingByUri = NeogeoPrefs.getCachedRoms().associateBy { it.uriString }
        val result = mutableListOf<RomEntry>()
        val folders = NeogeoPrefs.getRomFolders()
        val scannedLocalDirKeys = HashSet<String>()

        for (folderStr in folders) {
            val treeUri = runCatching { Uri.parse(folderStr) }.getOrNull() ?: continue
            if (treeUri.scheme == "file") {
                val dir = treeUri.path?.let { File(it) } ?: continue
                if (dir.isDirectory && dir.canRead()) {
                    val canonical = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
                    if (scannedLocalDirKeys.add(canonical)) {
                        scanLocalDir(context, dir, existingByUri, result, depth = 0, forceRescan = forceRescan)
                    }
                }
                continue
            }
            val rootDoc = DocumentFile.fromTreeUri(context, treeUri) ?: continue
            if (!rootDoc.exists() || !rootDoc.isDirectory) continue
            scanDocumentDir(
                context = context,
                dir = rootDoc,
                existingByUri = existingByUri,
                out = result,
                depth = 0,
                forceRescan = forceRescan,
            )
        }

        for (fallbackDir in listOf(getDefaultFallbackRomsDir(context), File(context.getExternalFilesDir(null) ?: context.filesDir, "roms"))) {
            if (fallbackDir.isDirectory && fallbackDir.canRead()) {
                val canonical = runCatching { fallbackDir.canonicalPath }.getOrDefault(fallbackDir.absolutePath)
                if (scannedLocalDirKeys.add(canonical)) {
                    scanLocalDir(context, fallbackDir, existingByUri, result, depth = 0, forceRescan = forceRescan)
                }
            }
        }

        for (autoDir in getAutoDiscoveredDirs(context)) {
            val canonical = runCatching { autoDir.canonicalPath }.getOrDefault(autoDir.absolutePath)
            if (scannedLocalDirKeys.add(canonical)) {
                scanLocalDir(context, autoDir, existingByUri, result, depth = 0, forceRescan = forceRescan)
            }
        }

        val seenUris = HashSet<String>(result.size)
        val seenPhysicalKeys = HashSet<String>(result.size)
        val deduped = ArrayList<RomEntry>(result.size)
        for (entry in result) {
            if (!seenUris.add(entry.uriString)) continue
            val physicalKey = resolvePhysicalPathKey(context, entry.uriString)
            if (physicalKey != null && !seenPhysicalKeys.add(physicalKey)) continue
            deduped.add(entry)
        }
        NeogeoPrefs.saveCachedRoms(deduped)
        deduped
    }

    private fun resolvePhysicalPathKey(context: Context, uriString: String): String? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        if (uri.scheme == "file") {
            val p = uri.path ?: return null
            return runCatching { File(p).canonicalPath }.getOrDefault(p)
        }
        if (uri.scheme == "content" && uri.authority == "com.android.externalstorage.documents") {
            val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return null
            if (docId.contains(':')) {
                val volId = docId.substringBefore(':')
                val rel = docId.substringAfter(':').trimStart('/')
                val basePath = RemovableStorageHelper.getRemovableStoragePath(context, volId) ?: return null
                val f = File(basePath, rel)
                return runCatching { f.canonicalPath }.getOrDefault(f.absolutePath)
            }
        }
        return null
    }

    private fun scanLocalDir(
        context: Context,
        dir: File,
        existingByUri: Map<String, RomEntry>,
        out: MutableList<RomEntry>,
        depth: Int,
        forceRescan: Boolean,
    ) {
        if (depth > 8) return
        val children = dir.listFiles() ?: return
        val excludedTracks = OpticalManifestHelper.collectExcludedLocalFileNames(children)
        for (child in children) {
            if (child.isDirectory) {
                scanLocalDir(context, child, existingByUri, out, depth + 1, forceRescan)
                continue
            }
            val name = child.name
            val ext = name.substringAfterLast('.', "").lowercase()
            if (ext !in ROM_EXTENSIONS && ext !in ARCHIVE_EXTENSIONS) continue
            if (name.lowercase() in excludedTracks) continue
            val uri = Uri.fromFile(child)
            val uriStr = uri.toString()
            val isArchive = ext in ARCHIVE_EXTENSIONS
            val childSize = child.length()
            val prev = existingByUri[uriStr]
            if (!forceRescan && prev != null && prev.platform in VALID_PLATFORMS && prev.md5.isNotBlank() && (isArchive || childSize <= 0L || prev.romSize == childSize)) {
                out.add(prev)
                continue
            }
            val inspected = inspectUri(context, uri, name)?.let { fresh ->
                if (prev != null) {
                    fresh.copy(
                        isFavorite = prev.isFavorite,
                        coreOverride = prev.coreOverride,
                        softPatchUri = prev.softPatchUri,
                        customName = prev.customName,
                        lastPlayedEpochMs = prev.lastPlayedEpochMs,
                        totalPlaySeconds = prev.totalPlaySeconds,
                    )
                } else {
                    fresh
                }
            }
            if (inspected != null) {
                out.add(inspected)
            }
        }
    }

    private fun scanDocumentDir(
        context: Context,
        dir: DocumentFile,
        existingByUri: Map<String, RomEntry>,
        out: MutableList<RomEntry>,
        depth: Int,
        forceRescan: Boolean,
    ) {
        if (depth > 8) return
        val children = dir.listFiles()
        val excludedTracks = OpticalManifestHelper.collectExcludedDocFileNames(context, children)
        for (child in children) {
            val childName = child.name ?: continue
            if (child.isDirectory) {
                scanDocumentDir(context, child, existingByUri, out, depth + 1, forceRescan)
                continue
            }
            val ext = childName.substringAfterLast('.', "").lowercase()
            if (ext !in ROM_EXTENSIONS && ext !in ARCHIVE_EXTENSIONS) continue
            if (childName.lowercase() in excludedTracks) continue

            val uriStr = child.uri.toString()
            val isArchive = ext in ARCHIVE_EXTENSIONS
            val childSize = child.length()
            val prev = existingByUri[uriStr]
            if (!forceRescan && prev != null && prev.platform in VALID_PLATFORMS && prev.md5.isNotBlank() && (isArchive || childSize <= 0L || prev.romSize == childSize)) {
                out.add(prev)
                continue
            }

            val inspected = inspectUri(context, child.uri, childName)?.let { fresh ->
                if (prev != null) {
                    fresh.copy(
                        isFavorite = prev.isFavorite,
                        coreOverride = prev.coreOverride,
                        softPatchUri = prev.softPatchUri,
                        customName = prev.customName,
                        lastPlayedEpochMs = prev.lastPlayedEpochMs,
                        totalPlaySeconds = prev.totalPlaySeconds,
                    )
                } else {
                    fresh
                }
            }
            if (inspected != null) {
                out.add(inspected)
            }
        }
    }

    fun resolveDisplayTitleFromParent(rawTitle: String, uri: Uri, fileName: String): String {
        val base = fileName.substringBeforeLast('.').trim()
        val isGeneric = base.lowercase() in GENERIC_ROM_BASENAMES ||
            Regex("""^(?:disc|disk|track)\s*\d+$""", RegexOption.IGNORE_CASE).matches(base)
        if (!isGeneric && rawTitle.isNotBlank()) return rawTitle
        val parent = when (uri.scheme) {
            "file" -> uri.path?.let { File(it).parentFile?.name }
            "content" -> runCatching {
                DocumentsContract.getDocumentId(uri).substringAfter(':', "").substringBeforeLast('/', "").substringAfterLast('/')
            }.getOrNull()
            else -> null
        }?.trim()
        val skipDirs = setOf("roms", "neogeo", "neo geo", "neocd", "snk neo geo cd", "download", "downloads")
        return if (!parent.isNullOrBlank() && parent.lowercase() !in skipDirs) parent else rawTitle.ifBlank { base }
    }

    private const val STREAM_COPY_BUF_BYTES = 64 * 1024
    private const val HEADER_PEEK_BYTES = 64 * 1024

    private fun streamCopyToFile(input: java.io.InputStream, outFile: File) {
        val buf = ByteArray(STREAM_COPY_BUF_BYTES)
        FileOutputStream(outFile, false).use { out ->
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                out.write(buf, 0, n)
            }
            out.flush()
        }
    }

    private fun readHeaderSlice(context: Context, uri: Uri, maxBytes: Int = HEADER_PEEK_BYTES): ByteArray? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArray(maxBytes)
                var total = 0
                while (total < maxBytes) {
                    val n = input.read(out, total, maxBytes - total)
                    if (n <= 0) break
                    total += n
                }
                if (total <= 0) null else if (total == out.size) out else out.copyOf(total)
            }
        }.getOrNull()
    }

    private fun peekArchiveHeader(context: Context, uri: Uri, ext: String): Triple<ByteArray, String, Long>? {
        if (ext == "zip") {
            return runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    ZipInputStream(stream.buffered(STREAM_COPY_BUF_BYTES)).use { zis ->
                        while (true) {
                            val entry = zis.nextEntry ?: break
                            if (entry.isDirectory) continue
                            val innerName = entry.name.substringAfterLast('/')
                            val eExt = innerName.substringAfterLast('.', "").lowercase()
                            if (eExt in ROM_EXTENSIONS) {
                                val out = ByteArray(HEADER_PEEK_BYTES)
                                var total = 0
                                while (total < HEADER_PEEK_BYTES) {
                                    val n = zis.read(out, total, HEADER_PEEK_BYTES - total)
                                    if (n <= 0) break
                                    total += n
                                }
                                if (total > 0) {
                                    val slice = if (total == out.size) out else out.copyOf(total)
                                    return@use Triple(slice, innerName, entry.size.coerceAtLeast(total.toLong()))
                                }
                            }
                        }
                        null
                    }
                }
            }.getOrNull()
        }
        if (ext == "7z") {
            val tmpArchive = File.createTempFile("storm_neogeo_hdr_", ".7z", context.cacheDir)
            try {
                context.contentResolver.openInputStream(uri)?.use { input -> streamCopyToFile(input, tmpArchive) } ?: return null
                SevenZFile.builder().setFile(tmpArchive).get().use { sz ->
                    while (true) {
                        val entry = sz.nextEntry ?: break
                        if (entry.isDirectory) continue
                        val innerName = entry.name.substringAfterLast('/')
                        val eExt = innerName.substringAfterLast('.', "").lowercase()
                        if (eExt in ROM_EXTENSIONS) {
                            val out = ByteArray(HEADER_PEEK_BYTES)
                            var total = 0
                            while (total < HEADER_PEEK_BYTES) {
                                val n = sz.read(out, total, HEADER_PEEK_BYTES - total)
                                if (n <= 0) break
                                total += n
                            }
                            if (total > 0) {
                                val slice = if (total == out.size) out else out.copyOf(total)
                                return Triple(slice, innerName, entry.size.coerceAtLeast(total.toLong()))
                            }
                        }
                    }
                }
            } finally {
                tmpArchive.delete()
            }
        }
        return null
    }

    fun inspectUri(
        context: Context,
        uri: Uri,
        fileNameHint: String? = null,
    ): RomEntry? {
        val name = fileNameHint ?: resolveFileName(context, uri)
        val ext = name.substringAfterLast('.', "").lowercase()
        val info: ru.stormgames.neogeo.RomInfo
        val resolvedSize: Long
        if (ext in ROM_EXTENSIONS) {
            val directPath = when (uri.scheme) {
                "file" -> uri.path?.takeIf { File(it).isFile }
                else -> resolvePhysicalPathKey(context, uri.toString())?.takeIf { File(it).isFile }
            }
            if (directPath != null) {
                val directFile = File(directPath)
                info = NativeCore.inspectRomFile(directPath) ?: return null
                resolvedSize = directFile.length().coerceAtLeast(info.romSize)
            } else {
                val header = readHeaderSlice(context, uri) ?: return null
                info = NativeCore.inspectRomBuffer(header, name) ?: return null
                val docSize = runCatching { DocumentFile.fromSingleUri(context, uri)?.length() ?: 0L }.getOrDefault(0L)
                resolvedSize = if (docSize > 0L) docSize else info.romSize
            }
        } else if (ext in ARCHIVE_EXTENSIONS) {
            val peeked = peekArchiveHeader(context, uri, ext) ?: return null
            val (header, innerName, entrySize) = peeked
            info = NativeCore.inspectRomBuffer(header, innerName) ?: return null
            resolvedSize = entrySize
        } else {
            return null
        }
        if (info.platform == NativeCore.PLATFORM_NONE) return null

        return RomEntry(
            uriString = uri.toString(),
            fileName = name,
            internalTitle = resolveDisplayTitleFromParent(info.title, uri, name),
            platform = info.platform,
            gameCode = info.gameCode,
            region = resolveNormalizedRomRegion(info.region, name),
            crc32 = info.crc32,
            md5 = info.md5,
            romSize = resolvedSize,
            hwFlags = info.hwFlags,
        )
    }

    fun resolveFileName(context: Context, uri: Uri): String {
        DocumentFile.fromSingleUri(context, uri)?.name?.let { return it }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "game.neo"
    }

    suspend fun materializeRomToCache(context: Context, rom: RomEntry): File? = withContext(Dispatchers.IO) {
        if (rom.isCloudSgw) {
            return@withContext materializeCloudSgwRom(context, rom)
        }
        val uri = Uri.parse(rom.uriString)
        val ext = rom.fileName.substringAfterLast('.', "").lowercase()
        if (ext in ROM_EXTENSIONS) {
            if (uri.scheme == "file") {
                val direct = uri.path?.let(::File)
                if (direct != null && direct.isFile && direct.canRead()) return@withContext direct
            }
            val phys = resolvePhysicalPathKey(context, rom.uriString)
            if (phys != null) {
                val direct = File(phys)
                if (direct.isFile && direct.canRead()) return@withContext direct
            }
            val cacheDir = File(context.cacheDir, "active_roms").apply { mkdirs() }
            val safeName = rom.fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val outFile = File(cacheDir, safeName)
            val copied = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input -> streamCopyToFile(input, outFile); true } ?: false
            }.getOrDefault(false)
            return@withContext if (copied && outFile.isFile && outFile.length() > 0L) outFile else null
        }
        val cacheDir = File(context.cacheDir, "active_roms").apply { mkdirs() }
        streamExtractArchiveToDir(context, uri, ext, cacheDir)
    }

    private fun streamExtractArchiveToDir(context: Context, uri: Uri, ext: String, outDir: File, prefix: String = ""): File? {
        if (ext == "zip") {
            return runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    ZipInputStream(stream.buffered(STREAM_COPY_BUF_BYTES)).use { zis ->
                        while (true) {
                            val entry = zis.nextEntry ?: break
                            if (entry.isDirectory) continue
                            val innerName = entry.name.substringAfterLast('/')
                            val eExt = innerName.substringAfterLast('.', "").lowercase()
                            if (eExt in ROM_EXTENSIONS) {
                                val safeName = innerName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                                val outFile = File(outDir, "$prefix$safeName")
                                streamCopyToFile(zis, outFile)
                                if (outFile.length() > 0L) return@use outFile
                            }
                        }
                        null
                    }
                }
            }.getOrNull()
        }
        if (ext == "7z") {
            val tmpArchive = File.createTempFile("storm_neogeo_", ".7z", context.cacheDir)
            try {
                context.contentResolver.openInputStream(uri)?.use { input -> streamCopyToFile(input, tmpArchive) } ?: return null
                SevenZFile.builder().setFile(tmpArchive).get().use { sz ->
                    while (true) {
                        val entry = sz.nextEntry ?: break
                        if (entry.isDirectory) continue
                        val innerName = entry.name.substringAfterLast('/')
                        val eExt = innerName.substringAfterLast('.', "").lowercase()
                        if (eExt in ROM_EXTENSIONS) {
                            val safeName = innerName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                            val outFile = File(outDir, "$prefix$safeName")
                            sz.getInputStream(entry).use { input -> streamCopyToFile(input, outFile) }
                            if (outFile.length() > 0L) return outFile
                        }
                    }
                }
            } finally {
                tmpArchive.delete()
            }
        }
        return null
    }

    private suspend fun materializeCloudSgwRom(context: Context, rom: RomEntry): File? {
        if (rom.sgwDownloadUrl.isBlank()) return null
        val cacheDir = File(context.cacheDir, "sgw_stream_cache").apply { mkdirs() }
        val cacheKey = "${rom.platform}_${rom.sgwGameId}_${rom.sgwReleaseId}"
        val existingCached = cacheDir.listFiles()?.firstOrNull { f ->
            f.isFile && f.length() > 0L && f.name.startsWith("${cacheKey}_") && !f.name.endsWith(".part")
        }
        if (existingCached != null) {
            runCatching { existingCached.setLastModified(System.currentTimeMillis()) }
            return existingCached
        }

        val sgwPlatform = SgwPlatform.fromNativePlatform(rom.platform)
        val entry = SgwGameEntry(
            id = rom.sgwGameId,
            title = rom.displayTitle,
            normalizedTitle = SgwVersionMatcher.normalizeTitle(rom.cleanTitleBeforeYear),
            platform = sgwPlatform,
            version = rom.sgwTranslationVersion ?: "1.0",
            releaseYear = null,
            fileSizeBytes = rom.romSize,
            coverUrl = rom.sgwCoverUrl,
            downloadUrl = rom.sgwDownloadUrl,
            fallbackDownloadUrl = rom.sgwFallbackDownloadUrls.firstOrNull(),
            sourceKind = if (rom.sgwReleaseId > 0) SgwSourceKind.TRANSLATION else SgwSourceKind.MAIN_CATALOG,
            hasTranslation = rom.sgwReleaseId > 0,
            translatorTeam = rom.sgwTranslatorTeam,
            translationReleaseId = rom.sgwReleaseId.takeIf { it > 0 },
            isStormTeam = rom.sgwIsStormTeam,
            translationVersion = rom.sgwTranslationVersion,
            translationType = rom.sgwTranslationType,
            translationProgress = rom.sgwTranslationProgress,
            fallbackDownloadUrls = rom.sgwFallbackDownloadUrls,
            md5 = rom.md5.takeIf { it.isNotBlank() },
            fileName = rom.fileName,
        )
        val safeDownloadName = rom.fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val partFile = File(cacheDir, "${cacheKey}_${safeDownloadName}.part")
        val outcome = SgwApiClient.downloadWithResume(
            entry = entry,
            partFile = partFile,
            onProgress = { _, _ -> },
            isCancelled = { false },
        )
        if (!outcome.success || !partFile.isFile || partFile.length() <= 0L) {
            partFile.delete()
            return null
        }

        val resolvedName = outcome.suggestedFileName?.takeIf { it.isNotBlank() } ?: rom.fileName
        val ext = resolvedName.substringAfterLast('.', "").lowercase()
        val outFile: File? = if (ext in ARCHIVE_EXTENSIONS) {
            val extracted = streamExtractArchiveToDir(context, Uri.fromFile(partFile), ext, cacheDir, prefix = "${cacheKey}_")
            partFile.delete()
            extracted
        } else {
            val safeInner = resolvedName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val dest = File(cacheDir, "${cacheKey}_${safeInner}")
            if (dest.exists()) dest.delete()
            if (partFile.renameTo(dest)) dest else {
                partFile.inputStream().use { inp -> streamCopyToFile(inp, dest) }
                partFile.delete()
                dest
            }
        }
        if (outFile == null || !outFile.isFile || outFile.length() <= 0L) return null
        runCatching { outFile.setLastModified(System.currentTimeMillis()) }
        trimSgwStreamCache(cacheDir, protectedFile = outFile)
        return outFile
    }

    private fun trimSgwStreamCache(cacheDir: File, protectedFile: File? = null) {
        val files = cacheDir.listFiles()?.filter { it.isFile }?.sortedBy { it.lastModified() } ?: return
        var totalBytes = files.sumOf { it.length() }
        for (f in files) {
            if (totalBytes <= SGW_STREAM_CACHE_MAX_BYTES) break
            if (protectedFile != null && f.absolutePath == protectedFile.absolutePath) continue
            val len = f.length()
            if (f.delete()) {
                totalBytes -= len
            }
        }
    }

    suspend fun deleteLocalRomFile(context: Context, rom: RomEntry): Boolean = withContext(Dispatchers.IO) {
        if (rom.isCloudSgw) return@withContext false
        val uri = runCatching { Uri.parse(rom.uriString) }.getOrNull() ?: return@withContext false
        val deleted = when (uri.scheme) {
            null, "file" -> {
                val p = uri.path ?: rom.uriString
                File(p).delete()
            }
            else -> {
                val docDeleted = runCatching {
                    DocumentFile.fromSingleUri(context, uri)?.delete() == true
                }.getOrDefault(false)
                if (docDeleted) {
                    true
                } else {
                    val contractDeleted = runCatching {
                        DocumentsContract.deleteDocument(context.contentResolver, uri)
                    }.getOrDefault(false)
                    if (contractDeleted) {
                        true
                    } else {
                        val phys = resolvePhysicalPathKey(context, rom.uriString)
                        phys != null && File(phys).delete()
                    }
                }
            }
        }
        if (deleted) {
            val remaining = NeogeoPrefs.getCachedRoms().filterNot { it.uriString == rom.uriString }
            NeogeoPrefs.saveCachedRoms(remaining)
            NeogeoPrefs.removeSgwInstalledMeta(rom.uriString)
        }
        deleted
    }

    suspend fun materializeUriToCache(context: Context, uri: Uri, prefix: String): File? = withContext(Dispatchers.IO) {
        val name = resolveFileName(context, uri).replace(Regex("[^A-Za-z0-9._-]"), "_")
        val dir = File(context.cacheDir, prefix).apply { mkdirs() }
        val outFile = File(dir, name)
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                streamCopyToFile(input, outFile)
            } ?: return@withContext null
            outFile
        }.getOrNull()
    }

    fun getRomStorageKey(rom: RomEntry): String {
        val seed = if (rom.md5.isNotBlank()) rom.md5 else rom.uriString
        val md = MessageDigest.getInstance("SHA-1").digest(seed.toByteArray())
        return md.take(12).joinToString("") { "%02x".format(it) }
    }

    fun getSaveDir(context: Context): File =
        StormUserStorage.resolveSubdir(context, "saves")

    fun getStateDir(context: Context): File =
        StormUserStorage.resolveSubdir(context, "states")

    fun getSramFile(context: Context, rom: RomEntry): File =
        File(getSaveDir(context), "${getRomStorageKey(rom)}.sav")

    fun getStateFile(context: Context, rom: RomEntry, slot: Int): File =
        File(getStateDir(context), "${getRomStorageKey(rom)}_slot$slot.ss")

    fun getStateThumbFile(context: Context, rom: RomEntry, slot: Int): File =
        File(getStateDir(context), "${getRomStorageKey(rom)}_slot$slot.png")

    fun updateRomInCache(uriString: String, transform: (RomEntry) -> RomEntry): List<RomEntry> {
        val current = NeogeoPrefs.getCachedRoms()
        val updated = current.map { entry ->
            if (entry.uriString == uriString) transform(entry) else entry
        }
        NeogeoPrefs.saveCachedRoms(updated)
        return updated
    }

    @StringRes
    fun regionRes(rawRegion: String): Int? = when (rawRegion.trim().lowercase()) {
        "usa", "us", "u" -> R.string.region_usa
        "europe", "eur", "eu", "e" -> R.string.region_europe
        "japan", "jpn", "jp", "j" -> R.string.region_japan
        "russia", "rus", "ru" -> R.string.region_russia
        "world", "ww", "wld", "w" -> R.string.region_world
        else -> null
    }

    private fun canonicalRegionCode(rawRegion: String): String = when (rawRegion.trim().uppercase()) {
        "USA", "US", "U" -> "USA"
        "EUROPE", "EUR", "EU", "E" -> "EUR"
        "JAPAN", "JPN", "JP", "J" -> "JPN"
        "RUSSIA", "RUS", "RU", "R" -> "RUS"
        "KOREA", "KOR", "KR" -> "KOR"
        "CHINA", "CHN", "CN" -> "CHN"
        "GERMANY", "GER", "DE" -> "GER"
        "FRANCE", "FRA", "FR" -> "FRA"
        "ITALY", "ITA", "IT" -> "ITA"
        "SPAIN", "SPA", "ES" -> "SPA"
        "AUSTRALIA", "AUS", "AU" -> "AUS"
        "TAIWAN", "TWN", "TW" -> "TWN"
        "WORLD", "WW", "WLD", "W", "" -> "WW"
        else -> rawRegion.trim().uppercase()
    }

    fun localizeRegion(rawRegion: String): String {
        val resId = regionRes(rawRegion)
        return if (resId != null) StormNeogeoApplication.appString(resId) else canonicalRegionCode(rawRegion)
    }

    @Composable
    fun localizedRegion(rawRegion: String): String {
        val resId = regionRes(rawRegion)
        return if (resId != null) stringResource(resId) else canonicalRegionCode(rawRegion)
    }

    internal fun resolveNormalizedRomRegion(headerRegion: String, fileName: String): String {
        val u = fileName.uppercase()
        if ("[RUS]" in u || "[M. RUS]" in u || "(RU)" in u || "[RU]" in u || "(RUSSIA)" in u) {
            return "RUS"
        }
        val clean = headerRegion.trim()
        if (clean.isBlank() || clean.equals("WW", ignoreCase = true) ||
            clean.equals("WLD", ignoreCase = true) || clean.equals("World", ignoreCase = true)
        ) {
            return detectRegionFallback(fileName)
        }
        return clean
    }

    private fun detectRegionFallback(fileName: String): String {
        val u = fileName.uppercase()
        return when {
            "[RUS]" in u || "[M. RUS]" in u || "(RU)" in u || "[RU]" in u || "(RUS" in u || "(RUSSIA" in u -> "RUS"
            "(USA" in u || "(U)" in u || "[U]" in u || "[US]" in u -> "USA"
            "(EUR" in u || "(E)" in u || "[E]" in u || "[EU]" in u || "(EUROPE" in u -> "EUR"
            "(JPN" in u || "(JAPAN" in u || "(J)" in u || "[J]" in u || "[JP]" in u -> "JPN"
            "(AUS" in u || "(AUSTRALIA" in u || "(A)" in u -> "AUS"
            "(GER" in u || "(GERMANY" in u -> "GER"
            "(FRA" in u || "(FRANCE" in u -> "FRA"
            "(ITA" in u || "(ITALY" in u -> "ITA"
            "(SPA" in u || "(SPAIN" in u -> "SPA"
            else -> "WW"
        }
    }
}
