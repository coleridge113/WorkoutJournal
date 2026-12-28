package com.luna.workoutjournal.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luna.workoutjournal.R

private const val CUT_LINES = 2

/** A note, cut to two lines. A tap shows all of a longer one, and another cuts it. */
@Composable
fun NoteText(text: String, modifier: Modifier = Modifier) {
    var open by rememberSaveable(text) { mutableStateOf(false) }
    var cut by remember(text) { mutableStateOf(false) }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        maxLines = if (open) Int.MAX_VALUE else CUT_LINES,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { if (!open) cut = it.hasVisualOverflow },
        modifier = modifier.then(
            if (cut || open) Modifier.clickable { open = !open } else Modifier
        )
    )
}

/** The "Note" heading with **Add** or **Edit**, and the note if there is one. */
@Composable
fun NoteSection(note: String?, onEdit: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.note),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() }
            )
            val spoken = stringResource(
                if (note == null) R.string.note_add else R.string.note_edit
            )
            CardLink(
                label = if (note == null) R.string.add else R.string.edit,
                onClick = onEdit,
                modifier = Modifier.semantics { contentDescription = spoken }
            )
        }
        note?.let { NoteText(it) }
    }
}
