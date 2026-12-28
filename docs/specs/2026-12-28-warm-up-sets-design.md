# F15: Warm-up sets

Planned in an autopilot run, 2026-12-28. The user settled the rows marked **User**; the rest are marked auto-decided and were not approved one by one.

## Goal
Log a warm-up without it counting. Today a warm-up adds to the day's volume and color, raises your usual, and as set 1 becomes next time's starting weight. With this, a warm-up is saved and shown, but no figure includes it.

"Working set" below means a set that isn't a warm-up. Screens say only "Set 1" and "Warm-up 1".

## Decisions

**User**
- A "Warm-up" switch by the log button, off by default, for one set, then off again. Normal sets cost no extra tap.
- Warm-ups aren't planned sets, playlists can't plan them, and they are numbered apart: set 1 is the first working set.
- They count toward no volume, usual, best, pre-fill, Lifts or "since last". Past sets stay normal sets.
- A set in a finished workout can be marked in its edit panel, which rates that workout again as any fix does.
- A workout with only warm-ups can't be finished, only discarded.
- A new database version, a newer cloud document format and the `firestore.rules` change are approved. No new libraries.

**Data**
1. Auto-decided: a column `isWarmUp` on `logged_set`, off by default, and the unique index becomes workout, exercise, `isWarmUp`, set number. Rejected: a separate table, because undo, order and sync would need both; warm-ups with number 0 or below, because every reader would have to know that.
2. Auto-decided: above the database, an exercise holds `sets` (working only) and `warmUps` as two lists. Rejected: one list with a flag, because a forgotten filter would count a warm-up; now it can only leave one out.
3. Auto-decided: numbers in both groups always follow the order logged, so marking set 1 makes set 2 the new set 1, and unmarking puts it back. Rejected: giving a marked set the next free number, because marking two in the wrong order would show them reversed.
4. Auto-decided: every document is written as format 2; a missing `isWarmUp` reads as "not a warm-up", in any format. Rejected: format 1 for documents without warm-ups, because two formats to write are harder to reason about.
5. Auto-decided: nothing is uploaded again just because of the update. Documents become format 2 as they change. Rejected: uploading everything, because it changes no data.

**During a workout**
6. Auto-decided: the switch has its own line directly above the main button, and shows only when that button logs a set. The button then reads "Log warm-up 1". Rejected: next to **Undo last set**, because the rest timer already fills that line.
7. Auto-decided: turning the switch on or off changes no number in the boxes. Once a warm-up is logged, the boxes go back to the working set's pre-fill, without what was typed for the warm-up. Rejected: starting warm-up 2 from warm-up 1's weight, because it adds a second pre-fill rule. Low confidence.
8. Auto-decided: the switch also turns off when you go to another exercise, and stays on if the save failed. Rejected: remembering it per exercise, because you could come back to a switch you forgot.
9. Auto-decided: a warm-up starts the rest timer like any set. Rejected: no rest, because skipping is one tap and there is no way to start one by hand. Low confidence.
10. Auto-decided: **Undo last set** takes back a warm-up too, and tapping one corrects its numbers. In a running workout the panel has no switch. Rejected: a switch there, because undo already covers it and only finished workouts were asked for. Low confidence.
11. Auto-decided: swapping an exercise that has only warm-ups keeps it in today's list with no planned sets, and the new one gets all of them. Rejected: hiding **Swap**, because swapping after a warm-up is common (busy bench).

**Only warm-ups logged**
12. Auto-decided: "Finish" and "It has been hours" offer only **Discard** and **Keep going**. Starting another playlist offers **Resume** and "Discard it and start {playlist}". Rejected: discarding without asking, because logged sets would vanish.

**Finished workout**
13. Auto-decided: the switch is off-limits on the only working set, with a line saying why. Removing that set offers to delete the workout, as today for the only set. Rejected: offering deletion from the switch, because a switch shouldn't delete.
14. Auto-decided: **Add a set** adds working sets only; mark it afterwards if it was a warm-up. Rejected: the switch while adding, because only marking a saved set was asked for.

**Tickets**
15. P72: optional fields in the parser. P76: `firestore.rules` refuses to replace a document with one of a lower format. P77: a test fails when a database column is in neither the cloud copy nor a list of columns left out on purpose; plan fields are written once.

## Behaviour

**Workout**
- Logged warm-ups are listed above set 1 as "Warm-up 1", "Warm-up 2", with no "Last" column. While the switch is on, no set says "Now".
- They don't tick the exercise's button, change the big volume, bar or square, or count in "Finish with 2 sets left?". With only warm-ups the volume is 0 and the square empty.
- A body-weight exercise still needs the body weight first.
- An exercise with a warm-up can't be removed for today. Leaving with only warm-ups keeps the workout open. The 12-hour limit counts from the last set of either kind.
- A double tap on the log button still saves one set. The switch doesn't react during a save.
- A failed save says "Couldn't save", as today, and keeps the numbers and the switch.

**Finished workout**
- Warm-ups are listed above the sets. The panel's title is what the set is now, "Set 1" or "Warm-up 1", and **Save** saves the switch and the numbers together.
- Marking works out volume, usual and level again against earlier workouts only; later workouts keep theirs. Saving with nothing changed writes nothing.
- The delete question counts all sets. An exercise with only warm-ups doesn't say "No sets".

**Elsewhere**
- Pre-fill and "Last" use the latest finished workout with a working set of that exercise. Lifts takes the last five such workouts.
- Finish compares working sets only, on both sides.

**Copy**

| Where | Text |
|---|---|
| Switch, both places | Warm-up |
| Main button | Log warm-up 1 |
| Row, panel title | Warm-up 1 |
| Remove question | Remove warm-up 1? |
| Under the blocked switch | This is the only set that counts. |
| Remove the only working set, with warm-ups | This is the only set that counts. Delete the workout? |
| Discard, only warm-ups | Only warm-ups are logged, so there is nothing to finish. They are deleted. |
| Start another, only warm-ups | Discard it and start {playlist} |

**Sync**
- Each set in a workout document has `isWarmUp`, true or false. A value that isn't one of these makes the document unreadable, as with any field.
- An older app stops at its next merge with "Update the app to sync." If it merged before, the new rules refuse its write over a format 2 document and it says "Couldn't sync".
- The rules file is only edited here. The user pastes it into both Firebase projects. Old rules work with this app and new rules with the last one, so the order can't break anything; pasting first gives the protection sooner.

## Out of scope
Planning warm-ups, suggesting warm-up weights, a shorter rest for them, marking in a running workout, adding a missed warm-up in one step, finding past warm-ups automatically.

## Named risks

"Break" is the change made on purpose, seen to fail the test, then undone. The build records each one.

| # | Risk | Caught by | Break that proves it |
|---|---|---|---|
| R1 | The upgrade loses or changes saved sets | Migration tests from versions 1, 2 and 3: every row compared, every set a working set | Default the new column to 1; and separately add `DELETE FROM logged_set WHERE setNumber = 3` |
| R2 | An upgrade that fails halfway leaves a broken database | Test: the last statement is made to fail; the file is still version 3, every row kept, and opens once the cause is gone | Run `COMMIT` and `BEGIN` between the statements |
| R3 | A warm-up counts somewhere | One test logs a workout twice, with and without heavy warm-ups, and compares every figure (list in the plan) | Drop each filter in turn: volume, last-time (inner and outer query), Lifts, since last |
| R4 | A warm-up is lost or changed on its way to the cloud or back | Round trip through document and parser, and a merge into an empty phone | Leave `isWarmUp` out of the document; then have the parser always give false |
| R5 | Documents already in the cloud can't be read, so sync stops for good | Test: a format 1 document without the field merges, sets as working sets | Read the field as required |
| R6 | An older app overwrites newer documents and drops the mark | Rules tried on Firebase's local emulator: refused lower, allowed same and higher, create, delete, other user refused | Remove the format condition; 1 over 2 must then be allowed |
| R7 | A column added later is left out of sync | The P77 test | Add a throwaway column with a default to `LoggedSetEntity` |
| R8 | Marking half-saves: numbers moved, results old, or no upload mark | Tests failing the last number, the results update and the mark: every row as before | Take the transaction off `correctSet` |
| R9 | Marking gives two sets one number, or gaps | Tests marking and unmarking first, middle and last, in both orders | Skip the renumbering; then renumber lowest first without the first pass |
| R10 | Finishing or starting deletes a workout with only warm-ups, or finishes it at 0 kg | Repository tests for finish, finish and start, start, leave; view model tests | In `finishOpen`, treat "no working set" as "no sets" |
| R11 | Swapping leaves warm-ups under no exercise, invisible | Repository test: after a swap every set's exercise is in the list | Let the swap count working sets only when deciding to delete the old one |
| R12 | A normal set is saved as a warm-up, or the reverse | View model tests: switch off after one, double tap, failed save, other exercise, undo | Don't turn it off after a save |
| R13 | A finished workout ends up with no working set | Repository refuses marking and removing the last one | Count all sets in both checks |
| R14 | The write is never uploaded | The existing test of every write method, with the new cases | Skip `rate` when only the mark changed |

## Actions that can't be undone
- **Installing over the last version** moves the database to version 4. An older build then can't open it; the data stays, and the way back is forward. Never uninstall.
- **Uploading a format 2 document**: older apps stop syncing with that account until updated.
- **Discard**, **Discard it and start**, and deleting a workout delete its sets, as today.
- Undoable: marking a set (unmark it; the level is worked out again and may differ if earlier workouts were fixed since), and pasting the rules (paste the old ones).

## Trial checklist
Debug build, made-up data.
1. Install over the last version with workouts in it: History, colors, Lifts and the playlist page are as before.
2. Start a workout, turn on **Warm-up**, type 20 × 10 and log. It shows as "Warm-up 1", the volume stays 0, the switch is off, and the boxes show last time's set 1.
3. Log the sets without touching the switch: no extra tap, numbered from 1, and Finish asks about planned sets only.
4. Finish. The total and "since last" leave the warm-up out. Start the same playlist again: set 1 starts at the working weight.
5. In History, open a workout, tap set 1, turn on **Warm-up** and save: the total drops, the color may change, set 2 becomes set 1. Turn it back.
6. Log only a warm-up and tap Finish: only discard is offered. Go to Home and start another playlist: resume, or discard and start.
7. Warm up on an exercise and swap it: the warm-up stays with the old one.
8. After pasting the rules: signed in, everything ends at "Everything is uploaded"; clear the app's data, sign in, and the warm-ups are back as warm-ups.

**Failure cases** (the agent runs these on `Workout_Test`)

| Case | How to cause it | Must be true after |
|---|---|---|
| Offline | Airplane mode on; log and finish with a warm-up, mark a set in an old workout; mode off | No waiting; Settings counts the changes, then "Everything is uploaded" |
| Killed after logging | Force-stop right after **Log warm-up 1**, reopen from the icon | One warm-up, still a warm-up; the switch is off |
| Killed while marking | Tap **Save** and force-stop at once, a few times | Either fully marked or not at all: the total always matches the sets shown |
| Killed during the upgrade | Force-stop within a second of the first launch after installing, reopen | It opens with every workout there |
| A failed save | App stopped, add a trigger to its database that refuses inserts and updates on `logged_set`; reopen, log a warm-up, mark a set | "Couldn't save" both times, numbers and switch kept, nothing changed; with the trigger gone both work |
| A failed load | App stopped, rename `logged_set`; open a workout from History; rename it back | It says it couldn't load and offers to try again; afterwards all is there |
| Merge stops halfway | Clear the app's data, sign in, airplane mode during "Getting your data…" | No half-filled history; it completes once online |
