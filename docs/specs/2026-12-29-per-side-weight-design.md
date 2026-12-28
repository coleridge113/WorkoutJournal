# F21: Weight per side, with a bar

Design approved by the user in a design chat, 2026-12-29. The open points were settled the same day: the user accepted all nine recommendations and asked for no further approval of this spec or the plan. Database and cloud format changes are approved.

Mockup, three working screens (private to the user): https://claude.ai/artifact/Q7vKGmX3v93HqD4zrESCp2

## Goal
On a barbell lift you type the plates on one side, and the app works out the total, bar included. This replaces the "no bar weight" decision and the "Bar weight, per-side entry" out-of-scope line of [mixed units](2026-12-28-mixed-units-design.md); the rest of that spec holds, its words (*shown unit*, *main box*, *other box*, *part*) included.

## Decisions

**User, in the design chat**
- A toggle, off by default and remembered per exercise with the bar. Tapping it keeps the total. Rejected: reading the number in the box as one side, because the box is usually pre-filled with last time's total.
- Barbell exercises start with the Olympic bar, others with no bar. No toggle for exercises that use body weight.
- Changing the bar keeps the plates, so the total changes. Sets already logged keep their weight.
- Sets save the total, as now. Volume, bests, the lift page and history don't change.

**User, accepted when planning**
1. The bar counts in the main part, whatever unit it was made in. The other box holds plates only. Rejected: a bar with its own unit, because nearly every set would be marked as mixed where bar and plates differ.
2. A filled-in weight whose main part is lighter than the bar is raised to it. The other part gives way first, so the total stays where it can. What is shown is what Log saves. Rejected: 0 per side beside a total below the bar.
3. The set panel (correcting, past workouts, a missed set) has the toggle and bar too, starting from the exercise's. Changed there, they count for that set only. Rejected: remembering them, because correcting an old set would change the next workout.
4. The playlist's plan stays a total. Rejected: per side there too, a second place to manage the bar for a number rarely changed.
5. The heavier hint names both: "102.5 kg, 41.25 per side". It steps as + does. Rejected: the total alone.
6. Bars in lb: 45, 35, 25, no bar, or typed. Rejected: the kg bars converted.
7. "Barbell" is the built-in list's own equipment. Some EZ-bar and Smith lifts are filed there and start at 20 kg; own exercises have no equipment, so they start with no bar. Rejected: guessing from names.
8. A bar never picked follows the shown unit: 20 kg or 45 lb. A picked one keeps its grams. Rejected: fixing 20 kg at the start, shown as 44.1 lb.
9. If remembering fails, the choice stays for the open workout, with "Couldn't save. Try again." Rejected: switching back, which would change the plates on screen.

**Decided while writing**
10. Opening a logged set never changes it: where its main part is lighter than the bar, the panel starts with the toggle off. Rejected: raising it as in 2, because opening and saving would alter a logged weight.
11. The bar sheet changes the boxes at once and is saved when it closes. Rejected: a save for each step, one upload mark each.
12. Inside the set panel the bar choices open in place. Rejected: a sheet on top of a sheet.
13. With a mixed weight the hint gives the total only, as now. Rejected: both sides, too long for one line.

## Behaviour

### The numbers
- Main part = bar + 2 × the main box. Other part = 2 × the other box. Total = both.
- − and + move one side by 1.25 kg, or to the next multiple of 2.5 lb. The other box and the bar stay as they are. The box can't go below 0.
- A typed side is doubled before it is rounded to the gram, so 45 lb per side weighs what 90 lb does.
- Text that reads the same as the side it replaces changes nothing, as for totals.
- A blank weight stays blank when the toggle or bar changes. An emptied main box is blank, or the bar alone if the other box holds something. 0 per side is the empty bar.
- The 1,000 kg limit is for the total, bar included. A bar is 0 to 100 kg.
- A side is rounded to be shown (0.01 kg, 0.1 lb), so for a weight that wasn't typed per side the sum under it can be one of those off. The total is right.
- Text being typed is read in the mode, bar and unit its box had when it was tapped. The toggle and the bar button commit it first.
- Turning the toggle off, or changing the bar, keeps the weight then shown for the next set, even one raised by decision 2.

### Where it applies
| Place | What it does |
|---|---|
| Workout boxes, warm-ups included | Toggle and bar, remembered. Raised by decision 2 |
| Next set, after a log or undo | Filled in as now, shown per side |
| Set panel, all its uses | Decisions 3 and 10. A blank new set starts as the exercise does |
| A past-workout draft | Keeps the toggle and bar from when it was filled in, as it does the unit. An older app's draft reads as off |
| Heavier hint and its tap | Decisions 5 and 13. Hidden if last time's weight had to be raised |
| "Last" column, logged rows, tiles, history, Finish, plan | Totals, unchanged |
| An exercise that starts using body weight | Toggle gone, weights as totals. What was remembered is kept |

### Every place it is saved or copied
Two columns on `exercise`: `perSide` (0) and `barGrams` (empty: never picked; 0: no bar).

| Place | Rule |
|---|---|
| Migration 6 to 7 | Off and empty for every row |
| Remembering | Both in one statement, marked for upload in the same transaction; nothing when unchanged. The toggle alone doesn't pick a bar |
| Exercise list seeder, share, note, unit, edit, rename, delete | Unchanged by them |
| Reading for upload | Own exercises always. A built-in has a document also when either is set |
| Parsing, format 5 | Absent or null: off, never picked. A bar outside 0 to 100 kg is dropped. Another type fails, as other fields do |
| Merge | Whole with the item, own and built-in |

Formats 1 to 4 read as off and never picked. `firestore.rules` needs no change: 5 over 4 passes.

### Screens
- **Workout.** Under the boxes, in one row that wraps: **2× per side**, **Bar 20 kg** (or **No bar**) while it is on, and **Add lb**. The boxes read "kg per side" and "lb per side". Under the row: "**100 kg total**  20 bar + 2 × 40". Mixed: "20 bar + 2 × 40 kg + 2 × 10 lb". No bar: "2 × 40". Nothing while the weight is blank. Then the hint.
- **Bar weight** sheet: the exercise's name, four choices, "Or set your own, in kg" with − and + (0.5 kg or 1 lb), "Remembered for this exercise. Sets you already logged keep their weight.", **Done**. Choices: 20 Olympic bar, 15 Women's Olympic, 10 Light bar, No bar (Plates only); in lb 45, 35, 25.
- **Set panel.** The same row and total; the bar choices open under it, with "For this set only."
- Read aloud: the toggle as a switch, "Weight per side"; each box with its unit and "per side".

## Out of scope
Per side in the plan, plate suggestions, saving the bar with each set, showing plates in history, a default bar in Settings, different weights on each side.

## Named risks

"Break" is made on purpose, seen to fail the test, then undone. The build records each.

| # | Risk | Caught by | Break that proves it |
|---|---|---|---|
| R1 | The migration loses or changes data | Migration tests from versions 1 to 6: every old column of every row; new ones 0 and empty | Fill `barGrams` with 0; delete unfinished workouts in it |
| R2 | The migration stops halfway | Test: `barGrams` is there already, so the second statement fails. Still version 6, no `perSide`, rows as before; then it upgrades | Catch the second statement's error |
| R3 | The toggle changes the weight | Tests over many weights, bars and both units: on and off gives the same grams, parts included, unless it was below the bar | Rebuild the total from the shown side |
| R4 | Log saves another weight than is shown | View model tests through `log()`: raised, typed and logged in one tap, warm-up, mixed, after the toggle, after a bar change | Raise only for display |
| R5 | A bar change is read with the old bar, so plates change | Test: bar changed, then + at once, before the database answers: plates as shown | Take the bar from the last read |
| R6 | Opening and saving an old set changes it | Tests for each panel use: below, at and above the bar; mixed; nothing written when nothing was changed | Drop decision 10 |
| R7 | Text is read in the wrong mode | Tests: toggle, bar and a merge each change while each box is typed | Read it by the mode at commit |
| R8 | The toggle or bar is lost on the way to the cloud and back | `SyncCoverageTest`, parser, reader and merger tests, into an empty phone too | Leave each field out of writing, reading and the built-in's merge |
| R9 | Older documents stop the merge, or an older app overwrites | Parser tests for formats 1 to 4; every document goes up as 5; the rule on Firebase's emulator, 5 over 4 and 4 over 5 | Read either field as required; send format 4 |
| R10 | A choice never goes up, or another write wipes it | `SyncMarksTest`; tests that the seeder, share, note, unit, edit and rename leave both | Drop the mark; save the whole entry in a share correction |
| R11 | The choice is lost or reversed by quick taps or a failed save | View model tests: two taps in a row end as last tapped; a failed save keeps the screen's choice and says so | Write outside the queue; drop the screen's copy on failure |
| R12 | Body-weight lifts read a bar that isn't there | Tests: share above 0 with the toggle remembered: totals, no toggle; share back to 0: back as it was | Drop the check |
| R13 | An older draft can't be read, so it is lost | Test with today's saved text | Make the new field required |

## Actions that can't be undone
- **Opening the app once** moves the phone's database to version 7. Older builds, `main` included, can't open it any more; uninstalling to go back would erase the phone's data.
- **The first upload** puts format 5 in the cloud. Older apps on that account stop syncing until updated.

## Trial checklist
Your phone, once you accept the two lines above.
1. Start a workout with a barbell lift last done at 100 kg. Tap **2× per side**: 40, "100 kg total", "20 bar + 2 × 40". Tap it again: 100. Turn it back on.
2. Step up once: 41.25, total 102.5. Type 45 and log: the row reads 110.
3. Tap **Bar**, pick 15: still 45 per side, total 105. The logged set stays 110.
4. Tap **Add lb**, type 10: the sum has both, and the total is right.
5. Leave and start that exercise again: the toggle and bar are as you left them. Another barbell lift is still off.
6. Tap a logged set: it opens per side. Change its bar and save: only that set changes.
7. Correct a set in History, and add a past workout: the same.
8. A pull-up or dip has no toggle. An exercise set to lbs starts with a 45 lb bar.
