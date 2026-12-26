package com.luna.workoutjournal.ui.splash

import android.animation.ValueAnimator
import androidx.compose.animation.Animatable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal const val SPLASH_MINIMUM_MILLIS = 1_000L
private const val PLATE_MILLIS = 420
private const val INNER_DELAY_MILLIS = 150
private const val OUTER_DELAY_MILLIS = 330
private const val FADE_MILLIS = 200

// CSS ease-out.
private val EaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)

/**
 * Shows the splash over [content] on a fresh start, until it has played and [ready] is true.
 * `finished` is saved, so an app that Android restores skips it. [content] isn't built until the
 * splash is done.
 */
@Composable
fun SplashHost(ready: Boolean, content: @Composable () -> Unit) {
    var finished by rememberSaveable { mutableStateOf(false) }
    val dataReady by rememberUpdatedState(ready)
    val animate = remember { ValueAnimator.areAnimatorsEnabled() }
    val inner = remember { Animatable(if (animate) PlateUnlit else InnerPlateLit) }
    val outer = remember { Animatable(if (animate) PlateUnlit else OuterPlateLit) }

    LaunchedEffect(Unit) {
        if (!finished) {
            withFrameNanos {}
            // Waits for the plates too, so a slowed-down animation setting never cuts them off.
            coroutineScope {
                launch { delay(SPLASH_MINIMUM_MILLIS) }
                launch { snapshotFlow { dataReady }.first { it } }
                if (animate) {
                    launch {
                        inner.animateTo(
                            InnerPlateLit,
                            tween(PLATE_MILLIS, INNER_DELAY_MILLIS, EaseOut)
                        )
                    }
                    launch {
                        outer.animateTo(
                            OuterPlateLit,
                            tween(PLATE_MILLIS, OUTER_DELAY_MILLIS, EaseOut)
                        )
                    }
                }
            }
            finished = true
        }
    }

    Box {
        if (finished) content()
        AnimatedVisibility(
            visible = !finished,
            enter = EnterTransition.None,
            exit = if (animate) fadeOut(tween(FADE_MILLIS)) else ExitTransition.None
        ) {
            SplashScreen(
                innerPlates = { inner.value },
                outerPlates = { outer.value },
                // Absorbs taps so they can't reach the app while the splash fades.
                modifier = Modifier.pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent().changes.forEach { it.consume() }
                    }
                }
            )
        }
    }
}
