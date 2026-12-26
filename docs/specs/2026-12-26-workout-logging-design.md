# Workout logging: design

Feature F04. Look: `docs/design/screens/Workout.dc.html`. Rules: `docs/design/APP_FLOW.md`. Where they differ, this spec wins, and the build updates `APP_FLOW.md` to match.

## Goal
Start a playlist, log each set in about one tap, rest, and finish. Nothing logged is ever lost, even if the app is closed mid-workout. After this the app can be used at the gym; F05 adds the Finish screen and F06 the heatmap.

## Decisions

"Mine" marks choices made while writing, not asked.

| Decision | Rejected | Why |
|---|---|---|
| Start from Home, the Playlists tab and the playlist page | Leave Home for F06 | Home is where you land; F06 builds on the card |
| Starting while another workout is unfinished asks what to do | Silently open the old one | Looks like the wrong button was pressed |
| A workout untouched for over 12 hours asks before continuing | Always continue | Today's sets would land on an old day's square |
| A workout can be discarded, sets included | Undo one by one | A test workout would count toward your usual |
| Finishing with planned sets left asks first | Finish at once | It can't be reopened until F11 |
| Tap a logged set to correct it | Undo only | Fixing set 1 would undo everything after it |
| "Add a set" after the planned sets, for today only | Planned sets only | Extra sets are common |
| Swap or add exercises for today only, inside the workout | Edit the playlist instead | User's choice |
| Rest ends with a vibration and a notification, screen off or not | Only inside the app | The phone is locked between sets |
| Body weight is asked when an exercise first needs it | When the workout starts | Asked only if needed |
| Deleting a playlist with an unfinished workout is refused | Finish it afterwards | No workout for a playlist that is gone |
| Mine: a workout saves its own exercise list when it starts | Read the playlist live and save only the changes | Needed for swaps (see Data), and one list is simpler than a playlist plus corrections |
| Mine: correcting your body weight also corrects this workout's sets | Only later sets | Otherwise a typo stays in today's volume. Finished workouts never change |
| Mine: rest is timed by an exact Android alarm | A service running during each rest | No service to keep alive; works if the app is swiped away. Android documents no limit for an app in active use, but 7 an hour in deep sleep |

## Behaviour

**Starting.** Start is on Home's card, on each row of the Playlists tab and on the playlist page.
- An empty playlist has no Start button; its page offers **Add exercise**.
- Home shows the next playlist in the rotation with **Start workout**. If a workout is unfinished it shows that one with **Resume**. If the next playlist is empty, the button is **Add exercises** and opens its page. Below, once there is one: "Last workout: Pull day, 6,830 kg".
- Starting the playlist that is already open resumes it.
- Another one open: "Pull day isn't finished", with **Resume Pull day**, **Finish it and start Push day**, and Cancel. Finishing and starting is one step: both happen or neither.
- An open workout with no sets is dropped without asking.

**The list.** Starting copies the playlist's exercises, plan and rest into the workout. Later edits to the playlist apply from the next workout. Swaps and additions never change the playlist.

**The workout screen** (tab bar hidden).
- Top: down arrow, playlist name, **Finish**. Then today's square, live volume, bar and goal text. The square uses the same rule as the saved level, from the first set on.
- Goal text: "4,095 kg to your usual", then "300 kg to your best", "Matches your best", "New best". Distances round up, so it never says 0 kg. The bar fills toward your best. With fewer than 3 finished workouts of this playlist there is no bar: "Your usual shows after 3 finished workouts. 1 so far."
- One numbered button per exercise, a check mark when its planned sets are done. More than five scroll sideways.
- Rows for each planned set: last time's result and today's. Body-weight exercises read "Body × 8" and "Body + 10 × 8".
- Weight and reps boxes follow the pre-fill rules; planned values come from the workout's list. Tap a number to type it. Weight 0 to 1,000 kg in steps of 2.5, reps 1 to 100.
- Blank weight counts as 0 on a body-weight exercise; otherwise it must be filled before **Log set 1** works. Blank reps must be filled; + or − starts from today's previous set, or 1 if there is none.
- Numbers changed but not logged survive switching exercise, not closing the app.
- After the planned sets the main button is **Next: Lat pulldown**, the next unfinished exercise, wrapping round. With all done it is **Finish workout**. The main button stays in view while the middle scrolls.
- **Add a set** appears once the planned sets are done and opens one more row, pre-filled as usual. It can be used again after logging that one. An empty extra row is not saved.
- **Undo last set** removes the newest set and shows its exercise. Hidden when there is none.
- Reopening shows the exercise of the last logged set, or the next unfinished one if that is done.

**Correcting a set.** Tapping a logged set opens a panel with its weight and reps and **Save**. Its number, order, share and time stay the same. Numbers not yet logged follow the correction unless you changed them.

**Swap and add, for today.** The **+** after the numbered buttons opens the F03 picker, adding to the end of today's list. A three-dot menu beside the exercise name has **Swap for today** and **Remove for today**.
- Swap picks one exercise. With no sets logged it takes the old one's place. With some logged, the old one stays, its planned sets cut to those done, and the new one comes next with the sets that were left. Not offered once the planned sets are done.
- The new one keeps the old one's planned reps and rest; its weight is blank unless you've done it before. Added ones get 3 sets of 10.
- Remove is offered only with no sets logged and another exercise left.
- Exercises already in today's list can't be ticked. An unknown body-weight share is asked, as in F03.
- The workout still counts for its playlist: its total, usual and the rotation.

**Body weight.** Opening an exercise with a share above 0% asks "What's your body weight?" if it isn't saved: 20 to 300 kg, blank at first. Cancelling is allowed; the main button then says **Add your body weight**. Once saved, the line under the name reads "Counts your body weight, 70 kg"; tapping it changes it, for this workout's sets too.

**Leaving, finishing, discarding.**
- The down arrow or Back leaves the workout open. With no sets logged it is dropped, swaps included.
- **Finish** with planned sets left: "Finish with 6 sets left?", with **Finish**, **Keep going** and **Discard workout**. Discard asks once more: "Discard this workout? Its 7 sets are deleted." With no sets logged, Finish only offers to discard.
- With everything done, Finish finishes at once. Discarding is also in the three-dot menu.
- Afterwards Home opens. A discarded workout doesn't move the rotation.

**Reopening.** An unfinished workout opens after the splash instead of Home. If the saved data takes over 2 seconds more than the splash, or fails to load, Home opens, and its card still offers Resume.
- Over 12 hours since the last set (or since the start, with none), the screen first asks: "Pull day from Fri 25 Dec isn't finished", with **Finish it**, **Keep going** and **Discard**. This applies however it is opened. With no sets, it is dropped.
- Finishing one that old saves the last set's time as its end. A workout always belongs to the day it started.

**Rest.** Logging a set starts the countdown: "Rest 1:24" with **Skip**. It doesn't start when every exercise is done. Undo, finishing and discarding stop it; the next set restarts it.
- Length: 90 seconds, or the exercise's own, set in the playlist's exercise panel. Steps of 15 seconds up to 10 minutes; 0 is "Off". It belongs to that playlist.
- Off screen, a silent notification counts down. When rest ends the phone vibrates and it says "Rest is over. Next: Barbell row, set 3". With the app in view it only vibrates. Tapping it opens the app.
- Android asks to allow notifications after the first set that starts a rest, on Android 13 and newer. Refused: the countdown works in the app only, and it doesn't ask again.
- It vibrates only, no sound (assumed, not confirmed). Do Not Disturb and the phone's own vibration settings still win.

**Deleting a playlist** with an unfinished workout: "Finish or discard your Push day workout first." If that workout has no sets, it is dropped and the playlist deleted.

**Saving and failures.** Each set is saved as it is logged, and saves finish even if you leave. A failed save changes nothing, keeps your numbers and says "Couldn't save. Try again." Home's "No workouts yet" goes away; History says "Your workouts will show here" until F08.

**Data: database version 2.** Weights show in kg until F09.

| Change | Approval |
|---|---|
| `logged_set.sequence`: the order sets were logged in, for undo (P11). Existing rows numbered by their current order | Approved |
| Drop the indexes on `logged_set.workoutId` and `playlist_exercise.playlistId` (P09) | Approved |
| `settings.exerciseListVersion`, empty until P07 uses it | Approved |
| New table `workout_exercise`: id, workout, exercise, position, planned sets, reps and weight, rest | Approved 2026-12-26 |

Why the table: version 1 saves only logged sets, and exercises only in playlists. A swap would lose the new exercise if the app were closed before its first set. The exercise swapped out would also come back after closing, even with sets logged for the new one.

## Out of scope
- Finish screen (F05), heatmap (F06), settings for default rest and units (F09), changing finished workouts (F11).
- Reordering exercises during a workout, and deleting one set from the middle.
- P07 and P08: a separate small fix before real logging, after this update (assumed, not confirmed).

## Named risks

| Risk | Caught by |
|---|---|
| The update loses playlists or set order | Test from a real version 1 file with rows in every table; separate review; trial step 1 |
| A double tap logs two sets | A save names the set number it expects; taps within half a second of a save are ignored; tests with slow saves |
| Leaving while the first set is saving drops the workout | One queue for workout saves; the drop checks for sets when it runs; test |
| "Finish it and start" or a swap half happens | Database tests that fail partway |
| A correction or undo breaks set numbers, volume or pre-fill | Tests first |
| Saved navigation shows the workout twice, or a finished one | Navigator tests; a finished or missing workout closes its screen; app killed and restored on `Workout_Test` |
| The splash hangs, or Home flashes first | Tests with slow and failing loads; trial step 6 |
| Rest ends late with the phone locked | Tried on `Workout_Test`, forced into deep sleep; trial step 5 on the real phone. If late there, use Android's alarm-clock alarm, which is never delayed but shows an alarm icon |
| `USE_EXACT_ALARM` is limited on Google Play to apps such as alarms, timers and calendars | Fine for an app installed directly; revisit before any Play release |
| The picker change breaks adding to playlists | F03's picker tests stay as they are; trial step 4 |
| A small screen hides the main button | Checked on `Workout_Test` at 320 dp |

## Trial checklist
1. Install over the current app without clearing data. All playlists, plans and the rotation are still there.
2. Start the next playlist from Home. Type a weight, log a few sets with the main button, and go back and forth between exercises. On Pull-up it asks your body weight.
3. Correct an earlier set, undo one, and add a fourth set to an exercise.
4. Swap an exercise before logging it, swap another after one set, and add one. Swipe the app away and reopen it: it returns to the workout with everything kept. The playlist itself hasn't changed.
5. Allow notifications, log a set and lock the phone: it vibrates when rest ends. Do this for several sets in a row, once with the app swiped away.
6. Leave with the down arrow. Home offers Resume. Start another playlist: it asks about the unfinished one. Try deleting the unfinished one: it refuses.
7. Finish early: it asks first. Home shows the total, and the next playlist has moved on.
8. Start one more, log a set, then discard it: the rotation doesn't move.
