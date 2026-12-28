# Features

Open features, one row each, in build order. Design lives in the linked spec, the build steps in the linked plan. Status: Idea · Designing · Planned · Building · Blocked · Later.

| ID | Feature | Status | Spec | Plan | Next step |
|---|---|---|---|---|---|
| F15 | Warm-up sets | Building | [Spec](../docs/specs/2026-12-28-warm-up-sets-design.md) | [Plan](../docs/plans/2026-12-28-warm-up-sets.md) | Your call: try it (trial checklist in the spec), then `/freya:review-ship F15`; reviewed at 1aeaa43; draft [PR #17](https://github.com/coleridge113/WorkoutJournal/pull/17) |
| F19 | Add a workout to a past day | Idea | – | – | `/freya:plan-feature F19` |
| F13 | Notes on exercises and workouts | Idea | – | – | `/freya:plan-feature F13` |
| F14 | Edit or delete your own exercises | Idea | – | – | `/freya:plan-feature F14` |
| F16 | Lift page | Idea | – | – | `/freya:plan-feature F16` |
| F17 | "Time to go heavier" hint | Idea | – | – | After F15: `/freya:plan-feature F17` |
| F18 | Weekly sets per muscle | Idea | – | – | After F15: `/freya:plan-feature F18` |

## F13 seed notes
Agreed 2026-12-28: both kinds, as one feature.
- **Exercise note:** a reminder that stays until changed ("seat at 4"). Belongs to the exercise, so it is the same in every playlist. Shows during a workout, and in the playlist's exercise panel.
- **Workout note:** about one day ("slept badly"). Written on Finish; shown and edited on Workout detail.
- Proposed, not yet agreed: optional plain text; about 200 characters for an exercise, more for a workout; long notes cut to two lines until tapped; a small mark in History on workouts with a note; no mockup, built from existing parts.
- Needs a Room version with a migration and its test, and both notes in the cloud copy, built-in exercises included.
- The cloud copy holds only a share for a built-in exercise (`BuiltInShare`); a note needs that widened, and a choice on whether the newer copy wins the whole item.

## F14 seed notes
Picked 2026-12-28. Today an exercise you create can't be renamed or deleted, so a typo stays. Built-in exercises are out of scope.
- To settle: what can be edited (name, main muscle, whether it uses body weight); whether a rename also shows in past workouts; what deleting does to playlists and an unfinished workout that hold it; whether a deleted name can be reused.
- Past sets must stay, with their volume and level. Deleting probably hides the exercise, as deleting a playlist does. The change must reach the cloud copy.
- In a merge only a deleted workout stays deleted; for anything else the newer edit wins, so a stale phone can bring a hidden exercise back. Settle whether that is all right.

## F16 seed notes
Picked 2026-12-28. Tap an exercise in History → Lifts for its full history, best set, best reps at each weight and estimated one-rep max. Lifts shows only the last five sessions today.
- **Design accepted 2026-12-28** ("Layout 1, Trend first"), read-only: https://claude.ai/code/artifact/7ed38c2f-2a43-40d9-badb-cdade95a083f.
  - **Handover:** `LIFT_PAGE.md` in `docs/design/lift-page-handoff.zip` (not in git), with screenshots, exact sizes, wording, chart rules, example estimates and a done-when list. It decides behavior and wording, the design decides looks. Read it before planning.
  - Use `LiftTrend`, `LiftTrendFull`, `LiftOneSession`, `LiftPullUp`, `LiftLongName`, `LiftChartSizes`. Rejected: `LiftRecords`, `LiftRecordsFull`. The canvas holds other features and rejected options too.
- To confirm with the user (the handover's own list):
  - "Best set" is the one with the highest estimated one-rep max, so it can differ from the heaviest set in Lifts.
  - The estimate is weight × (1 + reps ÷ 30); one rep counts as the weight itself, more than 12 reps count as 12.
  - "In 3 months" compares the best of two 30-day periods, counted from the latest session.
  - A body-weight exercise switches from reps to an estimate once any set has added weight.
- Opens from Lifts only; a session opens its Workout detail.
- Probably no schema change. Warm-ups (F15) came after the design: they stay out of every figure, and whether a session's row shows them is to settle.

## F17 seed notes
Picked 2026-12-28. When last time went well enough, suggest the next weight up. Pre-fill repeats last time's weight, so nothing nudges progress.
- A suggestion to tap, never an automatic change.
- To settle: hitting every planned rep, or a rep range such as 8 to 12 (which the plan can't hold today, so it needs a schema change); the step per exercise and unit; body-weight exercises; what a missed session does.
- After F15, so a warm-up never counts as last time's set.

## F18 seed notes
Picked 2026-12-28. Sets per main muscle for each week, to show what is being neglected.
- To settle: where it lives (History is the likely place); how many weeks; whether it shows a target or only counts. Weeks start on Sunday, as on Home. Orange is only for volume, so the bars need another color.
- Exercises have one main muscle, so a bench press counts for chest and not triceps; say so or accept it. Probably no schema change. Warm-ups (F15) don't count.

## F19 seed notes
Asked for 2026-12-28: add a whole workout you did but forgot to log, such as yesterday's. F11 only adds a set to a workout that exists.
- **Design accepted 2026-12-28**, read-only: https://claude.ai/code/artifact/7ed38c2f-2a43-40d9-badb-cdade95a083f.
  - **Handover:** `PAST_WORKOUT.md` in `docs/design/past-workout-handoff.zip` (not in git), with screenshots, exact sizes, wording, a worked example and a done-when list. It decides behavior and wording, the design decides looks. Read it before planning.
  - **The user's kickoff answers (`tracker/HANDOVER.md`, F19) win over it.** They differ once: changing a number unticks the exercise; the handover leaves it ticked.
  - Warm-ups (F15) came after it: fill in working sets only.
  - Use `PastHome`, `PastChoose`, `PastTicks`, `PastTicksFull`, `PastSet`, `PastFirst`, `PastLeave`, `PastHomeLogged`. Rejected: `PastRows`, `PastRowsFull`. The canvas holds other features and rejected options too.
  - **Way in:** a past rest day's line on Home gets **Add a workout**; a day with a workout gets a grey + instead. Then "Which playlist?", with when each was last done. The mockup's Home is older than the app (no month arrows or gear): change only the day line.
  - **Filling in:** a card per exercise, sets as buttons, filled in from the last time. Each exercise is ticked when its numbers are right; **Save workout** waits until all are, and says how many are left. A menu on each card adds a set or removes the exercise; **Add an exercise** at the end.
  - **First time:** weights are blank and must be filled in first. Filling one also fills the blank ones after it.
  - **Body weight that day** can be changed on the card of a body-weight exercise. Leaving with changes asks "Leave without saving?".
- Rating, rotation, how far back, an unfinished workout, body weight and a day with two workouts are settled in the kickoff answers. Past days only, so not today.
- Workouts are ordered by start time and sets carry a logged time. The handover proposes 12:00 noon, or after the day's other workouts. Probably no schema change; it must reach the cloud copy.
