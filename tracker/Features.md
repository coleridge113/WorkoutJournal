# Features

Open features, one row each, in build order. Design lives in the linked spec, the build steps in the linked plan. Status: Idea · Designing · Planned · Building · Blocked · Later.

| ID | Feature | Status | Spec | Plan | Next step |
|---|---|---|---|---|---|
| F07 | Edit rotation | Building | [spec](../docs/specs/2026-12-27-edit-rotation-design.md) | [plan](../docs/plans/2026-12-27-edit-rotation.md) | Your call: try it (trial checklist in the spec), then `/freya:review-ship` |
| F08 | History: workouts and lifts | Idea | – | – | `/freya:plan-feature F08` after F06 |
| F09 | Settings: kg/lbs, body weight | Idea | – | – | `/freya:plan-feature F09` after F06 |
| F10 | Sign-in and cloud sync | Idea | – | – | User creates a Firebase project, then `/freya:plan-feature F10` |
| F11 | Workout detail, fixing mistakes, past months | Idea | – | – | `/freya:plan-feature F11` after F08 |

### F10 seed notes
- Signing in with local data must upload or merge it, never delete it. Decide merge rules here.
- Never await a Firestore write: it hangs offline (budget app gotcha).
- Touches auth and sync, so it gets its own review.
