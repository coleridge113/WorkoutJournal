# "Time to go heavier" hint: design

Feature F17. Planned in an autopilot run, 2026-12-28. There is no mockup: it is built from the parts the workout screen already has. Rules for the app as a whole are in `docs/design/APP_FLOW.md`.

## Goal
The boxes start from last time's weight, so nothing nudges you to add any. When last time you did every planned set and rep at one weight, the workout screen says so in a line you can tap to fill in the next weight up.

"Set" below means a working set. Warm-ups count for nothing here.

## Decisions

**Accepted by the user at kickoff**
- It shows when last time hit every planned set and rep at the same weight.
- It is a line on the workout screen. Tapping it fills in the next weight, 2.5 kg or 5 lb up. It never changes anything by itself.
- Not for body-weight exercises without added weight, and not after a missed session.
- No database change.

**What the data can tell.** Every finished workout keeps its own copy of the planned sets and reps (`workout_exercise`), so what was planned last time is known, also for past workouts added later and those restored from the cloud. Two things it can't tell:
- *A swap halfway* cuts the plan to the sets done, so one set of three reads as "all done". Decision 1 covers it.
- *Planned reps are the playlist's starting numbers.* The app shows them only the first time, then starts from last time's reps. Someone who left the plan at 3 × 10 and does sets of 5 never sees the hint until they change the plan.

**Auto-decided**
1. Auto-decided: last time must meet the plan it had and today's plan too, whichever asks more. Rejected: only the plan it had, because of swaps halfway, and because 3 × 5 on a heavy day would suggest more weight for 3 × 12 in another playlist.
2. Auto-decided: "last time" is what the pre-fill uses, the latest finished workout with a set of this exercise, in any playlist. Rejected: the same playlist's last, because the hint would then speak of other numbers than the "Last" column.
3. Auto-decided: a missed session is a later finished workout that had the exercise in its list and no set of it. Rejected: a number of days without training, because the kickoff names none. A session that fell short of its plan never shows the hint either. Low confidence.
4. Auto-decided: only the planned sets are compared; extra ones after them may be lighter or shorter. Rejected: all sets, because a lighter extra set doesn't undo the planned ones.
5. Auto-decided: no planned reps, no hint. Rejected: comparing sets only, because "every rep" would be a guess.
6. Auto-decided: only before the first set. Rejected: on every set, because later sets already follow today's previous one.
7. Auto-decided: it shows while the weight box still holds last time's weight, so it goes once tapped or once you change the weight, and comes back if you return to it. Rejected: remembering that it was used, because that is one more thing to keep.
8. Auto-decided: under the two boxes. Rejected: above them, because they would jump when the line goes and a second tap would land in a box. Low confidence: with many sets it may need a scroll.
9. Auto-decided: only the weight is filled in; reps stay last time's. Rejected: going back to the planned reps, because the kickoff names only the weight.
10. Auto-decided: the step is the + button's. In lb that goes to the next multiple of 5 (137.8 → 140). Rejected: exactly 5 lb more, because the line and the button would disagree.
11. Auto-decided: not with a weight of 0, whatever the exercise. Rejected: suggesting 2.5 kg on a 0, because a 0 there usually means the weight wasn't noted.

## Behaviour

**When it shows.** All of these:
- The exercise has sets left, none logged today, and the warm-up switch is off.
- Last time's sets 1 to N are all there, at one and the same weight above 0 and below the 1,000 kg limit. N is the higher of the planned sets then and today.
- Each has at least the planned reps, then and today. Today's plan without reps asks for none.
- No missed session since.
- The weight box holds last time's weight.

**The line.** Under the weight and reps boxes, underlined like the screen's other text buttons, at least 48 dp high; it may wrap.
- "You hit every set last time. Try 62.5 kg"
- With body weight: "You hit every set last time. Try body weight + 12.5 kg"

The weight is in the app's unit and follows it.

**Tapping it** ends any typing, puts that weight in the box and hides the line. Nothing is saved until the set is logged. The next sets follow it, as they do any weight. A second quick tap does nothing.

**Warm-ups.** With the switch on, the line is hidden, since the boxes are the warm-up's. Once the warm-up is logged the boxes return to last time's numbers and the line is back.

**Undo and corrections.** Undoing today's only set brings it back. Correcting, adding or deleting a past workout can make it show or go, as it changes last time.

**Swapped and added exercises.** Swapped in today, an exercise goes by the reps it took over. Added today, it goes by the usual 3 × 10. Never logged, it has no last time and no hint.

## Out of scope
Rep ranges, a step per exercise, suggesting less weight, a setting to turn it off, showing it on Finish, History or the lift page or while adding a past workout, mixed units (F20).

## Named risks

| Risk | Caught by |
|---|---|
| R1 It shows when it shouldn't: a rep or set short, mixed weights, a swap halfway, another playlist's plan | Domain test for each |
| R2 The plan is read from another workout than the sets, or a missed session is overlooked | Database tests with two playlists, a skipped exercise, a warm-up only, a deleted and an added past workout |
| R3 A tap changes the wrong set or steps twice, or a warm-up gets the heavier weight | View model tests: double tap, warm-up on and off, after a logged set, typing |
| R4 The line and the filled-in weight differ in lb | View model test in lb from a kg weight; emulator walk |
| R5 An existing pre-fill changes | `PreFillTest` and the present view model tests stay as they are |

## Trial checklist
1. In a playlist, set an exercise to 2 sets of 5. Do both at the same weight and finish.
2. Start it again: the line is under the boxes. Leave it alone and nothing changes.
3. Tap it: the weight goes up 2.5 kg, or to the next 5 lb, and the line goes. Tap −: in kg it is back. In lb, − goes to the multiple of 5 below (135 to 130), so type last time's weight as the "Last" column shows it to bring the line back.
4. Turn the warm-up switch on and off: the line hides and returns.
5. Log set 1 at the new weight: set 2 starts from it, without a line.
6. Do one rep fewer in a set and finish. Next time there is no line.
7. A pull-up without added weight never shows it.
