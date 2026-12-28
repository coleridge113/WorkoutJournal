package com.luna.workoutjournal

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luna.workoutjournal.data.AccountRepository
import com.luna.workoutjournal.domain.Today
import com.luna.workoutjournal.domain.WeightUnit
import com.luna.workoutjournal.ui.AppShell
import com.luna.workoutjournal.ui.LaunchUiState
import com.luna.workoutjournal.ui.LaunchViewModel
import com.luna.workoutjournal.ui.account.AccountScreen
import com.luna.workoutjournal.ui.account.SwitchQuestion
import com.luna.workoutjournal.ui.components.LocalWeightUnit
import com.luna.workoutjournal.ui.splash.SplashHost
import com.luna.workoutjournal.ui.theme.WorkoutJournalTheme
import com.luna.workoutjournal.ui.unitOr
import org.koin.android.ext.android.inject
import org.koin.compose.viewmodel.koinViewModel

class MainActivity : ComponentActivity() {
    private val today: Today by inject()

    private val accounts: AccountRepository by inject()

    // At each start of the app too.
    override fun onStart() {
        super.onStart()
        today.refresh()
        accounts.resume()
    }

    // The app is laid out for one text size. Set here, so dialogs and sheets get it too.
    override fun attachBaseContext(newBase: Context) {
        val fixed = Configuration(newBase.resources.configuration).apply { fontScale = 1f }
        super.attachBaseContext(newBase.createConfigurationContext(fixed))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android fades its own black splash out over ours, hiding the start of the animation.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { it.remove() }
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            WorkoutJournalTheme {
                Surface(Modifier.fillMaxSize()) {
                    val launch = koinViewModel<LaunchViewModel>()
                    val state by launch.uiState.collectAsStateWithLifecycle()
                    val ready = state as? LaunchUiState.Ready
                    // Kept for an app Android restores, which is built before the read ends.
                    var lastUnit by rememberSaveable { mutableStateOf(WeightUnit.KG) }
                    val unit = state.unitOr(lastUnit)
                    SideEffect { lastUnit = unit }
                    // Kept too, so a restored Log in doesn't flash the app first.
                    var lastAsk by rememberSaveable { mutableStateOf(false) }
                    val askSignIn = ready?.askSignIn ?: lastAsk
                    SideEffect { lastAsk = askSignIn }
                    SplashHost(ready = ready != null) {
                        CompositionLocalProvider(LocalWeightUnit provides unit) {
                            if (askSignIn) {
                                AccountScreen(onDone = launch::signInAnswered)
                            } else {
                                AppShell(openWorkoutId = ready?.openWorkoutId)
                            }
                            SwitchQuestion()
                        }
                    }
                }
            }
        }
    }
}
