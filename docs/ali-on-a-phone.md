# Running Ali on a real phone

Ali is a first-time-user tester: a small, fast Claude model (Haiku) that uses SunWhere as someone who has never
seen it would. Claude Code on your PC drives the phone over USB with `adb`. Ali never sees the code, only
screenshots and the list of what can be pressed.
(`AliDriver` in `app/src/test` is the same idea on a computer, without a phone.)

## Once: set up the PC and the phone

1. **PC:** install Android's platform-tools (it includes `adb`):
   https://developer.android.com/tools/releases/platform-tools. Unzip it and add its folder to `PATH`.
2. **Phone:** Settings › About phone › tap **Build number** 7 times to turn on Developer options. Then, in
   Settings › Developer options:
   - turn on **USB debugging**;
   - turn off **Window animation scale**, **Transition animation scale** and **Animator duration scale**
     (screenshots come out sharper and taps land on time).
3. Connect the phone by USB. On the phone, accept **Allow USB debugging** for this PC (tick Always allow).
4. On the PC, run `adb devices`. You should see one line ending in `device`. If it says `unauthorized`, look at
   the phone and accept the prompt there.

## Each time

1. Update the app on the phone (Obtainium) and check the version under Settings in the app.
2. Open Claude Code on the PC, in a checkout of this repository (`git pull` first).
3. Paste the prompt below. Change the version and the date.

```
Run Ali on the USB phone for SunWhere <version> (dev.qawalah.sunlighn), two rounds.
- Check `adb devices` shows one phone. Before round 1, clear the app's data
  (`adb shell pm clear dev.qawalah.sunlighn`) so it starts like a new install. This deletes my saved shots and
  trips on the phone; ask me first if I have any.
- Ali is a Haiku subagent playing a first-time user. Give it only: the goal for the round, a screenshot and the
  list of what can be pressed after each step. Give it no code and no CLAUDE.md.
- You are Ali's hands. Each step: take a screenshot (`adb exec-out screencap -p`), list what can be pressed
  (`adb shell uiautomator dump`, then read the XML: text, content-desc and bounds), send Ali both, then do what
  it says (`adb shell input tap/swipe/text`, `adb shell input keyevent KEYCODE_BACK`), wait one second, repeat.
  Keep every screenshot.
- Round 1, blind: "Plan a sunset photo of a landmark in your city, save it, and set a reminder." Then: "Plan a
  2-day trip to <city> with the AI planner." Then: "Use the viewfinder: find when the sun sits on the subject."
- Round 2: tell Ali what the app is (the Home cards, Your shot, the viewfinder) and let it try every mode, Now,
  Saved and Settings, turning the phone on its side once.
- Press Back on every screen and check it against the Back table in CLAUDE.md.
- Check each finding against the code before you report it. Some come from the driver, not the app
  (see LESSONS.md).
- Write the report to Documents\SunLighn UX Review <date>\REVIEW.md: each finding with its screenshot, the steps
  to see it again, and how bad it is (blocker, major, minor). Add a short list of what worked.
- Do not change the code. I will bring the report to the coding session.
```

4. Bring `REVIEW.md` (and the screenshots, if asked) to the coding session and ask for the findings to be fixed.

## A Back and "change my mind" round (stress test)
Paste this instead of the two rounds above (or after them). Do not clear the data: it needs saved shots and a trip.

```
Run a Back stress test on the USB phone for SunWhere <version>. No Ali needed: you are the tester. For each scenario
press Back at every screen, and check where it lands against the Back table in CLAUDE.md. Once per scenario, turn the
phone on its side and back. Write each wrong landing, lost choice, stuck keyboard or crash with screenshots to
Documents\SunLighn UX Review <date>\BACK.md. Do not change the code.
1. AI planner: make a 2-day plan, Back while it works (Keep waiting / Stop), Back from the plan (the form kept).
2. Save the trip. In its book, open a shot, open the viewfinder, Back, Back, Close.
3. In the book, Edit a shot, change it, Back (nothing saved). Edit again, Save to the trip (back to the book).
4. Your shot of a trip shot: Change it by asking ("make it later"). Back, then again with Save. Both return to Your shot.
5. Change the plan from the book, Back. Then a new plan from Home: no old plan comes back.
6. Find the spot: subject, How you want it, Where to stand, Change, Back, Back, Back (Home). Again to Your shot, Close.
7. Build the shot: drag the sun, Settings open, Back; Stand here, Back, Back.
8. Line up a street: every step, Back each time; points and choices kept.
9. Home's question ("Big Ben at sunset"), Back; ("3 days in Amman"), Back.
10. Now: move the time, Look through the camera, Back, Back (Home); a tool's points untouched.
11. A trip's To plan, Plan it, Back (the book); Plan it, Save (the book).
12. People: open a guide, open a shot, Back (the guide), Close (the guide); a person's page the same.
13. Saved: Reschedule, Back; rename (hold), Back; delete a trip, Undo.
14. Viewfinder: Move, Calibrate, AR, the share menu: Back closes each, nothing lost.
15. In the middle of any tool, switch to another app, wait a minute, come back: the same step, and Back still works.
```

## Good to know
- Keep the phone unlocked and its screen on: Developer options › **Stay awake** while charging.
- A real phone checks what the computer tests cannot: the real map and 3D buildings, the camera and AR, the
  compass, the sizes of things under a finger, how smooth it is, and the system bars.
- If Ali gets stuck on something the app does not show (a system dialog, the keyboard covering a field), Claude
  Code says so in the report rather than counting it against the app.
