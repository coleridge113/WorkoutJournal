package com.luna.workoutjournal.ui.playlists

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luna.workoutjournal.R
import com.luna.workoutjournal.data.PlaylistSummary
import com.luna.workoutjournal.data.RotationEntry
import com.luna.workoutjournal.ui.components.ScreenColumn
import com.luna.workoutjournal.ui.components.ScreenTitle
import com.luna.workoutjournal.ui.theme.Raised
import com.luna.workoutjournal.ui.theme.archivo
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun PlaylistsScreen(
    onOpenPlaylist: (String) -> Unit,
    onShowPlaylists: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlaylistsViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val content = state.content

    ScreenColumn(modifier, spacing = 20.dp) {
        ScreenTitle(stringResource(R.string.tab_playlists)) {
            if (content is PlaylistsContent.Playlists) NewPlaylistButton(viewModel::askName)
        }
        when (content) {
            PlaylistsContent.Loading -> Unit

            PlaylistsContent.None -> FirstPlaylist(state, viewModel)

            is PlaylistsContent.Playlists -> {
                if (content.rotation.isNotEmpty()) RotationCard(content.rotation)
                Column {
                    content.playlists.forEach { playlist ->
                        PlaylistRow(playlist, onClick = { onOpenPlaylist(playlist.id) })
                    }
                }
            }
        }
    }
    // A new playlist opens on top of this tab, so there is no tab to change.
    PlaylistCreation(state, viewModel, onShowPlaylists, onOpenPlaylist)
}

/** Only the way back and the name, for now. */
@Composable
fun PlaylistPage(
    playlistId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlaylistsViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val name = (state.content as? PlaylistsContent.Playlists)
        ?.playlists?.firstOrNull { it.id == playlistId }?.name

    ScreenColumn(modifier, bottomPadding = 20.dp) {
        IconButton(
            onClick = onBack,
            // The arrow lines up with the title below it.
            modifier = Modifier
                .offset(x = (-12).dp)
                .size(48.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_back),
                contentDescription = stringResource(R.string.back)
            )
        }
        if (name != null) {
            Text(
                text = name,
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.semantics { heading() }
            )
        }
    }
}

@Composable
private fun NewPlaylistButton(onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(48.dp),
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        )
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_add),
            contentDescription = stringResource(R.string.new_playlist)
        )
    }
}

@Composable
private fun RotationCard(rotation: List<RotationEntry>) {
    val separator = stringResource(R.string.rotation_separator)
    val next = rotation.map {
        if (it.isNext) stringResource(R.string.rotation_next, it.playlistName) else null
    }
    val marked = SpanStyle(
        color = MaterialTheme.colorScheme.onSurface,
        fontFamily = archivo(weight = 750, width = 100f)
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Raised)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = stringResource(R.string.rotation),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = buildAnnotatedString {
                rotation.forEachIndexed { index, entry ->
                    if (index > 0) append(separator)
                    val label = next[index]
                    if (label == null) {
                        append(entry.playlistName)
                    } else {
                        withStyle(marked) { append(label) }
                    }
                }
            },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PlaylistRow(playlist: PlaylistSummary, onClick: () -> Unit) {
    val count = pluralStringResource(
        R.plurals.exercise_count,
        playlist.exerciseCount,
        playlist.exerciseCount
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(text = playlist.name, style = MaterialTheme.typography.headlineSmall)
        Text(
            text = if (playlist.inRotation) {
                count
            } else {
                stringResource(R.string.not_in_rotation, count)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
