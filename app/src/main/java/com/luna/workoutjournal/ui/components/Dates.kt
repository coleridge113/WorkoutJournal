package com.luna.workoutjournal.ui.components

import java.time.format.DateTimeFormatter
import java.util.Locale

// The app's words are English, so its dates are too.

/** "December" */
internal val monthName = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH)

/** "Sat" */
internal val weekdayName = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)

/** "26 Dec" */
internal val dayAndMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

/** "Sat 26 Dec" */
internal val weekdayAndDate = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

/** "Wed 23 Dec 2025" */
internal val weekdayDateAndYear = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH)
