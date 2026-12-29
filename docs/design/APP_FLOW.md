# Workout app: flow and rules

A personal weightlifting log. You pick a workout playlist (Push day, Pull day, Leg day), log your sets, and the day fills in on a heatmap. The color shows how heavy the day was compared with your usual for that playlist.

This document describes how the app should behave. The screens in `screens/` show how it should look.

**How to read it**
- Rules with no label come from the owner or from the approved discussion of the flow.
- **[Proposed]** marks a rule filled in while designing. The owner accepted all of them on 2026-12-26.
- The owner's answers to the open questions are at the end. They override the mockups.

## Scope

**In the first version**
- Weightlifting, including body-weight exercises
- Playlists you can create and edit
- A rotation you can customize
- Heatmap, workout history, progress per lift
- Optional sign-in with email or Google, to keep a cloud copy of your data. The [cloud sync design](../specs/2026-12-28-cloud-sync-design.md) has the rules, and overrides `login-create-account/` where they differ

**Not in the first version**
- Cardio
- Sharing or social features

## The main loop

1. Open the app on **Home**. See this month's heatmap and the next playlist in the rotation.
2. Tap **Start workout**.
3. Log each set. Weight and reps are already filled in, so most sets take one tap.
4. A rest timer starts after each set.
5. Tap **Finish**. See the total and what improved.
6. Today's square fills in on the heatmap, and the rotation moves to the next playlist.

## Screen map

| Screen | File | Opens from | Leads to |
| --- | --- | --- | --- |
| Home | `Main.dc.html` | App launch, tab bar | Workout, Playlists, Edit rotation, Settings, Workout detail, Which playlist? |
| Workout | `Workout.dc.html` | Home, Playlists, Playlist detail | Finish, Home |
| Finish | `Finish.dc.html` | Workout | Home |
| Playlists | `Playlists.dc.html` | Tab bar, "Change" on Home | Playlist detail, Edit rotation, Workout |
| Playlist detail | `PullDay.dc.html` | Playlists | Workout, Playlists, Exercise picker |
| Exercise picker | none | Playlist detail, Fill-in | Back to where it was opened |
| Edit rotation | `Rotation.dc.html` | "Edit" on Playlists, "Edit rotation" on Home | Playlists |
| History | `History.dc.html` | Tab bar | Workout detail, Lift page |
| Lift page | [handover](lift-page/LIFT_PAGE.md) | A row in History → Lifts | Workout detail, History |
| Workout detail | none | A day's line on Home, a row in History, a session on the Lift page | Home, History, Lift page |
| Settings | none | The gear on Home | Home |
| Which playlist? | none | A past day's line on Home | Fill-in, Playlists, Home |
| Fill-in | none | Which playlist? | Exercise picker, Home |

The tab bar has three tabs: Home, Playlists and History. It is hidden on Workout, Finish, Playlist detail, Exercise picker, Edit rotation, Workout detail, Lift page, Settings, Which playlist? and Fill-in.

## Rules

### Volume

- Set volume = weight in kg × reps.
- Body-weight exercises: set volume = (body weight × the exercise's body-weight share + added weight) × reps. The share is 100% for pull-ups and dips and 65% for push-ups, and can be edited per exercise.
- Workout volume = the sum of all logged sets except warm-ups.
- A warm-up is saved and shown, but counts in no figure: volume, usual, best, pre-fill, the heavier hint, Lifts, Muscles or "since last". Sets planned and set numbers leave it out; "Set 1" is the first set that counts ([warm-up sets design](../specs/2026-12-28-warm-up-sets-design.md)).
- **[Proposed]** Save the body weight and share used with each set, so changing them later doesn't alter past workouts.
- Weights show in kg or lbs, set by the user. Switching units changes only what is shown and typed, never saved history.
- A weight shows at most two decimals in kg and one in lbs (1 lb = 453.59237 g), rounded half up. Volumes are whole kg or lb.
- **An exercise's own unit:** any exercise, built-in too, can be set to kg or lbs in a playlist's exercise panel, or left at **Same as app**. Its weights show and step in that unit everywhere, the same in every playlist, and a set written without its unit gets it when it differs from the app's. Volumes and body weight stay in the app's unit. Changing it converts nothing.
- **Mixed weights:** a set can be loaded with kg and lb plates. Each unit has its own box, holding the total of that unit on both sides (or one side's plates when typed per side, below); the second opens with **Add lb** or **Add kg**, and the total is shown under them. Both parts are saved, the total in grams, and both are filled in next time. A mixed weight is written as one total with `*` ("40.41* × 8", read aloud as "mixed weight") wherever one set's weight is written. Volume and comparisons use the total. Playlist plans keep one unit. Details: [mixed units design](../specs/2026-12-28-mixed-units-design.md).
- **Per side, with a bar:** an exercise can be typed as the plates on one side. **2× per side** under the boxes is off by default and remembered with the bar for each exercise; exercises that use body weight don't have it. Turning it on keeps the total. Barbell exercises start with the Olympic bar (20 kg or 45 lb, following the unit until one is picked), others with none; a bar is 0 to 100 kg. The bar counts in the box of the exercise's unit; the other box holds plates only. The line under the boxes reads "100 kg total  20 bar + 2 × 40". Changing the bar keeps the plates, so the total changes; logged sets keep theirs. A filled-in weight below the bar is raised to it, but opening a logged set never changes it: that one opens as a total. Sets save the total, so volume, bests and history don't change. In the set panel the toggle and bar count for that set only. Details: [per-side weight design](../specs/2026-12-29-per-side-weight-design.md).
- Differences and lift figures are between the numbers shown, so a change too small to show is no change. Colors, percents and "New best" are worked out from what is saved.
- The Lift page is the exception: it rounds the exact change of its estimate, not the difference of the two numbers shown.

### Heatmap color

Each workout is compared with your usual **for that same playlist**, never with other playlists. Leg day is naturally heavier than push day, so raw volume would always make leg days look strongest.

`percent = round((workout volume / usual − 1) × 100)`

Check these from top to bottom and use the first match:

| Condition | Level | Color |
| --- | --- | --- |
| Volume is higher than the previous best for this playlist | New best | `#FFE9DC` |
| percent is 5 or more | 4 | `#FF8A4C` |
| percent is 0 to 4 | 3 | `#D94A14` |
| percent is −4 to −1 | 2 | `#8C3012` |
| percent is −5 or less | 1 | `#4A1B0D` |

The comparison with your own usual is confirmed. The details below are not:

- **[Proposed]** The exact cut-offs in the table.
- **[Proposed]** Usual = the average of your last 8 finished workouts of that playlist, not counting the current one.
- **[Proposed]** With fewer than 3 past workouts of a playlist, use level 3 and don't show a comparison or "New best".
- **[Proposed]** Work out the level when a workout is finished and save it, so old squares don't change color as your usual moves.
- **[Proposed]** With two workouts on one day, the square uses the higher level and the day's detail lists both.
- A workout added to a past day is rated against the earlier ones only. Later workouts keep their level and usual.
- Fixing a finished workout rates that workout again, against the ones before it only. Later workouts keep their saved level and usual, so a saved "New best" means it was the best when it was finished or last fixed.
- Workouts are ordered by when they started. Of two with the same start, the one with the lower id is the earlier, in every list.

Days without a workout:

| Day | Square |
| --- | --- |
| Past day, no workout | Empty, solid grey outline |
| Today | White outline, filled once a workout is finished |
| Future day | Empty, dashed grey outline |

### Rotation

- An ordered list of playlists. It starts empty, and each new playlist joins the end. Choosing the Push/Pull/Legs shortcut on first launch gives Push day, Pull day, Leg day.
- It moves forward only when you finish the playlist that is next. A missed day doesn't change what's next.
- It holds playlists only. A day without a workout is a rest day.
- You can reorder it, remove items, repeat a playlist, and tap any item to make it next.
- Removing the next item makes the one after it next. The last item can be removed too.
- You can always start a different playlist instead of the suggested one.
- Finishing a playlist that wasn't next, whether or not it is in the rotation, leaves what's next unchanged.
- A workout added to a past day moves it only if its playlist is next and no finished workout, of any playlist, started later.

- Deleting a playlist removes every place it holds. If it was next, the next remaining different playlist becomes next.

### Playlists and exercises

Short form; the [playlists design](../specs/2026-12-26-playlists-design.md) has the exact wording, limits and lists.

**First launch**
- With no playlists, Home and Playlists offer **Create your first playlist** and **Use Push, Pull, Legs**. Deleting the last playlist brings the offer back.
- The shortcut asks whether to fill the three playlists with exercises (3 sets of 10, weight blank). Dismissing the question creates nothing.

**Rename and delete** (the playlist's three-dot menu)
- Names are 1 to 40 characters, and no two visible playlists share one, ignoring capitals. A deleted playlist's name can be reused.
- Delete asks first. Past workouts stay in History.

**Exercise panel** (tap an exercise in a playlist)
- Sets (1 to 20), reps (1 to 100) and weight (0 to 1,000 kg, steps of 2.5, can be blank). Tap a number to type it. Every change saves at once.
- The body-weight share can be changed here. It applies in every playlist, and past workouts keep the old value.
- **Remove from playlist** asks first. Past sets stay.
- **Note:** optional text of up to 200 characters, the exercise's own, so the same in every playlist ([notes design](../specs/2026-12-28-notes-design.md)).

**Exercise picker**
- Search, filter by muscle, tick several, then add them together at the end of the playlist.
- **Filter by muscle:** the button beside the search box opens a sheet of every muscle, grouped: Arms (triceps, biceps, forearms), Chest and shoulders (chest, shoulders), Back and neck (lats, middle back, lower back, traps, neck), Core (abdominals), Legs (quadriceps, hamstrings, glutes, calves, adductors, abductors). Choose any number; the list follows each tap, so closing the sheet any way keeps the choice. The chosen muscles show as pills under the search box, and tapping one removes it. The button is lit while a filter is on. **Create an exercise** uses the same groups, for one main muscle.
- **Swapping** starts filtered on the swapped exercise's muscle. If its name has a movement (row, press, curl, raise, pulldown, fly), those come first, then the same movement from the other muscles of its group ("Other rows"), then the rest.
- Order: yours, then 40 common ones, then the rest A to Z. Exercises already in the playlist can't be ticked.
- Ticking an exercise with an unknown body-weight share asks for it. Cancelling leaves it unticked.
- **Create an exercise** asks name, main muscle and whether it uses your body weight. It is saved at once and comes back ticked.
- **Your own exercises** have a menu (⋮, **Edit** and **Delete**) in the picker, except when filling in a past workout. Built-in ones have none. **Edit** changes the name, main muscle and body weight use: the name and muscle apply to past workouts too, body weight use to new sets only, and a weight isn't carried or compared between sets that used body weight and sets that didn't. **Delete** asks first and names the playlists the exercise is taken out of. Workouts that have it keep it, and its name can be used again. Details: [own exercise edit](../specs/2026-12-28-own-exercise-edit-design.md).

### Filling in weight and reps

- **Weight:** the weight you used for your previous set of this exercise today. For the first set, the weight from set 1 last time.
- **Reps:** the reps from the same set number last time. If last time didn't reach that set, reps are blank.
- **[Proposed]** With no history, use the weight and reps planned in the playlist.
- "Previous set" and "last time" mean sets that aren't warm-ups. After a warm-up is logged, the boxes go back to what the next set starts from.
- The weight buttons step from the number shown: 2.5 kg, or in lbs to the next multiple of 5 (137.8 → 140 or 135). The rep buttons change by 1. Weight can't go below 0 and reps can't go below 1. Per side, one side steps by 1.25 kg or to the next multiple of 2.5 lb, and can't go below 0; a typed side is doubled before it is saved.
- A weight is typed in the unit shown and saved to the nearest gram. Text that reads the same as the weight it replaces changes nothing, so a saved weight changes only when you change it.
- One exception: before the first set, where last time has earned a heavier weight, typing text that reads as last time's weight gives that exact weight, even if the box held another. So does stepping onto it with the weight buttons. With a mixed weight, typed text that reads as that box's part of last time's gives the part's exact grams, whatever the other box holds; a step gives last time's exact weight only where both boxes then read the same as it.
- Each box steps and is typed on its own, and the other part stays as it was. The parts are filled in and carried together, and blanked together. An empty box counts as 0 while the other holds something. The 1,000 kg limit is for the total.
- If body weight use changes under a weight being typed, the text is dropped, and Log does nothing for a moment so that the number then shown isn't saved by the same tap.
- **Time to go heavier:** if last time did every planned set and rep at one weight (today's plan too, where it asks for more), and no session since missed the exercise, a line under the boxes offers the next weight up before the first set. For a mixed weight it steps the part in the exercise's unit, or the other if that one is 0, and shows the new total. Per side, it also gives one side ("102.5 kg, 41.25 per side"), except for a mixed weight, and it is hidden if last time's weight had to be raised to the bar. Tapping it only fills the weight box ([heavier hint design](../specs/2026-12-28-heavier-hint-design.md)).

### During a workout

- You can move between exercises in any order. Finished exercises show a check mark.
- When an exercise is complete, the main button offers the next unfinished one. When everything is logged, it becomes **Finish workout**.
- You can finish early. With planned sets left it asks first. With nothing logged it only offers to discard.
- **Undo last set** removes the most recent set and returns to that exercise.
- An exercise deleted during a workout stays in it and works as before until the workout ends; once removed or swapped out it can't be added again.
- The rest timer counts down from 90 seconds. **[Proposed]** 90 seconds is only the default and can be changed per exercise.
- The progress bar fills toward your best for this playlist. The text under it counts down to your usual, then to your best, then says you have a new best.
- **[Proposed]** Save every set as it is logged. If the app closes mid-workout, reopening it returns you there.

Short form; the [workout logging design](../specs/2026-12-26-workout-logging-design.md) has the exact wording and rules.

- **Starting** (Home, Playlists or a playlist page) copies the playlist's exercises into the workout, so later playlist edits apply from the next one. With another workout unfinished, it asks: resume that one, or finish it and start.
- **Leaving** keeps the workout open; with no sets logged it is dropped. Over 12 hours after the last set it asks before going on. A workout can be discarded, sets included.
- **Swap, add and remove** change today's list only.
- **Correct** a logged set by tapping it. **Add a set** opens an extra one after the planned sets.
- **Rest** ends with a vibration, and a notification when the app isn't in view. 0 is off.
- **Body weight** corrected during a workout also corrects that workout's sets.
- A playlist with an unfinished workout that has sets can't be deleted.
- **Warm-up:** a switch above the log button, off by default, makes the next set a warm-up and then goes off. Warm-ups are listed above set 1, numbered apart. With only warm-ups logged a workout can't be finished, only discarded ([warm-up sets design](../specs/2026-12-28-warm-up-sets-design.md)).
- **Exercise note:** shown under the exercise's name. The menu has **Add a note** or **Edit note**. Writing one keeps the numbers typed for the next set, the warm-up switch and the rest ([notes design](../specs/2026-12-28-notes-design.md)).

## Screens

### Home
Short form; the [home and heatmap design](../specs/2026-12-27-home-heatmap-design.md) has the exact wording and rules.

- Total kg lifted this month, as the largest thing on the screen. Finished workouts only.
- This month's heatmap, weeks starting on Sunday, with a color key.
- Today is selected on opening. Tapping a day shows its workouts (playlist, date, volume, and how each compared with your usual), or that it was a rest day, is today, or is still ahead. Tapping a workout's line opens it.
- A past day also offers adding a workout that wasn't logged: **Add a workout** on a day with none, else one grey **+** beside the day's first workout. Today and later days offer nothing new.
- ‹ and › on the total's caption line step through months, back to the first finished workout's. An earlier month opens on its last day with a workout, and its caption adds the year if it isn't this year. Leaving Home returns it to this month and today, except when coming back from a workout opened there. So does a new day. Adding a workout to a day keeps that day selected.
- A card for the next playlist, with **Start workout** and **Change** (opens Playlists; the rotation stays as it is), or for the unfinished workout, with **Resume**.
- With an empty rotation and no unfinished workout, the card says so, with **Edit rotation** (opens over Playlists, so Back goes there).
- With no playlists and nothing ever finished, only the offer of a first playlist.

### Workout
- Today's square, live volume and progress bar.
- Numbered buttons, one per exercise.
- Each set with last time's result beside today's.
- Weight and rep controls, rest timer, undo, and one main button.

### Finish

Short form; the [finish screen design](../specs/2026-12-27-finish-screen-design.md) has the exact wording and rules.

- Opens once a finished workout is saved, including "Finish it" on an old one. Not after "Finish it and start" or a discard. **Done** and Back go Home.
- The day, the total, and one line: new best, how far from your usual, or when your usual will show.
- The month of the workout, its day outlined and warming up to its level. It plays once, and not if the level didn't rise or animations are off.
- Since the last workout of the same playlist: the total's difference, then each exercise whose heaviest set or, at the same weight, total reps changed. Drops show too.
- What's next in the rotation.
- **Note:** a few words about the day, up to 500 characters, added or edited under the month. **Done** needs none ([notes design](../specs/2026-12-28-notes-design.md)).

### Workout detail
Short form; the [workout detail design](../specs/2026-12-27-workout-detail-design.md) has the exact wording and rules.

- A finished workout with every set, its total, and its comparison with the usual saved with it.
- Tap a set to correct its weight and reps, or to remove it. The grey **+** beside an exercise's name adds a missed set to it; with no body weight known, a body-weight exercise says so there instead, with **Open Settings**. No reopening, date change or new exercise.
- **Delete workout** asks first and is permanent. The rotation stays where it is. A finished workout always has a set that isn't a warm-up: removing the last one offers to delete the workout.
- A saved set can be switched to a warm-up or back in its panel, which numbers the sets again and works out the workout as any fix does. The **+** never adds a warm-up.
- **Note:** the workout's, under the total, added, edited or emptied. It never changes the total or the color. None while adding a past workout: save it, then add it here ([notes design](../specs/2026-12-28-notes-design.md)).

### Adding a past workout
Short form; the [past workout design](../specs/2026-12-28-past-workout-design.md) has the exact wording and rules.

- **Which playlist?** lists the playlists with exercises, each with when it was last done before the day.
- **Fill-in** starts from the playlist's last finished workout before the day: its current exercises with the working sets from then, else the planned sets with blank weights. No warm-ups.
- Each exercise is ticked once its numbers are right. Changing its numbers unticks it. **Save workout** works once everything is filled in and ticked, and its text says what is left.
- Body weight that day starts from Settings and never changes it.
- Nothing is stored before Save, except an exercise you create in the picker. After a change, Back asks before leaving.
- The workout starts at noon on that day, or just after that day's latest one.

### Playlists
- The rotation in short, with **Edit**. When it is empty the card stays, saying so.
- Every playlist with its exercise count and a start button. Once finished, also its last total and day, and up to six recent workouts as heat squares.
- A **+** button to create a playlist: it asks for a name, then opens the new playlist.

### Playlist detail
- Usual and best volume (the usual includes the latest workout), and the last five workouts with square, total and date. Nothing before the first.
- Exercises with planned sets, reps and weight. You can reorder them.
- **Add exercise** opens the exercise picker.

### Edit rotation
The [edit rotation design](../specs/2026-12-27-edit-rotation-design.md) has the exact wording and rules.

- The list: tap an item to make it next, drag its handle to move it, ✕ to remove it.
- A button for each playlist, A to Z, that adds it to the end.
- **Coming up:** the next six items, updated as you edit.
- Every change saves at once; there is no save button.

### History
Details: [history design](../specs/2026-12-27-history-design.md).

- A switch between **Workouts**, **Lifts** and **Muscles**; the tab opens on Workouts.
- **Workouts:** newest first, each with its heat square, volume and comparison. A scrolling filter row ("All", then playlists A to Z) shows once workouts come from two playlists. A deleted playlist's workouts stay under "All".
- A workout with a note has a small note icon after its date ([notes design](../specs/2026-12-28-notes-design.md)).
- **Lifts:** the heaviest set per exercise over its last five sessions, as a small line, the most recently trained first. An exercise with no weight in any of them shows the most reps in one set. After **Counts body weight** changes, only sets of the latest kind are compared, here and on the lift page.
- **Lift page:** a tap on a row in Lifts shows that exercise over time: best set, estimated one-rep max, a chart of every session, the most reps at each weight and every session, each opening its workout ([lift page design](../specs/2026-12-28-lift-page-design.md)).
- **Muscles:** sets per main muscle this week (from Sunday) and in the seven weeks before, as small grey bars on one scale, the muscle with the most first. The muscles with none are named at the end. Only finished workouts count, and there is no target ([weekly sets design](../specs/2026-12-28-weekly-sets-design.md)).

A note anywhere shows two lines; a tap on a longer one shows all of it. It is written in a dialog with **Save** and **Cancel**, and tapping outside doesn't close it.

### Settings
Short form; the [settings design](../specs/2026-12-27-settings-design.md) has the exact wording and rules.

- Opens from a gear on Home. Every change saves at once.
- **Weight unit:** kg or lbs, changing every weight in the app, except those of an exercise with its own unit.
- **Body weight:** saving it also corrects an unfinished workout's sets. Past workouts keep the old value.
- **Default rest:** for exercises without a rest of their own, in steps of 15 seconds from off to 10 minutes.

## Suggested data model [Proposed]

| Record | Fields |
| --- | --- |
| Settings | body weight, default rest in seconds, display unit (kg or lbs) |
| Exercise | id, name, body-weight share (0% when it doesn't use body weight), note (optional), own unit (optional: kg or lbs), typed per side (off by default), bar weight (optional; 0 is no bar) |
| Playlist | id, name |
| Playlist exercise | playlist id, exercise id, position, planned sets, reps and weight |
| Rotation | ordered playlist ids, id of the next item |
| Workout | id, playlist id, started at, finished at, volume, usual at the time, level, note (optional) |
| Workout exercise | workout id, exercise id, position, planned sets, reps and weight, rest |
| Logged set | workout id, exercise id, set number, order logged in the workout, weight (total, and the lb part when both boxes were used), reps, body weight and share used, logged at, warm-up or not (numbered apart) |

Every record's id is a UUID, so the cloud copy can use the same id. Weights are stored as whole grams.

## Look

- True black background, `#000000`. Raised areas `#111111`. Controls `#242424`.
- Main text white, secondary text `#A3A3A3`. Main buttons are white with black text.
- **Orange is only for volume.** Don't use it for buttons, links or decoration.
- Typeface: Archivo. Large titles and numbers use its wide, extra-bold style.
- Tap targets are at least 44 px. Icon-only buttons need a spoken label. Heatmap squares need one with the date, playlist and volume, because color alone isn't enough.

## Using the screen files

- Each `.dc.html` file is a design mockup for a 390 × 844 phone screen. Read them for layout, sizes, colors and wording.
- They won't run on their own: they need `support.js`, which belongs to the design tool and isn't included. Rebuild the screens in the app's own framework instead of copying the files.
- `screenshots/` shows how they render.
- All workouts and numbers in them are samples. Usual and best are fixed numbers there. The app must calculate them.
- The screens don't share data, so finishing a workout doesn't update Home. The app must do this.

## Examples to test against

**A full pull day.** Body weight is 70 kg, usual is 6,400 kg, previous best is 6,700 kg.

| Exercise | Sets | Volume |
| --- | --- | --- |
| Pull-up (body weight) | 8, 8, 8 | 1,680 kg |
| Barbell row, 62.5 kg | 10, 10, 8 | 1,750 kg |
| Lat pulldown, 50 kg | 12, 12, 10 | 1,700 kg |
| Face pull, 20 kg | 15, 15, 15 | 900 kg |
| Barbell curl, 25 kg | 12, 10, 10 | 800 kg |
| **Total** | | **6,830 kg, new best** |

**Color levels**

| Playlist | Volume | Usual | Previous best | Percent | Result |
| --- | --- | --- | --- | --- | --- |
| Leg day | 9,900 | 10,500 | 11,300 | −6 | Level 1 |
| Pull day | 6,120 | 6,400 | 6,700 | −4 | Level 2 |
| Push day | 5,610 | 5,600 | 6,000 | 0 | Level 3 |
| Leg day | 11,250 | 10,500 | 11,300 | 7 | Level 4 |
| Push day | 6,050 | 5,600 | 6,000 | 8 | New best |

**Rotation.** Order is Push, Pull, Legs, and Pull is next. Skip two days: Pull is still next. Finish Pull: Legs is next.

## Owner's answers (2026-12-26)

1. **Platform:** Android.
2. **Storage:** on the phone, with a cloud copy in Firebase when signed in. Sign-in is optional. Signing in after using the app signed out must never delete local data.
3. **Push-ups and similar:** a body-weight share per exercise (see Volume).
4. **First launch:** no preloaded playlists. Offer "Create your first playlist" and a Push/Pull/Legs shortcut.
5. **Exercises:** a built-in list of common ones, plus your own.
6. **Body weight:** asked the first time an exercise needs it, then changed in Settings.
