package com.luna.workoutjournal.ui.components

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.luna.workoutjournal.R

/** For what stands back: the thin plus and the weekday letters. */
internal val QuietGrey = Color(0xFF8F8F8F)

/** A thin grey plus, for an add that isn't the main thing on the page. */
@Composable
internal fun QuietPlusButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick, modifier) {
        Icon(
            painter = painterResource(R.drawable.ic_add_thin),
            contentDescription = label,
            tint = QuietGrey
        )
    }
}
