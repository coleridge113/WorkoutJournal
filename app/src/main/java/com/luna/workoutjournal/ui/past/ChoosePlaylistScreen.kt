package com.luna.workoutjournal.ui.past

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luna.workoutjournal.R
import com.luna.workoutjournal.ui.components.BackButton
import com.luna.workoutjournal.ui.components.LoadFailed
import com.luna.workoutjournal.ui.components.workoutDate
import com.luna.workoutjournal.ui.theme.Control
import com.luna.workoutjournal.ui.theme.TextSecondary
import java.time.LocalDate
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The first step of adding a workout to a past day. */
@Composable
fun ChoosePlaylistScreen(
    epochDay: Long,
    onBack: () -> Unit,
    onChoose: (playlistId: String) -> Unit,
    onShowPlaylists: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ChoosePlaylistViewModel = koinViewModel { parametersOf(epochDay) }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        TopBar(onBack)
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 20.dp)
        ) {
            Text(
                text = stringResource(R.string.past_choose_title),
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = workoutDate(state.date, state.today),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
            )
            when (val content = state.content) {
                ChooseContent.Loading -> Unit

                ChooseContent.Failed -> LoadFailed(viewModel::retry)

                ChooseContent.None -> {
                    Text(
                        text = stringResource(R.string.past_no_playlists),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    Button(onClick = onShowPlaylists, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.past_go_to_playlists))
                    }
                }

                is ChooseContent.Playlists -> content.rows.forEach {
                    Row(it, state.today, onClick = { onChoose(it.id) })
                }
            }
        }
    }
}

/** Back, with the flow's name in the middle. */
@Composable
internal fun TopBar(onBack: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        BackButton(onBack, Modifier.align(Alignment.CenterStart))
        Text(
            text = stringResource(R.string.past_add_title),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.align(Alignment.Center)
        )
    }
}

@Composable
private fun Row(playlist: ChoosePlaylist, today: LocalDate, onClick: () -> Unit) {
    HorizontalDivider(color = Control)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 68.dp)
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(text = playlist.name, style = MaterialTheme.typography.titleMedium)
        Text(
            text = playlist.lastDone
                ?.let { stringResource(R.string.past_last_done, workoutDate(it, today)) }
                ?: stringResource(R.string.past_not_done),
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
    }
}
