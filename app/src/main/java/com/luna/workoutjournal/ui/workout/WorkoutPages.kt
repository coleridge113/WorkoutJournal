package com.luna.workoutjournal.ui.workout

import com.luna.workoutjournal.domain.ExerciseProgress
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.PreFill
import com.luna.workoutjournal.domain.SetValues
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WeightBox
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.domain.WorkoutDetail
import com.luna.workoutjournal.domain.WorkoutExercise
import com.luna.workoutjournal.domain.WorkoutSet
import com.luna.workoutjournal.domain.countsBodyWeight
import com.luna.workoutjournal.domain.earnedWeight
import com.luna.workoutjournal.domain.holdingBar
import com.luna.workoutjournal.domain.nextSetNumber
import com.luna.workoutjournal.domain.nextUnfinished
import com.luna.workoutjournal.domain.preFill
import com.luna.workoutjournal.domain.readableWeight
import com.luna.workoutjournal.domain.readsAs
import com.luna.workoutjournal.domain.sameWeightMeaning
import com.luna.workoutjournal.domain.stayOrNext
import com.luna.workoutjournal.domain.stepUp
import com.luna.workoutjournal.domain.typed
import com.luna.workoutjournal.domain.volumeGoal
import com.luna.workoutjournal.ui.playlists.PlanField
import com.luna.workoutjournal.ui.playlists.typedPlan

// What the workout screen shows, worked out from the workout as read and what is
// being done on the screen.

internal fun question(detail: WorkoutDetail, screen: Screen): WorkoutQuestion? = screen.asked
    ?: WorkoutQuestion.Stale(
        detail.playlistName,
        detail.date,
        screen.saveFailed,
        onlyWarmUps = detail.onlyWarmUps
    ).takeIf { screen.stale }

/** Sets are logged and every one is a warm-up. */
internal val WorkoutDetail.onlyWarmUps: Boolean
    get() = loggedCount > 0 && volumeGrams == null

internal fun bodyWeight(
    exercise: ShownExercise,
    screen: Screen,
    weight: BodyWeightAsk,
    current: Long?
): BodyWeightQuestion? {
    val unprompted = !weight.answered &&
        current == null &&
        exercise.countsBodyWeight &&
        !screen.stale &&
        screen.asked == null
    if (!weight.open && !unprompted) return null
    return weight.question(current)
}

/** The exercise [after] has put in place of [shownId], for all or the rest of its sets. */
internal fun WorkoutDetail.replacement(shownId: String?, after: WorkoutDetail): String? {
    val index = exercises.indexOfFirst { it.exerciseId == shownId }
    val old = exercises.getOrNull(index) ?: return null
    val kept = after.exercises.firstOrNull { it.exerciseId == shownId }
    // Only a swap takes planned sets away.
    if (kept != null && kept.plan.sets >= old.plan.sets) return null
    val place = if (kept == null) index else index + 1
    return after.exercises.getOrNull(place)?.exerciseId?.takeUnless { lists(it) }
}

/**
 * What comes after a set of [exerciseId], by today's list; null with every
 * planned set done. [logged] is a set just saved, which may not be read yet.
 */
internal fun WorkoutDetail.nextSet(exerciseId: String, logged: Int? = null): NextSet? {
    val numbers = exercises.associate { exercise ->
        val read = exercise.sets.map { it.setNumber }
        val unread = logged?.takeIf { exercise.exerciseId == exerciseId }
        exercise.exerciseId to (read + listOfNotNull(unread)).toSet()
    }
    val progress = exercises.map {
        ExerciseProgress(it.exerciseId, it.plan.sets, numbers.getValue(it.exerciseId).size)
    }
    val id = stayOrNext(progress, exerciseId)
    val exercise = exercises.firstOrNull { it.exerciseId == id } ?: return null
    return NextSet(exercise.name, nextSetNumber(numbers.getValue(exercise.exerciseId)))
}

/** The exercise of the last set, or the next unfinished one if that is done. */
internal fun WorkoutDetail.openingExercise(): String? {
    val last = newestSetExercise()
        ?: return nextUnfinished(progress(), "") ?: exercises.firstOrNull()?.exerciseId
    return stayOrNext(progress(), last.exerciseId) ?: last.exerciseId
}

/** The exercise of the newest set, of either kind. */
internal fun WorkoutDetail.newestSetExercise(): WorkoutExercise? = exercises
    .filter { it.logged().isNotEmpty() }
    .maxByOrNull { exercise -> exercise.logged().maxOf { it.sequence } }

/** Both kinds, in no set order. */
internal fun WorkoutExercise.logged() = sets + warmUps

/** What the rest after [newest]'s last set leads to. */
internal fun WorkoutDetail.nextAfter(newest: WorkoutExercise): NextSet? {
    val last = newest.logged().maxBy { it.sequence }
    return restLeadsTo(newest, warmUp = last.isWarmUp)
}

/**
 * What the rest after a set of [exercise] leads to. After a warm-up it is the next
 * working set of the same exercise, even on an extra row, unless none is planned,
 * as on one swapped out after warm-ups. [logged] is as for [nextSet].
 */
internal fun WorkoutDetail.restLeadsTo(
    exercise: WorkoutExercise,
    warmUp: Boolean,
    logged: Int? = null
): NextSet? = if (warmUp && exercise.plan.sets > 0) {
    NextSet(exercise.name, exercise.nextNumber())
} else {
    nextSet(exercise.exerciseId, logged)
}

internal fun WorkoutDetail.progress() =
    exercises.map { ExerciseProgress(it.exerciseId, it.plan.sets, it.sets.size) }

/** The sets in all of these exercises' lists. */
internal fun List<List<WorkoutSet>>.setCount() = sumOf { it.size }

internal fun WorkoutDetail.lists(exerciseId: String) = exercises.any { it.exerciseId == exerciseId }

internal fun WorkoutExercise.nextNumber() = sets.nextNumber()

internal fun WorkoutExercise.nextWarmUpNumber() = warmUps.nextNumber()

internal fun WorkoutExercise.warmUpOn(screen: Screen) =
    screen.warmUp == WarmUpOn(exerciseId, nextWarmUpNumber())

/** How it is loaded: what was chosen here, else what is saved. */
internal fun WorkoutExercise.loadingOn(screen: Screen) = screen.loadings[exerciseId] ?: loading

/** The exercise's own unit, else the app's. */
internal fun WorkoutExercise.shownUnit(appUnit: WeightUnit) = unit ?: appUnit

/** The bar under the boxes; null where they hold totals. */
internal fun WorkoutExercise.barOn(screen: Screen, appUnit: WeightUnit): Long? =
    loadingOn(screen).barFor(shownUnit(appUnit), sharePercent)

internal fun WorkoutExercise.otherBoxOn() = OtherBoxOn(exerciseId, logged().size)

/** The number an exercise's next set takes, after these. */
internal fun List<WorkoutSet>.nextNumber() = nextSetNumber(map { it.setNumber })

internal fun WorkoutExercise.plannedDone() = sets.size >= plan.sets

internal fun WorkoutExercise.extraOpen(screen: Screen) =
    plannedDone() && screen.extraSets[exerciseId] == nextNumber()

/**
 * What was changed here for the next set. A weight changed before body weight
 * use did isn't one of them.
 */
internal fun WorkoutExercise.changedNumbers(screen: Screen): Set<PlanField> {
    val draft = draft(screen) ?: return emptySet()
    return if (meantFor(draft.sharePercent)) draft.changed else draft.changed - PlanField.Weight
}

private fun WorkoutExercise.draft(screen: Screen) =
    screen.drafts[exerciseId]?.takeIf { it.setNumber == nextNumber() }

/** A weight being typed since before body weight use changed. */
internal fun WorkoutExercise.outdated(typing: Typing) =
    typing.field == PlanField.Weight && !meantFor(typing.sharePercent)

private fun WorkoutExercise.meantFor(share: Int?) = sameWeightMeaning(share, sharePercent)

/**
 * The next set's numbers: what was changed here, over the pre-fill, with a weight
 * below the bar raised to it.
 */
internal fun WorkoutExercise.numbers(screen: Screen, appUnit: WeightUnit): PreFill {
    val next = nextNumber()
    val filled = preFill(
        setNumber = next,
        lastTimeSets = lastTimeSets,
        todaySets = sets.map {
            SetValues(it.setNumber, it.weight, it.reps, it.sharePercent)
        },
        planned = PreFill(plan.weightGrams?.let(::Weight), plan.reps),
        sharePercent = sharePercent
    )
    val changed = changedNumbers(screen)
    val draft = draft(screen)?.numbers
    val bar = barOn(screen, appUnit)
    fun PreFill.held() = copy(weight = weight?.holdingBar(bar, shownUnit(appUnit)))
    // Held before anything typed goes on, as it is when the text is committed.
    val numbers = PreFill(
        weight = if (PlanField.Weight in changed) draft?.weight else filled.weight,
        reps = if (PlanField.Reps in changed) draft?.reps else filled.reps
    ).held()
    // What is in a box being typed counts already, so the log button follows it.
    val typing = screen.typing?.takeIf { it.exerciseId == exerciseId && !outdated(it) }
    val typed = typing?.text?.let {
        numbers.typed(typing.field, it, typing.box, logged = earnedBeforeFirstSet())
    } ?: numbers
    return typed.held()
}

/** A weight box holds text that is no number, so there is no weight to log. */
internal fun WorkoutExercise.unreadable(screen: Screen): Boolean {
    val typing = screen.typing?.takeIf { it.exerciseId == exerciseId } ?: return false
    if (typing.field != PlanField.Weight || outdated(typing)) return false
    return typing.text?.let { !readableWeight(it) } == true
}

/** Last time's weight if it has earned a heavier one, before the first set only. */
internal fun WorkoutExercise.earnedBeforeFirstSet(): Weight? {
    if (nextNumber() != 1 || plannedDone()) return null
    return earnedWeight(lastTimeSets, lastTimePlan, plan, sharePercent)
}

/** The weight the "go heavier" hint steps up from, while the box holds it. */
internal fun WorkoutExercise.heavierFrom(screen: Screen, appUnit: WeightUnit): Weight? {
    if (warmUpOn(screen)) return null
    return earnedBeforeFirstSet()?.takeIf { it == numbers(screen, appUnit).weight }
}

/** The weight the hint offers, one step up from [from]. */
internal fun weightAbove(from: Weight, main: WeightBox): Weight = from.stepUp(main)

/** The box that is typed and stepped where there is one box only. */
internal val WeightUnit.mainBox: WeightBox get() = WeightBox(this, this, null)

/** These numbers, with [other] exactly where the weight reads the same as it. */
internal fun PreFill.readingAs(other: Weight?, shown: WeightUnit): PreFill {
    if (other == null || weight?.readsAs(other, shown) != true) return this
    return copy(weight = other)
}

/**
 * What [text], typed into [field], makes of these numbers. A weight goes into
 * [box], which only a weight needs, and one that reads as [logged] is that weight.
 */
internal fun PreFill.typed(
    field: PlanField,
    text: String,
    box: WeightBox?,
    logged: Weight? = null
): PreFill = if (field == PlanField.Weight) {
    val into = checkNotNull(box)
    copy(weight = weight.typed(into, text, logged)).readingAs(logged, into.shown)
} else {
    copy(reps = typedPlan(Plan(reps = reps), field, text, unit = null).reps)
}

internal fun page(detail: WorkoutDetail, screen: Screen): WorkoutPage? {
    val index = detail.exercises.indexOfFirst { it.exerciseId == screen.selected }
    val exercise = detail.exercises.getOrNull(index) ?: return null
    val volume = detail.volumeGrams
    return WorkoutPage(
        playlistName = detail.playlistName,
        volumeGrams = volume,
        volume = volumeGoal(volume, detail.earlierVolumes),
        tabs = detail.exercises.map {
            ExerciseTab(
                exerciseId = it.exerciseId,
                name = it.name,
                loggedSets = it.sets.size,
                plannedSets = it.plan.sets,
                selected = it === exercise
            )
        },
        exercise = shown(detail, exercise, index, screen),
        canUndo = detail.loggedCount > 0
    )
}

internal fun shown(
    detail: WorkoutDetail,
    exercise: WorkoutExercise,
    index: Int,
    screen: Screen
): ShownExercise {
    val next = exercise.nextNumber()
    val numbers = exercise.numbers(screen, detail.unit)
    val extra = exercise.extraOpen(screen)
    val read = button(detail, exercise, numbers, extra, exercise.warmUpOn(screen))
    val button = if (read is MainButton.Log && exercise.unreadable(screen)) {
        read.copy(enabled = false)
    } else {
        read
    }
    val warmUp = (button as? MainButton.Log)?.warmUp == true
    val logging = button is MainButton.Log || button == MainButton.AddBodyWeight
    val rowCount = maxOf(exercise.plan.sets, if (extra) next else next - 1)
    return ShownExercise(
        id = exercise.exerciseId,
        name = exercise.name,
        number = index + 1,
        count = detail.exercises.size,
        sharePercent = exercise.sharePercent,
        bodyWeightGrams =
            detail.bodyWeightGrams.takeIf { countsBodyWeight(exercise.sharePercent) },
        rows = (1..rowCount).map { number ->
            SetRow(
                number = number,
                lastTime = exercise.lastTimeSets.firstOrNull { it.setNumber == number },
                today = exercise.sets.firstOrNull { it.setNumber == number },
                isNext = logging && !warmUp && number == next
            )
        },
        weight = numbers.weight,
        reps = numbers.reps,
        button = button,
        canAddSet = exercise.plannedDone() && !extra,
        canSwap = !exercise.plannedDone(),
        canRemove = exercise.logged().isEmpty() && detail.exercises.size > 1,
        warmUps = exercise.warmUps,
        warmUp = warmUp,
        note = exercise.note,
        heavierFrom = exercise.heavierFrom(screen, detail.unit),
        unit = exercise.unit,
        shownUnit = exercise.shownUnit(detail.unit),
        mixing = screen.otherBox == exercise.otherBoxOn(),
        barGrams = exercise.barOn(screen, detail.unit),
        offersPerSide = !countsBodyWeight(exercise.sharePercent)
    )
}

internal fun button(
    detail: WorkoutDetail,
    exercise: WorkoutExercise,
    numbers: PreFill,
    extra: Boolean,
    warmUp: Boolean
): MainButton {
    if (exercise.plannedDone() && !extra) {
        val next = nextUnfinished(detail.progress(), exercise.exerciseId)
            ?: return MainButton.Finish
        return MainButton.Next(next, detail.exercises.first { it.exerciseId == next }.name)
    }
    val share = exercise.sharePercent
    if (countsBodyWeight(share) && detail.bodyWeightGrams == null) {
        return MainButton.AddBodyWeight
    }
    val enabled = share != null &&
        numbers.reps != null &&
        // A blank weight is nothing added to the body's.
        (numbers.weight != null || countsBodyWeight(share))
    val number = if (warmUp) exercise.nextWarmUpNumber() else exercise.nextNumber()
    return MainButton.Log(number, enabled, warmUp)
}
