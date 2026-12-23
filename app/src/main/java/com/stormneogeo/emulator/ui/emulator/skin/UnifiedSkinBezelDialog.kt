package com.stormneogeo.emulator.ui.emulator.skin

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Slider
import androidx.compose.material.SliderDefaults
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormneogeo.emulator.R
import com.stormneogeo.emulator.data.NeogeoPrefs
import com.stormneogeo.emulator.model.ConsoleSystem
import com.stormneogeo.emulator.ui.common.StormDsDialogScaffold
import com.stormneogeo.emulator.ui.common.StormPlatformDropdown
import com.stormneogeo.emulator.ui.common.WatermelonSwitch
import com.stormneogeo.emulator.ui.theme.Manrope
import com.stormneogeo.emulator.ui.theme.SpaceGrotesk
import com.stormneogeo.emulator.ui.theme.WatermelonMono
import com.stormneogeo.emulator.ui.theme.watermelon
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Block 22 unified Skin & Bezel configuration dialog consolidating Auto Orientation,
 * 3D console skins, and Bezels into a single fullscreen modal.
 */
@Composable
fun UnifiedSkinBezelDialog(
    initialSystem: ConsoleSystem,
    initialSection: Int = 0,
    onImportCustomPng: ((ConsoleSystem) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val colors = watermelon
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf(initialSystem) }
    var activeSection by remember { mutableIntStateOf(initialSection.coerceIn(0, 1)) }

    val selectedKey = when (activeTab) {
        ConsoleSystem.NEOGEO_MVS, ConsoleSystem.NEOGEO_AES, ConsoleSystem.NEOGEO_X -> NeogeoPrefs.gbSkinState.value
        ConsoleSystem.NEOGEO_CD -> NeogeoPrefs.gbcSkinState.value
        ConsoleSystem.NGP -> NeogeoPrefs.gbaSkinState.value
        ConsoleSystem.NGPC -> NeogeoPrefs.pmSkinState.value
    }
    val dimming = when (activeTab) {
        ConsoleSystem.NEOGEO_MVS, ConsoleSystem.NEOGEO_AES, ConsoleSystem.NEOGEO_X -> NeogeoPrefs.gbSkinDimmingState.intValue
        ConsoleSystem.NEOGEO_CD -> NeogeoPrefs.gbcSkinDimmingState.intValue
        ConsoleSystem.NGP -> NeogeoPrefs.gbaSkinDimmingState.intValue
        ConsoleSystem.NGPC -> NeogeoPrefs.pmSkinDimmingState.intValue
    }
    val skinEnabled = NeogeoPrefs.coreConfigState.value.consoleSkinEnabled
    val autoSkinBezel = NeogeoPrefs.autoSkinBezelOrientationState.value
    val skins = remember(activeTab) { NeogeoSkinId.forSystem(activeTab) }
    val overlayProfile = NeogeoPrefs.getOverlayProfile(activeTab)
    val activeBezelStyle = SystemBezelStyle.fromKey(overlayProfile.bezelStyle)

    val localImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                BezelRepository.importCustomBezel(context, uri, activeTab)?.let { path ->
                    NeogeoPrefs.setConsoleSkinEnabled(false)
                    NeogeoPrefs.updateOverlayProfile(activeTab) {
                        it.copy(
                            bezelStyle = SystemBezelStyle.CUSTOM.key,
                            customBezelPath = path,
                        )
                    }
                }
            }
        }
    }

    StormDsDialogScaffold(
        onDismiss = onDismiss,
        title = stringResource(R.string.skin_bezel_unified_title),
        subtitle = stringResource(R.string.skin_bezel_unified_desc),
        icon = if (activeSection == 0) Icons.Filled.Devices else Icons.Filled.Wallpaper,
        iconTint = colors.green,
        maxWidth = 760.dp,
        maxHeightFraction = 0.92f,
        fillHeight = true,
        showBottomBackButton = true,
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(span = { GridItemSpan(2) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surface2)
                            .border(1.dp, if (autoSkinBezel) colors.green.copy(alpha = 0.6f) else colors.line, RoundedCornerShape(12.dp))
                            .clickable { NeogeoPrefs.setAutoSkinBezelOrientation(!autoSkinBezel) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = stringResource(R.string.auto_skin_bezel_title),
                                color = colors.text,
                                fontFamily = SpaceGrotesk,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = stringResource(R.string.skin_bezel_auto_cascade_hint),
                                color = colors.text2,
                                fontSize = 10.5.sp,
                            )
                        }
                        WatermelonSwitch(
                            checked = autoSkinBezel,
                            onCheckedChange = { c -> NeogeoPrefs.setAutoSkinBezelOrientation(c) },
                        )
                    }

                    StormPlatformDropdown(
                        selectedSystem = activeTab,
                        onSelectSystem = { activeTab = it },
                        compact = true,
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        listOf(
                            0 to stringResource(R.string.pause_skins),
                            1 to stringResource(R.string.bezel_picker_title),
                        ).forEach { (secIdx, secLabel) ->
                            val selected = activeSection == secIdx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) colors.green else colors.surface2)
                                    .border(1.dp, if (selected) colors.green else colors.line, RoundedCornerShape(10.dp))
                                    .clickable { activeSection = secIdx }
                                    .padding(vertical = 9.dp, horizontal = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = secLabel,
                                    color = if (selected) Color(0xFF05060A) else colors.text,
                                    fontFamily = SpaceGrotesk,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    if (activeSection == 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.surface2)
                                .border(1.dp, if (skinEnabled) colors.green.copy(alpha = 0.6f) else colors.line, RoundedCornerShape(12.dp))
                                .clickable { NeogeoPrefs.setConsoleSkinEnabled(!skinEnabled) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(
                                    text = stringResource(R.string.ctrl_skin_enabled),
                                    color = colors.text,
                                    fontFamily = SpaceGrotesk,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = stringResource(R.string.ctrl_skin_enabled_sub),
                                    color = colors.text2,
                                    fontSize = 11.sp,
                                )
                            }
                            WatermelonSwitch(
                                checked = skinEnabled,
                                onCheckedChange = { c -> NeogeoPrefs.setConsoleSkinEnabled(c) },
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Skin3DRepository.STYLES.forEach { style ->
                                val is3dSel = skinEnabled && selectedKey.equals(style, ignoreCase = true)
                                Column(
                                    modifier = Modifier
                                        .width(96.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (is3dSel) colors.green.copy(alpha = 0.16f) else colors.surface2)
                                        .border(
                                            width = if (is3dSel) 1.8.dp else 1.dp,
                                            color = if (is3dSel) colors.green else colors.line,
                                            shape = RoundedCornerShape(12.dp),
                                        )
                                        .clickable {
                                            NeogeoPrefs.setSkinKey(activeTab, style)
                                            NeogeoPrefs.setConsoleSkinEnabled(true)
                                            if (!NeogeoPrefs.autoSkinBezelOrientationState.value) {
                                                NeogeoPrefs.updateOverlayProfile(activeTab) { it.copy(bezelStyle = "none") }
                                            }
                                        }
                                        .padding(6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(0.75f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF0A0E17)),
                                    ) {
                                        SkinMiniPreview(
                                            system = activeTab,
                                            skinId = NeogeoSkinId.forSystem(activeTab).first(),
                                            dimming = dimming,
                                            skinKeyOverride = style,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = stringResource(Skin3DRepository.styleTitleRes(style)),
                                        color = if (is3dSel) colors.green else colors.text,
                                        fontFamily = SpaceGrotesk,
                                        fontSize = 10.sp,
                                        fontWeight = if (is3dSel) FontWeight.Bold else FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        minLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        lineHeight = 12.sp,
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(stringResource(R.string.skin_brightness_fmt, activeTab.label), color = colors.text2, fontSize = 12.sp)
                                Text("$dimming%", color = colors.green, fontFamily = WatermelonMono, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Slider(
                                value = dimming.toFloat(),
                                onValueChange = { NeogeoPrefs.setSkinDimming(activeTab, it.toInt()) },
                                valueRange = 30f..100f,
                                colors = SliderDefaults.colors(
                                    thumbColor = colors.green,
                                    activeTrackColor = colors.green,
                                    inactiveTrackColor = colors.surface3,
                                ),
                            )
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.bezel_auto_adapt_hint),
                            color = colors.text2,
                            fontSize = 11.5.sp,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.greenDim)
                                .border(1.dp, colors.green.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                .clickable {
                                    if (onImportCustomPng != null) {
                                        onImportCustomPng(activeTab)
                                    } else {
                                        localImportLauncher.launch(arrayOf("image/*"))
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, tint = colors.green, modifier = Modifier.size(20.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.bezel_import_png),
                                    color = colors.text,
                                    fontFamily = SpaceGrotesk,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                )
                                Text(
                                    text = stringResource(R.string.bezel_import_png_sub),
                                    color = colors.text2,
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.surface2)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(stringResource(R.string.bezel_dimming_title), color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text("${overlayProfile.bezelDimmingPercent}%", color = colors.green, fontFamily = WatermelonMono, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Slider(
                                value = overlayProfile.bezelDimmingPercent.toFloat(),
                                onValueChange = { v ->
                                    NeogeoPrefs.updateOverlayProfile(activeTab) {
                                        it.copy(bezelDimmingPercent = v.roundToInt().coerceIn(30, 100))
                                    }
                                },
                                valueRange = 30f..100f,
                                colors = SliderDefaults.colors(thumbColor = colors.green, activeTrackColor = colors.green),
                                modifier = Modifier.height(32.dp),
                            )
                        }
                    }
                }
            }

            if (activeSection == 0) {
                items(skins, key = { "${activeTab.name}_${it.key}" }) { skin ->
                    val isSelected = if (!skinEnabled) {
                        skin == NeogeoSkinId.NONE
                    } else {
                        skin.key.equals(selectedKey, ignoreCase = true)
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isSelected) colors.green.copy(alpha = 0.14f) else colors.surface2)
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) colors.green else colors.line,
                                shape = RoundedCornerShape(14.dp),
                            )
                            .clickable {
                                if (skin == NeogeoSkinId.NONE) {
                                    NeogeoPrefs.setSkinKey(activeTab, NeogeoSkinId.NONE.key)
                                    NeogeoPrefs.setConsoleSkinEnabled(false)
                                } else {
                                    NeogeoPrefs.setSkinKey(activeTab, skin.key)
                                    NeogeoPrefs.setConsoleSkinEnabled(true)
                                    if (!NeogeoPrefs.autoSkinBezelOrientationState.value) {
                                        NeogeoPrefs.updateOverlayProfile(activeTab) { it.copy(bezelStyle = "none") }
                                    }
                                }
                            }
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.85f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF0A0E17))
                                .border(0.8.dp, colors.line, RoundedCornerShape(10.dp)),
                        ) {
                            SkinMiniPreview(
                                system = activeTab,
                                skinId = skin,
                                dimming = dimming,
                                skinKeyOverride = if (skin == NeogeoSkinId.NONE) null else skin.key,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(colors.green),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = skin.localizedLabel(context),
                            color = if (isSelected) colors.green else colors.text,
                            fontFamily = SpaceGrotesk,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            minLines = 2,
                            lineHeight = 14.sp,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            } else {
                val styles = SystemBezelStyle.entries.filter {
                    it != SystemBezelStyle.CUSTOM || overlayProfile.customBezelPath.isNotBlank()
                }
                items(styles, key = { "bez_${activeTab.name}_${it.key}" }) { style ->
                    val selected = style == activeBezelStyle
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) colors.greenDim else colors.surface2)
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) colors.green else colors.line,
                                shape = RoundedCornerShape(12.dp),
                            )
                            .clickable {
                                if (style != SystemBezelStyle.NONE && !NeogeoPrefs.autoSkinBezelOrientationState.value) {
                                    NeogeoPrefs.setConsoleSkinEnabled(false)
                                }
                                NeogeoPrefs.updateOverlayProfile(activeTab) {
                                    it.copy(bezelStyle = style.key)
                                }
                            }
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            BezelMiniPreview(
                                system = activeTab,
                                style = style,
                                customPath = overlayProfile.customBezelPath,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f),
                            )
                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(colors.green),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = null, tint = Color(0xFF05060A), modifier = Modifier.size(13.dp))
                                }
                            }
                        }
                        Text(
                            text = stringResource(style.labelRes),
                            color = if (selected) colors.green else colors.text,
                            fontFamily = Manrope,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
