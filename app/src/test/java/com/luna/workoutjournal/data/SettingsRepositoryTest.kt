package com.luna.workoutjournal.data

import com.luna.workoutjournal.data.db.SettingsEntity
import com.luna.workoutjournal.data.db.testDatabase
import com.luna.workoutjournal.domain.WeightUnit
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class SettingsRepositoryTest {
    private val database = testDatabase()
    private val repository = RoomSettingsRepository(database) { Instant.ofEpochMilli(1_000) }

    private val saved =
        SettingsEntity(
            bodyWeightGrams = 70_000,
            defaultRestSeconds = 120,
            unit = WeightUnit.KG,
            nextRotationItemId = "item",
            exerciseListVersion = 3
        )

    @After
    fun close() = database.close()

    private suspend fun row() = database.settingsDao().get()

    @Test
    fun `with nothing saved gives the defaults`() = runTest {
        assertEquals(AppSettings(WeightUnit.KG, 90, null), repository.settings.first())
        assertNull(row())
    }

    @Test
    fun `reads what is saved`() = runTest {
        database.settingsDao().save(saved.copy(unit = WeightUnit.LBS))

        assertEquals(AppSettings(WeightUnit.LBS, 120, 70_000), repository.settings.first())
    }

    @Test
    fun `the unit and the rest can be the first thing saved`() = runTest {
        repository.setUnit(WeightUnit.LBS)
        repository.setDefaultRest(60)

        assertEquals(AppSettings(WeightUnit.LBS, 60, null), repository.settings.first())
    }

    @Test
    fun `changing the unit keeps everything else`() = runTest {
        database.settingsDao().save(saved)

        repository.setUnit(WeightUnit.LBS)

        assertEquals(saved.copy(unit = WeightUnit.LBS), row())
    }

    @Test
    fun `changing the default rest keeps everything else`() = runTest {
        database.settingsDao().save(saved)

        repository.setDefaultRest(45)

        assertEquals(saved.copy(defaultRestSeconds = 45), row())
    }

    @Test
    fun `the default rest is 0 to 10 minutes`() = runTest {
        database.settingsDao().save(saved)

        listOf(-1, 601).forEach {
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { repository.setDefaultRest(it) }
            }
        }
        assertEquals(saved, row())

        repository.setDefaultRest(0)
        assertEquals(0, row()?.defaultRestSeconds)
        repository.setDefaultRest(600)
        assertEquals(600, row()?.defaultRestSeconds)
    }
}
