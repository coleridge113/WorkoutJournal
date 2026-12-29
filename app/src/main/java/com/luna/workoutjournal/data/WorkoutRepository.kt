package com.luna.workoutjournal.data

import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import com.luna.workoutjournal.data.db.AppDatabase
import com.luna.workoutjournal.data.db.LoggedSetEntity
import com.luna.workoutjournal.data.db.PlaylistExerciseEntity
import com.luna.workoutjournal.data.db.SETTINGS_SYNC_ID
import com.luna.workoutjournal.data.db.SyncKind
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.data.db.WorkoutExerciseEntity
import com.luna.workoutjournal.data.db.current
import com.luna.workoutjournal.data.db.getVisible
import com.luna.workoutjournal.data.db.weight
import com.luna.workoutjournal.domain.BODY_WEIGHT_GRAMS
import com.luna.workoutjournal.domain.FinishResult
import com.luna.workoutjournal.domain.OpenWorkout
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.Rating
import com.luna.workoutjournal.domain.SetValues
import com.luna.workoutjournal.domain.StartResult
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WorkoutDetail
import com.luna.workoutjournal.domain.WorkoutExercise
import com.luna.workoutjournal.domain.WorkoutSet
import com.luna.workoutjournal.domain.isStale
import com.luna.workoutjournal.domain.nextSetNumber
import com.luna.workoutjournal.domain.rateWorkout
import com.luna.workoutjournal.domain.restLength
import com.luna.workoutjournal.domain.setVolumeGrams
import com.luna.workoutjournal.domain.swapSplit
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

interface WorkoutRepository {
    /** The unfinished workout, if there is one. */
    val openWorkout: Flow<OpenWorkout?>

    /**
     * Starts a workout with its own copy of the playlist's exercises, or resumes
     * the one open for it. An open workout without sets is dropped first.
     */
    suspend fun start(playlistId: String): StartResult

    /**
     * Both happen or neither. Nothing is finished if the playlist can't start, or
     * if only warm-ups are logged, which answers [StartResult.OtherOpen].
     */
    suspend fun finishAndStart(openWorkoutId: String, playlistId: String): StartResult

    /**
     * Deletes the unfinished workout and starts the playlist, both or neither.
     * One with a working set by now is kept, and answers [StartResult.OtherOpen].
     */
    suspend fun discardAndStart(openWorkoutId: String, playlistId: String): StartResult

    /** Null once the workout is finished or gone. */
    fun workout(id: String): Flow<WorkoutDetail?>

    /** The exercises in today's list; none once the workout is finished or gone. */
    fun exerciseIds(workoutId: String): Flow<Set<String>>

    /**
     * False, saving nothing, unless [setNumber] is the exercise's next one of its
     * kind, warm-up or not. The exercise must be in today's list. The set takes
     * [sharePercent], the one its weight was read with; null takes the exercise's.
     */
    suspend fun logSet(
        workoutId: String,
        exerciseId: String,
        setNumber: Int,
        weight: Weight,
        reps: Int,
        warmUp: Boolean = false,
        sharePercent: Int? = null
    ): Boolean

    /** Changes the weight and reps of a set in an unfinished workout, and nothing else. */
    suspend fun correctSet(setId: String, weight: Weight, reps: Int)

    /**
     * Saves the answered [shares] and adds [exerciseIds] to the end of today's
     * list in that order, skipping any already there and any deleted. False,
     * changing nothing, if a share would still be unknown.
     */
    suspend fun addExercises(
        workoutId: String,
        exerciseIds: List<String>,
        shares: Map<String, Int>
    ): Boolean

    /**
     * Puts [newId] in the place of [oldId] for today. An exercise with sets of
     * either kind stays, planned for the working sets done, and the new one follows
     * it with the sets left.
     * False, changing nothing, if [oldId] isn't there or has no sets left, [newId]
     * is already there or deleted, or its share would be unknown.
     */
    suspend fun swapExercise(
        workoutId: String,
        oldId: String,
        newId: String,
        shares: Map<String, Int>
    ): Boolean

    /**
     * False, changing nothing, if it has sets, is the only one in today's list or
     * isn't there.
     */
    suspend fun removeExercise(workoutId: String, exerciseId: String): Boolean

    /**
     * Saves the body weight, within [BODY_WEIGHT_GRAMS], and counts it for the
     * unfinished workout's sets too.
     */
    suspend fun setBodyWeight(grams: Long)

    suspend fun undoLastSet(workoutId: String)

    suspend fun finish(workoutId: String): FinishResult

    /** Deletes an unfinished workout and its sets. A finished one stays. */
    suspend fun discard(workoutId: String)

    /** As [discard], but only if nothing was logged. */
    suspend fun discardIfEmpty(workoutId: String)
}

class RoomWorkoutRepository(
    private val database: AppDatabase,
    private val now: () -> Instant,
    private val zone: () -> ZoneId
) : WorkoutRepository {
    private val workouts = database.workoutDao()
    private val settings = database.settingsDao()
    private val sync = database.syncDao()

    override val openWorkout: Flow<OpenWorkout?> get() = workouts.openSummary()

    override suspend fun start(playlistId: String): StartResult =
        database.withWriteTransaction { startNow(playlistId) }

    override suspend fun finishAndStart(openWorkoutId: String, playlistId: String): StartResult =
        database.withWriteTransaction {
            if (startable(playlistId).isEmpty()) {
                StartResult.CannotStart
            } else {
                val open = workouts.open()?.takeIf { it.id == openWorkoutId }
                if (open != null && finishOpen(open) == FinishResult.OnlyWarmUps) {
                    otherOpen(open)
                } else {
                    startNow(playlistId)
                }
            }
        }

    override suspend fun discardAndStart(openWorkoutId: String, playlistId: String): StartResult =
        database.withWriteTransaction {
            if (startable(playlistId).isEmpty()) {
                return@withWriteTransaction StartResult.CannotStart
            }
            val open = workouts.open()?.takeIf { it.id == openWorkoutId }
            if (open != null && workouts.sets(open.id).hasWorkingSet()) {
                return@withWriteTransaction otherOpen(open)
            }
            open?.let { workouts.delete(it) }
            startNow(playlistId)
        }

    override suspend fun discard(workoutId: String) {
        database.withWriteTransaction {
            openWorkoutWith(workoutId)?.let { workouts.delete(it) }
        }
    }

    override suspend fun discardIfEmpty(workoutId: String) {
        database.withWriteTransaction {
            openWorkoutWith(workoutId)
                ?.takeIf { !workouts.hasSets(it.id) }
                ?.let { workouts.delete(it) }
        }
    }

    /** Only inside a write transaction. */
    private suspend fun startNow(playlistId: String): StartResult {
        val open = workouts.open()
        val openHasSets = open != null && workouts.hasSets(open.id)
        // An empty one from another day isn't resumed: it would keep that date.
        if (open != null && open.playlistId == playlistId &&
            (openHasSets || !isStale(open.startedAt, now().toEpochMilli()))
        ) {
            return StartResult.Started(open.id)
        }

        val entries = startable(playlistId)
        if (entries.isEmpty()) return StartResult.CannotStart
        if (open != null) {
            if (openHasSets) return otherOpen(open)
            workouts.delete(open)
        }
        return StartResult.Started(create(playlistId, entries))
    }

    private suspend fun otherOpen(open: WorkoutEntity) = StartResult.OtherOpen(
        workoutId = open.id,
        playlistName = checkNotNull(database.playlistDao().get(open.playlistId)).name,
        canFinish = workouts.sets(open.id).hasWorkingSet()
    )

    /** What a workout of this playlist would hold: nothing once it is deleted. */
    private suspend fun startable(playlistId: String): List<PlaylistExerciseEntity> {
        if (database.playlistDao().getVisible(playlistId) == null) return emptyList()
        return database.playlistDao().exercises(playlistId)
    }

    /** Only inside a write transaction. */
    private suspend fun create(playlistId: String, entries: List<PlaylistExerciseEntity>): String {
        val startedAt = now()
        val workout =
            WorkoutEntity(
                id = newId(),
                playlistId = playlistId,
                date = startedAt.atZone(zone()).toLocalDate(),
                startedAt = startedAt.toEpochMilli()
            )
        workouts.insert(workout)
        entries.forEachIndexed { position, entry ->
            workouts.insert(
                WorkoutExerciseEntity(
                    id = newId(),
                    workoutId = workout.id,
                    exerciseId = entry.exerciseId,
                    position = position,
                    plannedSets = entry.plannedSets,
                    plannedReps = entry.plannedReps,
                    plannedWeightGrams = entry.plannedWeightGrams,
                    restSeconds = entry.restSeconds
                )
            )
        }
        return workout.id
    }

    override fun workout(id: String): Flow<WorkoutDetail?> = database.invalidationTracker
        .createFlow(*WORKOUT_TABLES)
        .map { database.withReadTransaction { detail(id) } }
        .distinctUntilChanged()

    override fun exerciseIds(workoutId: String): Flow<Set<String>> =
        workouts.openExerciseIds(workoutId).map { it.toSet() }

    /** Only inside a transaction. */
    private suspend fun detail(workoutId: String): WorkoutDetail? {
        val workout = openWorkoutWith(workoutId) ?: return null
        val saved = settings.current()
        val logged = workouts.sets(workoutId)
        val sets = logged.groupBy { it.exerciseId }
        val exercises =
            workouts.exercises(workoutId).map { entry ->
                val exercise = checkNotNull(database.exerciseDao().get(entry.exerciseId))
                val (warmUps, working) =
                    sets[entry.exerciseId].orEmpty()
                        .sortedBy { it.setNumber }
                        .partition { it.isWarmUp }
                val lastTime = workouts.lastTimeSets(entry.exerciseId)
                // Another workout than the sets' means a later one missed it.
                val listed =
                    lastTime.firstOrNull()?.let { set ->
                        workouts.lastListed(entry.exerciseId)
                            ?.takeIf { it.workoutId == set.workoutId }
                    }
                WorkoutExercise(
                    exerciseId = entry.exerciseId,
                    name = exercise.name,
                    sharePercent = exercise.bodyWeightSharePercent,
                    plan = entry.toPlan(),
                    restSeconds = restLength(entry.restSeconds, saved.defaultRestSeconds),
                    sets = working.map { it.toWorkoutSet() },
                    lastTimeSets = lastTime.map { it.toValues() },
                    warmUps = warmUps.map { it.toWorkoutSet() },
                    note = exercise.note,
                    lastTimePlan = listed?.toPlan(),
                    unit = exercise.weightUnit,
                    loading = exercise.loading()
                )
            }
        return WorkoutDetail(
            id = workoutId,
            playlistName = checkNotNull(database.playlistDao().get(workout.playlistId)).name,
            date = workout.date,
            // By the order logged, as in the open workout's summary.
            lastActivity = logged.lastOrNull()?.loggedAt ?: workout.startedAt,
            bodyWeightGrams = saved.bodyWeightGrams,
            earlierVolumes = workouts.finishedVolumes(workout.playlistId),
            exercises = exercises,
            unit = saved.unit
        )
    }

    override suspend fun logSet(
        workoutId: String,
        exerciseId: String,
        setNumber: Int,
        weight: Weight,
        reps: Int,
        warmUp: Boolean,
        sharePercent: Int?
    ): Boolean {
        requireSetValues(weight, reps)
        sharePercent?.let(::requireShare)
        return database.withWriteTransaction {
            unfinished(workoutId)
            require(workouts.exercises(workoutId).any { it.exerciseId == exerciseId }) {
                "Not in today's list"
            }
            val share = sharePercent ?: requireNotNull(
                database.exerciseDao().get(exerciseId)?.bodyWeightSharePercent
            ) { "Body-weight share unknown" }
            val bodyWeight = settings.get()?.bodyWeightGrams
            require(share == 0 || bodyWeight != null) { "Body weight missing" }

            val sets = workouts.sets(workoutId)
            val ofItsKind = sets.filter { it.exerciseId == exerciseId && it.isWarmUp == warmUp }
            val expected = setNumber == nextSetNumber(ofItsKind.map { it.setNumber })
            if (expected) {
                workouts.insert(
                    LoggedSetEntity(
                        id = newId(),
                        workoutId = workoutId,
                        exerciseId = exerciseId,
                        setNumber = setNumber,
                        weightGrams = weight.grams,
                        lbPartGrams = weight.lbPartGrams,
                        reps = reps,
                        bodyWeightGrams = bodyWeight ?: 0,
                        sharePercent = share,
                        loggedAt = now().toEpochMilli(),
                        sequence = (sets.lastOrNull()?.sequence ?: 0) + 1,
                        isWarmUp = warmUp
                    )
                )
            }
            expected
        }
    }

    override suspend fun correctSet(setId: String, weight: Weight, reps: Int) {
        requireSetValues(weight, reps)
        val corrected =
            workouts.correctOpenSet(setId, weight.grams, weight.lbPartGrams, reps)
        require(corrected == 1) { "No set of an unfinished workout" }
    }

    override suspend fun addExercises(
        workoutId: String,
        exerciseIds: List<String>,
        shares: Map<String, Int>
    ): Boolean = database.withWriteTransaction {
        unfinished(workoutId)
        database.exerciseDao().appendNew(
            workouts.exercises(workoutId).map { ListEntry(it.exerciseId, it.position) },
            exerciseIds,
            shares,
            { sync.markNow(SyncKind.EXERCISE, it, now) }
        ) { added, start ->
            val plan = Plan()
            added.forEachIndexed { index, exerciseId ->
                workouts.insert(
                    WorkoutExerciseEntity(
                        id = newId(),
                        workoutId = workoutId,
                        exerciseId = exerciseId,
                        position = start + index,
                        plannedSets = plan.sets,
                        plannedReps = plan.reps
                    )
                )
            }
        }
    }

    override suspend fun swapExercise(
        workoutId: String,
        oldId: String,
        newId: String,
        shares: Map<String, Int>
    ): Boolean = database.withWriteTransaction {
        unfinished(workoutId)
        val entries = workouts.exercises(workoutId)
        val old = entries.firstOrNull { it.exerciseId == oldId }
        if (old == null ||
            entries.any { it.exerciseId == newId } ||
            database.exerciseDao().isDeleted(newId)
        ) {
            return@withWriteTransaction false
        }
        val logged = workouts.sets(workoutId, oldId)
        val split = swapSplit(old.plannedSets, logged.count { !it.isWarmUp })
        // The shares are asked last, so that a refused swap saves none.
        if (split.given == 0 ||
            !database.exerciseDao().saveAnsweredShares(listOf(newId), shares) {
                sync.markNow(SyncKind.EXERCISE, it, now)
            }
        ) {
            return@withWriteTransaction false
        }

        val position =
            if (logged.isEmpty()) {
                workouts.delete(old)
                old.position
            } else {
                workouts.update(old.copy(plannedSets = split.kept))
                workouts.makeRoomAfter(workoutId, old.position)
                old.position + 1
            }
        workouts.insert(
            WorkoutExerciseEntity(
                id = newId(),
                workoutId = workoutId,
                exerciseId = newId,
                position = position,
                plannedSets = split.given,
                plannedReps = old.plannedReps,
                restSeconds = old.restSeconds
            )
        )
        true
    }

    override suspend fun removeExercise(workoutId: String, exerciseId: String): Boolean =
        database.withWriteTransaction {
            unfinished(workoutId)
            val entries = workouts.exercises(workoutId)
            val entry = entries.firstOrNull { it.exerciseId == exerciseId }
            val removable =
                entry != null && entries.size > 1 && workouts.sets(workoutId, exerciseId).isEmpty()
            if (removable) workouts.delete(checkNotNull(entry))
            removable
        }

    override suspend fun setBodyWeight(grams: Long) {
        require(grams in BODY_WEIGHT_GRAMS) { "A body weight is 20 to 300 kg" }
        database.withWriteTransaction {
            sync.markingChange(
                SyncKind.SETTINGS,
                SETTINGS_SYNC_ID,
                now,
                read = { settings.get()?.bodyWeightGrams }
            ) {
                settings.updateBodyWeight(grams)
                workouts.setOpenBodyWeight(grams)
            }
        }
    }

    override suspend fun undoLastSet(workoutId: String) {
        database.withWriteTransaction {
            unfinished(workoutId)
            workouts.lastSet(workoutId)?.let { workouts.delete(it) }
        }
    }

    override suspend fun finish(workoutId: String): FinishResult = database.withWriteTransaction {
        val workout = workouts.get(workoutId)
        when {
            workout == null -> FinishResult.Discarded
            workout.finishedAt != null -> workout.savedResult()
            else -> finishOpen(workout)
        }
    }

    /** Only inside a write transaction. */
    private suspend fun finishOpen(workout: WorkoutEntity): FinishResult {
        val sets = workouts.sets(workout.id)
        if (sets.isEmpty()) {
            workouts.delete(workout)
            return FinishResult.Discarded
        }
        if (!sets.hasWorkingSet()) return FinishResult.OnlyWarmUps
        val volume = sets.volumeGrams()
        val rating = rateWorkout(volume, workouts.finishedVolumes(workout.playlistId))
        val finishing = now().toEpochMilli()
        // A workout left for hours ended with its last set, not now.
        val lastSetAt = sets.last().loggedAt
        workouts.update(
            workout.copy(
                finishedAt = if (isStale(lastSetAt, finishing)) lastSetAt else finishing,
                volumeGrams = volume,
                usualGrams = rating.usualGrams,
                level = rating.level
            )
        )
        sync.markNow(SyncKind.WORKOUT, workout.id, now)
        database.moveRotationOn(workout.playlistId, now)
        return FinishResult.Finished(volume, rating)
    }

    private suspend fun openWorkoutWith(workoutId: String) =
        workouts.get(workoutId)?.takeIf { it.finishedAt == null }

    private suspend fun unfinished(workoutId: String) {
        requireNotNull(openWorkoutWith(workoutId)) { "No unfinished workout" }
    }
}

private fun WorkoutEntity.savedResult() = FinishResult.Finished(
    volumeGrams = checkNotNull(volumeGrams),
    rating = Rating(usualGrams, checkNotNull(level))
)

/** What reading one workout with its sets depends on. */
internal val WORKOUT_TABLES =
    arrayOf("workout", "workout_exercise", "logged_set", "exercise", "playlist", "settings")

internal fun WorkoutExerciseEntity.toPlan() =
    Plan(plannedSets, plannedReps, plannedWeightGrams, restSeconds)

internal fun PlaylistExerciseEntity.toPlan() =
    Plan(plannedSets, plannedReps, plannedWeightGrams, restSeconds)

internal fun requireSetValues(weight: Weight, reps: Int) {
    require(reps >= 1) { "A set needs at least one rep" }
    require(weight.grams >= 0) { "Weight can't be below 0" }
    require(weight.lbPartGrams.let { it == null || it in 0..weight.grams }) {
        "The lb part is within the weight"
    }
}

/** A workout without one can't be finished, and a finished one must keep one. */
internal fun List<LoggedSetEntity>.hasWorkingSet() = any { !it.isWarmUp }

/** Of the working sets: a warm-up counts in no figure. */
internal fun List<LoggedSetEntity>.volumeGrams() = filterNot { it.isWarmUp }.sumOf {
    setVolumeGrams(it.weightGrams, it.reps, it.bodyWeightGrams, it.sharePercent)
}

private fun LoggedSetEntity.toValues() = SetValues(setNumber, weight, reps, sharePercent)

internal fun LoggedSetEntity.toWorkoutSet() = WorkoutSet(
    id = id,
    setNumber = setNumber,
    weight = weight,
    reps = reps,
    bodyWeightGrams = bodyWeightGrams,
    sharePercent = sharePercent,
    loggedAt = loggedAt,
    sequence = sequence,
    isWarmUp = isWarmUp
)
