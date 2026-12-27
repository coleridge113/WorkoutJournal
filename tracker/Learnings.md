# Learnings

Inbox for gotchas found during work. Review & ship moves proven ones to `CLAUDE.md` Gotchas and deletes the rest.

- `./gradlew --no-daemon` can time out on `journal-1.lock` while another daemon (IDE or language server) holds it; plain `./gradlew` reuses that daemon.
