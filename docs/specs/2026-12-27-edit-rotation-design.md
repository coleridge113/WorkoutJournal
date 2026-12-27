# Edit rotation: design

Feature F07. Look: `docs/design/screens/Rotation.dc.html`. Rules: `docs/design/APP_FLOW.md`. Where they differ, this spec wins, and the build updates `APP_FLOW.md` to match.

## Goal
**Edit** on the Playlists tab's rotation card opens a page where you reorder the rotation, remove places, add playlists (more than once if you like) and choose what's next, with the next six workouts shown as you edit.

## Decisions

| Decision | Rejected | Why |
|---|---|---|
| Every change saves at once; Back leaves | The mockup's "Save rotation" button | Same as the playlist page; no "Discard changes?" question |
| Drag by a handle to reorder | The mockup's up and down arrows | Same as the playlist page; quicker over several places |
| ✕ removes without asking | Ask first | The playlist stays, and adding it back takes one tap |
| The last place can be removed | Keep at least one | An empty rotation already works everywhere |
| With an empty rotation, the card on Playlists stays and Home shows a card, both leading here | Hide both, as now | There would be no way back to this page |
| One button per playlist, A to Z | A picker page; the list's own order | One tap; buttons must not move as you edit |
| The whole page scrolls | "Add" and "Coming up" pinned at the bottom | Many playlists would squeeze the list |
| "Coming up" uses full names | "Pull, Legs" as in the mockup | Your own names can't be shortened safely |

## Behaviour

**Page, top to bottom.** Back arrow; "Rotation"; "Miss a day and it waits for you. Tap a playlist to make it next."; the list; "Add to rotation" with the buttons; "Coming up" with the next six. No tab bar.

**List.** One row per place: name, "Next" on the one that is next, drag handle, ✕. The next row is white with black text, the others `#111111`. Long names wrap and the row grows.
- **Tap a row:** it becomes next. Tapping the next one does nothing.
- **Drag:** starts at once from the handle, and the page scrolls at its edges. The order saves on release. "Next" stays with its row.
- **✕:** the row goes. If it was next, the one after it becomes next, or the first if it was last.
- A playlist that appears twice has two separate rows. Every action touches only the row used.

**Add to rotation.** Every playlist that isn't deleted, A to Z ignoring capitals, whether or not it is in the rotation. A tap adds it to the end. In an empty rotation it becomes next.

**Coming up.** Six full names separated by commas, starting with the next one and going round again: with Push, Pull, Legs and Pull next, "Pull day, Leg day, Push day, Pull day, Leg day, Push day". It follows a drag as it happens.

**Empty rotation.** No list. "Coming up" says "Add a playlist to start your rotation."
- **Playlists tab:** the rotation card stays, with that line and **Edit**.
- **Home:** a card with that line and **Edit rotation**, which opens this page over the Playlists tab, so Back goes to Playlists. An unfinished workout's **Resume** card still comes first.
- With no playlists at all, both tabs show the first-playlist offer, as now.

**Edit.** An underlined link on the right of the card, like "Change" on Home, at least 44 dp. The rest of the card isn't tappable.

**Other screens.** Home, Playlists and Finish read the same saved rotation, so they follow at once. An unfinished workout isn't affected; finishing it moves the rotation as it stands then.

**Loading and failure.** Nothing shows under the heading until the rotation is read. If a change can't be saved, the saved rotation shows again with "Couldn't save. Try again." under the heading, until the next change.

**Accessibility.** The list is spoken as "Pull day, next". Rows offer "Move Pull day up" and "Move Pull day down" as actions, without the one that doesn't apply. ✕ is "Remove Pull day from your rotation"; an add button is "Add Pull day to your rotation". "Coming up" is announced when it changes, but not during a drag.

**Data.** No schema change and no new library.

## Out of scope
- Undo, rest days, more than one rotation.
- Creating a playlist from this page.

## Named risks

| Risk | Caught by |
|---|---|
| Quick taps or drags save in the wrong order | One lock taken by every rotation edit; view model tests with slow saves; trial step 3 |
| An action hits the wrong copy of a repeated playlist | Actions use the place's id, never the playlist's; database tests with repeats; trial step 4 |
| "Next" points at a removed place, so Home shows nothing | List and marker change in one transaction; database tests removing the next, last and only place; separate review of the data task |
| A playlist deleted in the meantime is added back | The add checks it still exists, in the same transaction; database test |
| A failed save leaves the page showing an order that isn't saved | View model tests with failing saves |
| The page can't be reached with an empty rotation | View model tests for both empty cards; trial step 5 |

## Trial checklist
1. Playlists, **Edit**. Tap another playlist: it turns white, "Coming up" starts with it, and Home shows it.
2. Drag a row to a new place, go back, and open the page again: the order is kept.
3. Tap several rows, add and remove quickly, then leave at once. Reopen: it is as you left it.
4. Add a playlist that is already there, make the second one next, and remove the first. The second is still next.
5. Remove everything. Playlists and Home both offer a way back. Add one playlist: it is next.
6. Finish a workout of the playlist that is next: the rotation moves on in the new order.
