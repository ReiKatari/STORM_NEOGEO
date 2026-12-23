package com.stormneogeo.emulator.sgw

import android.net.Uri
import com.stormneogeo.emulator.model.ConsoleSystem
import com.stormneogeo.emulator.model.RomEntry
import kotlinx.serialization.Serializable
import ru.stormgames.neogeo.NativeCore

enum class SgwPlatform(
    val platformId: Int,
    val label: String,
    val linkedGroup: String,
    val queryApi: Boolean = true,
) {
    NEOGEO_MVS(272, "SNK Neo Geo MVS", "neogeo_family"),
    NEOGEO_AES(0, "SNK Neo Geo AES", "neogeo_family", queryApi = false),
    NEOGEO_X(0, "SNK Neo Geo X", "neogeo_family", queryApi = false),
    NEOGEO_CD(273, "SNK Neo Geo CD", "neogeo_family"),
    NGP(274, "SNK Neo Geo Pocket", "neogeo_family"),
    NGPC(275, "SNK Neo Geo Pocket Color", "neogeo_family");

    fun toConsoleSystem(): ConsoleSystem = when (this) {
        NEOGEO_MVS -> ConsoleSystem.NEOGEO_MVS
        NEOGEO_AES -> ConsoleSystem.NEOGEO_AES
        NEOGEO_X -> ConsoleSystem.NEOGEO_X
        NEOGEO_CD -> ConsoleSystem.NEOGEO_CD
        NGP -> ConsoleSystem.NGP
        NGPC -> ConsoleSystem.NGPC
    }

    fun matchesFilter(entry: SgwGameEntry): Boolean =
        entry.platform == this || entry.platform.linkedGroup == linkedGroup

    fun matchesPlatform(other: SgwPlatform): Boolean =
        other == this || other.linkedGroup == linkedGroup

    companion object {
        fun matchesFilter(filterPlatform: SgwPlatform?, entry: SgwGameEntry): Boolean =
            filterPlatform == null || filterPlatform.matchesFilter(entry)

        fun fromPlatformId(id: Int): SgwPlatform? =
            if (id <= 0) null else entries.firstOrNull { it.platformId == id }

        fun fromConsoleSystem(system: ConsoleSystem): SgwPlatform = when (system) {
            ConsoleSystem.NEOGEO_MVS -> NEOGEO_MVS
            ConsoleSystem.NEOGEO_AES -> NEOGEO_AES
            ConsoleSystem.NEOGEO_X -> NEOGEO_X
            ConsoleSystem.NEOGEO_CD -> NEOGEO_CD
            ConsoleSystem.NGP -> NGP
            ConsoleSystem.NGPC -> NGPC
        }

        fun fromNativePlatform(platform: Int): SgwPlatform = when (platform) {
            NativeCore.PLATFORM_SGB -> NEOGEO_AES
            NativeCore.PLATFORM_ANALOGUE_POCKET -> NEOGEO_X
            NativeCore.PLATFORM_GBC -> NEOGEO_CD
            NativeCore.PLATFORM_GBA -> NGP
            NativeCore.PLATFORM_POKEMON_MINI -> NGPC
            else -> NEOGEO_MVS
        }
    }
}

enum class SgwSourceKind {
    MAIN_CATALOG,
    TRANSLATION,
}

enum class SgwEntryStatus {
    NOT_INSTALLED,
    INSTALLED,
    UPDATE_AVAILABLE,
}

data class SgwTranslationRelease(
    val id: Int,
    val gameId: Int,
    val version: String,
    val translatorTeam: String,
    val notes: String,
    val fileUrl: String,
    val fileSizeBytes: Long,
    val updatedAt: String,
    val translationType: String? = null,
    val progress: Int? = null,
    val fileName: String? = null,
    val chdSha1: String? = null,
    val md5: String? = null,
    val crc: String? = null,
)

data class SgwGameEntry(
    val id: Int,
    val title: String,
    val normalizedTitle: String,
    val platform: SgwPlatform,
    val version: String,
    val releaseYear: Int?,
    val fileSizeBytes: Long,
    val coverUrl: String?,
    val downloadUrl: String,
    val fallbackDownloadUrl: String?,
    val sourceKind: SgwSourceKind,
    val hasTranslation: Boolean = false,
    val translatorTeam: String? = null,
    val translationReleaseId: Int? = null,
    val isStormTeam: Boolean = false,
    val regions: List<String> = emptyList(),
    val codeName: String? = null,
    val serialId: String? = null,
    val translationVersion: String? = null,
    val translationType: String? = null,
    val translationProgress: Int? = null,
    val translationNotes: String? = null,
    val fallbackDownloadUrls: List<String> = emptyList(),
    val md5: String? = null,
    val crc: String? = null,
    val fileName: String? = null,
    val gameVersion: String? = null,
    val chdSha1: String? = null,
) {
    val entryKey: String
        get() = "${platform.name}_${sourceKind.name}_${id}_${translationReleaseId ?: 0}"
}

data class SgwUpdateCandidate(
    val localRom: RomEntry,
    val localVersion: String?,
    val remoteEntry: SgwGameEntry,
    val updateReason: SgwUpdateReason,
)

enum class SgwUpdateReason {
    NEWER_VERSION,
    RUSSIAN_TRANSLATION_AVAILABLE,
    TRANSLATION_UPDATE,
}

data class SgwCatalogSnapshot(
    val gbGames: List<SgwGameEntry> = emptyList(),
    val gbcGames: List<SgwGameEntry> = emptyList(),
    val gbaGames: List<SgwGameEntry> = emptyList(),
    val pokemonMiniGames: List<SgwGameEntry> = emptyList(),
    val translations: List<SgwGameEntry> = emptyList(),
    val updates: List<SgwUpdateCandidate> = emptyList(),
    val fetchedAtEpochMs: Long = 0L,
    val errorMessage: String? = null,
) {
    val allMainGames: List<SgwGameEntry>
        get() = gbGames + gbcGames + gbaGames + pokemonMiniGames
}

data class SgwDownloadProgress(
    val entryId: Int,
    val title: String,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val statusText: String,
    val isCompleted: Boolean = false,
    val isError: Boolean = false,
)

data class SgwReplaceResult(
    val success: Boolean,
    val newRomUri: Uri? = null,
    val newFileName: String? = null,
    val migratedSavesCount: Int = 0,
    val migratedStatesCount: Int = 0,
    val errorMessage: String? = null,
    val httpStatusCode: Int? = null,
)

@Serializable
data class SgwInstalledMeta(
    val uriString: String = "",
    val gameId: Int = 0,
    val releaseId: Int = 0,
    val platform: SgwPlatform? = null,
    val version: String = "",
    val translationVersion: String? = null,
    val internalBuild: Int = 0,
    val md5: String? = null,
    val crc32: String? = null,
    val chdSha1: String? = null,
    val isRussian: Boolean = false,
    val isTranslated: Boolean = false,
    val isStormTeam: Boolean = false,
    val translatorTeam: String? = null,
    val fileName: String = "",
    val regions: List<String> = emptyList(),
    val installedAtEpochMs: Long = 0L,
)
