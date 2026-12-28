package com.luna.workoutjournal.ui.navigation

import androidx.compose.runtime.mutableStateOf
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private data object DetailKey : NavKey

class NavigatorTest {
    private val state = NavigationState(
        startTab = HomeKey,
        currentTab = mutableStateOf<NavKey>(HomeKey),
        backStacks = listOf(HomeKey, PlaylistsKey, HistoryKey)
            .associateWith { NavBackStack<NavKey>(it) }
    )
    private val navigator = Navigator(state)

    private fun stack(tab: NavKey): List<NavKey> = state.backStacks.getValue(tab).toList()

    @Test
    fun `starts on Home`() {
        assertEquals(HomeKey, state.currentTab)
        assertEquals(listOf(HomeKey), stack(HomeKey))
    }

    @Test
    fun `showing a tab's first screen closes the page open on it`() {
        navigator.selectTab(PlaylistsKey)
        navigator.navigate(DetailKey)
        navigator.selectTab(HomeKey)

        navigator.showFirst(PlaylistsKey)

        assertEquals(PlaylistsKey, state.currentTab)
        assertEquals(listOf(PlaylistsKey), stack(PlaylistsKey))
    }

    @Test
    fun `showing a tab's first screen twice stays there`() {
        navigator.showFirst(PlaylistsKey)
        navigator.showFirst(PlaylistsKey)

        assertEquals(PlaylistsKey, state.currentTab)
        assertEquals(listOf(PlaylistsKey), stack(PlaylistsKey))
    }

    @Test
    fun `selecting another tab shows its first screen`() {
        navigator.selectTab(PlaylistsKey)

        assertEquals(PlaylistsKey, state.currentTab)
        assertEquals(listOf(PlaylistsKey), stack(PlaylistsKey))
    }

    @Test
    fun `navigate adds to the current tab only`() {
        navigator.selectTab(PlaylistsKey)

        navigator.navigate(DetailKey)

        assertEquals(listOf(PlaylistsKey, DetailKey), stack(PlaylistsKey))
        assertEquals(listOf(HomeKey), stack(HomeKey))
        assertEquals(listOf(HistoryKey), stack(HistoryKey))
    }

    @Test
    fun `switching away and back keeps a tab's deeper screen`() {
        navigator.selectTab(PlaylistsKey)
        navigator.navigate(DetailKey)

        navigator.selectTab(HistoryKey)
        navigator.selectTab(PlaylistsKey)

        assertEquals(PlaylistsKey, state.currentTab)
        assertEquals(listOf(PlaylistsKey, DetailKey), stack(PlaylistsKey))
    }

    @Test
    fun `selecting the current tab returns it to its first screen`() {
        navigator.selectTab(PlaylistsKey)
        navigator.navigate(DetailKey)
        navigator.navigate(DetailKey)

        navigator.selectTab(PlaylistsKey)

        assertEquals(PlaylistsKey, state.currentTab)
        assertEquals(listOf(PlaylistsKey), stack(PlaylistsKey))
    }

    @Test
    fun `selecting the current tab on its first screen changes nothing`() {
        navigator.selectTab(PlaylistsKey)

        navigator.selectTab(PlaylistsKey)

        assertEquals(PlaylistsKey, state.currentTab)
        assertEquals(listOf(PlaylistsKey), stack(PlaylistsKey))
    }

    @Test
    fun `back on a deeper screen removes only that screen`() {
        navigator.selectTab(PlaylistsKey)
        navigator.navigate(DetailKey)

        navigator.goBack()

        assertEquals(PlaylistsKey, state.currentTab)
        assertEquals(listOf(PlaylistsKey), stack(PlaylistsKey))
    }

    @Test
    fun `back at the first screen of Playlists goes to Home`() {
        navigator.selectTab(PlaylistsKey)

        navigator.goBack()

        assertEquals(HomeKey, state.currentTab)
        assertEquals(listOf(PlaylistsKey), stack(PlaylistsKey))
    }

    @Test
    fun `back at the first screen of History goes to Home`() {
        navigator.selectTab(HistoryKey)

        navigator.goBack()

        assertEquals(HomeKey, state.currentTab)
        assertEquals(listOf(HistoryKey), stack(HistoryKey))
    }

    @Test
    fun `back at Home's first screen leaves the state unchanged`() {
        navigator.goBack()

        assertEquals(HomeKey, state.currentTab)
        assertEquals(listOf(HomeKey), stack(HomeKey))
    }

    @Test
    fun `asking twice to leave a page stays on its tab`() {
        navigator.selectTab(PlaylistsKey)
        navigator.navigate(DetailKey)

        navigator.goBackFrom(DetailKey)
        navigator.goBackFrom(DetailKey)

        assertEquals(PlaylistsKey, state.currentTab)
        assertEquals(listOf(PlaylistsKey), stack(PlaylistsKey))
    }

    @Test
    fun `a second tap while the next page opens does nothing`() {
        navigator.navigate(DetailKey)

        navigator.navigateFrom(DetailKey, HistoryKey)
        navigator.navigateFrom(DetailKey, HistoryKey)

        assertEquals(listOf(HomeKey, DetailKey, HistoryKey), stack(HomeKey))
    }

    @Test
    fun `tapping Edit twice opens one rotation page`() {
        navigator.selectTab(PlaylistsKey)

        navigator.navigateFrom(PlaylistsKey, RotationKey)
        navigator.navigateFrom(PlaylistsKey, RotationKey)

        assertEquals(listOf(PlaylistsKey, RotationKey), stack(PlaylistsKey))
    }

    @Test
    fun `back from the rotation page goes to Playlists, even asked twice`() {
        navigator.selectTab(PlaylistsKey)
        navigator.navigate(RotationKey)

        navigator.goBackFrom(RotationKey)
        navigator.goBackFrom(RotationKey)

        assertEquals(PlaylistsKey, state.currentTab)
        assertEquals(listOf(PlaylistsKey), stack(PlaylistsKey))
    }

    @Test
    fun `opening a workout twice shows one`() {
        navigator.openWorkout("workout")
        navigator.openWorkout("workout")

        assertEquals(listOf(HomeKey, WorkoutKey("workout")), stack(HomeKey))
    }

    @Test
    fun `a page shown on another tab replaces what that tab had open`() {
        navigator.selectTab(PlaylistsKey)
        navigator.navigate(DetailKey)
        navigator.selectTab(HomeKey)

        navigator.showOn(PlaylistsKey, DetailKey)
        navigator.showOn(PlaylistsKey, DetailKey)

        assertEquals(PlaylistsKey, state.currentTab)
        assertEquals(listOf(PlaylistsKey, DetailKey), stack(PlaylistsKey))
    }

    @Test
    fun `closing a workout removes it from every tab and shows Home`() {
        navigator.openWorkout("workout")
        navigator.selectTab(PlaylistsKey)
        navigator.navigate(DetailKey)
        navigator.openWorkout("workout")

        navigator.closeWorkout()

        assertEquals(HomeKey, state.currentTab)
        assertEquals(listOf(HomeKey), stack(HomeKey))
        assertEquals(listOf(PlaylistsKey, DetailKey), stack(PlaylistsKey))
    }

    private val finish = FinishKey("workout")

    @Test
    fun `a result replaces a workout started from Home`() {
        navigator.openWorkout("workout")

        navigator.showResult("workout")

        assertEquals(HomeKey, state.currentTab)
        assertEquals(listOf(HomeKey, finish), stack(HomeKey))
    }

    @Test
    fun `a result from the Playlists tab shows over Home`() {
        navigator.selectTab(PlaylistsKey)
        navigator.openWorkout("workout")

        navigator.showResult("workout")

        assertEquals(HomeKey, state.currentTab)
        assertEquals(listOf(HomeKey, finish), stack(HomeKey))
        assertEquals(listOf(PlaylistsKey), stack(PlaylistsKey))
    }

    @Test
    fun `the Playlists tab keeps its open page`() {
        navigator.selectTab(PlaylistsKey)
        navigator.navigate(DetailKey)
        navigator.openWorkout("workout")

        navigator.showResult("workout")

        assertEquals(listOf(HomeKey, finish), stack(HomeKey))
        assertEquals(listOf(PlaylistsKey, DetailKey), stack(PlaylistsKey))
    }

    @Test
    fun `asked twice, and Done twice`() {
        navigator.openWorkout("workout")
        navigator.showResult("workout")
        navigator.showResult("workout")
        assertEquals(listOf(HomeKey, finish), stack(HomeKey))

        navigator.goBackFrom(finish)
        navigator.goBackFrom(finish)

        assertEquals(HomeKey, state.currentTab)
        assertEquals(listOf(HomeKey), stack(HomeKey))
    }

    @Test
    fun `a past workout opens once, and closing it twice leaves History`() {
        val page = PastWorkoutKey("workout")
        navigator.selectTab(HistoryKey)

        navigator.navigateFrom(HistoryKey, page)
        navigator.navigateFrom(HistoryKey, page)
        assertEquals(listOf(HistoryKey, page), stack(HistoryKey))

        navigator.goBackFrom(page)
        navigator.goBackFrom(page)

        assertEquals(HistoryKey, state.currentTab)
        assertEquals(listOf(HistoryKey), stack(HistoryKey))
    }

    @Test
    fun `going home from a page clears its tab and shows the start tab`() {
        navigator.selectTab(PlaylistsKey)
        navigator.navigate(PlaylistKey("pull"))
        navigator.navigate(DetailKey)

        assertTrue(navigator.goHomeFrom(DetailKey))

        assertEquals(HomeKey, state.currentTab)
        assertEquals(listOf(PlaylistsKey), stack(PlaylistsKey))
    }

    @Test
    fun `going home asked twice, or from a page under another, does nothing more`() {
        navigator.navigate(DetailKey)
        navigator.navigate(PlaylistKey("pull"))

        assertFalse(navigator.goHomeFrom(DetailKey))
        assertEquals(listOf(HomeKey, DetailKey, PlaylistKey("pull")), stack(HomeKey))

        navigator.goBack()
        navigator.goHomeFrom(DetailKey)
        navigator.selectTab(PlaylistsKey)
        navigator.goHomeFrom(DetailKey)

        assertEquals(PlaylistsKey, state.currentTab)
        assertEquals(listOf(HomeKey), stack(HomeKey))
    }

    @Test
    fun `leaving a page for another tab works only while it is on top`() {
        navigator.navigate(DetailKey)
        navigator.navigate(PlaylistKey("pull"))

        navigator.showFirstFrom(DetailKey, PlaylistsKey)

        assertEquals(HomeKey, state.currentTab)
        assertEquals(listOf(HomeKey, DetailKey, PlaylistKey("pull")), stack(HomeKey))

        navigator.goBack()
        navigator.showFirstFrom(DetailKey, PlaylistsKey)

        assertEquals(PlaylistsKey, state.currentTab)
        assertEquals(listOf(HomeKey), stack(HomeKey))
        assertEquals(listOf(PlaylistsKey), stack(PlaylistsKey))

        // Asked again, as a second tap would.
        navigator.selectTab(HistoryKey)
        navigator.showFirstFrom(DetailKey, PlaylistsKey)

        assertEquals(HistoryKey, state.currentTab)
    }

    @Test
    fun `a lift and its workout open from History and close back to it`() {
        navigator.selectTab(HistoryKey)
        val lift = LiftKey("bench")
        val workout = PastWorkoutKey("w")

        navigator.navigateFrom(HistoryKey, lift)
        navigator.navigateFrom(HistoryKey, lift)
        navigator.navigateFrom(lift, workout)
        navigator.navigateFrom(lift, workout)

        assertEquals(listOf(HistoryKey, lift, workout), stack(HistoryKey))
        navigator.goBackFrom(workout)
        assertEquals(listOf(HistoryKey, lift), stack(HistoryKey))
        navigator.goBackFrom(lift)
        assertEquals(listOf(HistoryKey), stack(HistoryKey))
    }
}
