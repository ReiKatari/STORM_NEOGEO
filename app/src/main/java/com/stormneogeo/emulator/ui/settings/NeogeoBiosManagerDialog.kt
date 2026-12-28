package com.stormneogeo.emulator.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Memory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormneogeo.emulator.R
import com.stormneogeo.emulator.data.NeogeoPrefs
import com.stormneogeo.emulator.data.StormUserStorage
import com.stormneogeo.emulator.ui.common.StormDsDialogScaffold
import com.stormneogeo.emulator.ui.theme.Manrope
import com.stormneogeo.emulator.ui.theme.SpaceGrotesk
import com.stormneogeo.emulator.ui.theme.WatermelonMono
import com.stormneogeo.emulator.ui.theme.WatermelonColors
import com.stormneogeo.emulator.ui.theme.watermelon
import java.io.File
import java.security.MessageDigest

private data class ConsoleFirmwareSlot(
    val systemLabel: String,
    val expectedNames: List<String>,
    val required: Boolean,
    val targetKey: String,
)

private val EXPECTED_FIRMWARE_SLOTS = listOf(
    ConsoleFirmwareSlot("Neo Geo MVS / AES", listOf("neogeo.zip", "uni-bios.rom", "sp-s2.sp1"), true, "main"),
    ConsoleFirmwareSlot("Neo Geo CD / CDZ", listOf("neocdz.zip", "neocd.bin", "top-sp1.bin"), true, "cd"),
    ConsoleFirmwareSlot("Neo Geo Pocket / Color", listOf("ngp_bios.bin"), false, "handheld")
)

private fun fileMd5Prefix(file: File): String = runCatching {
    val md = MessageDigest.getInstance("MD5")
    file.inputStream().use { input ->
        val buf = ByteArray(8192)
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            md.update(buf, 0, n)
        }
    }
    md.digest().take(4).joinToString("") { "%02x".format(it) }
}.getOrDefault("")

@Composable
internal fun NeogeoBiosManagerDialog(
    biosTick: Int,
    onPickBios: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = watermelon
    val context = LocalContext.current
    val onAccent = if (colors.green.luminance() > 0.5f) Color(0xFF0A0A0F) else Color.White
    var localRefresh by remember { mutableIntStateOf(0) }
    val cfg = NeogeoPrefs.coreConfigState.value
    val biosDir = remember(context) {
        StormUserStorage.resolveSubdir(context, "bios").apply { mkdirs() }
    }
    val files = remember(biosTick, localRefresh, biosDir) {
        biosDir.listFiles()?.filter { it.isFile }?.sortedBy { it.name.lowercase() }.orEmpty()
    }
    val fileNamesLower = remember(files) { files.map { it.name.lowercase() }.toSet() }

    val configuredPaths = remember(cfg) {
        mapOf(
            "main" to cfg.biosPrimaryPath,
            "alt" to cfg.biosSecondaryPath,
            "cd" to cfg.biosHandheldPath,
            "handheld" to cfg.biosAddonPath,
            "extra" to cfg.biosExtraPath,
        )
    }

    StormDsDialogScaffold(
        onDismiss = onDismiss,
        title = stringResource(R.string.bios_mgr_open),
        subtitle = stringResource(R.string.bios_mgr_subtitle),
        icon = Icons.Filled.Memory,
        maxWidth = 640.dp,
        maxHeightFraction = 0.85f,
        showBottomBackButton = true,
    ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            EXPECTED_FIRMWARE_SLOTS.forEach { slot ->
                val directPath = configuredPaths[slot.targetKey].orEmpty()
                val directFile = directPath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.isFile }
                val matched = slot.expectedNames.filter { it.lowercase() in fileNamesLower }
                val installedFile = directFile ?: matched.firstOrNull()?.let { File(biosDir, it) }?.takeIf { it.isFile }
                val isPresent = installedFile != null
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surface2)
                        .border(1.dp, if (isPresent) colors.green.copy(alpha = 0.6f) else colors.line, RoundedCornerShape(12.dp))
                        .clickable { onPickBios(slot.targetKey) }
                        .padding(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = when {
                            isPresent -> colors.green
                            slot.required -> WatermelonColors.gold
                            else -> Color(0xFF38BDF8)
                        },
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(slot.systemLabel, color = colors.text, fontFamily = SpaceGrotesk, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                        val desc = if (installedFile != null) {
                            val kb = (installedFile.length() / 1024L).coerceAtLeast(1L)
                            val md5p = fileMd5Prefix(installedFile)
                            "${stringResource(R.string.bios_status_installed)}: ${installedFile.name} ($kb KB, #$md5p)"
                        } else if (!slot.required) {
                            "${stringResource(R.string.bios_status_builtin)} (${slot.expectedNames.joinToString(", ")})"
                        } else {
                            "${stringResource(R.string.bios_not_configured)} (${slot.expectedNames.joinToString(", ")})"
                        }
                        Text(
                            text = desc,
                            color = colors.text2,
                            fontFamily = Manrope,
                            fontSize = 11.5.sp,
                        )
                    }
                    if (directFile != null) {
                        IconButton(
                            onClick = {
                                NeogeoPrefs.updateCoreConfig { c ->
                                    when (slot.targetKey) {
                                        "main" -> c.copy(biosPrimaryPath = "")
                                        "alt" -> c.copy(biosSecondaryPath = "")
                                        "cd" -> c.copy(biosHandheldPath = "")
                                        "handheld" -> c.copy(biosAddonPath = "")
                                        "extra" -> c.copy(biosExtraPath = "")
                                        else -> c
                                    }
                                }
                                localRefresh++
                            },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.reset), tint = colors.red, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            if (files.isNotEmpty()) {
                files.forEach { f ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surface2)
                            .border(1.dp, colors.line, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(f.name, color = colors.text, fontFamily = WatermelonMono, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("${(f.length() / 1024L).coerceAtLeast(1L)} KB", color = colors.text3, fontFamily = WatermelonMono, fontSize = 10.5.sp)
                        }
                        IconButton(
                            onClick = {
                                if (f.delete()) {
                                    localRefresh++
                                }
                            },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.vk_mgr_delete),
                                tint = colors.red,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.size(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.green)
                    .clickable { onPickBios("main") }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.bios_mgr_import),
                    color = onAccent,
                    fontFamily = SpaceGrotesk,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
