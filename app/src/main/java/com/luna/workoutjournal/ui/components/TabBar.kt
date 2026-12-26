package com.luna.workoutjournal.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import com.luna.workoutjournal.R
import com.luna.workoutjournal.ui.navigation.HistoryKey
import com.luna.workoutjournal.ui.navigation.HomeKey
import com.luna.workoutjournal.ui.navigation.PlaylistsKey
import com.luna.workoutjournal.ui.theme.Raised
import com.luna.workoutjournal.ui.theme.TabInactive
import com.luna.workoutjournal.ui.theme.WorkoutJournalTheme

val TabBarHeight = 64.dp

private class Tab(val key: NavKey, @StringRes val label: Int, @DrawableRes val icon: Int)

private val tabs = listOf(
    Tab(HomeKey, R.string.tab_home, R.drawable.ic_tab_home),
    Tab(PlaylistsKey, R.string.tab_playlists, R.drawable.ic_tab_playlists),
    Tab(HistoryKey, R.string.tab_history, R.drawable.ic_tab_history)
)

@Composable
fun TabBar(currentTab: NavKey, onSelectTab: (NavKey) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(TabBarHeight)
            .clip(RoundedCornerShape(32.dp))
            .background(Raised)
            .padding(6.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        tabs.forEach { tab ->
            val selected = tab.key == currentTab
            val label = stringResource(tab.label)
            val contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else TabInactive
            Row(
                modifier = Modifier
                    .weight(if (selected) 1.5f else 1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(26.dp))
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                    )
                    .selectable(selected = selected, role = Role.Tab) { onSelectTab(tab.key) }
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(tab.icon),
                    // The selected tab's name is read from its label.
                    contentDescription = if (selected) null else label,
                    tint = contentColor,
                    modifier = Modifier.size(if (selected) 22.dp else 24.dp)
                )
                if (selected) {
                    Text(
                        text = label,
                        color = contentColor,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Preview(widthDp = 350)
@Composable
private fun TabBarPreview() {
    WorkoutJournalTheme {
        TabBar(currentTab = PlaylistsKey, onSelectTab = {})
    }
}
