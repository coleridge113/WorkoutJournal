package com.luna.workoutjournal.data

import androidx.room3.withWriteTransaction
import com.luna.workoutjournal.data.cloud.DocumentReader
import com.luna.workoutjournal.data.cloud.readAll
import com.luna.workoutjournal.data.db.ExerciseEntity
import com.luna.workoutjournal.data.db.LoggedSetEntity
import com.luna.workoutjournal.data.db.PlaylistEntity
import com.luna.workoutjournal.data.db.PlaylistExerciseEntity
import com.luna.workoutjournal.data.db.RotationItemEntity
import com.luna.workoutjournal.data.db.SETTINGS_SYNC_ID
import com.luna.workoutjournal.data.db.SettingsEntity
import com.luna.workoutjournal.data.db.SyncKind
import com.luna.workoutjournal.data.db.WorkoutEntity
import com.luna.workoutjournal.data.db.WorkoutExerciseEntity
import com.luna.workoutjournal.data.db.failWhen
import com.luna.workoutjournal.data.db.rows
import com.luna.workoutjournal.data.db.testDatabase
import com.luna.workoutjournal.domain.HeatLevel
import com.luna.workoutjournal.domain.MissedExercise
import com.luna.workoutjournal.domain.MissedSet
import com.luna.workoutjournal.domain.MissedWorkout
import com.luna.workoutjournal.domain.Plan
import com.luna.workoutjournal.domain.StartResult
import com.luna.workoutjournal.domain.StarterPlaylists
import com.luna.workoutjournal.domain.Weight
import com.luna.workoutjournal.domain.WeightUnit
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.coroutines.Continuation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private typealias Key = Pair<SyncKind, String>

private fun playlist(id: String) = SyncKind.PLAYLIST to id

private fun workout(id: String) = SyncKind.WORKOUT to id

private fun exercise(id: String) = SyncKind.EXERCISE to id

private val SETTINGS = SyncKind.SETTINGS to SETTINGS_SYNC_ID

/**
 * A database with something of everything, none of it marked, and the five
 * repositories that write to it.
 */
private class Phone {
    val database = testDatabase()
    private val now = { Instant.parse("2026-12-26T10:00:00Z") }
    private val list =
        (
            listOf(
                Triple("bench", "Bench", "0"),
                Triple("pullup", "Pull-up", "100"),
                Triple("row", "Row", "null")
            ) + StarterPlaylists.playlists.flatMap { it.exerciseIds }.distinct()
                .map { Triple(it, it, "0") }
            ).joinToString(prefix = "[", postfix = "]") { (id, name, share) ->
            """{"id":"$id","name":"$name","muscle":"lats","equipment":"other","share":$share}"""
        }
    val seeder = ExerciseSeeder(database) { list }
    val reader = DocumentReader(database, seeder)

    val playlists = RoomPlaylistRepository(database, seeder, now)
    val exercises = RoomExerciseRepository(database, seeder, now)
    val settings = RoomSettingsRepository(database, now)
    val workouts = RoomWorkoutRepository(database, now, { ZoneOffset.UTC })
    val past = RoomPastWorkoutRepository(database, now, { ZoneOffset.UTC })

    suspend fun fill() {
        seeder.seed()
        database.exerciseDao().insert(
            ExerciseEntity("mine", "Mine", "lats", "other", 40, isCustom = true)
        )
        val lists = database.playlistDao()
        lists.insert(PlaylistEntity("pull", "Pull day"))
        lists.insert(PlaylistEntity("push", "Push day"))
        lists.insert(PlaylistEntity("spare", "Spare"))
        lists.insert(PlaylistExerciseEntity("pull-bench", "pull", "bench", 0, 3, 8, 40_000))
        lists.insert(PlaylistExerciseEntity("pull-mine", "pull", "mine", 1, 3, 8, null))
        lists.insert(PlaylistExerciseEntity("push-bench", "push", "bench", 0, 3, 10, null))
        database.rotationDao().insert(RotationItemEntity("first", "pull", 0))
        database.rotationDao().insert(RotationItemEntity("second", "push", 1))
        database.settingsDao().save(
            SettingsEntity(
                bodyWeightGrams = 70_000,
                nextRotationItemId = "first",
                exerciseListVersion = EXERCISE_LIST_VERSION
            )
        )
        finished("done", sets = 2)
    }

    private suspend fun finished(id: String, sets: Int) {
        val dao = database.workoutDao()
        dao.insert(
            WorkoutEntity(
                id = id,
                playlistId = "pull",
                date = LocalDate.of(2026, 12, 1),
                startedAt = 100,
                finishedAt = 200,
                volumeGrams = 400_000L * sets,
                level = HeatLevel.THREE
            )
        )
        dao.insert(WorkoutExerciseEntity("$id-bench", id, "bench", 0, 3, 8))
        repeat(sets) {
            dao.insert(
                LoggedSetEntity("$id-${it + 1}", id, "bench", it + 1, 40_000, 10, 0, 0, 150, it + 1)
            )
        }
    }

    /** An unfinished pull day, with a set of bench unless [logged] is false. */
    suspend fun open(logged: Boolean = true) {
        val dao = database.workoutDao()
        dao.insert(WorkoutEntity("open", "pull", LocalDate.of(2026, 12, 26), now().toEpochMilli()))
        dao.insert(WorkoutExerciseEntity("open-bench", "open", "bench", 0, 3, 8))
        dao.insert(WorkoutExerciseEntity("open-pullup", "open", "pullup", 1, 3, 8))
        if (logged) {
            dao.insert(
                LoggedSetEntity("open-1", "open", "bench", 1, 40_000, 8, 70_000, 0, 1, 1)
            )
        }
    }

    suspend fun documents(): Map<Key, Map<String, Any?>> =
        reader.readAll().associate { (it.kind to it.id) to it.fields - "changedAt" }

    suspend fun marks() = database.syncDao().all().associateBy { it.kind to it.itemId }

    suspend fun rows() = database.rows()

    suspend fun failMarks(condition: String = "1") =
        database.failWhen("INSERT ON sync_item", condition)
}

/** One call of a repository's [method], and the documents it changes. */
private class Write(
    val method: String,
    val case: String,
    val changes: Set<Key>,
    val before: suspend Phone.() -> Unit = {},
    val call: suspend Phone.() -> Unit
) {
    override fun toString() = "$method, $case"
}

/** Stands for a new playlist, whose id isn't known ahead. */
private val NEW_PLAYLIST = playlist("new")
private val NEW_EXERCISE = exercise("new")

private fun writes(): List<Write> =
    playlistWrites() + otherWrites() + workoutWrites() + pastWrites()

private fun playlistWrites(): List<Write> {
    val p = "PlaylistRepository"
    val pull = setOf(playlist("pull"))
    return listOf(
        Write("$p.addToRotation", "a playlist", setOf(SETTINGS)) {
            playlists.addToRotation("spare")
        },
        Write("$p.addToRotation", "a missing one", emptySet()) { playlists.addToRotation("none") },
        Write("$p.removeFromRotation", "the next", setOf(SETTINGS)) {
            playlists.removeFromRotation("first")
        },
        Write("$p.removeFromRotation", "a gone one", emptySet()) {
            playlists.removeFromRotation("none")
        },
        Write("$p.reorderRotation", "swapped", setOf(SETTINGS)) {
            playlists.reorderRotation(listOf("second", "first"))
        },
        Write("$p.reorderRotation", "as it was", emptySet()) {
            playlists.reorderRotation(listOf("first", "second"))
        },
        Write("$p.makeNext", "another", setOf(SETTINGS)) { playlists.makeNext("second") },
        Write("$p.makeNext", "the next already", emptySet()) { playlists.makeNext("first") },
        Write("$p.create", "a name", setOf(NEW_PLAYLIST, SETTINGS)) { playlists.create("Legs") },
        Write("$p.create", "a taken name", emptySet()) { playlists.create("Pull day") },
        Write("$p.rename", "a new name", pull) { playlists.rename("pull", "Back") },
        Write("$p.rename", "the same name", emptySet()) { playlists.rename("pull", "Pull day") },
        Write("$p.rename", "a taken name", emptySet()) { playlists.rename("pull", "Push day") },
        Write(
            "$p.createStarters",
            "on a phone with none",
            StarterPlaylists.playlists.indices.map { playlist("new$it") }.toSet() + SETTINGS,
            before = {
                playlists.delete("pull")
                playlists.delete("push")
                playlists.delete("spare")
            }
        ) { playlists.createStarters(filled = true) },
        Write("$p.createStarters", "with some there", emptySet()) {
            playlists.createStarters(filled = true)
        },
        Write("$p.delete", "in the rotation", pull + SETTINGS) { playlists.delete("pull") },
        Write("$p.delete", "outside it", setOf(playlist("spare"))) { playlists.delete("spare") },
        Write("$p.delete", "with an empty workout", pull + SETTINGS, { open(logged = false) }) {
            playlists.delete("pull")
        },
        Write("$p.delete", "with sets logged", emptySet(), { open() }) {
            playlists.delete("pull")
        },
        Write("$p.delete", "a deleted one", emptySet(), { playlists.delete("pull") }) {
            playlists.delete("pull")
        },
        Write("$p.addExercises", "a new one", pull) {
            playlists.addExercises("pull", listOf("pullup"), emptyMap())
        },
        Write("$p.addExercises", "with its share", pull + exercise("row")) {
            playlists.addExercises("pull", listOf("row"), mapOf("row" to 60))
        },
        Write("$p.addExercises", "without its share", emptySet()) {
            playlists.addExercises("pull", listOf("row"), emptyMap())
        },
        Write("$p.addExercises", "one there", emptySet()) {
            playlists.addExercises("pull", listOf("bench"), emptyMap())
        },
        Write("$p.reorder", "swapped", pull) { playlists.reorder("pull", listOf("mine", "bench")) },
        Write("$p.reorder", "as it was", emptySet()) {
            playlists.reorder("pull", listOf("bench", "mine"))
        },
        Write("$p.savePlan", "another plan", pull) {
            playlists.savePlan("pull", "bench", Plan(5, 5, 60_000))
        },
        Write("$p.savePlan", "the same plan", emptySet()) {
            playlists.savePlan("pull", "bench", Plan(3, 8, 40_000))
        },
        Write("$p.removeExercise", "one there", pull) { playlists.removeExercise("pull", "mine") },
        Write("$p.removeExercise", "one not there", emptySet()) {
            playlists.removeExercise("pull", "pullup")
        }
    )
}

private fun otherWrites(): List<Write> {
    val e = "ExerciseRepository"
    val s = "SettingsRepository"
    return listOf(
        Write("$e.loadBuiltIn", "loaded already", emptySet()) { exercises.loadBuiltIn() },
        Write(
            "$e.loadBuiltIn",
            "on an empty list",
            emptySet(),
            before = { database.settingsDao().updateExerciseListVersion(0) }
        ) { exercises.loadBuiltIn() },
        Write("$e.createOwn", "a name", setOf(NEW_EXERCISE)) {
            exercises.createOwn("Curl", "biceps", 0)
        },
        Write("$e.createOwn", "a taken name", emptySet()) {
            exercises.createOwn("Mine", "biceps", 0)
        },
        Write("$e.editOwn", "everything", setOf(exercise("mine"))) {
            exercises.editOwn("mine", "Curl", "biceps", 50)
        },
        Write("$e.editOwn", "the share only", setOf(exercise("mine"))) {
            exercises.editOwn("mine", "Mine", "lats", 50)
        },
        Write("$e.editOwn", "the muscle only", setOf(exercise("mine"))) {
            exercises.editOwn("mine", "Mine", "biceps", 40)
        },
        Write("$e.editOwn", "as it was", emptySet()) {
            exercises.editOwn("mine", "Mine", "lats", 40)
        },
        Write("$e.editOwn", "a taken name", emptySet()) {
            exercises.editOwn("mine", "Bench", "lats", 40)
        },
        Write(
            "$e.editOwn",
            "a deleted one",
            emptySet(),
            before = {
                database.exerciseDao().update(
                    ExerciseEntity("mine", "Mine", "lats", "other", 40, true, hiddenAt = 1)
                )
            }
        ) { exercises.editOwn("mine", "Curl", "biceps", 50) },
        Write("$e.editOwn", "a missing one", emptySet()) {
            exercises.editOwn("none", "Curl", "biceps", 50)
        },
        Write(
            "$e.deleteOwn",
            "in two playlists and a deleted one",
            setOf(exercise("mine"), playlist("pull"), playlist("push")),
            before = {
                val lists = database.playlistDao()
                lists.insert(PlaylistExerciseEntity("push-mine", "push", "mine", 1, 3, 8, null))
                lists.insert(PlaylistExerciseEntity("spare-mine", "spare", "mine", 0, 3, 8, null))
                lists.hide("spare", 1)
            }
        ) { exercises.deleteOwn("mine") },
        Write(
            "$e.deleteOwn",
            "in no playlist",
            setOf(exercise("mine")),
            before = { playlists.removeExercise("pull", "mine") }
        ) { exercises.deleteOwn("mine") },
        Write(
            "$e.deleteOwn",
            "a deleted one",
            emptySet(),
            before = { exercises.deleteOwn("mine") }
        ) { exercises.deleteOwn("mine") },
        Write("$e.deleteOwn", "a missing one", emptySet()) { exercises.deleteOwn("none") },
        Write("$e.playlistsWith", "reading", emptySet()) { exercises.playlistsWith("mine") },
        Write("$e.exercise", "reading", emptySet()) { exercises.exercise("mine") },
        Write("$e.setShare", "a built-in one", setOf(exercise("pullup"))) {
            exercises.setShare("pullup", 90)
        },
        Write("$e.setShare", "an own one", setOf(exercise("mine"))) {
            exercises.setShare("mine", 50)
        },
        Write(
            "$e.setShare",
            "back to the bundled one",
            setOf(exercise("pullup")),
            before = { exercises.setShare("pullup", 90) }
        ) { exercises.setShare("pullup", 100) },
        Write("$e.setShare", "the same share", emptySet()) { exercises.setShare("pullup", 100) },
        Write("$e.setShare", "a missing one", emptySet()) { exercises.setShare("none", 100) },
        Write("$e.setNote", "on a built-in one", setOf(exercise("pullup"))) {
            exercises.setNote("pullup", "Seat 4")
        },
        Write("$e.setNote", "on an own one", setOf(exercise("mine"))) {
            exercises.setNote("mine", "Seat 4")
        },
        Write(
            "$e.setNote",
            "the same note",
            emptySet(),
            before = { exercises.setNote("pullup", "Seat 4") }
        ) { exercises.setNote("pullup", " Seat 4 ") },
        Write(
            "$e.setNote",
            "emptied",
            setOf(exercise("pullup")),
            before = { exercises.setNote("pullup", "Seat 4") }
        ) { exercises.setNote("pullup", "") },
        Write("$e.setNote", "none over none", emptySet()) { exercises.setNote("pullup", " ") },
        Write("$e.setUnit", "on a built-in one", setOf(exercise("pullup"))) {
            exercises.setUnit("pullup", WeightUnit.LBS)
        },
        Write("$e.setUnit", "on an own one", setOf(exercise("mine"))) {
            exercises.setUnit("mine", WeightUnit.KG)
        },
        Write(
            "$e.setUnit",
            "back to the app's",
            setOf(exercise("pullup")),
            before = { exercises.setUnit("pullup", WeightUnit.LBS) }
        ) { exercises.setUnit("pullup", null) },
        Write(
            "$e.setUnit",
            "the same unit",
            emptySet(),
            before = { exercises.setUnit("pullup", WeightUnit.LBS) }
        ) { exercises.setUnit("pullup", WeightUnit.LBS) },
        Write("$e.setUnit", "none over none", emptySet()) { exercises.setUnit("pullup", null) },
        Write("$e.setLoading", "per side on a built-in one", setOf(exercise("pullup"))) {
            exercises.setLoading("pullup", true, null)
        },
        Write("$e.setLoading", "a bar on an own one", setOf(exercise("mine"))) {
            exercises.setLoading("mine", false, 15_000)
        },
        Write(
            "$e.setLoading",
            "off again",
            setOf(exercise("pullup")),
            before = { exercises.setLoading("pullup", true, null) }
        ) { exercises.setLoading("pullup", false, null) },
        Write(
            "$e.setLoading",
            "the same",
            emptySet(),
            before = { exercises.setLoading("pullup", true, 0) }
        ) { exercises.setLoading("pullup", true, 0) },
        Write("$e.setLoading", "off over off", emptySet()) {
            exercises.setLoading("pullup", false, null)
        },
        Write("$s.setUnit", "the other", setOf(SETTINGS)) { settings.setUnit(WeightUnit.LBS) },
        Write("$s.setUnit", "the same", emptySet()) { settings.setUnit(WeightUnit.KG) },
        Write("$s.setDefaultRest", "another", setOf(SETTINGS)) { settings.setDefaultRest(60) },
        Write("$s.setDefaultRest", "the same", emptySet()) { settings.setDefaultRest(90) }
    )
}

private fun workoutWrites(): List<Write> {
    val w = "WorkoutRepository"
    val none = emptySet<Key>()
    return listOf(
        Write("$w.start", "a playlist", none) { workouts.start("pull") },
        Write("$w.start", "over an empty one", none, { open(logged = false) }) {
            workouts.start("push")
        },
        Write("$w.finishAndStart", "the open one", setOf(workout("open"), SETTINGS), { open() }) {
            workouts.finishAndStart("open", "push")
        },
        Write("$w.finishAndStart", "an empty one", none, { open(logged = false) }) {
            workouts.finishAndStart("open", "push")
        },
        Write("$w.discardAndStart", "warm-ups only", none, { open(logged = false) }) {
            assertTrue(workouts.logSet("open", "bench", 1, Weight(20_000), 8, warmUp = true))
            assertTrue(workouts.discardAndStart("open", "push") is StartResult.Started)
        },
        Write("$w.setBodyWeight", "another", setOf(SETTINGS), { open() }) {
            workouts.setBodyWeight(80_000)
        },
        Write("$w.setBodyWeight", "the same", none) { workouts.setBodyWeight(70_000) },
        Write("$w.logSet", "the next set", none, { open() }) {
            workouts.logSet("open", "bench", 2, Weight(40_000), 8)
        },
        Write("$w.correctSet", "an open set", none, { open() }) {
            workouts.correctSet("open-1", Weight(50_000), 5)
        },
        Write("$w.undoLastSet", "the only one", none, { open() }) { workouts.undoLastSet("open") },
        Write("$w.addExercises", "to the open one", none, { open() }) {
            workouts.addExercises("open", listOf("mine"), emptyMap())
        },
        Write("$w.addExercises", "with its share", setOf(exercise("row")), { open() }) {
            workouts.addExercises("open", listOf("row"), mapOf("row" to 60))
        },
        Write("$w.swapExercise", "in the open one", none, { open() }) {
            workouts.swapExercise("open", "pullup", "mine", emptyMap())
        },
        Write("$w.swapExercise", "with its share", setOf(exercise("row")), { open() }) {
            workouts.swapExercise("open", "pullup", "row", mapOf("row" to 60))
        },
        Write("$w.removeExercise", "from the open one", none, { open() }) {
            workouts.removeExercise("open", "pullup")
        },
        Write("$w.finish", "with sets", setOf(workout("open"), SETTINGS), { open() }) {
            workouts.finish("open")
        },
        Write(
            "$w.finish",
            "out of turn",
            setOf(workout("open")),
            before = {
                open()
                playlists.makeNext("second")
            }
        ) { workouts.finish("open") },
        Write("$w.finish", "with none", none, { open(logged = false) }) { workouts.finish("open") },
        Write("$w.finish", "a finished one", none) { workouts.finish("done") },
        Write("$w.discard", "the open one", none, { open() }) { workouts.discard("open") },
        Write("$w.discardIfEmpty", "an empty one", none, { open(logged = false) }) {
            workouts.discardIfEmpty("open")
        }
    )
}

private fun missed(
    playlistId: String,
    exerciseId: String = "bench",
    shares: Map<String, Int> = emptyMap()
) = MissedWorkout(
    "added",
    playlistId,
    LocalDate.of(2026, 12, 20),
    70_000,
    listOf(MissedExercise(exerciseId, Plan(), listOf(MissedSet(Weight(40_000), 8)), 0)),
    shares
)

private fun pastWrites(): List<Write> {
    val r = "PastWorkoutRepository"
    val done = setOf(workout("done"))
    return listOf(
        Write("$r.add", "the next playlist", setOf(workout("added"), SETTINGS)) {
            past.add(missed("pull"))
        },
        Write("$r.add", "out of turn", setOf(workout("added"))) { past.add(missed("push")) },
        Write("$r.add", "with a share", setOf(workout("added"), exercise("row"))) {
            past.add(missed("push", "row", mapOf("row" to 60)))
        },
        Write("$r.add", "saved already", emptySet(), { past.add(missed("pull")) }) {
            past.add(missed("pull"))
        },
        Write("$r.correctSet", "other numbers", done) {
            past.correctSet("done-1", Weight(50_000), 5, false)
        },
        Write("$r.correctSet", "the same numbers", emptySet()) {
            past.correctSet("done-1", Weight(40_000), 10, false)
        },
        Write("$r.correctSet", "marked a warm-up", done) {
            past.correctSet("done-1", Weight(40_000), 10, true)
        },
        Write(
            "$r.correctSet",
            "unmarked",
            done,
            before = { past.correctSet("done-1", Weight(40_000), 10, true) }
        ) { past.correctSet("done-1", Weight(40_000), 10, false) },
        Write(
            "$r.correctSet",
            "marking the only working set",
            emptySet(),
            before = { past.removeSet("done-2") }
        ) { past.correctSet("done-1", Weight(40_000), 10, true) },
        Write("$r.addSet", "the next set", done) {
            past.addSet("done", "bench", 3, Weight(40_000), 10, 0)
        },
        Write("$r.addSet", "not the next", emptySet()) {
            past.addSet("done", "bench", 5, Weight(40_000), 10, 0)
        },
        Write("$r.removeSet", "one of two", done) { past.removeSet("done-1") },
        Write(
            "$r.removeSet",
            "the only one",
            emptySet(),
            before = { past.removeSet("done-2") }
        ) { past.removeSet("done-1") },
        Write("$r.setNote", "a note", done) { past.setNote("done", "Slept badly") },
        Write(
            "$r.setNote",
            "the same note",
            emptySet(),
            before = { past.setNote("done", "Slept badly") }
        ) { past.setNote("done", "Slept badly\n") },
        Write(
            "$r.setNote",
            "emptied",
            done,
            before = { past.setNote("done", "Slept badly") }
        ) { past.setNote("done", "") },
        Write("$r.setNote", "none over none", emptySet()) { past.setNote("done", "") },
        Write("$r.delete", "a workout", done) { past.delete("done") },
        Write("$r.delete", "a missing one", emptySet()) { past.delete("none") }
    )
}

/** New ids are named by their place, so a case can say which it expects. */
private fun Set<Key>.named(before: Set<Key>): Set<Key> {
    val new = filter { it !in before && it.second.length == 36 }
    val starters = new.count { it.first == SyncKind.PLAYLIST } > 1
    var place = 0
    return map { key ->
        when {
            key !in new -> key
            starters -> key.first to "new${place++}"
            else -> key.first to "new"
        }
    }.toSet()
}

class SyncMarksTest {
    private fun eachWrite(writes: List<Write> = writes(), check: suspend Phone.(Write) -> Unit) =
        runTest {
            val failures = writes.mapNotNull { write ->
                val phone = Phone()
                try {
                    phone.fill()
                    write.before(phone)
                    phone.check(write)
                    null
                } catch (e: Throwable) {
                    "$write: ${e.message}"
                } finally {
                    phone.database.close()
                }
            }
            assertEquals("", failures.joinToString("\n"))
        }

    @Test
    fun `every write method of the repositories is listed here`() {
        val repositories = listOf(
            PlaylistRepository::class.java,
            ExerciseRepository::class.java,
            SettingsRepository::class.java,
            WorkoutRepository::class.java,
            PastWorkoutRepository::class.java
        )
        // Every write suspends. The reads that do too are listed as changing nothing.
        val methods = repositories.flatMap { repository ->
            repository.declaredMethods
                .filter { it.parameterTypes.lastOrNull() == Continuation::class.java }
                .map { "${repository.simpleName}.${it.name}" }
        }

        assertEquals(methods.toSortedSet(), writes().map { it.method }.toSortedSet())
    }

    @Test
    fun `every document a write changes is pending, and nothing else`() = eachWrite { write ->
        val documents = documents()
        val marks = marks()

        write.call(this)

        val after = documents()
        val changed = (documents.keys + after.keys).filter { documents[it] != after[it] }.toSet()
        val marked = marks().filter { (key, mark) -> marks[key] != mark }
        assertEquals("changed", write.changes, changed.named(documents.keys))
        assertEquals("marked", changed, marked.keys)
        assertTrue("pending", marked.values.all { it.pending })
    }

    @Test
    fun `a write whose mark can't be saved changes nothing`() =
        eachWrite(writes().filter { it.changes.isNotEmpty() }) { write ->
            failMarks()
            val rows = rows()

            val failure = runCatching { write.call(this) }.exceptionOrNull()

            assertTrue("didn't fail", failure != null)
            assertEquals(rows, rows())
        }

    @Test
    fun `a write that fails after its mark leaves no mark`() =
        eachWrite(writes().filter { it.changes.isNotEmpty() }) { write ->
            val rows = rows()
            val marks = marks()
            val later = IllegalStateException("after the mark")

            val failure = runCatching {
                database.withWriteTransaction {
                    write.call(this@eachWrite)
                    assertTrue("nothing marked", marks() != marks)
                    throw later
                }
            }.exceptionOrNull()

            assertEquals(later.message, failure?.message)
            assertEquals(rows, rows())
        }

    @Test
    fun `a second mark that fails takes the first with it`() = eachWrite(
        writes().filter {
            SETTINGS in it.changes && it.changes.size > 1
        }
    ) { write ->
        // The settings are marked after the playlist or workout.
        failMarks("NEW.kind = 'SETTINGS'")
        val rows = rows()

        val failure = runCatching { write.call(this) }.exceptionOrNull()

        assertTrue("didn't fail", failure != null)
        assertEquals(rows, rows())
    }

    @Test
    fun `a deleted workout is marked as deleted`() = eachWrite(
        writes().filter { it.method == "PastWorkoutRepository.delete" && it.changes.isNotEmpty() }
    ) { write ->
        write.call(this)

        assertEquals(true, marks()[workout("done")]?.deleted)
        assertEquals(true, documents()[workout("done")]?.get("deleted"))
    }

    @Test
    fun `a deleted exercise and the workouts with it are still copied`() = runTest {
        val phone = Phone()
        try {
            phone.fill()
            phone.database.exerciseDao().insert(
                ExerciseEntity("curl", "Curl", "biceps", "other", 0, isCustom = true)
            )
            phone.database.workoutDao().insert(
                WorkoutExerciseEntity("done-curl", "done", "curl", 1, 3, 8)
            )
            phone.database.workoutDao().insert(
                LoggedSetEntity("done-curl-1", "done", "curl", 1, 20_000, 10, 0, 0, 150, 3)
            )
            val before = phone.documents()
            val alone = phone.reader.read(SyncKind.WORKOUT, "done")

            phone.exercises.deleteOwn("curl")

            val after = phone.documents()
            assertEquals(before[workout("done")], after[workout("done")])
            assertEquals(alone, phone.reader.read(SyncKind.WORKOUT, "done"))
            assertEquals(
                before.getValue(exercise("curl")).keys,
                after[exercise("curl")]?.keys
            )
        } finally {
            phone.database.close()
        }
    }
}
