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

- Round 2 (7 more, 22 in all, all pass): a trip's To plan (Plan it, Back, Back to the book; Plan it, Stand here,
  Save: the shot takes the landmark's place, Back is the book); Saved's Reschedule then Back (nothing moved); Delete
  trip then Undo (the trip and its shots back, each still in it); Line up a street every step with Back, a restart and
  Continue; Build the shot back and forth with a restart; leaving the app mid-tool and the process killed (the same
  step, Back still steps back); Back while the planner works (Keep waiting, then Stop: nothing saved, no plan comes
  back later).
- Already covered elsewhere: People's guides and a person's page (`ScreensTest.peopleWithGuides`), the viewfinder's
  Move, Calibrate and share menu (`SweepTest`).

## Found
- No new app bug. The two failures were mistakes in the test: `tab("Now")` pressed the tab's label instead of the tab.
  `bookEditBackChangesNothing` failed once in the full run and passed three times alone, so it may be timing (the edit
  page redraws on the next frame).
- Round 2 found no app bug either. Its two failures were the test again: it pressed the "Save" label instead of its key,
  and counted Home as shown while the planner lay over it.
- What the computer cannot check (real map, 3D, camera, compass, finger sizes, system bars, the keyboard) is left
  for Ali on the phone.
