package com.luna.workoutjournal.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private fun sets(weightGrams: Long?, vararg reps: Int) = reps.map {
    DraftSet(weightGrams?.let(::Weight), it)
}

private fun exercise(id: String, share: Int?, sets: List<DraftSet>) =
    DraftExercise(id, id, share, Plan(), sets)

/** The handover's push day. */
private val PUSH =
    PastDraft(
        exercises =
            listOf(
                exercise("bench", 0, sets(75_000, 5) + sets(72_500, 6, 5)),
                exercise("press", 0, sets(42_500, 8, 8, 7)),
                exercise("incline", 0, sets(24_000, 10, 10, 9)),
                exercise("dip", 100, sets(0, 10, 9, 8)),
                exercise("pushdown", 0, sets(25_000, 12, 12, 10))
            ),
        bodyWeightGrams = 70_000
    )

private fun PastDraft.exercise(id: String) = exercises.first { it.exerciseId == id }

private fun PastDraft.tickAll() = exercises.fold(this) { draft, it -> draft.tick(it.exerciseId) }

private fun draft(vararg exercises: DraftExercise, bodyWeightGrams: Long? = 70_000) =
    PastDraft(exercises.toList(), bodyWeightGrams)

class PastDraftTest {
    @Test
    fun `the worked example adds up, with another body weight and without bench`() {
        assertEquals(5_586_000L, PUSH.volumeGrams)
        assertEquals(5_599_500L, PUSH.setBodyWeight(70_500).volumeGrams)
        assertEquals(4_413_500L, PUSH.removeExercise("bench").volumeGrams)
    }

    @Test
    fun `a blank weight counts nothing in the total`() {
        val blank = draft(exercise("row", 0, sets(null, 10) + sets(20_000, 10)))

        assertEquals(200_000L, blank.volumeGrams)
    }

    @Test
    fun `weights nothing was changed in stay to the gram`() {
        val filled =
            draft(
                exercise("lbs", 0, sets(62_500, 5)),
                exercise("kg", 0, sets(63_503, 5))
            )
        // As the panel gives them back after Done: the number shown, read again.
        val lbs =
            readWeight(formatWeight(62_500, WeightUnit.LBS), WeightUnit.LBS, 62_500)?.let(::Weight)
        val kg =
            readWeight(formatWeight(63_503, WeightUnit.KG), WeightUnit.KG, 63_503)?.let(::Weight)
        val seen = filled.changeSet("lbs", 0, lbs, 5).changeSet("kg", 0, kg, 5)

        assertEquals(filled, seen)
        val ticked = seen.tickAll()
        assertEquals(
            listOf(62_500L, 63_503L),
            ticked.exercises.flatMap { it.sets }.map { it.weight?.grams }
        )
        // New reps keep the exact weight too.
        assertEquals(
            DraftSet(Weight(63_503), 6),
            ticked.changeSet("kg", 0, kg, 6).exercise("kg").sets[0]
        )
    }

    @Test
    fun `every change to a ticked exercise's numbers unticks it`() {
        val ticked = PUSH.tickAll()
        val changes =
            mapOf(
                "weight" to ticked.changeSet("bench", 0, Weight(80_000), 5),
                "reps" to ticked.changeSet("bench", 0, Weight(75_000), 6),
                "added set" to ticked.addSet("bench", Weight(72_500), 5),
                "removed set" to ticked.removeSet("bench", 2)
            )

        changes.forEach { (change, draft) ->
            assertFalse(change, draft.exercise("bench").ticked)
            assertTrue(change, draft.exercise("press").ticked)
            assertTrue(change, draft.changed)
        }
    }

    @Test
    fun `a new body weight unticks the body-weight exercises only`() {
        val heavier = PUSH.tickAll().setBodyWeight(70_500)

        assertEquals(
            listOf("dip"),
            heavier.exercises.filterNot { it.ticked }.map { it.exerciseId }
        )
        assertEquals(70_500L, heavier.bodyWeightGrams)
    }

    @Test
    fun `an edit that changes nothing gives back an equal draft`() {
        val ticked = PUSH.tickAll().copy(changed = false)

        assertEquals(ticked, ticked.changeSet("bench", 0, Weight(75_000), 5))
        assertEquals(ticked, ticked.changeSet("dip", 0, null, 10))
        assertEquals(ticked, ticked.setBodyWeight(70_000))
        assertEquals(ticked, ticked.append(listOf(exercise("bench", 0, sets(null, 10)))))
        assertEquals(ticked, ticked.removeExercise("squat"))
        assertEquals(ticked, ticked.answerShare("dip", 100))
        assertFalse(PUSH.changed)
        assertTrue(PUSH.tick("bench").changed)
    }

    @Test
    fun `a tick toggles`() {
        assertTrue(PUSH.tick("bench").exercise("bench").ticked)
        assertFalse(PUSH.tick("bench").tick("bench").exercise("bench").ticked)
    }

    @Test
    fun `a blank weight blocks the tick and the save`() {
        val blank = draft(exercise("row", 0, sets(20_000, 10) + sets(null, 10, 10)))

        assertFalse(blank.tick("row").exercise("row").ticked)
        assertEquals(1, blank.firstBlank("row"))
        assertEquals(SaveState.BlankWeights(2), blank.left)
    }

    @Test
    fun `with no body weight or share an exercise can't be ticked`() {
        val unknown =
            draft(
                exercise("dip", 100, sets(0, 10)),
                exercise("new", null, sets(10_000, 10)),
                bodyWeightGrams = null
            )

        assertEquals(unknown, unknown.tick("dip"))
        assertEquals(unknown, unknown.tick("new"))
    }

    @Test
    fun `a weight fills the blank sets after it`() {
        val blank = draft(exercise("row", 0, sets(null, 10, 9, 8) + sets(30_000, 7)))

        val entered = blank.changeSet("row", 1, Weight(20_000), 9)

        assertEquals(
            listOf(null, 20_000L, 20_000L, 30_000L),
            entered.exercise("row").sets.map { it.weight?.grams }
        )
    }

    @Test
    fun `a weight left blank changes only the reps`() {
        val blank = draft(exercise("row", 0, sets(null, 10, 10)))

        assertEquals(
            listOf(DraftSet(null, 12), DraftSet(null, 10)),
            blank.changeSet("row", 0, null, 12).exercise("row").sets
        )
    }

    @Test
    fun `a set keeps to the limits, and a body-weight one is never blank`() {
        val dip = draft(exercise("dip", 100, sets(5_000, 10)))

        assertEquals(
            DraftSet(Weight(0), 1),
            dip.changeSet("dip", 0, null, 0).exercise("dip").sets[0]
        )
        assertEquals(
            DraftSet(Weight(1_000_000), 100),
            dip.addSet("dip", Weight(9_000_000), 500).exercises[0].sets[1]
        )
        assertEquals(DraftSet(Weight(0), 8), dip.addSet("dip", null, 8).exercises[0].sets[1])
    }

    @Test
    fun `clearing a weight keeps the old one`() {
        assertEquals(
            75_000L,
            PUSH.changeSet("bench", 0, null, 5).exercise("bench").sets[0].weight?.grams
        )
    }

    @Test
    fun `removing the only set removes the exercise`() {
        val one = draft(exercise("bench", 0, sets(75_000, 5)), exercise("row", 0, sets(1, 5)))

        val removed = one.removeSet("bench", 0)

        assertEquals(listOf("row"), removed.exercises.map { it.exerciseId })
        assertTrue(removed.changed)
    }

    @Test
    fun `appended exercises go last and unticked`() {
        val added = exercise("squat", 0, sets(null, 10)).copy(ticked = true)

        val draft = PUSH.append(listOf(added))

        assertEquals("squat", draft.exercises.last().exerciseId)
        assertFalse(draft.exercises.last().ticked)
        assertTrue(draft.changed)
    }

    @Test
    fun `an answered share fills a body-weight exercise's blanks with 0`() {
        val unknown = draft(exercise("new", null, sets(null, 10)))

        val answered = unknown.answerShare("new", 60)

        assertEquals(60, answered.exercise("new").sharePercent)
        assertEquals(sets(0, 10), answered.exercise("new").sets)
        assertTrue(answered.changed)
        assertEquals(sets(null, 10), unknown.answerShare("new", 0).exercise("new").sets)
    }

    @Test
    fun `an answer that differs in kind from a share since filled in drops the weight`() {
        // The share arrived from the cloud after the question was answered.
        val loaded = draft(exercise("new", 0, sets(40_000, 8)))
        val body = draft(exercise("new", 65, sets(10_000, 8)))
        val nothingAdded = draft(exercise("new", 65, sets(0, 8)))

        assertEquals(sets(0, 8), loaded.answerShare("new", 65).exercise("new").sets)
        assertEquals(sets(null, 8), body.answerShare("new", 0).exercise("new").sets)
        assertEquals(sets(null, 8), nothingAdded.answerShare("new", 0).exercise("new").sets)
        assertEquals(sets(10_000, 8), body.answerShare("new", 100).exercise("new").sets)
    }

    @Test
    fun `removing what is already gone changes nothing`() {
        val removed = PUSH.removeExercise("bench").copy(changed = false)

        assertEquals(removed, removed.removeSet("bench", 0))
        assertEquals(PUSH, PUSH.removeSet("press", 3))
        assertEquals(PUSH, PUSH.removeSet("press", -1))
    }

    @Test
    fun `another share for a ticked exercise unticks it`() {
        val answered = PUSH.tickAll().answerShare("dip", 60)

        assertFalse(answered.exercise("dip").ticked)
        assertTrue(answered.exercise("bench").ticked)
    }

    @Test
    fun `the save bar says the first thing left`() {
        val dip = exercise("dip", 100, sets(0, 10))
        val row = exercise("row", 0, sets(20_000, 10))
        val curl = exercise("curl", 0, sets(10_000, 10))
        val blank = exercise("blank", 0, sets(null, 10))
        val all = draft(dip, row, curl)

        assertEquals(SaveState.NoExercises, draft(bodyWeightGrams = null).left)
        assertEquals(SaveState.BlankWeights(1), draft(dip, blank, bodyWeightGrams = null).left)
        assertEquals(SaveState.BodyWeightNeeded, draft(dip, row, bodyWeightGrams = null).left)
        assertEquals(SaveState.TickAll(3), all.left)
        assertEquals(SaveState.TickMore(1), draft(row).left)
        assertEquals(SaveState.TickMore(2), all.tick("dip").left)
        assertEquals(SaveState.Ready, all.tickAll().left)
        assertEquals(SaveState.Ready, draft(row, bodyWeightGrams = null).tickAll().left)
    }

    @Test
    fun `a draft comes back from JSON as it was`() {
        val draft =
            PUSH.tick("bench").append(listOf(exercise("new", null, sets(null, 10))))

        val json = Json.encodeToString(PastDraft.serializer(), draft)

        assertEquals(draft, Json.decodeFromString(PastDraft.serializer(), json))
    }

    @Test
    fun `a draft kept by an older app reads as typed in totals`() {
        val json = """{"exercises":[{"exerciseId":"bench","name":"Bench","sharePercent":0,""" +
            """"plan":{},"sets":[{"weightGrams":40000,"reps":8}]}],"bodyWeightGrams":null}"""

        val exercise = Json.decodeFromString(PastDraft.serializer(), json).exercises.single()

        assertEquals(Loading(), exercise.loading)
        assertEquals(listOf(DraftSet(Weight(40_000), 8)), exercise.sets)
    }

    private val day = LocalDate.of(2026, 12, 27)

    private fun millis(zone: ZoneId, date: LocalDate = day, hour: Int = 12) =
        LocalDateTime.of(date, LocalTime.of(hour, 0)).atZone(zone).toInstant()
            .toEpochMilli()

    @Test
    fun `a past workout starts at noon on its day, in the phone's zone`() {
        val zones =
            listOf("Pacific/Kiritimati", "Pacific/Pago_Pago", "UTC").map { ZoneId.of(it) }
        zones.forEach { zone ->
            val start = pastStart(day, zone, null)

            assertEquals(zone.id, millis(zone), start)
            assertEquals(
                zone.id,
                day,
                Instant.ofEpochMilli(start).atZone(zone).toLocalDate()
            )
        }
    }

    @Test
    fun `noon holds on a daylight-saving day and the first of a month`() {
        val madrid = ZoneId.of("Europe/Madrid")
        // The clocks go forward at 2, so noon is 10 in UTC, not 11.
        val spring = LocalDate.of(2026, 3, 29)
        assertEquals(millis(ZoneOffset.UTC, spring, 10), pastStart(spring, madrid, null))
        val first = LocalDate.of(2026, 12, 1)
        assertEquals(millis(madrid, first), pastStart(first, madrid, null))
    }

    @Test
    fun `it starts a second after a later workout that day`() {
        val zone = ZoneId.of("Europe/Madrid")
        val late = millis(zone, hour = 20)
        val early = millis(zone, hour = 8)

        assertEquals(late + 1_000, pastStart(day, zone, late))
        assertEquals(millis(zone), pastStart(day, zone, early))
        assertEquals(millis(zone) + 1_000, pastStart(day, zone, millis(zone)))
    }

    private fun unanswered(vararg sets: DraftSet) = draft(exercise("new", null, sets.toList()))

    private fun PastDraft.newSets() = exercises.single().sets

    @Test
    fun `answering a share keeps only the weights logged under that kind of it`() {
        val plain = unanswered(DraftSet(Weight(40_000), 8, loggedShare = 0))
        val added = unanswered(DraftSet(Weight(10_000), 8, loggedShare = 65))

        assertEquals(listOf(DraftSet(Weight(0), 8)), plain.answerShare("new", 65).newSets())
        assertEquals(listOf(DraftSet(Weight(40_000), 8)), plain.answerShare("new", 0).newSets())
        assertEquals(listOf(DraftSet(Weight(10_000), 8)), added.answerShare("new", 100).newSets())
        assertEquals(listOf(DraftSet(null, 8)), added.answerShare("new", 0).newSets())
    }

    @Test
    fun `a weight entered before the answer is the user's, one only copied is not`() {
        val plain = unanswered(DraftSet(Weight(40_000), 8, loggedShare = 0))

        val typed = plain.changeSet("new", 0, Weight(15_000), 8).answerShare("new", 65)
        assertEquals(listOf(DraftSet(Weight(15_000), 8)), typed.newSets())

        val more = plain.changeSet("new", 0, Weight(40_000), 9).addSet("new", Weight(40_000), 9)
        assertEquals(List(2) { DraftSet(Weight(0), 9) }, more.answerShare("new", 65).newSets())
    }

    @Test
    fun `a change of parts alone unticks, and fills the blanks after it with both`() {
        val start =
            draft(
                exercise("row", 0, listOf(DraftSet(Weight(40_412), 8), DraftSet(null, 8)))
            ).changeSet("row", 0, both, 8)

        assertEquals(listOf(DraftSet(both, 8), DraftSet(both, 8)), start.exercises[0].sets)
        val ticked = start.tickAll()
        assertFalse(ticked.changeSet("row", 0, Weight(40_412), 8).exercises[0].ticked)
        assertEquals(ticked, ticked.changeSet("row", 0, both, 8))
    }

    @Test
    fun `an added set keeps the logged share only with both parts as before`() {
        val start = unanswered(DraftSet(both, 8, loggedShare = 65))

        assertEquals(65, start.addSet("new", both, 8).newSets()[1].loggedShare)
        assertEquals(null, start.addSet("new", Weight(40_412), 8).newSets()[1].loggedShare)
        assertEquals(both, start.addSet("new", both, 8).newSets()[1].weight)
    }

    @Test
    fun `answering a share keeps both parts or neither, both ways`() {
        val plain = unanswered(DraftSet(both, 8, loggedShare = 0))
        val added = unanswered(DraftSet(both, 8, loggedShare = 65))

        assertEquals(listOf(DraftSet(both, 8)), plain.answerShare("new", 0).newSets())
        assertEquals(listOf(DraftSet(Weight(0), 8)), plain.answerShare("new", 65).newSets())
        assertEquals(listOf(DraftSet(both, 8)), added.answerShare("new", 50).newSets())
        assertEquals(listOf(DraftSet(null, 8)), added.answerShare("new", 0).newSets())
    }

    @Test
    fun `a set keeps to the limit, and a part that then doesn't fit goes`() {
        val exercise = exercise("row", 0, emptyList())

        assertEquals(both, exercise.set(both, 8).weight)
        assertEquals(
            Weight(1_000_000, 20_412),
            exercise.set(Weight(2_000_000, 20_412), 8).weight
        )
        assertEquals(
            Weight(1_000_000),
            exercise.set(Weight(2_000_000, 1_500_000), 8).weight
        )
    }

    @Test
    fun `a kept draft comes back with both parts`() {
        val kept =
            draft(
                exercise(
                    "row",
                    null,
                    listOf(DraftSet(both, 8, loggedShare = 65), DraftSet(null, 8))
                )
            )

        val text = Json.encodeToString(PastDraft.serializer(), kept)

        assertEquals(kept, Json.decodeFromString(PastDraft.serializer(), text))
    }

    @Test
    fun `a draft kept by the older app is read, without parts`() {
        // As that app saved it.
        val text =
            """{"exercises":[{"exerciseId":"row","name":"row","sharePercent":null,""" +
                """"plan":{},"sets":[{"weightGrams":40000,"reps":8,"loggedShare":65},""" +
                """{"weightGrams":null,"reps":8}]}],"bodyWeightGrams":70000}"""

        assertEquals(
            draft(
                exercise(
                    "row",
                    null,
                    listOf(DraftSet(Weight(40_000), 8, loggedShare = 65), DraftSet(null, 8))
                )
            ),
            Json.decodeFromString(PastDraft.serializer(), text)
        )
    }

    @Test
    fun `a kept draft keeps each exercise's unit`() {
        val kept = draft(exercise("row", 0, listOf(DraftSet(both, 8))).copy(unit = WeightUnit.LBS))
        val text = Json.encodeToString(PastDraft.serializer(), kept)

        assertEquals(kept, Json.decodeFromString(PastDraft.serializer(), text))
    }
}
