# Progress

What each session did, newest first. Keep 50 rows; older ones go to Progress-archive.md.

| Date | Task | What happened |
|---|---|---|
| 2026-12-26 | F02 build | All 5 tasks done; all four checks pass, 69 tests. Task reviews found: 9 body-weight moves filed under equipment counted as 0 kg (now unknown; 103 unknown in all), and no test for the saved usual. Both fixed. Settings use insert-or-replace because `@Upsert` can't run in local tests. On `Workout_Test`: installed over `main`, 657 exercises loaded, three tabs unchanged, no crash. Cold start median 1036 ms vs 990 on `main` (21 runs each, runs spread 816 to 1676). Local only, not pushed. Not tested: a real phone, saving a workout on a device (no screen does it yet), Android 8 to 11. |
| 2026-12-26 | F02 plan | Spec and plan written, 5 tasks. Rest days left the rotation, and an out-of-order workout no longer moves it; both change the approved flow. Exercise list from free-exercise-db (public domain) over a live API or wger (share-alike). Database tests without an emulator are unproven; the build tries that first. Nothing built. |
| 2026-12-26 | F12 review and ship | No blockers, nothing to fix; 2 nits. User reported the manual checks done. 10 tests pass, none cover the splash. P03 to P05 filed. PR #2 open. Not tested: TalkBack, Android 8 to 11, light status bar icons on Android 12 and 12L. |
| 2026-12-26 | F12 build | All 3 tasks done; format, lint, build pass, 10 tests. Added beyond the plan: on Android 12+ the system splash is removed at once, because its fade hid the start of the animation. Local only, not pushed. Checked on `Workout_Test` only: cold start, restore, fresh start, animations off and 5×, largest text, 320 dp and tablet, back, themed icon. Not tested: a real phone, TalkBack, Android 8 to 11. |
| 2026-12-26 | F12 plan | Spec and plan approved. The launcher icon was added to the feature; it uses the full logo, over a bigger version without the small plates. Waiting for data moved to F06, opening an unfinished workout to F04. Nothing built. |
| 2026-12-26 | F01 review and ship | No blockers. The tab pill now animates like the budget app's, and the page fade dropped from 700 to 250 ms to match. 10 tests pass. The animation was checked after the merge on the new `Workout_Test` emulator, including quick taps. Not tested: TalkBack. |
| 2026-12-26 | F01 build | All 6 tasks done; format, lint, build pass, 10 tests. `compileSdk` 37.1 (Compose BOM needs it). Checked on the API 36 emulator only. Phone trial passed; TalkBack not tried. Splash screen filed as F12. |
| 2026-12-26 | F01 plan | Spec and plan approved. AGP 9.4.1 chosen over 9.5.3 because Kotlin 2.5.0 supports up to 9.4.1. Unused libraries wait for the feature that needs them; Room 3 is only tried with a throwaway database. Nothing built. |
| 2026-12-26 | Setup | Tracker started; state as of 2026-12-26. Rebuilding from scratch from the Claude Design handoff. |
