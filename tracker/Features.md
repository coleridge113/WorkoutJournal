# Features

Open features, one row each, in build order. Design lives in the linked spec, the build steps in the linked plan. Status: Idea · Designing · Planned · Building · Blocked · Later.

| ID | Feature | Status | Spec | Plan | Next step |
|---|---|---|---|---|---|
| F03 | Playlists: first launch, create, edit, exercise picker | Planned | [spec](../docs/specs/2026-12-26-playlists-design.md) | [plan](../docs/plans/2026-12-26-playlists.md) | User approves the plan, then build on Sonnet: `/freya:build-plan` |
| F04 | Workout logging | Idea | – | – | `/freya:plan-feature F04` after F03 |
| F05 | Finish screen | Idea | – | – | `/freya:plan-feature F05` after F04 |
| F06 | Home and heatmap | Idea | – | – | `/freya:plan-feature F06` after F05 |
| F07 | Edit rotation | Idea | – | – | `/freya:plan-feature F07` after F06 |
| F08 | History: workouts and lifts | Idea | – | – | `/freya:plan-feature F08` after F06 |
| F09 | Settings: kg/lbs, body weight | Idea | – | – | `/freya:plan-feature F09` after F06 |
| F10 | Sign-in and cloud sync | Idea | – | – | User creates a Firebase project, then `/freya:plan-feature F10` |
| F11 | Workout detail, fixing mistakes, past months | Idea | – | – | `/freya:plan-feature F11` after F08 |

### F04 seed notes
- Decide what the user sees when they start a workout while another is unfinished; F02 returns the open one.
- Ask for body weight the first time an exercise needs it.
- If a workout was left unfinished, the splash opens it instead of Home (from the F12 handoff).
- Decide how the rest timer behaves with the screen off (notification or not).
- Left out of F03: Start buttons on the Playlists tab and playlist page, and rest time per exercise.
- Decide what happens when starting an empty playlist, and when deleting a playlist whose workout is unfinished.

### F05 seed notes
- Left out of F03: recent sessions, last volume, usual and best on the Playlists tab and playlist page.

### F06 seed notes
- The splash must stay until Home's data is ready, as well as its minimum time (from the F12 handoff). Decide what to show if loading fails.

### F07 seed notes
- Add "Edit" to the rotation card; F03 left it out.

### F10 seed notes
- Signing in with local data must upload or merge it, never delete it. Decide merge rules here.
- Never await a Firestore write: it hangs offline (budget app gotcha).
- Touches auth and sync, so it gets its own review.
