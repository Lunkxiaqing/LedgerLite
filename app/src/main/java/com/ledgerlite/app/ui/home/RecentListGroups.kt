package com.ledgerlite.app.ui.home

import com.ledgerlite.app.data.model.TransactionWithDetails
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** One calendar day of the recent list: the separator plus the rows underneath it. */
data class RecentDayGroup(
    val date: LocalDate,
    /** "12.25" — the separator shown above the day's rows. */
    val label: String,
    /** "今天" / "昨天" for the two most recent dates, otherwise null. */
    val hint: String?,
    val transactions: List<TransactionWithDetails>,
)

/**
 * One calendar year of the recent list. Years are the only grouping above days:
 * no week or month separators in between, exactly as the list is read top-down.
 */
data class RecentYearGroup(
    val year: Int,
    /** "2026年" */
    val label: String,
    val days: List<RecentDayGroup>,
)

/**
 * Pure grouping for the home "最近流水" list: newest first, split by local calendar
 * date, and those dates split again by year. Rows keep the order they arrive in
 * (the repository emits them by occurredAt DESC, id DESC).
 */
object RecentListGroups {
    fun build(
        transactions: List<TransactionWithDetails>,
        zone: ZoneId,
        today: LocalDate,
    ): List<RecentYearGroup> {
        if (transactions.isEmpty()) return emptyList()
        val byDate = transactions.groupBy {
            Instant.ofEpochMilli(it.transaction.occurredAt).atZone(zone).toLocalDate()
        }
        return byDate.entries
            .sortedByDescending { it.key }
            .groupBy { it.key.year }
            .toSortedMap(compareByDescending { it })
            .map { (year, entries) ->
                RecentYearGroup(
                    year = year,
                    label = yearLabel(year),
                    days = entries.map { (date, rows) ->
                        RecentDayGroup(
                            date = date,
                            label = dayLabel(date),
                            hint = relativeHint(date, today),
                            transactions = rows,
                        )
                    },
                )
            }
    }

    /** "12.25" — fixed width, so the separators line up in a column. */
    fun dayLabel(date: LocalDate): String =
        String.format(Locale.ROOT, "%02d.%02d", date.monthValue, date.dayOfMonth)

    fun yearLabel(year: Int): String = "${year}年"

    fun relativeHint(date: LocalDate, today: LocalDate): String? = when (date) {
        today -> "今天"
        today.minusDays(1) -> "昨天"
        else -> null
    }
}
