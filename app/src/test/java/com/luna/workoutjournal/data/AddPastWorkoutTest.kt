package com.luna.workoutjournal.data

import com.luna.workoutjournal.data.cloud.CloudItem
import com.luna.workoutjournal.data.cloud.DocumentReader
import com.luna.workoutjournal.data.cloud.Parsed
import com.luna.workoutjournal.data.cloud.parse
import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.SettingsEntity
import com.luna.workoutjournal.data.db.SyncKind
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.data.db.failWhen
import com.luna.workoutjournal.data.db.rows
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.MissedExercise
import com.luna.workoutjournal.domain.MissedSet
import com.luna.workoutjournal.domain.MissedWorkout
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.Weight
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val DAY = LocalDate.of(2026, 12, 20)

private fun sets(vararg sets: Pair<Long, Int>) = sets.map { MissedSet(Weight(it.first), it.second) }

private fun missed(
    id: String = "added",
    playlistId: String = "pull",
    date: LocalDate = DAY,
    bodyWeightGrams: Long? = 70_000,
    exercises: List<MissedExercise> =
        listOf(MissedExercise("bench", Plan(3, 8, 40_000), sets(55_000L to 10), 0)),
    shares: Map<String, Int> = emptyMap()
) = MissedWorkout(id, playlistId, date, bodyWeightGrams, exercises, shares)

class AddPastWorkoutTest : WorkoutRepositoryFixture() {
    private val past = RoomPastWorkoutRepository(database, { now }, { zone })

    private fun millis(day: LocalDate, hour: Int = 12, at: ZoneId = ZoneOffset.UTC) =
        LocalDateTime.of(day.year, day.month, day.dayOfMonth, hour, 0).atZone(at)
            .toInstant().toEpochMilli()

    /** A finished workout with one bench set of [volumeGrams] over 10 reps. */
    private suspend fun logged(
        id: String,
        day: LocalDate,
        volumeGrams: Long,
        playlistId: String = "pull",
        hour: Int = 12
    ) {
        val start = millis(day, hour)
        workouts.insert(
            WorkoutEntity(id, playlistId, day, start, start, volumeGrams, null, HeatLevel.THREE)
        )
        include(id, "bench")
        add(id, "bench", volumeGrams / 10, 10)
    }

    private suspend fun rating(id: String = "added") =
        workouts.get(id)!!.let { Triple(it.volumeGrams, it.usualGrams, it.level) }

    private suspend fun marked() = database.syncDao().all().map { it.kind to it.itemId }.toSet()

    private suspend fun assertNothingChanged(block: suspend () -> Unit) {
        val before = database.rows()
        assertRefused(block)
        assertEquals(before, database.rows())
    }

    @Test
    fun `it is saved finished, with its list and numbered sets`() = test {
        val workout =
            missed(
                exercises =
                    listOf(
                        MissedExercise(
                            "pullup",
                            Plan(4, 6, null, 120),
                            sets(0L to 10, 5_000L to 8),
                            100
                        ),
                        MissedExercise("bench", Plan(3, 8, 40_000), sets(62_500L to 5), 0)
                    )
            )

        past.add(workout)

        val saved = workouts.get("added")!!
        assertEquals(DAY, saved.date)
        assertEquals(millis(DAY), saved.startedAt)
        assertEquals(saved.startedAt, saved.finishedAt)
        assertEquals("pull", saved.playlistId)
        val list = workouts.exercises("added")
        assertEquals(listOf("pullup", "bench"), list.map { it.exerciseId })
        assertEquals(Plan(4, 6, null, 120), list.first().toPlan())
        val sets = workouts.sets("added")
        assertEquals(listOf(1, 2, 3), sets.map { it.sequence })
        assertEquals(listOf(1, 2, 1), sets.map { it.setNumber })
        assertEquals(listOf(100, 100, 0), sets.map { it.sharePercent })
        assertEquals(listOf(70_000L, 70_000L, 70_000L), sets.map { it.bodyWeightGrams })
        assertTrue(sets.none { it.isWarmUp })
        assertTrue(sets.all { it.loggedAt == saved.startedAt })
        assertEquals(62_500L, sets.last().weightGrams)
        assertEquals(1_612_500L, saved.volumeGrams)
    }

    // R1

    @Test
    fun `when any part can't be saved, nothing is`() {
        val failures =
            mapOf(
                "the last set" to ("INSERT ON logged_set" to "NEW.sequence = 2"),
                "the rating" to ("UPDATE ON workout" to "1"),
                "the upload mark" to ("INSERT ON sync_item" to "NEW.kind = 'WORKOUT'"),
                "the rotation" to ("UPDATE ON settings" to "1")
            )
        failures.forEach { (part, trigger) ->
            val phone = AddPastWorkoutTest()
            phone.test {
                val workout =
                    missed(
                        exercises =
                            listOf(
                                MissedExercise("row", Plan(), sets(10_000L to 5, 10_000L to 5), 60)
                            ),
                        shares = mapOf("row" to 60)
                    )
                phone.database.failWhen(trigger.first, trigger.second)
                val before = phone.database.rows()

                val failure = runCatching { phone.past.add(workout) }.exceptionOrNull()

                assertNotNull(part, failure)
                assertEquals(part, before, phone.database.rows())
            }
            phone.close()
        }
    }

    // R2

    @Test
    fun `the same id again saves and marks nothing`() = test {
        past.add(missed())
        val before = database.rows()
        later()

        past.add(missed())
        past.add(missed(date = DAY.minusDays(1)))

        assertEquals(before, database.rows())
    }

    // R3

    @Test
    fun `it is rated against the earlier workouts of its playlist only`() = test {
        logged("a", DAY.minusDays(9), 400_000)
        logged("b", DAY.minusDays(6), 500_000)
        logged("c", DAY.minusDays(3), 600_000)
        logged("that morning", DAY, 700_000, hour = 8)
        logged("after", DAY.plusDays(1), 2_000_000)
        logged("other", DAY.minusDays(1), 3_000_000, "push")

        // Not the usual of those before, so that counting itself would show.
        past.add(
            missed(
                exercises =
                    listOf(MissedExercise("bench", Plan(), sets(58_000L to 10), 0))
            )
        )

        assertEquals(Triple(580_000L, 550_000L, HeatLevel.FOUR), rating())
        // A later fix that leaves the volume as it was rates it the same.
        assertTrue(past.correctSet(workouts.sets("added").single().id, Weight(29_000), 20, false))
        assertEquals(Triple(580_000L, 550_000L, HeatLevel.FOUR), rating())
    }

    // R4

    @Test
    fun `no other saved data changes`() = test {
        val open = started()
        log(open, "bench", 40_000, 8)
        logged("that day", DAY, 400_000, "push", hour = 8)
        val before = database.rows()

        // Not the next playlist, so the rotation stays.
        past.add(missed(playlistId = "push", bodyWeightGrams = 65_000))

        val after = database.rows()
        assertEquals(emptyList<String>(), before - after.toSet())
        val new = after - before.toSet()
        assertEquals(
            listOf("logged_set", "sync_item", "workout", "workout_exercise"),
            new.map { it.substringBefore(' ') }.sorted()
        )
    }

    // R5

    private suspend fun add(playlistId: String = "pull") = past.add(missed(playlistId = playlistId))

    @Test
    fun `the next playlist moves the rotation on`() = test {
        logged("before", DAY.minusDays(1), 400_000)

        add("pull")

        assertEquals("second", next())
        assertTrue(SyncKind.SETTINGS in marked().map { it.first })
    }

    @Test
    fun `another playlist leaves the rotation`() = test {
        add("push")

        assertEquals("first", next())
        assertEquals(setOf(SyncKind.WORKOUT), marked().map { it.first }.toSet())
    }

    @Test
    fun `a later finished workout of the same playlist leaves the rotation`() = test {
        logged("after", DAY.plusDays(1), 400_000)

        add()

        assertEquals("first", next())
    }

    @Test
    fun `a later finished workout of another playlist leaves the rotation`() = test {
        logged("after", DAY.plusDays(1), 400_000, "push")

        add()

        assertEquals("first", next())
    }

    @Test
    fun `a later unfinished workout, or one earlier that day, doesn't hold it back`() = test {
        started("push")
        logged("that morning", DAY, 400_000, "push", hour = 8)

        add()

        assertEquals("second", next())
    }

    @Test
    fun `an empty rotation stays empty`() = test {
        database.rotationDao().clear()
        database.settingsDao().save(SettingsEntity(bodyWeightGrams = 70_000))

        add()

        assertNull(next())
    }

    // R6

    @Test
    fun `it goes to the cloud and back as it was saved`() = test {
        past.add(
            missed(
                shares = mapOf("row" to 60),
                exercises = listOf(
                    MissedExercise("row", Plan(3, 8), sets(10_000L to 5), 60)
                )
            )
        )

        val reader = DocumentReader(database, ExerciseSeeder(database) { "[]" })
        val document = reader.read(SyncKind.WORKOUT, "added")!!
        val item = (parse(document) as Parsed.Item).item as CloudItem.Workout

        assertEquals(workouts.get("added"), item.workout)
        assertEquals(workouts.sets("added"), item.sets)
        assertEquals(workouts.exercises("added"), item.exercises)
    }

    // R7

    @Test
    fun `it starts at noon on its day where the phone is`() = test {
        listOf("Pacific/Kiritimati", "Pacific/Pago_Pago", "Europe/Madrid")
            .forEachIndexed { place, name ->
                zone = ZoneId.of(name)
                // The first of a month, and the day the clocks go forward in Madrid.
                listOf(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 3, 29))
                    .forEach { day ->
                        val id = "$place $day"

                        past.add(missed(id = id, date = day))

                        val saved = workouts.get(id)!!
                        assertEquals(id, millis(day, at = zone), saved.startedAt)
                        assertEquals(id, day, saved.date)
                        // So that the next zone's workout is the only one that day.
                        past.delete(id)
                    }
            }
    }

    @Test
    fun `it goes after a late workout that day`() = test {
        logged("late", DAY, 400_000, hour = 22)

        past.add(missed())

        assertEquals(millis(DAY, 22) + 1_000, workouts.get("added")!!.startedAt)
    }

    // R10

    @Test
    fun `the body weight and shares of the page are what is counted`() = test {
        // Changed in Settings after the page filled it in.
        database.settingsDao().updateBodyWeight(90_000)

        past.add(
            missed(
                bodyWeightGrams = 65_000,
                exercises =
                    listOf(
                        MissedExercise("bench", Plan(), sets(40_000L to 10), 0),
                        MissedExercise("pullup", Plan(), sets(5_000L to 8), 100),
                        MissedExercise("row", Plan(), sets(0L to 10), 60)
                    ),
                shares = mapOf("row" to 60)
            )
        )

        assertEquals(400_000L + 560_000 + 390_000, rating().first)
        assertEquals(listOf(0, 100, 60), workouts.sets("added").map { it.sharePercent })
        assertEquals(List(3) { 65_000L }, workouts.sets("added").map { it.bodyWeightGrams })
        assertEquals(60, share("row"))
        assertTrue(SyncKind.EXERCISE to "row" in marked())
    }

    @Test
    fun `with no body weight needed, none is counted`() = test {
        past.add(missed(bodyWeightGrams = null))

        assertEquals(listOf(0L), workouts.sets("added").map { it.bodyWeightGrams })
    }

    // R11

    @Test
    fun `what can't be counted is refused`() = test {
        val bench = MissedExercise("bench", Plan(), sets(40_000L to 10), 0)
        val pullup = MissedExercise("pullup", Plan(), sets(0L to 10), 100)
        val cases =
            listOf(
                missed(date = LocalDate.of(2026, 12, 26)),
                missed(date = LocalDate.of(2026, 12, 27)),
                missed(exercises = emptyList()),
                missed(
                    exercises = listOf(bench, MissedExercise("pullup", Plan(), emptyList(), 100))
                ),
                missed(bodyWeightGrams = null, exercises = listOf(bench, pullup)),
                missed(bodyWeightGrams = 0, exercises = listOf(pullup)),
                missed(exercises = listOf(MissedExercise("row", Plan(), sets(1L to 10), 60))),
                missed(exercises = listOf(MissedExercise("bench", Plan(), sets(1L to 0), 0))),
                missed(exercises = listOf(MissedExercise("bench", Plan(), sets(-1L to 1), 0)))
            )

        cases.forEach { workout -> assertNothingChanged { past.add(workout) } }
    }

    @Test
    fun `today is by the phone's zone`() = test {
        // 10:00 UTC on the 26th is already the 27th there.
        zone = ZoneId.of("Pacific/Kiritimati")

        past.add(missed(date = LocalDate.of(2026, 12, 26)))

        assertEquals(1, count("workout"))
    }

    @Test
    fun `it saves to a playlist deleted meanwhile`() = test {
        database.playlistDao().update(
            database.playlistDao().get("pull")!!.copy(hiddenAt = 1)
        )

        past.add(missed())

        assertNotNull(workouts.get("added"))
    }

    @Test
    fun `a draft that holds a deleted exercise still saves`() = test {
        database.exerciseDao().insert(
            ExerciseEntity("curl", "Curl", "biceps", "other", 40, isCustom = true, hiddenAt = 1)
        )

        past.add(
            missed(
                exercises = listOf(MissedExercise("curl", Plan(), sets(20_000L to 10), 40))
            )
        )

        assertEquals(listOf("curl"), list("added"))
        assertEquals(listOf(40), workouts.sets("added").map { it.sharePercent })
    }

    @Test
    fun `what the page showed is saved, whatever the share is by then`() = test {
        database.exerciseDao().setShare("bench", 50)

        past.add(
            missed(exercises = listOf(MissedExercise("bench", Plan(), sets(40_000L to 10), 0)))
        )

        assertEquals(listOf(0), workouts.sets("added").map { it.sharePercent })
        assertEquals(400_000L, rating().first)

        database.exerciseDao().setShare("bench", 0)
        past.add(
            missed(
                id = "other",
                exercises = listOf(MissedExercise("bench", Plan(), sets(10_000L to 10), 50))
            )
        )

        assertEquals(listOf(50), workouts.sets("other").map { it.sharePercent })
    }

    @Test
    fun `body weight is needed for the share the page showed`() = test {
        val bench = MissedExercise("bench", Plan(), sets(10_000L to 10), 50)

        assertRefused { past.add(missed(bodyWeightGrams = null, exercises = listOf(bench))) }
    }
}
