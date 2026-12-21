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
| 7 | The Paris plan took about 4 minutes; Save the trip set reminders unasked; the Louvre's photo was a chandelier room. | Wait: Claude through the server. Reminders: 5.0's call (owner). Photo: `Landmarks` (Wikimedia refuses this machine, so not checked here). | 6.37: no Commons photo of an inside (a room, chandeliers, a gallery) is taken for a landmark; look on the phone. |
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

# Again on 6.36.0 (2026-12-21)
Ali ran the same 8 tasks blind on 6.36.0 (`AliDriver`, London, a fresh install, every guide seen): 86 commands, no crash.
This time Ali took T1 through Describe it, not A subject.

| Task | 6.15 | 6.17.0 | 6.17.1 | 6.35.0 | **6.36.0** | 6.36.0 commands | Done |
|---|---|---|---|---|---|---|---|
| T1 Sunset behind Big Ben | 6 | 6 | 5 | 6 | **12** | 14 | partly: came back at 3:11 PM, 10° up |
| T2 Sun down Oxford Street | 12 | 10 | 12 | 12 | **10** | 18 | yes |
| T3 "Full moon over Tower Bridge" | 13 | 12 | 8 | 7 | **6** | 8 | yes |
| T4 3 days in Paris from next week | 12 | 11 | 8 | 9 | **10** | 19 | yes |
| T5 Viewfinder at the moment | 6 | 6 | 4 | 5 | **5** | 3 | yes |
| T6 Save, reminder, find in Saved | 4 | 8 | 12 | 10 | **8** | 10 | partly: the trip had set it |
| T7 Sun and moon now | 4 | 10 | 4 | 4 | **4** | 2 | yes |
| T8 Share | 3 | 7 | 6 | 9 | **6** | 8 | yes, as a link |
| **All** | 60 | 70 | 59 | 62 | **61** | 82 | 6 of 8 whole |

Better: the street (done, 12 to 10: the other way said first), saving and finding (Saved's one heading a city), sharing
(Share's list read this time). Worse: T1, from one bug below.

## Difficulties, checked
| # | What Ali met | Verdict | Done |
|---|---|---|---|
| 1 | **"sunset behind Big Ben, sun on top of the tower" gave 12:56 PM, 14° up** (steps 8 to 10), then 3:11 PM at 10° after rewording (15 to 16). | **App bug.** 6.16's fit lifted the heights to where the phone's 72 mm frames Big Ben a third of the picture (4° to 20°), so "sunset" was lost; the bar that said why was replaced a moment later by "Moved 97 m along the line". | 6.36.1: a low sun asked is kept, you stand farther (940 m to 1.5 km), the bar says the tower is smaller; the words are said again with the next bar. `ToolsTest.describeItKeepsASunset`. |
| 2 | **"Save the trip · 11 shots", the book and its cover 10, Shots 11** (61, 72, 74). | **App bug.** The book headed its days by Paris's calendar but kept and counted shots by the phone's: the 12:28 AM moon of Dec 28 in Paris is Dec 27 in London. | 6.36.1: a trip's own shot is on its days by its place's calendar, in the count, the cover and the book. |
| 3 | Describe it's hint named Kingdom Centre and Al Faisaliah to someone in London. | **App words.** | 6.36.1: "Sunset behind Big Ben, any day this year" (6.13's one example). |
| 4 | Retyped words were added to the old ones (13, 14). | Android's field puts the cursor at the end; there is no clear key. | 6.37: a ✕ in the field (Clear the words). |
| 5 | Change on Where to stand went back to Describe it (12). | **As designed** (Back table, 6.3), but Ali wanted How you want it. | 6.37: Change opens How you want it, set as read; Back is the words. |
| 6 | "Oxford Street" five times in the search, 1.7 to 2.7 km (24). | The map's segments of one street; the rows say only district and distance. | 6.37: one row a street ("Street"), its stretches within 4 km merged. |
| 7 | Your location put You 2.1 km NW of the far end, not on the street; "It lines up the other way" (29 to 34). | The answer is right; nothing says You is off the street. | 6.37: "You are on Bayswater Road, not Oxford Street. Stand on Oxford Street, looking down it." |
| 8 | Two moon shots at 12:28 and 12:50 AM in the Paris plan. | The planner's choice; the moon at night is a fair shot. | For the owner. |
| 9 | A moon band said "16° up · W · distance 169 m E" (65). | The moon is W; you stand 169 m E of the subject. Reads as a contradiction. | 6.37: "16° up in the W · Distance 169 m · you stand E of it". |

# Again on 6.37.0 (2026-12-21)
Ali ran the same 8 tasks blind on 6.37.0 (`AliDriver`, London, a fresh install, every guide seen): 77 commands, no crash.
This time T1 went through A subject (as on 6.35.0). Wikipedia refused this computer during the run (429), so the search had
only the map's names: "Big Ben" was found only as "Big Ben, London".

| Task | 6.15 | 6.17.0 | 6.17.1 | 6.35.0 | 6.36.0 | **6.37.0** | 6.37.0 commands | Done |
|---|---|---|---|---|---|---|---|---|
| T1 Sunset behind Big Ben | 6 | 6 | 5 | 6 | 12 | **10** (4·3·3) | 18 | yes |
| T2 Sun down Oxford Street | 12 | 10 | 12 | 12 | 10 | **8** (3·2·3) | 20 (6 of them Back to Home) | yes |
| T3 "Full moon over Tower Bridge" | 13 | 12 | 8 | 7 | 6 | **7** (2·2·3) | 8 | yes |
| T4 3 days in Paris from next week | 12 | 11 | 8 | 9 | 10 | **9** (4·2·3) | 15 | yes |
| T5 Viewfinder at the moment | 6 | 6 | 4 | 5 | 5 | **6** (2·1·3) | 2 | yes |
| T6 Save, reminder, find in Saved | 4 | 8 | 12 | 10 | 8 | **7** (2·2·3) | 5 | partly: the trip had set it |
| T7 Sun and moon now | 4 | 10 | 4 | 4 | 4 | **5** (2·1·2) | 3 | yes |
| T8 Share | 3 | 7 | 6 | 9 | 6 | **6** (2·2·2) | 6 | yes, as a link |
| **All** | 60 | 70 | 59 | 62 | 61 | **58** | 77 | 7 of 8 whole |

The three numbers in brackets are complexity, difficulty and confusion. Summed over the eight tasks: complexity 21,
difficulty 15, confusion 22. **Confusion is now the largest part**: the paths are short and mostly work, but the words on
the way still stop Ali (every task but T7 and T8 scored 3 for confusion).

Better: the street (one Oxford Street row, You on the street, done in 14 commands), the trip (one count everywhere, the plan in
about two minutes, was four), sharing and finding. 6.37's street merge worked against the real search.

## Ali's reasons, by task
| Task | Complexity | Difficulty | Confusion |
|---|---|---|---|
| T1 | 4: Shot planner, A subject, search, How you want it, Where to stand, a warning, Your shot | 3: "Big Ben" gave Australia; Next held by a building | 3: why Next was dim was said in red under it; "Moved 96 m…" came unasked |
| T2 | 3: A street, far end, where you stand (a second search), When | 2: no point for Where you stand, searched Oxford Circus | 3: soonest in 119 days with no reason; Behind you / At the far end unexplained; six Backs to Home |
| T3 | 2: type, Find it, wait, read | 2: about 25 s | 3: the Sun / Moon key turned Moon by itself; "Only Friday, Jan 22"; "The soonest … is on water" |
| T4 | 4: city, date, days, camera, light, wait, Save, reminders | 2 | 3: "Just on top · 0.6x on My phone", "1 idea needed another height…", a 12:25 AM moon first |
| T5 | 2 | 1: one tap | 3: "25° up in the ESE · … you stand WNW of it"; a building hiding "the lower half" under Lined up |
| T6 | 2 | 2: Saved opened on the trip's book | 3: the Saved tab did nothing there; Trip and Shots not explained |
| T7 | 2 | 1 | 2: the day chart's bands unlabelled; the night readout busy |
| T8 | 2 | 2: a tap hit another card's key | 2: Publish online does not say who sees it |

## Difficulties, checked
| # | What Ali met | Verdict | Proposed |
|---|---|---|---|
| 1 | **Next held by "A building 340 m from you (136 m tall) hides the subject from here. Pick other days or change the distance."** (17 to 20); Ali pressed Ignore this building. | **App.** 136 m that far up the line from a spot 790 m NE of Big Ben is most likely the **London Eye**, a wheel you see through, counted as a wall. And the words give no day or distance that is clear. | Leave out structures you see through (OpenStreetMap's `man_made`/attraction wheels, masts, cranes) from "hides the subject"; when blocked, name the nearest clear choice ("Clear from 1.1 km, or on Jan 4"). |
| 2 | **"Big Ben" gave Big Ben, Peak, New South Wales** (9); "Big Ben, London" found it (13). | **This computer** first: Wikipedia refused (429), and the map calls it Elizabeth Tower (6.35.0 found "Big Ben (Elizabeth Tower)"). But nothing leans to the phone's country at the world's zoom. | With the map zoomed out and no point placed, put the phone's own country (its region or last location) first. |
| 3 | **"Moved 96 m along the line to a clear spot, at 9:07 AM"** lay over How do you want the sun? (15), before any spot. | **App bug.** The spots are worked out behind the step; their bar shows on the step before. | Say it only on Where to stand. |
| 4 | **The Saved tab did nothing** while the Paris book was open (69); Back to the trips, then Shots. | **App bug.** A press on the lit tab returns early (`onTab`). | A press on the lit Saved tab closes the book onto the trips (as other apps go to a tab's top). |
| 5 | **Six Backs** from When to Home (36 to 41). | As designed: Home is in the three dots since 6.25; Ali never opened them (6.35.0 too). | Close on every step's bar, or Back from a path's first step straight Home (it is already). |
| 6 | **Soonest in 119 days, no reason** (35). | **App words.** The reason is under the fold: a building 760 m away, 117 m tall, hides the sun below 8.6°. | Under the soonest: "Sooner times are hidden by a building 760 m this way." |
| 7 | **"25° up in the ESE · Distance 177 m · you stand WNW of it"** (66). | 6.37's words, still two compass words. Behind the subject you always stand the other way from the body, so it adds nothing. | "25° up in the ESE · Distance 177 m" (keep "you stand …" only for Behind you). |
| 8 | Describe it set the Sun / Moon key to Moon (49). | As designed: the words asked for the moon; the head says "Moon going up". | A bar: "Moon shot, from your words." |
| 9 | "Only Friday, Jan 22" (49). | App words: a run of one day. | "One day: Friday, Jan 22". |
| 10 | "Just on top · 0.6x on My phone", a 12:25 AM moon first in the plan (63). | Words; the hour is for the owner (night moon shots). | "Moon just on top · 0.6x zoom". |

# Three rounds for 6.38.0 (2026-12-21)
Owner: "Do the open ones and reduce confusion. Do 3 rounds, then release". Each round: fixes, then Ali (Haiku) blind on the
same 8 tasks, fresh install, no guides, no account. Sums are complexity + difficulty + confusion per task (3 to 15).

| Task | 6.37.0 | Round 1 | Round 2 | Round 3 |
|---|---|---|---|---|
| T1 Big Ben sunset | 10 | 8 | 8 | 8 |
| T2 Oxford Street | 8 | 8 | 11 | 12 |
| T3 Describe it | 7 | 9 | 7 | 7 |
| T4 Paris trip | 9 | 8 | 9 | 9 |
| T5 Viewfinder | 6 | 6 | 9 | 5 |
| T6 Save, remind, Saved | 7 | 9 | 7 | 7 |
| T7 Now | 5 | 6 | 11 | 6 |
| T8 Share | 6 | 8 | 5 | 7 |
| **Sum** | **58** | **62** | **67** | **61** |

The sums do not move with the fixes: Ali's scores vary by about 5 from run to run. What each run met is the better
measure. Round 2's T5 and T7 were the driver's bug, not the app's (below). Round 2's and round 3's T2 were where Ali put
himself (a side street, then a tap that moved the far end), and both of those are fixed.

## Checked, and what was done
| Round | What Ali met | Verdict | Done |
|---|---|---|---|
| 1 | "A building … hides the subject" near Big Ben | **App**: the London Eye's capsules (131 to 136 m up) were read as walls from the ground | Floating parts (`render_min_height`) hide only their band |
| 1 | "Moved 96 m along the line" said on the step before | App | Said on Where to stand |
| 1 | "Big Ben" gave Big Ben, New South Wales | App (no country) | The phone's country first |
| 1 | The Saved tab did nothing over a book | App | Closes the book |
| 1 | Soonest in 119 days, no reason | App words | "Sooner times are hidden: …" |
| 1 | The band's "you stand WNW of it", "Monday, De…" cut | App words | "Distance 1.0 km"; "Mon, Dec 22" |
| 1 | "Sun 6:45 AM" over "Oxford Street" | App | Labels step clear of each other |
| 2 | **Back closed the app** from the viewfinder; **Now's location never came** | **Driver**: after Back on Home really closed the app (as designed), Robolectric kept the closed screen; every later Back read "closed" and the app ignored the location for a closing screen | The driver opens the app again after a close |
| 2 | "You are on Great Marlborough Street, not Regent Street" for Oxford Street | App: the map names the search's point a junction | A street picked keeps its name |
| 2 | "Never at Oxford Street. Turn round…" | App words | "From here the sun is never at the far end. It can be behind you: …" |
| 2 | Sunset behind's summary had no sunset | App words | "Sunset · on the horizon behind the subject" |
| 2 | Find it moved as the ✕ came | App | The ✕ keeps its place |
| 2 | No "next week" for the trip | App | First day: Tomorrow, This weekend, Next week, In two weeks, Pick a date… |
| 2 | "1 idea needed another height or distance than Claude first chose" | App words | "… worked only from another distance …: its card says where to stand." |
| 3 | **A tap beside the far end moved it** on "Where will you stand?" | **App**: a finger on a pin took it at the smallest move | A pin moves only past the touch slop; a tap on it places the step's point |
| 3 | The Sun / Moon key turned Moon with nothing said (he waited, the bar went) | App | A note on Where to stand |
| 3 | "Tomorrow · Tomorrow" | App | Said once |
| 3 | "Soonest · Saturday, Apr 10" into the Viewfinder key; "Sun 6:38 AM" over the far end's dot | App | "Sat, Apr 10"; labels keep off the subject's dot |

Kept as designed: saving a trip sets its reminders (5.0; the bar has No reminders), Share ends in the phone's share sheet (no
friends to pick in the app but People), the day chart and the ruler name the sky's light on a moon shot (the sky is what the
light is).

# Two rounds for 6.39.0 (2026-12-21)
Owner: "Continue reducing the complexity, difficulty, and confusion, do two rounds". The same 8 tasks, blind, fresh install.

| Task | 6.38.0 | Round 1 | Round 2 |
|---|---|---|---|
| T1 Big Ben sunset | 8 | 7 | 7 |
| T2 Oxford Street | 12 | 8 | 13 |
| T3 Describe it | 7 | 5 | 8 |
| T4 Paris trip | 9 | 7 | 8 |
| T5 Viewfinder | 5 | 7 | 8 |
| T6 Save, remind, Saved | 7 | 6 | 6 |
| T7 Now | 6 | 6 | 4 |
| T8 Share | 7 | 12 | 5 |
| **Sum** | **61** | **58** | **59** |
| Commands | 68 | 90 | about 84 |

No crash. The sums are level with every run since 6.35.0 (58 to 62, one 67): they do not show a gain. The street is still
the hardest task, and its cause in round 2 was fixed after the run, so no run has measured that fix.

| Round | What Ali met | Verdict | Done |
|---|---|---|---|
| 1 | Share: "Publish online" opened instead of a link | **Driver**: the system list was one target | The app's own list; the driver presses rows |
| 1 | Five Backs home from When | App | A house on the masthead's disc |
| 1 | "Two dates" on Where to stand; a cut line about a building | App words | One date in the head; Sun height folded |
| 2 | "Never at the far end" for Oxford Street: You on Regent Street | **App**: the row picked was the street's article, with no line, so the ends were not set | The line is asked for after the pick; streets first in the search |
| 2 | "Jan 23" over a list starting Dec 23 | App: round 1's shorter head had lost the reason | "First day with a spot on land: …"; the reason under the sooner row's date |
| 2 | Allow in the bar, then Android asked | App | Android's question alone |
| 2 | "A moon shot, from your words." over its own note | App | The note only |
| 2 | "No answer from the map search" once | The map service (it refuses this computer at times) | - |
| 2 | Read aloud pressed by accident | App words | The bar says how to turn it off |
| 2 | Golden hour beside Sunset; the forecast on a plan | As designed | - |

