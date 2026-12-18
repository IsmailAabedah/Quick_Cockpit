package com.example.ui.components

import com.example.ui.touch.touchFeedbackClickable
import com.example.ui.touch.touchFeedbackSelectable
import com.example.ui.touch.rememberTouchFeedbackInteractionSource
import com.example.ui.touch.rememberTouchFeedbackCheckedChange
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CockpitDesignProfile
import com.example.ui.theme.LocalCockpitDesignTokens
import com.example.ui.theme.LocalCockpitThemeSpec

/**
 * Per-category accordion coordinator. SettingsScreen owns the active key so opening one
 * group closes the previous group without losing each category's last expanded item.
 */
data class SettingsAccordionController(
    // State is read by every section directly, so it recomposes on each toggle without
    // depending on SettingsScreen or AnimatedContent to recreate the controller object.
    val expandedSectionKey: State<String>,
    val onToggle: (String) -> Unit
)

// The active accordion key changes on every header tap. Use a tracked local so each
// SettingsSectionBlock consumer recomposes as soon as the controller changes.
val LocalSettingsAccordionController = compositionLocalOf<SettingsAccordionController?> { null }

/**
 * Architectural sub-section block that clearly separates the elevated Header Strip
 * (icon badge + title + optional subtitle/badge + gradient hairline) from its Content Container.
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
fun SettingsSectionBlock(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    badge: String? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    headerTrailing: (@Composable () -> Unit)? = null,
    sectionKey: String = title,
    collapsible: Boolean = true,
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val accordionController = LocalSettingsAccordionController.current
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    var localExpanded by rememberSaveable(sectionKey) { mutableStateOf(initiallyExpanded) }
    val expanded = if (accordionController != null) {
        accordionController.expandedSectionKey.value == sectionKey
    } else {
        localExpanded
    }
    val contentIsAvailable = !collapsible || expanded
    LaunchedEffect(expanded) {
        if (collapsible && expanded) bringIntoViewRequester.bringIntoView()
    }
    val toggleExpanded = {
        if (accordionController != null) {
            accordionController.onToggle(sectionKey)
        } else {
            localExpanded = !localExpanded
        }
    }
    val surface = MaterialTheme.colorScheme.surface
    val surfaceAlt = MaterialTheme.colorScheme.surfaceVariant
    val outline = MaterialTheme.colorScheme.outline
    val headerShape = MaterialTheme.shapes.small
    val contentShape = MaterialTheme.shapes.extraLarge
    val isDark = surface.luminance() < 0.35f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester)
            // Animate the section's measured height while content itself is conditionally
            // composed. Collapsed controls therefore leave both composition and semantics
            // immediately instead of remaining interactive during an exit transition.
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        // Separated Floating Header Strip (outside the content container)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .testTag(
                    "settings_section_state_${sectionKey}_${if (expanded) "expanded" else "collapsed"}_${if (accordionController != null) "managed" else "local"}"
                ),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (collapsible) {
                            Modifier
                                .clip(headerShape)
                                .touchFeedbackClickable(onClick = toggleExpanded)
                                .padding(vertical = 3.dp)
                        } else {
                            Modifier
                        }
                    )
                    .testTag("settings_section_$sectionKey"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(headerShape)
                        .background(accentColor.copy(alpha = if (isDark) 0.20f else 0.14f))
                        .border(1.dp, accentColor.copy(alpha = 0.55f), headerShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (!badge.isNullOrBlank()) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(headerShape)
                            .background(accentColor.copy(alpha = if (isDark) 0.16f else 0.11f))
                            .border(1.dp, accentColor.copy(alpha = 0.42f), headerShape)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                headerTrailing?.invoke()
                if (collapsible) {
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            // Subtle fading separator accent under the header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.5.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.65f),
                                accentColor.copy(alpha = 0.16f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }

        // Remove collapsed content from composition immediately. The section's outer
        // animateContentSize() above provides a smooth height transition without retaining
        // hidden controls or their semantics.
        if (contentIsAvailable) {
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                // Separated Content Container Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(contentShape)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    surface.copy(alpha = if (isDark) 0.98f else 1f),
                                    surfaceAlt.copy(alpha = if (isDark) 0.32f else 0.18f)
                                )
                            )
                        )
                        .border(
                            width = 1.dp,
                            color = outline.copy(alpha = if (isDark) 0.55f else 0.48f),
                            shape = contentShape
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
fun SettingsItemDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
        thickness = 1.dp
    )
}

/**
 * Modern automotive gradient-track slider with glowing capsule thumb and crisp tabular value pill.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CockpitModernSlider(
    label: String,
    valueText: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    sliderTestTag: String? = null,
    subtitle: String? = null,
    steps: Int = 0,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    secondaryAccent: Color = MaterialTheme.colorScheme.secondary,
    onValueChangeFinished: (() -> Unit)? = null,
    enabled: Boolean = true
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.35f
    val isMidnight = LocalCockpitThemeSpec.current.designProfile == CockpitDesignProfile.MIDNIGHT_LUXURY
    val trackBg = if (isMidnight) MaterialTheme.colorScheme.surfaceContainerHighest
        else if (isDark) Color(0xFF1F2D42) else Color(0xFFD6E0EC)
    val trackRim = if (isMidnight) MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.78f)
        else MaterialTheme.colorScheme.outline.copy(alpha = if (isDark) 0.55f else 0.45f)
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    Column(
        modifier = modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.56f),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    softWrap = true,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                modifier = Modifier
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(accentColor.copy(alpha = if (isDark) 0.16f else 0.11f))
                    .border(1.dp, accentColor.copy(alpha = 0.42f), MaterialTheme.shapes.extraSmall)
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            )
        }

        val sliderModifier = Modifier
            .fillMaxWidth()
            .let { if (sliderTestTag != null) it.testTag(sliderTestTag) else it }

        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            enabled = enabled,
            valueRange = valueRange,
            steps = steps,
            modifier = sliderModifier,
            thumb = {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(3.dp, accentColor, CircleShape)
                )
            },
            track = { _ ->
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                ) {
                    val h = 10.dp.toPx()
                    val topY = (size.height - h) / 2f
                    val radius = CornerRadius(h / 2f, h / 2f)

                    // Base recessed groove
                    drawRoundRect(
                        color = trackBg,
                        topLeft = Offset(0f, topY),
                        size = Size(size.width, h),
                        cornerRadius = radius
                    )
                    // Subtle groove rim
                    drawRoundRect(
                        color = trackRim,
                        topLeft = Offset(0f, topY),
                        size = Size(size.width, h),
                        cornerRadius = radius,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                    )
                    // Active glowing gradient fill
                    val activeW = (size.width * fraction).coerceAtLeast(if (fraction > 0f) h else 0f)
                    if (activeW > 0f) {
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(accentColor, secondaryAccent),
                                startX = 0f,
                                endX = size.width
                            ),
                            topLeft = Offset(0f, topY),
                            size = Size(activeW.coerceAtMost(size.width), h),
                            cornerRadius = radius
                        )
                    }
                    // Step tick notches when stepped (e.g. EQ bands)
                    if (steps in 1..20) {
                        val count = steps + 1
                        for (i in 1 until count) {
                            val x = size.width * (i.toFloat() / count.toFloat())
                            val passed = (i.toFloat() / count.toFloat()) <= fraction + 0.001f
                            drawCircle(
                                color = if (passed) Color.White.copy(alpha = 0.65f) else trackRim,
                                radius = 1.7.dp.toPx(),
                                center = Offset(x, size.height / 2f)
                            )
                        }
                    }
                }
            }
        )
    }
}

/**
 * High-contrast switch row engineered so OFF states remain crystal clear and never blend into dark surfaces.
 */
@Composable
fun CockpitSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    switchTestTag: String? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    enabled: Boolean = true,
    textStartInset: Dp = 0.dp
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.35f
    val isMidnight = LocalCockpitThemeSpec.current.designProfile == CockpitDesignProfile.MIDNIGHT_LUXURY
    val switchColors = SwitchDefaults.colors(
        checkedThumbColor = if (isMidnight) MaterialTheme.colorScheme.onPrimary else Color.White,
        checkedTrackColor = accentColor,
        checkedBorderColor = accentColor,
        uncheckedThumbColor = if (isMidnight) MaterialTheme.colorScheme.onSurfaceVariant
            else if (isDark) Color(0xFFE2E8F0) else Color(0xFF475569),
        uncheckedTrackColor = if (isMidnight) MaterialTheme.colorScheme.surfaceContainerHighest
            else if (isDark) Color(0xFF283850) else Color(0xFFCBD5E1),
        uncheckedBorderColor = if (isMidnight) MaterialTheme.colorScheme.outline
            else if (isDark) Color(0xFF64748B) else Color(0xFF64748B)
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.56f)
            .clip(MaterialTheme.shapes.small)
            .touchFeedbackClickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (checked) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f).padding(start = textStartInset)) {
                if (label.isNotBlank()) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        val swMod = if (switchTestTag != null) Modifier.testTag(switchTestTag) else Modifier
        Switch(
            checked = checked,
            onCheckedChange = rememberTouchFeedbackCheckedChange(onCheckedChange),
            colors = switchColors,
            enabled = enabled,
            modifier = swMod
        )
    }
}

/**
 * High-contrast secondary / deactivate button that stands out crisply against both dark and light cards.
 */
@Composable
fun CockpitContrastOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    tintColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val tokens = LocalCockpitDesignTokens.current
    val controlShape = RoundedCornerShape(tokens.controlCornerRadius)
    val bgColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = tokens.controlIdleFillAlpha)
    val rimColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.controlIdleBorderAlpha.coerceAtLeast(0.68f))
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = controlShape,
        contentPadding = PaddingValues(horizontal = tokens.controlHorizontalPadding, vertical = 6.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = bgColor,
            contentColor = tintColor,
            disabledContainerColor = bgColor.copy(alpha = 0.55f),
            disabledContentColor = tintColor.copy(alpha = 0.48f)
        ),
        border = androidx.compose.foundation.BorderStroke(
            width = tokens.cardBorderWidth,
            color = if (enabled) rimColor else rimColor.copy(alpha = 0.45f)
        ),
    interactionSource = rememberTouchFeedbackInteractionSource()) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Tactile selectable mode card (used for Day/Night, Gauge Style, Language, Persona, etc.).
 */
internal data class CockpitSelectableSurfaceTargets(
    val background: Color,
    val border: Color
)

internal fun cockpitSelectableSurfaceTargets(
    selected: Boolean,
    isDark: Boolean,
    accentColor: Color,
    unselectedBackground: Color,
    unselectedBorder: Color
): CockpitSelectableSurfaceTargets = CockpitSelectableSurfaceTargets(
    background = if (selected) {
        accentColor.copy(alpha = if (isDark) 0.22f else 0.14f)
    } else {
        unselectedBackground
    },
    border = if (selected) accentColor else unselectedBorder
)

@Composable
fun CockpitModeTile(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    subtitle: String? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    enabled: Boolean = true,
    testTag: String? = null
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.35f
    val tokens = LocalCockpitDesignTokens.current
    val unselectedBg = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = tokens.controlIdleFillAlpha)
    val unselectedBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.controlIdleBorderAlpha.coerceAtLeast(0.60f))
    val tileShape = RoundedCornerShape(tokens.controlCornerRadius)
    val surfaceTargets = cockpitSelectableSurfaceTargets(
        selected = selected,
        isDark = isDark,
        accentColor = accentColor,
        unselectedBackground = unselectedBg,
        unselectedBorder = unselectedBorder
    )
    val bg by animateColorAsState(
        targetValue = surfaceTargets.background,
        label = "modeTileBg"
    )
    val border by animateColorAsState(
        targetValue = surfaceTargets.border,
        label = "modeTileBorder"
    )

    Column(
        modifier = modifier
            .clip(tileShape)
            .background(bg)
            .border(if (selected) 1.5.dp else 1.dp, border, tileShape)
            .alpha(if (enabled) 1f else 0.56f)
            // Preserve the established clickable interaction semantics while exposing the
            // selected state for accessibility. Mode tiles are not continuous controls.
            .semantics { this.selected = selected }
            .touchFeedbackClickable(
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick
            )
            // Keep an explicit test/accessibility tag on the clickable node itself instead
            // of placing it outside a semantics-merging parent modifier.
            .then(if (testTag.isNullOrBlank()) Modifier else Modifier.testTag(testTag))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            color = if (selected) accentColor else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            softWrap = true,
            overflow = TextOverflow.Ellipsis
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Compact single-line selectable control that follows the same per-theme selected
 * surface, accent border, shape, and color treatment as [CockpitModeTile].
 */
@Composable
fun CockpitSelectableFilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    labelTestTag: String? = null
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.35f
    val tokens = LocalCockpitDesignTokens.current
    val unselectedBg = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = tokens.controlIdleFillAlpha)
    val unselectedBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.controlIdleBorderAlpha.coerceAtLeast(0.60f))
    val chipShape = RoundedCornerShape(tokens.controlCornerRadius)
    val surfaceTargets = cockpitSelectableSurfaceTargets(
        selected = selected,
        isDark = isDark,
        accentColor = MaterialTheme.colorScheme.primary,
        unselectedBackground = unselectedBg,
        unselectedBorder = unselectedBorder
    )
    val background by animateColorAsState(
        targetValue = surfaceTargets.background,
        label = "filterChipBackground"
    )
    val border by animateColorAsState(
        targetValue = surfaceTargets.border,
        label = "filterChipBorder"
    )

    Box(
        modifier = modifier
            .height(tokens.controlHeight)
            .clip(chipShape)
            .background(background)
            .border(if (selected) 1.25.dp else tokens.cardBorderWidth, border, chipShape)
            .touchFeedbackSelectable(
                selected = selected,
                onClick = onClick,
                role = Role.Tab
            )
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            modifier = if (labelTestTag != null) Modifier.testTag(labelTestTag) else Modifier
        )
    }
}

