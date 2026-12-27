# History: design

Feature F08. Look: `docs/design/screens/History.dc.html`. Rules: `docs/design/APP_FLOW.md`. Where they differ, this spec wins, and the build updates `APP_FLOW.md` to match.

## Goal
The History tab lists every finished workout, newest first, with its heat square, volume and comparison, and can be narrowed to one playlist. A second view, Lifts, shows how the heaviest set of each exercise moved over its last five sessions.

## Decisions

| Decision | Rejected | Why |
|---|---|---|
| One filter row that scrolls sideways: "All", then full playlist names A to Z | The mockup's four fixed buttons with short names | Any number of playlists, and your own names can't be shortened safely |
| Workouts of a deleted playlist show under "All" only | A button for each deleted playlist | A deleted name can be reused, so it could show twice |
| An exercise with no weight in all its shown sessions shows the most reps in one set | Heaviest set only; counting body weight | 0 kg forever says nothing; body weight would make the line follow your scale |
| Lifts are ordered by most recently trained | A to Z | What you're working on comes first |
| A session is any finished workout with a set of that exercise, whichever playlist | A line per playlist | It is the same lift |
| Same weight with more reps reads "No change" | Adding reps to the line | This view is about weight; Finish already shows reps |
| The comparison uses the usual and level saved with the workout | Working it out again | Must match Home, and old workouts don't change |

## Behaviour

**Page.** "History", a switch with **Workouts** and **Lifts**, then the chosen view. The tab opens on Workouts and "All". The switch and filter stay at the top while the list scrolls under them; the last row scrolls clear of the tab bar.

**Workouts.** One row per finished workout, the latest start first.
- Left: the heat square. Middle: the playlist's name, with the date under it: "Wed 23 Dec", or "Wed 23 Dec 2025" when it isn't this year.
- Right: "6,050 kg", with the comparison under it: "New best", "+5%", "−5%", or "Usual" at 0%. Nothing there when the workout has no usual.
- Long names wrap and the row grows. The volume never wraps.

**Filter.** A button for each playlist that isn't deleted and has a finished workout, A to Z ignoring capitals. The row is hidden unless finished workouts come from at least two playlists, deleted ones counted. If the chosen playlist is deleted, the filter goes back to "All". Choosing a filter starts the list from the top.

**Lifts.** "Heaviest set, last five sessions", then one row per exercise with a set in a finished workout.
- **Order:** the latest session first. Within one workout, A to Z.
- **Value:** the heaviest set of the latest session: "62.5 kg", or "+10 kg" when that set's weight was added to body weight. If none of the shown sessions had any weight, the most reps in one set: "12 reps".
- **Under the name:** the latest session against the oldest shown: "Up 5 kg", "Down 2.5 kg", "No change", or the same in reps. With one session: "First session".
- **Line:** white, oldest on the left, with a dot on the latest. The lowest and highest values fill its height. All the same: a level line in the middle. Two to four sessions spread over the full width. One session: only the dot, on the right.
- Going from no weight to some weight compares weights, starting from 0 kg.

**Staying current.** Finishing a workout updates both views. An unfinished workout never counts. The view, filter and scroll position are kept while the app is open, and start over after that.

**Empty, loading, failure.** With nothing finished: the title and "Your workouts will show here", without the switch. While loading: only the title. If loading fails: "Couldn't load your workouts." with **Try again**, as on Home.

**Accessibility.** Each row is read as one sentence: "Push day, Wed 23 Dec, 6,050 kg, 5% above your usual"; "Bench press, 65 kg, up 5 kg over the last five sessions" (with the real number of sessions). The square and the line aren't read separately. The switch and filters say which one is chosen. All are at least 44 dp high.

**Data.** Read only. No schema change and no new library.

## Out of scope
- Opening, correcting or deleting a workout, and browsing past months (F11).
- lbs (F09).
- More than five sessions, or a page per lift.

## Named risks

| Risk | Caught by |
|---|---|
| A level line or a single session divides by zero | Tests of the chart points with equal values and with one |
| Sets of an unfinished workout count, or the wrong five sessions are used | Database tests: an unfinished workout, six sessions, an exercise in two playlists |
| History disagrees with Home | Both use `compareWithUsual`; trial step 2 |
| Slow with years of workouts | Rows are built only as they scroll in, and the query returns at most five sessions per exercise; review check |
| The filter stays on a playlist that is gone and shows an empty list | View model test; trial step 4 |

## Trial checklist
1. Open History: your workouts are there, newest first.
2. Compare one with the same day on Home: same color, total and percent.
3. Choose a playlist, scroll, go to another tab and come back: the choice is kept.
4. Delete a test playlist that has a workout: its button goes, and the workout stays under "All".
5. Open Lifts: check one weighted exercise and one without weight against what you remember.
6. Finish a workout: it is at the top of Workouts, and its exercises are at the top of Lifts.
