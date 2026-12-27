# Handover — 2026-12-27 (Opus 5.6)

## Where things stand
- PR #7 (built-in list version and cleanups) is merged. `main` is current.
- F05 (Finish screen) is in PR #8, not merged.
- Not reported whether the user's phone has a build with PR #7 or the double-tap fix (`81a0870`); install over it, never uninstall.

## Next step
Merge PR #8, then finish planning F06 (`/freya:plan-feature F06`): the questions were asked, no answers yet, nothing written.

## Waiting on the user
- PR #7 was merged without a reported phone trial. Worth a look: playlists and body weight still there, add an exercise, a taken name for your own exercise, swap and log a set.
- Rest ending with the phone locked has not been tried (F04's main risk).
- Back up `~/keys/workoutjournal.jks` and its password off this Mac.
- Not confirmed: the rest timer only vibrates.
- The "happy path only" rule added to `~/dev/personal/freya/rules/CLAUDE.md` was uncommitted when last checked.
- F10 only: create a separate Firebase project.

## Context the next chat would otherwise rediscover
- The user's phone is often on adb. Set `ANDROID_SERIAL` to the emulator for every `adb` or `installDebug`.
- `Workout_Test` was left running with test data and a debug build.
- The user tunes animation speeds in `ui/AppShell.kt` themselves; reread the file before editing it.
- `Preset_Test` shows offline in adb; use `Workout_Test`.
- kotlinsense is on as a trial. If its errors disagree with the Gradle build, turn it off in `.claude/settings.local.json`.
- The Gradle daemon crashed once running all checks in one command; a rerun passed.

## Don't
- Don't copy the budget app's sign-in (F10): it replaces local data with the cloud copy.
