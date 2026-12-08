# Back and "change my mind" stress test, 2026-12-08 (5.16.0)

Owner: "a full stress test for all of the process flows, the back button, every feature, every daily use scenario of
going back and wanting to change". Done in two parts: a sweep on the computer (here), and Ali on the phone (the
scenarios at the end of `docs/ali-on-a-phone.md`).

## Part 1: the sweep (done)
- `BackStressTest` (15 tests, all pass): each one walks a daily path, changes its mind, presses Back at every
  door, restarts the screen at each, and checks it lands where CLAUDE.md's Back table says. What it covers:
  - **A trip's book:** a shot, its viewfinder, Back, Close; Edit, then Back (nothing saved) or Save (back to the book).
  - **Change the plan:** Back, then a new plan from Home that does not bring back the old one.
  - **Change it by asking on Your shot:** Back and Save both return to Your shot (the 5.16 bug).
  - **Find the spot:** Change, the steps back and forth, Stand here and Back.
  - **Tabs and pages:** the tabs from every page come Home; Plan closes whatever is over Home; the planner's form is kept.
  - **The rest:** Home's question then Back; Now's camera then Back (You untouched); a restart at every door.
- `MonkeyTest`: 16 seeds of 400 random taps each. No crash, and no screen Back could not leave.
- `SweepTest`, `ScreensTest`: pass. `polarNightTromso` fails only when the whole suite runs, and passes alone. It was
  already known to be flaky.

## Found
- No new app bug. The two failures were mistakes in the test: `tab("Now")` pressed the tab's label instead of the tab.
  `bookEditBackChangesNothing` failed once in the full run and passed three times alone, so it may be timing (the edit
  page redraws on the next frame).
- What the computer cannot check (real map, 3D, camera, compass, finger sizes, system bars, the keyboard) is left
  for Ali on the phone.
