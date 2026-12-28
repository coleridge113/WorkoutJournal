# F19: Add a workout to a past day

Planned in an autopilot run, 2026-12-28. The user settled the rows marked **User**; the rest are auto-decided and were not approved one by one.

## Goal
Add a whole workout you did but forgot to log. Pick the past day on Home, pick the playlist, check numbers already filled in from the last time, save. Yesterday's workout should take under a minute.

## Sources
- `PAST_WORKOUT.md` in `docs/design/past-workout-handoff.zip` (not in git) has the sizes, colors and wording. This spec wins where they differ.
- Looks: the [design canvas](https://claude.ai/code/artifact/7ed38c2f-2a43-40d9-badb-cdade95a083f), boards `PastHome`, `PastChoose`, `PastTicks`, `PastTicksFull`, `PastSet`, `PastFirst`, `PastLeave`, `PastHomeLogged`. Never edit it. Its Home is older than the app: change only the day line.

"The day" below is the one being added to. "Before the day" means an earlier date.

## Decisions

**User**
- Rated against earlier workouts only. Later ones keep their color and usual.
- The rotation moves only if the playlist is next and no finished workout, of any playlist, is later.
- Any past day Home can show, not today. Allowed while another workout is unfinished, which isn't touched.
- Body weight that day doesn't change Settings.
- Changing a number on a ticked exercise unticks it. (The handover left it ticked.)
- A day with two workouts gets one grey + for the day.
- Warm-ups don't count: working sets only. No new libraries, no schema change.

The user saw decisions 1 to 4 as recommendations and didn't change them.

**Saved data**
1. Auto-decided: it starts at 12:00 noon on the day, phone's time zone, or 1 second after that day's latest finished workout if that is later. Finish and set times are the same moment; `sequence` keeps the order. Rejected: the time now, because every list and the rotation check go by start time.
2. Auto-decided: an exercise with no history shows blank weights, even if the playlist plans one. Rejected: the planned weight, because the handover says blank and a plan isn't what was lifted.
3. Auto-decided: with no body weight in Settings the page asks for it, and it isn't saved to Settings. Rejected: counting 0 kg, because the volume would be wrong for good.
4. Auto-decided: changing the body weight unticks every body-weight exercise. Rejected: leaving the ticks, because their numbers changed. Low confidence.
5. Auto-decided: the page's id becomes the workout's id, and saving an id that exists does nothing. Rejected: a new id for each save, because a retry could add it twice.
6. Auto-decided: on one day, an earlier workout of the same playlist counts for the rating, but filling in and "Last done" look only before the day. Rejected: rating by date alone, because a later fix goes by start time and could change the color.
7. Auto-decided: a picked exercise's body-weight share is saved with the workout, in the same transaction. Rejected: saving it when picked, because it would stay after **Leave**. An exercise you create in the picker is saved at once, as today.
8. Auto-decided: the workout's list keeps the playlist's plan and rest, and a picked exercise gets the default plan, as in a normal workout. Rejected: a plan made from the sets done.
9. Auto-decided: if the playlist was deleted meanwhile, what is on the page still saves. Rejected: refusing, because it loses what was typed.
10. Auto-decided: the database code itself refuses a day that isn't before today, an exercise without sets, no exercises, and a missing body weight or share. Rejected: trusting the page.

**Filling in**
11. Auto-decided: an exercise in the playlist but not in its last workout gets its planned sets and reps, weights blank. Rejected: its last time in another playlist, because the handover says otherwise. Blank planned reps become 10.
12. Auto-decided: adding or removing a set unticks; **Done** with nothing changed doesn't. Rejected: only edits untick, because the numbers on the card changed either way.
13. Auto-decided: **Done** is off if you clear a weight that had one. Rejected: making it blank again, because the set panel already works that way elsewhere.
14. Auto-decided: a total of 0 kg can be saved. Rejected: blocking it, because no other screen does.
15. Auto-decided: an exercise whose share is unknown asks for it when you tap its tick. Rejected: blocking Save without a way out. This should be rare: playlists ask when it is added.

**Staying safe**
16. Auto-decided: entries are kept in the page's saved state, so they survive Android closing the app in the background, not a force-stop. Rejected: a draft in the database, because nothing may be stored before Save.
17. Auto-decided: after Android closed the app, saving returns to Home on today, not on the day. Rejected: saving Home's selected day too, because it changes Home for a rare case.

## Behaviour

**Home, the line under the heatmap.** It keeps its 44 dp of content, so **Start workout** never moves. Tap areas are 48 dp and may reach 2 dp over and under it.

| Selected day | Right side |
|---|---|
| Past, no workout | Plus (20 dp) and **Add a workout** |
| Past, with workouts | Grey plus (24 dp, `#8F8F8F`) beside the first only. Spoken: "Add another workout on Sat 26 Dec" |
| Today or later | Nothing new |

Name and comparison take one line each and end in "…"; the volume is never cut. Tapping the text still opens the workout. The day stays selected while the pages are open and after saving.

**Which playlist?**
- Rows in the Playlists tab's order: name, then "Last done Wed 23 Dec" or "Not done yet". Playlists without exercises are left out.
- With none left: "Create a playlist first." and a button to Playlists. If it can't load: the app's usual message with **Try again**.

**Fill-in page**
- Top bar "Add a workout"; playlist name; date; heat square and total; instruction; one card per exercise; **Add an exercise**; the save bar, fixed at the bottom. No tab bar.
- Filled in from the playlist's last finished workout before the day: the playlist's current exercises in their current order, each with its working sets from then, numbered from 1.
- The total counts every set, ticked or not. The square shows the level it would get; at 0 it is an empty outline.
- **Tick:** toggles. With a blank weight it is dashed and opens the first blank set. On a body-weight exercise with no body weight known, it asks for that.
- **Set tile:** opens the set panel, with the exercise's name over "Set 3", and **Done**. **Remove set** acts at once; the only set takes the exercise with it. Closing keeps the old numbers. There is no warm-up switch.
- Entering a weight also fills the blank sets after it in that exercise. **Done** with it still blank changes only the reps.
- **Card menu:** "Add a set" (panel starting from the last set), "Remove exercise" (at once).
- **Body weight that day:** on body-weight cards. A panel with steps of 0.5 kg or 1 lb, from 20 to 300 kg, for every such exercise here.
- **Add an exercise:** the picker. The picked one goes last, unticked, filled from its last time before the day in any playlist, else 3 blank sets of 10 ("Body × 10" for a body-weight one).
- A weight you don't change is saved to the exact gram, also when shown in lbs.

**Save bar.** The first row that applies:

| State | Text |
|---|---|
| No exercises | Add an exercise first |
| Blank weights | Fill in 12 weights to save / Fill in 1 weight to save |
| Body weight needed | Add your body weight to save |
| None ticked, two or more | Tick 5 exercises to save |
| Some left | Tick 3 more exercises to save / Tick 1 more exercise to save |
| Ready | Save workout |

- Saving goes to Home: no finish screen, no rest timer. A double tap adds one workout.
- If it fails: "Couldn't save. Try again." above the button, and everything stays.
- If the workout turns out to be saved already (closed right after Save), the page goes to Home by itself.

**Leaving.** After any change, back and the back swipe ask "Leave without saving?", "Push day on Sun 27 Dec won't be added.", **Leave**, **Keep editing**. **Leave** goes to Home. With no change, back goes to the playlist list. During a save, back does nothing.

**Other instruction and labels**
- "Filled in from Wed 23 Dec. Tick each exercise when its numbers are right."
- "You haven't done this playlist before. Fill in the weights, then tick each exercise."
- With no body weight, the row says "Not set". Dates add the year only if it isn't this year.
- Spoken labels as in the handover's Accessibility part. The total is announced after a change.

**Effects elsewhere, accepted**
- The playlist page's usual, best and recent squares, Lifts and History include the workout at once.
- An unfinished workout's rows don't change, but its "Last" column and distance to usual can, and finishing it later rates it against the added one too.
- Deleting the added workout doesn't move the rotation back, as for any workout.

**Sync.** The workout, the settings if the rotation moved, and an answered share are marked for upload in the save's transaction. The document format stays 2.

## Out of scope
Today, choosing a time, changing the date, warm-ups while adding (mark a set afterwards on Workout detail), notes, changing the playlist from here.

## Named risks

"Break" is made on purpose, seen to fail the test, then undone. The build records each one.

| # | Risk | Caught by | Break that proves it |
|---|---|---|---|
| R1 | Half a workout is saved | Repository tests: the last set, the rating, the upload mark and the rotation move fail in turn; every row as before | Take the transaction off `add` |
| R2 | It is saved twice | Same id twice: one workout, no error, no new mark. View model: a double tap writes once; reopened after a save, the page leaves | Make a new id inside `add`; then drop the view model's saving check |
| R3 | Rated against later workouts or itself | Heavier later ones, another playlist's, one earlier that day; then a no-op-volume fix (F11) gives the same rating | Use `finishedVolumes` instead of `volumesBefore` |
| R4 | Other saved data changes | Every other row compared before and after, with an unfinished workout that has sets and another body weight that day | Call `setOpenBodyWeight`; then save the weight to Settings |
| R5 | Rotation moves wrongly, or not when it should | Next and not next; a later finished workout of the same and of another playlist; a later unfinished one; the same day; empty rotation | Drop the "later" check; then limit it to the same playlist |
| R6 | It never reaches the cloud | New cases in `SyncMarksTest`; a round trip through document and parser | Drop the workout's mark; then the settings mark |
| R7 | Wrong day or order | Zones far east and west, a daylight-saving day, a late workout that day, the first of a month | Work out noon in UTC; then always use noon |
| R8 | Filled in from a later workout, an unfinished one or warm-ups | The playlist done before and after the day, on the day, and left unfinished; last time with heavy warm-ups | Drop the date limit; then the finished filter; then the warm-up filter |
| R9 | Weights drift when nothing was changed | 62,500 g seen in lbs and 63,503 g in kg, filled in, ticked, saved | Save the number shown |
| R10 | Wrong body weight or share counted | Settings changed after filling in; a set of each kind; an answered share | Read the body weight from Settings in `add` |
| R11 | Unchecked numbers are saved | Each kind of edit unticks; blanks block; an unchanged Done keeps the tick; the database refuses decision 10's cases | Drop the untick; then the blank check |
| R12 | Entries are lost, or stored too early | The view model rebuilt from saved state gives the same page, ticks included; leaving changes no row; on the emulator, also with the picker on top | Leave the ticks out of the saved state |

## Actions that can't be undone
- **Leave** discards what was typed.
- **An exercise created in the picker** stays, even after **Leave**: exercises can't be deleted yet (F14).
- **Deleting** the added workout on its page is permanent, as today.
- Can be undone: the save itself (delete the workout), a moved rotation (tap the item to make it next), an answered share (change it in the playlist). There is no database upgrade and no new cloud format.

## Trial checklist
Debug build, made-up data.
1. On Home tap yesterday (a rest day), **Add a workout**, and pick a playlist. The numbers are from its last time before yesterday. Tick each and save: Home shows the filled square, the new total and the workout, with yesterday still selected.
2. Pick a playlist never done: weights are blank and Save says how many. One weight fills the sets after it.
3. Change a number on a ticked exercise: it unticks. Change the body weight: body-weight exercises untick, and Settings keeps its own.
4. Add an exercise from the picker, remove another: the playlist itself doesn't change.
5. Go back after a change: it asks. **Leave** adds nothing. Without a change it doesn't ask.
6. Add a workout before existing ones: later days keep their colors, and what's next doesn't change.
7. Leave a workout unfinished, then add one to a past day with a workout: both are on that day, one grey +, and the unfinished one is as you left it.
8. Switch to lbs and do step 1 again: everything fits, Start workout never moves.

**Failure cases** (the agent runs these on `Workout_Test`, without clearing the app's data or signing out)

| Case | How to cause it | Must be true after |
|---|---|---|
| Offline | Airplane mode on, add a workout, look at Settings, mode off | Saved without waiting; Settings counts it, then "Everything is uploaded" |
| A failed save | App stopped, add a trigger that refuses inserts on `logged_set`; fill in, save | "Couldn't save. Try again.", all entries and ticks kept, no workout on the day, rotation as it was. Go to the launcher, `am kill`, drop the trigger, reopen from the icon: the entries are back and Save works |
| A failed load | App stopped, rename `logged_set`; open the fill-in page | It says it couldn't load, no page of blanks. Go to the launcher, `am kill`, rename it back, reopen: it fills in |
| Closed by Android while filling in | Change and tick, go to the launcher, `am kill`, reopen from the icon | Same numbers, ticks and body weight; back still asks |
| Closed with the picker on top | The same, from the picker; then add an exercise | It joins the entries typed before |
| Force-stopped while filling in | `am force-stop`, reopen | Opens on Home, nothing added |
| Killed right after Save | Tap **Save** and force-stop at once, a few times | The whole workout or none: the total matches its sets, never two |
