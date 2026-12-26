# Features

Open features, one row each, in build order. Design lives in the linked spec, the build steps in the linked plan. Status: Idea · Designing · Planned · Building · Blocked · Later.

| ID | Feature | Status | Spec | Plan | Next step |
|---|---|---|---|---|---|
| F01 | Clean slate: old code, dependencies, theme, tab shell | Building | [spec](../docs/specs/2026-12-26-clean-slate-design.md) | [plan](../docs/plans/2026-12-26-clean-slate.md) | Your call: try it (trial checklist in the spec), then `/freya:review-ship` |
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
| F12 | Splash screen: logo, name and plate animation | Idea | – | – | `/freya:plan-feature F12` after F01 |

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
- Decide how the rest timer behaves with the screen off (notification or not).

### F10 seed notes
- Signing in with local data must upload or merge it, never delete it. Decide merge rules here.
- Never await a Firestore write: it hangs offline (budget app gotcha).
- Touches auth and sync, so it gets its own review.

### F12 seed notes
- The handoff is `docs/SPLASH_SCREEN.md` and `docs/splash-screen-handoff.zip` (logo, screenshot, mockup); neither is committed yet. Its **[Proposed]** rules need confirming.
- F01 leaves the system splash black with the old template launcher icon; F12 wants that icon transparent on Android 12+.
- The handoff doesn't cover a new launcher icon.
