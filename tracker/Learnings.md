# Learnings

Inbox for gotchas found during work. Review & ship moves proven ones to `CLAUDE.md` Gotchas and deletes the rest.

- Android 12+ fades its own splash out over the app's first frames, even with a transparent icon, hiding about 200 ms of an opening animation. `splashScreen.setOnExitAnimationListener { it.remove() }` stops it.
