# Playlists: design

Feature F03. Look: `docs/design/screens/Playlists.dc.html` and `PullDay.dc.html`. Rules: `docs/design/APP_FLOW.md`. Where they differ, this spec wins, and the build updates `APP_FLOW.md` to match.

## Goal
Set up your training: create playlists, fill them with exercises, and plan sets, reps and weight. After this, everything a workout needs exists; F04 adds logging.

## Decisions

"Mine" marks choices made while writing, not asked.

| Decision | Rejected | Why |
|---|---|---|
| Home and Playlists both offer the first playlist while there are none | Playlists only | The app opens on Home |
| The Push/Pull/Legs shortcut asks whether to fill the playlists with exercises | Always filled, or always empty | User's choice |
| **+** asks for a name, then opens the new playlist | One long form | Quicker, nothing half-filled to lose |
| Tick several exercises, then add them together | One at a time | A new playlist needs five or so |
| Before a search: yours, then 40 common ones, then the rest A to Z | Plain A to Z | 657 entries, many obscure |
| Own exercises can be created, not renamed or deleted | Full editing now | Another screen; later ticket |
| An unknown body-weight share must be answered to add the exercise | Skip it | Otherwise it interrupts a workout |
| Planned sets, reps and weight are edited in a panel after adding | Ask on adding | Keeps adding fast |
| Removing an exercise asks "Are you sure?" | Remove at once, with Undo | User's choice |
| Rename and delete are in a three-dot menu; delete asks first | A screen to restore deleted playlists | Rare |
| Start buttons, past sessions, usual and best, and "Edit" on the rotation card are left out | Greyed out | No buttons that do nothing |
| Mine: playlists are listed in rotation order, then the others A to Z | Newest first | No creation date is saved; avoids a schema change |
| Mine: the share is asked when you tick the exercise | One by one after "Add" | Cancelling affects only that exercise |
| Mine: every exercise's panel shows its share | Only body-weight ones | A share set to 0% by mistake stays fixable |

## Behaviour

**First launch.** With no playlists, Home and Playlists show **Create your first playlist** and **Use Push, Pull, Legs**. Nothing shows until the saved data has loaded, so the offer never flashes for someone who has playlists. Once one exists, Home says "No workouts yet" as today (F06 replaces it). Deleting the last playlist brings the offer back.

**The shortcut** opens a prompt: "Add exercises too?" with **Fill them for me** and **I'll add my own**; dismissing it creates nothing. Either way Push day, Pull day and Leg day are created in one step, join the rotation in that order with Push next, and the Playlists tab opens. It does nothing if a playlist already exists, so a double tap can't make six. Filled playlists plan 3 sets of 10, weight blank:

| Playlist | Exercises (names in the built-in list) |
|---|---|
| Push day | Barbell Bench Press - Medium Grip, Barbell Incline Bench Press - Medium Grip, Dumbbell Shoulder Press, Side Lateral Raise, Triceps Pushdown |
| Pull day | Pull-up, Bent Over Barbell Row, Wide-Grip Lat Pulldown, Face Pull, Barbell Curl |
| Leg day | Barbell Squat, Romanian Deadlift, Leg Press, Lying Leg Curls, Standing Calf Raises |

**Names.** Trimmed, 1 to 40 characters, no two visible playlists the same ignoring capitals ("You already have a playlist called Push day"). A deleted playlist's name can be reused. Renaming follows the same rules.

**Playlists tab.** Rotation card: full names in order, the next one marked, for example "Push day, **Pull day next**, Leg day"; hidden when the rotation is empty. Each row shows the name and "5 exercises", plus "Not in your rotation" when true. A new playlist joins the end of the rotation; the first one becomes next.

**Playlist page** (tab bar hidden). Exercises with their plan, **Add exercise**, and the three-dot menu.
- Reorder by dragging the handle (≡) on the right of a row; dragging starts at once, and the page scrolls at its edges. The order saves on release; if that fails, the saved order shows again with "Couldn't save. Try again." Screen readers get "Move Face Pull up" and "down" actions on the row instead.
- Plan text: "3 sets of 10", "3 sets of 10, 60 kg", or for a share above 0% "3 sets of 8, body weight" and "3 sets of 8, body weight + 10 kg".
- Delete: "Delete Push day? It leaves your rotation. Past workouts stay in History." Every place it holds in the rotation goes, and if it was next, the next remaining different playlist becomes next. Then back to the list.

**Exercise panel** (tap an exercise). Buttons for sets (1 to 20), reps (1 to 100) and weight (0 to 1,000 kg, steps of 2.5); tap a number to type it. Weight can be blank; + from blank gives 2.5. It says: "Used the first time you do this exercise. After that, you start from last time." The share row has **Change**, noting that it applies in every playlist and past workouts keep the old value. **Remove from playlist** asks "Remove Face Pull from Pull day?"; past sets stay.

**Picker** (tab bar hidden). Search box, one muscle filter at a time, tick list, and **Add 4 exercises**.
- Search ignores capitals, hyphens and spaces, and matches words in any order: "pull up" finds "Pull-up". It looks at names only.
- The order (yours, common, rest) also applies to results. "Yours" is exercises in any playlist and ones you created.
- Exercises already in this playlist show as added and can't be ticked. Ticks survive searching, filtering and rotating the phone. Leaving without adding drops them.
- Added exercises go to the end in the order ticked, planned as 3 sets of 10, weight blank. All are added, or none.
- Ticking one with an unknown share asks "How much of your body do you lift?": all of it (100%), most of it (65%), about half (50%), none, only added weight (0%), or your own number from 0 to 100. Cancelling leaves it unticked. The answer is saved with **Add**, and isn't asked again.

**Your own exercise.** "Create an exercise" in the picker, using the search text as the name. Name (same rules as playlists, checked against all visible exercises), main muscle from the built-in list's 17, and "Does it use your body weight?"; yes asks the share, no means 0%. It is saved at once and comes back ticked. Its equipment is saved as "other".

**Common ones.** The 15 above, plus: Dumbbell Bench Press, Incline Dumbbell Press, Machine Bench Press, Dumbbell Flyes, Cable Crossover, Push-up, Dips - Chest Version, Dips - Triceps Version, Standing Military Press, Lying Triceps Press, Chin-Up, One-Arm Dumbbell Row, Seated Cable Rows, Barbell Shrug, Barbell Deadlift, Dumbbell Bicep Curl, Hammer Curls, Leg Extensions, Seated Leg Curl, Barbell Hip Thrust, Dumbbell Lunges, Split Squat with Dumbbells, Seated Calf Raise, Crunches, Hanging Leg Raise.

**Saving and failures.** Every change saves at once; there is no Save button for plan edits. If a save fails, nothing is half-written, the screen shows what is really saved, and it says "Couldn't save. Try again." Typed names stay. If the exercise list isn't there, the picker offers **Try again**, which loads it; filling the shortcut loads it first too.

**Data.** No schema change: version 1 already has every field. One new library: Koin's Compose ViewModel support (`koin-compose-viewmodel`, same Koin version), because these are the first screens with ViewModels. Approved by the user on 2026-12-26. Added during the trial, also approved: `sh.calvin.reorderable` for drag to reorder.

## Out of scope
- Starting a workout, body weight, rest time per exercise (F04). Past sessions, usual and best (F05). Editing the rotation (F07). kg/lbs setting (F09); weights show in kg.
- Renaming or deleting your own exercises. Later corrections to built-in shares (P07 with P08): they skip any share that differs from the shipped one, so answers given here are safe without a new field.

## Named risks

| Risk | Caught by |
|---|---|
| Deleting a playlist breaks the rotation (repeats, it was next, it was the only one) | Database tests for each case; separate review of the data task |
| A failure or double tap leaves half a shortcut, or duplicates | Database tests: fail partway, run twice |
| The shortcut or picker runs before the exercise list has loaded on a fresh install | Test the shortcut on an empty database; trial step 1 |
| A starter or common exercise doesn't match the built-in list | Test every one against `exercises.json`, and that starters have a known share |
| Fast taps on − and +, or quick drags, save an old value last | ViewModel tests with slow saves; trial step 5 |
| An unknown share gets in as 0%, or a cancelled question adds the exercise | Tests at the repository and the picker |
| The offer flashes at someone who has playlists | ViewModel test of the loading state; trial step 8 |
| Scrolling and searching 657 rows stutters | Search off the main thread; tried on `Workout_Test` and in trial step 3 |
| The keyboard covers a field or button, or large text cuts one off | Checked on `Workout_Test` at the largest text size; trial step 4 |

## Trial checklist
1. Clear the app's data (this erases what's in it) and open it. Home shows the two choices. Pick Push, Pull, Legs, then **Fill them for me**: three playlists with 5 exercises each, Push day next.
2. Tap **+** and name one "push day": it refuses. Name it "Upper body": it opens empty and is last in the rotation.
3. Add exercise: search "pull up", filter by a muscle, scroll the list, tick four, add them together.
4. Tick "Crunches": it asks how much of your body you lift. Cancel, then tick it again and answer. Create your own exercise too.
5. Tap an exercise, press + quickly many times, type a weight, and drag a few exercises to new places by their handles. Go back and reopen: all kept.
6. Remove an exercise: it asks first.
7. Rename a playlist, then delete Push day: it asks first, and Pull day becomes next.
8. Swipe the app away and reopen it. Everything is still there, and Home doesn't flash the first-playlist choices.
