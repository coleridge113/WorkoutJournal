# Clean slate: design

Feature F01. Look: `docs/design/screenshots/` and `docs/design/screens/`. Rules: `docs/design/APP_FLOW.md`.

## Goal
Opening the app shows the new design's shell: a black screen, the Archivo typeface, and a floating tab bar that switches between Home, Playlists and History. Each tab has its real title and one line saying it is empty. The old attempt is gone, and the build uses current, compatible versions with a formatter in place, so F02 onward adds features and not setup.

## Decisions

| Decision | Rejected | Why |
|---|---|---|
| Kotlin 2.5.0 with Android Gradle Plugin (AGP) 9.4.1 | AGP 9.5.3 | 9.4.1 is the newest AGP that Kotlin 2.5.0 lists as fully supported |
| A library arrives with the first feature that uses it. Room, KSP and Koin leave now and return in F02 or later; Turbine and coroutines-test are added then too | Add everything now | The old project carried a mismatched KSP version that nothing exercised |
| Prove Room 3 now with a throwaway database, then delete it | Find out in F02 | A version clash is cheapest to fix before code depends on the versions |
| Bundled SQLite (`BundledSQLiteDriver`) for F02 | The phone's own SQLite | Google recommends it, and every phone runs the same version. Costs app size, measured by the throwaway build |
| Empty tabs show a title and one plain line | Sample data or inactive buttons | They look finished and would have to be removed |
| Tapping the current tab returns to its first screen | Nothing happens | Common Android behaviour; cheap to build and test now |
| Phones locked to portrait | Landscape support | The design covers only 390 × 844, and a phone on a bench shouldn't flip mid-set |
| Always dark | Follow the phone's setting | The design is true black only |
| Heatmap colors are separate from the Material color scheme | Orange as a theme color | Orange is only for volume; buttons must not pick it up |
| Tab icons drawn from the mockup | An icon library | Three icons don't need a dependency |
| Switching tabs animates the pill and the page together, 250 ms, like the budget app | The library's 700 ms page fade with an instant pill | They looked out of step |
| Hiding the tab bar waits for F03 | Build it now | No screen needs it yet |

## Behaviour

**Tabs**

| Tab | Title | Line under it |
|---|---|---|
| Home | Home | No workouts yet |
| Playlists | Playlists | No playlists yet |
| History | History | No finished workouts yet |

- The app opens on Home. All text lives in `strings.xml`.
- Home's title is temporary: F06 replaces it with the monthly total.

**Tab bar**
- Floating `#111111` pill, 64 high, 20 from the sides and 20 above the system navigation area.
- The selected tab is a white pill with black icon and name, 1.5 times as wide as the others. The others show only an icon, `#B5B5B5`.
- Every tab has a spoken name and announces whether it is selected. Tap targets are at least 48 dp.
- With very large system text, the name stays on one line and is cut short if needed; the icon always shows.
- Page content can scroll clear of the bar.

**Moving around**
- Each tab keeps its own stack of screens. Switching tabs keeps the others' place.
- Back pops the current tab's stack. At the first screen of Playlists or History it goes to Home. At Home's first screen it leaves the app.
- The current tab and stacks survive Android closing the app in the background.

**Look**
- Background `#000000`, raised `#111111`, controls `#242424`, main text white, secondary text `#A3A3A3`. Main buttons white with black text.
- Heat levels 1 to 4 `#4A1B0D`, `#8C3012`, `#D94A14`, `#FF8A4C`; new best `#FFE9DC`.
- Archivo, bundled as one variable font. Page titles: 34 sp, line height 44, weight 850, width 115%, letter spacing −0.03 em. Numbers use equal-width digits.
- The launch screen is black. Status and navigation bar icons are light.

**Failure handling:** none needed. F01 has no data, network or permissions.

## Out of scope
- Database, entities, volume and rotation rules (F02). Koin and ViewModels (first feature that needs them).
- Real content on any tab. Hiding the tab bar.
- Release signing, code shrinking, CI.
- Backup: Android's automatic backup stays on, unchanged. F10 revisits it with sync.

## Named risks

| Risk | Caught by |
|---|---|
| Versions don't build together, or KSP and Room 3 fail with Kotlin 2.5.0 | Throwaway database in task 1: builds, then writes and reads a row on the emulator. Fallback: lower Kotlin first, and record why |
| Throwaway code gets committed | Task 1's "done when", and the reviewer checks for `room3` or `ksp` in the diff |
| Back exits from the wrong tab, or gets stuck on Home | Navigator unit tests; trial steps 3 and 4 |
| Current tab is lost when Android closes the app | Agent check with "Don't keep activities" on the emulator; trial step 5 |
| Archivo's wide style silently falls back to normal width | Screenshot compared with `screenshots/Playlists.png` on the emulator; trial step 1 |
| White flash at launch | Trial step 1, with the phone in light mode |
| Portrait lock is ignored on large screens (Android 16 and later) | Layout uses available width, no fixed phone size; agent resizes the emulator once |
| Deleting old code takes the launcher icon or app ID with it | Trial step 1; reviewer checks both are unchanged |

## Trial checklist
On your phone, after installing:
1. Put the phone in light mode and open the app. It opens black with no white flash, under the same icon and name. Titles are wide and heavy, like the mockups.
2. Tap each tab. The white pill moves, and only the selected tab shows its name.
3. From History, press back. You land on Home.
4. Press back on Home. The app closes.
5. Open Playlists, switch to other apps for a while, and return. You are still on Playlists.
6. Turn the phone sideways. The app stays upright.
7. Set system text to its largest. Titles and the tab bar are still usable.
