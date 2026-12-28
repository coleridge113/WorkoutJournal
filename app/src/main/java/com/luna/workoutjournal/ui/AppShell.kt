package com.luna.workoutjournal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.luna.workoutjournal.data.newId
import com.luna.workoutjournal.ui.account.AccountScreen
import com.luna.workoutjournal.ui.components.TabBar
import com.luna.workoutjournal.ui.components.TabBarMargin
import com.luna.workoutjournal.ui.components.tabSwitchSpec
import com.luna.workoutjournal.ui.finish.FinishScreen
import com.luna.workoutjournal.ui.history.HistoryScreen
import com.luna.workoutjournal.ui.history.LiftScreen
import com.luna.workoutjournal.ui.home.HomeScreen
import com.luna.workoutjournal.ui.navigation.AccountKey
import com.luna.workoutjournal.ui.navigation.ChoosePlaylistKey
import com.luna.workoutjournal.ui.navigation.FillInKey
import com.luna.workoutjournal.ui.navigation.FinishKey
import com.luna.workoutjournal.ui.navigation.HistoryKey
import com.luna.workoutjournal.ui.navigation.HomeKey
import com.luna.workoutjournal.ui.navigation.LiftKey
import com.luna.workoutjournal.ui.navigation.Navigator
import com.luna.workoutjournal.ui.navigation.PastWorkoutKey
import com.luna.workoutjournal.ui.navigation.PickerKey
import com.luna.workoutjournal.ui.navigation.PickerTarget
import com.luna.workoutjournal.ui.navigation.PlaylistKey
import com.luna.workoutjournal.ui.navigation.PlaylistsKey
import com.luna.workoutjournal.ui.navigation.RotationKey
import com.luna.workoutjournal.ui.navigation.SettingsKey
import com.luna.workoutjournal.ui.navigation.TopTab
import com.luna.workoutjournal.ui.navigation.WorkoutKey
import com.luna.workoutjournal.ui.navigation.rememberNavigationState
import com.luna.workoutjournal.ui.past.ChoosePlaylistScreen
import com.luna.workoutjournal.ui.past.FillInScreen
import com.luna.workoutjournal.ui.past.FillInViewModel
import com.luna.workoutjournal.ui.past.PastWorkoutScreen
import com.luna.workoutjournal.ui.playlists.PickerScreen
import com.luna.workoutjournal.ui.playlists.PlaylistScreen
import com.luna.workoutjournal.ui.playlists.PlaylistsScreen
import com.luna.workoutjournal.ui.rotation.RotationScreen
import com.luna.workoutjournal.ui.settings.SettingsScreen
import com.luna.workoutjournal.ui.workout.WorkoutScreen
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The tabs' screens with the floating tab bar over them. A fresh start with [openWorkoutId] opens
 * on that workout; a restored app keeps the screens it had.
 */
@Composable
fun AppShell(openWorkoutId: String?, modifier: Modifier = Modifier) {
    val state = rememberNavigationState(
        startTab = HomeKey,
        tabs = TopTab.entries.map { it.key }.toSet(),
        onStartTab = openWorkoutId?.let(::WorkoutKey)
    )
    val navigator = remember(state) { Navigator(state) }

    Box(modifier.fillMaxSize()) {
        // A page left open on the Playlists tab would otherwise stay under this one.
        val showPlaylist = { id: String -> navigator.showOn(PlaylistsKey, PlaylistKey(id)) }
        // On the tab itself already, selecting it again would close the page just opened.
        val showPlaylists = {
            if (state.currentTab != PlaylistsKey) navigator.selectTab(PlaylistsKey)
        }
        NavDisplay(
            entries = state.toDecoratedEntries(
                entryProvider {
                    // A tab without a screen here does not compile.
                    TopTab.entries.forEach { tab ->
                        when (tab) {
                            TopTab.Home -> entry<HomeKey>(metadata = tabSlide(tab)) {
                                HomeScreen(
                                    onShowPlaylists = showPlaylists,
                                    onChangePlaylist = { navigator.showFirst(PlaylistsKey) },
                                    onOpenPlaylist = showPlaylist,
                                    onOpenWorkout = navigator::openWorkout,
                                    onOpenPastWorkout = {
                                        navigator.navigateFrom(HomeKey, PastWorkoutKey(it))
                                    },
                                    onAddWorkout = {
                                        val choose = ChoosePlaylistKey(it.toEpochDay())
                                        navigator.navigateFrom(HomeKey, choose)
                                    },
                                    onEditRotation = {
                                        navigator.showOn(PlaylistsKey, RotationKey)
                                    },
                                    onOpenSettings = {
                                        navigator.navigateFrom(HomeKey, SettingsKey)
                                    },
                                    active = state.currentStack.lastOrNull() == HomeKey
                                )
                            }

                            TopTab.Playlists -> entry<PlaylistsKey>(metadata = tabSlide(tab)) {
                                PlaylistsScreen(
                                    onOpenPlaylist = { navigator.navigate(PlaylistKey(it)) },
                                    onShowPlaylists = showPlaylists,
                                    onOpenWorkout = navigator::openWorkout,
                                    onEditRotation = {
                                        navigator.navigateFrom(PlaylistsKey, RotationKey)
                                    }
                                )
                            }

                            TopTab.History -> entry<HistoryKey>(metadata = tabSlide(tab)) {
                                HistoryScreen(
                                    onOpenWorkout = {
                                        navigator.navigateFrom(HistoryKey, PastWorkoutKey(it))
                                    },
                                    onOpenLift = {
                                        navigator.navigateFrom(HistoryKey, LiftKey(it))
                                    }
                                )
                            }
                        }
                    }
                    entry<PlaylistKey>(metadata = slideOutOnBack) { key ->
                        PushedPage(state.currentStack.lastOrNull() == key, navigator) {
                            PlaylistScreen(
                                playlistId = key.id,
                                onBack = { navigator.goBackFrom(key) },
                                onAddExercise = {
                                    val picker = PickerKey(PickerTarget.Playlist(key.id))
                                    navigator.navigateFrom(key, picker)
                                },
                                onOpenWorkout = navigator::openWorkout
                            )
                        }
                    }
                    entry<RotationKey>(metadata = slideOutOnBack) { key ->
                        PushedPage(state.currentStack.lastOrNull() == key, navigator) {
                            RotationScreen(onBack = { navigator.goBackFrom(key) })
                        }
                    }
                    entry<SettingsKey>(metadata = slideOutOnBack) { key ->
                        PushedPage(state.currentStack.lastOrNull() == key, navigator) {
                            SettingsScreen(
                                onBack = { navigator.goBackFrom(key) },
                                onSignIn = { navigator.navigateFrom(key, AccountKey) }
                            )
                        }
                    }
                    entry<AccountKey>(metadata = slideOutOnBack) { key ->
                        PushedPage(state.currentStack.lastOrNull() == key, navigator) {
                            val back = { navigator.goBackFrom(key) }
                            AccountScreen(onDone = back, onBack = back)
                        }
                    }
                    entry<PastWorkoutKey>(metadata = slideOutOnBack) { key ->
                        PushedPage(state.currentStack.lastOrNull() == key, navigator) {
                            PastWorkoutScreen(
                                workoutId = key.workoutId,
                                onBack = { navigator.goBackFrom(key) }
                            )
                        }
                    }
                    entry<LiftKey>(metadata = slideOutOnBack) { key ->
                        val onTop = state.currentStack.lastOrNull() == key
                        PushedPage(onTop, navigator) {
                            LiftScreen(
                                exerciseId = key.exerciseId,
                                onTop = onTop,
                                onBack = { navigator.goBackFrom(key) },
                                onOpenWorkout = {
                                    navigator.navigateFrom(key, PastWorkoutKey(it))
                                }
                            )
                        }
                    }
                    entry<ChoosePlaylistKey>(metadata = slideOutOnBack) { key ->
                        PushedPage(state.currentStack.lastOrNull() == key, navigator) {
                            ChoosePlaylistScreen(
                                epochDay = key.epochDay,
                                onBack = { navigator.goBackFrom(key) },
                                onChoose = {
                                    // The workout's id lasts as long as the page's key.
                                    val page = FillInKey(it, key.epochDay, newId())
                                    navigator.navigateFrom(key, page)
                                },
                                onShowPlaylists = {
                                    // Home's stack is left at its first screen.
                                    navigator.goHomeFrom(key)
                                    navigator.showFirst(PlaylistsKey)
                                }
                            )
                        }
                    }
                    entry<FillInKey>(metadata = slideOutOnBack) { key ->
                        val viewModel: FillInViewModel = koinViewModel { parametersOf(key) }
                        // The page asks first once something was changed.
                        val back = { if (!viewModel.back()) navigator.goBackFrom(key) }
                        val onTop = state.currentStack.lastOrNull() == key
                        PushedPage(onTop, navigator, back) {
                            FillInScreen(
                                viewModel = viewModel,
                                onTop = onTop,
                                onBack = back,
                                onHome = { navigator.goHomeFrom(key) },
                                onAddExercise = { added ->
                                    val target =
                                        PickerTarget.Past(key.workoutId, key.epochDay, added)
                                    navigator.navigateFrom(key, PickerKey(target))
                                }
                            )
                        }
                    }
                    entry<WorkoutKey>(metadata = slideOutOnBack) { key ->
                        val pick = { target: PickerTarget ->
                            navigator.navigateFrom(key, PickerKey(target))
                        }
                        Surface(Modifier.fillMaxSize()) {
                            WorkoutScreen(
                                workoutId = key.workoutId,
                                active = state.currentStack.lastOrNull() == key,
                                onClose = navigator::closeWorkout,
                                onFinished = { navigator.showResult(key.workoutId) },
                                onAddExercise = { pick(PickerTarget.Today(key.workoutId)) },
                                onSwap = { pick(PickerTarget.Swap(key.workoutId, it)) }
                            )
                        }
                    }
                    entry<FinishKey>(metadata = slideOutOnBack) { key ->
                        PushedPage(state.currentStack.lastOrNull() == key, navigator) {
                            FinishScreen(
                                workoutId = key.workoutId,
                                onDone = { navigator.goBackFrom(key) }
                            )
                        }
                    }
                    entry<PickerKey>(metadata = slideOutOnBack) { key ->
                        PushedPage(state.currentStack.lastOrNull() == key, navigator) {
                            PickerScreen(
                                target = key.target,
                                onBack = { navigator.goBackFrom(key) }
                            )
                        }
                    }
                }
            ),
            onBack = navigator::goBack,
            transitionSpec = { tabFade() },
            popTransitionSpec = { tabFade() }
        )
        // Only a tab's first screen has the bar. It floats, so nothing moves as it fades.
        AnimatedVisibility(
            visible = state.currentStack.size == 1,
            enter = fadeIn(tabSwitchSpec()),
            exit = fadeOut(tabSwitchSpec()),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            TabBar(
                currentTab = state.currentTab,
                onSelectTab = navigator::selectTab,
                modifier = Modifier
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                        )
                    )
                    .padding(start = TabBarMargin, end = TabBarMargin, bottom = TabBarMargin)
            )
        }
    }
}

/** Between screens that don't slide. */
private fun tabFade() = fadeIn(tabSwitchSpec()) togetherWith fadeOut(tabSwitchSpec())

/** Under this in a tab screen's metadata: its place in the bar. */
private const val TAB_PLACE = "tabPlace"

/**
 * Tabs slide: a new one comes in from the side it sits on in the bar, and going
 * back to the start tab, by button or swipe, slides the current one off to the right.
 */
private fun tabSlide(tab: TopTab) = mapOf<String, Any>(TAB_PLACE to tab.ordinal) +
    NavDisplay.transitionSpec {
        // Null, from a pushed page, leaves the usual fade.
        (initialState.metadata[TAB_PLACE] as? Int)?.let { from ->
            val side = if (tab.ordinal < from) -1 else 1
            slideInHorizontally(tween(TAB_SLIDE)) { it * side } togetherWith
                slideOutHorizontally(tween(TAB_SLIDE)) { -it * side }
        }
    } + NavDisplay.popTransitionSpec {
        slideBack(tween(BACK_SLIDE))
    } + NavDisplay.predictivePopTransitionSpec {
        slideBack(swipeSpec(BACK_SLIDE))
    }

private const val TAB_SLIDE = 300

/** Back to the start tab, by button or swipe. */
private const val BACK_SLIDE = 150

/** Back from a pushed page. Only the page moves, so it looks quicker than a tab does. */
private const val PAGE_BACK_SLIDE = 250

private fun slideBack(spec: FiniteAnimationSpec<IntOffset>) =
    slideInHorizontally(spec) { width -> -width } togetherWith
        slideOutHorizontally(spec) { width -> width }

// Linear, so the screen keeps up with the finger.
private fun swipeSpec(millis: Int) = tween<IntOffset>(millis, easing = LinearEasing)

/**
 * Going back from a pushed page, by button or swipe, slides it off to the right
 * over the page under it. See [PushedPage].
 */
private val slideOutOnBack = NavDisplay.popTransitionSpec { slideOut(tween(PAGE_BACK_SLIDE)) }

private fun slideOut(spec: FiniteAnimationSpec<IntOffset>) =
    EnterTransition.None togetherWith slideOutHorizontally(spec) { width -> width }

/**
 * A pushed page. It takes the back swipe over from [NavDisplay], so the swipe plays
 * the same slide as the back button once the finger lifts. NavDisplay's own swipe
 * handling drops a popped page on release, with nothing left to slide. [onBack] is
 * for a page that has something to do first.
 */
@Composable
private fun PushedPage(
    onTop: Boolean,
    navigator: Navigator,
    onBack: () -> Unit = navigator::goBack,
    content: @Composable () -> Unit
) {
    BackHandler(enabled = onTop, onBack = onBack)
    Surface(Modifier.fillMaxSize(), content = content)
}
