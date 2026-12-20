# First-time user review, 2026-12-20 (6.35.0)

"Ali", a Haiku model playing a first-time user, ran the same 8 tasks as the 6.15, 6.17.0 and 6.17.1 runs through
`AliDriver` (the real app on a computer, real network, the phone in London), **blind** (`ALI_NOGUIDES`: every guide
already seen), as 6.17.1's run. 98 commands, no crash. Each difficulty below was checked against the code and the
driver's pictures; some came from Ali's own taps or the driver, and are marked so.

## Scores against earlier versions (blind)
Scores run from 1 (easy) to 5 (hard). "Sum" adds complexity, difficulty and confusion.

| Task | 6.15 | 6.17.0 | 6.17.1 | **6.35.0** | 6.35.0 commands | Done |
|---|---|---|---|---|---|---|
| T1 Sunset behind Big Ben | 6 | 6 | 5 | **6** | 8 | yes |
| T2 Sun down Oxford Street | 12 | 10 | 12 | **12** | 23 | partly |
| T3 "Full moon over Tower Bridge" | 13 | 12 | 8 | **7** | 7 | yes |
| T4 3 days in Paris from next week | 12 | 11 | 8 | **9** | 16 | yes, right dates |
| T5 Viewfinder at the moment | 6 | 6 | 4 | **5** | 2 | yes |
| T6 Save, reminder, find in Saved | 4 | 8 | 12 | **10** | 15 | yes |
| T7 Sun and moon now | 4 | 10 | 4 | **4** | 5 | yes |
| T8 Share | 3 | 7 | 6 | **9** | 13 | partly (the driver) |
| **All** | 60 | 70 | 59 | **62** | 89 | 6 of 8 whole |

About the same as 6.17.1. Better: Describe it (T3, the easiest path, "I did not need to choose anything"), the trip's
dates, the viewfinder in two commands. Worse: T8, mostly the driver (below). Still the hardest: **a street (T2)** and
**saving with a reminder (T6)**.

## Difficulties, checked
| # | What Ali met | Verdict | Done |
|---|---|---|---|
| 1 | **Where to stand's Remind me (and Save) went to Your shot and kept nothing** (step 72): no bell lit, nothing saved; Ali had to press Save, then Remind me again. | **App bug since 6.23.2.** `spotThen` compared the step's place in the path (`flow.step`) with a step id (`Flow.SHOT`), so the action never ran. | 6.35.1: `flow.current()`; `ToolsTest.findTheSpot` presses Save there. |
| 2 | **A street: "Hidden from here"** at 86 m, "a building 4 m this way, 15 m tall, hides the sun below 73.0°", then "Nowhere along this street does the sun clear…" and "It lines up only while hidden"; the same building said three times on one screen (the head, a note, the list). (The head named no time while it said Hidden: checked on the picture.) | **App words.** Ali put You 86 m off the far end at 54°, across the blocks, not along Oxford Street (it runs about 80°), so the line ran through buildings: the answer is right, the words do not say "your line crosses buildings: put You along the street". | 6.36.0: "You stand right by a building…", said once; Move along the street says the move. |
| 3 | "306 m to 306 m from the far end" | **App words.** | 6.35.1: one distance when both ends are the same. |
| 4 | Search found nothing until the keyboard's Search (steps 14 to 17). | **As designed** (5.11: no search while typing, one request per press); the hint ends "then search". | None. |
| 5 | Share's list was "one box"; the share sheet did not show. | **Driver.** It lists a dropdown's rows as one target and cannot show Android's share sheet. | None (driver). |
| 6 | Saved: the trip under "In your trips", the single shot under "Shots by themselves" with a second "Paris" heading. | **As designed** (6.25 / 6.30), but it read as two homes again. | 6.36.0: one heading a city, its trips then "Not in a trip". |
| 7 | The Paris plan took about 4 minutes; Save the trip set reminders unasked; the Louvre's photo was a chandelier room. | Wait: Claude through the server. Reminders: 5.0's call (owner). Photo: `Landmarks` (Wikimedia refuses this machine, so not checked here). | Open (photo, on the phone). |
| 8 | Three Backs from When to find Home. | Home is in the three dots since 6.25; Ali did not look there. | None. |

## Open, proposed
1. **A street, words for a line across buildings**: when the building in the way stands within a few metres of You,
   say "Your line crosses buildings next to you: put You on the street, along the line to the far end." instead of a
   height of 73°, and say what hides it once.
2. **Saved**: a shot saved by itself in a trip's city offers to join that trip ("Add it to Paris, Dec 28 to 30?").
3. Look on the phone at the Louvre's photo.

## Done in 6.36.0
Items 1 and 2 above, and reminders now name their subject ("Sun behind Eiffel Tower"). After the Paris trip every shot's
reminder was set: the driver's list was read in full. Item 3 waits for the phone.
