# Polish

Open small fixes (one sitting, no design decision, a few files). Worked on only when the user asks. Statuses: Open · In progress.

| ID | Issue | Area | Status | Found | Notes |
|---|---|---|---|---|---|
| P59 | The reps and sets boxes pass a unit they never use | UI | Open | F09 review | Left over from the polish run: `startTyping`, `typed` and `correctionTyped` in the ViewModels require a unit |
| P70 | Replace the "Add a set" rows on Workout detail with a grey + beside each exercise name | Workout detail | Open | User design 2026-12-28 | Handoff in `docs/design/workout-detail-add-set-handoff.zip` (not in git). Also names the exercise in the set panel and moves the body-weight message into it. After F10, on its own branch |
| P72 | The cloud parser can't read a new field as optional | Sync | In progress | F10 review | Add an "absent means default" reader, with a test for unknown fields inside `sets[]`. Needed by F13 and F15. F15 should raise `DOCUMENT_FORMAT`. In the F15 plan |
| P76 | An older app can write over a newer-format cloud document and drop its new fields | Sync | In progress | Simplify pass | `firestore.rules`: refuse an update whose `format` is lower than the stored one. Before the first `DOCUMENT_FORMAT` raise (F15). The user pastes the rules into both Firebase projects. In the F15 plan |
| P77 | A new database column can be left out of sync and nothing fails | Sync | In progress | Simplify pass | Test that fills every entity property with a non-default value and round-trips `toDocument` and `parse`. Plan fields are also written out twice each in `CloudDocument.kt` and `DocumentParser.kt`; share them. Before F13 and F15. In the F15 plan |
| P88 | The cloud reader builds playlist and workout items in two places | Sync | Open | Polish run review | `DocumentReader.items()` repeats the `item(...)` helpers that `read()` uses; one builder for each |
| P89 | No test that a merge ending the open workout stops its rest | Tests | Open | Polish run review | Deleting `timer.watch(...)` in `di/AppModule.kt` leaves the suite green; test it with a real database |
| P90 | The rotation and playlist pages still repeat the reorder save and its failure handling | UI | Open | Polish run review | `saveOrder` in `RotationViewModel` and `PlaylistViewModel`; move it next to `DragOrder` |
| P91 | `DragOrder` has no direct tests | Tests | Open | Polish run review | `hasNewer` and `caughtUp` are covered only through the ViewModels |
| P92 | The shared `GAP` in `MonthHeatmap.kt` has a vague name | UI | Open | Polish run review | It is package-wide now |
