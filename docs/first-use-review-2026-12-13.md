# First-time user review, 2026-12-13 (6.13.0)

"Ali", a Haiku model playing a photographer who knows nothing about the app, used the real app through `AliDriver`
(Robolectric, real network, phone in London, fresh install). About 15 commands blind, then eight tasks, 149 commands.
Every finding was then checked against the code and, where it mattered, done again by hand in the driver.

## Scores (1 easy, 5 very hard)

| Task | Commands | Done | Complexity | Difficulty | Confusion |
|---|---|---|---|---|---|
| T1 Sunset behind Big Ben, where to stand | 12 | yes | 3 | 2 | 3 |
| T2 Sun straight down a street (Oxford St) | 10 | yes | 2 | 2 | 3 |
| T3 Describe it: "Full moon rising behind Tower Bridge" | 13 | yes | 2 | 3 | 4 |
| T4 A 3-day trip to Paris | 30 | no | 3 | 5 | 5 |
| T5 The viewfinder at the lined-up moment | 50 | yes | 4 | 4 | 4 |
| T6 Save, reminder, find it in Saved | 5 | yes | 2 | 1 | 2 |
| T7 The sun and moon now | 5 | yes | 1 | 2 | 3 |
| T8 Share a shot | 5 | yes | 2 | 1 | 3 |

## Findings, checked

| # | Finding (Ali) | Verdict | Done in 6.14.0 |
|---|---|---|---|
| 1 | Trip planner: the city field takes no typing (T4 blocked) | **Driver.** A tap never moved the focus, so typing went into the last field; real phones were not affected | `AliDriver` taps focus a text field |
| 2 | Trip planner's days read "null: 3 days" | **App** (TalkBack read it; an empty label line pushed "3 days" low) | `Ui.dropdown` with no label: no line, no "null" |
| 3 | Search "Tower Bridge": five rows alike, a village in Ireland first | **App.** The Irish place is in a town called Tower, and "Tower" in the words counted as naming that town; nearby places had no weight | A city counts as named only when its words are not the place's own name; a group within 300 km of the map comes next after a named city; each row's spoken label names its district and city |
| 4 | Where to stand never says Sunset (head: "Golden hour · 1.3° up") | **App** | The answer starts with the side of the day: "Sunset · Distance 397 m NE · Golden hour · 1.3° up" |
| 5 | Continue: "Shot planner, Big Ben · Shot planner" | **App** (6.10 named the first step after the tool) | The step is not said again when it is the tool's name |
| 6 | Describe it opens with last time's words | **App** (against "Starting clean") | The Shot planner started from Home starts Describe it empty; Change it by asking keeps the words |
| 7 | Now: the location bar lies over the answer | **App.** The bar is placed before the sheet grows to hold the day, and was not placed again | The bar moves when the sheet's height changes |
| 8 | Share says "(UTC time)" | **App** (a zone with no city); also Now said "London time time" | A zone with no city is said by its short name; the doubled "time" went |
| 9 | "Working it out…" for minutes (twice) | **Not reproduced.** The search takes under 0.1 s on its own (Tower Bridge, on top, a year); a fresh run of the same steps answered at once. Ali's case followed a Describe it moon shot | Open: watch for it on the phone |
| 10 | Tower Bridge read as "House · 9.0 m, on the map" | **App, seen in the check** (a small building under the pin wins over the search's "Bridge") | Open |
| 11 | Viewfinder band does nothing when tapped (Where I'll stand) | As designed: that view has no line, so nothing lines up | None |
| 12 | Account and gear before the app is seen; Sun / Moon switches the whole app | Owner's decisions (6.9, 3.0) | None |
| 13 | Remind me saves the shot without asking | As designed (the bell saves the shot) | None |

## What would most help next
1. Find the cause of the long "Working it out…" (9) on the phone: if it is real it is the worst thing in the app.
2. A search pick that names a bridge, a stadium or another big thing should keep the search's own type over a small
   building under its pin (10).
3. Re-run T4 (the Trip planner) with the driver fixed: it was never really tried.
