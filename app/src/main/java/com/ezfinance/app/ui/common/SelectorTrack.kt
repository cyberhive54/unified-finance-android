package com.ezfinance.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.launch

/**
 * Telegram-style selector track (UI_POLISH §3): 40dp container, 1dp border,
 * 3dp padding, natural-width 32dp pills with 0dp gaps; selected puck = lightest
 * accent-soft tint (no border) inset uniformly. Edge fades (26dp) appear only
 * where content actually overflows/scrolled past, driven by the LazyRow state.
 * Visual pills stay 32dp; touch targets extend invisibly via
 * [minimumInteractiveComponentSize].
 */
@Composable
fun <T> SelectorTrack(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    badgeFor: (T) -> Int? = { null },
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val trackColor = lerp(scheme.surface, colors.accent, if (LocalIsDarkTheme.current) 0.12f else 0.07f)
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val canScrollBackward by remember { derivedStateOf { state.canScrollBackward } }
    val canScrollForward by remember { derivedStateOf { state.canScrollForward } }
    val shape = RoundedCornerShape(20.dp)

    Box(
        modifier
            .height(40.dp)
            .clip(shape)
            .background(trackColor)
            .border(1.dp, scheme.outlineVariant, shape)
            .padding(3.dp),
    ) {
        LazyRow(
            state = state,
            modifier = Modifier.height(32.dp),
            // End padding keeps first/last pills clear of the capsule's rounded
            // clip corners at both scroll limits (were partially clipped/taps lost).
            contentPadding = PaddingValues(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            itemsIndexed(options, key = { index, option -> "${index}_${option.hashCode()}" }) { index, option ->
                val isSelected = option == selected
                val badge = badgeFor(option)
                Pressable(
                    onClick = {
                        onSelect(option)
                        scope.launch {
                            val info = state.layoutInfo
                            val itemWidth = info.visibleItemsInfo.firstOrNull { it.index == index }?.size ?: 0
                            val viewport = info.viewportSize.width
                            val offset = -((viewport - itemWidth) / 2).coerceAtLeast(0)
                            runCatching { state.animateScrollToItem(index, offset) }
                        }
                    },
                    modifier = Modifier
                        .height(32.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSelected) colors.accentSoft else Color.Transparent)
                        .minimumInteractiveComponentSize()
                        .semantics { this.selected = isSelected },
                ) {
                    Row(
                        Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            label(option),
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) colors.accentStrong else scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                        if (badge != null && badge > 0) {
                            Box(
                                Modifier
                                    .padding(start = 7.dp)
                                    .height(20.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) colors.accent else scheme.outlineVariant)
                                    .padding(horizontal = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    badge.toString(),
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) scheme.onPrimary else scheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
        if (canScrollBackward) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .width(26.dp)
                    .height(32.dp)
                    .background(Brush.horizontalGradient(listOf(trackColor, Color.Transparent))),
            )
        }
        if (canScrollForward) {
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .width(26.dp)
                    .height(32.dp)
                    .background(Brush.horizontalGradient(listOf(Color.Transparent, trackColor))),
            )
        }
    }
}
