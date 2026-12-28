package com.stormneogeo.emulator.data

import android.content.Context
import com.stormneogeo.emulator.ui.theme.AppThemeManager
import com.stormneogeo.emulator.ui.theme.Theme
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class StormEcosystemProfile(
    val theme: String? = null,
    val accent: String? = null,
    val language: String? = null,
    val updated_by: String? = null,
    val updated_at_ms: Long = 0L,
)

object StormEcosystemProfileSync {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

    private fun profileFile(context: Context): File =
        File(StormUserStorage.resolveRootDir(context), "ecosystem_profile.json")

    fun syncFromDisk(context: Context) {
        val cfg = NeogeoPrefs.coreConfigState.value
        if (!cfg.ecosystemSync) return
        val file = profileFile(context)
        if (!file.isFile) return
        runCatching {
            val prof = json.decodeFromString<StormEcosystemProfile>(file.readText(Charsets.UTF_8))
            prof.theme?.takeIf { it.isNotBlank() }?.let { t ->
                val resolved = Theme.fromPreference(t)
                if (resolved != AppThemeManager.themeState.value) {
                    AppThemeManager.updateTheme(context, resolved)
                }
            }
            prof.accent?.takeIf { it.isNotBlank() }?.let { a ->
                if (a != AppThemeManager.accentColorState.value) {
                    AppThemeManager.updateAccent(context, a)
                }
            }
            prof.language?.takeIf { it.isNotBlank() }?.let { l ->
                val norm = l.trim().lowercase().ifBlank { "auto" }
                if (norm != NeogeoPrefs.coreConfigState.value.appLanguage) {
                    NeogeoPrefs.updateCoreConfig { it.copy(appLanguage = norm) }
                    NeogeoPrefs.applyAppLanguage(norm)
                }
            }
        }
    }

    fun writeProfile(context: Context) {
        val cfg = NeogeoPrefs.coreConfigState.value
        if (!cfg.ecosystemSync) return
        runCatching {
            val file = profileFile(context)
            file.parentFile?.mkdirs()
            val prof = StormEcosystemProfile(
                theme = AppThemeManager.themeState.value.preferenceValue,
                accent = AppThemeManager.accentColorState.value,
                language = cfg.appLanguage,
                updated_by = "STORM NEOGEO",
                updated_at_ms = System.currentTimeMillis(),
            )
            file.writeText(json.encodeToString(prof), Charsets.UTF_8)
        }
    }
}
