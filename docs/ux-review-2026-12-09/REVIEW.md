<!-- Phone audit of the 5.26.0 release, written by the PC session that drives the USB phone. Screenshots named in the
     tables (r1-06 and so on) are in shots/ beside this file, those the findings point to. The comparison across releases
     is the owner's tracker artifact: https://claude.ai/artifact/RCBcc84aBQ33YRkSBUP3rg -->
# SunWhere 5.26.0 (+162): Ali test, 2026-12-09

**Phone:** Samsung Note 8 (SM-N950F), 720x1480, Android 9.

**APK:** from release android-v5.26.0+162, sha256 checked against the release page (171c13ca…bfba). It was installed with `adb install -r`, then `pm clear` for a new-install start, as the brief asks. That deleted the old key and the earlier rounds' test shots.

**The brief:** the other session's six tasks, following docs/ali-on-a-phone.md at android-v5.26.0+162. Ali (Haiku) drove the phone itself, using only screenshots and the uiautomator list of what can be pressed: no code, no CLAUDE.md. The logs are ali-round1/2/3-log.md, with screenshots in shots\r1-*, r2-*, r3-*.

**Round 1 (blind):** tasks 1 and 2, the viewfinder, and Back.

**Round 2 (told the design):** every mode, turning the phone, and the short phone check (task 6).

**Round 3 (account, tasks 3–4):** run on a **test copy** of the app against a **local copy of the server**, because Claude may not type passwords on the real server. The copy is the same 5.26.0 code with its own app id and plain HTTP to localhost.

**Crashes:** none in any round (`logcat -b crash` empty).

The lead session checked every finding below against its screenshot, and against the code where it says so. The **App / Driver** column says whether it's the app or the adb driver.

## Tasks

| # | Task | Result |
|---|---|---|
| 1 | Fresh install; sunset of a landmark with Find the spot, saved, with a reminder | **Pass.** Amman Citadel, sunset 17:21, saved, "Reminder set". No permission dialogs. |
| 2 | AI planner with no key: "3 days in Amman" | **Pass.** It went through SunWhere's server on the first try in about 60 s, with no "Not found", "used up" or "not set up" message. The plan was saved as the trip "Amman, Dec 9 to 11", 7 shots. |
| 3 | Make an account; save two shots and one trip; remove one shot | **Pass** (on the test copy). "Ali Sync" was made with no email, after a "No email?" choice. Settings says "Your shots and trips are kept in your account too (not photos)". |
| 4 | Sign out, clear data, sign in: the kept shot and trip come back, the removed shot doesn't | **Pass, with a bug.** Roman Theatre and the trip "Amman test, Dec 10 to 11" came back, and King Abdullah I Mosque did not. But Saved stayed empty until the app was restarted (finding 2). |
| 5 | Back on every screen, against CLAUDE.md's Back table | **Pass.** Each press went one step back on every screen tried; on Home, Back leaves the app. |
| 6 | Phone check | **Mostly pass**, see below. |

## Findings, worst first

| # | Severity | Screen | What Ali did | What happened | Expected | Screenshot | App / Driver |
|---|---|---|---|---|---|---|---|
| 1 | MAJOR | Find the spot, search a place | Typed "Amman Citadel" | A light-blue tip card ("Tip: tap or search your subject…", with Use my location and How it works) sits over the results list, hiding the results under it, Amman Citadel included | The tip moves aside, or goes, while results show | r1-06 | App |
| 2 | MAJOR | Saved, right after signing in | Signed in on the emptied app and waited over 25 s | "Nothing saved yet" and "No trip yet". The shot and trip appeared only after the app was closed and opened again | Saved fills in by itself when the account's shots come down (the 5.18 note says "Saved reloads when shots come in") | r3-66, then r3-67, r3-68 | App |
| 3 | MAJOR | Line up a street, step 3 "When" (Moon) | Line it up, then pulled the sheet up | "No time in the coming year puts the moon on this line…" sits right above "Standing 52 m from the far end… clears the buildings" and "Move along the street". The head flips between "Working it out…" and "Hidden from here" | One answer at a time | r2-10, r2-11, r2-12 | App |
| 4 | MINOR | The viewfinder | Dragged the time to 15:12 | The orange head still says "Lined up · Today 16:37" while the line under the picture says "15:12 · 84 min before lined up" | Probably by design (the head is the answer and the line is the time shown), but Ali read it as wrong | r2-27 | App (design question) |
| 5 | MINOR | Trip's book | Made the trip "Amman test" (10–11 Dec) after saving a shot for 10 Dec | The book says "No shot on these days yet", and there's no way to add the shot | By 4.28.4 a shot joins a trip only when it is saved (`Trip.holds`, `tripFor`), so this is the design. But nothing offers to add the shots already on those days | r3-52, r3-69 | App (design gap) |
| 6 | MINOR | The trip just saved from the AI planner | Save the trip | The note says "Trip saved: 6 shots" and the book says 7. The 7th is the shot saved alone earlier that day, which joined the trip | Say "6 shots, and 1 you had" | r1-28 | App |
| 7 | MINOR | Line up a street, step 3 | Looked at the foot | A stray "Moon" map label sits on the system nav bar, bottom left. "Far end" and "Moon" labels overlap on the map | Nothing under the system bars | r2-12, r2-10 | App |
| 8 | MINOR | AI planner form | Scrolled the form | Content slides under the status bar (a cut orange outline behind the clock) | Content stops at the status bar | r2-53 | App |
| 9 | MINOR | Find the spot map | Double-tapped to zoom | It zooms, but also picks a new subject where tapped | A double tap only zooms | log B2 | App |
| 10 | MINOR | Shot cards vs the viewfinder | Read the times | The card says "Sunset · 17:21" (lined up, 1° up), while the viewfinder's ruler says "Sunset 17:32" | One word for the lined-up moment and another for sunset proper | r1-28, r1-37 | App |
| 11 | MINOR | New trip | New trip… | Asks only the name, then a date picker starting on today–+2. Setting 10–11 took two passes | One sheet with name and days | r3-45 to r3-51 | App |
| 12 | MINOR | Settings, Server address | Pressed Back in the box | It closes without saving, with no word | Fine, but say "not saved" | log | App |
| — | Driver | Find the spot and Line up maps | Dragged pins with `adb input swipe` | The pins landed 25–60% short of the drag's end | A swipe from adb isn't a finger; check by hand | r2-60 to r2-63 | **Driver** |
| — | Driver | Trip's book | Tapped the bin, then Undo about 3 s later | The Undo note had gone; the tap landed on the next row's bell | Undo stays about 4 s, and Ali's taps were seconds apart | r2-106, r2-107 | **Driver** (mostly) |
| — | Driver | Make an account | Typed name, then password | The password went into the name field when the keyboard moved the form; Ali retyped | Ali's tap coordinates went stale after the layout moved | log | **Driver** |

## Phone check (task 6)

1. **Keyboard: pass.** It stays open while typing, the field scrolls above it (Home's question, the planner's city and words, search, trip rename), and Back closes the keyboard first, then the screen. Renaming a shot wasn't tried, because every shot was inside a trip; the trip was renamed instead.
2. **Map: partly checked.**
   - Pinch: not possible over adb.
   - Double-tap zoom: works, but also re-picks the subject (finding 9).
   - The 3D key: works.
   - Pins under the finger: can't be judged over adb (driver).
   - Under the system bars: the stray label (finding 7).
3. **Finger sizes: pass.** The small keys (?, ⋮, the height ?, bell, pencil, bin, the viewfinder's Now clock) are 77–84 px, about 39–42 dp, which is under the 48 dp guideline. Every one still worked on the first tap. The tabs are 141 x 110 px.
4. **Turning: pass.** Home, Build the shot's step 2 and the trip's book each came back to the same screen and choices. The trip's book took about 4 s to turn the first time.

## What worked
- **No-key AI planner:** worked through SunWhere's server on the first try, with clear progress lines ("Claude is choosing what to shoot in Amman…", "Takes about a minute…").
- **First shot:** a fresh install to a saved sunset with a reminder, with no stops.
- **Account sync:** saved shots and trips come back after clearing data, and a removed shot stays removed. The note about photos and reminders not being kept is there.
- **Back:** right on every screen tried.
- **Turning the phone:** keeps the screen.
- **The keyboard:** behaves.
- **Stability:** no crashes in about 250 screenshots' worth of use.

## Left on the phone
- **The real app:** 5.26.0 with Ali's test data (the Amman trip, 7 shots) and no key. The data was cleared at the start, as the brief asks, so if you want your key back you'll need to enter it again in Settings.
- **The test copy:** uninstalled, the USB port forward removed, and the local server stopped.
- **Phone settings:** auto-rotate restored, and the screen turned off.
