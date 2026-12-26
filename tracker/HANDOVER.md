# Handover — 2026-12-26 (Opus 5.6)

## Where things stand
- F01 (clean slate) is planned: spec and plan approved, committed on `feat/clean-slate`, not pushed. No app code has changed.

## Next step
Build F01 in a new Sonnet session: `/freya:build-plan`. Start at task 1 of `docs/plans/2026-12-26-clean-slate.md`.

## Waiting on the user
- F10 only: create a separate Firebase project.

## Context the next chat would otherwise rediscover
- The planned versions come from the docs and haven't been built together yet. Task 1 tests them.
- KSP 2.3.16's release notes don't say whether it supports Kotlin 2.5.0.
- For F02: Room 3's docs show migration tests running on a device; whether they run as local tests isn't stated. DAO functions must be `suspend` or return a Flow.
- kotlinsense is on as a trial. If its errors disagree with the Gradle build, turn it off in `.claude/settings.local.json`.

## Don't
- Don't commit the throwaway Room check in task 1.
- Don't copy the budget app's sign-in (F10): it replaces local data with the cloud copy.
