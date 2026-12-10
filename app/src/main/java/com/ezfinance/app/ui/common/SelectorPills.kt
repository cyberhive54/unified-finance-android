package com.ezfinance.app.ui.common

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalReduceMotion
import com.kyant.shapes.Capsule

/**
 * Selector-pill family (mockup: project planning/review/stage7/android-glass-dock-mockups).
 *
 * Two members, one paint spec — selected is always soft fill + accent border + accentStrong
 * semibold text, never colour alone and never a checkmark icon (Material FilterChip's leading
 * check widens the chip ~26dp on selection and reflows the row under the finger). Widths never
 * change on selection. All targets are >= 48dp. Pills are content, not chrome: solid surface
 * with a rim, no refraction (chrome-only glass policy in GlassWrappers).
 */

/** Pure puck geometry for [EZSegmentedSelector]; unit-tested without Compose. */
fun segmentOffsetDp(index: Int, segmentWidth: Dp, padding: Dp): Dp =
    padding + segmentWidth * index.coerceAtLeast(0)

/**
 * Equal-width segmented selector for 2–4 mutually exclusive options that are always visible
 * (transaction direction, Budget Active/History, Contacts view, ledger You Gave/You Got).
 * One puck springs between segments from its live presentation value, so a second tap
 * mid-travel reverses without a jump; reduced motion cross-fades via [motionSpec].
 */
@Composable
fun <T> EZSegmentedSelector(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = LocalAppColors.current
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    var containerWidthPx by remember { mutableIntStateOf(0) }
    val padding = 4.dp
    val count = options.size.coerceAtLeast(1)
    val selectedIndex = options.indexOf(selected).coerceAtLeast(0)
    val segmentWidth = with(density) { (containerWidthPx / count).toDp() }
    val puckOffset by animateDpAsState(
        targetValue = segmentOffsetDp(selectedIndex, segmentWidth, padding),
        animationSpec = motionSpec(reduceMotion),
        label = "segment-puck-offset",
    )
    val puckWidth by animateDpAsState(
        targetValue = segmentWidth,
        animationSpec = motionSpec(reduceMotion),
        label = "segment-puck-width",
    )

    Box(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .onSizeChanged { containerWidthPx = it.width }
            .clip(Capsule())
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, Capsule()),
    ) {
        if (containerWidthPx > 0) {
            Box(
                Modifier
                    .offset(x = puckOffset, y = padding)
                    .width(puckWidth)
                    .height(48.dp)
                    .clip(Capsule())
                    .background(colors.accentSoft)
                    .border(1.5.dp, colors.accent, Capsule()),
            )
        }
        Row(
            Modifier.fillMaxSize().padding(padding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                Pressable(
                    onClick = { onSelect(option) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics { this.selected = isSelected },
                    enabled = enabled,
                ) {
                    Text(
                        label(option),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = when {
                            !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            isSelected -> colors.accentStrong
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Horizontally scrollable single-select pill row for option sets that cannot fit equally
 * (date presets, type/sort filters). Natural widths; selection animates fill, border and
 * text colour. Disabled options stay in the row, dimmed — the caller puts the reason in
 * the label (e.g. "Transfer · off") instead of removing the pill.
 */
@Composable
fun <T> EZPillRow(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    enabledFor: (T) -> Boolean = { true },
    badgeFor: (T) -> Int? = { null },
) {
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { option ->
            GlassPill(
                text = label(option),
                selected = option == selected,
                onClick = { onSelect(option) },
                enabled = enabledFor(option),
                badge = badgeFor(option),
                modifier = Modifier.semantics { this.selected = option == selected },
            )
        }
    }
}
