package com.luna.workoutjournal.ui.components

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

// The app's words are English, so its dates are too.

/** "December" */
internal val monthName = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH)

/** A month as Home's caption names it, with the year if it isn't [today]'s. */
fun monthCaption(month: YearMonth, today: LocalDate): String =
    (if (month.year == today.year) monthName else monthAndYear).format(month)

/** "December 2025" */
internal val monthAndYear = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

/** "Sat" */
internal val weekdayName = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)

/** "26 Dec" */
internal val dayAndMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

/** "Sat 26 Dec" */
internal val weekdayAndDate = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

/** A workout's date as "Sat 26 Dec", with the year if it isn't [today]'s. */
internal fun workoutDate(date: LocalDate, today: LocalDate): String =
    (if (date.year == today.year) weekdayAndDate else weekdayDateAndYear).format(date)

private val weekdayDateAndYear = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH)
