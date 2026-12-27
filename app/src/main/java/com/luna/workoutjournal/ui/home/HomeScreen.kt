package com.luna.workoutjournal.ui.home

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.volumeKgText
import com.luna.workoutjournal.ui.components.SaveFailed
import com.luna.workoutjournal.ui.components.ScreenColumn
import com.luna.workoutjournal.ui.components.ScreenTitle
import com.luna.workoutjournal.ui.playlists.FirstPlaylist
import com.luna.workoutjournal.ui.playlists.PlaylistCreation
import com.luna.workoutjournal.ui.playlists.PlaylistsContent
import com.luna.workoutjournal.ui.playlists.PlaylistsViewModel
import com.luna.workoutjournal.ui.workout.StartWorkoutHost
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun HomeScreen(
    onShowPlaylists: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenWorkout: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlaylistsViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    ScreenColumn(modifier, spacing = 20.dp) {
        ScreenTitle(stringResource(R.string.tab_home))
        when (val content = state.content) {
            PlaylistsContent.Loading -> Unit

            PlaylistsContent.None -> FirstPlaylist(state.creation, viewModel.newPlaylist)

            is PlaylistsContent.Playlists -> {
                content.card?.let {
                    HomeCard(
                        content = it,
                        onStart = viewModel.starter::start,
                        onResume = onOpenWorkout,
                        onAddExercises = onOpenPlaylist
                    )
                }
                if (state.start.failed) SaveFailed()
                content.lastFinished?.let {
                    Text(
                        text = stringResource(
                            R.string.last_workout,
                            it.playlistName,
                            volumeKgText(it.volumeGrams)
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
    PlaylistCreation(state.creation, viewModel.newPlaylist, onShowPlaylists, onOpenPlaylist)
    StartWorkoutHost(state.start, viewModel.starter, onOpenWorkout)
}
