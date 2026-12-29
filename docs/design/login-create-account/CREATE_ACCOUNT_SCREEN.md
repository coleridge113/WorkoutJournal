# Create account screen spec

Where new users of **Workout Journal** sign up. It goes with design "Login A, Password".

**How to read it**
- Rules with no label come from the approved design.
- **[Proposed]** marks a rule the owner hasn't confirmed. Use it as the default.
- **Ask the owner first** lists what to settle before you start.

The matching screen is in `LOGIN_SCREEN.md`. Build the shared parts once and use them in both.

## Files

| File | Use |
| --- | --- |
| `logo.svg` | The logo. Use this file and don't redraw it. |
| `create-account-screenshot.png` | The finished screen at 390 × 844. Match this. |
| `create-account-mockup.dc.html` | The design source, for exact values. It needs a design tool's `support.js` (not included), so it won't run on its own. |

## Ask the owner first

1. **Email confirmation:** must new users confirm their email? No screen is designed for it. The default is to let them in right away and send a confirmation email in the background.
2. **Terms and privacy policy:** app stores require a privacy policy, and the design has no link to one here. Where should it go?
3. **Deleting an account:** Apple and Google both require a way to delete an account in apps that let you create one. There is no settings screen yet.
4. **Platform and sign-in service:** the same questions as in `LOGIN_SCREEN.md`.

## Layout

Designed for a 390 × 844 screen. Sizes are in px at 1×: use pt on iOS and dp on Android. Background is `#000000`. Side margins are 20. Everything is in one column, in this order:

| Element | Position and size | Style |
| --- | --- | --- |
| Logo | Centered across, in a 126 × 68 box. For how high, see Vertical position | `logo.svg`, not stretched |
| Heading, "Create account" | 24 below the logo, centered | 40 / 44, weight 850, width 115%, spacing −0.035 em, white |
| Email label | 32 below the heading, left-aligned | 15 / 20, weight 600, white |
| Email field | 6 below its label, full width, 56 high | See Fields |
| Password label | 14 below the email field | Same as the email label |
| Password field | 6 below its label, full width, 56 high | See Fields |
| Hint, "At least 8 characters" | 6 below the password field, left-aligned | 14 / 20, `#A3A3A3` |
| Main button, "Create account" | 18 below the hint, full width, 60 high | See Buttons |
| "or" | 22 below the main button, centered | 14 / 20, `#A3A3A3` |
| Continue with Google | 12 below "or", full width, 52 high | See Buttons |
| Continue with Apple | 10 below Google, full width, 52 high | See Buttons |
| Bottom line | Centered, 24 from the bottom, 44 high | 16, `#A3A3A3`. The link is white, weight 700, underlined |

### Vertical position

- Everything from the logo to the last button or note is centered between the top of the screen and the top of the bottom line. The bottom line stays where it is.
- The logo is never higher than 8 below the status bar. Content that doesn't fit scrolls, with at least 12 above the bottom line.
- With the keyboard open, the space above the logo closes up.
- An error moves only what is below it. The logo doesn't move.

The screenshot and mockup predate this: they have the logo 60 from the top, 24 under the heading. Where they differ, this document wins.

All text uses **Archivo** (variable font, on Google Fonts). Include it in the app. Text sizes are written as size / line height.

### Fields

| Part | Value |
| --- | --- |
| Background | `#111111` |
| Corner radius | 16 |
| Text | 17, white, 16 padding on the left |
| Border | 1.5, `#6B6B6B` |
| Border when selected | 2, white |
| Border with an error | 1.5, `#FFB3BD` |

- Labels always stay above the fields. Don't replace them with placeholder text.
- The password field has a **Show** / **Hide** text button inside it on the right, at least 60 × 44.
- An error appears 6 below its field: a small alert icon and a message, 14 / 20, `#FFB3BD`. Content below moves down to make room.

### Buttons

| Button | Style |
| --- | --- |
| Main button | White, black text, 18, weight 750, fully rounded |
| Google and Apple | Black, 1.5 border `#4A4A4A`, white text, 16, weight 650, fully rounded |

The Google and Apple buttons are plain text in the mockup. In the real app, follow each company's official button rules, including its logo.

Don't use orange for buttons, links or errors. Outside the logo, orange means workout volume in this app.

### Other screen sizes

- **[Proposed]** If the content doesn't fit, including with large text or errors showing, the screen scrolls and the bottom line follows the content.
- **[Proposed]** On tablets, keep the column 350 wide and centered.
- "Create account" almost fills the width at 390. On narrower phones, shrink the heading so it stays on one line and isn't cut off.

## Behavior

### Where things lead

| Tap | Goes to |
| --- | --- |
| Create account, when successful | Home, already logged in |
| Continue with Google or Apple, when successful | Home |
| Log in | Log in screen |

- **[Proposed]** After signing up, the back button doesn't return here.
- **[Proposed]** Moving between Create account and Log in keeps the typed email and clears the password.
- Home will be empty for a new user. That version isn't designed yet, so ask the owner what it should show.

### Checking the form

Check when **Create account** is tapped, not while typing. Ignore spaces around the email. Show all field errors together, and clear each one when its field is edited.

| Problem | Message | Where |
| --- | --- | --- |
| Email is empty | Enter your email | Under email |
| Email isn't valid | Check your email, like name@example.com | Under email |
| Password is empty or under 8 characters | Use at least 8 characters | Under password, replacing the hint |

- **[Proposed]** Allow passwords of at least 64 characters, with spaces and symbols. Don't require capitals, numbers or symbols.
- There is no "confirm password" field. The Show button does that job.
- **[Proposed]** Move to the first field with an error.

### While creating the account [Proposed]

- The main button reads "Creating account…", and all buttons and fields are disabled so nothing is sent twice.
- If it fails, keep the email and password as typed.

### Errors after sending [Proposed]

| Problem | Message |
| --- | --- |
| Email already has an account | This email already has an account. Log in instead. |
| Password is too common or known to be leaked | This password is easy to guess. Try another one. |
| No internet | Can't connect. Check your internet and try again. |
| Anything else | Something went wrong. Try again. |

The first goes under the email field, with "Log in" as a link that carries the email over. The second goes under the password field. The other two go directly above the main button, in the same style.

### Keyboard

- Email opens the email keyboard, with no automatic capitals or spelling correction.
- Allow password managers and pasting. Mark the fields as `email` and `new-password` so they can be filled in.
- **[Proposed]** "Next" on the email keyboard moves to the password. "Done" on the password creates the account.
- **[Proposed]** The selected field and its error always stay visible above the keyboard.
- **[Proposed]** Don't open the keyboard by itself when the screen appears.

### Google and Apple

- The same two buttons work for new and returning users. If there is no account yet, create one.
- On success, go to Home.
- **[Proposed]** If the user cancels, return to this screen with no error.
- **[Proposed]** If it fails, show "Couldn't connect to Google. Try again." or the same with Apple.
- **[Proposed]** If the email already belongs to a password account, don't create a second one. Ask the user to log in with their password first, then connect the two.

## Security

- Use an established sign-in service or library. Don't write your own password storage.
- Send everything over HTTPS. Never save or log the password on the device.
- Keep the login token in the device's secure storage (Keychain on iOS, Keystore-backed storage on Android). On the web, use a secure, HTTP-only cookie.
- Check the password rules on the server too, not only in the app.
- Limit repeated sign-ups on the server.

## Accessibility

- Connect each label and error to its field. Announce errors as they appear.
- "Show" is read as "Show password", and "Hide" as "Hide password".
- Reading order: logo ("Workout Journal"), heading, email, password, Show, hint, Create account, Google, Apple, bottom link.
- Everything you can tap is at least 44 × 44.
- Text grows with the system text size, except the logo.

## Done when

- [ ] The screen matches `create-account-screenshot.png` at 390 × 844.
- [ ] Empty, invalid and short entries show the messages above, and each clears when edited.
- [ ] The hint returns after the password error clears.
- [ ] A new email and valid password create one account and open Home, logged in.
- [ ] An email that is already used shows the message and a working Log in link.
- [ ] Tapping Create account twice quickly creates one account.
- [ ] With no internet, the message appears and the typed text is kept.
- [ ] Google and Apple work, and canceling shows no error.
- [ ] A password manager can suggest and save a password.
- [ ] The heading stays on one line and uncut on a 320 px wide phone.
- [ ] The form can be completed with large text, with the keyboard open, and with a screen reader.
