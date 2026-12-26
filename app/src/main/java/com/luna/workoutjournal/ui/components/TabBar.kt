package com.luna.workoutjournal.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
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

/** Shared by the pill and the page behind it, so they change together. */
fun <T> tabSwitchSpec(): FiniteAnimationSpec<T> = tween(250, easing = FastOutSlowInEasing)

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
            TabItem(
                tab = tab,
                selected = tab.key == currentTab,
                onClick = { onSelectTab(tab.key) }
            )
        }
    }
}

@Composable
private fun RowScope.TabItem(tab: Tab, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val label = stringResource(tab.label)
    val weight by animateFloatAsState(
        targetValue = if (selected) 1.5f else 1f,
        animationSpec = tabSwitchSpec(),
        label = "tabWeight"
    )
    val pillColor by animateColorAsState(
        targetValue = if (selected) scheme.primary else scheme.primary.copy(alpha = 0f),
        animationSpec = tabSwitchSpec(),
        label = "tabPill"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) scheme.onPrimary else TabInactive,
        animationSpec = tabSwitchSpec(),
        label = "tabContent"
    )
    val iconSize by animateDpAsState(
        targetValue = if (selected) 22.dp else 24.dp,
        animationSpec = tabSwitchSpec(),
        label = "tabIcon"
    )
    Row(
        modifier = Modifier
            .weight(weight)
            .fillMaxHeight()
            .clip(RoundedCornerShape(26.dp))
            .background(pillColor)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            // Wipes only the icon and label after it, so the name is read once, even mid-animation.
            .clearAndSetSemantics { contentDescription = label }
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(tab.icon),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(iconSize)
        )
        AnimatedVisibility(
            visible = selected,
            enter = expandHorizontally(tabSwitchSpec()) + fadeIn(tabSwitchSpec()),
            exit = shrinkHorizontally(tabSwitchSpec()) + fadeOut(tabSwitchSpec())
        ) {
            Text(
                text = label,
                color = contentColor,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                // No "…" while the pill is still growing.
                overflow = if (transition.isRunning) TextOverflow.Clip else TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp)
            )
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
