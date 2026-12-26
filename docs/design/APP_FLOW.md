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
- Optional Google sign-in, to keep a cloud copy of your data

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
| Home | `Main.dc.html` | App launch, tab bar | Workout, Playlists |
| Workout | `Workout.dc.html` | Home, Playlists, Playlist detail | Finish, Home |
| Finish | `Finish.dc.html` | Workout | Home |
| Playlists | `Playlists.dc.html` | Tab bar, "Change" on Home | Playlist detail, Edit rotation, Workout |
| Playlist detail | `PullDay.dc.html` | Playlists | Workout, Playlists |
| Edit rotation | `Rotation.dc.html` | "Edit" on Playlists | Playlists |
| History | `History.dc.html` | Tab bar | none yet |

The tab bar has three tabs: Home, Playlists and History. It is hidden on Workout, Finish, Playlist detail and Edit rotation.

## Rules

### Volume

- Set volume = weight in kg × reps.
- Body-weight exercises: set volume = (body weight × the exercise's body-weight share + added weight) × reps. The share is 100% for pull-ups and dips and 65% for push-ups, and can be edited per exercise.
- Workout volume = the sum of all logged sets.
- **[Proposed]** Save the body weight and share used with each set, so changing them later doesn't alter past workouts.
- Weights show in kg or lbs, set by the user. Switching units changes only what is shown and typed, never saved history.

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

Days without a workout:

| Day | Square |
| --- | --- |
| Past day, no workout | Empty, solid grey outline |
| Today | White outline, filled once a workout is finished |
| Future day | Empty, dashed grey outline |

### Rotation

- An ordered list of playlists. It starts empty, and each new playlist joins the end. Choosing the Push/Pull/Legs shortcut on first launch gives Push day, Pull day, Leg day.
- It moves forward only when you finish a workout. A missed day doesn't change what's next.
- You can reorder it, remove items, repeat a playlist, add rest days, and tap any item to make it next.
- You can always start a different playlist instead of the suggested one.
- **[Proposed]** Finishing a playlist that is in the rotation, but wasn't next, continues from the item after it.
- **[Proposed]** Finishing a playlist outside the rotation leaves what's next unchanged.
- **[Proposed]** A rest day passes by itself at the end of the day. Starting a workout on a rest day skips the rest.

### Filling in weight and reps

- **Weight:** the weight you used for your previous set of this exercise today. For the first set, the weight from set 1 last time.
- **Reps:** the reps from the same set number last time.
- **[Proposed]** With no history, use the weight and reps planned in the playlist.
- The weight buttons change by 2.5 kg (or 5 lb) and the rep buttons by 1. Weight can't go below 0 and reps can't go below 1.

### During a workout

- You can move between exercises in any order. Finished exercises show a check mark.
- When an exercise is complete, the main button offers the next unfinished one. When everything is logged, it becomes **Finish workout**.
- You can finish early. **[Proposed]** Finishing with no sets logged discards the workout.
- **Undo last set** removes the most recent set and returns to that exercise.
- The rest timer counts down from 90 seconds. **[Proposed]** 90 seconds is only the default and can be changed per exercise.
- The progress bar fills toward your best for this playlist. The text under it counts down to your usual, then to your best, then says you have a new best.
- **[Proposed]** Save every set as it is logged. If the app closes mid-workout, reopening it returns you there.

## Screens

### Home
- Total kg lifted this month, as the largest thing on the screen.
- This month's heatmap, weeks starting on Sunday, with a color key.
- Tapping a day shows the playlist, date, volume and how it compared with your usual.
- A card for the next playlist, with **Start workout** and **Change**.

### Workout
- Today's square, live volume and progress bar.
- Numbered buttons, one per exercise.
- Each set with last time's result beside today's.
- Weight and rep controls, rest timer, undo, and one main button.

### Finish
- Total volume, and a message when it's a new best.
- The heatmap with today's square filling in. No animation if the device is set to reduce motion.
- What changed since the last time you did this playlist.
- What's next in the rotation.

### Playlists
- The rotation in short, with **Edit**.
- Every playlist with its exercise count, last volume, recent sessions as heat squares, and a start button.
- A **+** button to create a playlist. That screen isn't designed yet.

### Playlist detail
- Usual and best volume, and the last five sessions.
- Exercises with planned sets, reps and weight. You can reorder them.
- **Add exercise.** The exercise picker isn't designed yet.

### Edit rotation
- The list, with controls to move, remove and make next.
- Buttons to add a playlist or a rest day.
- **Coming up:** the next six items, updated as you edit.

### History
- **Workouts:** newest first, filtered by playlist, each with its heat square, volume and comparison.
- **Lifts:** the heaviest set per exercise over the last five sessions, as a small line.

## Suggested data model [Proposed]

| Record | Fields |
| --- | --- |
| Settings | body weight, default rest in seconds, display unit (kg or lbs) |
| Exercise | id, name, body-weight share (0% when it doesn't use body weight) |
| Playlist | id, name |
| Playlist exercise | playlist id, exercise id, position, planned sets, reps and weight |
| Rotation | ordered items (a playlist id or a rest day), position of the next item |
| Workout | id, playlist id, started at, finished at, volume, usual at the time, level |
| Logged set | workout id, exercise id, set number, weight, reps, body weight and share used, logged at |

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

**Still to design, in the feature that needs it**
- F03: create playlist, exercise picker, first launch, editing planned sets, removing an exercise, renaming or deleting a playlist
- F09: settings
- F11: workout detail, editing or deleting a finished workout, earlier months
