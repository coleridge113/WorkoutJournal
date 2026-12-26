## >>> WHERE WE LEFT OFF (2026-12-26) <<<
Branch: feat/splash-screen (created from feat/clean-slate, because F01 isn't merged)
State: plan approved, nothing built.
NEXT: check the emulator connection (see Before starting), then task 1, the launcher icon drawables.

# Splash screen and launcher icon plan
Spec: [splash screen design](../specs/2026-12-26-splash-screen-design.md). Execution: main session.

Every task is one commit, and all four checks in `CLAUDE.md` must pass. No new dependencies.

**Before starting:**
- F01's review fixes are already merged in. If PR #1 has more commits by now, merge `feat/clean-slate` again, or `main` once the PR is merged. Open this feature's PR only after PR #1 merges.
- `Preset_Test` boots, but adb reports it offline (2026-12-26, also on a second adb server and another port). Tasks 1 and 3 need it. If it is still offline, ask the user before restarting adb or wiping the emulator.

## Task 1: Launcher icon and the system's own splash
Files:
- Modify: `res/drawable/ic_launcher_foreground.xml`, `res/drawable/ic_launcher_background.xml`, `res/mipmap-anydpi-v26/ic_launcher.xml` and `ic_launcher_round.xml`, `res/values-v31/themes.xml`
- Create: `res/drawable/ic_launcher_monochrome.xml`
- Move: both files in `res/mipmap-anydpi-v26/` to `res/mipmap-anydpi/`. `minSdk` is 26, so the suffix is not needed (lint `ObsoleteSdkInt`)
- Delete: the ten `.webp` files in `res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/`

Do:
- Foreground: the shapes of `docs/design/logo.svg` with exact coordinates, colors, 8-wide rounded outlines and 6-wide round-ended lines. Canvas 108 × 108. Wrap them in one group: scale 0.22727, translate x 22.182, y 33.318. That makes the logo 60 wide and centered.
- Background: solid black.
- Monochrome: same shapes and group, one opaque color. Android uses only its opacity, so the six ruled lines must be real holes in the pages (filled outlines with `evenOdd`), not black strokes. Point `<monochrome>` in both mipmap files at it.
- `values-v31/themes.xml`: add `android:windowSplashScreenAnimatedIcon` set to `@android:color/transparent`. If the icon still shows, use an empty drawable instead.
- Don't touch the manifest, `applicationId` or `app_name`.

Tests: none; no logic.
Done when: on `Preset_Test` the icon matches `docs/design/screenshots/Launcher-icon.png`; with themed icons on, the page lines are visible; a cold start shows plain black before the app, with no icon.
Review: no

## Task 2: Splash screen
Files:
- Create: `ui/splash/SplashScreen.kt`, `ui/splash/SplashHost.kt`, `res/drawable/logo_pages.xml`, `res/drawable/logo_plates_inner.xml`, `res/drawable/logo_plates_outer.xml`
- Modify: `MainActivity.kt`

Do:
- Three drawables, one per group in `logo.svg`, sharing the same canvas: 264 × 142, with a group translated by −8, −20. Drawn on top of each other they make the logo. The plates are tinted from code, so only their color changes.
- `SplashScreen(innerPlates: Color, outerPlates: Color, modifier)`: stateless, with a preview at 390 × 844. Black, full screen, group centered without system bar padding. Logo box 270 × 164 dp, logo fitted inside. 32 dp gap. Name "Workout" / "Journal" on two centered lines, using `archivo(850, 115f)`, 42/42, −0.035 em. Convert the sizes from dp to sp so the system text size has no effect.
- Plate colors are private to `ui/splash`: `#1C1C1C`, `#FF8A4C`, `#D94A14`. Don't reuse `HeatColors`; those are for volume only.
- Screen reader: replace the whole splash's semantics with one description, `app_name`.
- `SplashHost(content: @Composable () -> Unit)`: holds `finished` in `rememberSaveable`, starting false. That is what skips the splash after Android restores the app.
  - While not finished: run both plate animations and a 1,000 ms wait side by side, starting on the first frame. Set `finished` when all of them are done. Inner starts at 150 ms, outer at 330 ms, each 420 ms with easing `CubicBezierEasing(0f, 0f, 0.58f, 1f)`, the same as CSS ease-out.
  - Build `content` only once `finished` is true. The splash then fades out over it in 200 ms and absorbs taps until it is gone.
  - Reduced motion is `!ValueAnimator.areAnimatorsEnabled()`: show the final colors, still wait 1,000 ms, then switch without a fade.
  - No back handling: back leaves the app.
- `MainActivity`: wrap `AppShell()` in `SplashHost`, inside the existing `Surface`.

Tests: no unit tests. This is timing and drawing with no rules to test, and Compose UI tests would need a new dependency. Task 3's emulator checks cover it.
Done when: a cold start plays the splash and lands on Home; the finished screen matches `docs/design/screenshots/Splash.png`; the existing 10 tests still pass.
Review: no

## Task 3: Check on the emulator and hand over
Files: modify this plan's top block, `tracker/Features.md`, `tracker/Progress.md`, `tracker/HANDOVER.md`; fix files from tasks 1 and 2 if a check fails

Do, on `Preset_Test`. Put every changed setting back afterwards:
- **Flash and timing:** in light mode, record a cold start with `adb shell screenrecord` and look at the frames. Black throughout before the logo, no icon; inner plates before outer; done by about 750 ms; leaves at about 1,000 ms.
- **Restore:** open Playlists, press the phone's home button, run `adb shell am kill com.luna.workoutjournal`, reopen from recents. It lands on Playlists with no splash.
- **Fresh start:** `am force-stop`, then open. The splash plays.
- **Reduced motion:** `adb shell settings put global animator_duration_scale 0`, cold start. The finished logo shows for about a second, with no fade.
- **Slow motion:** set the same scale to 5. The plates finish before the splash leaves.
- **Text size:** `adb shell settings put system font_scale 2.0`. The name doesn't grow.
- **Sizes:** `adb shell wm size` and `wm density` set to 320 dp wide, then tablet size. Centered and not cut off.
- **Back:** during the splash it leaves the app; from Home it never shows the splash.
- Run all four checks. Write what was and wasn't checked in the Progress row. The user's Try-it steps are the spec's Trial checklist.

Tests: none new.
Done when: every line above passes or is reported as failing, and the tracker says "ready to try".
Review: no
