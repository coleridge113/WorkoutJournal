# Workout detail, fixing mistakes, past months: design

Feature F11. No mockup exists. Rules: `docs/design/APP_FLOW.md`. Where they differ, this spec wins, and the build updates `APP_FLOW.md` to match.

## Goal
Tap a finished workout, on Home or in History, to see every set in it. Correct a set, remove one, add one you forgot, or delete the workout. On Home, go back to earlier months.

## Decisions

**From the user, at kickoff**
- A finished workout can have a set's weight and reps corrected, a set removed, and a missed set added to an exercise already in it. No reopening, no date change, no new exercise.
- A fix recalculates only that workout (volume, usual, level), against the finished workouts before it. Later workouts keep their saved level and usual. Usual and best for future workouts use the corrected numbers. Rejected: recoloring later workouts.
- Deleting asks first and is permanent, with no undo. The rotation stays where it is. Removing the last set offers to delete the workout; a finished workout never has zero sets.
- Earlier months can be browsed on Home.
- No schema change and no new library. Neither is needed.

**Auto-decided in planning**

| # | Decision |
|---|---|
| 1 | Auto-decided: "before" means the same playlist and an earlier start; with the same start, the lower id is earlier, everywhere. Rejected: ordering by finish time, because every list already goes by start. This also settles P56. |
| 2 | Auto-decided: saving a set with the numbers it already has changes nothing, not even the color. Rejected: recalculating anyway, because looking at a set could then recolor its workout. |
| 3 | Auto-decided: the page compares by the usual and level saved with the workout, in Home's words. Rejected: the Finish screen's result, because it compares with all other workouts, later ones included, and mixes saved ratings with today's volumes. |
| 4 | Auto-decided: a missed set counts the body weight and share of that exercise's last set in the workout. With none: the exercise's share now, and the body weight of the workout's latest set that has one, else the saved one. Rejected: always today's body weight, because past workouts keep the old value. |
| 5 | Auto-decided: a missed set goes last in its exercise and in the workout's order, timed at the workout's finish. Rejected: the time now, because that could be weeks after the workout. |
| 6 | Auto-decided: after a removal, the exercise's later sets move down a number. Rejected: leaving a gap, because the next workout would open blank when set 1 is missing. |
| 7 | Auto-decided, Low confidence: a missed set starts with the numbers of the exercise's previous set in that workout, else its plan. Rejected: "last time", because for an old workout that can be a later one. |
| 8 | Auto-decided, Low confidence: removing a set asks first. Rejected: removing at once, because Remove from playlist asks too and there is no undo. |
| 9 | Auto-decided: workouts open from Home's day line and History's rows. Rejected: also from the squares on a playlist's page, because two ways are enough to start with. |
| 10 | Auto-decided: ‹ and › sit on the "kg lifted in December" line and add no height. Rejected: a row of their own, because a six-week month would push Start workout behind the tab bar. |
| 11 | Auto-decided: ‹ stops at the month of your first finished workout, › at this month. Rejected: no limit, because it leads into empty months. |
| 12 | Auto-decided, Low confidence: an earlier month opens with its last workout day selected. Rejected: nothing selected, because the page would jump when you tap a day. |
| 13 | Auto-decided, Low confidence: leaving Home returns it to this month and today, except when coming back from a workout opened there. Rejected: remembering the month, because Home always opens on today. |
| 14 | Auto-decided: these changes live in a repository of their own. Rejected: loosening the live workout's methods, because their refusal of finished workouts protects history. |

## Behaviour

**The page.** Slides in like a playlist's page, without the tab bar.
- Back button, and a menu (read as "Workout options") with **Delete workout**.
- The playlist's name; the date ("Wed 23 Dec", with the year if it isn't this year); the heat square, the volume, and Home's comparison ("5% above your usual, new best"). Nothing for the comparison without a saved usual.
- Every exercise in the workout's list, in order, with its sets: "Set 1", "62.5 kg × 10". One without sets says "No sets". Beside each name: a grey **+** that adds a set.
- An exercise that counts body weight when none is known, in the workout or in Settings, says "Set your body weight in Settings to add a set." with **Open Settings** after the **+** is tapped. With an unknown share there is no **+**.

**Correcting.** Tapping a set opens the panel used during a workout, plus **Remove set**. Same limits, steps and unit rules (F09): a weight left alone keeps its exact grams. The set keeps its body weight, share, time and place.

**Adding.** **+** opens the same panel as "Set 4", filled in, without **Remove set**. Nothing is saved until **Save**.

**Removing.** "Remove set 2?" with **Remove** and **Cancel**. For the workout's only set: "This is the only set. Delete the workout?" with **Delete** and **Cancel**.

**Deleting.** "Delete this workout?", "Its 12 sets are deleted. This can't be undone.", **Delete** and **Cancel**. Then the page closes. The playlist, its plan, the rotation and other workouts stay.

**What a fix changes**

| Reads finished workouts | After a fix or delete |
|---|---|
| Home's total and heatmap, History | The new volume, color and comparison of that workout; other workouts as they were |
| Lifts | The corrected sets; a deleted session makes room for an older one |
| Usual, best and recent squares on Playlists and a playlist's page | Worked out from the corrected volumes |
| An unfinished workout: "Last" column, pre-fill, distance to usual and best | Follow at once. Its own sets, and numbers you have already changed, stay |
| Finish's "since last" | Read when a workout is finished, so the next one compares with the corrected one |
| Home with no playlists | Deleting the only workout brings back the first-launch offer |

**What a saved "New best" means.** It was the best when it was finished or last fixed. If an earlier workout is then corrected upwards it keeps its color, so it can be lower than the best on the playlist's page. Fixing it again rates it again. If deletions leave fewer than three workouts before it, a fix takes it to level 3 with no comparison, like any early workout.

**Months.** ‹ and › on the total's caption line, at least 48 dp, read as "Earlier month" and "Later month"; an unusable one is disabled. Total, heatmap and day line all follow the month. The caption adds the year if it isn't this year: "kg lifted in December 2025". The card under it stays. A new day returns Home to today. A tapped day's workouts each open their page.

**Failure and odd cases**
- A failed save or remove leaves the panel open with "Couldn't save. Try again."; a failed delete shows it on the page, which scrolls to it. Nothing is half saved.
- A failed read: "Couldn't load your workouts." with **Try again**, on the page and for a month.
- A workout deleted while its page is open, or restored after it is gone, closes the page. An unfinished one never opens here.
- A deleted playlist's workout opens and can be fixed as any other. Deleting the playlist changes nothing on the page.

**Accessibility.** Rows are buttons that keep the sentence they say today. Sets read "Set 1, 62.5 kg × 10" with the action "Correct".

## Out of scope
- Reopening, changing the date, new exercises, undoing a delete, recoloring later workouts.
- Correcting the body weight of a past set. Swiping between months. Cloud copies (F10).

## Named risks

| Risk | Caught by |
|---|---|
| **R1. A fix is half saved:** sets changed, results not | One transaction; tests that make the result's write fail after each kind of fix; own review |
| **R2. A fix touches something else:** another workout, the unfinished one, the rotation, the start, date or finish | Test comparing every other row before and after each change; own review |
| **R3. Rated against later workouts, or itself** | Tests fixing the middle one of several, with a heavier later one, another playlist's and equal starts |
| **R4. A screen shows old numbers** | A test per row of the table above, after a fix and after a delete; trial steps 2 and 5 |
| **R5. Set numbers clash or leave a gap** (unique index) | Tests removing the first, middle and last of four, then adding |
| **R6. A missed set counts the wrong body weight** | A test per case of decision 4 |
| **R7. A finished workout ends up with no sets** | The repository refuses; tests there and in the view model |
| **R8. The live workout's guarantees weaken** | Its methods and tests stay unchanged; new ones refuse an unfinished workout, with tests |
| **R9. Exact grams drift** in a correction or a missed set | View model tests with 62,500 g in lbs and 63,503 g in kg |
| **R10. Looking at a set recolors the workout** | Test: an earlier workout is fixed, then an unchanged save of a later one |
| **R11. Page left on a deleted workout, or closing twice** | View model and navigator tests |
| **R12. Start workout behind the tab bar** in a six-week month | Emulator check in August 2026, and as an earlier month |
| **R13. Quick taps on ‹ skip or show the wrong month's workouts** | View model tests with slow reads |

## Trial checklist
1. On Home, tap a day with a workout, then its line: the page shows your sets.
2. Correct one set's reps. Go back: Home's total, that day and History show the new volume.
3. Add a set to an exercise, then remove it again: the volume returns to what it was.
4. Remove sets until one is left, on a test workout: it offers to delete the workout.
5. Delete the test workout: it is gone from Home, History and the playlist's page, and what's next hasn't changed.
6. Go back a month with ‹, open a workout, and come back: you are still in that month. Go to Playlists and back: you are on today.
7. Start the playlist you corrected: the "Last" column shows the corrected numbers.
