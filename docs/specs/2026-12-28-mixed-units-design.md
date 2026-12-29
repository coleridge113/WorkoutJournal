# F20: Mixed kg and lb weights

Planned in an autopilot run, 2026-12-28. The rows marked **User** are the user's; the rest are auto-decided and were not approved one by one. Builds on [F14](2026-12-28-own-exercise-edit-design.md) (branch `feat/own-exercise-edit`).

## Goal
A set lifted with kg and lb plates together is entered as it was loaded, 20 kg and 45 lb, and comes back that way for the next set and workout. An exercise whose machine is marked only in lb (or kg) shows and steps in that unit, whatever the app's setting.

**Words used here.** The *shown unit* is the exercise's own unit, or else the app's. The *main box* is in the shown unit and the *other box* in the other one. A weight is *mixed* when its part in the other unit is above 0.

## Decisions

**User**
- Both: a set can mix units, and an exercise can have its own unit.
- You type the total of each unit, both sides added up. No plate calculator, no bar weight. Each box steps on its own: 2.5 kg, 5 lb.
- A mixed weight shows as one total, in the shown unit, with a small mark. Tapping the set shows the parts.
- Both parts are saved as numbers, the total stays in grams, and both are filled in next time.
- Any exercise can have its own unit, built-in too; the same in every playlist; copied to the cloud. Its weights show in it everywhere. Volume totals stay in the app's unit.
- A mixed weight can be typed wherever a set is entered. Playlist plans keep one unit.
- Database version 6 with a tested migration, cloud format 4, no new library.

**Saved data**
1. Auto-decided: one new column per table, both empty for what is there: `logged_set.lbPartGrams`, the grams of the lb part, and `exercise.weightUnit`. The kg part is the total minus the lb part, so the parts can't disagree with the total. Rejected: a column for each part, because three numbers can.
2. Auto-decided: `lbPartGrams` is empty for a weight typed in the main box alone, else 0 up to the total: 0 is "all kg" on an lb exercise, the total is "all lb" on a kg one. Rejected: only when both parts are above 0, because 45 lb alone would come back as 20.41 kg.
3. Auto-decided: in the code a set's weight becomes one value, `Weight` (total and lb part), in place of a number. Every path then carries, blanks or replaces both parts together, and one that forgets doesn't compile. Rejected: a second number beside the first, because F14 took three rounds to find each path.
4. Auto-decided: an lb part from the cloud below 0 or above its total is dropped and the total kept. Rejected: failing the merge, because one odd number would stop all syncing.

**Typing**
5. Auto-decided: the other box is hidden behind **Add lb** (or **Add kg**), and is there by itself when the weight is mixed. Rejected: always two boxes, because most sets need one.
6. Auto-decided: with two boxes, each shows its own part, with "Total: 40.41 kg" under them. Rejected: the total in the main box, because stepping it would be ambiguous.
7. Auto-decided: an empty other box is 0. An empty main box is 0 while the other holds something, else blank as today. Rejected: refusing to save, because 45 lb alone is a real weight.
8. Auto-decided: the 1,000 kg limit is for the total; the part being changed gives way. Rejected: a limit for each part, because the total could pass it.

**Showing**
9. Auto-decided: the mark is `*` after the number, "40.41* × 8", read aloud as "mixed weight". Rejected: an icon, because these are lines of text. Low confidence.
10. Auto-decided: it is only where one set's weight is written: sets, "Last", tiles, the lift page's best set, tapped point and sessions, and the heavier hint. Rejected: also Lifts rows, best reps at each weight, changes and estimates, because those stand for several sets or are worked out. Changed by P159 (2026-12-29): best reps at each weight also shows the parts, without the mark.
11. Auto-decided: where a set is written without its unit ("135 × 8"), the unit is added if the exercise's own differs from the app's ("135 lb × 8"). Rejected: leaving it out, because two units on one page would look alike.
12. Auto-decided: body weight stays in the app's unit on such an exercise. Rejected: its own, because it is yours, not the machine's.

**The exercise's unit**
13. Auto-decided: set in the playlist's exercise panel, beside the note and body weight use: **Same as app**, **kg**, **lbs**. Rejected: also in the workout's menu, because sets can be typed in lb there already. Low confidence; noted in Ideas.
14. Auto-decided: changing it changes what is shown and typed, never a saved set or plan. Rejected: converting, because nothing needs it.
15. Auto-decided: a past-workout draft keeps the unit from when it was filled in, as it does name and body weight use. The unit is display only, so the save is right. Rejected: reading it live.

**Carrying**
16. Auto-decided: the heavier hint compares totals and steps the main part, or the other if the main one is 0. It shows the new total. Rejected: no hint for mixed weights, because the box would still start from last time's.
17. Auto-decided: P145 is fixed here (Log saved 0 when a merge changed body weight use under a box being typed), because these are the lines F20 rewrites. P146 to P149 stay open: their rules aren't touched.

## Behaviour

### The two parts
- Total = kg part + lb part, always. Changing one box works out the total again and leaves the other part exactly as it was.
- A part is rounded to the nearest gram when typed or stepped, by today's rules. 20 kg + 45 lb = 20,000 + 20,412 = 40,412 g, shown as 40.41 kg or 89.1 lb.
- Text that reads the same as the part it replaces changes nothing, so opening and saving a set never drifts.
- A weight without parts belongs to the main box whole. Adding lb to 20 kg keeps the 20,000 g; adding kg to 45 lb on an lb exercise keeps the 20,412 g.
- After a change of shown unit the parts stay; only which box is the main one changes, and so whether it counts as mixed.
- Text being typed is read in the unit of its box and the shown unit it was started in, even if a merge or setting changes the unit before it is committed.
- Volume, color, estimates, best and usual use the total only, as before.

### Every path that carries a weight
"Whole" is total and lb part together. F14's rule holds everywhere: between sets that differ on body weight share above 0, the whole weight is left out, never one part.

| Path | What it does with the parts |
|---|---|
| Set 1 from last time's set 1; set 2 on from today's previous set | Whole, or blank if the share kind differs |
| Boxes after a warm-up is logged | Back to the working set's, whole |
| Plan, for an exercise never logged | One unit, no parts |
| "Last" column | Total with mark, by that set's own share |
| Heavier hint and its tap | Decision 16. Shows only while the boxes hold last time's weight, both parts |
| A step or typed text that reads as last time's earned weight | Typed text that reads as that box's part of it gives the part's exact grams, whatever the other box holds. A step gives the exact weight only if both boxes then read the same as it |
| A weight changed for the next set, not logged yet | Whole; dropped whole if body weight use changes |
| A box being typed: another exercise tapped, Log, a step, leaving | Committed to its own part first. If body weight use changed since, the text is dropped and that tap on Log saves nothing |
| Log, warm-up or not | What the boxes show, whole |
| Correcting a set in a workout or a past one; its warm-up switch | Starts whole, saves whole. A change of parts alone is a change |
| A missed set added to a past workout | Whole from the previous set by the share rule, else the plan's |
| A past workout filled in from the playlist's last time, or from the picker | Whole by the share rule; whole beside its `loggedShare` while the share is unknown |
| Draft: a set changed, blanks after it filled, a set added from the last one, share answered | Whole each time; a blank has no parts |
| Draft kept when Android closes the app | Both parts. A draft kept by the older app still reads, without parts |
| Swap, add or start | No set weight is carried; plans only |
| Finish changes, Lifts rows, lift page | Totals, in the exercise's unit |

### Every place it is saved or copied

| Place | Parts | Exercise's unit |
|---|---|---|
| Migration 5 to 6 | Empty | Empty: same as app |
| `logSet`, `addSet`, adding a past workout | Written with the total | – |
| `correctOpenSet`, `correctFinishedSet` | Both columns in one statement, so an old part never stays beside a new total | – |
| Exercise list seeder | – | New entries empty. A new list version and its share corrections leave it |
| Editing, renaming, deleting an exercise; its note or share | – | Unchanged |
| Setting the unit | – | Saved and marked in one transaction; nothing when unchanged |
| Reading for upload | In each set | Own exercises always. Built-in: a document exists once there is a note, a unit, a changed share or a mark |
| Parsing | Absent or null is none; not a number fails, as other fields do | Absent or null is none; an unknown unit fails |
| Merge | A workout is taken whole | Own and built-in: whole with the item. "(2)" renames keep it |

**Older documents** (format 1 to 3) read as no parts and no own unit. They go up again only when they next change. Where the cloud's copy of an exercise is newer it wins whole, so an own unit set earlier here goes, as for notes.
**Older apps** say "Update the app to sync" once a format 4 document exists, and the cloud refuses their older format. `firestore.rules` needs no change: an update must have the same or a higher `format`, and 4 over 3 passes.

### Screens
- **Workout.** Under the two boxes: **Add lb**. It opens a third box across the width, with the total under it. It closes by itself after a log if that part is 0. An **×** on it removes that part and closes it, there and in the set panel; with nothing in the main box the weight goes blank (added 2026-12-29). The hint, when there, comes after it.
- **Set panel** (correcting, past workout, missed set): the other box is a row under the weight, or **Add lb** in its place.
- With body weight use the labels are "Added kg" and "Added lb", and a mixed one reads "Body + 40.41* × 8".
- **Exercise panel**: "Unit for this exercise", three choices, and "Its weights show in this unit everywhere. Volume totals stay in the app's." If it fails: "Couldn't save. Try again." A weight being typed is saved first.

## Out of scope
Plates, bar weight, per-side entry; mixed plans; a third unit; body weight in two units; choosing the unit when creating or editing an exercise, or during a workout; converting old sets.

## Named risks

"Break" is made on purpose, seen to fail the test, then undone. The build records each one.

| # | Risk | Caught by | Break that proves it |
|---|---|---|---|
| R1 | The migration loses or changes data | Migration tests from versions 1 to 5: every old column of every row, both new ones empty | Delete unfinished workouts in it; then fill the lb part with 0 |
| R2 | The migration stops halfway | Test: `exercise.weightUnit` is there already, so the second statement fails. Still version 5, every row as before, no `lbPartGrams`; then it upgrades | Catch the second statement's error |
| R3 | A correction leaves an old lb part beside a new total | Repository tests: mixed to plain, plain to mixed, mixed to mixed, in an open and a finished workout | Leave the column out of `correctOpenSet`; then of `correctFinishedSet` |
| R4 | A change of parts alone is taken for no change | Tests: same total, other parts: saved and marked; the same weight again: nothing written, the level kept | Compare totals only |
| R5 | A path drops the parts | One test for each row of the first table, with 20 kg + 45 lb | Pass only the total on, in each |
| R6 | A weight crosses kinds of body weight use, whole or in part | F14's R11 tests again with mixed weights, both ways; two shares above 0 still carry | Drop each check |
| R7 | Total and parts drift apart, or the untouched part moves | Tests over many weights, steps and typed texts in both shown units: total = kg + lb; the other part the same gram; typing back what is shown changes nothing; the limit holds | Take the other part from its shown text; then drop the exact weight in reading |
| R8 | Text is read in the wrong unit after the shown unit changes | View model tests: the unit changes while each box is being typed | Read it by the unit shown at commit |
| R9 | Parts or unit are lost on the way to the cloud and back | `SyncCoverageTest` (every column), parser, reader and merger tests, into an empty phone too | Leave each field out of writing, reading and the built-in's merge |
| R10 | Older documents stop the merge, or an older app overwrites | Parser tests for formats 1 to 3; every document goes up as format 4; the rule tried on Firebase's emulator, 4 over 3 and 3 over 4 | Read either field as required; send format 3 |
| R11 | A unit set, or set back to the app's, never goes up | `SyncMarksTest`; reader tests for a built-in with only a unit, and for one set back | Drop the mark; drop the unit from the reader's condition |
| R12 | The seeder, an edit, a note or a rename wipes the unit | Tests: each leaves it, own and built-in | Save the whole entry from the list in a share correction; add the unit to `edit` as null |
| R13 | A weight is shown in the wrong unit, or without saying which | Text tests for each place; trial steps 5 and 6 | Use the app's unit in each; drop decision 11 |
| R14 | A failed log or correction saves half | Tests with a trigger refusing `lbPartGrams`: the row as before | Write the part in a second statement, outside the transaction |
| R15 | Log saves 0 after typed text was dropped (P145) | Test through `log()` | Drop the check |
| R16 | A draft from the older app can't be read, so it is lost | Test with that app's text as it was saved | Make the new field required |

## Actions that can't be undone
- **Opening the app once** moves the phone's database to version 6. Builds from before F20, `main` and F14's branch included, can't open it any more; uninstalling to go back would erase the phone's data.
- **The first upload** puts format 4 in the cloud. Every older app on that account then stops syncing until updated.
- **A merge in which the newer copy wins** replaces a set's parts or an exercise's unit with that copy's.
- **Saving a correction** replaces the parts; the old ones are gone unless typed again.
- Can be undone: an exercise's unit, by choosing again.

## Trial checklist
Debug build on the emulator, or your phone once you accept the first line above.
1. Start a workout with the app in kg. Tap **Add lb**, enter 20 and 45: "Total: 40.41 kg". Log: the row reads "40.41* × …" and both boxes are filled for set 2.
2. Step each box: kg by 2.5, lb by 5, the other stays. Tap set 1: both parts are there; change the lb one and save.
3. Finish, start again: both parts are filled in, and "Last" has the mark.
4. History → that workout: correct a mixed set and add one. Add a past workout: its tiles have the mark, a tile opens both parts.
5. Playlist → a machine exercise → **lbs**. Its plan, workout, past sets and lift page are in lb and say so; the workout's volume is in kg.
6. Change the app to lbs in Settings: the same mixed set shows 89.1*, the parts are the same. Change it back.
7. Give a body-weight exercise a mixed added weight: "Body + 40.41* × …".
8. Signed in: Settings ends at "Everything is uploaded".

**Failure cases** (the agent runs these on `Workout_Test`. First, app stopped, save a copy of the version 5 database. Never clear the app's data or sign out)

| Case | How to cause it | Must be true after |
|---|---|---|
| The migration fails partway | App stopped, still version 5: add a `weightUnit` column to `exercise`, install, open. Then stop, drop the column, open | First: still version 5, no `lbPartGrams`, every row as in the copy. Then: version 6, every old column the same, both new ones empty |
| Closed during the migration | Put the saved copy back, open and force-stop at once, a few times | Whole version 5 or whole version 6; the next opening ends at 6 with every row |
| Offline | Airplane mode on; log a mixed set, finish, set an exercise's unit; mode off | Saved without waiting; Settings counts what waits, then "Everything is uploaded" |
| A failed save | App stopped, triggers that refuse inserts and updates of `lbPartGrams` on `logged_set` and updates of `weightUnit` on `exercise`; reopen; log, correct, set a unit | "Couldn't save. Try again."; the typed parts still there; the old set and unit unchanged. Triggers dropped, reopened: all three save |
| A failed load | App stopped, rename `logged_set`; open a workout from History; rename it back | It says it couldn't load and offers nothing to change; afterwards the parts are there |
| Closed right after Log or Save | Tap and force-stop at once, a few times | The whole set or none; never a new total with old parts |
| Closed while filling in a past workout | Enter a mixed set, go to the launcher, `am kill`, reopen from the icon | The draft with both parts |

**Stays untested on a device:** merges into an empty or second phone, and an older app being refused (unit tests, and the rule on Firebase's emulator).
