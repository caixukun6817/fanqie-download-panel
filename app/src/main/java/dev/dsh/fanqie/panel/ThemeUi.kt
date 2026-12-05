package dev.dsh.fanqie.panel

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button as MaterialButton
import androidx.compose.material3.Card as MaterialCard
import androidx.compose.material3.CardDefaults as MaterialCardDefaults
import androidx.compose.material3.Checkbox as MaterialCheckbox
import androidx.compose.material3.LinearProgressIndicator as MaterialProgress
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton as MaterialOutlinedButton
import androidx.compose.material3.OutlinedTextField as MaterialTextField
import androidx.compose.material3.Surface as MaterialSurface
import androidx.compose.material3.Switch as MaterialSwitch
import androidx.compose.material3.Text as MaterialText
import androidx.compose.material3.darkColorScheme as materialDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.CardDefaults as MiuixCardDefaults
import top.yukonga.miuix.kmp.basic.Checkbox as MiuixCheckbox
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator as MiuixProgress
import top.yukonga.miuix.kmp.basic.Switch as MiuixSwitch
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults as MiuixTextFieldDefaults
import top.yukonga.miuix.kmp.theme.LocalContentColor as MiuixContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme as miuixDarkColorScheme

/** App-owned facade. Only this file chooses a component library. */
private val LocalTheme = staticCompositionLocalOf { "material" }
private val LocalCompactContent = staticCompositionLocalOf { false }

object AppPalette {
    val background: Color
        @Composable @ReadOnlyComposable get() = if (isMiuix()) MiuixTheme.colorScheme.background else MaterialTheme.colorScheme.background
    val surface: Color
        @Composable @ReadOnlyComposable get() = if (isMiuix()) MiuixTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainer
    val surfaceHigh: Color
        @Composable @ReadOnlyComposable get() = if (isMiuix()) MiuixTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerHigh
    val text: Color
        @Composable @ReadOnlyComposable get() = if (isMiuix()) MiuixTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onBackground
    val muted: Color
        @Composable @ReadOnlyComposable get() = if (isMiuix()) MiuixTheme.colorScheme.onSurfaceVariantSummary else MaterialTheme.colorScheme.onSurfaceVariant
    val accent: Color
        @Composable @ReadOnlyComposable get() = if (isMiuix()) MiuixTheme.colorScheme.primary else MaterialTheme.colorScheme.primary
    val onAccent: Color
        @Composable @ReadOnlyComposable get() = if (isMiuix()) MiuixTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimary
    val outline: Color
        @Composable @ReadOnlyComposable get() = if (isMiuix()) MiuixTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant
    val good: Color
        @Composable @ReadOnlyComposable get() = Color(0xFF94D8B5)
    val warning: Color
        @Composable @ReadOnlyComposable get() = Color(0xFFF0CA87)
    val error: Color
        @Composable @ReadOnlyComposable get() = if (isMiuix()) MiuixTheme.colorScheme.error else MaterialTheme.colorScheme.error
}

@Composable
@ReadOnlyComposable
private fun isMiuix() = LocalTheme.current == "miuix"

@Composable
fun ThemeRoot(mode: String, content: @Composable () -> Unit) {
    val normalized = if (mode == "miuix") "miuix" else "material"
    CompositionLocalProvider(LocalTheme provides normalized) {
        if (normalized == "miuix") {
            MiuixTheme(
                colors = miuixDarkColorScheme(
                    primary = Color(0xFFFF8864),
                    onPrimary = Color(0xFF3E1508),
                    primaryVariant = Color(0xFF55352C),
                    onPrimaryVariant = Color(0xFFFFD8CC),
                    primaryContainer = Color(0xFF5D352A),
                    onPrimaryContainer = Color(0xFFFFDBD0),
                    disabledPrimary = Color(0xFF58382F),
                    disabledPrimaryButton = Color(0xFF513A33),
                    disabledOnPrimaryButton = Color(0xFFAD9188),
                    background = Color(0xFF161618),
                    onBackground = Color(0xFFF3EFEE),
                    surface = Color(0xFF161618),
                    onSurface = Color(0xFFF3EFEE),
                    surfaceVariant = Color(0xFF242426),
                    surfaceContainer = Color(0xFF242426),
                    onSurfaceContainer = Color(0xFFF3EFEE),
                    surfaceContainerHigh = Color(0xFF2E2D30),
                    surfaceContainerHighest = Color(0xFF343235),
                    onSurfaceVariantSummary = Color(0xFFC0B8B6),
                    secondaryVariant = Color(0xFF373134),
                    onSecondaryVariant = Color(0xFFF1DDDA),
                    secondaryContainer = Color(0xFF343033),
                    onSecondaryContainer = Color(0xFFBEB4B1),
                    error = Color(0xFFFFB4AB),
                    outline = Color(0xFF4A4141),
                ),
                content = content,
            )
        } else {
            MaterialTheme(
                colorScheme = materialDarkColorScheme(
                    primary = Color(0xFFFFB59C),
                    onPrimary = Color(0xFF5C1904),
                    primaryContainer = Color(0xFF78311A),
                    onPrimaryContainer = Color(0xFFFFDBCF),
                    secondary = Color(0xFFE6BDAF),
                    secondaryContainer = Color(0xFF5D4138),
                    onSecondaryContainer = Color(0xFFFFDBCF),
                    background = Color(0xFF181416),
                    onBackground = Color(0xFFF3E9E7),
                    surface = Color(0xFF181416),
                    onSurface = Color(0xFFF3E9E7),
                    surfaceContainer = Color(0xFF251F21),
                    surfaceContainerHigh = Color(0xFF30292B),
                    onSurfaceVariant = Color(0xFFD3C1BB),
                    outlineVariant = Color(0xFF53433E),
                    error = Color(0xFFFFB4AB),
                ),
                content = content,
            )
        }
    }
}

@Composable
fun AppSurface(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    if (isMiuix()) {
        CompositionLocalProvider(MiuixContentColor provides AppPalette.text) {
            Box(modifier.background(AppPalette.background)) { content() }
        }
    } else {
        MaterialSurface(modifier = modifier, color = AppPalette.background, contentColor = AppPalette.text, content = content)
    }
}

@Composable
fun AppText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    size: TextUnit = 14.sp,
    bold: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
) {
    val weight = if (bold) FontWeight.SemiBold else FontWeight.Normal
    val lineHeight = size * (if (LocalCompactContent.current) 1.25f else 1.5f)
    if (isMiuix()) {
        MiuixText(text = text, modifier = modifier, color = color, fontSize = size,
            fontWeight = weight, lineHeight = lineHeight, maxLines = maxLines,
            overflow = TextOverflow.Ellipsis)
    } else {
        MaterialText(text = text, modifier = modifier, color = color, fontSize = size,
            fontWeight = weight, lineHeight = lineHeight, maxLines = maxLines,
            overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = true,
    compact: Boolean = false,
) {
    val accessibleModifier = if (compact) modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
        else modifier.heightIn(min = 48.dp)
    val compactPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
    val label: @Composable () -> Unit = {
        AppText(text, size = if (compact) 13.sp else 14.sp, bold = true, maxLines = if (compact) 2 else 3)
    }
    if (isMiuix()) {
        MiuixButton(
            onClick = onClick, modifier = accessibleModifier, enabled = enabled,
            minWidth = if (compact) 48.dp else MiuixButtonDefaults.MinWidth,
            minHeight = 48.dp,
            insideMargin = if (compact) compactPadding else MiuixButtonDefaults.InsideMargin,
            colors = if (primary) MiuixButtonDefaults.buttonColorsPrimary() else MiuixButtonDefaults.buttonColors(),
        ) { label() }
    } else if (primary) {
        if (compact) {
            MaterialButton(onClick = onClick, modifier = accessibleModifier, enabled = enabled,
                contentPadding = compactPadding) { label() }
        } else {
            MaterialButton(onClick = onClick, modifier = accessibleModifier, enabled = enabled) { label() }
        }
    } else {
        if (compact) {
            MaterialOutlinedButton(onClick = onClick, modifier = accessibleModifier, enabled = enabled,
                contentPadding = compactPadding) { label() }
        } else {
            MaterialOutlinedButton(onClick = onClick, modifier = accessibleModifier, enabled = enabled) { label() }
        }
    }
}

/** Compact reader entry: one gesture target, themed accent surface, no general-card padding. */
@Composable
fun AppEntry(
    text: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val miuix = isMiuix()
    val accent = AppPalette.accent
    val foreground = AppPalette.onAccent
    val shape = RoundedCornerShape(if (miuix) 16.dp else 24.dp)
    val interactions = remember { MutableInteractionSource() }
    val entryModifier = modifier.sizeIn(minWidth = 72.dp, minHeight = 48.dp)
        .clip(shape)
        .combinedClickable(
            interactionSource = interactions,
            indication = LocalIndication.current,
            role = Role.Button,
            onClickLabel = "打开下载面板",
            onLongClickLabel = "切换下载入口位置",
            onLongClick = onLongClick,
            onClick = onClick,
        )
    val label: @Composable () -> Unit = {
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center) {
            AppText(text, color = foreground, size = 14.sp, bold = true, maxLines = 1)
        }
    }
    if (miuix) {
        MiuixCard(
            modifier = entryModifier,
            cornerRadius = 16.dp,
            colors = MiuixCardDefaults.defaultColors(color = accent, contentColor = foreground),
            onClick = null,
        ) { label() }
    } else {
        MaterialSurface(modifier = entryModifier, shape = shape, color = accent, contentColor = foreground) {
            label()
        }
    }
}

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val padding = if (compact) PaddingValues(horizontal = 10.dp, vertical = 8.dp) else PaddingValues(16.dp)
    val spacing = if (compact) 4.dp else 10.dp
    val radius = if (compact) 12.dp else 22.dp
    CompositionLocalProvider(LocalCompactContent provides compact) {
        if (isMiuix()) {
            MiuixCard(modifier = modifier, cornerRadius = radius, onClick = null) {
                Column(Modifier.padding(padding), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
            }
        } else {
            MaterialCard(modifier = modifier, shape = RoundedCornerShape(radius),
                colors = MaterialCardDefaults.cardColors(containerColor = AppPalette.surface, contentColor = AppPalette.text)) {
                Column(Modifier.padding(padding), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
            }
        }
    }
}

@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    error: String? = null,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (isMiuix()) {
            MiuixTextField(
                value = value, onValueChange = onValueChange, label = label,
                enabled = enabled, singleLine = singleLine, keyboardOptions = keyboardOptions,
                modifier = Modifier.fillMaxWidth().then(
                    if (error != null) Modifier.border(1.dp, AppPalette.error, RoundedCornerShape(16.dp)) else Modifier),
                colors = MiuixTextFieldDefaults.textFieldColors(
                    borderColor = if (error == null) AppPalette.accent else AppPalette.error,
                ),
            )
        } else {
            MaterialTextField(
                value = value, onValueChange = onValueChange, label = { AppText(label) },
                modifier = Modifier.fillMaxWidth(), enabled = enabled, isError = error != null,
                singleLine = singleLine, keyboardOptions = keyboardOptions,
            )
        }
        if (error != null) AppText(error, color = AppPalette.error, size = 12.sp,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
}

@Composable
fun AppCheck(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(modifier.heightIn(min = 48.dp).toggleable(
        value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange,
    ), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (isMiuix()) {
            MiuixCheckbox(state = ToggleableState(checked), onClick = null,
                modifier = Modifier.sizeIn(minWidth = 28.dp, minHeight = 28.dp), enabled = enabled)
        } else {
            MaterialCheckbox(checked = checked, onCheckedChange = null, enabled = enabled)
        }
        AppText(label, color = if (enabled) AppPalette.text else AppPalette.muted, modifier = Modifier.weight(1f))
    }
}

@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
) {
    Row(modifier.heightIn(min = 48.dp).toggleable(
        value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange,
    ), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)) {
        AppText(label, size = if (compact) 13.sp else 14.sp,
            color = if (enabled) AppPalette.text else AppPalette.muted, modifier = Modifier.weight(1f))
        if (isMiuix()) {
            MiuixSwitch(checked = checked, onCheckedChange = null, enabled = enabled)
        } else {
            MaterialSwitch(checked = checked, onCheckedChange = null, enabled = enabled)
        }
    }
}

@Composable
fun AppProgress(progress: Float? = null, modifier: Modifier = Modifier) {
    val safeProgress = progress?.let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0f }
    if (isMiuix()) {
        MiuixProgress(modifier = modifier.fillMaxWidth(), progress = safeProgress)
    } else if (safeProgress == null) {
        MaterialProgress(modifier = modifier.fillMaxWidth())
    } else {
        MaterialProgress(progress = { safeProgress }, modifier = modifier.fillMaxWidth())
    }
}

/** A bounded, scrollable native Compose dialog; both branches keep their own real card/buttons. */
@Composable
fun AppDialog(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxWidth().imePadding(), contentAlignment = Alignment.Center) {
            val maximumHeight = maxHeight * 0.88f
            AppCard(Modifier.padding(horizontal = 20.dp, vertical = 16.dp).widthIn(max = 560.dp)
                .fillMaxWidth().heightIn(max = maximumHeight)) {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AppText(title, size = 20.sp, bold = true)
                    content()
                }
            }
        }
    }
}

@Composable
fun AppMenu(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AppDialog(title = title, onDismiss = onDismiss, content = content)
}

@Composable
fun AppNotice(text: String, tone: String = "info", modifier: Modifier = Modifier) {
    val color = when (tone) {
        "good" -> AppPalette.good
        "warning" -> AppPalette.warning
        "error" -> AppPalette.error
        else -> AppPalette.accent
    }
    val compact = LocalCompactContent.current
    val shape = RoundedCornerShape(if (compact) 8.dp else 14.dp)
    Box(modifier.fillMaxWidth().background(color.copy(alpha = 0.09f), shape)
        .border(1.dp, color.copy(alpha = 0.20f), shape).padding(if (compact) 8.dp else 12.dp)
        .semantics { liveRegion = LiveRegionMode.Polite }) {
        AppText(text, color = color, size = if (compact) 11.sp else 13.sp)
    }
}
