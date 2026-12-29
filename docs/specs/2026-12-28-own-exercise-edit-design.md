# F14: Edit or delete your own exercises

Planned in an autopilot run, 2026-12-28. The user settled the rows marked **User**; the rest are auto-decided and were not approved one by one.

## Goal
An exercise you created can be corrected (name, main muscle, body weight use) or deleted. A typo no longer stays forever, and nothing you logged is lost. Built-in exercises stay as they are.

## Decisions

**User**
- Editable: name, main muscle, body weight use. A new name shows in past workouts too. A new muscle moves past sets in the weekly counts. New body weight use counts for new sets only, so past volumes and colors stay.
- Deleting asks first, names the playlists the exercise is in and takes it out of them. Past workouts keep it. Rejected: refusing until it is removed by hand.
- An unfinished workout that holds it keeps it until finished.
- A deleted name can be reused, as a new exercise with no history. No "bring back" screen.
- An out-of-date phone may bring a deleted exercise back: the newer edit wins, as for playlists.

**Where it is**
1. Auto-decided: a ⋮ menu (**Edit**, **Delete**) on your own exercises' rows in the exercise picker. Rejected: a new "My exercises" page, because the picker already lists them all, yours first. Low confidence: from a playlist's exercise panel you have to go through **Add exercise**; noted in Ideas.
2. Auto-decided: no menu in the picker opened while filling in a past workout. Rejected: showing it everywhere, because that draft holds its own copy of the name and body weight use, which would then differ from what is saved.
3. Auto-decided: editing uses the "Create an exercise" sheet, filled in, with **Save**. Rejected: a second form, because it would ask the same three things.

**Saved data and sync**
4. Auto-decided: deleting sets `hiddenAt`, never removes the row. No database version, cloud format or `firestore.rules` change. Rejected: removing the row when it has no history, because other phones would never hear of it.
5. Auto-decided: only playlists that aren't deleted lose the exercise. Rejected: deleted ones too, because it would upload playlists nobody sees.
6. Auto-decided: a merge takes deleted exercises out of every visible playlist and marks those playlists for upload. Needed because an out-of-date phone can upload an old copy of a playlist, or this phone can have a playlist the cloud never saw. Rejected: only leaving them out when reading, because counts, starting and filling in would each need the check.
7. Auto-decided: adding or swapping in an exercise that was deleted meanwhile is refused where it is saved, not only in the picker. Adding skips it, swapping changes nothing. Rejected: trusting the picker's list, which can be a moment behind.
8. Auto-decided: saving an edit of an exercise deleted meanwhile changes nothing and closes the sheet. Rejected: bringing it back.
9. Auto-decided: an unchanged name is always accepted. Rejected: checking it again, because two items from the cloud may already share a name, and then the muscle couldn't be changed.
10. Auto-decided: two cloud exercises with one name stay as they are, as decided for sync (`SyncMergeTest`). This can now happen when a deleted exercise comes back after its name was reused, if neither copy is newer on this phone. Where an out-of-date phone's edited copy wins, the existing rule numbers it "(2)", which is wanted. You can rename one. Rejected: numbering them, because it changes playlists too. Low confidence.
11. Auto-decided: a past set is read with its own saved share. A weight isn't carried or compared between sets or sessions that differ on share above 0; two shares both above 0 mean the same weight. Rejected: keep showing and carrying old weights under the current share, because it changes what a past set means.

## Behaviour

**Menu.** Shown on your own exercises, ticked, unticked or "Added", in the picker for a playlist, for today and for a swap. Tapping it doesn't tick the row. Spoken: "Options for Cable Curl".

**Edit.** Title "Edit exercise"; name, muscle and body weight use filled in, with the "Body weight you lift: 50%" line of the create form.
- Under body weight use: "A change counts for new sets only."
- **Yes** asks how much, also when it was Yes already. Cancelling that question puts back the answer from before it.
- Name rules and messages are those of creating. The exercise's own name is free to it, so changing only capitals works.
- Saving without a change closes the sheet and writes nothing. The note, history and place in playlists stay.
- After a muscle change, a filter without the new muscle is cleared, as after creating.
- If saving fails: "Couldn't save. Try again." in the sheet, with the text kept. A double tap saves once.

**Delete.** "Delete Cable Curl?" with **Delete** and **Cancel**.
- In playlists: "It is in Pull day and Arms, and is taken out of them. Workouts that have it keep it." Names A to Z; more than five read "…, and 3 more".
- In none: "Workouts that have it keep it."
- It loses its sets, reps, weight and rest planned in those playlists. A ticked one is unticked.
- If the playlists can't be read, it doesn't ask and says "Couldn't load your playlists. Try again."; if deleting fails, "Couldn't save. Try again." and nothing changed.
- A playlist left empty can't be started until something is added, as after removing by hand.

**An unfinished workout that holds a deleted exercise.** Everything there still works: logging, warm-ups, correcting, undo, extra sets, writing its note, swapping it out, removing it, finishing. The swap list still starts at its muscle and movement. Once swapped out or removed it can't be added again. Nothing in the app saves today's list back to a playlist, so it can't return that way.

**Afterwards.** History, Workout detail, the lift page, last time's numbers and weekly counts keep it. A set can still be added to it in a past workout.

**After body weight use changes between No and Yes.** "Last" reads each set as it was logged. The weight isn't filled in from a set of the other kind, in a workout or in a past one: blank, or nothing added where body weight now counts. Reps are still filled in. A weight already changed for the next set is dropped. While an exercise's share is unknown, a past workout's draft keeps what each set was logged under and compares once it is answered. There is no "go heavier" hint, no weight change on the Finish page. Changed by P148 (2026-12-29): the lift page's chart, best set, estimate and change use only sets of the latest kind, and so do the History lift rows since P168 (see the lift page spec).

**Sync.** Editing marks the exercise; deleting marks it and each playlist it left. A workout already in the cloud isn't uploaded again after a rename.

| Case at a merge | Result |
|---|---|
| Deleted here, older copy in the cloud | Stays deleted, goes up |
| Deleted here, edited later elsewhere | Comes back, in no playlist unless one was also changed later |
| Deleted, but a newer or phone-only playlist holds it | Taken out of the playlist, which goes up |
| Deleted elsewhere, in this phone's unfinished workout | The workout keeps it |
| Came back, and its name was reused | A new one not yet in the cloud, or an old one whose newer copy is on this phone, becomes "Cable Curl (2)"; two already there, neither newer here, stay alike |

## Out of scope
Built-in exercises; merging two exercises; undo or a list of deleted ones; editing from the playlist panel or lift page; changing past sets' body weight use. A past-workout draft left open under a workout (opened from the rest notification) keeps the old name and body weight use until its exercise is removed and added again, and is saved with the body weight use it shows.

## Named risks

"Break" is made on purpose, seen to fail the test, then undone. The build records each one.

| # | Risk | Caught by | Break that proves it |
|---|---|---|---|
| R1 | Deleting takes history with it | Test: every row of `workout`, `workout_exercise`, `logged_set` before and after, with a finished and an unfinished workout | Also delete its `logged_set` rows |
| R2 | A half delete or half edit: hidden but still in a playlist, or changed without an upload mark | Tests failing the playlist removal, then the mark: every row as before | Take the transaction off each write |
| R3 | A change never reaches the cloud, or too much goes up | `SyncMarksTest`, which lists every write method: the exercise and only the visible playlists that had it; none for an unchanged save | Drop the exercise's mark; drop the playlists'; mark every playlist |
| R4 | After a merge a visible playlist still holds a deleted exercise, and starting it brings the exercise back | `SyncMergerTest`: newer cloud playlist; playlist only on the phone; exercise deleted in the cloud. Then merging again changes nothing | Drop the clean-up; then its mark |
| R5 | That clean-up removes too much | Same tests: other exercises, their plans, deleted playlists, finished and unfinished workouts as before | Drop the "is deleted" condition; then the "visible" one |
| R6 | An unfinished or past workout with it stops opening, logging, finishing or uploading | Repository tests of each action in Behaviour, and a merge of that workout into an empty phone | Make the workout read look only at visible exercises; then leave deleted ones out of the documents |
| R7 | A late tap puts a deleted exercise back | Tests: add to a playlist, add for today, swap in | Drop the check in each |
| R8 | An edit changes the past: a set's share, a volume, color or note | Every other row compared; the note kept; the next set has the new share and earlier ones the old | Update `logged_set.sharePercent` with the edit; then empty the note |
| R9 | An edit or delete hits a built-in exercise, or an edit changes a deleted one | Tests: each is refused, every row as before | Drop `isCustom`, then `hiddenAt IS NULL` |
| R10 | A name is refused or doubled wrongly | Tests: own name in other capitals, a taken one, an unchanged one with a twin, a deleted one reused, the last merge case above | Check against the exercise's own name too |
| R11 | A past weight is read, carried or compared under another kind of body weight use | Tests: "Last", pre-fill, the hint, past-workout filling, the missed set, Finish and the trends, both ways; two shares above 0 still carry | Use the current share for a past set; drop each check |

## Actions that can't be undone
- **Deleting an exercise**: the app has no way back. The row and history stay, on the phone and in the cloud.
- **Its plans in playlists** (sets, reps, weight, rest) are gone, in the cloud too at the next upload.
- **Removing or swapping it out of an unfinished workout** after deleting it: it can't be added again.
- **A merge in which the newer copy wins** replaces the older name, muscle and body weight use.
- Can be undone: an edit, by editing again. Sets logged meanwhile keep the body weight use they were logged with.

## Trial checklist
Debug build, made-up data.
1. Playlist → **Add exercise** → create "Cabel Curl", add it, start a workout, log two sets, finish.
2. In the picker, ⋮ → **Edit**: name "Cable Curl", another muscle. The playlist, History and its lift page show the new name; the weekly counts moved to the new muscle.
3. Edit body weight use to Yes, half. The old workout's total and color are as before; a new set counts body weight.
4. Try a name that is taken: it says so. A built-in exercise has no ⋮.
5. Put it in a second playlist, start a workout with it and log a set. During the workout open **Add exercise**, ⋮ → **Delete**: the question names both playlists.
6. After deleting: gone from both playlists and the picker. The workout still has it: log a set, write a note, undo, finish. History shows it.
7. Create "Cable Curl" again: it is accepted and has no last-time numbers.
8. Signed in: Settings ends at "Everything is uploaded".
9. Log an exercise without body weight and finish. Edit body weight use to Yes and start again: "Last" reads as logged, the weight is blank and the reps are filled in.

**Failure cases** (the agent runs these on `Workout_Test`, on exercises made for it, without clearing the app's data or signing out; save a copy of the database first)

| Case | How to cause it | Must be true after |
|---|---|---|
| Offline | Airplane mode on; edit one exercise, delete another that is in two playlists; look at Settings; mode off | Saved without waiting; Settings counts what waits, then "Everything is uploaded" |
| A step failing partway | App stopped, add a trigger that refuses deletes from `playlist_exercise`; reopen, delete one | "Couldn't save. Try again."; it is still in the picker and in every playlist. Trigger dropped, reopened: it deletes |
| A failed save | The same with a trigger refusing updates of `name` on `exercise`; edit one | The message in the sheet, the text kept, the old name everywhere else. Trigger dropped, reopened: it saves |
| Closed right after Delete or Save | Tap and force-stop at once, a few times | All of it or none: never deleted but still in a playlist. What was saved is uploaded |
| Closed while editing | Type without saving, go to the launcher, `am kill`, reopen from the icon | The exercise as it was, no sheet with old text |
| Closed in an unfinished workout holding a deleted one | Force-stop, reopen from the icon, **Resume** | The exercise and its sets are there, and the workout finishes |

**Stays untested on a device:** the merge cases (they need a sign-out or a second phone; unit tests cover them) and playlists that can't be read when asking (view model test).
