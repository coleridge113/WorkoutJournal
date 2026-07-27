package com.luna.workoutjournal.data.database

import androidx.room.TypeConverter
import com.luna.workoutjournal.domain.model.MassUnit
import com.luna.workoutjournal.domain.model.MuscleGroup
import com.luna.workoutjournal.domain.model.Weight
import kotlin.time.Instant

class Converters {
    @TypeConverter
    fun toInstant(value: Long?): Instant? {
        return value?.let { Instant.fromEpochMilliseconds(value) }
    }

    @TypeConverter
    fun toLong(value: Instant?): Long? {
        return value?.toEpochMilliseconds()
    }

    @TypeConverter
    fun toWeight(value: String?): Weight? {
        return value?.let { Weight(it.toDouble(), MassUnit.KG) }
    }

    @TypeConverter
    fun toString(value: Weight?): String? {
        return value?.let { "${it.value} ${it.unit}" }
    }

    @TypeConverter
    fun toMuscleGroup(value: String?): MuscleGroup? {
        return value?.let { MuscleGroup.valueOf(it) }
    }

    @TypeConverter
    fun toString(value: MuscleGroup?): String? {
        return value?.name
    }
}
