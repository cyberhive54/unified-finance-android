package com.ezfinance.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.ezfinance.app.ui.theme.LocalAppColors
import com.kyant.shapes.Capsule
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "December 2026" label for the month pill (locale-aware). */
fun monthYearLabel(month: YearMonth, prefs: FormatPreferences): String =
    month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.forLanguageTag(prefs.numberLocale)))

/** Short month label ("Dec") for compact ranges/footnotes. */
fun monthShortLabel(month: YearMonth, prefs: FormatPreferences): String =
    month.format(DateTimeFormatter.ofPattern("MMM", Locale.forLanguageTag(prefs.numberLocale)))

/** Shared period pill row (step 36): pill stepper at left, caller slot at right
 *  (privacy eye on Overview, currency pill on Analytics). */
@Composable
fun MonthRow(
    month: YearMonth,
    currentMonth: YearMonth,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onOpenPicker: () -> Unit,
    right: @Composable () -> Unit = {},
) {
    val prefs = LocalFormatPreferences.current
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(232.dp)
                .height(46.dp)
                .clip(Capsule())
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, Capsule()),
        ) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrev, enabled = month > YearMonth.of(2020, 1)) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
                }
                Text(
                    monthYearLabel(month, prefs),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f).clickable { onOpenPicker() }.padding(horizontal = 4.dp),
                )
                IconButton(onClick = onNext, enabled = month < currentMonth) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
                }
            }
        }
        Spacer(Modifier.weight(1f))
        right()
    }
}

/** Calendar month picker matching the reference (month/year switchable, day grid, today dot). */
@Composable
fun MonthPickerDialog(
    current: YearMonth,
    selectedDay: Int,
    today: LocalDate,
    weekStart: Int,
    numberLocale: String,
    onPick: (YearMonth, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var display by remember(current) { mutableStateOf(current) }
    var monthsOpen by remember { mutableStateOf(false) }
    var yearsOpen by remember { mutableStateOf(false) }
    val locale = Locale.forLanguageTag(numberLocale)
    val monthFmt = remember(locale) { DateTimeFormatter.ofPattern("MMMM", locale) }
    val weekdayLabels = remember(weekStart) {
        val labels = listOf("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa")
        if (weekStart == 1) listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su") else labels
    }
    val startOffset = remember(weekStart) { if (weekStart == 1) 1 else 0 }
    val first = display.atDay(1)
    val gridStart = first.minusDays(((first.dayOfWeek.value % 7) - startOffset + 7) % 7L)
    val cells = (0 until 42).map { gridStart.plusDays(it.toLong()) }
    val selectedDate = current.atDay(selectedDay.coerceAtMost(current.lengthOfMonth()))

    Dialog(onDismissRequest = onDismiss) {
        Box(
            Modifier
                .width(320.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(28.dp))
                .padding(horizontal = 16.dp, vertical = 24.dp),
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { display = display.minusMonths(1) }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
                    }
                    Row(Modifier.weight(1f)) {
                        Box(Modifier.weight(1f)) {
                            TextButton(
                                onClick = { monthsOpen = true },
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    display.format(monthFmt),
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    softWrap = false,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            DropdownMenu(expanded = monthsOpen, onDismissRequest = { monthsOpen = false }) {
                                (1..12).forEach { m ->
                                    DropdownMenuItem(
                                        text = { Text(YearMonth.of(2026, m).format(monthFmt)) },
                                        onClick = {
                                            display = YearMonth.of(display.year, m)
                                            monthsOpen = false
                                        },
                                    )
                                }
                            }
                        }
                        Box {
                            TextButton(
                                onClick = { yearsOpen = true },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                            ) {
                                Text(display.year.toString(), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            DropdownMenu(expanded = yearsOpen, onDismissRequest = { yearsOpen = false }) {
                                (today.year + 1 downTo 2020).forEach { y ->
                                    DropdownMenuItem(
                                        text = { Text(y.toString()) },
                                        onClick = {
                                            display = YearMonth.of(y, display.monthValue)
                                            yearsOpen = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                    IconButton(onClick = { display = display.plusMonths(1) }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth()) {
                    weekdayLabels.forEach { day ->
                        Text(
                            day,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                cells.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth()) {
                        week.forEach { date ->
                            val inMonth = YearMonth.from(date) == display
                            val isFuture = date.isAfter(today)
                            val isSelected = date == selectedDate
                            val isToday = date == today
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent)
                                    .then(if (!isFuture) Modifier.clickable { onPick(YearMonth.from(date), date.dayOfMonth) } else Modifier),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        date.dayOfMonth.toString(),
                                        fontSize = 15.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = when {
                                            isSelected -> MaterialTheme.colorScheme.background
                                            !inMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                            isFuture -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                    if (isToday) {
                                        Box(
                                            Modifier.size(4.dp).clip(CircleShape)
                                                .background(if (isSelected) MaterialTheme.colorScheme.background else LocalAppColors.current.accent),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
