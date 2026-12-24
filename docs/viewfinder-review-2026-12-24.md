# The viewfinder made simpler: measured (2026-12-24, 6.44.0)

Owner: "Do the open ones and simplify the viewfinder, and why i cant see scores for 'How hard each screen was'".

Six testers who had never seen the app did the same tasks in the viewfinder (no phone: Android simulated on a computer, the real map and
search), two on each build. Each task is scored 1 (easy) to 5 (hard) for complexity, difficulty and confusion: 3 to 15.

| Task | 6.43.0 | First build | Second build |
|---|---|---|---|
| V1 Say what the photo will look like | 5, 4 | 6, 4 | 4, 4 |
| V2 An hour earlier, then back | 8, 10 | 7, 8 | 8, 7 |
| V3 Closer | 3, 4 | 4, 4 | 4, 4 |
| V4 The next time it lines up | 4, 5 | 8, 7 | 4, 4 |
| V5 Watch the time run, stop it | 7, 6 | 11, 11 | 7, 4 |
| V6 Where is the moon | 7, 9 | 7, 7 | 9, 7 |
| V7 Set a reminder | 8, 7 | 6, 6 | 10, 10 |
| V8 Leave with it saved | 4, 7 | 5, 4 | 4, 4 |
| **Sum** | **46, 52 (49)** | **54, 51 (52.5)** | **50, 44 (47)** |
| First impression, 1 calm to 5 overwhelming | 4, 3 | 4, 3 | 3, 3 |

Two runs a build is few, and runs of the same build differ by up to 8: the step from 49 to 47 is within that; V4 and V5 on the first build are not.

## What it said

- **First build: about twenty keys became seven, and it was harder.** Play and "next lined up" had gone under More choices; one tester spent 17
  commands looking for play, the other 33. They came back beside the day, with no row more.
- **A wrong shot could be saved, in 6.43.0 too**: after looking at the moon or letting the time play, Remind me kept that hour, and Your shot said
  "11:35 PM · Sunset behind Big Ben". One tester on 6.43.0 and one on the first build ended so.
- **Second build: the fix asked a question** ("Remind you of 8:40 AM?"), and V7 became the worst task (10, 10). **In the release** there is no question:
  Remind me goes back to the lined-up moment and says so. The sun, moon and both keys have their names, and a body out of the picture is
  "Moon, 45° right". These last changes have tests; no blind run of these eight tasks has been done on them.
- **Left**: dragging the time scale left goes later (all six tried it the other way first; it is how a scale moves under a finger, and a hand sees
  it move); play runs an hour a second.
- **The remote's, not the app's**: 2:37 PM in the picture against 2:18 in the words (the picture was taken while the scale still ran); fixed in `AliDriver`.
