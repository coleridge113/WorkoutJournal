package com.luna.workoutjournal.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luna.workoutjournal.R
import com.luna.workoutjournal.ui.theme.Raised

/** What Home's card offers. */
sealed interface HomeCardContent {
    data class Unfinished(val workoutId: String, val playlistName: String) : HomeCardContent

    /** With no exercises, the playlist can't be started yet. */
    data class Next(val playlistId: String, val playlistName: String, val exerciseCount: Int) :
        HomeCardContent
}

/** The unfinished workout before the next playlist; null with neither. */
internal fun cardFor(data: HomeCardData): HomeCardContent? {
    data.open?.let { return HomeCardContent.Unfinished(it.id, it.playlistName) }
    val next = data.rotation.firstOrNull { it.isNext } ?: return null
    return HomeCardContent.Next(next.playlistId, next.playlistName, next.exerciseCount)
}

/** The next playlist in the rotation, or the workout still to be finished. */
@Composable
fun HomeCard(
    content: HomeCardContent,
    onStart: (playlistId: String, playlistName: String) -> Unit,
    onResume: (workoutId: String) -> Unit,
    onAddExercises: (playlistId: String) -> Unit,
    onChange: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Raised)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        when (content) {
            is HomeCardContent.Unfinished -> {
                Heading(content.playlistName, stringResource(R.string.card_unfinished))
                CardButton(R.string.resume) { onResume(content.workoutId) }
            }

            is HomeCardContent.Next -> {
                val count = content.exerciseCount
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Heading(
                        content.playlistName,
                        stringResource(
                            R.string.card_next,
                            pluralStringResource(R.plurals.exercise_count, count, count)
                        ),
                        Modifier.weight(1f)
                    )
                    ChangeLink(onChange)
                }
                if (count == 0) {
                    CardButton(R.string.add_exercises_button) {
                        onAddExercises(content.playlistId)
                    }
                } else {
                    CardButton(R.string.start_workout) {
                        onStart(content.playlistId, content.playlistName)
                    }
                }
            }
        }
    }
}

/** To pick another playlist. It is 44 high without pushing the card's rows apart. */
@Composable
private fun ChangeLink(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .layout { measurable, constraints ->
                val into = 8.dp.roundToPx()
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height - into * 2) {
                    placeable.place(0, -into)
                }
            }
            .heightIn(min = 44.dp)
            .widthIn(min = 44.dp)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterEnd
    ) {
        Text(
            text = stringResource(R.string.change),
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
            textDecoration = TextDecoration.Underline
        )
    }
}

@Composable
private fun Heading(name: String, note: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.semantics(mergeDescendants = true) { heading() },
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(text = name, style = MaterialTheme.typography.headlineSmall)
        Text(
            text = note,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CardButton(label: Int, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
    ) {
        Text(stringResource(label))
    }
}
