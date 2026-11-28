package com.ezfinance.app.ui.common

import java.time.LocalDate

/** The unified five date presets locked for Android slice 2. */
enum class DatePreset {
    ALL,
    THIS_MONTH,
    LAST_30_DAYS,
    LAST_90_DAYS,
    CUSTOM,
}

data class DateRange(val from: String, val to: String)

sealed interface FilterRange {
    data object None : FilterRange
    data object NoRows : FilterRange
    data class Range(val range: DateRange) : FilterRange
}

/** An incomplete custom range deliberately selects no rows, never all rows. */
fun resolveDateRange(
    preset: DatePreset,
    today: String,
    customFrom: String?,
    customTo: String?,
): FilterRange = when (preset) {
    DatePreset.ALL -> FilterRange.None
    DatePreset.THIS_MONTH -> {
        // Web reports parity: the month-to-date window ends at today, not month-end.
        val month = today.take(7)
        FilterRange.Range(DateRange("$month-01", today))
    }
    DatePreset.LAST_30_DAYS -> {
        val end = LocalDate.parse(today)
        FilterRange.Range(DateRange(end.minusDays(29).toString(), end.toString()))
    }
    DatePreset.LAST_90_DAYS -> {
        val end = LocalDate.parse(today)
        FilterRange.Range(DateRange(end.minusDays(89).toString(), end.toString()))
    }
    DatePreset.CUSTOM -> {
        val from = customFrom?.takeIf { it.isNotBlank() }
        val to = customTo?.takeIf { it.isNotBlank() }
        if (from != null && to != null && from <= to) {
            FilterRange.Range(DateRange(from, to))
        } else {
            FilterRange.NoRows
        }
    }
}

fun matchesDate(date: String, range: FilterRange): Boolean = when (range) {
    FilterRange.None -> true
    FilterRange.NoRows -> false
    is FilterRange.Range -> date in range.range.from..range.range.to
}
