# Full review of 6.17.1, 2026-12-15

The owner asked for a full review: the workflow, the gaps, the UI and UX, what confuses people, a blind test, a bug sweep,
and what is hard. Nothing was changed in the app. Every finding below was checked against the code or the pictures. Findings
that came from the test driver, not the app, are listed apart in section 7.

## 1. What ran
| Check | What it was | Result |
|---|---|---|
| Blind test | "Ali" (a Haiku model playing a first-time user) on a fresh install with every guide already marked seen (`ALI_NOGUIDES`). The same 8 tasks as the 6.15 and 6.17.0 runs. | 8 of 8 done, 89 commands |
| Expert bug hunt | A second tester working through every tab, every Shot planner answer, Back at every step, Settings, the Trip planner and edge cases (taps at sea, nonsense searches, Back pressed many times). | 181 commands, no crash, no blank screen, 17 findings (3 called major) |
| Test suite | Every unit and screen test, and the monkey (random taps). | 158 tests: 157 pass, 4 skipped, 1 fails (`LandscapeTest.yourShotAndTheViewfinder`, see 4.8) |
| Screen pictures | The suite's 344 pictures, looked at for Home, the Shot planner path, Your shot, Now and the plan. | see section 5 |
| Code reading | Each open finding from the 6.15 and 6.17.0 runs, checked in the code. | see sections 4 and 5 |

## 2. The blind test against earlier versions
Scores run from 1 (easy) to 5 (hard). "Sum" adds complexity, difficulty and confusion for a task.

| Task | 6.15 sum | 6.17.0 sum | **6.17.1 sum** | 6.17.1 commands | Done |
|---|---|---|---|---|---|
| T1 Sunset behind Big Ben | 6 | 6 | **5** | 6 | yes |
| T2 Sun down Oxford Street | 12 | 10 | **12** | 19 | yes, through Behind you |
| T3 "Full moon over Tower Bridge" | 13 | 12 | **8** | 9 | yes, at the first try |
| T4 3 days in Paris from next week | 12 | 11 | **8** | 16 | yes, on the right dates |
| T5 Viewfinder at the moment | 6 | 6 | **4** | 3 | yes |
| T6 Save, reminder, find in Saved | 4 | 8 | **12** | 25 | yes, over budget |
| T7 Sun and moon now | 4 | 10 | **4** | 3 | yes |
| T8 Share | 3 | 7 | **6** | 5 | yes |
| **All tasks** | 60 | 70 | **59** | 86 | **8 of 8** (6.17.0: 6 of 8) |

Startup scored 2, 1, 2 (the same as before).

**Better:**
- Now (T7) went from 10 back to 4. The 6.17.1 fixes held: the question stays on screen, and the time zone follows the pin.
- The moon request (T3) worked at the first try.
- The trip (T4) landed on the right dates.

**Still hard:**
- **T6 (12).** Once a shot is in a trip, Saved's Shots tab shows only the trip, so there was no single shot left to set a reminder on. The tester made a new shot to finish the task.
- **T2 (12).** The words "far end" and "Behind you", and placing the far end at your own location, slowed the tester down.

## 3. The workflow, as a first-time user meets it
```
Home ─┬─ Trip planner (a page): form → working (about 2.5 min) → plan → Save the trip → Saved, Trip
      └─ Shot planner: "What do you have in mind?"
           ├─ Describe it → (Claude) → The days ─or─ Where to stand → Your shot → viewfinder
           ├─ A subject  → Your subject → How you want it → Where to stand → Your shot → viewfinder
           │                                  └─ Compose it yourself → Build the shot → Your shot
           ├─ A street   → The far end → Where you stand → When → Your shot → viewfinder
           └─ Where I'll stand → your spot → viewfinder (turn, play the days, Save)
Tabs: Saved · Now · Plan · People · Settings
```
**Gaps in the flow:**
- **W1. One path, five names.** The user picks "A subject", "A street" or "Describe it". From then on the app uses its internal names: Continue says "Line up a street, The far end"; the guides say "Find the spot" and "Build the shot"; and the step bar restarts its count when a branch begins ("1 of 3 · Describe it", then "3 of 4 · Where to stand"). The bug hunter reported this as a skipped step.
- **W2. Saving happens in four places, each a little differently.**
  - Save the trip saves every shot and turns their reminders on.
  - Your shot has Save.
  - The viewfinder has Save ("Already saved as …").
  - The bell saves and reminds.

  Both testers in both runs lost time in T6. After Save the trip there was "nothing to do", and Saved's Shots tab hid the trip's shots inside one trip row.
- **W3. Getting Home takes three or four Back presses** from inside a path, each landing somewhere different. Close exists only on Your shot. A first-time user has no "Home" key inside a path, and a fifth Back press closes the app.
- **W4. Describe it waits without a way out** (confirmed in code, `MainActivity.runDescribe`).
  - While Claude works, the field and the key are greyed. There is no seconds count and no Cancel, unlike Where to stand since 6.15.
  - The request can run for up to 9 minutes (`Covers.client` timeout).
  - Pressing Back leaves the request running (see bug B2).
- **W5. The far-end step offers your own location as the far end.** On The far end, "Go to my location" asks "Put the far end here?" (6.17). You almost never stand at the far end of the street you photograph, so the question offers the wrong point.
- **W6. Skip for now still opens Your gear.** Two runs in a row said this read as "skip didn't skip".

## 4. Bugs (confirmed)
| # | Severity | What happens | Cause in the code |
|---|---|---|---|
| B1 | **major** | **Opening the viewfinder on an upright phone breaks Find the spot.** In one run, How you want it showed "Distance 590 m to 730 m". After a visit to the viewfinder it said "no distance works", and Next went grey. | The viewfinder saves `portrait` when it closes (`MainActivity` line 3554), and `findAsk()` reads that value in `Spots.distanceForLens(…, portrait)`. A portrait frame gives a nearer distance range, so it no longer meets the heights' range. A setting of one screen silently changes another screen's answer. |
| B2 | **major** | **Describe it applies a stale answer.** Press Back while Claude works, start the Shot planner again and open Describe it. The screen says "Working it out…" with empty words, then the old answer lands in it. | `startTool(ONE)` clears the words but not `aiBusy`, and does not bump `aiGen`. The answer only checks that Describe it is the step showing. |
| B3 | **major** | **The head and the list of Where to stand disagree.** The head said "Dec 23 · 5:11 PM, Moon going up", while the list put "Soonest" on Dec 23, 5:31 AM (going down). | The soonest spot was on the Thames, so 5.15's "the soonest on land" picked another run. The only explanation was a short message bar, which went away. The list still marks the water run "Soonest" and does not say why it was passed over. |
| B4 | major | **Now, the first time:** the sheet's "Use my location" key is cut by the tab bar, and the same offer sits in the bar above it. | The sheet's "Where are you?" height does not leave room for the tabs. The location bar repeats the sheet. |
| B5 | minor | **Your shot's head loses its number:** "… medium, 8° up · Distance" ends the second line, and the distance itself is cut off (picture `46-find-your-shot`). | The line is limited to two lines. |
| B6 | minor | **The sun's badge on Your shot's map sits on the scale and the credit** (`46-find-your-shot`). | 5.1.6's rule that the badge keeps clear of them does not hold at that spot. |
| B7 | minor | **Plan cards show an empty grey box when no photo comes.** | The trip's cards draw the moment instead (`FeedMedia.Poster`, 5.22). The plan's cards do not. |
| B8 | minor | **`LandscapeTest.yourShotAndTheViewfinder` fails when the whole class runs and passes alone.** In the class run, Continue lands somewhere without "See it in the viewfinder". | Something static, left by an earlier test, changes the order of events. It has failed since 6.13. |
| B9 | minor | **Old words in labels:** the bell says "Planned. Press to take it off your shoots", and the bar says "Taken off your shoots." (`FrameScreen` 885, `Trip` 1623 and 1935, `MainActivity` 7514). Since 3.0 the word is "shot". The gear rows say "taken" (`Welcome` 392, `PlannerScreen` 408). | Spoken labels (TalkBack, the driver). |
| B10 | minor | **A trip's spoken label repeats its dates:** "Open the trip Lisbon, Dec 15 to 17, Dec 15 to 17 …". | `Trip.tripRow` and the shelf use `t.name` in the description, not `shownName`. |
| B11 | minor | **One subject, two heights:** Describe it gave Big Ben 96 m (Claude's figure), while A subject gave 82 m (from the map). | Describe it takes a height only from a search result's tag. The subject step also reads the building under the pin. |
| B12 | minor | **Continue names a point by its coordinates** ("Shot planner, 35.0, -40.0"). A subject placed at sea gets "Tower · about 100 m", with no word about the sea until Next. | Edge cases. |
| B13 | minor | **The planner shows a raw zone name:** "Its time zone: Etc/UTC", then "Europe/Lisbon". When the lookup fails, it says the phone's zone as if it were the city's. | `PlannerScreen.run` prints `getID()`. |

## 5. UI, UX and what confuses people
- **C1. Words a first-time user does not have.** "Far end", "Set as Far end", "Behind you" (for a street), "See it" (the soonest's key), "Lined up" next to a warning that a building hides the subject, and "211 heights not mapped".
- **C2. Building warnings read as contradictions.**
  - "A building 1.2 km from you (116 m tall) hides the subject's lower 118 m". The maths is right: a building nearer to you hides more of a far subject than its own height. But it reads as an error.
  - The bug hunter's shot was "Lined up" while the viewfinder said a building hides 44 m of an 82 m subject, and Where to stand said nothing about it. That is the 4.9 rule working: for "On top", only the top must show. Where to stand never says so.
- **C3. Claude's words under the app's side.** A plan card says "A big, almost full moon rises … at dusk" under a Moonset label. The app chose the other side of the day, but Claude's words are kept unchecked.
- **C4. The plan card is heavy.** Each card has Edit, Remove, Height, Going down / Going up and Another day: five controls before the photo is even seen (`43-planner-plan`).
- **C5. Saved's two homes for shots** (W2): Shots, and the trips' books. A trip's shots never show under Shots.
- **C6. Home** reads well, and both runs praised the two picture cards. Two things still trip people up:
  - "Plan" (the tab) sounds like "Trip planner".
  - Continue names tools that no longer appear on Home (W1).
- **C7. Now's readout runs on:** "up tomorrow at 8:04 AM · Twilight" wraps to a line that starts with "·". This happens with Both on.
- **C8. The Shot planner's question sits under an empty map.** Half the screen is a map that cannot be used yet (`43-path-question`).
- **C9. "All times, open"** is the spoken label of the tab that is already shown. Testers read it as "press to open". "Shown" would say what it means.

## 6. Difficulties, ranked by what the testers spent
1. **Finding a saved shot and setting its reminder (T6):** 25 commands blind and 23 with guides on 6.17.0. Causes: W2, C5, and the reminder question.
2. **A street (T2):** 19 commands. The far-end words, the location question at the far end (W5), and "it lines up the other way".
3. **The trip's first day:** the date picker. The driver cannot read its cells as keys (section 7), but the form also gives no quick "Next week".
4. **Waiting:** the plan takes about 2.5 min. Describe it can take minutes, with no way out (W4).

## 7. From the driver, not the app
- **"?" bubbles showed nothing.** They are pop-up windows (`Ui.bubble`), and the driver only takes pictures of the screen behind them. The driver should picture pop-ups too.
- **The date picker's day cells and the share menu's rows** are not listed as separate keys (the system's own views).
- **The planner's seconds counted slower than the tester's waits.** The driver's clock is not the wall clock.
- **Landmark photos never came, and the zone read "Etc/UTC".** Wikimedia and Open-Meteo refuse this machine. B7 and B13 are still real: what the app shows when these services fail.

## 8. Proposed fixes, in order
| Order | Fix | Covers |
|---|---|---|
| 1 | Find the spot's lens distances stop reading the viewfinder's orientation. They take the frame the shot will be taken in: landscape unless the user turned it on the shot itself. | B1 |
| 2 | Describe it gets the seconds count and **Cancel**, like Where to stand. Back or a new start cancels the request (bump `aiGen`, clear `aiBusy`). | W4, B2 |
| 3 | When the soonest spot is on water or in a building, the list says so on that run ("on water") and the head adds one line: "The soonest (Dec 23, 5:31 AM) is on the river." | B3 |
| 4 | **Saved, Shots lists every shot**, a trip's shots included under their trip's name, and the trip's book stays as it is. After Save the trip, the message bar says "6 shots saved, reminders on". | W2, C5, T6 |
| 5 | A **Home** key in the step bar's menu (the three dots), and the branch's steps count from the question ("2 of 4 · Your subject"). Continue and the guides use the names the user chose ("A street", "A subject"). | W1, W3 |
| 6 | Now's first sheet fits above the tabs, and the location bar is not shown while the sheet asks. | B4 |
| 7 | On The far end, Go to my location only moves the map. Placing a point at your location is offered on Where you stand. | W5 |
| 8 | Skip for now goes straight Home. Your gear is asked the first time the Trip planner needs a camera. | W6 |
| 9 | Words: "shoots" becomes "shots", "taken" becomes "ticked"; trip labels use `shownName`; "See it" becomes "See the soonest"; a tab's spoken label says "shown"; the zone is named by its place ("Lisbon time", or "this phone's time" when the lookup fails); the building line says "From here a building hides the lower part of the subject". | B9, B10, B13, C1, C2, C9 |
| 10 | Smaller: Your shot's head keeps its distance (B5), the sun badge keeps clear of the scale (B6), plan cards draw the poster (B7), Now's readout line breaks (C7), Describe it takes the map's height when it has one (B11), and the order-dependent landscape test (B8). | rest |
| 11 | The driver pictures pop-ups (section 7). | testing |

Not proposed:
- Fewer controls on a plan card (C4): the owner set them one by one.
- The question's empty map (C8): the map is where the next step happens.
