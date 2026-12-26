# Splash screen spec

The opening screen of **Workout Journal**, a personal weightlifting log. It shows the logo and name on black while the app loads, then goes to Home.

This document covers the splash screen only.

**[Proposed]** marks a rule from the original handoff. The confirmed rules are in `docs/specs/2026-12-26-splash-screen-design.md`, which wins where they differ.

## Files

| File | Use |
| --- | --- |
| `logo.svg` | The logo. Use this file and don't redraw it. |
| `screenshots/Splash.png` | The finished screen at 390 × 844. Match this. |
| `screens/Splash.dc.html` | The design source, for reference. It needs a design tool's `support.js` (not included), so it won't run on its own. |

## Layout

Designed for a 390 × 844 screen. Sizes are in px at 1×: use pt on iOS and dp on Android.

- Background: `#000000`, filling the whole screen, including behind the status bar.
- The logo and name form one group, centered horizontally and vertically on the full screen.

| Element | Spec |
| --- | --- |
| Logo box | 270 wide × 164 high. Fit `logo.svg` inside it, centered, without stretching. |
| Gap between logo box and name | 32 |
| Name | "Workout" and "Journal" on two lines, centered, `#FFFFFF` |

**Name text**

| Property | Value |
| --- | --- |
| Typeface | Archivo (variable font, on Google Fonts) |
| Weight | 850 |
| Width | 115% |
| Size and line height | 42 / 42 |
| Letter spacing | −0.035 em, about −1.5 px |

- Include the font in the app, so the name never appears in a fallback font first.
- If the framework can't use a variable font's width setting, export the name as an SVG instead of using normal-width Archivo.
- **[Proposed]** Keep these sizes on every phone and tablet, and don't scale the name with the system text size. It is part of the logo.

There is no spinner, tagline, version number or button.

## Logo

An open journal that is also a loaded barbell. `logo.svg` has three groups:

| Group id | What it is | Color |
| --- | --- | --- |
| `pages` | Two white pages with black ruled lines | `#FFFFFF`, lines `#000000` |
| `plates-inner` | The large plate on each side | `#FF8A4C` |
| `plates-outer` | The small plate on each side | `#D94A14` |

Don't recolor, rotate, or add shadows or gradients.

## Animation

The plates light up from the inside out. Each side moves together.

| Time | What happens |
| --- | --- |
| 0 ms | Pages and name are fully visible. All plates are `#1C1C1C`. |
| 150 to 570 ms | `plates-inner` changes to `#FF8A4C` |
| 330 to 750 ms | `plates-outer` changes to `#D94A14` |
| 750 ms | Finished. Nothing else moves. |

- Each change takes 420 ms, ease-out. Change only the color (fill and outline together), not position, size or opacity.
- Play it once. Don't loop it.
- If the device is set to reduce motion, show the finished logo from the start.

## Behavior

- **[Proposed]** Show it only when the app starts fresh, not when it returns from the background.
- **[Proposed]** Start loading data immediately, alongside the animation.
- **[Proposed]** Leave once data is ready **and** at least 1,000 ms have passed. With reduced motion, leave as soon as data is ready.
- **[Proposed]** If loading takes longer, keep showing the finished logo.
- **[Proposed]** Fade to Home over 200 ms. With reduced motion, switch without a fade.
- **[Proposed]** If a workout was left unfinished, open that workout instead of Home.
- Tapping does nothing, and the back button must not return to the splash screen.

If data fails to load, don't stay here forever. There is no error screen designed yet, so ask the owner what to show.

## Platform notes

The platform isn't decided yet. Ask the owner before choosing a framework. Then:

- **iOS:** the system launch screen can't animate. Make it plain black, then show this screen as the app's first view.
- **Android 12 and later:** the system always shows its own splash first. Make its background black and its icon transparent, then show this screen.
- **Web:** set the page background to black in the HTML itself, so there is no white flash.
- On phones, use light status bar icons.

## Accessibility

- Screen readers should announce the screen once, as "Workout Journal". Hide the logo's separate parts from them.

## Done when

- [ ] The finished screen matches `screenshots/Splash.png` at 390 × 844.
- [ ] No white flash, and no fallback font, at any point during launch.
- [ ] The plates light up inner first, then outer, and finish at 750 ms.
- [ ] With reduced motion on, nothing animates.
- [ ] A fast load still shows the splash for 1,000 ms. A slow load shows no spinner.
- [ ] Returning from the background doesn't show it again.
- [ ] The back button from Home doesn't return to it.
- [ ] The group stays centered and uncut on a 320 px wide screen and on a tablet.
