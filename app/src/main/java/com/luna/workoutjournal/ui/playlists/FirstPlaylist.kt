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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.ui.components.SaveFailed

/** The two ways to begin, shown while there are no playlists. */
@Composable
fun FirstPlaylist(
    state: NewPlaylistState,
    newPlaylist: NewPlaylist,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val button = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
        Button(onClick = newPlaylist::askName, modifier = button) {
            Text(stringResource(R.string.first_playlist_create), textAlign = TextAlign.Center)
        }
        Button(
            onClick = newPlaylist::askAboutStarters,
            modifier = button,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
        ) {
            Text(stringResource(R.string.first_playlist_starters), textAlign = TextAlign.Center)
        }
        if (state.startersFailed) SaveFailed()
    }
}

/** The dialogs for making playlists, and where to go once they are made. */
@Composable
fun PlaylistCreation(
    state: NewPlaylistState,
    newPlaylist: NewPlaylist,
    onShowPlaylists: () -> Unit,
    onOpenNewPlaylist: (String) -> Unit
) {
    LaunchedEffect(state.openPlaylistId) {
        state.openPlaylistId?.let {
            newPlaylist.playlistOpened()
            onOpenNewPlaylist(it)
        }
    }
    LaunchedEffect(state.showPlaylistsTab) {
        if (state.showPlaylistsTab) {
            newPlaylist.playlistsTabShown()
            onShowPlaylists()
        }
    }

    state.nameForm?.let { form ->
        NameDialog(
            title = stringResource(R.string.new_playlist),
            confirmLabel = stringResource(R.string.create),
            form = form,
            saving = state.saving,
            onNameChange = newPlaylist::nameChanged,
            onSave = newPlaylist::create,
            onDismiss = newPlaylist::closeName
        )
    }
    if (state.askingAboutStarters) {
        StarterPrompt(
            onAnswer = newPlaylist::createStarters,
            onDismiss = newPlaylist::dismissStarters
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
