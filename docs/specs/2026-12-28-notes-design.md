# F13: Notes on exercises and workouts

Planned in an autopilot run, 2026-12-28. The user settled the rows marked **User**; the rest are auto-decided and were not approved one by one.

## Goal
Two places for a few words. An **exercise note** is a reminder that stays until you change it ("seat at 4"): you see it at the machine, whichever playlist you are in. A **workout note** is about one day ("slept badly"): you write it when you finish, and find it again in History.

## Decisions

**User**
- Both kinds. Optional plain text, 200 characters for an exercise, 500 for a workout.
- An exercise note belongs to the exercise, so it is the same in every playlist. It shows during a workout and in the playlist's exercise panel.
- A workout note is written on Finish, and shown and edited on Workout detail.
- Long notes show two lines until tapped. History marks workouts with a note. No mockup, built from existing parts.
- For a built-in exercise, the newer copy wins the note and the body-weight share together.
- A new database version with a tested migration, a newer cloud format and a `firestore.rules` change are approved. No new libraries.

**Saved data and sync**
1. Auto-decided: a `note` text column that can be null on `exercise` and on `workout`, database version 5. Rejected: a table of notes, because each note has exactly one owner and would need its own sync kind.
2. Auto-decided: a note is trimmed at both ends, keeps its line breaks, and a blank one is saved as none. Rejected: saving empty text, because "has a note" would then need two checks everywhere.
3. Auto-decided: documents are written as format 3. A missing `note` reads as none, in any format. Rejected: staying on format 2, because an older app would then replace the document and drop the note.
4. Auto-decided: `firestore.rules` does not change. Its rule compares format numbers, so the pasted version already accepts 3 over 2 and refuses 2 over 3. Rejected: a rule on the note's length, because it needs another paste and the app is the only writer.
5. Auto-decided: nothing is uploaded again just because of the update, as in F15. Rejected: uploading everything, because it changes no data.
6. Auto-decided: saving a workout's note does not work out its volume, usual and level again. Rejected: going through the same step as a corrected set, because the color could change for a few words.

**Writing a note**
7. Auto-decided: one dialog for all four places, with **Save** and **Cancel**. Rejected: typing in place and saving on leaving, because a half-typed or emptied note would be saved without asking.
8. Auto-decided: you can type past the limit; the counter turns red and **Save** is off. Rejected: stopping at the limit, because a paste that is too long would vanish.
9. Auto-decided: tapping outside the dialog does nothing; Back and **Cancel** close it without saving. Rejected: closing on any tap outside, as short dialogs do, because it would lose up to 500 characters.
10. Auto-decided: text not saved yet is lost if Android closes the app. Rejected: keeping it as the fill-in page does, because these are a few words and none of the four pages keeps anything that way yet. Low confidence.
11. Auto-decided: an exercise note can also be written during a workout, from the ⋮ menu. Rejected: only in the playlist's panel, because you find out the seat position at the machine, and a swapped-in exercise may be in no playlist. Low confidence.
12. Auto-decided: emptying the text and saving removes the note, without a question. Rejected: a separate delete button.

**Where notes don't go**
13. Auto-decided: no workout note while adding a past workout. Save it, then tap it on Home and add the note on its page. Rejected: a field on the fill-in page, because F19 left it out and its saved draft and save would both have to change.
14. Auto-decided: the fill-in page, the exercise picker, Finish and Workout detail don't show exercise notes. Rejected: showing them there, because the note is for the next set, not for a past one.
15. Auto-decided: an unfinished workout has no note. Rejected: writing one while it runs, because only Finish and Workout detail were asked for.

No ticket in `Polish.md` has to be done first. P88 and P93 are in files this touches and stay open.

## Behaviour

**The note itself**, wherever it shows: two lines, cut with "…". If it is longer, a tap shows all of it and another tap cuts it again. Going to another exercise cuts it again. A screen reader always reads all of it.

| Place | Without a note | With one |
|---|---|---|
| Workout, under the exercise's name | Nothing. ⋮ menu: **Add a note** | The note. ⋮ menu: **Edit note** |
| Playlist's exercise panel, between rest and body weight | "Note", **Add** | "Note", **Edit**, the note |
| Finish, under the heatmap | "Note", **Add** | The same |
| Workout detail, under the total | "Note", **Add** | The same |
| History, workout row | As today | A small grey note icon after the date; spoken ", has a note" |

- In the panel the caption under it is "Shown during a workout, in every playlist."
- Opening the menu or the dialog in a workout keeps the numbers typed for the next set, the shown exercise, the warm-up switch and the rest.
- On Finish and Workout detail the note changes nothing else on the page, and **Done** needs no note.
- If Finish couldn't read the workout, it offers no note.

**The dialog.** Title: "Note on Bench Press" for an exercise, "Note on this workout" for a workout. One field of several lines with the saved note in it, a counter "34/200", **Save**, **Cancel**.
- The counter counts what would be saved, so without spaces at the ends.
- While saving, both buttons are off and the dialog stays. A double tap saves once.
- If it fails: "Couldn't save. Try again." in the dialog, with the text kept.
- Saving the same text closes the dialog and writes nothing.
- A question that has to be answered first (a workout left for hours) goes on top; the text is still there after it.

**Sync**
- A note goes up with its owner: an exercise's or a finished workout's whole document. A built-in exercise with only a note gets a document too.
- The newer copy wins whole, as today. So a share changed later on another phone replaces a note written earlier on this one.
- An older app stops at its next merge with "Update the app to sync.", as in F15.

## Out of scope
Notes on sets, playlists or a past workout being added; searching notes; links, photos or formatting; showing old versions of an exercise note.

## Named risks

"Break" is made on purpose, seen to fail the test, then undone. The build records each one.

| # | Risk | Caught by | Break that proves it |
|---|---|---|---|
| R1 | The upgrade loses or changes saved data | Migration tests from versions 1 to 4: every row of every table compared, every note empty | Add `DELETE FROM workout WHERE finishedAt IS NULL` to the migration; then a default text on the new column |
| R2 | An upgrade that fails halfway leaves a broken database | Test: the second column can't be added; the file is still version 4, `exercise` has no `note`, every row kept, and it opens once the cause is gone | Run `COMMIT` and `BEGIN` between the statements |
| R3 | A note never reaches the cloud | `SyncMarksTest`, which lists every write method, with both new writes; a built-in exercise with only a note becomes a document | Drop the mark in each write; then leave `note` out of the built-in document |
| R4 | A note is lost on its way back, or on the phone in a merge | `SyncCoverageTest` round trips; a merge into an empty phone, for a built-in exercise, an own one and a workout | Have the parser always give none; then leave the note out of the merge's built-in write |
| R5 | Documents already in the cloud can't be read, so sync stops for good | Test: format 1 and 2 documents without `note` parse and merge, and an identical phone item isn't marked | Read `note` as required |
| R6 | An older app drops a note | Test: format 4 is `Newer` and every document says 3. The rule itself was tried in F15 on Firebase's local emulator | Write format 2 |
| R7 | Another write wipes a note: a corrected set, a share, a new exercise list, a rename in a merge | Repository tests: each write on a workout or exercise with a note, the note as before | In `updateResults`, set `note` to null; the same in `setShare` |
| R8 | Saving a note changes something else: volume, level, another row, the playlist's mark | Every other row and mark compared before and after, for a workout whose level would come out differently today | Call `rate` from the note's save |
| R9 | A half save: note without mark | Tests failing the mark, then the note's own update: every row as before | Take the transaction off each write |
| R10 | The note lands on the wrong exercise or workout, or is saved twice | Tests: open, then the shown exercise changes, then save; a double tap | Save to the shown exercise; then drop the saving check |
| R11 | Typed text is lost when a save fails, or a too long one is cut | View model tests: a failed save keeps the text and works again; 201 and 501 characters aren't saved, 200 and 500 are | Close the dialog on failure; then drop the limit check |
| R12 | Writing a note mid-set loses the numbers typed for the next set | View model test: draft, shown exercise, warm-up switch and rest are the same after the save | Clear the drafts when a note is saved |

## Actions that can't be undone
- **Installing over the last version** moves the database to version 5. An older build, F15's and F19's too, then can't open it. The data stays; the way back is forward. Never uninstall.
- **Uploading a format 3 document**: older apps stop syncing with that account until updated.
- **Replacing or emptying a note** and saving: the old text is gone, on the phone and at the next upload in the cloud.
- **A merge in which the newer copy wins** replaces the older note, as with every other field.
- Can be undone: adding a note (empty it).

## Trial checklist
Debug build, made-up data.
1. Install over the last version: workouts, colors, playlists and warm-ups are as before.
2. In a workout, ⋮ → **Add a note**, type "Seat at 4", save. It shows under the name, and the numbers typed for the next set are still there.
3. Open another playlist with that exercise: its panel shows the same note. Change it there; the workout shows the new one.
4. Finish and add a note on the Finish page. In History the workout has the mark; its page shows the note.
5. Write a note of five lines: two show, a tap shows all, another cuts it.
6. Paste something too long: the counter is red and **Save** is off. Shorten it and save.
7. Empty a note and save: it is gone, and the mark in History too. The total and color never changed.
8. Signed in: after each save Settings ends at "Everything is uploaded".

**Failure cases** (the agent runs these on `Workout_Test`, without clearing the app's data or signing out)

| Case | How to cause it | Must be true after |
|---|---|---|
| Offline | Airplane mode on; save a note on a built-in exercise and on an old workout; look at Settings; mode off | Saved without waiting; Settings counts both, then "Everything is uploaded" |
| A failed save | App stopped, add triggers that refuse updates of `note` on `workout` and `exercise`; reopen, save one of each | "Couldn't save. Try again.", the text still in the dialog, the old note on the page. Closed, triggers dropped, reopened: both save |
| A failed load | App stopped, rename `logged_set`; open a workout from History; rename it back | It says it couldn't load and offers no note; afterwards the note is there |
| Killed while typing | Type without saving, go to the launcher, `am kill`, reopen from the icon | The saved note as it was; the typed text is gone (decision 10) |
| Killed right after Save | Tap **Save** and force-stop at once, a few times | The whole old note or the whole new one, and a new one is uploaded |
| Killed during the upgrade | Force-stop within a second of the first launch after installing, reopen | It opens with every workout there |

**Stays untested on a device:** notes coming back on a cleared or second phone, and a merge that stops halfway (both need the app's data cleared or a sign-out; unit tests cover them); an older app refused by the dev project's rules.
