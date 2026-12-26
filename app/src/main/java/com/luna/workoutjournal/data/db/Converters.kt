package com.luna.workoutjournal.data.db

import androidx.room3.ColumnTypeConverter
import java.time.LocalDate

object Converters {
    @ColumnTypeConverter
    fun fromDate(date: LocalDate): String = date.toString()

    @ColumnTypeConverter
    fun toDate(text: String): LocalDate = LocalDate.parse(text)
}
