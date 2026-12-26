# Splash screen and launcher icon: design

Feature F12. Look and exact sizes: `docs/design/SPLASH_SCREEN.md`, `docs/design/logo.svg`, `docs/design/screenshots/Splash.png`, `docs/design/screenshots/Launcher-icon.png`. Where the handoff and this spec differ, this spec wins.

## Goal
Opening the app shows the Workout Journal logo and name on black. The barbell plates light up from the inside out, then the screen fades to Home. The app's icon on the phone becomes the same logo, replacing the Android template icon.

## Decisions

| Decision | Rejected | Why |
|---|---|---|
| Show the splash on a fresh start only; skip it when Android restores the app | Show it on every restore | Coming back mid-workout should land where you were |
| At least 1,000 ms, then a 200 ms fade | Leave at 750 ms | Leaves a moment to see the finished logo |
| Reduced motion: finished logo for the same 1,000 ms, then switch without a fade | The handoff's "leave as soon as data is ready" | Nothing loads yet, so the logo would only flicker |
| Back during the splash leaves the app | Block back | Normal Android behaviour |
| The name ignores the system text size | Scale it | It is part of the logo |
| Timing only; waiting for data moves to F06 | A loading check now | There is no data to wait for |
| Opening an unfinished workout moves to F04 | A placeholder now | Workouts don't exist yet |
| Splash is a layer over the app, not a navigation screen | A `SplashKey` on the back stack | Back can never return to it, and the saved tab stacks stay untouched |
| Android theme settings for the system's own splash | The `core-splashscreen` library | We only need it black and empty |
| Icon: the full logo, 60 dp wide, on black | Book and large plates only, drawn bigger | Same mark in both places, and still readable at small size |
| Delete the old `.webp` icons | Regenerate them | They are only used below Android 8, which the app no longer supports |

## Behaviour

**Sequence** (times from the splash's first frame)

| Time | What happens |
|---|---|
| Before | Plain black from Android, no icon |
| 0 ms | Pages and name visible, plates `#1C1C1C` |
| 150 to 570 ms | Inner plates change to `#FF8A4C` |
| 330 to 750 ms | Outer plates change to `#D94A14` |
| 1,000 ms | Fade to Home over 200 ms |

- Each plate change takes 420 ms, ease-out, color only. It plays once.
- The splash leaves when 1,000 ms have passed **and** the plates have finished, so a slowed-down animation setting never cuts them off.
- Reduced motion means Android's "Remove animations" setting is on.
- Home is not built until the fade starts, so nothing behind the splash can be tapped or read aloud. Taps during the fade do nothing.

**When it shows**
- Shows: first open, open after a force stop, open after swiping the app away.
- Doesn't show: returning from the background, including after Android closed the app to free memory.
- If the app is closed or recreated during the splash, the splash starts again.
- After leaving with back on Home, reopening usually skips it on Android 12 and later, because Android keeps the app alive. On Android 8 to 11 it plays again. Both are accepted.

**Layout**
- Logo box 270 × 164 dp, 32 dp gap, name on two lines. The group is centered on the full screen, including behind the system bars.
- Name: Archivo, weight 850, width 115%, 42/42, letter spacing −0.035 em, white. The size is fixed in dp.
- Same sizes on every phone and tablet. The logo's shapes are copied exactly from `logo.svg`.
- Status and navigation bar icons stay light.

**Accessibility:** a screen reader reads the splash as one item, "Workout Journal".

**Launcher icon**
- Black background, full logo centered at 60 dp wide on the 108 dp canvas, inside the area no icon shape cuts off.
- Themed icon (Android 13 and later): one flat shape, with the ruled lines cut out of the pages so they show through.
- The app's name and ID don't change.

**Failure handling:** none needed. The splash reads no data.

## Out of scope
- Waiting for data and what to show if loading fails (F06). Opening an unfinished workout (F04).
- A Play Store icon and listing art.

## Named risks

| Risk | Caught by |
|---|---|
| White flash, or the icon showing in Android's own splash | Screen recording of a cold start on the emulator, checked frame by frame; trial step 1, in light mode |
| Splash replays after Android closes the app in the background | Agent check: background the app, `adb shell am kill`, reopen from recents; trial step 4 |
| Reduced motion isn't detected | Agent check with animations off (`animator_duration_scale 0`); trial step 5 |
| Plates get out of step or stop early | Screen recording compared with the table; reviewer checks the times |
| Name shows in normal-width Archivo or grows with system text | Emulator screenshot against `Splash.png`, repeated at the largest text size |
| Group cut off on small or wide screens | Agent resizes the emulator to 320 dp wide and to tablet size |
| Themed icon turns into a solid blob, because Android ignores its colors | Agent screenshot with themed icons on; trial step 6 |
| Adding the splash loses the saved tab | Existing navigator tests; trial step 4 |

## Trial checklist
On your phone, after installing:
1. Put the phone in light mode, swipe the app away and open it. Black, then the logo: no white flash, and no other icon first.
2. Watch the plates: inner pair first, then outer, then a short fade to Home.
3. Press back on Home. The app closes, and the splash doesn't come back.
4. Open Playlists, switch to another app, and return. You are still on Playlists, with no splash.
5. Turn on "Remove animations" in Accessibility and reopen the app. The finished logo shows for a second, then Home.
6. Look at the new icon on the home screen and in the app drawer. If your phone has themed icons, turn them on: the page lines are still visible.
