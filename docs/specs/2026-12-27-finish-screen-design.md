# Finish screen: design

Feature F05. Look: `docs/design/screens/Finish.dc.html`, plus the playlist parts of `Playlists.dc.html` and `PullDay.dc.html`. Rules: `docs/design/APP_FLOW.md`. Where they differ, this spec wins, and the build updates `APP_FLOW.md` to match.

## Goal
Finishing a workout shows its total, how it compares with your usual, the day filling in on the month's heatmap, what changed since last time and what's next. The Playlists tab and each playlist's page also show recent results.

## Decisions

"Mine" marks choices made while writing, not asked.

| Decision | Rejected | Why |
|---|---|---|
| An exercise's change is its heaviest set; with the same weight, its total reps | Average weight per set | One light set would look like a drop |
| Drops show too, in the same white | Only improvements | The total could fall with no explanation |
| Compared with the last workout of the same playlist | Last time in any playlist | The heading says "Since last Pull day" |
| A line under the total in every case | Only for a new best | Most workouts aren't a new best |
| "Finish it" on an old workout shows this screen too | Go to Home | You would never see that result |
| "Finish it and start" skips it | Show it first | You asked to start the next one |
| Playlist numbers left out of F03 are included | Move them to F08 | They reuse the same squares and saved results |
| Mine: the white outline marks this workout's day | Always today | An old workout's day would be hard to find |
| Mine: the playlist's name is written as you typed it: "Your best Pull day yet" | Lower case, as in the mockup | Wrong for names like "Upper A" |

## Behaviour

**Data.** No database change. Finishing already saves the volume, usual and level; the rest is worked out from saved sets.

**Opening and leaving.**
- Opens after **Finish** or **Finish it**, once that is saved. It replaces the workout and has no tab bar. Discarding still goes to Home.
- **Done** and Back go to Home, whichever tab the workout was started from. It can't be reopened until F11.
- If Android closes the app here, returning shows it again. A fresh start opens Home.
- If the workout can't be read: "Your workout is saved, but its result couldn't be shown.", with **Done**. If it no longer exists, it goes to Home.

**Top.** "Pull day, Sat 26 Dec" (the day it started), the total in whole kg, then the first line that applies:

| When | Text |
|---|---|
| Saved level is New best | Your best Pull day yet |
| No usual, 1st or 2nd workout | Your usual shows after 3 finished workouts. 1 so far. (counts this one) |
| No usual, 3rd workout | Your usual shows from your next Pull day. |
| Same volume as the previous best | Matches your best |
| Percent above 0 | 7% above your usual |
| Percent below 0 | 4% below your usual |
| Percent is 0 | Same as your usual |

Percent uses the saved usual and the rounding in `APP_FLOW.md`, so it always agrees with the color. Only the New best line is in the New best color.

**Heatmap.**
- The month of the workout's day, weeks starting on Sunday. Squares follow `APP_FLOW.md`: colored, solid grey outline for past days, dashed for future days.
- With two workouts on a day, the square has the higher level.
- This workout's square starts as the day was before it (empty, or the earlier workout's color), then warms up through the colors to its own level: 1.4 s after a 0.3 s wait, growing slightly midway. It stops at its level, so only a New best reaches the palest color.
- It plays once, not again after rotating the phone or coming back. There is no animation if the level didn't rise or if animations are turned off.
- Tapping a square does nothing until F06. Days with a workout have a spoken label with date, playlist and volume; with two workouts it lists both.

**Since last Pull day.** Hidden the first time you do a playlist.
- First row: "Total volume", the difference between the two totals as shown, or "Same".
- Then one row per exercise logged both times, in today's order: "+2.5 kg", "−2.5 kg", "+1 rep", "−2 reps". Unchanged ones are left out.
- For body-weight exercises the weight is the added weight. A change in your body weight affects only the total.

**Bottom.** "Next in your rotation: Leg day", hidden with an empty rotation, then **Done**. Both stay in view while the rest scrolls.

**Playlists tab.** Each row adds:
- The last total and day: "5 exercises. Last 6,690 kg on Mon". Today is "today", the 6 days before use the weekday, and older ones "on 21 Dec". Playlists outside the rotation still say so, before this.
- Up to six squares, newest on the right, with one spoken label listing their totals. A playlist never finished shows neither.

**Playlist page.** Under the name:
- "Usual 6,400 kg. Best 6,700 kg". This usual includes your latest workout, as it is what the next one is compared with. With 1 or 2 workouts: "Best 6,700 kg. Your usual shows after 3 finished workouts." With none, nothing.
- The last five workouts, newest on the right, each with its square, total and date.

## Out of scope
- The heatmap on Home, tapping a day, the color key and the month's total (F06).
- "Edit" on the rotation card (F07), lbs (F09), reopening or changing a finished workout (F11).

## Named risks

| Risk | Caught by |
|---|---|
| The workout closes itself as soon as it is saved as finished, and Home opens instead of this screen | View model tests with both orders: the workout disappears before the finish returns, and after |
| A double tap or Back during the change opens it twice, or leaves the workout under it | Navigator tests; trial step 1 |
| Discard, or finishing with nothing logged, opens an empty Finish screen | View model tests |
| This workout is counted in its own "previous best" or "last time" | Database tests with earlier workouts of this and another playlist |
| The line disagrees with the square's color | Tests using the "Color levels" examples in `APP_FLOW.md` |
| Months laid out wrongly: first day on a Sunday or Saturday, February, six-week months | Tests first for the month layout |
| The playlist page's new header breaks drag to reorder | Trial step 5 |
| Playlist lists slow down as history grows | Only the latest results are read per playlist, not every set; review check |

## Trial checklist
1. Finish a workout with everything logged. The screen shows its total and today's square warms up. Tap **Done** twice quickly: Home, with no workout behind it.
2. Do the same playlist again with a heavier set on one exercise and one rep fewer on another. Both show under "Since last ...", with the right total difference.
3. Finish early with sets left, then leave with a back swipe: Home.
4. Log a set and discard: Home, with no Finish screen.
5. Open Playlists: last total and squares are there. Open a playlist: usual or best, and recent workouts. Drag an exercise to a new place.
6. Turn on "Remove animations" and finish a workout: the square is filled at once.
