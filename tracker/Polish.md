# Polish

Open small fixes (one sitting, no design decision, a few files). Worked on only when the user asks. Statuses: Open · In progress.

| ID | Issue | Area | Status | Found | Notes |
|---|---|---|---|---|---|
| P70 | Replace the "Add a set" rows on Workout detail with a grey + beside each exercise name | Workout detail | Open | User design 2026-12-28 | Handoff in `docs/design/workout-detail-add-set-handoff.zip` (not in git). Also names the exercise in the set panel and moves the body-weight message into it. After F10, on its own branch |
| P94 | The `firestore.rules` checks are not kept in the repo | Sync | Open | F15 review | They ran from a throwaway script on Firebase's local emulator (refuses a lower format, allows same and higher, refuses other users); keep a repeatable test |
| P102 | Finding a muscle in the exercise picker means scrolling a long row of pills | Exercise picker | Open | User design 2026-12-28 | See P102 below |
| P104 | A workout left 12 hours with no sets closes its page and an open note's text with it, without a word | Notes | Open | F13 review | `checkStale` in `WorkoutViewModel` calls `leave` while the note dialog is up |
| P112 | Past 1,500 kg or lb the chart's guide lines bunch low | Lift page | Open | F16 review | `guideSteps` in `domain/LiftChart.kt` stops at 500, as the spec says |
| P118 | On a 320 dp wide screen "Quadriceps" or "Hamstrings" may break mid-word in the Muscles row | History | Open | F18 review | Not checked; `MuscleRow` in `MuscleRows.kt` |
| P122 | The body-weight wording of the heavier hint was never seen on screen | Workout | Open | F17 review | `heavier_hint_body` in `strings.xml`; it probably wraps |
| P135 | "Counts body weight" is still decided in two places | Code | Open | Polish run 2 review | `(sharePercent ?: 0) > 0` in `PastDraft.kt` and `shareCounts` in `WorkoutPages.kt`; keep one, in the domain |
| P136 | The plan fields are listed twice in the cloud parser | Sync | Open | Polish run 2 review | `DocumentParser.kt`; a new plan field must be added for both entities |
| P137 | `saveDragged` takes six arguments | UI | Open | Polish run 2 review | Three are lambdas over the state (`DragOrder.kt`); a small holder like `NoteEditing` would read better |
| P138 | The workout and past-workout view models each have a `Read` type and retry | Workout | Open | Polish run 2 review | Share one |
| P139 | Two more dialogs may show stale text after Android closes the app | UI | Open | Polish run 2 review | `ShareQuestion` and `BodyWeightDialog` use `rememberTextFieldState`. Not reproduced |
| P140 | `startTyping` without a unit compiles for the weight box, then crashes | UI | Open | Polish run 2 review | `unit` defaults to null in `WorkoutViewModel` and `PlaylistViewModel` |

## P102: muscle filter in a bottom sheet
Design, read-only: https://claude.ai/artifact/EaEBRoUpyD4Bi4kNKdxwSd. The user asked for several muscles at once and no **All** button (2026-12-28). On its own branch; no schema change or new library.
- **Filter button** beside the search box replaces the row of pills (`MuscleFilter` in `PickerScreen.kt`), when swapping an exercise too. White while a filter is on.
- **Sheet "Filter by muscle":** every muscle, grouped. Choose as many as you like; tap again to undo. The list shows exercises of any chosen muscle and follows each tap, so closing the sheet any way keeps the choice. The main button closes it: "Show 68 exercises" (counting the typed search too), "Show all exercises" with none chosen, "No exercise matches" at zero. **Clear** appears only while a muscle is chosen, and leaves the sheet open.
- **Groups, in this order:** Arms (triceps, biceps, forearms) · Chest and shoulders (chest, shoulders) · Back and neck (lats, middle back, lower back, traps, neck) · Core (abdominals) · Legs (quadriceps, hamstrings, glutes, calves, adductors, abductors). A test checks that every muscle in `exercises.json` is in exactly one group.
- The list keeps its order: yours, common, then A to Z.
- **While a filter is on,** each chosen muscle has a pill under the search box ("Triceps ✕"), in the sheet's order; tapping one removes that muscle. The row scrolls sideways when they don't fit. Ticked exercises stay ticked when the filter changes.
- **Create an exercise** (`OwnExerciseSheet.kt`): the same groups for "Main muscle", still one muscle only.
- After creating an exercise, a filter that would hide it is cleared, as now; one that includes its muscle stays.
- Update the picker rules in `APP_FLOW.md` ("one muscle filter at a time").
- **Swapping an exercise** (agreed 2026-12-28): the sheet opens with the swapped exercise's muscle already chosen; exercises with the same movement in their name (row, press, curl, raise, pulldown, fly) are listed first, then an "Other rows" style group from other muscles (some rows are filed under lats). No data change.
