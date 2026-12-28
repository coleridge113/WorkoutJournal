# Weekly sets per muscle: design

Feature F18. Planned in an autopilot run, 2026-12-28. There is no mockup: it is built from the parts History already has. Rules for the app as a whole are in `docs/design/APP_FLOW.md`.

## Goal
A third view in History, **Muscles**, shows how many sets each main muscle got this week and in the seven weeks before, so you can see what you are neglecting.

"Working set" below means a set that isn't a warm-up. The screen says only "sets".

## Decisions

**Accepted by the user at kickoff**
- A third view in History beside Workouts and Lifts.
- This week and the 7 before it; weeks start on Sunday, as on Home.
- It counts working sets. Warm-ups don't count.
- Only the exercise's main muscle counts: a bench press is chest, not triceps.
- No target. Grey bars, because orange is only for volume.
- Read only: no schema or cloud change, no new library.

**Auto-decided**
1. Auto-decided: the view is called "Muscles". Rejected: "Sets", because the rows are muscles, as Lifts' rows are lifts.
2. Auto-decided: only finished workouts count. Rejected: adding the one in progress, because nothing else in History does.
3. Auto-decided: muscles keep the names of the exercise list ("Lats", "Middle back"), as in the exercise picker. Rejected: joining them into bigger groups such as "Back", because the app has no such groups.
4. Auto-decided: a row for each muscle with a set in the eight weeks, and one line at the end naming the muscles with none. Rejected: a row for all 17, because empty rows for neck or adductors bury the rest; leaving them out silently, because those are the neglected ones. Low confidence.
5. Auto-decided: the most sets over the eight weeks come first, then A to Z. Rejected: ordering by this week, because it would reshuffle after each workout and say little on a Sunday. Low confidence.
6. Auto-decided: all rows share one scale: the highest week of any muscle fills the height. Rejected: a scale per row, as Lifts has, because 3 sets of calves would look like 15 of chest.
7. Auto-decided: the row shows this week's count, with last week's under the name. Rejected: this week alone, because early in the week it is near 0; an average, because it is one more rule to explain.
8. Auto-decided: this week's bar is a lighter grey than the others. Rejected: white, because the kickoff says grey; one grey for all, because an unfinished week would read as a drop.
9. Auto-decided: rows can't be tapped. Rejected: a page per muscle or a count per tapped bar, because the row doesn't ask for it.
10. Auto-decided: a hidden exercise's past sets count, under its muscle as it is now. Rejected: leaving them out, because past sets stay everywhere else.

## Behaviour

**Switch.** Workouts, Lifts, Muscles. The tab still opens on Workouts. Each view keeps its own scroll position while the app is open. The playlist filter belongs to Workouts only and changes nothing here.

**Weeks.** A workout belongs to the week of its saved local date, Sunday to Saturday. The week holding today is the last bar, the oldest is on the left. A date after this week isn't counted. When the day changes to a new week, the bars move on once the app is in front again, as Home does.

**Page.** The heading "Sets by main muscle, this week and the 7 before", then the rows, laid out like those in Lifts:
- Left: the muscle, with "12 last week" under it (also "0 last week").
- Middle: eight bars, 110 × 44 dp, 4 dp apart, square corners, on the bottom edge.
- Right: this week's count: "9 sets", "1 set", "0 sets".

**Bars.** Height is the count against the highest count on the page. A count above 0 is never lower than 4 dp. A week with 0 is a 2 dp line in `Control`. Past weeks are `FieldOutline`, this week `TextSecondary`.

**Muscles without sets.** After the rows, in secondary text: "No sets in these 8 weeks: abdominals, calves, neck", A to Z, taken from the exercises that aren't hidden. Without any such muscle the line isn't there.

**Nothing in eight weeks.** The heading, then "No sets in these 8 weeks", without the list. With no finished workout at all, History is empty as today.

**Staying current.** Finishing, adding, correcting or deleting a workout, and marking a set as a warm-up, update the counts.

**Loading and failure.** As for the rest of History: only the title while loading, and "Couldn't load your workouts." with **Try again**.

**Accessibility.** A row is read as one sentence: "Chest, 9 sets this week, 12 last week. The 6 weeks before, latest first: 10, 8, 0, 11, 9, 12".

## Out of scope
Targets or advice, secondary muscles, muscle groups, more weeks, tapping a row or bar, volume per muscle, showing this anywhere but History.

## Named risks

| Risk | Caught by |
|---|---|
| R1 A set lands in the wrong week: Saturday or Sunday, the turn of the year, the oldest day, a date ahead | Domain tests for each |
| R2 Warm-ups or an unfinished workout count | `WarmUpsDontCountTest` with the new read; database tests |
| R3 A new week starts while the app is open and the bars stay on the old one | View model test that moves `Today` from Saturday to Sunday |
| R4 No bar has a height (nothing in eight weeks) and the drawing divides by zero | Domain test of the heights; the page shows the text instead |
| R5 A third read slows History or keeps it loading | Counted in the database, eight weeks only; existing view model tests; emulator walk |
| R6 Three names don't fit the switch | Emulator walk |

## Trial checklist
1. History → Muscles: this week's counts match the workouts you did since Sunday.
2. Pick one muscle and count last week's sets in Workout detail: same number, no warm-ups.
3. Read the last line: are those the muscles you haven't trained?
4. Finish a workout: its muscles go up.
5. Mark one of its sets as a warm-up: that muscle goes down by one. Switch it back.
6. Scroll down, go to Lifts and back: same place.
