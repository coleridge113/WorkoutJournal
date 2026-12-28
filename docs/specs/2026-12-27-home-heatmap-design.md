# Home and heatmap: design

Feature F06. Look: `docs/design/screens/Main.dc.html`. Rules: `docs/design/APP_FLOW.md`. Where they differ, this spec wins, and the build updates `APP_FLOW.md` to match.

## Goal
Home shows how much you lifted this month, the month's heatmap with a color key, what happened on any day you tap, and the workout to start or resume.

## Decisions

| Decision | Rejected | Why |
|---|---|---|
| Today is selected on opening, and again after leaving Home | Remember the last tapped day | It would look out of date |
| Today keeps the white outline; another tapped day gets its own ring | Move the outline | Today must stay findable |
| **Change** opens the Playlists tab and leaves the rotation as it is; hidden when the card says Resume | A picker on Home | Overlaps with F07 |
| The splash waits for Home's data, 3 seconds in total at most | No limit | A slow read must not trap you on the splash |
| The month's total is the heading; the "Home" title and the "Last workout" line go | Keep them | The heatmap and Playlists tab cover them |
| Squares as high as they are wide (changed 2026-12-29) | 45 dp squares, 40 dp in a six-week month | A fixed height is only square at one screen width. In a six-week month Start workout can need a scroll on shorter or wide screens |
| The line under the heatmap uses the Finish screen's words | The mockup's "Right at your usual" | One thing, one wording |

## Behaviour

**Total.** The month's total in whole kg, over "kg lifted in December". Finished workouts only, counted on the day they started, deleted playlists included. A month with none shows 0.

**Heatmap.** This month, weekday letters above, weeks starting on Sunday. Squares as on the Finish screen: colored, solid grey outline for past days, dashed for future days. Two workouts on a day give the higher level. Nothing animates. Under it, the key: "Lighter", the four levels, "Heavier", and the new-best square with "New best".

**Tapping a day** shows it under the key:

| Day | Title | Note | Right side |
|---|---|---|---|
| Has a workout | Pull day | Mon 21 Dec. 5% above your usual | 6,690 kg |
| Past, none | Rest day | Sun 20 Dec | |
| Today, none | Today | Sun 27 Dec. Nothing logged yet | |
| Today, one unfinished | Today | Sun 27 Dec. Not finished yet | |
| Future | Tue 29 Dec | Still ahead | |

- The comparison is "N% above your usual", "N% below your usual" or "Same as your usual", from the saved usual, rounded as for the color. A new best adds ", new best". With no usual yet, only the date shows.
- Two or more finished workouts on a day are each listed, in the order they started. They take the place of the "none" and "unfinished" rows.

**Card.** As now: **Start workout** (or **Add exercises**) for the next playlist, or **Resume** for the unfinished workout. The next playlist's card gets **Change**.

**Dates.** Coming back to the app after midnight moves today, and the month if it changed. Today becomes the selected day.

**No playlists.** With no finished workouts ever: the "Home" title and the current first-playlist offer, nothing else. With past workouts: total, heatmap, day line, then the offer.

**Launch.** A fresh start holds the splash until the heatmap and the card have their data, or 3 seconds have passed. An unfinished workout still opens instead of Home. If the limit passes, Home opens and fills in when the data arrives.

**Failure.** If the month can't be read, its place (total, heatmap, key and day line) shows "Couldn't load your workouts." and **Try again**. The card works if its own data loaded.

**Accessibility.** Every day is a button with a spoken label: the same words as its line. The selected day is announced as selected. Each square's tap area takes in half the gap around it, so it is at least 44 dp.

## Out of scope
- Earlier months, and opening a workout from its day (F11).
- lbs (F09), editing the rotation (F07).

## Named risks

| Risk | Caught by |
|---|---|
| The splash hangs, or Home shows empty before filling in | Launch view model tests with fast, slow and failing reads; trial step 1 |
| The total counts an unfinished workout, or misses the month's first or last day | Database tests (month edges exist) and view model tests with an open workout |
| Today or the month is stale after midnight | View model test with a moving clock; trial step 6 |
| Changing the shared heatmap breaks the Finish screen's warm-up | Its tests unchanged; trial step 5 |
| A six-week month pushes Start workout behind the tab bar | Emulator check with the date set to a six-week month |
| Start, Resume or first launch break when Home gets its own view model | View model tests for each card and the offer; trial steps 4 and 7 |

## Trial checklist
1. Close the app fully and open it: Home appears filled in, with today selected.
2. The total matches your workouts this month.
3. Tap a workout day, a rest day and a future day: each line reads right.
4. Tap **Change**: Playlists opens. Go back and **Start workout**, log a set, leave: the card says Resume and today says "Not finished yet".
5. Finish it: the square warms up on the Finish screen, then Home shows it and the new total.
6. Leave the app open past midnight, or move the phone's date forward, and come back: today has moved.
7. Open Playlists and come back: today is selected again.
