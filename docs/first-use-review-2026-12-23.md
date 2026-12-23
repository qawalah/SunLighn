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
