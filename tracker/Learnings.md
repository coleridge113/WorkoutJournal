# Learnings

Inbox for gotchas found during work. Review & ship moves proven ones to `CLAUDE.md` Gotchas and deletes the rest.

- Room moves a write to its own thread before it queues for the database, so two writes started in turn can land reversed. Where order matters, take a `Mutex` first (`PlaylistRepository.reorder`).
- To test a restore after Android kills the app on the emulator, launch it as the icon does (`am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER`). A plain `am start -n` stacks a second activity, and nothing restores.
