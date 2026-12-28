package com.stormneogeo.emulator.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import android.view.ViewTreeObserver
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Slider
import androidx.compose.material.SliderDefaults
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormneogeo.emulator.R
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import com.stormneogeo.emulator.model.ConsoleSystem
import com.stormneogeo.emulator.ui.theme.AppThemeManager
import com.stormneogeo.emulator.ui.theme.Manrope
import com.stormneogeo.emulator.ui.theme.SpaceGrotesk
import com.stormneogeo.emulator.ui.theme.WatermelonMono
import com.stormneogeo.emulator.ui.theme.findComponentActivity
import com.stormneogeo.emulator.ui.theme.watermelon
import androidx.compose.foundation.layout.navigationBars

@Composable
fun WatermelonSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = watermelon
    val trackColor by animateColorAsState(
        targetValue = if (checked) colors.green else colors.switchOff,
        animationSpec = tween(180),
        label = "switch_track",
    )
    val knobOffset by animateDpAsState(
        targetValue = if (checked) 19.dp else 0.dp,
        animationSpec = tween(180),
        label = "switch_knob",
    )
    Box(
        modifier = modifier
            .size(width = 44.dp, height = 25.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(trackColor)
            .let {
                if (onCheckedChange != null && enabled) {
                    it.clickable { onCheckedChange(!checked) }
                } else {
                    it
                }
            }
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = knobOffset)
                .size(19.dp)
                .shadow(2.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

@Composable
fun WatermelonSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = watermelon
    Text(
        text = text.uppercase(),
        color = colors.text3,
        fontFamily = WatermelonMono,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        modifier = modifier.padding(start = 2.dp, top = 20.dp, bottom = 9.dp),
    )
}

@Composable
fun StormSettingsSectionHeader(
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = watermelon
    Text(
        text = text,
        color = colors.accent,
        fontFamily = SpaceGrotesk,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.4.sp,
        modifier = modifier.padding(start = 2.dp, top = 20.dp, bottom = 9.dp),
    )
}

@Composable
fun WatermelonCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = watermelon
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(colors.surface)
            .border(1.dp, colors.line, RoundedCornerShape(15.dp)),
        content = content,
    )
}

@Composable
fun WatermelonRowSeparator() {
    val colors = watermelon
    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
}

data class GamepadHint(val button: String?, val label: String)

@Composable
fun GamepadHintsFooter(
    hints: List<GamepadHint>,
    modifier: Modifier = Modifier,
    showTopBorder: Boolean = true,
) {
    val colors = watermelon
    Column(modifier = modifier.fillMaxWidth()) {
        if (showTopBorder) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            hints.forEach { hint ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (hint.button == null) {
                        Icon(
                            imageVector = Icons.Filled.SportsEsports,
                            contentDescription = null,
                            tint = colors.text3,
                            modifier = Modifier.size(15.dp),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(17.dp)
                                .border(1.5.dp, colors.text3, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = hint.button,
                                color = colors.text3,
                                fontSize = 9.sp,
                                lineHeight = 9.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Text(
                        text = hint.label,
                        color = colors.text3,
                        fontFamily = WatermelonMono,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).padding(start = 6.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun stormTopSystemBarInsets(): WindowInsets =
    WindowInsets.statusBarsIgnoringVisibility
        .union(WindowInsets.statusBars)
        .union(WindowInsets.displayCutout.only(WindowInsetsSides.Top))

@Composable
fun stormBottomSystemBarInsets(): WindowInsets = WindowInsets.navigationBars.union(WindowInsets.displayCutout.only(WindowInsetsSides.Bottom))

@Composable
fun stormHorizontalSafeInsets(): WindowInsets =
    WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)

@Composable
fun stormAllSystemBarsInsets(): WindowInsets =
    stormTopSystemBarInsets()
        .union(stormBottomSystemBarInsets())
        .union(stormHorizontalSafeInsets())

fun Modifier.stormTopSystemBarPadding(): Modifier = composed {
    this.windowInsetsPadding(stormTopSystemBarInsets())
}

fun Modifier.stormBottomSystemBarPadding(): Modifier = composed {
    this.windowInsetsPadding(stormBottomSystemBarInsets())
}

fun Modifier.stormHorizontalSafePadding(): Modifier = composed {
    this.windowInsetsPadding(stormHorizontalSafeInsets())
}

fun Modifier.stormAllSystemBarsPadding(): Modifier = composed {
    this.windowInsetsPadding(stormAllSystemBarsInsets())
}

val StormBackButtonSize: Dp = 42.dp
val StormBackButtonLandscapeSize: Dp = 38.dp
val StormBackButtonIconSize: Dp = 20.dp
val StormBackButtonLandscapeIconSize: Dp = 19.dp
val StormBackButtonTopPadding: Dp = 5.dp
val StormBackButtonBottomPadding: Dp = 5.dp
val StormModalBackBarReservedHeight: Dp = StormBackButtonSize + StormBackButtonBottomPadding + 6.dp
val StormModalBackBarLandscapeReservedHeight: Dp = StormBackButtonLandscapeSize + StormBackButtonBottomPadding + 6.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StormDialogImmersiveEffect(onBack: (() -> Unit)? = null) {
    StormDialogGamepadInputEffect(onBack = onBack)
    val view = LocalView.current
    val context = LocalContext.current
    val dialogWindow = (view.parent as? DialogWindowProvider)?.window
    val hostActivity = remember(context) { context.findComponentActivity() }
    val applyNow = {
        if (dialogWindow != null) {
            AppThemeManager.applyDialogImmersiveFullscreen(dialogWindow)
        } else {
            AppThemeManager.applyViewImmersiveFullscreen(view)
        }
    }

    SideEffect { applyNow() }

    val imeVisible = WindowInsets.isImeVisible
    LaunchedEffect(imeVisible, dialogWindow, view) {
        if (!imeVisible) {
            applyNow()
            (dialogWindow?.decorView ?: view).post { applyNow() }
        }
    }

    DisposableEffect(view, dialogWindow, hostActivity) {
        val decor = dialogWindow?.decorView ?: view
        val runnable = Runnable { applyNow() }
        val focusListener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (hasFocus) {
                runnable.run()
                decor.post(runnable)
            }
        }
        runnable.run()
        decor.post(runnable)
        decor.postDelayed(runnable, 50L)
        decor.postDelayed(runnable, 180L)
        decor.viewTreeObserver.addOnWindowFocusChangeListener(focusListener)
        onDispose {
            decor.removeCallbacks(runnable)
            if (decor.viewTreeObserver.isAlive) {
                decor.viewTreeObserver.removeOnWindowFocusChangeListener(focusListener)
            }
            hostActivity?.let { activity ->
                AppThemeManager.applyImmersiveFullscreen(activity)
                activity.window?.decorView?.post {
                    AppThemeManager.applyImmersiveFullscreen(activity)
                }
            }
        }
    }
}

@Composable
fun StormPopupImmersiveEffect() {
    val view = LocalView.current
    val context = LocalContext.current
    val hostActivity = remember(context) { context.findComponentActivity() }

    SideEffect { AppThemeManager.applyViewImmersiveFullscreen(view) }

    DisposableEffect(view, hostActivity) {
        val runnable = Runnable { AppThemeManager.applyViewImmersiveFullscreen(view) }
        runnable.run()
        view.post(runnable)
        onDispose {
            view.removeCallbacks(runnable)
            hostActivity?.let { activity ->
                AppThemeManager.applyImmersiveFullscreen(activity)
                activity.window?.decorView?.post {
                    AppThemeManager.applyImmersiveFullscreen(activity)
                }
            }
        }
    }
}

@Composable
fun UnifiedBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = Dp.Unspecified,
    iconSize: Dp = Dp.Unspecified,
) {
    val colors = watermelon
    val cfg = LocalConfiguration.current
    val isLandscape = cfg.screenWidthDp > cfg.screenHeightDp
    val resolvedSize = if (size != Dp.Unspecified) size else if (isLandscape) StormBackButtonLandscapeSize else StormBackButtonSize
    val resolvedIconSize = if (iconSize != Dp.Unspecified) iconSize else if (isLandscape) StormBackButtonLandscapeIconSize else StormBackButtonIconSize
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(resolvedSize)
            .clip(CircleShape)
            .background(colors.surface2)
            .border(1.5.dp, colors.green, CircleShape)
            .stormTvFocusRing(interactionSource, shape = CircleShape)
            .bouncingClickable(interactionSource = interactionSource, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.back),
            tint = colors.text,
            modifier = Modifier.size(resolvedIconSize),
        )
    }
}

@Composable
fun StormBottomBackBar(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backgroundColor: Color = watermelon.bg,
    showDivider: Boolean = false,
    applyNavigationBarPadding: Boolean = true,
    size: Dp = Dp.Unspecified,
    iconSize: Dp = Dp.Unspecified,
) {
    Column(modifier = modifier.fillMaxWidth().background(backgroundColor)) {
        if (showDivider) {
            WatermelonRowSeparator()
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .stormHorizontalSafePadding()
                .let { if (applyNavigationBarPadding) it.stormBottomSystemBarPadding() else it }
                .padding(top = StormBackButtonTopPadding, bottom = StormBackButtonBottomPadding),
            contentAlignment = Alignment.Center,
        ) {
            UnifiedBackButton(onClick = onBack, size = size, iconSize = iconSize)
        }
    }
}

@Composable
fun StormModalDialog(
    onDismissRequest: () -> Unit,
    showBottomBackButton: Boolean = true,
    maxWidth: Dp = 560.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = watermelon
    val cfg = LocalConfiguration.current
    val isLandscape = cfg.screenWidthDp > cfg.screenHeightDp
    val reservedBottom = if (showBottomBackButton) {
        if (isLandscape) StormModalBackBarLandscapeReservedHeight else StormModalBackBarReservedHeight
    } else {
        StormBackButtonBottomPadding
    }
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        StormDialogImmersiveEffect()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (colors.isDark) 0.72f else 0.54f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismissRequest,
                ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .stormTopSystemBarPadding()
                    .stormHorizontalSafePadding()
                    .padding(
                        start = if (isLandscape) 12.dp else 16.dp,
                        end = if (isLandscape) 12.dp else 16.dp,
                        top = if (isLandscape) 4.dp else 10.dp,
                        bottom = reservedBottom,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(max = maxWidth)
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                    contentAlignment = Alignment.Center,
                    content = content,
                )
            }
            if (showBottomBackButton) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .stormHorizontalSafePadding()
                        .padding(bottom = StormBackButtonBottomPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    UnifiedBackButton(onClick = onDismissRequest)
                }
            }
        }
    }
}

fun Modifier.bouncingClickable(
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    hapticType: HapticFeedbackType = HapticFeedbackType.TextHandleMove,
    onClick: () -> Unit,
): Modifier = composed {
    val haptic = LocalHapticFeedback.current
    val currentInteractionSource = interactionSource ?: remember { MutableInteractionSource() }
    val isPressed by currentInteractionSource.collectIsPressedAsState()
    val isFocused by currentInteractionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.93f else if (isFocused) 1.02f else 1f,
        animationSpec = spring(
            stiffness = Spring.StiffnessMedium,
            dampingRatio = Spring.DampingRatioMediumBouncy,
        ),
        label = "bouncing_scale",
    )

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = currentInteractionSource,
            indication = null,
            enabled = enabled,
            onClick = {
                haptic.performHapticFeedback(hapticType)
                onClick()
            },
        )
}

data class StormChoiceOption(
    val title: String,
    val subtitle: String? = null,
    val enabled: Boolean = true,
    val swatchColor: Color? = null,
)

@Composable
fun StormPreferenceCardRow(
    title: String,
    summary: String? = null,
    valuePill: String? = null,
    leadingIcon: ImageVector? = null,
    accentBorder: Color? = null,
    enabled: Boolean = true,
    showChevron: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = watermelon
    val borderCol = accentBorder ?: colors.line
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .alpha(if (enabled) 1f else 0.48f)
            .clip(RoundedCornerShape(13.dp))
            .background(colors.surface2)
            .border(1.dp, borderCol, RoundedCornerShape(13.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
    ) {
        if (leadingIcon != null) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(colors.surface3)
                    .border(1.dp, colors.line, RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = colors.green,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.text,
                fontFamily = SpaceGrotesk,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (!summary.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = summary,
                    color = colors.text2,
                    fontSize = 12.5.sp,
                )
            }
        }
        if (!valuePill.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.greenDim)
                    .border(1.dp, colors.green.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = valuePill,
                    color = colors.green,
                    fontFamily = WatermelonMono,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (showChevron) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = colors.text2,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
fun StormSettingsChoiceDialog(
    title: String,
    subtitle: String? = null,
    icon: ImageVector = Icons.Filled.Tune,
    options: List<StormChoiceOption>,
    selectedIndex: Int,
    dismissOnSelect: Boolean = true,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = watermelon
    StormDsDialogScaffold(
        onDismiss = onDismiss,
        title = title,
        subtitle = subtitle,
        icon = icon,
        maxWidth = 760.dp,
    ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEachIndexed { idx, opt ->
                val selected = idx == selectedIndex
                val shape = RoundedCornerShape(12.dp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 46.dp)
                        .alpha(if (opt.enabled) 1f else 0.45f)
                        .clip(shape)
                        .background(if (selected) colors.greenDim else colors.surface2)
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) colors.green.copy(alpha = 0.75f) else colors.line,
                            shape = shape,
                        )
                        .clickable(enabled = opt.enabled) {
                            onSelect(idx)
                            if (dismissOnSelect) onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    if (opt.swatchColor != null) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(opt.swatchColor)
                                .border(1.dp, colors.line, CircleShape),
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = opt.title,
                            color = colors.text,
                            fontFamily = SpaceGrotesk,
                            fontSize = 14.sp,
                            lineHeight = 19.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            softWrap = true,
                        )
                        if (!opt.subtitle.isNullOrBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = opt.subtitle,
                                color = colors.text2,
                                fontSize = 11.5.sp,
                            )
                        }
                    }
                    if (selected) {
                        Spacer(Modifier.width(10.dp))
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = colors.green,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StormDsSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val colors = watermelon
    val trackColor by animateColorAsState(
        targetValue = if (checked) colors.green.copy(alpha = 0.45f) else colors.switchOff,
        animationSpec = tween(180),
        label = "ds_switch_track",
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) colors.green else colors.text3,
        animationSpec = tween(180),
        label = "ds_switch_thumb",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 0.dp,
        animationSpec = tween(180),
        label = "ds_switch_offset",
    )
    Box(
        modifier = modifier
            .size(width = 44.dp, height = 22.dp)
            .alpha(if (enabled) 1f else 0.38f)
            .let { base ->
                if (onCheckedChange != null && enabled) {
                    base.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onCheckedChange(!checked) }
                } else {
                    base
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(trackColor),
        )
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(22.dp)
                .shadow(2.dp, CircleShape)
                .clip(CircleShape)
                .background(thumbColor),
        )
    }
}

@Composable
fun StormDsPreferenceCategory(
    title: String,
    modifier: Modifier = Modifier,
) {
    val colors = watermelon
    Text(
        text = title.uppercase(),
        color = colors.green,
        fontFamily = SpaceGrotesk,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.0.sp,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp),
    )
}

fun settingsCategoryAccent(icon: ImageVector): Color = when (icon) {
    Icons.Filled.Memory, Icons.Filled.Speed -> Color(0xFF3B82F6)
    Icons.Filled.Videocam, Icons.Filled.Tv, Icons.Filled.GridView, Icons.Filled.Visibility,
    Icons.Filled.AspectRatio, Icons.Filled.Image, Icons.Filled.AutoFixHigh, Icons.Filled.AutoAwesome -> Color(0xFF06B6D4)
    Icons.Filled.GraphicEq -> Color(0xFFA855F7)
    Icons.Filled.Gamepad, Icons.Filled.Devices, Icons.Filled.SportsEsports -> Color(0xFF10B981)
    Icons.Filled.EmojiEvents -> Color(0xFFF59E0B)
    Icons.Filled.Cable -> Color(0xFF6366F1)
    Icons.Filled.Folder, Icons.Filled.CreateNewFolder, Icons.Filled.Storage -> Color(0xFFF97316)
    Icons.Filled.Description, Icons.Filled.Save -> Color(0xFF14B8A6)
    Icons.Filled.Settings, Icons.Filled.Palette, Icons.Filled.Language, Icons.Filled.Restore -> Color(0xFFEC4899)
    Icons.Filled.Info, Icons.Filled.Refresh, Icons.Filled.ContentCopy, Icons.Filled.LibraryBooks,
    Icons.Filled.SystemUpdate -> Color(0xFF38BDF8)
    else -> Color(0xFF38BDF8)
}

@Composable
fun StormSettingsIconBadge(
    icon: ImageVector,
    accent: Color = settingsCategoryAccent(icon),
    size: Dp = 38.dp,
    iconSize: Dp = 20.dp,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(11.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.28f), accent.copy(alpha = 0.14f))))
            .border(1.dp, accent.copy(alpha = 0.55f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = lerp(accent, Color.White, 0.22f),
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
fun StormDsPreferenceCard(
    title: String,
    summary: String? = null,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    enabled: Boolean = true,
    horizontalPadding: Dp = 16.dp,
    hintTitle: String = title,
    hintText: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = watermelon
    val shape = RoundedCornerShape(13.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val bgColor = if (isFocused || isPressed) colors.surface3 else colors.surface2
    val borderWidth = if (isFocused) 2.dp else 1.dp
    val borderColor = if (isFocused) colors.green else colors.line
    val contentAlpha = if (enabled) 1f else 0.38f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .clip(shape)
                .background(bgColor)
                .border(borderWidth, borderColor, shape)
                .let { base ->
                    if (onClick != null) {
                        base.clickable(
                            interactionSource = interactionSource,
                            indication = LocalIndication.current,
                            enabled = enabled,
                            onClick = onClick,
                        )
                    } else {
                        base
                    }
                }
                .padding(start = 15.dp, end = 12.dp, top = 11.dp, bottom = 11.dp)
                .alpha(contentAlpha),
        ) {
            if (icon != null) {
                StormSettingsIconBadge(
                    icon = icon,
                    accent = iconTint ?: settingsCategoryAccent(icon),
                )
                Spacer(Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = colors.text,
                    fontFamily = SpaceGrotesk,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (!summary.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = summary,
                        color = colors.text2,
                        fontFamily = Manrope,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            val resolvedHint = hintText?.takeIf { it.isNotBlank() } ?: summary?.takeIf { it.isNotBlank() }
            if (resolvedHint != null) {
                Spacer(Modifier.width(6.dp))
                StormHintTrigger(
                    title = hintTitle,
                    message = resolvedHint,
                )
            }
            if (trailing != null) {
                Spacer(Modifier.width(8.dp))
                trailing()
            }
        }
    }
}

@Composable
fun StormDsSwitchPreferenceCard(
    title: String,
    summary: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    horizontalPadding: Dp = 16.dp,
    hintTitle: String = title,
    hintText: String? = null,
) {
    StormDsPreferenceCard(
        title = title,
        summary = summary,
        icon = icon,
        enabled = enabled,
        horizontalPadding = horizontalPadding,
        hintTitle = hintTitle,
        hintText = hintText,
        onClick = { onCheckedChange(!checked) },
        trailing = {
            StormDsSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
            )
        },
    )
}

@Composable
fun StormDsSeekBarPreferenceCard(
    title: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChangeFinished: (Float) -> Unit,
    formatValue: (Float) -> String = { it.toInt().toString() },
    steps: Int = 0,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    horizontalPadding: Dp = 16.dp,
    summary: String? = null,
    hintTitle: String = title,
    hintText: String? = null,
) {
    val colors = watermelon
    var showDialog by remember { mutableStateOf(false) }
    var inlineSliderValue by remember(value) {
        mutableFloatStateOf(value.coerceIn(valueRange.start, valueRange.endInclusive))
    }
    val shape = RoundedCornerShape(13.dp)
    val contentAlpha = if (enabled) 1f else 0.38f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 4.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.surface2)
                .border(1.dp, colors.line, shape)
                .padding(start = 15.dp, end = 12.dp, top = 11.dp, bottom = 9.dp)
                .alpha(contentAlpha),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled) { showDialog = true },
            ) {
                if (icon != null) {
                    StormSettingsIconBadge(
                        icon = icon,
                        accent = settingsCategoryAccent(icon),
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = colors.text,
                        fontFamily = Manrope,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (!summary.isNullOrBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = summary,
                            color = colors.text2,
                            fontFamily = Manrope,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                val resolvedSeekHint = hintText?.takeIf { it.isNotBlank() } ?: summary?.takeIf { it.isNotBlank() }
                if (resolvedSeekHint != null) {
                    Spacer(Modifier.width(6.dp))
                    StormHintTrigger(
                        title = hintTitle,
                        message = resolvedSeekHint,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
            ) {
                Slider(
                    value = inlineSliderValue,
                    onValueChange = { inlineSliderValue = it },
                    onValueChangeFinished = {
                        if (enabled) onValueChangeFinished(inlineSliderValue)
                    },
                    valueRange = valueRange,
                    steps = steps,
                    enabled = enabled,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.green,
                        activeTrackColor = colors.green,
                        inactiveTrackColor = colors.switchOff,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = formatValue(inlineSliderValue),
                    color = colors.text2,
                    fontFamily = WatermelonMono,
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
        }
    }

    if (showDialog) {
        var sliderValue by remember(value) {
            mutableFloatStateOf(value.coerceIn(valueRange.start, valueRange.endInclusive))
        }
        val onAccentColor = if (colors.green.luminance() > 0.5f) Color(0xFF0A0A0F) else Color.White
        StormDsDialogScaffold(
            onDismiss = { showDialog = false },
            title = title,
            subtitle = valueText,
            icon = icon ?: Icons.Filled.Tune,
            maxWidth = 400.dp,
            fillHeight = false,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1f)
                val stepDelta = if (steps > 0) span / (steps + 1).toFloat() else (span / 20f).coerceAtLeast(1f)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surface2)
                            .border(1.dp, colors.line, RoundedCornerShape(12.dp))
                            .clickable {
                                sliderValue = (sliderValue - stepDelta).coerceIn(valueRange.start, valueRange.endInclusive)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "-",
                            color = colors.text,
                            fontFamily = SpaceGrotesk,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = formatValue(sliderValue),
                        color = colors.green,
                        fontFamily = SpaceGrotesk,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(min = 84.dp),
                    )
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surface2)
                            .border(1.dp, colors.line, RoundedCornerShape(12.dp))
                            .clickable {
                                sliderValue = (sliderValue + stepDelta).coerceIn(valueRange.start, valueRange.endInclusive)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "+",
                            color = colors.text,
                            fontFamily = SpaceGrotesk,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Slider(
                    value = sliderValue,
                    onValueChange = { sliderValue = it },
                    valueRange = valueRange,
                    steps = steps,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.green,
                        activeTrackColor = colors.green,
                        inactiveTrackColor = colors.line,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.green)
                        .clickable {
                            inlineSliderValue = sliderValue
                            onValueChangeFinished(sliderValue)
                            showDialog = false
                        }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.ok),
                        color = onAccentColor,
                        fontFamily = SpaceGrotesk,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
fun StormDsDialogScaffold(
    onDismiss: () -> Unit,
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    maxWidth: Dp = 760.dp,
    maxHeightFraction: Float = 0.85f,
    fillHeight: Boolean = true,
    showBottomBackButton: Boolean = true,
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = watermelon
    val cfg = LocalConfiguration.current
    val screenHeightDp = cfg.screenHeightDp
    val isLandscape = cfg.screenWidthDp > cfg.screenHeightDp
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        StormDialogImmersiveEffect(onBack = onDismiss)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (colors.isDark) 0.82f else 0.65f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = if (isLandscape || fillHeight) Alignment.BottomCenter else Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .widthIn(max = maxWidth)
                    .fillMaxWidth()
                    .then(if (isLandscape) Modifier.fillMaxHeight() else Modifier)
                    .navigationBarsPadding()
                    .stormTopSystemBarPadding()
                    .stormHorizontalSafePadding()
                    .padding(
                        top = if (isLandscape) 4.dp else 0.dp,
                        bottom = StormBackButtonBottomPadding,
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                val cardHeightModifier = when {
                    isLandscape -> Modifier.fillMaxHeight()
                    fillHeight -> Modifier.fillMaxHeight(maxHeightFraction)
                    else -> Modifier.heightIn(max = (screenHeightDp * maxHeightFraction).dp)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = isLandscape)
                        .then(cardHeightModifier)
                        .padding(
                            start = if (isLandscape) 10.dp else 14.dp,
                            end = if (isLandscape) 10.dp else 14.dp,
                            top = if (isLandscape) 4.dp else 10.dp,
                            bottom = if (isLandscape) 5.dp else 6.dp,
                        )
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.surface)
                        .border(1.2.dp, colors.line, RoundedCornerShape(20.dp)),
                ) {
                    Column(modifier = if (isLandscape || fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = if (isLandscape) 8.dp else 12.dp,
                                    bottom = if (isLandscape) 8.dp else 10.dp,
                                ),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surface2)
                                    .border(1.dp, colors.line, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = icon ?: Icons.Filled.Tune,
                                    contentDescription = null,
                                    tint = iconTint ?: colors.green,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    color = colors.text,
                                    fontFamily = SpaceGrotesk,
                                    fontSize = 16.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    softWrap = true,
                                )
                                if (!subtitle.isNullOrBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = subtitle,
                                        color = colors.text2,
                                        fontFamily = SpaceGrotesk,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        softWrap = true,
                                    )
                                }
                            }
                            if (headerAction != null) {
                                Spacer(Modifier.width(8.dp))
                                headerAction()
                            }
                        }

                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(colors.line),
                        )

                        content()
                    }
                }

                if (showBottomBackButton) {
                    UnifiedBackButton(onClick = onDismiss)
                }
            }
        }
    }
}

@Composable
fun StormDsCompactConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    title: String,
    message: String,
    subtitle: String? = null,
    icon: ImageVector = Icons.Filled.Tune,
    iconTint: Color? = null,
    cancelLabel: String = stringResource(R.string.cancel),
    confirmLabel: String = stringResource(R.string.confirm),
    confirmColor: Color? = null,
    confirmTextColor: Color = Color.White,
    maxWidth: Dp = 350.dp,
    extraContent: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val colors = watermelon
    val accentTint = iconTint ?: colors.red
    val confirmBg = confirmColor ?: colors.red
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        StormDialogImmersiveEffect()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (colors.isDark) 0.68f else 0.55f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .padding(24.dp)
                    .widthIn(max = maxWidth)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.line, RoundedCornerShape(20.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 16.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentTint,
                    modifier = Modifier.size(34.dp),
                )
                Text(
                    text = title,
                    color = colors.text,
                    fontFamily = Manrope,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 10.dp),
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = colors.text2,
                        fontFamily = SpaceGrotesk,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Text(
                    text = message,
                    color = colors.text3,
                    fontFamily = Manrope,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 6.dp),
                )
                if (extraContent != null) {
                    Spacer(Modifier.height(10.dp))
                    extraContent()
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surface2)
                            .border(1.dp, colors.line, RoundedCornerShape(12.dp))
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = cancelLabel,
                            color = colors.text,
                            fontFamily = SpaceGrotesk,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(9.dp))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(confirmBg)
                            .clickable(onClick = onConfirm),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = confirmLabel,
                            color = confirmTextColor,
                            fontFamily = SpaceGrotesk,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

val POKEMINI_PALETTE_RES_IDS: List<Int> = listOf(
    R.string.pm_palette_0,
    R.string.pm_palette_1,
    R.string.pm_palette_2,
    R.string.pm_palette_3,
    R.string.pm_palette_4,
    R.string.pm_palette_5,
    R.string.pm_palette_6,
    R.string.pm_palette_7,
    R.string.pm_palette_8,
    R.string.pm_palette_9,
    R.string.pm_palette_10,
    R.string.pm_palette_11,
    R.string.pm_palette_12,
    R.string.pm_palette_13,
)


fun platformIconRes(system: ConsoleSystem?): Int = when (system) {
    null -> R.drawable.ic_plat_all
    ConsoleSystem.NEOGEO_MVS -> R.drawable.ic_plat_neogeo_mvs
    ConsoleSystem.NEOGEO_AES -> R.drawable.ic_plat_neogeo_aes
    ConsoleSystem.NEOGEO_X -> R.drawable.ic_plat_neogeo_x
    ConsoleSystem.NEOGEO_CD -> R.drawable.ic_plat_neogeo_cd
    ConsoleSystem.NGP -> R.drawable.ic_plat_ngp
    ConsoleSystem.NGPC -> R.drawable.ic_plat_ngpc
}

data class StormDropdownItem<T>(
    val value: T,
    val label: String,
    val iconRes: Int = 0,
    val badge: String? = null,
    val iconVector: ImageVector? = null,
)

@Composable
fun <T> StormIconDropdown(
    items: List<StormDropdownItem<T>>,
    selectedValue: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    iconOnlyTrigger: Boolean = false,
) {
    val colors = watermelon
    var expanded by remember { mutableStateOf(false) }
    val selectedItem = items.firstOrNull { it.value == selectedValue } ?: items.firstOrNull() ?: return

    Box(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (iconOnlyTrigger) Arrangement.Center else Arrangement.Start,
            modifier = Modifier
                .fillMaxWidth()
                .height(if (iconOnlyTrigger) 40.dp else if (compact) 36.dp else 42.dp)
                .clip(RoundedCornerShape(if (compact) 10.dp else 12.dp))
                .background(colors.surface2)
                .border(1.dp, if (expanded) colors.green else colors.line, RoundedCornerShape(if (compact) 10.dp else 12.dp))
                .clickable { expanded = true }
                .padding(horizontal = if (iconOnlyTrigger) 8.dp else 10.dp),
        ) {
            if (iconOnlyTrigger) {
                if (selectedItem.iconRes != 0) {
                    Image(
                        painter = painterResource(id = selectedItem.iconRes),
                        contentDescription = selectedItem.label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(24.dp),
                    )
                } else if (selectedItem.iconVector != null) {
                    Icon(
                        imageVector = selectedItem.iconVector,
                        contentDescription = selectedItem.label,
                        tint = colors.green,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = colors.green,
                    modifier = Modifier.size(16.dp),
                )
            } else {
                if (selectedItem.iconRes != 0) {
                    Image(
                        painter = painterResource(id = selectedItem.iconRes),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(if (compact) 20.dp else 24.dp),
                    )
                } else if (selectedItem.iconVector != null) {
                    Icon(
                        imageVector = selectedItem.iconVector,
                        contentDescription = null,
                        tint = colors.green,
                        modifier = Modifier.size(if (compact) 18.dp else 20.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = selectedItem.label,
                    color = colors.text,
                    fontFamily = SpaceGrotesk,
                    fontSize = if (compact) 11.5.sp else 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (!selectedItem.badge.isNullOrBlank()) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.greenDim)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = selectedItem.badge,
                            color = colors.green,
                            fontFamily = WatermelonMono,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                    tint = colors.green,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .background(colors.surface)
                .widthIn(min = 220.dp, max = 360.dp),
        ) {
            StormPopupImmersiveEffect()
            items.forEach { item ->
                val isSel = item.value == selectedValue
                DropdownMenuItem(
                    onClick = {
                        expanded = false
                        onSelect(item.value)
                    },
                    modifier = Modifier.background(if (isSel) colors.greenDim else colors.surface),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (item.iconRes != 0) {
                            Image(
                                painter = painterResource(id = item.iconRes),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(22.dp),
                            )
                        } else if (item.iconVector != null) {
                            Icon(
                                imageVector = item.iconVector,
                                contentDescription = null,
                                tint = if (isSel) colors.green else colors.text2,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = item.label,
                            color = if (isSel) colors.green else colors.text,
                            fontFamily = SpaceGrotesk,
                            fontSize = 12.5.sp,
                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (!item.badge.isNullOrBlank()) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = item.badge,
                                color = colors.text2,
                                fontFamily = WatermelonMono,
                                fontSize = 10.5.sp,
                            )
                        }
                        if (isSel) {
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = colors.green,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StormPlatformDropdown(
    selectedSystem: ConsoleSystem,
    onSelectSystem: (ConsoleSystem) -> Unit,
    modifier: Modifier = Modifier,
    systems: List<ConsoleSystem> = ConsoleSystem.entries,
    compact: Boolean = false,
) {
    val items = remember(systems) {
        systems.map { sys ->
            StormDropdownItem(
                value = sys,
                label = sys.label,
                iconRes = platformIconRes(sys),
            )
        }
    }
    StormIconDropdown(
        items = items,
        selectedValue = selectedSystem,
        onSelect = onSelectSystem,
        modifier = modifier,
        compact = compact,
    )
}

val STORM_REWIND_SPEED_OPTIONS = listOf(0.5f, 1.0f, 2.0f, 3.0f, 4.0f)
val STORM_FAST_FORWARD_SPEED_OPTIONS = listOf(0.5f, 1.0f, 2.0f, 3.0f, 4.0f, 5.0f, 6.0f, 16.0f)

fun formatRewindSpeedLabel(speed: Float): String = when {
    speed <= 0.75f -> "0.5x"
    speed <= 1.5f -> "1x"
    speed <= 2.5f -> "2x"
    speed <= 3.5f -> "3x"
    else -> "4x"
}

fun formatFastForwardSpeedLabel(speed: Float): String = when {
    speed <= 0.01f -> "MAX"
    speed <= 0.75f -> "0.5x"
    speed <= 1.25f -> "1x"
    speed <= 2.5f -> "2x"
    speed <= 3.5f -> "3x"
    speed <= 4.5f -> "4x"
    speed <= 5.5f -> "5x"
    speed <= 6.5f -> "6x"
    else -> "MAX"
}

@Composable
fun StormCircularSpeedRadialWheel(
    title: String,
    hint: String,
    options: List<Float>,
    currentSpeed: Float,
    accent: Color,
    formatLabel: (Float) -> String,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = watermelon
    val density = LocalDensity.current
    val wheelSizeDp = 256.dp
    val nodeSizeDp = if (options.size >= 8) 46.dp else 52.dp
    val hubSizeDp = 88.dp
    val ringRadiusPx = with(density) { 88.dp.toPx() }
    val nodeHalfPx = with(density) { (nodeSizeDp * 0.5f).toPx() }
    val centerPx = with(density) { (wheelSizeDp * 0.5f).toPx() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        StormDialogImmersiveEffect()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.62f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .padding(20.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Box(
                    modifier = Modifier.size(wheelSizeDp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val c = Offset(size.width * 0.5f, size.height * 0.5f)
                        drawCircle(
                            color = colors.surface.copy(alpha = 0.92f),
                            radius = ringRadiusPx + nodeHalfPx * 0.72f,
                            center = c,
                        )
                        drawCircle(
                            color = accent.copy(alpha = 0.36f),
                            radius = ringRadiusPx,
                            center = c,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                        drawCircle(
                            color = colors.line,
                            radius = ringRadiusPx + nodeHalfPx * 0.72f,
                            center = c,
                            style = Stroke(width = 1.2.dp.toPx()),
                        )
                    }

                    // Center Hub
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .size(hubSizeDp)
                            .clip(CircleShape)
                            .background(colors.surface2)
                            .border(1.5.dp, accent.copy(alpha = 0.75f), CircleShape)
                            .padding(6.dp),
                    ) {
                        Text(
                            text = formatLabel(currentSpeed),
                            color = accent,
                            fontFamily = WatermelonMono,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                        )
                        Text(
                            text = title,
                            color = colors.text2,
                            fontFamily = SpaceGrotesk,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    // Circular Radial Nodes
                    val count = options.size.coerceAtLeast(1)
                    options.forEachIndexed { idx, spd ->
                        val angleRad = (-PI * 0.5) + (2.0 * PI * idx / count)
                        val cx = centerPx + (ringRadiusPx * cos(angleRad)).toFloat()
                        val cy = centerPx + (ringRadiusPx * sin(angleRad)).toFloat()
                        val selected = abs(currentSpeed - spd) < 0.25f
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .offset {
                                    IntOffset(
                                        (cx - nodeHalfPx).roundToInt(),
                                        (cy - nodeHalfPx).roundToInt(),
                                    )
                                }
                                .size(nodeSizeDp)
                                .clip(CircleShape)
                                .background(if (selected) accent else colors.surface2)
                                .border(
                                    width = if (selected) 2.dp else 1.2.dp,
                                    color = if (selected) Color.White.copy(alpha = 0.85f) else accent.copy(alpha = 0.45f),
                                    shape = CircleShape,
                                )
                                .bouncingClickable {
                                    onSelectSpeed(spd)
                                    onDismiss()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = formatLabel(spd),
                                color = if (selected) Color(0xFF05060A) else colors.text,
                                fontFamily = WatermelonMono,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surface.copy(alpha = 0.92f))
                        .border(1.dp, colors.line, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = hint,
                        color = colors.text2,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
fun StormRewindRadialMenu(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    StormCircularSpeedRadialWheel(
        title = stringResource(R.string.sys_rewind_speed),
        hint = stringResource(R.string.ff_radial_hint),
        options = STORM_REWIND_SPEED_OPTIONS,
        currentSpeed = currentSpeed,
        accent = Color(0xFF00E5FF),
        formatLabel = ::formatRewindSpeedLabel,
        onSelectSpeed = onSelectSpeed,
        onDismiss = onDismiss,
    )
}

@Composable
fun StormFastForwardRadialMenu(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    StormCircularSpeedRadialWheel(
        title = stringResource(R.string.sys_ff_speed),
        hint = stringResource(R.string.ff_radial_hint),
        options = STORM_FAST_FORWARD_SPEED_OPTIONS,
        currentSpeed = currentSpeed,
        accent = Color(0xFFEF4444),
        formatLabel = ::formatFastForwardSpeedLabel,
        onSelectSpeed = onSelectSpeed,
        onDismiss = onDismiss,
    )
}
