# Features

Open features, one row each, in build order. Design lives in the linked spec, the build steps in the linked plan. Status: Idea · Designing · Planned · Building · Blocked · Later.

| ID | Feature | Status | Spec | Plan | Next step |
|---|---|---|---|---|---|
| F14 | Edit or delete your own exercises | Idea | – | – | `/freya:plan-feature F14` |
| F16 | Lift page | Building | [spec](../docs/specs/2026-12-28-lift-page-design.md) | [plan](../docs/plans/2026-12-28-lift-page.md) | Your call: try it (trial checklist in the spec), then `/freya:review-ship F16`; reviewed at e81cdf7; draft [PR #21](https://github.com/coleridge113/WorkoutJournal/pull/21) |
| F17 | "Time to go heavier" hint | Idea | – | – | `/freya:plan-feature F17` |
| F18 | Weekly sets per muscle | Idea | – | – | `/freya:plan-feature F18` |
| F20 | Mixed kg and lb weights | Idea | – | – | `/freya:plan-feature F20` |

## F14 seed notes
Picked 2026-12-28. Today an exercise you create can't be renamed or deleted, so a typo stays. Built-in exercises are out of scope.
- To settle: what can be edited (name, main muscle, whether it uses body weight); whether a rename also shows in past workouts; what deleting does to playlists and an unfinished workout that hold it; whether a deleted name can be reused.
- Past sets must stay, with their volume and level. Deleting probably hides the exercise, as deleting a playlist does. The change must reach the cloud copy.
- In a merge only a deleted workout stays deleted; for anything else the newer edit wins, so a stale phone can bring a hidden exercise back. Settle whether that is all right.

## F17 seed notes
Picked 2026-12-28. When last time went well enough, suggest the next weight up. Pre-fill repeats last time's weight, so nothing nudges progress.
- A suggestion to tap, never an automatic change.
- To settle: hitting every planned rep, or a rep range such as 8 to 12 (which the plan can't hold today, so it needs a schema change); the step per exercise and unit; body-weight exercises; what a missed session does.
- After F15, so a warm-up never counts as last time's set.

## F18 seed notes
Picked 2026-12-28. Sets per main muscle for each week, to show what is being neglected.
- To settle: where it lives (History is the likely place); how many weeks; whether it shows a target or only counts. Weeks start on Sunday, as on Home. Orange is only for volume, so the bars need another color.
- Exercises have one main muscle, so a bench press counts for chest and not triceps; say so or accept it. Probably no schema change. Warm-ups (F15) don't count.

## F20 seed notes
Agreed 2026-12-28: the user has had to mix kg and lb plates.
- **Both:** a set can mix units, and an exercise can have its own unit (a machine or rack marked only in lb), which it shows and steps in whatever the app setting.
- The user types the total of each unit (both sides added up). No plate calculator or bar weight. Each box steps on its own (2.5 kg, 5 lb).
- A mixed weight on an exercise with its own unit shows in that unit; otherwise in the app's.
- Proposed, not objected to: a small mark on a mixed weight, the breakdown on tapping the set, both parts saved as numbers (the total stays in grams) and filled in again for the next set and workout.
- Needs a database version with a tested migration, a newer cloud format and a rules check.
