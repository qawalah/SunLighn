# First-use runs on 6.17.0 against 6.15.0, 2026-12-14

"Ali" (a Haiku model playing a first-time user) on a fresh install through `AliDriver`, phone in London, the same eight
tasks as 6.15's runs (`ali-tasks.md`). Two runs each version: **with guides** (Skip for now, every guide card read) and
**blind** (`ALI_NOGUIDES`: every guide already seen). Scores 1 easy to 5 hard; "sum" adds complexity, difficulty and confusion.

## With guides

| Task | 6.15 cmds | 6.15 sum | 6.17 cmds | 6.17 sum | Done (6.17) |
|---|---|---|---|---|---|
| T1 Sunset behind Big Ben | 6 | 6 | 6 | 6 | yes |
| T2 Sun down Oxford Street | 11 | 10 | 12 | 10 | yes |
| T3 "Full moon over Tower Bridge" | 12 | 13 | 9 | **8** | yes |
| T4 3 days in Paris | 35 | 10 | **19** | 10 | yes |
| T5 Viewfinder at the moment | 3 | 6 | 9 | 6 | yes |
| T6 Save, reminder, Saved | 5 | 7 | 23 | 8 | yes |
| T7 Sun and moon now | 3 | 7 | 11 | 8 | yes |
| T8 Share | 11 | 7 | 6 | 7 | yes |
| **All** | 95 | 66 | 101 | **63** | 8 of 8 |

## Blind

| Task | 6.15 cmds | 6.15 sum | 6.17 cmds | 6.17 sum | Done (6.17) |
|---|---|---|---|---|---|
| T1 | 6 | 6 | 7 | 6 | yes |
| T2 | 12 | 12 | 13 | **10** | yes |
| T3 | 11 | 13 | 21 | 12 | yes, second try |
| T4 | 18 | 12 (not done: the driver's field bug) | 17 | 11 | partly: saved, but on today's dates (the date picker) |
| T5 | 9 | 6 | 5 | 6 | yes |
| T6 | 6 | 4 | 7 | 8 | partly: the trip had set the reminder already |
| T7 | 3 | 4 | 10 | 10 | yes |
| T8 | 4 | 3 | 6 | 7 | yes |
| **All** | 83 | 60 | 106 | 70 | 6 of 8 whole |

## Reading it
- Better: Describe it with the guides (13 to 8: the 6.16 height fit and full moon held), Oxford Street (the other way said
  first), the Trip planner (now done blind; half the commands with the guides). Both testers liked Home's two picture cards.
- Worse: **Now** (T7), in both runs, from 6.17's own change and one older bug: the "Look from here? Place it / No" question
  hid after 7 s, before the blind tester answered; and Now kept the zone of the last place worked out ("Paris time" over
  London). T6 blind: Save the trip had already set the reminders and saved the shot, so the task's steps found nothing to do.
- Blind took more commands than in 6.15 (106 against 83), half of it in T3 (a moon request made while the switch said Sun ran
  as a sun one first) and T7.

## Checked and fixed in 6.17.1
| Finding | Verdict | Fix |
|---|---|---|
| Oxford Street: "behind you Tomorrow 9:27 AM", then Behind you said Mar 3 (with guides, 22 to 23) | **App**: the other end is searched before its hills and buildings are known | The hint names no time: "… can be behind you. Show Behind you finds when, with the hills and buildings that way." |
| "Look from here?" went before it was answered (blind, 96 to 97) | **App**: a bar with two keys hid after 7 s | A question stays 20 s |
| Now said "Paris time" over London (blind, 93 to 95; with guides saw Paris too) | **App**: placing Now's pin never changed the zone | The zone follows the pin |

## Open
- The day picker's cells are not reachable by the driver's list (both runs picked by position; the blind one gave up).
- The share menu's four choices read as one block to the driver (both runs).
- "Working it out…" for minutes on a moon request (blind, 37 to 42): again not reproduced; Back there closed the app.
- Saved's Shots lists a trip's shots only inside the trip; a trip row repeats its dates ("Paris, Dec 14 to 16, Dec 14 to 16").
- Words: "taken" on Your gear, the planner's note on widened ideas, Plan (tab) against the two planners.
