# Features

Open features, one row each, in build order. Design lives in the linked spec, the build steps in the linked plan. Status: Idea · Designing · Planned · Building · Blocked · Later.

| ID | Feature | Status | Spec | Plan | Next step |
|---|---|---|---|---|---|
| F01 | Clean slate: old code, dependencies, theme, tab shell | Building | [spec](../docs/specs/2026-12-26-clean-slate-design.md) | [plan](../docs/plans/2026-12-26-clean-slate.md) | Trial passed. `/freya:review-ship` |
| F02 | Data and rules: database, volume, heat levels, rotation | Idea | – | – | `/freya:plan-feature F02` after F01 |
| F03 | Playlists: first launch, create, edit, exercise picker | Idea | – | – | `/freya:plan-feature F03` after F02 |
| F04 | Workout logging | Idea | – | – | `/freya:plan-feature F04` after F03 |
| F05 | Finish screen | Idea | – | – | `/freya:plan-feature F05` after F04 |
| F06 | Home and heatmap | Idea | – | – | `/freya:plan-feature F06` after F05 |
| F07 | Edit rotation | Idea | – | – | `/freya:plan-feature F07` after F06 |
| F08 | History: workouts and lifts | Idea | – | – | `/freya:plan-feature F08` after F06 |
| F09 | Settings: kg/lbs, body weight | Idea | – | – | `/freya:plan-feature F09` after F06 |
| F10 | Sign-in and cloud sync | Idea | – | – | User creates a Firebase project, then `/freya:plan-feature F10` |
| F11 | Workout detail, fixing mistakes, past months | Idea | – | – | `/freya:plan-feature F11` after F08 |
| F12 | Splash screen and launcher icon | Planned | [spec](../docs/specs/2026-12-26-splash-screen-design.md) | [plan](../docs/plans/2026-12-26-splash-screen.md) | After F01's review: build on Sonnet, `/freya:build-plan` |

### F02 seed notes
- Add Room 3 with KSP and the bundled SQLite driver, Koin with its graph test, coroutines-test and Room testing. Versions: see the F01 result in `Spec.md` section 4.
- Turn the examples at the end of `APP_FLOW.md` into tests first.
- Compare the rounded percent with the cut-offs, as `APP_FLOW.md` says; the Workout mockup compares unrounded volume.
- Settings live in Room, not DataStore, so there is one store to back up.
- Touches data, so it gets its own review.

### F03 seed notes
- Several screens aren't designed; see "Still to design" in `APP_FLOW.md`.

### F04 seed notes
- Ask for body weight the first time an exercise needs it.
- If a workout was left unfinished, the splash opens it instead of Home (from the F12 handoff).
- Decide how the rest timer behaves with the screen off (notification or not).

### F06 seed notes
- The splash must stay until Home's data is ready, as well as its minimum time (from the F12 handoff). Decide what to show if loading fails.

### F10 seed notes
- Signing in with local data must upload or merge it, never delete it. Decide merge rules here.
- Never await a Firestore write: it hangs offline (budget app gotcha).
- Touches auth and sync, so it gets its own review.
