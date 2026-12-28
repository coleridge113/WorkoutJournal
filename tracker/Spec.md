# Spec

## 1. What it is and current state
A personal weightlifting log: pick a playlist, log sets, and see each day's effort on a heatmap. Behavior and look: `docs/design/`.

Current state (2026-12-26): F01 is built, tried on a phone and reviewed; merged in PR #1. F12 added the splash screen and launcher icon (merged in PR #2). F02 added the database, the built-in exercise list and the training rules; no screen uses them yet, so the three tabs are still empty. The old attempt is gone.

## 2. Goal
Log a set in one tap, and see at a glance how heavy each training day was compared with your usual.

## 3. Architecture
See `CLAUDE.md`. Decided 2026-12-26:

| Choice | Rejected | Why |
|---|---|---|
| Koin | Hilt (Google's recommendation) | Already used in the budget app; a graph test covers its runtime errors |
| Room 3 | Room 2.8 | Avoids a package-wide migration later |
| Use cases for shared or complex rules only | One class per action | Mostly pass-through code at this size |
| One module | Several modules | Solo project of modest size |

## 4. Project-wide facts
- Repo: `coleridge113/WorkoutJournal`, default branch `main`.
- Minimum Android version moves from 7 (API 24) to 8 (API 26) in F01: Archivo's wide style and `java.time` need it.
- Cloud sync is offline first and for one phone at a time: Room first, with an upload mark saved alongside each change, then an un-awaited Firestore write; Firestore is read at sign-in. See the [cloud sync design](../docs/specs/2026-12-28-cloud-sync-design.md). Don't copy the budget app's sign-in, which replaces local data with the cloud copy and so deletes a guest's data.
- Firebase: the user created two projects on 2026-12-27. Dev `workoutjournaldev` is for debug builds (`app/src/debug/google-services.json`); `workoutjournal-e55c0` holds the real data and is for release builds (`app/src/release/google-services.json`). Both files are gitignored; never open them.
- Firebase setup as the user reports it (no build has tried any of it): Firestore in `asia-southeast1`, Google sign-in and Email/Password on, the debug SHA-1 in Dev and the release SHA-1 in the real project. Firebase Auth, Firestore and Google sign-in are approved as libraries for F10. The user will sign a test Google account in on the emulator during F10.
- F01 versions (2026-12-26), built together: Kotlin 2.5.0, AGP 9.4.1, Gradle 9.6.0, Compose BOM 2026.12.00 (needs `compileSdk` 37.1), Navigation 3 1.2.2, lifecycle 2.11.1, serialization 1.13.0.
- Proven with a throwaway database, then removed (F02 adds them): KSP 2.3.16, `androidx.room3` 3.0.3, `androidx.sqlite:sqlite-bundled` 2.7.1. A row was written and read back on the API 36 emulator.
- Bundled SQLite and Room add 5.2 MB to the debug APK (13.2 to 18.4 MB), mostly native libraries for four processor types.
- KSP builds without `android.disallowKotlinSourceSets=false`, so that line is gone from `gradle.properties`.

## 5. Constraints and approver
Solo project; Jose Luna approves.

## 6. Accepted gaps
| Gap | Why | Where |
|---|---|---|
