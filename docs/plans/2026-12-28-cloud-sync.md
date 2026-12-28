## >>> WHERE WE LEFT OFF (2026-12-28) <<<
Branch: `feat/cloud-sync`. Not pushed.
State: tasks 1 to 9 built, checks and `assembleRelease` green. Data and account tasks reviewed. The user pasted the rules in both projects and added a test Google account to the emulator (2026-12-28).
Notes: `ui/account/GoogleSignIn.kt` already holds `googleWebClientId` (task 8 extends it). `kotlinx-coroutines-play-services` is not approved: tasks 5 and 7 use `suspendCancellableCoroutine`.
Notes: a built-in exercise also has a document once it has a mark (a share put back must reach the cloud). An item never marked reads `changedAt` 0, so task 6 marks phone-only items before they upload. `tracker/HANDOVER.md` and `tracker/Ideas.md` edits are the user's: leave them unstaged.
For review-ship: a later bundled list that corrects the share of an already marked built-in exercise would change its document without a mark (can't happen with list version 1).
Task 7 plugs in: `AccountService` replaces the `SignedInAccount { null }` binding in `AppModule`, calls `uploader.uploadPending()` after a merge, and shows `uploader.refused`. `CloudUnreachableException` is `Offline` (task 6) or "Can't connect". `FirestoreCloudStore` has no tests and hasn't run: the trial covers it.
From the task 5 review: task 6 marks re-uploads through `SyncDao.mark` (a new `changedAt`), also for items a half-finished account deletion left queued. Task 7 clears `mergedAccount` at sign-out (and tests it), and handles Firestore errors other than `CloudUnreachableException` from `readAll` and `deleteAll`.
For review-ship: an older acceptance can clear a newer refusal from `refused`; a pass can resend an item confirmed while it ran (harmless); caught errors in `Uploader` and `send` aren't logged.
For tasks 8 and 9, the `AccountRepository` API: state `account`, `switchQuestion` (show the dialog app-wide while it is set), `syncStatus` (null: no line), `waitingCount`, `loginExpired`; `signIn`, `createAccount`, `signInWithGoogle`, `sendReset`, `answerSwitch`, `signOut`, `deleteAccount(Proof)`; after `Done` or an Add, `withTimeoutOrNull(15_000) { awaitMerge() }`. Google token: `requestGoogleIdToken(activity)` in `ui/account/GoogleSignIn.kt`. Task 8 sets `launchChoiceMade`.
For review-ship, from task 6: an open workout's cloud-deleted playlist loses its rotation place at a first merge; merge failures aren't logged; time a merge of a few hundred workouts.
For review-ship, from task 7: `loginExpired` misses a login that expires before its first merge; the switch question stays if the login expires under it; `forgetMerge` doesn't cancel the old merge, so the next one can wait past 15 s; after deleting an account the next sign-in gets the phone's data unasked (as planned: tell the user).
For review-ship: Firestore may send its own queued writes before the merge after an expired login in the same run (unverified); the sign-out count misses never-marked items before a first merge; the policy link works only once on `main`.
NEXT: the emulator walk (trial steps 1 to 6 and the offline cases), then Try-it notes. `design-export/` is from a side request: don't stage it.

# Cloud sync plan
Spec: [cloud sync design](../specs/2026-12-28-cloud-sync-design.md). Execution: subagent-driven, 9 tasks in order; the session commits. Read the spec first: rules, copy and risk numbers (R1 to R10) are there and not repeated here.

Every task is one commit, and all four checks in `CLAUDE.md` must pass. Paths are under `app/src/main/java/com/luna/workoutjournal/`, tests under the same package in `app/src/test/`, unless they say otherwise.

**Rules for every task**
- The approved libraries are Firebase Auth, Firestore, Google sign-in (Credential Manager and `googleid`) and the google-services plugin. Anything else: stop and ask.
- Never open `google-services.json`. Never await a Firestore write, except in account deletion, with a timeout.
- Firebase types stay inside `data/cloud/`. Everything else sees interfaces, with hand-written fakes in tests.
- The existing tables don't change. The database is never wiped.
- For each test that guards R2 to R6, break the code on purpose once, see it fail, and say so in the report.
- A fix to code that touches saved data gets reviewed like the task did.
- Name the emulator on every install (`ANDROID_SERIAL=emulator-5554`). The release build is never installed by an agent.
- Text in `strings.xml`. Reread `AppShell.kt` before editing: the user tunes its animations.

## Task 1: Libraries and setup
Files: modify `gradle/libs.versions.toml`, `build.gradle.kts`, `app/build.gradle.kts`, `AndroidManifest.xml`, `res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml`; create `firestore.rules` (root), a shrinker rules file only if needed

Do:
- Add the plugin and libraries. The budget app's catalog (`~/dev/personal/budget/android/gradle/libs.versions.toml`) shows a working set; check for current stable versions that work with AGP 9.4.1.
- Add the internet permission.
- Backup: include only the database `workout.db` and its `-wal` file, for cloud backup and device transfer.
- `firestore.rules`: a signed-in user reads and writes only `users/{their uid}/**`; everything else is refused.
- Confirm that `default_web_client_id` is generated for both build types, by referring to it in code. Missing means the Firebase project lacks a web client: stop and tell the user.

Tests: existing ones. Done when: checks and `./gradlew assembleRelease` pass, and the app still opens on the emulator. Report the APK size change. Review: no

## Task 2: The sync table
Files: create `data/db/SyncItemEntity.kt`, `data/db/SyncDao.kt`, `app/schemas/.../3.json` (generated), `SyncDaoTest.kt`; modify `AppDatabase.kt` (version 3), `Migrations.kt`, `WorkoutJournalApp.kt`, `MigrationTest.kt`

Do:
- `SyncItemEntity(kind: SyncKind, itemId, changedAt, deleted, pending)`, key `kind` + `itemId`. `SyncKind`: PLAYLIST, WORKOUT, EXERCISE, SETTINGS.
- `SyncDao`: `mark(kind, itemId, now, deleted = false)` (a transaction that sets `changedAt` to `max(now, last + 1)` and `pending`), `pending()`, `pendingCount(): Flow<Int>`, `confirm(kind, itemId, changedAt)` (only while `changedAt` matches), `get`, `all`, and a save for the merge.
- `MIGRATION_2_3` only creates the table. No rows for old data: the first merge finds it.

Tests, first: 1→3 and 2→3 with every row kept (R1); mark twice in the same millisecond; the clock going back; confirm with an old and a current `changedAt` (R5).

Done when: checks pass. Review: yes

## Task 3: Cloud documents
Files: create `data/cloud/CloudDocument.kt`, `data/cloud/DocumentReader.kt`, `data/cloud/DocumentParser.kt` and tests; modify DAOs for whole-item reads

Do:
- `CloudDocument(kind, id, fields: Map<String, Any?>)`, with only strings, `Long`, `Boolean`, lists and maps in `fields`. Firestore returns whole numbers as `Long`, so parse them that way.
- `DocumentReader(database)`: `read(kind, id): CloudDocument?` and `readAll()`. Open workouts are left out. A built-in exercise counts only when its share differs from the bundled list, so expose that list from `ExerciseSeeder`.
- `parse(document)`: a typed item, `Newer` for a higher `format`, or a failure naming the field.

Tests, first: each kind to a document and back is equal, with nulls and a deleted workout; a higher format; a missing field; an unknown extra field is ignored; unfinished workouts never appear.

Done when: checks pass. Review: no

## Task 4: Mark every change
Files: modify `PlaylistRepository.kt`, `WorkoutRepository.kt`, `PastWorkoutRepository.kt`, `ExerciseRepository.kt`, `SettingsRepository.kt`, `AddToList.kt`, `di/AppModule.kt`; create `SyncMarksTest.kt`

Do:
- Mark in the same write transaction as the change. `savePlan`, `removeExercise`, both `setShare` paths, `setUnit`, `setDefaultRest` have none today: wrap them.
- PLAYLIST: create, starters, rename, delete (hides), add, reorder, plan, remove. SETTINGS: any rotation edit, moved marker, body weight, rest, unit. EXERCISE: own exercise, share, shares answered in `saveAnsweredShares`. WORKOUT: finish, and correct, add, remove set and delete on a past workout (deleted = true).
- Changes to an open workout mark nothing, and the seeder marks nothing.

Tests, first: for every write method of the five repositories, compare `readAll()` before and after; each document that changed or vanished must be pending, and nothing else (R2). A write that fails leaves no mark.

Done when: checks pass. Review: yes

## Task 5: Uploader
Files: create `data/cloud/CloudStore.kt` (interface), `data/cloud/FirestoreCloudStore.kt`, `data/cloud/Uploader.kt`, `data/cloud/SyncMemory.kt` (interface and preferences version, as `SavedRestMemory`), `FakeCloudStore.kt`, `UploaderTest.kt`; modify `di/AppModule.kt`, `AppModuleTest.kt`, `WorkoutJournalApp.kt`

Do:
- `CloudStore`: `send(uid, document, onResult)` returning at once, `readAll(uid)` from the server with a timeout, `deleteAll(uid)`. Firestore uses its memory cache. Pass the creator into `appModule`, as `createRestAlarm` is.
- `SyncMemory`: `mergedAccount`, `lastAccount`, `launchChoiceMade`.
- `Uploader`: sends pending items when signed in and `mergedAccount` is that user; triggers as in the spec. The same `changedAt` isn't sent twice while one is on its way. A deleted workout sends its three-field document.

Tests, first: nothing sent as a guest or before a merge (R4); an edit while sending goes again and stays pending until confirmed (R5); a refusal stays pending without a loop; a late confirmation after switching accounts clears nothing (R6); a new uploader resends what was left.

Done when: checks pass. Review: yes

## Task 6: Download and merge
Files: create `domain/SyncMerge.kt` (pure rules), `data/cloud/SyncMerger.kt` and tests; modify DAOs for whole-item writes

Do:
- `SyncMerge`: which side wins, rotation, settings and free names, with no database or Firebase.
- `SyncMerger.merge(uid): MergeResult` (Done, Offline, NeedsUpdate, Failed): seed, download, then one write transaction that rereads the phone's data, merges, and marks what must upload. Set `mergedAccount` and `lastAccount` after it commits. One merge at a time (`Mutex`).
- Order: exercises, playlists, workouts, then settings and rotation. Update a parent row and replace its children; never delete a playlist or exercise row.

Tests, first: every merge rule in the spec, one test each; a failure halfway leaves every table equal; a change made during the download survives (R3); an empty phone gets everything; an empty cloud gets everything; merging twice changes nothing; an open workout survives, also when the cloud deleted its playlist; a clash where "(2)" is taken too.

Done when: checks pass. Review: yes

## Task 7: Accounts
Files: create `data/cloud/AccountService.kt` (interface), `data/cloud/FirebaseAccountService.kt`, `data/AccountRepository.kt`, `FakeAccountService.kt`, `AccountRepositoryTest.kt`; modify `di/AppModule.kt`, `AppModuleTest.kt`, `WorkoutJournalApp.kt`

Do:
- `AccountRepository`: `account: Flow<Account?>`, `syncStatus`, `signIn`, `createAccount`, `signInWithGoogle(idToken)`, `sendReset`, `answerSwitch(add: Boolean)`, `signOut`, `deleteAccount(proof)`. Results are sealed types, one per message in the handoff and spec.
- Getting the Google token needs an activity, so that call sits in a small UI helper. The budget app's `LoginUtils.kt` is the pattern; don't copy its sign-in, which wipes local data.
- Create account sends the confirmation email without waiting. A reset for an unknown email gives the same answer.
- Deletion, in order: fresh sign-in, clear `mergedAccount`, delete all documents, delete the login, clear `lastAccount` and the deleted-workout rows.
- Never log an email, password or token.

Tests, first: switching accounts merges nothing before the answer, and Cancel signs out (R6); no question on an empty phone or for the same account; sign-out keeps all data and marks; deletion stops at each failing step, and never deletes the login before the documents (R9); a merge that failed runs again at the next start.

Done when: checks pass. Review: yes

## Task 8: Log in and Create account
Files: create `ui/account/` (`LoginScreen.kt`, `CreateAccountScreen.kt`, `AccountForm.kt`, `ResetPassword.kt`, `GoogleSignIn.kt`, view models and tests), `ui/navigation/AccountKeys.kt`; modify `LaunchViewModel.kt`, `MainActivity.kt`, `AppShell.kt`, `strings.xml`

Do:
- Build both from `docs/design/login-create-account/` with the spec's changes. Share the fields, buttons and errors. Google's button follows its branding rules.
- `LaunchUiState.Ready` gains `askSignIn`: true when `launchChoiceMade` is false, nobody is signed in and no workout is open. The account pages then show in place of `AppShell`; from Settings they are pushed pages.
- Mark the fields for password managers. Keep the typed email between the two screens and clear the password.
- The account-switch question and "Getting your data…" as in the spec.

Tests, first: form checks and messages; a double tap sends once; errors clear on edit; typed text is kept after a failure; launch with each mix of choice, account and open workout; the 15 second limit.

Done when: checks pass, and both screens match their screenshots on the emulator, with the keyboard open too. Review: no

## Task 9: Settings and trial notes
Files: modify `ui/settings/SettingsScreen.kt`, `SettingsViewModel.kt`, its test, `strings.xml`; create `docs/privacy-policy.md`

Do:
- The Account section, sign-out and delete questions from the spec.
- Draft the privacy policy in plain words: what is stored, where (Firebase, `asia-southeast1`), and how to delete it. Its address is one string. Ask the user where to host it; the repository is public, so its GitHub page would work.
- Run all checks and `assembleRelease`. Write the steps for pasting `firestore.rules` into both projects.
- On the emulator, trial steps 1 to 6, plus the failure cases: sign in offline, lose the connection during a merge and during account deletion. The user signs the test Google account in and pastes the rules first.

Tests, first: each status line; the count in the sign-out question; guest and signed-in rows; a failed deletion shows its message.

Done when: checks pass, the walk is done, and the Try-it notes are at the top of this plan. Review: the whole branch, in `/freya:review-ship`
