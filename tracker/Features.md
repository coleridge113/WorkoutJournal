# Features

Open features, one row each, in build order. Design lives in the linked spec, the build steps in the linked plan. Status: Idea · Designing · Planned · Building · Blocked · Later.

| ID | Feature | Status | Spec | Plan | Next step |
|---|---|---|---|---|---|
| F02 | Data and rules: database, volume, heat levels, rotation | Building | [spec](../docs/specs/2026-12-26-data-and-rules-design.md) | [plan](../docs/plans/2026-12-26-data-and-rules.md) | Your call: try it (trial checklist in the spec), then `/freya:review-ship` |
| F03 | Playlists: first launch, create, edit, exercise picker | Idea | – | – | `/freya:plan-feature F03` after F02 |
| F04 | Workout logging | Idea | – | – | `/freya:plan-feature F04` after F03 |
| F05 | Finish screen | Idea | – | – | `/freya:plan-feature F05` after F04 |
| F06 | Home and heatmap | Idea | – | – | `/freya:plan-feature F06` after F05 |
| F07 | Edit rotation | Idea | – | – | `/freya:plan-feature F07` after F06 |
| F08 | History: workouts and lifts | Idea | – | – | `/freya:plan-feature F08` after F06 |
| F09 | Settings: kg/lbs, body weight | Idea | – | – | `/freya:plan-feature F09` after F06 |
| F10 | Sign-in and cloud sync | Idea | – | – | User creates a Firebase project, then `/freya:plan-feature F10` |
| F11 | Workout detail, fixing mistakes, past months | Idea | – | – | `/freya:plan-feature F11` after F08 |

### F03 seed notes
- When a body-weight exercise with an unknown share is first added, ask for the share.
- Several screens aren't designed; see "Still to design" in `APP_FLOW.md`.

### F04 seed notes
- Decide what the user sees when they start a workout while another is unfinished; F02 returns the open one.
- Ask for body weight the first time an exercise needs it.
- If a workout was left unfinished, the splash opens it instead of Home (from the F12 handoff).
- Decide how the rest timer behaves with the screen off (notification or not).

### F06 seed notes
- The splash must stay until Home's data is ready, as well as its minimum time (from the F12 handoff). Decide what to show if loading fails.

### F10 seed notes
- Signing in with local data must upload or merge it, never delete it. Decide merge rules here.
- Never await a Firestore write: it hangs offline (budget app gotcha).
- Touches auth and sync, so it gets its own review.
