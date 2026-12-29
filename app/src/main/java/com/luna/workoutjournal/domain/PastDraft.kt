package com.luna.workoutjournal.domain

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * A workout being added to a past day, before it is saved. Change one with the
 * functions here: each gives a new draft, and an edit that changes nothing gives
 * an equal one.
 */
@Serializable
data class PastDraft(
    val exercises: List<DraftExercise>,
    /** That day's; null until it is given. */
    val bodyWeightGrams: Long?,
    /** Whether anything was changed since it was filled in. */
    val changed: Boolean = false
) {
    /** Of every set, ticked or not; a blank weight counts 0. */
    val volumeGrams: Long
        get() =
            exercises.sumOf { exercise ->
                exercise.sets.sumOf {
                    setVolumeGrams(
                        it.weight?.grams ?: 0,
                        it.reps,
                        bodyWeightGrams ?: 0,
                        exercise.sharePercent ?: 0
                    )
                }
            }

    /** The first thing that still keeps it from being saved. */
    val left: SaveState
        get() {
            val blanks = exercises.sumOf { exercise ->
                exercise.sets.count { it.weight == null }
            }
            val unticked = exercises.count { !it.ticked }
            return when {
                exercises.isEmpty() -> SaveState.NoExercises
                blanks > 0 -> SaveState.BlankWeights(blanks)
                exercises.any { needsBodyWeight(it) } -> SaveState.BodyWeightNeeded
                unticked == 0 -> SaveState.Ready
                unticked == exercises.size && unticked > 1 -> SaveState.TickAll(unticked)
                else -> SaveState.TickMore(unticked)
            }
        }

    /** The place of the first set with a blank weight, or null. */
    fun firstBlank(exerciseId: String): Int? = exercises
        .firstOrNull { it.exerciseId == exerciseId }
        ?.sets
        ?.indexOfFirst { it.weight == null }
        ?.takeIf { it >= 0 }

    /**
     * Gives the set at [index] these numbers. A null weight is 0 with body weight,
     * and otherwise leaves it as it is. A new weight also fills the blank sets
     * after it.
     */
    fun changeSet(exerciseId: String, index: Int, weight: Weight?, reps: Int): PastDraft =
        edit(exerciseId) { exercise ->
            val old = exercise.sets[index]
            val kept = old.weight.takeUnless { exercise.countsBodyWeight }
            // A weight left as it was is still the one logged.
            val new = exercise.set(weight ?: kept, reps).let {
                if (it.weight == old.weight) {
                    it.copy(loggedShare = old.loggedShare)
                } else {
                    it
                }
            }
            if (new == old) {
                exercise
            } else {
                val entered = new.weight.takeIf { it != old.weight }
                val sets =
                    exercise.sets.mapIndexed { place, set ->
                        when {
                            place == index -> new

                            place > index && set.weight == null ->
                                set.copy(weight = entered, loggedShare = null)

                            else -> set
                        }
                    }
                exercise.copy(sets = sets, ticked = false)
            }
        }

    fun addSet(exerciseId: String, weight: Weight?, reps: Int): PastDraft = edit(exerciseId) {
        val last = it.sets.lastOrNull()
        val copied = last?.loggedShare.takeIf { _ -> weight == last?.weight }
        val added = it.set(weight, reps).copy(loggedShare = copied)
        it.copy(sets = it.sets + added, ticked = false)
    }

    /** The only set takes the exercise with it. One already gone changes nothing. */
    fun removeSet(exerciseId: String, index: Int): PastDraft {
        val exercise = exercises.firstOrNull { it.exerciseId == exerciseId }
        if (exercise == null || index !in exercise.sets.indices) return this
        if (exercise.sets.size == 1) return removeExercise(exerciseId)
        return edit(exerciseId) {
            it.copy(sets = it.sets.filterIndexed { place, _ -> place != index }, ticked = false)
        }
    }

    /**
     * Ticks or unticks an exercise. One with a blank weight, an unknown share or a
     * body weight still needed can't be ticked.
     */
    fun tick(exerciseId: String): PastDraft = edit(exerciseId) {
        val countable =
            it.sharePercent != null &&
                !needsBodyWeight(it) &&
                it.sets.none { set -> set.weight == null }
        if (it.ticked || countable) it.copy(ticked = !it.ticked) else it
    }

    fun removeExercise(exerciseId: String): PastDraft =
        changedTo(copy(exercises = exercises.filterNot { it.exerciseId == exerciseId }))

    /** Adds those not there yet to the end, unticked. */
    fun append(added: List<DraftExercise>): PastDraft {
        val there = exercises.map { it.exerciseId }.toSet()
        val new = added.filterNot { it.exerciseId in there }.map { it.copy(ticked = false) }
        return changedTo(copy(exercises = exercises + new))
    }

    /** Within the limits. A new one unticks every body-weight exercise. */
    fun setBodyWeight(grams: Long): PastDraft {
        val kept = grams.coerceIn(BODY_WEIGHT_GRAMS)
        if (kept == bodyWeightGrams) return this
        return changedTo(
            copy(
                bodyWeightGrams = kept,
                exercises = exercises.map {
                    if (it.countsBodyWeight) it.copy(ticked = false) else it
                }
            )
        )
    }

    /**
     * A body-weight exercise has no blanks: nothing added is 0. A weight logged
     * under the other kind of body weight use goes. One with no [DraftSet.loggedShare]
     * was filled in under the share the exercise had then, which may have arrived
     * after the question was answered.
     */
    fun answerShare(exerciseId: String, percent: Int): PastDraft = edit(exerciseId) { exercise ->
        if (exercise.sharePercent == percent) {
            exercise
        } else {
            val answered =
                exercise.copy(sharePercent = percent, ticked = false, shareAnswered = true)
            answered.copy(
                sets = answered.sets.map { set ->
                    val logged = set.loggedShare ?: exercise.sharePercent
                    val kept = set.weight.takeIf {
                        logged == null || sameWeightMeaning(logged, percent)
                    }
                    answered.set(kept, set.reps)
                }
            )
        }
    }

    private fun needsBodyWeight(exercise: DraftExercise) =
        exercise.countsBodyWeight && bodyWeightGrams == null

    private fun edit(exerciseId: String, change: (DraftExercise) -> DraftExercise) = changedTo(
        copy(exercises = exercises.map { if (it.exerciseId == exerciseId) change(it) else it })
    )

    private fun changedTo(new: PastDraft) = if (new == this) this else new.copy(changed = true)
}

/** One exercise of a [PastDraft]. A null share is unknown. */
@Serializable
data class DraftExercise(
    val exerciseId: String,
    val name: String,
    val sharePercent: Int?,
    val plan: Plan,
    val sets: List<DraftSet>,
    val ticked: Boolean = false,
    /** The share was answered on the way here, so saving keeps it. */
    val shareAnswered: Boolean = false,
    /** The exercise's own when the draft was filled in; null is the app's. */
    val unit: WeightUnit? = null,
    /** As [unit]; a draft kept by an older app is typed in totals. */
    val loading: Loading = Loading()
) {
    val countsBodyWeight: Boolean get() = countsBodyWeight(sharePercent)

    /** A set of it with these numbers, within the limits. */
    fun set(weight: Weight?, reps: Int): DraftSet {
        val kept = weight?.let { weightOf(it.grams.coerceIn(WEIGHT_GRAMS), it.lbPartGrams) }
        return DraftSet(
            kept ?: Weight(0).takeIf { countsBodyWeight },
            checkNotNull(Plan().withReps(reps).reps)
        )
    }
}

/**
 * A null weight is blank. [loggedShare] is what the weight was logged under,
 * kept only while the exercise's share is unknown.
 */
@Serializable(with = DraftSetSerializer::class)
data class DraftSet(val weight: Weight?, val reps: Int, val loggedShare: Int? = null)

/**
 * A [DraftSet] as it is saved, the weight's two numbers side by side. Drafts kept
 * by an older app have no lb part.
 */
@Serializable
private data class SavedDraftSet(
    val weightGrams: Long?,
    val reps: Int,
    val loggedShare: Int? = null,
    val lbPartGrams: Long? = null
)

private object DraftSetSerializer : KSerializer<DraftSet> {
    private val saved = SavedDraftSet.serializer()

    override val descriptor: SerialDescriptor = saved.descriptor

    override fun serialize(encoder: Encoder, value: DraftSet) = encoder.encodeSerializableValue(
        saved,
        SavedDraftSet(
            value.weight?.grams,
            value.reps,
            value.loggedShare,
            value.weight?.lbPartGrams
        )
    )

    override fun deserialize(decoder: Decoder): DraftSet {
        val set = decoder.decodeSerializableValue(saved)
        val weight = set.weightGrams?.let { weightOf(it, set.lbPartGrams) }
        return DraftSet(weight, set.reps, set.loggedShare)
    }
}

/** What the save bar says. */
sealed interface SaveState {
    data object NoExercises : SaveState

    /** [count] sets have a blank weight. */
    data class BlankWeights(val count: Int) : SaveState

    data object BodyWeightNeeded : SaveState

    /** None of the [count] exercises, two or more, is ticked. */
    data class TickAll(val count: Int) : SaveState

    data class TickMore(val count: Int) : SaveState

    data object Ready : SaveState
}

private val NOON = LocalTime.NOON
private const val AFTER_MILLIS = 1_000L

/**
 * When a workout added to [day] starts: noon in [zone], or a second after
 * [latestThatDay], that day's latest finished start, if that is later.
 */
fun pastStart(day: LocalDate, zone: ZoneId, latestThatDay: Long?): Long {
    val noon = day.atTime(NOON).atZone(zone).toInstant().toEpochMilli()
    return maxOf(noon, latestThatDay?.plus(AFTER_MILLIS) ?: noon)
}
