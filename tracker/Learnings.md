# Learnings

Inbox for gotchas found during work. Review & ship moves proven ones to `CLAUDE.md` Gotchas and deletes the rest.
- Local database tests run on a stub `android.database.SQLException` that loses the message, so Room's `@Upsert` (which reads it) fails on the second save. Use `@Insert(onConflict = REPLACE)` or `IGNORE` where safe.
