package com.luna.workoutjournal.ui.workout

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Records what the phone was asked to do. */
class FakeRestAlarm : RestAlarm {
    val calls = mutableListOf<String>()

    override fun set(endsAt: Long, next: NextSet?) {
        calls += "set $endsAt ${next?.exerciseName} ${next?.setNumber}"
    }

    override fun cancel() {
        calls += "cancel"
    }
}

/** For tests that don't look at the alarm. */
class FakeRestMemory : RestMemory {
    override var stoppedAt: Long? = null
}

object NoRestAlarm : RestAlarm {
    override fun set(endsAt: Long, next: NextSet?) = Unit

    override fun cancel() = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
class RestTimerTest {
    private var elapsed = 1_000L
    private val alarm = FakeRestAlarm()
    private val timer = RestTimer(alarm, FakeRestMemory()) { elapsed }

    private val row = NextSet("Barbell row", 3)

    @Test
    fun `a running rest is told to the alarm again`() {
        timer.start(90, row)
        elapsed += 30_000

        timer.refresh()

        assertEquals(List(2) { "set 91000 Barbell row 3" }, alarm.calls)
    }

    @Test
    fun `a rest that is over or stopped isn't told again`() {
        timer.refresh()
        timer.start(90, row)
        elapsed += 90_000
        timer.refresh()
        timer.stop()
        timer.refresh()

        assertEquals(listOf("set 91000 Barbell row 3", "cancel"), alarm.calls)
    }

    @Test
    fun `a rest counts from the time since the phone started`() {
        timer.start(90, row)

        assertEquals(91_000L, timer.endsAt.value)
        assertEquals(listOf("set 91000 Barbell row 3"), alarm.calls)
        elapsed += 60_000
        assertEquals(30_000L, timer.millisLeft())
        elapsed += 60_000
        assertEquals(0L, timer.millisLeft())
    }

    @Test
    fun `the next rest starts over`() {
        timer.start(90, row)
        elapsed += 30_000

        timer.start(60, row)

        assertEquals(60_000L, timer.millisLeft())
    }

    @Test
    fun `stopping cancels the alarm`() {
        timer.start(90, row)

        timer.stop()

        assertNull(timer.endsAt.value)
        assertEquals(0L, timer.millisLeft())
        assertEquals("cancel", alarm.calls.last())
    }

    @Test
    fun `a rest that is off stops the one running`() {
        timer.start(90, row)

        timer.start(0, row)

        assertNull(timer.endsAt.value)
        assertEquals("cancel", alarm.calls.last())
    }

    @Test
    fun `a closed app takes its rest up again`() {
        timer.resume(20_000, row)

        assertEquals(20_000L, timer.millisLeft())
        assertEquals(listOf("set 21000 Barbell row 3"), alarm.calls)
    }

    @Test
    fun `a rest skipped or started since opening is not taken up again`() {
        timer.stop()
        timer.resume(20_000, row)
        assertNull(timer.endsAt.value)

        timer.start(90, row)
        timer.resume(20_000, row)
        assertEquals(90_000L, timer.millisLeft())
    }

    @Test
    fun `changing what is up next keeps the end`() {
        timer.start(90, row)
        elapsed += 10_000

        timer.upNext(row)
        timer.upNext(NextSet("Face pull", 1))

        assertEquals(
            listOf("set 91000 Barbell row 3", "set 91000 Face pull 1"),
            alarm.calls
        )
    }

    @Test
    fun `what is up next sets no alarm once rest is over or stopped`() {
        timer.upNext(row)
        timer.start(15, row)
        elapsed += 15_000

        timer.upNext(NextSet("Face pull", 1))

        assertEquals(1, alarm.calls.size)
    }

    private fun TestScope.watching(open: MutableStateFlow<String?>) =
        timer.watch(open, CoroutineScope(backgroundScope.coroutineContext + unconfined()))

    private fun TestScope.unconfined() = UnconfinedTestDispatcher(testScheduler)

    @Test
    fun `the rest stops when the open workout ends`() = runTest {
        val open = MutableStateFlow<String?>("open")
        watching(open)
        timer.start(90, row)

        open.value = null

        assertNull(timer.endsAt.value)
        assertEquals("cancel", alarm.calls.last())
    }

    // The app was closed during the rest, so only the alarm is left of it.
    @Test
    fun `the alarm is cancelled when a workout ends with no rest counting`() = runTest {
        val open = MutableStateFlow<String?>("open")
        watching(open)

        open.value = null

        assertEquals(listOf("cancel"), alarm.calls)
    }

    @Test
    fun `the rest stops when one open workout gives way to another`() = runTest {
        val open = MutableStateFlow<String?>("old")
        watching(open)
        timer.start(90, row)

        open.value = "new"

        assertNull(timer.endsAt.value)
        assertEquals("cancel", alarm.calls.last())
    }

    @Test
    fun `the rest still stops after a failed read of the open workout`() = runTest {
        val open = MutableStateFlow<String?>("open")
        var reads = 0
        timer.watch(
            flow {
                emit("open")
                if (reads++ == 0) error("disk")
                emitAll(open)
            },
            CoroutineScope(backgroundScope.coroutineContext + unconfined())
        )
        timer.start(90, row)

        advanceTimeBy(1_001)
        open.value = null

        assertNull(timer.endsAt.value)
    }

    @Test
    fun `a workout that starts or stays open keeps the rest`() = runTest {
        val open = MutableStateFlow<String?>(null)
        watching(open)
        timer.start(90, row)

        open.value = "open"

        assertNotNull(timer.endsAt.value)
        assertEquals(listOf("set 91000 Barbell row 3"), alarm.calls)
    }

    @Test
    fun `rest is written as minutes and seconds`() {
        assertEquals("1:24", formatRest(84))
        assertEquals("0:05", formatRest(5))
        assertEquals("10:00", formatRest(600))
    }
}
