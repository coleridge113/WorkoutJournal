# Learnings

Inbox for gotchas found during work. Review & ship moves proven ones to `CLAUDE.md` Gotchas and deletes the rest.
- `rememberTextFieldState` in a dialog whose view model state doesn't survive a kill restores into the next dialog; use `remember(id) { TextFieldState(...) }` (`NoteDialog.kt`).
