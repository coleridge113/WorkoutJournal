package com.luna.workoutjournal.ui.playlists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R

/** The two ways to begin, shown while there are no playlists. */
@Composable
fun FirstPlaylist(
    state: PlaylistsUiState,
    viewModel: PlaylistsViewModel,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val button = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
        Button(onClick = viewModel::askName, modifier = button) {
            Text(stringResource(R.string.first_playlist_create), textAlign = TextAlign.Center)
        }
        Button(
            onClick = viewModel::askAboutStarters,
            modifier = button,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
        ) {
            Text(stringResource(R.string.first_playlist_starters), textAlign = TextAlign.Center)
        }
        if (state.startersFailed) {
            Text(
                text = stringResource(R.string.save_failed),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
    }
}

/** The dialogs for making playlists, and where to go once they are made. */
@Composable
fun PlaylistCreation(
    state: PlaylistsUiState,
    viewModel: PlaylistsViewModel,
    onShowPlaylists: () -> Unit,
    onOpenNewPlaylist: (String) -> Unit
) {
    LaunchedEffect(state.openPlaylistId) {
        state.openPlaylistId?.let {
            viewModel.playlistOpened()
            onOpenNewPlaylist(it)
        }
    }
    LaunchedEffect(state.showPlaylistsTab) {
        if (state.showPlaylistsTab) {
            viewModel.playlistsTabShown()
            onShowPlaylists()
        }
    }

    state.nameForm?.let { form ->
        NameDialog(
            title = stringResource(R.string.new_playlist),
            confirmLabel = stringResource(R.string.create),
            form = form,
            saving = state.saving,
            onNameChange = viewModel::nameChanged,
            onSave = viewModel::create,
            onDismiss = viewModel::closeName
        )
    }
    if (state.askingAboutStarters) {
        StarterPrompt(
            onAnswer = viewModel::createStarters,
            onDismiss = viewModel::dismissStarters
        )
    }
}

@Composable
private fun StarterPrompt(onAnswer: (filled: Boolean) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.starters_prompt)) },
        confirmButton = {
            Button(onClick = { onAnswer(true) }) {
                Text(stringResource(R.string.starters_fill))
            }
        },
        dismissButton = {
            TextButton(onClick = { onAnswer(false) }) {
                Text(stringResource(R.string.starters_empty))
            }
        }
    )
}
