# Learnings

Inbox for gotchas found during work. Review & ship moves proven ones to `CLAUDE.md` Gotchas and deletes the rest.

- `adb exec-in run-as <pkg> sh -c 'cat > file'` can leave no file and report nothing; restoring a database that way opened the app on an empty one. Use `adb push` to `/data/local/tmp`, `run-as <pkg> cp`, and compare checksums before launching.
