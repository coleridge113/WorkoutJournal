package com.luna.workoutjournal.ui.workout

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.luna.workoutjournal.R
import com.luna.workoutjournal.ui.components.MainChoice
import com.luna.workoutjournal.ui.components.OtherChoice
import com.luna.workoutjournal.ui.components.PlainChoice
import com.luna.workoutjournal.ui.components.Question
import com.luna.workoutjournal.ui.components.weekdayAndDate

/** The questions about finishing, discarding and a workout left for hours. */
@Composable
fun WorkoutDialog(question: WorkoutQuestion, viewModel: WorkoutViewModel) {
    when (question) {
        is WorkoutQuestion.SetsLeft -> Question(
            title = pluralStringResource(
                R.plurals.finish_with_sets_left,
                question.count,
                question.count
            ),
            onDismiss = viewModel::closeQuestion
        ) {
            MainChoice(stringResource(R.string.finish), viewModel::finish)
            OtherChoice(stringResource(R.string.keep_going), viewModel::closeQuestion)
            PlainChoice(stringResource(R.string.discard_workout), viewModel::askDiscard)
        }

        is WorkoutQuestion.Discard -> Question(
            title = stringResource(R.string.discard_question),
            message = if (question.onlyWarmUps) {
                stringResource(R.string.discard_only_warm_ups)
            } else if (question.setCount == 0) {
                stringResource(R.string.nothing_logged)
            } else {
                pluralStringResource(
                    R.plurals.discard_sets,
                    question.setCount,
                    question.setCount
                )
            },
            onDismiss = viewModel::closeQuestion
        ) {
            MainChoice(stringResource(R.string.discard), viewModel::discard)
            OtherChoice(stringResource(R.string.keep_going), viewModel::closeQuestion)
        }

        is WorkoutQuestion.Stale -> Question(
            title = stringResource(
                R.string.stale_title,
                question.playlistName,
                weekdayAndDate.format(question.date)
            ),
            failed = question.failed,
            // Back leaves the workout open, as it does on the screen.
            onDismiss = viewModel::leave,
            dismissOnOutsideTap = false
        ) {
            if (question.onlyWarmUps) {
                MainChoice(stringResource(R.string.keep_going), viewModel::keepGoing)
            } else {
                MainChoice(stringResource(R.string.finish_it), viewModel::finish)
                OtherChoice(stringResource(R.string.keep_going), viewModel::keepGoing)
            }
            PlainChoice(stringResource(R.string.discard), viewModel::askDiscard)
        }
    }
}
