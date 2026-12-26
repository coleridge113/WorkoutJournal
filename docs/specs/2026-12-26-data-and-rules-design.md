# Data and rules: design

Feature F02. Behaviour rules and examples: `docs/design/APP_FLOW.md`. Where it and this spec differ, this spec wins, and this feature updates `APP_FLOW.md` to match.

## Goal
Give the app its memory and its arithmetic: workouts are saved on the phone, and volume, heat level, what's next, and pre-filled sets are worked out from them. Nothing changes on screen; F03 to F09 build on this.

## Decisions

| Decision | Rejected | Why |
|---|---|---|
| The rotation holds playlists only. Any day without a workout is a rest day. | Rest days as rotation items | Workouts are logged by hand, so a missing day already says "rest". Removes "Add a rest day" from Edit rotation. |
| Finishing a playlist that wasn't next leaves what's next unchanged | Continue after its next occurrence, as `APP_FLOW.md` said | User's choice: no workout gets skipped |
| An exercise never logged before uses the playlist's planned reps and weight, or blank if none | Always blank | Most sets should take one tap |
| Built-in exercises come from free-exercise-db (public domain), stored inside the app: its 657 lifting entries | A live API; writing our own list | Works offline, and no service can shut down |
| A set number that last time didn't reach has blank reps | Repeat last time's final set | User's choice |
| "Last time" is the last finished workout with that exercise, in any playlist | Same playlist only | A bench press is a bench press |
| A workout belongs to the day it started; that date is saved | Work it out from the time when shown | Travel would move squares |
| Weight counts as typed; dumbbells are not doubled | A per-exercise setting | Comparisons are against yourself, so they stay fair |
| An exercise appears once per playlist | Allow repeats | Set numbers and "last time" stay unambiguous |
| Deleting a playlist or exercise hides it | Real deletion | History needs the name |
| Leave Android's backup on, database included | Turn it off | The only safety net before F10 |
| No sync columns yet | Add "last changed" now | F10 can add and fill them in a migration |

## Behaviour

**Volume.** Set volume = (body weight × share + weight) × reps, in whole grams. Each set stores the body weight and share it used.

**Heat level**, worked out once at finish and saved with the usual:
- Usual = average volume of up to 8 most recent finished workouts of that playlist, before this one. Best = the highest of all of them.
- Fewer than 3 earlier workouts: level 3, no usual, never "new best".
- Otherwise compare **rounded** percent with the cut-offs, top to bottom. Equalling the best is not a new best. Halves round up: 4.5 becomes 5, −4.5 becomes −4.
- If the usual is 0: new best when the volume is above the best, else level 3.

**Rotation.** Playlists in order, plus a marker for the next one. The same playlist may repeat.
- Moves only when you finish the playlist that is next. Finishing any other playlist leaves it unchanged. After the last item it wraps to the first.
- The marker follows its item when the list is reordered. Removing the next item makes the one after it next. Hiding a playlist removes it from the rotation.
- Empty rotation: nothing is next. The first item added becomes next.

**Pre-fill**

| | Weight | Reps |
|---|---|---|
| Set 1 | Set 1 last time | Set 1 last time |
| Later sets | The previous set today | Same set number last time, else blank |
| Never logged | Planned, else blank (later sets: previous set today) | Planned, else blank |

**Workout**
- Each set is saved as it is logged. Undo removes the most recent one.
- Only one workout can be unfinished. Starting while one is open returns the open one; F04 decides what the user sees.
- Finishing saves the volume, usual and level and moves the rotation in one step: all of it is saved, or none. Finishing twice changes nothing the second time.
- Finishing with no sets deletes the workout and doesn't move the rotation.

**Exercises**
- Fields: name, muscle, equipment, body-weight share, built-in or own, hidden.
- Share is 0% for loaded lifts. It is set for common body-weight lifts: 100% pull-ups, chin-ups, dips and muscle-ups; 65% push-ups. For any other body-weight exercise it is unknown, and F03 asks when it is first added. An unknown share never silently counts as 0: such a set can't be logged.
- A few names are tidied, such as "Pullups" to "Pull-up".
- App updates may add exercises but never overwrite your changes or bring back hidden ones.

**Settings.** Body weight (empty until asked), default rest 90 s, kg or lbs.

**Failure handling.** If a save fails, the error reaches the caller and nothing is half-written. The database is never wiped to recover from an error or a missing migration.

## Out of scope
- Any screen. Queries only one screen needs (month totals, recent sessions, lift history) come with that screen.
- Recalculating saved levels after an edit (F11). Sync (F10). Exercise photos and instructions.
- Timed holds such as planks: only weight and reps are logged.

## Named risks

| Risk | Caught by |
|---|---|
| Wrong volume, level or pre-fill | Tests written first from every example in `APP_FLOW.md`, plus cut-off edges (−5, −4, −1, 0, 4, 5), ties and 2 versus 3 earlier workouts |
| Half-saved finish | Database test that fails partway and checks nothing changed; separate review |
| Data lost on an app update | Schema exported from version 1; no destructive fallback; reviewer checks |
| Exercise list overwrites your changes | Test: edit, hide, seed again, compare |
| Database tests can't run without an emulator | Tried first in the build. If they can't, they run on `Workout_Test` and `CLAUDE.md` Checks says so |
| Koin fails when the app opens | Graph test, and trial step 1 |
| First open slows down while the list loads | Loads off the main thread; cold start compared on the emulator |

## Trial checklist
1. Install over the current app and open it. The splash plays and Home appears as before.
2. Tap through all three tabs. Nothing has changed.
3. Swipe the app away and reopen it. It still opens normally.
