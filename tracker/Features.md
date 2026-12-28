# Features

Open features, one row each, in build order. Design lives in the linked spec, the build steps in the linked plan. Status: Idea · Designing · Planned · Building · Blocked · Later.

| ID | Feature | Status | Spec | Plan | Next step |
|---|---|---|---|---|---|
| F15 | Warm-up sets | Idea | – | – | Next: `/freya:plan-feature F15` |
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

## F15 seed notes
Picked 2026-12-28. Mark a set as a warm-up, so it doesn't count toward volume, the usual, the best or pre-fill. Today a logged warm-up inflates the day's color, and as set 1 it becomes next time's starting weight.
- To settle: how a set is marked without adding a tap to normal sets; numbering (warm-ups apart from set 1, 2, 3); whether they start the rest timer; whether a playlist can plan them; whether a finished workout's set can be marked later, which rates that workout again; whether a workout of warm-ups only can be finished.
- Leave them out of Lifts and Finish's "since last" too. Past sets stay as normal sets.
- Needs a Room version with a migration and its test, and the mark in the cloud copy.
- Plan P72, P76 and P77 (`tracker/Polish.md`) as part of F15: the parser reads a new field as optional, rules stop an older app overwriting newer documents, and a test catches a column left out of sync. P76 needs the user to paste the rules into both Firebase projects.
- First in line because the user logs warm-ups today, and each one raises the usual.

## F16 seed notes
Picked 2026-12-28. Tap an exercise in History → Lifts for its full history, best set, best reps at each weight and estimated one-rep max. Lifts shows only the last five sessions today.
- To settle: the one-rep max formula, and up to how many reps it is shown; what body-weight exercises show; whether a session opens its workout; whether the page also opens from a workout or a playlist.
- Probably no schema change. Warm-ups (F15) stay out of every figure.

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
- Proposed, not yet agreed:
  - **Way in:** tap a past day on Home's heatmap, then **Add a workout**, so the day is already chosen. Then pick the playlist.
  - **Filling in:** one page with the playlist's exercises, sets filled in from the last workout of it before that day, else the plan. Fix the numbers, remove what you didn't do, **Save**. No rest timer; nothing is saved before **Save**.
  - **Rating:** against earlier workouts only; later ones keep their color and usual, as with a fix in F11.
  - **Rotation:** moves on only if the playlist is next and no finished workout is later than the added one.
- To settle: how far back; a day that already has a workout; an exercise outside the playlist; which body weight counts (today's may be wrong for an old day); what leaving a half-filled page does; whether it can be added while another workout is unfinished.
- Workouts are ordered by start time and sets carry a logged time, so an added one needs a made-up time on that day. Probably no schema change; it must reach the cloud copy.
