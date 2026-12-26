# Features

Open features, one row each, in build order. Design lives in the linked spec, the build steps in the linked plan. Status: Idea · Designing · Planned · Building · Blocked · Later.

| ID | Feature | Status | Spec | Plan | Next step |
|---|---|---|---|---|---|
| F01 | Clean slate: old code, dependencies, theme, tab shell | Idea | – | – | `/freya:plan-feature F01` |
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

### F01 seed notes
- Drop Retrofit, Gson converter, OkHttp, Paging, DataStore, extended icons, adaptive navigation, serialization JSON.
- Keep Compose, Material 3, Lifecycle, Navigation 3, Koin, Coroutines, serialization core. Move to the newest stable versions that build together (Navigation 3 was 1.2.2, Room 3 was 3.0.3 on 2026-12-26).
- Replace Room 2.8 with Room 3 plus an SQLite driver (bundled or framework: decide in the plan; Room 3 won't build a database without one).
- Add Spotless with ktlint (copy the rules from the budget app's `build.gradle.kts`), coroutines-test, Turbine, Room testing, bundled Archivo font, `.freya/pre-commit`.
- Firebase and Credential Manager wait for F10.
- KSP is pinned to 2.0.21-1.0.28 against Kotlin 2.4.10. It builds only because no Room database is declared, so nothing has tested it.

### F02 seed notes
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
