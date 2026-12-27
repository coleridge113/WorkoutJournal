# Features

Open features, one row each, in build order. Design lives in the linked spec, the build steps in the linked plan. Status: Idea · Designing · Planned · Building · Blocked · Later.

| ID | Feature | Status | Spec | Plan | Next step |
|---|---|---|---|---|---|
| F09 | Settings: kg/lbs, body weight, default rest | Building | [spec](../docs/specs/2026-12-27-settings-design.md) | [plan](../docs/plans/2026-12-27-settings.md) | Your call: try it (trial checklist in the spec), then `/freya:review-ship F09`; reviewed at 848088d; [draft PR #13](https://github.com/coleridge113/WorkoutJournal/pull/13) |
| F10 | Sign-in and cloud sync | Idea | – | – | `/freya:plan-feature F10` after F09 and F11 are merged |
| F11 | Workout detail, fixing mistakes, past months | Building | [spec](../docs/specs/2026-12-27-workout-detail-design.md) | [plan](../docs/plans/2026-12-27-workout-detail.md) | Your call: try it (trial checklist in the spec), then `/freya:review-ship F11`; reviewed at 1ce4ee7; [draft PR #14](https://github.com/coleridge113/WorkoutJournal/pull/14) |

### F10 seed notes
- Signing in with local data must upload or merge it, never delete it. Decide merge rules here.
- Never await a Firestore write: it hangs offline (budget app gotcha).
- Touches auth and sync, so it gets its own review.
