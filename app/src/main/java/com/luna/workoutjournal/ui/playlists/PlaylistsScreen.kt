package com.luna.workoutjournal.ui.playlists

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.DayName
import com.luna.workoutjournal.domain.DayWorkout
import com.luna.workoutjournal.domain.PlaylistRecord
import com.luna.workoutjournal.domain.PlaylistSummary
import com.luna.workoutjournal.domain.RotationEntry
import com.luna.workoutjournal.domain.dayName
import com.luna.workoutjournal.domain.volumeKgText
import com.luna.workoutjournal.ui.components.HeatSquares
import com.luna.workoutjournal.ui.components.ScreenColumn
import com.luna.workoutjournal.ui.components.ScreenTitle
import com.luna.workoutjournal.ui.theme.Raised
import com.luna.workoutjournal.ui.theme.archivo
import com.luna.workoutjournal.ui.workout.StartWorkoutHost
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.koin.compose.viewmodel.koinViewModel

// The app's words are English, so its dates are too.
private val weekday = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)
private val shortDate = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

@Composable
fun PlaylistsScreen(
    onOpenPlaylist: (String) -> Unit,
    onShowPlaylists: () -> Unit,
    onOpenWorkout: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlaylistsViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val content = state.content
    var today by remember { mutableStateOf(LocalDate.now()) }
    // Back from another app, the day may have changed.
    LifecycleStartEffect(Unit) {
        today = LocalDate.now()
        onStopOrDispose {}
    }

    ScreenColumn(modifier, spacing = 20.dp) {
        ScreenTitle(stringResource(R.string.tab_playlists)) {
            if (content is PlaylistsContent.Playlists) NewPlaylistButton(viewModel::askName)
        }
        when (content) {
            PlaylistsContent.Loading -> Unit

            PlaylistsContent.None -> FirstPlaylist(state, viewModel)

            is PlaylistsContent.Playlists -> {
                if (content.rotation.isNotEmpty()) RotationCard(content.rotation)
                if (state.start.failed) SaveFailed()
                val nextId = content.rotation.firstOrNull { it.isNext }?.playlistId
                Column {
                    content.playlists.forEach { playlist ->
                        PlaylistRow(
                            playlist = playlist,
                            record = content.records[playlist.id],
                            today = today,
                            isNext = playlist.id == nextId,
                            onClick = { onOpenPlaylist(playlist.id) },
                            onStart = { viewModel.starter.start(playlist.id, playlist.name) }
                        )
                    }
                }
            }
        }
    }
    // A new playlist opens on top of this tab, so there is no tab to change.
    PlaylistCreation(state, viewModel, onShowPlaylists, onOpenPlaylist)
    StartWorkoutHost(state.start, viewModel.starter, onOpenWorkout)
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
private fun PlaylistRow(
    playlist: PlaylistSummary,
    record: PlaylistRecord?,
    today: LocalDate,
    isNext: Boolean,
    onClick: () -> Unit,
    onStart: () -> Unit
) {
    val count = pluralStringResource(
        R.plurals.exercise_count,
        playlist.exerciseCount,
        playlist.exerciseCount
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onClick)
                .padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text = playlist.name, style = MaterialTheme.typography.headlineSmall)
            val about = if (playlist.inRotation) {
                count
            } else {
                stringResource(R.string.not_in_rotation, count)
            }
            Text(
                text = record?.let { withLast(about, it.recent.last(), today) } ?: about,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            record?.let { HeatSquares(it.recent, Modifier.padding(top = 6.dp)) }
        }
        // An empty playlist has nothing to start.
        if (playlist.exerciseCount > 0) StartRowButton(playlist.name, isNext, onStart)
    }
}

/** Filled for the playlist that is next in the rotation. */
@Composable
private fun StartRowButton(name: String, isNext: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(52.dp)
            .then(
                if (isNext) Modifier else Modifier.border(2.dp, colors.outline, CircleShape)
            ),
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = if (isNext) colors.primary else Color.Transparent,
            contentColor = if (isNext) colors.onPrimary else colors.onSurface
        )
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_play),
            contentDescription = stringResource(R.string.start_named, name)
        )
    }
}

/** [about] the playlist, then its latest total and day. */
@Composable
private fun withLast(about: String, last: DayWorkout, today: LocalDate): String {
    val total = volumeKgText(last.volumeGrams)
    val format = when (dayName(last.date, today)) {
        DayName.TODAY -> return stringResource(R.string.last_today, about, total)
        DayName.WEEKDAY -> weekday
        DayName.DATE -> shortDate
    }
    return stringResource(R.string.last_on, about, total, format.format(last.date))
}
