# Settings: design

Feature F09. No mockup exists. Rules: `docs/design/APP_FLOW.md`. Where they differ, this spec wins, and the build updates `APP_FLOW.md` to match.

## Goal
A gear on Home opens Settings: kg or lbs, your body weight, and the default rest. Choosing lbs switches every weight in the app, shown, typed or read aloud, without changing anything saved.

## Decisions

**From the user, at kickoff**
- Settings holds the unit, body weight and default rest. It opens from a gear on Home.
- Lbs show one decimal. + and − go to the next multiple of 5: 137.8 → 140 or 135.
- A saved weight changes only when the user changes it. Opening, pre-filling or confirming one untouched keeps its exact grams.
- Totals, differences and lift figures switch too.
- No schema change and no new library. Neither is needed.

**From the user, 2026-12-27, during the build**
- Kg shows at most two decimals: 63,503 g reads "63.5 kg". The saved grams stay exact.

**Auto-decided in planning**

| # | Decision |
|---|---|
| 2 | Auto-decided: text that reads the same as the weight it replaces changes nothing. Rejected: converting whatever is in the box, because tapping 137.8 and leaving would turn 62,500 g into 62,505 g. |
| 3 | Auto-decided: differences are taken between the numbers as shown. Rejected: converting the difference in grams, because 62.5 kg against a typed 137.8 lb would read "+0 lb" and hide a change in reps. Totals already work this way. |
| 4 | Auto-decided: whole pounds for volumes. Rejected: one decimal, because kg volumes are whole and long totals wouldn't fit. |
| 5 | Auto-decided: "lb" beside numbers and in labels, "lbs" only as the choice in Settings. Rejected: "lbs" everywhere, because the kickoff example is "137.8 lb". |
| 6 | Auto-decided: one unit, read at launch and handed to every screen from the app's root. Rejected: a unit in each screen's state, because each of six ViewModels could be missed and stay in kg. |
| 7 | Auto-decided: the comparisons behind colors, "New best" and percents stay in grams. Rejected: comparing pounds, because switching units must not change history. |
| 8 | Auto-decided: body weight opens the question already used in a workout. Rejected: typing on the page, because that dialog already has the limits, the errors and a retry. |
| 9 | Auto-decided: the default rest has − and + of 15 seconds, 0 to 10 minutes, 0 is off, as for an exercise. Rejected: a typed number, because rest is stepped everywhere else. |
| 10 | Auto-decided: every change saves at once. Rejected: a Save button, because no other page has one. |

## Behaviour

**Gear.** On Home, right of the month's total. For someone new it is in the title row; if the month can't load, the "Home" title shows with it. It isn't there while Home is loading. At least 48 dp, read as "Settings".

**Page.** "Settings" with a back button; no tab bar. Three rows:
1. **Weight unit:** a switch with **kg** and **lbs**. The app changes at once.
2. **Body weight:** the value ("70 kg", "154.3 lb") or "Not set", with **Change**. Under it: "Counted in exercises that use your body weight. Past workouts keep the old value." Saving also corrects an unfinished workout's sets, as it does today.
3. **Default rest:** − "1:30" +, "Off" at 0. Under it: "For exercises without a rest of their own." A new value applies from the next set, in an unfinished workout too. A rest already running isn't changed.

While loading: only the title. A failed read: "Couldn't load your settings." with **Try again**. A failed save: the usual "Couldn't save. Try again.", and the control returns to what is saved.

**Kilograms.**
- A weight shows at most two decimals, rounded half up, and none it doesn't need: 62,500 g → 62.5; 63,503 g → 63.5.
- Typed kg is read to the nearest gram. Text that reads the same as the weight it replaces changes nothing: "63.5" left as it is stays 63,503 g.
- + and − step 2.5 kg from the number shown: 63.5 → 66 or 61; 62.5 → 65 or 60.
- Differences and lift figures are between the numbers shown, so 63,503 g against 63,500 g is no change.
- Volumes, colors, percents and "New best" are worked out as before.

**Pounds.** 1 lb = 453.59237 g.

| What | Rule | Example |
|---|---|---|
| A weight | One decimal, none when it is 0 | 62.5 kg → 137.8 lb; 63,503 g → 140 lb |
| A volume | Nearest whole pound, thousands separated | 6,830 kg → 15,058 lb |
| Still to lift | Rounded up, never 0 | 50 g → 1 lb |
| Typed | To the nearest gram, point or comma, same limits (0 to 1,000 kg, which reads 2204.6) | 140 → 63,503 g |
| + and − | From the number shown, to the next multiple of 5; not below 0. + from blank gives 5; − leaves blank | 140 → 145 or 135 |

- **Typing.** Tapping a weight and leaving, or logging with the box still open, keeps the exact grams. In a correction, typing back what was saved also returns the exact grams.
- **Body weight range:** "45 to 660 lb" in lbs; the limit itself stays 20 to 300 kg.
- **Lifts and Finish.** A change too small to show in the unit is no change: Lifts says "No change" with a level line, and Finish looks at reps instead.
- **Read aloud:** heatmap days, history rows, lifts and recent totals say the unit chosen.
- Plans made in kg show converted, and stay as saved until changed.

**If the unit can't be read** at launch, or not before the splash's limit, the app opens in kg (a restored app keeps the unit it had), and changes when the read arrives. Labels always say which unit is used, so a number is never typed under the wrong one.

## Out of scope
- Clearing the body weight, and a body weight history.
- A step of your own, or plate sizes.
- Editing finished workouts (F11). It reuses the weight rules, `SetPanel` and the unit from here.

## Named risks

| Risk | Caught by |
|---|---|
| **R1. A place still shows, types or says kg** | The kg-only functions are deleted, and the new ones need a unit, so a missed caller doesn't compile. A test reads `strings.xml` and the Kotlin sources (plan, task 4). Trial step 3 |
| **R2. Exact grams drift when nothing was changed** | Tests in lbs (62,500 g) and in kg (63,503 g): focus and leave, log with the box open, open and save a correction, save an untouched body weight. All keep the grams |
| **R3. A number is shown in one unit and read in the other**, saving a wrong weight | What is typed carries the unit of the screen that showed it; view model tests; own review of task 3 |
| **R4. Mixed histories give "+0 lb", "Up 0 lb" or a jagged line for no change** | Tests with 62,500 g against 62,505 g in lbs, and 63,503 g against 63,500 g in kg |
| **R5. A settings write undoes another setting, or quick taps land out of order** | Each write changes one column; writes share the workout's queue; database and view model tests; own review of task 2 |
| **R6. Body weight from Settings skips the unfinished workout's sets** | It calls the existing `setBodyWeight`; view model test; trial step 5 |
| **R7. The app opens in kg for a moment, then jumps to lbs** | The splash waits for the unit, also when an unfinished workout opens; launch tests |
| **R8. Longer numbers in lbs don't fit** | Look at Home, Finish, History and the workout dials in lbs on the emulator |

## Trial checklist
1. On Home, tap the gear and choose lbs. Go back: the total and the day under the heatmap are in lb.
2. Start a workout with a weight from last time: it shows with one decimal. Tap the number, leave it, and log the set. Then + goes to the next multiple of 5.
3. Look at Playlists, a playlist's page and one exercise's panel, both History views, and Finish: no kg anywhere.
4. Switch back to kg: the set you logged untouched has exactly its old weight.
5. With an unfinished workout that has a body-weight set, change your body weight in Settings, then resume: the volume has changed. Past workouts haven't.
6. Change the default rest. Log a set of an exercise without its own rest: it counts down from the new time.
7. Close the app fully and open it: your choices are kept.
