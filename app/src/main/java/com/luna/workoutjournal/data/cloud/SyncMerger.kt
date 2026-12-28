package com.luna.workoutjournal.data.cloud

import androidx.room3.withWriteTransaction
import com.luna.workoutjournal.data.ExerciseSeeder
import com.luna.workoutjournal.data.db.AppDatabase
import com.luna.workoutjournal.data.db.SETTINGS_SYNC_ID
import com.luna.workoutjournal.data.db.SyncKind
import java.time.Instant
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface MergeResult {
    data object Done : MergeResult

    data object Offline : MergeResult

    /** The cloud holds something only a later version of the app understands. */
    data object NeedsUpdate : MergeResult

    data object Failed : MergeResult
}

/**
 * Downloads an account's cloud copy and merges this phone's data with it, in one
 * transaction. Only then is the account remembered as merged, and uploads start.
 */
class SyncMerger(
    private val database: AppDatabase,
    private val reader: DocumentReader,
    private val seeder: ExerciseSeeder,
    private val cloud: CloudStore,
    private val account: SignedInAccount,
    private val memory: SyncMemory,
    private val log: SyncLog = SyncLog {},
    /** Where the documents are read and compared: a long history takes a while. */
    private val work: CoroutineContext = Dispatchers.Default,
    private val now: () -> Instant
) {
    private val merging = Mutex()

    /** Held while the account changes, and while what was downloaded is saved. */
    private val accounts = Mutex()
    private var accountChanges = 0

    /**
     * Every sign-in, sign-out and account deletion goes through this. A merge that
     * was downloading meanwhile saves nothing, and one asked for meanwhile waits.
     * [change] must not call [merge], which would wait for itself.
     */
    suspend fun <T> changeAccount(change: suspend () -> T): T = accounts.withLock {
        accountChanges++
        change()
    }

    /**
     * Nothing changes unless the result is [MergeResult.Done]. It is
     * [MergeResult.Failed] too if [uid] is no longer the account signed in.
     */
    suspend fun merge(uid: String): MergeResult = merging.withLock {
        try {
            download(uid)
        } catch (e: CancellationException) {
            throw e
        } catch (_: CloudUnreachableException) {
            MergeResult.Offline
        } catch (e: Exception) {
            log.error("Merge failed: ${e.javaClass.simpleName}")
            MergeResult.Failed
        }
    }

    private suspend fun download(uid: String): MergeResult {
        val changesBefore = accounts.withLock { accountChanges }
        requireSameAccount(uid, changesBefore)
        // The built-in exercises, which the documents refer to.
        seeder.seed()
        // Read now, so the transaction below doesn't wait for the file.
        seeder.bundledShares()

        val downloaded = cloud.readAll(uid)
        val (documents, parsed) =
            withContext(work) {
                val kept =
                    downloaded.filter {
                        it.kind != SyncKind.SETTINGS || it.id == SETTINGS_SYNC_ID
                    }
                kept to kept.map(::parse)
            }
        if (Parsed.Newer in parsed) return MergeResult.NeedsUpdate
        val bad = documents.zip(parsed).filter { it.second is Parsed.Failed }
        if (bad.isNotEmpty()) {
            for ((document, result) in bad) {
                val field = (result as Parsed.Failed).field
                log.error("Can't read ${document.kind} ${document.id}: $field")
            }
            return MergeResult.Failed
        }
        val items = parsed.map { (it as Parsed.Item).item }

        return accounts.withLock {
            requireSameAccount(uid, changesBefore)
            val firstMerge = memory.lastAccount != uid
            val result =
                withContext(work) {
                    database.withWriteTransaction {
                        // The phone's data is read only now, with what changed meanwhile.
                        Merge(database, now, firstMerge)
                            .run(reader.items(), items)
                            // Once more, so that nothing is saved for an account that left.
                            .also { requireSameAccount(uid, changesBefore) }
                    }
                }
            if (result == MergeResult.Done) {
                // In this order: killed in between, the next merge isn't a first one.
                memory.lastAccount = uid
                memory.mergedAccount = uid
            }
            result
        }
    }

    private fun requireSameAccount(uid: String, changesBefore: Int) =
        check(account.uid() == uid && accountChanges == changesBefore) { "The account changed" }
}
