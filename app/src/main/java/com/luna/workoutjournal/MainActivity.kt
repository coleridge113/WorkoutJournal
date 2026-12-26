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
import androidx.compose.ui.Modifier
import com.luna.workoutjournal.ui.AppShell
import com.luna.workoutjournal.ui.splash.SplashHost
import com.luna.workoutjournal.ui.theme.WorkoutJournalTheme

class MainActivity : ComponentActivity() {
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
                    SplashHost { AppShell() }
                }
            }
        }
    }
}
