# Handover: Lift page

A new screen for the Android app. It shows one exercise over time and answers: **"Am I getting stronger at this, and what should I try to beat next time?"**

The owner chose this layout ("Layout 1, Trend first"). Rules with no label come from the owner's brief or the approved layout. **[Proposed]** marks a detail filled in while designing: use it as the default. The ones that change the numbers people see are under **Confirm with the owner**.

## The main choice

The chart comes first, under a heading that states the answer, such as "Up 6.5 kg in 3 months". The rejected layout led with the best set in large type and showed best reps as five tiles. The tiles looked like buttons, and a sixth weight didn't fit.

## Files

| Screenshot | State |
| --- | --- |
| `a-bench-press.png` | A. Normal, before scrolling |
| `a-bench-press-full.png` | A. Full length. This picture is scaled down to 346 px wide, so don't measure from it |
| `b-one-session.png` | B. One session |
| `c-pull-up.png` | C. Body-weight exercise with no added weight |
| `d-long-name.png` | D. Long name |
| `chart-sizes.png` | The chart with 2, 28 and 200 sessions, and with a point tapped |

- Screenshots are in `screenshots/`. `mockups/` has the design source for each, for exact values. The sources need a design tool's `support.js` (not included), so they won't run on their own.
- They are drawn 390 wide. On wider screens, the content and chart fill the width between the 20 dp margins.
- All data is sample data. For Bench press, only the best set, best reps and latest five sessions came from the owner.
- Reuse the app's existing colors, type styles and components. If this document and the app's `STYLE.md` differ on a shared style, follow `STYLE.md`.

## Confirm with the owner

1. **Best set** is the set with the highest estimated one-rep max, so it always matches the estimate below it. The Lifts list shows the *heaviest* set, so the two can differ: 80 kg × 1 is heavier, but 75 kg × 5 has the higher estimate.
2. **The estimate** uses weight × (1 + reps ÷ 30). This gives the owner's 87.5 kg for 75 kg × 5. Two exceptions: one rep counts as the weight itself, and more than 12 reps count as 12, because the formula runs too high for long sets.
3. **"In 3 months"** compares two 30-day periods, explained under The heading.
4. **Body-weight exercises with added weight** switch from reps to an estimate, explained under State C.

## Where it sits

- Opens from an exercise in History > Lifts. It slides in over the tab bar, like Workout detail.
- Back arrow or back swipe returns to Lifts, at the same scroll position.
- Tapping a session opens its Workout detail page. Back from there returns here, at the same scroll position.
- Read only. No menu, editing, goals or sharing.
- **[Proposed]** If sets change in Workout detail, this page updates on return. If the exercise has no sessions left, close this page too.

## Layout

20 dp side margins. The page scrolls, including the back button. From top to bottom:

| Part | Spec |
| --- | --- |
| Back button | 48 dp, moved 12 dp outward, 10 dp below the status bar |
| Name | 16 below. Headline large, 34 / 44, weight 850, width 115% |
| Session count | 4 below. 14 / 20, `#A3A3A3` |
| Best set | 14 below. Row at least 56 high |
| Estimated one-rep max | Directly below. Row at least 48 high |
| Progress | New section |
| Best reps at each weight | New section |
| Sessions | New section |

**New section:** 16 dp space, a 1 dp divider in `#242424`, 14 dp space, then a heading in Title medium (17 / 23, weight 700).

**Best set and estimate rows:** label on the left (16 / 22, white), value on the right (Headline small, 24 / 28, weight 800, width 112%). The best set's date is under its label, 14 / 20, `#A3A3A3`. Keep values on one line. If a value doesn't fit, such as "165.5 lb × 12" beside a long label, the label wraps.

**Best reps rows:** at least 48 high, 4 dp below the heading. Weight on the left (17 / 23, weight 400), reps on the right (17 / 23, weight 700), both white. Not tappable, no dividers.

**Session rows:** 11 dp padding above and below, about 67 high. The whole row is one button.
- First line: date on the left, playlist on the right, 14 / 20, `#A3A3A3`. A long playlist name is cut with "…". The date never is.
- Second line, 2 dp below: the sets, 17 / 23, weight 700, white. Many sets wrap onto more lines.

**Page bottom:** 20 dp below the last item, plus the system navigation area.

No orange, or any color other than black, white and grey.

## Exact wording

| Where | Text |
| --- | --- |
| Session count | 28 sessions since March 2026 |
| Session count, one session | 1 session, Wed 23 Dec |
| Rows | Best set / Estimated one-rep max |
| Under the progress heading | Estimated one-rep max, every session |
| Same, combined by week or month | Estimated one-rep max, best each week / best each month |
| Same, chart of reps | Most reps in one set, every session |
| Line on the chart | Best |
| Section headings | Best reps at each weight / Sessions |
| Beside the Sessions heading | kg × reps, or lb × reps. 13 / 18, `#A3A3A3` |
| Buttons | Show all 28 sessions / Show all 14 weights |

- Dates read "Wed 23 Dec", with the year only if it isn't this year. The session count always has the year for its month.
- Weights use the app's setting, kg or lb, and the app's normal number format. **[Proposed]** Estimates and changes are rounded to the nearest 0.5 kg or 1 lb, and halfway values round up (83.25 kg shows as 83.5 kg). Round only what is shown, not the values used to compare or draw.
- Sets in session rows have no unit, like Workout detail. A single rep reads "1 rep".

### The heading [Proposed]

| Situation | Heading |
| --- | --- |
| Higher | Up 6.5 kg in 3 months |
| Lower | Down 2.5 kg in 3 months |
| Same after rounding | No change in 3 months |
| Less than 3 months of history | Up 3 kg since October |
| Same, all within one month | Up 2.5 kg since 16 Dec |
| Chart of reps | Up 3 reps in 3 months |

How to work it out:
1. **Now** = the best session value in the 30 days ending on the latest session.
2. **Before** = the best value in the 30 days ending 90 days before the latest session.
3. If there were no sessions in that earlier period, use the last session before it.
4. If there is nothing that old, compare the latest session with the first one and use "since".

Count from the latest session, not from today, so a break from training doesn't empty the comparison.

## The chart

One white line. No time range and no choice of what to plot: it always shows the whole history.

**What it plots:** the best estimate from each session. Sessions are placed by date, so gaps in training show as gaps.

**Size:** 220 dp high, 12 dp below the caption. The plot has 38 dp on the left for numbers, 22 dp above for the "Best" label, and 26 dp below for months.

| Part | Style |
| --- | --- |
| Line | 2 dp, white, straight between points |
| Points | 5.5 dp white dots. Show them only with 40 points or fewer |
| Latest point | 10 dp white dot, always shown |
| Best line | Dashed, 1 dp, `#A3A3A3`, across the top. "Best" above its left end in `#A3A3A3`, its value on the left in white, weight 700 |
| Guide lines | 1 dp, `#242424`, with values on the left in `#A3A3A3` |
| All chart text | 13 sp |

**Up and down**
- The top is the best value. The bottom is the lowest value, or the lowest guide line if that is lower. It doesn't start at zero, because small changes would disappear.
- **[Proposed]** Draw one to three guide lines at round values (steps of 1, 2, 5, 10, 20 or 50), none within 20 dp of the Best line.
- If all values are equal, draw a flat line on the Best line with no guide lines.

**Left to right**
- The first session is at the left edge and the latest at the right.
- **[Proposed]** Two to four month labels. If the history covers more than one calendar year, add the year: "Apr 25". If it's all within one month, label the first and last dates: "16 Dec".

**Number of sessions [Proposed]**

| Sessions | Each point is |
| --- | --- |
| 1 | No chart. See State B |
| 2 to 60 | One session |
| More than 60 | The best session of each week |
| More than 60, over more than 60 weeks | The best session of each month |

Weeks and months without a session have no point. The line joins the ones on either side.

**Tapping a point**
- Tapping anywhere on the chart selects the nearest point by date. Dragging sideways moves the selection. Dragging up or down scrolls the page.
- The selection is a 1 dp vertical line in `#A3A3A3` and a 16 dp ring (4 dp white line, black center).
- The caption under the heading becomes white and reads "Sat 17 Oct: 67.5 kg × 7, estimate 83.5 kg". For reps: "Sat 17 Oct: 10 reps". Keep the space for one line so the chart doesn't move. Let it wrap only if it has to.
- It opens nothing. Workouts open from the Sessions list.
- **[Proposed]** Tapping outside the chart clears the selection.

## Lists

**Best reps at each weight:** one row for each weight ever used, heaviest first, with the most reps done in one set. **[Proposed]** With more than five weights, show the heaviest five, then "Show all 14 weights".

**Sessions:** newest first. **[Proposed]** With more than five, show the latest five, then "Show all 28 sessions".

- Both buttons are plain text buttons, at least 48 high, label 15 / 20, weight 700, aligned left. They open the rest in place and then disappear.
- If the exercise was done twice in one workout, that is one session with all its sets.

## States

**A. Normal.** As above.

**B. One session.** The best set, estimate, best reps and session all show. The Progress section has the heading "Progress" and, in place of the caption and chart, "The chart starts after your second session." There is no empty chart.

**C. Body-weight exercise, never with added weight**
- Best set is the most reps: "12 reps".
- No estimated one-rep max row.
- The chart shows the most reps in one set per session, with whole numbers only.
- No "Best reps at each weight" section, because it would only repeat the best set.
- Sessions read "Body × 12, Body × 10, Body × 9", as in Workout detail. Nothing appears beside the Sessions heading.

**C, once any set has added weight [Proposed, not pictured]**
- Best set reads "+10 kg × 8".
- The estimate uses body weight plus added weight, then takes body weight off again: "+31.5 kg" for +10 kg × 8 at 70 kg. The chart plots this for every session, including those without added weight.
- Use the body weight saved with each set.
- Best reps rows read "+10 kg", with "Body weight" last.
- Sessions read "Body + 10 × 8", as in Workout detail.

**D. Long name.** If the name needs more than two lines at 34 sp, use Headline small (24 / 28) and let it wrap. Never cut it.

**Loading and failure.** Use the app's existing pattern: "Couldn't load your workouts." with "Try again".

## Accessibility

- Tap targets are at least 48 dp.
- The chart is one adjustable control. Its label sums it up: "Estimated one-rep max, 28 sessions, up 6.5 kg in 3 months. Best 87.5 kg." Swiping up or down moves between points and reads the same text as the caption.
- Each session row is read as one button: "Wed 23 Dec, Push day, 75 × 5, 72.5 × 6, 72.5 × 5. Open workout".
- Section titles are marked as headings.

## Examples to test against

| Set | Estimate |
| --- | --- |
| 75 kg × 5 | 87.5 kg |
| 72.5 kg × 6 | 87 kg |
| 67.5 kg × 7 | 83.5 kg |
| 40 kg × 10 | 53.5 kg |
| 100 kg × 1 | 100 kg |
| 60 kg × 20 | 84 kg, counted as 12 reps |

## Done when

- [ ] States A to D match their screenshots at 390 dp wide.
- [ ] Before scrolling, state A shows the best set, the estimate, the heading and the whole chart.
- [ ] The chart is readable with 2, 28 and 200 sessions, and with all values equal.
- [ ] With one session there is no chart, and nothing looks missing.
- [ ] Up, down and no change all read correctly, also with less than 3 months of history.
- [ ] Tapping and dragging on the chart picks the right session. Vertical drags still scroll.
- [ ] A session opens the right workout, and Back returns to the same place.
- [ ] Switching to lb changes every weight, and "165.5 lb × 12" fits on one line.
- [ ] No color other than black, white and grey.
- [ ] The page works with a screen reader.
