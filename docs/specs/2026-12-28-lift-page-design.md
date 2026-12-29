# Lift page: design

Feature F16. The accepted design is in [`docs/design/lift-page/`](../design/lift-page/LIFT_PAGE.md) ("the handover": `LIFT_PAGE.md`, screenshots, mockup sources with exact values). It gives the layout, sizes, wording and chart style, which are not repeated here. **Where this spec and the handover differ, this spec wins.** The `STYLE.md` it mentions isn't in the repo: use `ui/theme` and the existing components. The online canvas (https://claude.ai/code/artifact/7ed38c2f-2a43-40d9-badb-cdade95a083f, not needed to build) also holds rejected layouts: only the `LiftTrend*`, `LiftOneSession`, `LiftPullUp`, `LiftLongName` and `LiftChartSizes` boards count.

## Goal
Tap an exercise in History → Lifts to see whether you are getting stronger at it and what to beat next: best set, estimated one-rep max, a chart of every session, the most reps at each weight, and every session, each opening its workout.

## Decisions

**Accepted by the user at kickoff**

| Decision | Rejected | Why |
|---|---|---|
| Best set = the highest estimate | The heaviest set, as in Lifts | It must match the estimate under it |
| Estimate = weight × (1 + reps ÷ 30); 1 rep is the weight itself; over 12 reps count as 12 | The bare formula | It runs too high for long sets, and adds to a single |
| "In 3 months" compares the best of two 30-day periods counted from the latest session | Counting from today | A break from training would empty it |
| A body-weight exercise switches from reps to an estimate once any set has added weight | Always reps | Reps alone hide added weight |
| Warm-ups are in no figure and no session row | Showing them in the row | The row is what counted; Workout detail shows both |

**Auto-decided**

1. Auto-decided: a change is the exact difference, then rounded. Rejected: the difference of the two rounded numbers (the rule in `APP_FLOW.md`), because the handover's own example, 50.67 to 53.33 kg, reads "Up 2.5 kg". The two can differ by one step. Low confidence.
2. Auto-decided: an exercise counts reps when no working set in its whole history has weight, whatever its share. Rejected: only when it uses body weight, because Lifts already does this and 0 kg says nothing. Lifts looks at five sessions only, so the two can still differ.
3. Auto-decided: equal estimates: the heavier set, then more reps, then the earliest. Rejected: the latest, because the date is when you first did it.
4. Auto-decided: an exercise that counts part of your body weight (push-ups, 65%) estimates with that part and takes the same part off. Rejected: the full body weight, because volume uses the share.
5. Auto-decided: sets saved with no body weight count it as 0, as volume does. Rejected: leaving them out, because a session would vanish from the chart.
6. Auto-decided: when the best set of an exercise with added weight has none itself, it reads "Body × 20". Rejected: "+0 kg × 20", because Workout detail says "Body".
7. Auto-decided: weights that read the same in the chosen unit share one row in "Best reps". Rejected: a row per saved gram, because two rows could both say "132.3 lb".
8. Auto-decided: guide lines sit on multiples of the step, so the pull-up example gets 8 and 10. Rejected: the mockup's 7 and 9, because the handover asks for round values. Steps go on to 100, 200 and 500 where 50 would give more than three lines.
9. Auto-decided: numbers beside the chart have no "+". Rejected: "+131.5", because the column is 38 dp. Low confidence.
10. Auto-decided: weeks start on Sunday, as on Home. Rejected: Monday.
11. Auto-decided: two sessions on one day share a place on the chart and a tap picks the later. Rejected: placing by time of day, because the handover places by date.
12. Auto-decided: the chart is drawn with `Canvas`, as in Lifts. Rejected: a chart library, because no new library is expected.

## Behaviour

**Opening and closing.** A row in Lifts becomes a button. The page slides over the tab bar like Workout detail. Back returns to Lifts where it was; a session opens Workout detail, and Back returns here with the scroll position and opened lists kept. Nothing is written.

**Staying current.** The page follows the database. After a set is fixed in Workout detail it shows the new figures. If the exercise has no session left (workout deleted, or its sets there all became warm-ups), the page closes too, keeping its last content while it slides away.

**Session.** A finished workout with at least one working set of the exercise, from any playlist, deleted ones included. Its value is its best estimate, or its most reps. Sessions are ordered by local date, then start, then id. Sets in a row are by set number.

**Body weight use changed.** The chart, best set, estimate and change use only sets of the latest kind: where body weight counts (share above 0) or where it doesn't, as in the last set of the latest session. A session with none of them is left out, one with both is judged on those sets, and with one session left the chart note shows. "Sessions", "Best reps at each weight" and the session count keep every set. A lift that counts reps is not filtered. The Lifts row follows the same rule over its own last five sessions (value, line and change); with one of them left it shows no change, not "First session". With one session left but more done, the chart note reads "The chart starts after your second session with this body weight setting." This replaces the last two sentences on the lift page in the [own exercise edit design](2026-12-28-own-exercise-edit-design.md).

**Numbers**
- Estimates are whole grams, unrounded otherwise. With part = body weight × share: (part + weight) × factor − part.
- Shown estimates and changes: nearest 0.5 kg or 1 lb, half up; a change rounds its size, then takes its direction. Set weights keep the app's normal format.
- An estimate on body weight has a "+": "+31.5 kg". A change never does. The sign and "Body" come from the share saved with that set.

**Heading.** L is the latest session's date.
- Now: the best value from L−29 to L. Before: the best from L−119 to L−90, else the value of the last session before L−119. Heading "… in 3 months".
- With no session on or before L−90: latest against first session, "… since October", or "… since 16 Dec" when both are in one calendar month. The year is added when it isn't this year.
- "No change" once the rounded change is 0.

**Chart points.** 2 to 60 sessions: each one. More: the best session of each week, or of each month if first to latest touches more than 60 weeks. A combined point is a real session at its own date. If everything falls on one day, points are spread evenly.

**Chart height.** Best on top, drawn from exact values. Guide lines: the smallest step of 1, 2, 5, 10, 20, 50, 100, 200, 500 in the shown unit that gives at most three multiples from the lowest value up to 20 dp under the Best line. If step 1 gives none, one line at the whole number below the lowest value, which becomes the bottom. All equal: a level line on Best, no guides.

**Chart months.** The first month, then every 1, 2, 3, 4, 6, 12, 24… months, the smallest that gives at most four labels. The first starts at the first point; the others are centred on the 1st of their month and kept inside the plot. A label that would touch the one before is left out; if fewer than two remain, or it is all one month, label the first and last dates (one label if they are the same day).

**Selecting.** As in the handover. A tap on the page outside the chart and the buttons clears it. The selection belongs to a session, so it clears if that session goes. Body-weight caption: "Sat 17 Oct: +10 kg × 8, estimate +31.5 kg", or "Body × 12, estimate +28 kg".

**Loading and failure.** Loading: the back button only. Failure: "Couldn't load your workouts." with **Try again**.

**Accessibility.** As in the handover. With nothing selected the chart stands on the latest point. A session's action is labelled "Open workout".

## Out of scope
Editing, goals, sharing, a time range, warm-ups, exercise notes, opening this page from anywhere but Lifts, changes to what Lifts shows, any schema or cloud change, larger text.

## Named risks

| Risk | Caught by |
|---|---|
| R1 A wrong estimate or best set misleads training | Tests with the handover's six examples, ties, share 65 and 100, body weight 0 |
| R2 Warm-ups or an unfinished workout slip in | `WarmUpsDontCountTest` with the new read; database tests |
| R3 The heading compares the wrong days | Tests at days 29, 30, 89, 90, 119 and 120, gaps, and across a year |
| R4 The chart divides by zero or draws off its area: equal values, one day, tiny range, one combined point | Tests of the scale, places and labels; trial step 3 |
| R5 Dragging on the chart blocks scrolling, or the back swipe | Horizontal drags only; emulator walk; trial step 3 |
| R6 The page sticks open, empty, or closes twice when its last session goes | View model test; closing goes through `goBackFrom`, only while on top; trial step 6 |
| R7 Scroll position or opened lists are lost on return | Emulator walk; trial step 5 |
| R8 Slow with years of sessions | Lazy list; one query on the indexed `exerciseId`; walk with 200 sessions |

## Trial checklist
1. History → Lifts → a lift you know: best set, estimate and heading agree with what you remember.
2. Compare its latest sessions with Workout detail: same sets, no warm-ups.
3. Tap and drag along the chart, then scroll the page starting on the chart.
4. Open an exercise done once, and a body-weight one.
5. Show all sessions, scroll down, open one, go back: same place.
6. Fix a set there and come back: the figures follow.
7. Switch to lbs in Settings and look again, then switch back.
