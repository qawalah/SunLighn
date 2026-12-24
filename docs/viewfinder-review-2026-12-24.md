# The viewfinder made simpler: measured (2026-12-24, 6.44.0)

Owner: "Do the open ones and simplify the viewfinder, and why i cant see scores for 'How hard each screen was'".

Eight testers who had never seen the app did the same tasks in the viewfinder (no phone: Android simulated on a computer, the real map and
search), two on each build. Each task is scored 1 (easy) to 5 (hard) for complexity, difficulty and confusion: 3 to 15, lower is better.

| Task | 6.43.0 | Build 1 | Build 2 | Build 3 |
|---|---|---|---|---|
| V1 Say what the photo will look like | 5, 4 | 6, 4 | 4, 4 | 5, 4 |
| V2 An hour earlier, then back | 8, 10 | 7, 8 | 8, 7 | 8, 7 |
| V3 Closer | 3, 4 | 4, 4 | 4, 4 | 4, 4 |
| V4 The next time it lines up | 4, 5 | 8, 7 | 4, 4 | 3, 5 |
| V5 Watch the time run, stop it | 7, 6 | 11, 11 | 7, 4 | 6, 7 |
| V6 Where is the moon | 7, 9 | 7, 7 | 9, 7 | 8, 10 |
| V7 Set a reminder | 8, 7 | 6, 6 | 10, 10 | 10, 8 |
| V8 Leave with it saved | 4, 7 | 5, 4 | 4, 4 | 4, 4 |
| **Sum** | **46, 52 (49)** | **54, 51 (52.5)** | **50, 44 (47)** | **48, 49 (48.5)** |
| First impression, 1 calm to 5 overwhelming | 4, 3 (3.5) | 4, 3 (3.5) | 3, 3 (3) | 2, 3 (2.5) |

**So: it looks calmer (3.5 to 2.5), and is as easy to use as before, not easier (49 to 48.5).** Two runs a build is few, and runs of one build
differ by up to 8. What did change for certain is that a wrong shot is no longer saved.

The whole app, the usual eight tasks (24 easy to 120 hard): 47 and 52, average 50 (6.43.0: 56, 6.42.0: 51). Each screen scored by the testers,
1 to 5: Home 1; Trip planner, Where to stand, A street, Describe it, Your shot, Now and Saved 2; the viewfinder 3.

## What it said

- **Build 1: about twenty keys became seven, and it was harder.** Play and "next lined up" had gone under More choices; one tester spent 17
  commands looking for play, the other 33. They came back beside the day, with no row more.
- **A wrong shot could be saved, in 6.43.0 too**: after looking at the moon or letting the time play, Remind me kept that hour, and Your shot said
  "11:35 PM · Sunset behind Big Ben". One tester on 6.43.0 and one on build 1 ended so.
- **Build 2 asked a question about it** ("Remind you of 8:40 AM?"), and V7 became the worst task. **Build 3** asks nothing: Remind me goes back to
  the shot's moment. The sun, moon and both keys have their names, and a body out of the picture is "Moon, 92° left".
- **After build 3, in the release, not run again**: "Lined up" goes back to the moment you came from (it went to the nearest, and one tester
  saved tomorrow's shot for today's); the reminder's words name the shot ("For your shot, the sun at 3:37 PM.").

## Left

- Dragging the time scale left goes later; nearly every tester tried it the other way first. It is how a scale moves under a finger, and a hand sees it move.
- The moon is still the hardest thing to find (V6): it is under More choices, and often outside the picture.
- Play runs an hour a second, which through the remote control is hard to stop at a chosen time.
- The remote's, not the app's: 2:37 PM in the picture against 2:18 in the words (the picture was taken while the scale still ran); fixed.
