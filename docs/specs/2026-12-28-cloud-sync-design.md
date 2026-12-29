# F10: Sign-in and cloud sync

Approved by the user on 2026-12-28.

## Goal
The app keeps working offline and as a guest. Signing in keeps a cloud copy of your data, and signing in on a new phone brings it all back. It is built for one phone at a time: changes made on a second phone arrive only at sign-in.

## Decisions

| Decision | Rejected | Why |
|---|---|---|
| Room is the source of truth; screens never read Firestore or wait for it | Reading from Firestore's offline cache | Everything works with no network and no account |
| An upload mark is saved in the same transaction as the change | The budget app's bare un-awaited write | A crash or a refused write there loses the change for good |
| One new table, `sync_item`; existing tables unchanged | "Last changed" columns on every table | Smallest migration, and deletions fit in it too |
| Firestore's cache is memory only | Its default disk cache | Two saved queues could disagree. `sync_item` is the only one |
| One cloud document per whole item | One per table row | An item can't arrive half-uploaded |
| Open workouts stay on the phone | Uploading each set | No clash with an open workout; the risk is one workout |
| Uploads run only while the app runs | WorkManager | A new library for little gain |
| Signing out keeps the phone's data | Erasing it | Unsent changes would be lost |
| A different account asks before taking this phone's data | Merging silently | One person's workouts could end up in another's account |
| Deleting the account keeps the phone's data | Erasing both | Leaves a guest with their history |
| Email confirmation is sent, never required | Blocking until confirmed | Nothing in the app depends on it |
| Android backup keeps the workout database only | Turning it off; backing up everything | Guests keep a backup, and sign-in state isn't copied between phones |

## Behaviour

### What syncs
All under `users/{uid}/`. Every document has `format` (5 since [per-side weight](2026-12-29-per-side-weight-design.md), which added an exercise's `perSide` and `barGrams`; 4 since [mixed units](2026-12-28-mixed-units-design.md), which added a set's `lbPartGrams` and an exercise's `weightUnit`; 3 since [notes](2026-12-28-notes-design.md); 2 since [warm-up sets](2026-12-28-warm-up-sets-design.md); 1 before), `changedAt` and `deleted`. The rules refuse to replace a document with one of a lower format, so an older app can't drop the fields it doesn't know.

| Collection | Holds |
|---|---|
| `playlists` | Name, `hiddenAt`, its exercises in order with their plans. A deleted playlist is hidden, not removed, because history needs it |
| `workouts` | A finished workout, its own exercise list, its sets, saved results and note. Deleted ones keep only the three common fields |
| `exercises` | Own exercises in full, note included; for a built-in one, only its note, its share and its unit, once there is a note or a unit or the share differs from the bundled list |
| `settings` (one document, `main`) | Body weight, default rest, unit, rotation order, what is next. Not the exercise list version |

### Uploading
- `sync_item`: `kind`, `itemId` (key together), `changedAt`, `deleted`, `pending`. `changedAt` is the time now, or the item's last one plus 1 if the clock hasn't moved past it.
- Marks are saved for guests too. They are sent only when signed in and merged with that account.
- Pending items go up after each change, at app start, when the app returns to view, and after a merge. No Firestore write is awaited.
- A confirmation clears the mark only if `changedAt` is still the one sent and the account is still the same.
- A refused write stays pending and is tried again at the next trigger, not in a loop. Settings says so.

### Signing in and merging
1. Load the built-in exercises if needed, then read every document from the server.
2. In one transaction, reread the phone's data and merge. Any failure changes nothing.
3. Save the account as merged, then upload.

The merged account is saved in preferences, outside the backup, so a restored phone merges again. Until the merge succeeds nothing uploads. A failed merge is retried at a return to view only after 10 minutes, "needs update" is not retried until restart or account change, and offline retries at once.

- On one side only: kept, and uploaded if it was the phone's. A phone item never marked before counts as older than any cloud one.
- On both sides: the newer `changedAt` wins, whole. For workouts, a deletion always wins.
- Settings and rotation, first merge with this account on this phone: the cloud's win, and the phone's playlists the cloud didn't have go at the end if they were in the rotation. The phone's body weight fills an empty one. Later merges: the newer wins whole.
- After merging, places of deleted playlists are dropped, and if what is next is gone, the first place is next.
- Name clash between visible playlists or exercises: the phone's gets " (2)", or the next free number, and is uploaded.
- An open workout is never touched. If the cloud deleted its playlist, the playlist stays visible and is uploaded again. The one exception: if the cloud has that same workout, finished or deleted, it has ended and the cloud's version replaces the open one. That is a phone restored from a backup made mid-workout. For the same reason, a workout finished on both sides at different times keeps the cloud's version, however new the phone's is: editing never moves a finish time. A stale copy whose last set matches the cloud's can't be told apart this way (accepted).
- Saved results and heat levels are kept as they are, not worked out again.
- A document with a higher `format`, or an exercise this app doesn't have, stops the merge: "Update the app to sync."

### Accounts
- Email and password, or Google. No Apple.
- **First launch** (also the first after this update): the splash leads to Log in. Signing in or "Continue as guest" is remembered, and it isn't shown again. With an unfinished workout, that opens instead and the choice waits for the next launch.
- **After signing in**, the button reads "Getting your data…" until the merge ends, for up to 15 seconds. Then the app opens, and the merge carries on or is tried again.
- **A different account** from the one last merged here, when the phone has data: "Add this phone's workouts to {email}?" with **Add** and **Cancel**. Cancel signs out. Nothing merges before the answer.
- **Expired or disabled login:** the app stays usable and Settings asks to sign in again.
- **Sign out** asks first, and says how many changes haven't been uploaded. They go up at the next sign-in to that account.
- **Delete account** asks first, then for the password or Google again. It forgets the merged account so nothing more uploads, deletes every document (confirmed by the server), then the login. Offline: "Can't connect. Check your internet and try again." If it stops partway, say so and offer it again; if left, the next start uploads the phone's data again, since the account still exists.
- **Forgot password?** takes the email and always answers "If this email has an account, a reset link is on its way."

### Screens
**Log in and Create account** follow [the handoff](../design/login-create-account/LOGIN_SCREEN.md), including its [Proposed] rules, with these changes:
- No Apple button. In its place, a text button "Continue as guest", with "Without an account, your workouts are saved only on this phone." under it. Hidden when opened from Settings, which has a back arrow instead.
- Create account has "Privacy policy" as a link under the main button.
- Text size is fixed in this app, so the large-text rules don't apply.

**Settings** gets an Account section, last on the page:
- Guest: "Your workouts are saved only on this phone." and **Sign in**.
- Signed in: the email, one status line, **Sign out** and **Delete account**.
- Status: "Everything is uploaded", "{n} changes waiting to upload", "Couldn't sync. We'll try again.", or "Update the app to sync."
- **Privacy policy**, always.

## Out of scope
Live sync between phones, background uploads, Apple, biometrics, changing the email or password in the app, photos, and recalculating old heat levels.

## Named risks

| # | Risk | Caught by |
|---|---|---|
| R1 | The migration loses data | Migration tests from versions 1 and 2, every row compared; the user updates over their real data last |
| R2 | A write forgets its mark, so it never uploads | A test that runs every write method and fails if a document changed without a mark |
| R3 | A merge overwrites or drops the phone's data | Merge tests for each rule, a failure halfway, and a change made during the download; own review |
| R4 | A new phone's empty settings overwrite the cloud's | Test: nothing uploads before a merge succeeds |
| R5 | A confirmation clears a newer edit's mark | Test: edit between sending and confirming |
| R6 | One account's data reaches another | Tests on switching accounts; `firestore.rules`; own review |
| R7 | Shrinking or the release key breaks sign-in | Trial on a release build. Documents are plain maps, not reflected classes |
| R8 | A write waits offline and freezes a screen | No awaited writes; trial in airplane mode |
| R9 | Account deletion leaves cloud data behind | Documents are deleted and confirmed before the login; check in the Firebase console |
| R10 | A wrong clock lets the older edit win | Accepted for one phone |

## Trial checklist
Before it, the user pastes `firestore.rules` into both Firebase projects. Steps 1 to 6 are on a debug build.
1. Open the app: Log in shows. Continue as guest, make a playlist, finish a workout.
2. Settings, Sign in, create an account with email. The status ends at "Everything is uploaded".
3. Airplane mode on: finish another workout. The app doesn't slow down and Settings shows changes waiting. Airplane mode off: they upload.
4. Clear the app's data, sign in: playlists, history, rotation and settings are all back.
5. Sign out: everything is still there. Sign in with Google as someone else: it asks before adding.
6. Delete that account. The phone's data stays, and the account's documents are gone in the Firebase console.
7. Last, a release build over the app on your own phone: check your history first, then sign in with Google.
