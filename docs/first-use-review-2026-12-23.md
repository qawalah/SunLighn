# First-time user review, 2026-12-23 (6.41.0)

Owner: "Do what it takes to reduce complexity, ensure consistency, review descriptions to ensure clarity". "Ali", a Haiku model playing a
first-time user, drove the real app on a computer (`AliDriver`, a fresh install, the phone in London), blind: **two runs of the eight
shot tasks** and one of People against a practice server. They ran on the words and consistency pass, **before** the new links and
share pictures and before the fixes listed below. No crash.

## The shot tasks
Complexity, difficulty and confusion, 1 (easy) to 5 (hard) each, added: 3 to 15, lower is better.

| Task | 6.40.0, average of 5 | Run 6 | Run 7 | **6.41.0, average** |
|---|---|---|---|---|
| T1 Sunset behind Big Ben | 6.6 | 6 | 8 | **7** |
| T2 Sun down Oxford Street | 7.4 | 7 | 10 | **8.5** |
| T3 "Full moon over Tower Bridge" | 6.8 | 6 | 6 | **6** |
| T4 3 days in Paris from next week | 9.0 | 9 | 11 | **10** |
| T5 Viewfinder at the moment | 5.0 | 5 | 5 | **5** |
| T6 Save, reminder, find in Saved | 7.4 | 7 | 7 | **7** |
| T7 Sun and moon now | 5.0 | 4 | 5 | **4.5** |
| T8 Share | 5.6 | 6 | 6 | **6** |
| **Sum** | **52.8** (50 to 56) | **50** | **58** | **54** |
| Commands | 61 | 56 | 64 | **60** |

**Level with 6.40.0, not a gain.** Two runs that differ by 8 cannot show one: the pass made the app say things one way, and these
scores do not measure that. Part of run 7's extra is the driver's (its key numbers change when a screen does).

## Found, and fixed before release (no run has measured these)
- A 3-day plan headed "Paris · Dec 28 to 29" (both runs): a range ending at midnight lost its last day (`Fmt.range`).
- "Works every day to Tomorrow" under "Today": now "Also tomorrow".
- "7 sun · 1 moon shots" read as another number than 8: "8 shots: 7 sun, 1 moon".
- "A building hides the lower half of the subject", and then? It adds "Its top is clear."
- "2 ideas needed another place to stand or another height than Claude chose": gone from the plan (Debug the plan keeps it).
- "A very long link" on Share: a short one now.

## Left
- The plan takes 2.5 to 3.5 minutes: Claude's time.
- Oxford Street's soonest is 71 to 76 days away, because buildings or higher ground hide the sooner times: true, but nobody likes it.
- Two shots of one landmark have the same name in Saved; the time and the side of the day tell them apart.
- Android's notification question right after Save the trip.
- Links and pictures were checked by tests and by looking at them, not by a blind run, and not in a real chat: that needs server 0.12 up.

# Again on the released 6.41.0 (same day)

Owner: "Run Ali again on 6.41.0 and compare". Three more blind runs of the eight tasks on exactly what was released, and the first run of
**sharing** (a practice copy of server 0.12 on this computer, with a drawn chat and a real browser for what the friend sees). No crash.

| Task | 6.38.0 | 6.39.0 (2 runs) | 6.40.0 (5 runs) | Run 8 | Run 9 | Run 10 | **6.41.0 released (3 runs)** |
|---|---|---|---|---|---|---|---|
| T1 Sunset behind Big Ben | 8 | 7.0 | 6.6 | 6 | 6 | 6 | **6.0** |
| T2 Sun down Oxford Street | 12 | 10.5 | 7.4 | 10 | 5 | 5 | **6.7** |
| T3 "Full moon over Tower Bridge" | 7 | 6.5 | 6.8 | 7 | 7 | 5 | **6.3** |
| T4 3 days in Paris from next week | 9 | 7.5 | 9.0 | 9 | 8 | 8 | **8.3** |
| T5 Viewfinder at the moment | 5 | 7.5 | 5.0 | 7 | 4 | 6 | **5.7** |
| T6 Save, reminder, find in Saved | 7 | 6.0 | 7.4 | 8 | 7 | 6 | **7.0** |
| T7 Sun and moon now | 6 | 5.0 | 5.0 | 6 | 6 | 4 | **5.3** |
| T8 Share | 7 | 8.5 | 5.6 | 5 | 8 | 3 | **5.3** |
| **Sum** | **61** | **58.5** | **52.8** | **58** | **51** | **43** | **50.7** |
| Commands | 68 | 87 | 61 | 63 | 60 | 74 | **66** |

**A little lower than 6.40.0, not proof of a gain**: the three runs lie 15 apart, and all five of 6.41.0 average 52.0. 43 is the lowest sum of any
run. What holds is the step 6.40.0 made (about 60 to about 52). No one met the wrong trip dates or "7 sun · 1 moon shots" again. Easiest:
sharing, Now. Hardest: the trip, whose plan takes 3 to 4 minutes.

## Sharing, the first run
| Task | Commands | Score (3 to 15) |
|---|---|---|
| S1 Sunset behind Big Ben, saved | 22 | 10 |
| S2 Send it to a friend; the chat and the page | 2 | 4 |
| S3 A picture for a story | 7 | 6 |
| S4 Open and keep a friend's shot | 2 | 5 |
| S5 Open and keep a friend's trip | 4 | 8 |
| S6 Send the trip on | 2 | 4 |

All six done. "The title, the day and time, the line and the picture tell a friend what it is"; of the story: "I would post it." S1 was the search:
the map calls Big Ben Elizabeth Tower, and Wikipedia, which knows both names, refuses this computer (not a phone).

## Fixed in 6.41.1
- **A trip from a link showed the wrong times** (S5): 3:30 PM in the app, 4:30 PM in the chat. A place's time zone was asked only when a shot
  was opened, so shots that came by a link, a file or the account showed the phone's time in Saved. Now asked for all.
- **Several rows called "Eiffel Tower"** (every run): "Eiffel Tower, moon", "Eiffel Tower, sunset".
- "Sunset behind Big Ben (Elizabeth", cut: the other name in brackets is left out.
- "Soonest · Lines up on one day: Today": "Soonest · Only this day".

## Left
- The plan's wait; a street's soonest 69 to 76 days away; Android's notification question after Save the trip (all runs); the link is long until
  the server is updated (two runs).

# What was left, looked into (6.42.0)

Owner: "Do the open ones and reduce confusion".

**Three complaints were the test's own**, and are fixed in `AliDriver`:
- "The plan takes 3 to 4 minutes" (every run, and this file twice): `wait 90` is cut to 20 s without saying so, and the runs added up 60 + 90 + 120. The
  files' own times say about 75 seconds.
- "Text runs into one line with no separator" (three runs): the driver joined a text's two lines with a space. It shows " / " now.
- Big Ben not found: Wikipedia refuses this computer (not checked on a phone).

**Real, and changed in 6.42.0**: the wait's counter that started again; no reason for a street's 69 days; "Looking west" unexplained; Android's question after
Save the trip; a wall hiding two thirds of the Eiffel Tower; the lens sentence; a failed search that a second press solved; no clear key; a new shot under "Place
not named yet"; Claude's sentence of praise, cut. Found on the way: a saved shot did not keep its lens, and a shot between two subjects lost one.

# Two blind runs on 6.42.0

The same eight tasks, a fresh install, two testers who did not know the app. No crash; both did all eight.

| Task (complexity + difficulty + confusion) | Run 1 | Run 2 |
|---|---|---|
| T1 Sunset behind Big Ben | 7 | 5 |
| T2 The sun down Oxford Street | 9 | 7 |
| T3 Full moon over Tower Bridge | 6 | 6 |
| T4 A 3-day Paris trip | 8 | 7 |
| T5 The viewfinder at its moment | 7 | 4 |
| T6 Save, remind, find again | 8 | 8 |
| T7 Sun and moon now | 4 | 6 |
| T8 Share a shot | 5 | 5 |
| **Sum** (lower is better) | **54** | **48** |

**Average 51, the same as 6.41.0** (58, 51, 43: average 51). The runs differ by more than any change made here, so they show no gain, and no loss.
What did go: the plan was done 75 to 80 seconds after the press (the files' own times), nobody read a cut or run-together line, and nobody met
Android's question after Save the trip.

**Changed after them** (not run again):
- "For now the sun sets too far south of this street" under an answer of March 2 (both runs: good news or a warning?): "Before then the sun sets …".
- Save on a shot already saved "gave no visible result" (both; the bar did say it): the viewfinder's key reads **Saved**.
- "Times are in this phone's time zone" for one failed request, an hour off (run 2): the city's time zone is asked twice.
- A spot by the river that reads as land is looked at again on a closer map: of 70 such spots on four rivers 18 were water.

**Left**
- A trip's shots are folded under their trip in Saved, Shots (both runs lost 2 to 4 presses; the owner asked for it folded in 6.30).
- The reminder's own question, then Android's; its two times ("8:09 AM there, 7:09 AM your time").
- The Sun / Moon key beside the house, tapped by mistake once in each run.
- The link is long until the server is updated.
