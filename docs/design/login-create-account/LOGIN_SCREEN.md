# Log in screen spec

Where returning users of **Workout Journal** sign in. It is design "Login A, Password".

**How to read it**
- Rules with no label come from the approved design.
- **[Proposed]** marks a rule the owner hasn't confirmed. Use it as the default.
- **Ask the owner first** lists what to settle before you start.

The matching screen is in `CREATE_ACCOUNT_SCREEN.md`. Build the shared parts once and use them in both.

## Files

| File | Use |
| --- | --- |
| `logo.svg` | The logo. Use this file and don't redraw it. |
| `login-screenshot.png` | The finished screen at 390 × 844. Match this. |
| `login-mockup.dc.html` | The design source, for exact values. It needs a design tool's `support.js` (not included), so it won't run on its own. |

## Ask the owner first

1. **Is logging in required?** This design has no way to skip it, so the default is required. If it becomes optional, the screen needs a "Continue without an account" link.
2. **Platform:** iPhone, Android or web? This decides how Google and Apple login are set up.
3. **Sign-in service:** which one stores the accounts?

## Changes to the earlier specs

This screen came after `APP_FLOW.md` and `SPLASH_SCREEN.md`. Where they disagree about accounts, follow this document:

| Earlier spec | Now |
| --- | --- |
| `APP_FLOW.md` lists accounts as not in the first version | Accounts are in the first version |
| `SPLASH_SCREEN.md` always goes to Home, or to an unfinished workout | It does that only if the user is logged in. Otherwise it goes to Log in |

## Layout

Designed for a 390 × 844 screen. Sizes are in px at 1×: use pt on iOS and dp on Android. Background is `#000000`. Side margins are 20. Everything is in one column, in this order:

| Element | Position and size | Style |
| --- | --- | --- |
| Logo | Centered across, in a 126 × 68 box. For how high, see Vertical position | `logo.svg`, not stretched |
| Heading, "Log in" | 24 below the logo, centered | 40 / 44, weight 850, width 115%, spacing −0.035 em, white |
| Email label | 32 below the heading, left-aligned | 15 / 20, weight 600, white |
| Email field | 6 below its label, full width, 56 high | See Fields |
| Password label | 14 below the email field | Same as the email label |
| Password field | 6 below its label, full width, 56 high | See Fields |
| Forgot password? | 4 below the password field, right-aligned, 44 high | 15, weight 600, white, underlined |
| Main button, "Log in" | 10 below that, full width, 60 high | See Buttons |
| "or" | 22 below the main button, centered | 14 / 20, `#A3A3A3` |
| Continue with Google | 12 below "or", full width, 52 high | See Buttons |
| Continue with Apple | 10 below Google, full width, 52 high | See Buttons |
| Bottom line | Centered, 24 from the bottom, 44 high | 16, `#A3A3A3`. The link is white, weight 700, underlined |

### Vertical position

- Everything from the logo to the last button or note is centered between the top of the screen and the top of the bottom line. The bottom line stays where it is.
- The logo is never higher than 8 below the status bar. Content that doesn't fit scrolls, with at least 12 above the bottom line.
- With the keyboard open, the space above the logo closes up.
- An error moves only what is below it. The logo doesn't move.

The screenshot and mockup predate this: they have the logo 60 from the top, 24 under the heading and 14 around "Forgot password?". Where they differ, this document wins.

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

## Behavior

### Where things lead

| Tap | Goes to |
| --- | --- |
| Log in, when successful | Home |
| Continue with Google or Apple, when successful | Home |
| Create account | Create account screen |
| Forgot password? | Password reset. **Not designed yet, ask the owner** |

- **[Proposed]** After login, the back button doesn't return here.
- **[Proposed]** Users stay logged in until they log out. If a login expires, show this screen again without deleting unsynced workouts.
- **[Proposed]** Moving between Log in and Create account keeps the typed email and clears the password.

### Checking the form

Check when **Log in** is tapped, not while typing. Ignore spaces around the email. Show all field errors together, and clear each one when its field is edited.

| Problem | Message | Where |
| --- | --- | --- |
| Email is empty | Enter your email | Under email |
| Email isn't valid | Check your email, like name@example.com | Under email |
| Password is empty | Enter your password | Under password |

- Don't apply the 8-character rule here. The server decides whether the password is right.
- **[Proposed]** Move to the first field with an error.

### While logging in [Proposed]

- The main button reads "Logging in…", and all buttons and fields are disabled so nothing is sent twice.
- If it fails, keep the email and password as typed.

### Errors after sending [Proposed]

| Problem | Message |
| --- | --- |
| Wrong email or password | Email or password is incorrect. |
| Too many tries | Too many tries. Wait a few minutes and try again. |
| No internet | Can't connect. Check your internet and try again. |
| Anything else | Something went wrong. Try again. |

These go directly above the main button, in the same style as field errors.

Use the same message whether the email or the password is wrong, so nobody can use it to find out who has an account.

### Keyboard

- Email opens the email keyboard, with no automatic capitals or spelling correction.
- Allow password managers and pasting. Mark the fields as `email` and `current-password` so they can be filled in.
- **[Proposed]** "Next" on the email keyboard moves to the password. "Done" on the password logs in.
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
- Limit repeated login attempts on the server.

## Accessibility

- Connect each label and error to its field. Announce errors as they appear.
- "Show" is read as "Show password", and "Hide" as "Hide password".
- Reading order: logo ("Workout Journal"), heading, email, password, Show, Forgot password, Log in, Google, Apple, bottom link.
- Everything you can tap is at least 44 × 44.
- Text grows with the system text size, except the logo.

## Done when

- [ ] The screen matches `login-screenshot.png` at 390 × 844.
- [ ] Empty and invalid fields show the messages above, and each clears when edited.
- [ ] A correct email and password open Home. A wrong one shows the same message for either mistake.
- [ ] Tapping Log in twice quickly sends one request.
- [ ] With no internet, the message appears and the typed text is kept.
- [ ] Google and Apple work, and canceling shows no error.
- [ ] A password manager can fill in both fields.
- [ ] Reopening the app while logged in skips this screen.
- [ ] Nothing is cut off on a 320 px wide phone, with large text, or with the keyboard open.
- [ ] The form can be completed with a screen reader.
