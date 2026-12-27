package com.luna.workoutjournal.ui.rotation

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luna.workoutjournal.R
import com.luna.workoutjournal.domain.RotationEntry
import com.luna.workoutjournal.ui.components.SaveFailed
import com.luna.workoutjournal.ui.theme.Raised
import org.koin.compose.viewmodel.koinViewModel
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

// List keys that no place id can be.
private const val HEADER_KEY = "#header"
private const val ADD_KEY = "#add"
private const val COMING_KEY = "#coming"

/** How far apart the parts of the page sit; rows are closer. */
private val SectionGap = 20.dp
private val RowGap = 8.dp

@Composable
fun RotationScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RotationViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val rotation = state.rotation

    val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    val reorderState = rememberReorderableLazyListState(
        lazyListState = listState,
        // Scrolling starts above the navigation bar, which the list runs under.
        scrollThresholdPadding = PaddingValues(bottom = navigationBar)
    ) { from, to ->
        viewModel.movePlace(from.key as String, to.key as String)
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                )
            ),
        contentPadding = PaddingValues(
            start = 20.dp,
            top = 10.dp,
            end = 20.dp,
            bottom = 20.dp + navigationBar
        ),
        verticalArrangement = Arrangement.spacedBy(RowGap)
    ) {
        item(key = HEADER_KEY) {
            Header(
                loaded = rotation != null,
                saveFailed = state.saveFailed,
                onBack = onBack,
                modifier = Modifier.padding(bottom = SectionGap - RowGap)
            )
        }
        if (rotation == null) return@LazyColumn
        itemsIndexed(rotation, key = { _, it -> it.itemId }) { index, place ->
            ReorderableItem(
                state = reorderState,
                key = place.itemId,
                // Rows slide aside, but appear and go at once.
                animateItemModifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)
            ) { isDragging ->
                PlaceRow(
                    place = place,
                    isFirst = index == 0,
                    isLast = index == rotation.lastIndex,
                    isDragging = isDragging,
                    onDragStarted = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onDragStopped = viewModel::saveOrder,
                    onMakeNext = { viewModel.makeNext(place.itemId) },
                    onMove = { up -> viewModel.move(place.itemId, up) },
                    onRemove = { viewModel.remove(place.itemId) }
                )
            }
        }
        item(key = ADD_KEY) {
            AddToRotation(
                playlists = state.playlists,
                onAdd = viewModel::add,
                modifier = Modifier.padding(top = SectionGap - RowGap)
            )
        }
        item(key = COMING_KEY) {
            ComingUp(
                names = state.comingUp,
                // Every place passed over would be read out.
                announce = !reorderState.isAnyItemDragging,
                modifier = Modifier.padding(top = SectionGap - RowGap)
            )
        }
    }
}

@Composable
private fun Header(
    loaded: Boolean,
    saveFailed: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // The arrow lines up with the edge of the text below.
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .offset(x = (-12).dp)
                .size(48.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_back),
                contentDescription = stringResource(R.string.back)
            )
        }
        Text(
            text = stringResource(R.string.rotation),
            style = MaterialTheme.typography.displaySmall,
            modifier = Modifier.semantics { heading() }
        )
        if (loaded) {
            Text(
                text = stringResource(R.string.rotation_hint),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (saveFailed) SaveFailed()
    }
}

/** One place. A tap makes it next; its handle drags it. */
@Composable
private fun ReorderableCollectionItemScope.PlaceRow(
    place: RotationEntry,
    isFirst: Boolean,
    isLast: Boolean,
    isDragging: Boolean,
    onDragStarted: () -> Unit,
    onDragStopped: () -> Unit,
    onMakeNext: () -> Unit,
    onMove: (up: Boolean) -> Unit,
    onRemove: () -> Unit
) {
    val elevation by animateDpAsState(if (isDragging) 6.dp else 0.dp, label = "lift")
    val up = stringResource(R.string.move_up, place.playlistName)
    val down = stringResource(R.string.move_down, place.playlistName)
    val colors = MaterialTheme.colorScheme
    Surface(
        color = when {
            place.isNext -> colors.primary
            isDragging -> colors.surfaceContainerHigh
            else -> Raised
        },
        contentColor = if (place.isNext) colors.onPrimary else colors.onSurface,
        shape = RoundedCornerShape(18.dp),
        shadowElevation = elevation
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 60.dp)
                .padding(end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onMakeNext)
                    .semantics {
                        customActions = listOfNotNull(
                            CustomAccessibilityAction(up) {
                                onMove(true)
                                true
                            }.takeUnless { isFirst },
                            CustomAccessibilityAction(down) {
                                onMove(false)
                                true
                            }.takeUnless { isLast }
                        )
                    }
                    .heightIn(min = 60.dp)
                    .padding(start = 16.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = place.playlistName,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (place.isNext) {
                    Text(
                        text = stringResource(R.string.next_tag),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            Box(
                modifier = Modifier
                    .draggableHandle(
                        onDragStarted = { onDragStarted() },
                        onDragStopped = onDragStopped
                    )
                    .size(48.dp),
                contentAlignment = Alignment.Center
            ) {
                // Screen readers move rows with the actions above instead.
                Icon(painter = painterResource(R.drawable.ic_drag), contentDescription = null)
            }
            IconButton(onClick = onRemove, modifier = Modifier.size(48.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(
                        R.string.remove_from_rotation,
                        place.playlistName
                    )
                )
            }
        }
    }
}

@Composable
private fun AddToRotation(
    playlists: List<PlaylistToAdd>,
    onAdd: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(R.string.add_to_rotation)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            playlists.forEach { playlist ->
                val label = stringResource(R.string.add_named_to_rotation, playlist.name)
                OutlinedButton(
                    onClick = { onAdd(playlist.id) },
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .semantics {
                            contentDescription = label
                        },
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Text(playlist.name)
                }
            }
        }
    }
}

@Composable
private fun ComingUp(names: List<String>, announce: Boolean, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier.padding(bottom = 10.dp)
        )
        SectionTitle(R.string.coming_up)
        val separator = stringResource(R.string.rotation_separator)
        Text(
            text = if (names.isEmpty()) {
                stringResource(R.string.rotation_empty)
            } else {
                names.joinToString(separator)
            },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics {
                if (announce) liveRegion = LiveRegionMode.Polite
            }
        )
    }
}

@Composable
private fun SectionTitle(text: Int) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { heading() }
    )
}
