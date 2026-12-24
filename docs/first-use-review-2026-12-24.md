# First-use review of 6.43.0 (2026-12-24)

Owner: "Do the open ones and reduce confusion, and full test for difficulty scoring and confusion".

Testers who had never seen the app, on fresh installs, did fixed tasks in the real app through a remote control (no phone: Android simulated on
a computer, the real map and search). Each task is scored 1 (easy) to 5 (hard) for complexity, difficulty and confusion, so a task is 3 to 15.

**Round A** was on the first build of 6.43.0; what it hit was fixed; **round B** was on the finished build.

## Round A: what it hit, and what was changed

| Seen | Changed |
|---|---|
| A plan's times moved by an hour once saved (the city's time zone could not be asked) | The country's own time zone, when it keeps one |
| "Golden hour" and "Sun rises" on a moon shot in the viewfinder | Moon words only |
| Saved opened on Trips; the shot just saved was under All shots | The Saved tab opens on All shots |
| "Before then the sun sets too far south of this street": what does that mean? | "Until then the sun sets to the left of the street." |
| Which end of Oxford Street do I stand at? | The answer starts "Look west down Oxford Street" |
| "Also every day to Dec 31": which day do I go? | "or any day to Dec 31" |
| "A moon shot, from your words.": what is it telling me? | Gone |
| "The service is busy or the account is out of credit", with no account | "Claude is busy." and what to do |
| "6° off the line" on a shot sent by a friend | "6° to the right of Eiffel Tower" |
| No Share under a shot's three dots in Saved | Send to someone |
| Names cut in Saved: "Eiffel Tower, m…" | The name alone; Moon or Sunset is on the line under it |

One tester's plan was refused three times by Claude's service that hour; the other's worked, so its T4 (13 of 15) is the service, not the app.

## The scores: four blind runs of the eight tasks

Runs 1 to 3 on the build meant for release; run 4 after fixing what they hit. No crash in any run.

| Task (complexity + difficulty + confusion) | Run 1 | Run 2 | Run 3 | Run 4 | Average | 6.42.0 |
|---|---|---|---|---|---|---|
| T1 Sunset behind Big Ben | 7 | 8 | 7 | 8 | 7.5 | 6 |
| T2 The sun down Oxford Street | 6 | 9 | 7 | 9 | 7.75 | 8 |
| T3 Full moon over Tower Bridge | 11 | 6 | 6 | 5 | 7 | 6 |
| T4 A 3-day Paris trip | 10 | 9 | 8 | 8 | 8.75 | 7.5 |
| T5 The viewfinder at its moment | 6 | 8 | 5 | 6 | 6.25 | 5.5 |
| T6 Save, remind, find again | 6 | 9 | 6 | 7 | 7 | 8 |
| T7 Sun and moon now | 6 | 6 | 6 | 6 | 6 | 5 |
| T8 Share a shot | 5 | 7 | 6 | 5 | 5.75 | 5 |
| **Sum** (lower is better) | **57** | **62** | **51** | **54** | **56** | **51** |

By kind, each out of 40 (8 is the best possible):

| | Run 1 | Run 2 | Run 3 | Run 4 | Average |
|---|---|---|---|---|---|
| Complexity | 20 | 21 | 16 | 19 | 19 |
| Difficulty | 16 | 17 | 15 | 13 | 15.25 |
| Confusion | 21 | 24 | 20 | 22 | 21.75 |

**No gain is shown.** 56 against 51 for 6.42.0 and 6.41.0 is a little worse, inside the spread between testers (43 to 62 in this release alone; the two
runs of round A gave 43 and 53). Commands per run did go down: 59 on average (67, 52,
61, 57), from 72. Difficulty is low and confusion is what is left.

**What worked**: T6 (saving and finding again) is the one task that got easier, from 8 to 7: nobody looked for a shot folded under its trip. Nobody
pressed the Sun / Moon key by mistake on an answer, where it no longer is.

**Sharing** (six tasks, one run a round): 42 in round A, **34** in round B (6.41.0: 37). **People** (eight tasks, one run a round): 50, then 60 (6.40.0: 56 and 52); the second
tester lost most of it to Describe it, which has no Claude on the practice server, and to a search in which Wikipedia did not answer.

## What the scoring runs hit, and what was changed

| Seen | Changed | Seen again after the change? |
|---|---|---|
| "Full moon over Tower Bridge": every day offered was on water (run 1) | It gave up after 24 days; it looks through the whole year, says it is looking, and each day passed over says why | No (run 4, and one check by hand) |
| The lit **Saved** in the viewfinder looks like a key to press (3 runs) | A filled bookmark, no disc | No |
| "Lined up" beside the chip "Sun behind you" (run 2) | "Lined up behind you" | Run 4 still found the band and the ruler dense |
| "Sun on the horizon" for a sunset (run 2) | "Sunset at its end · on the horizon" | Read, not remarked on by itself |
| "Until then the sun sets to the left of the street" (all runs) | "Today the sun sets 29° to the left …" | **Yes**: run 4 read a contradiction. So it left the answer; it stands over the list of times |
| "The soonest with a spot on land · or any day to Mar 24" mixes two ideas (run 2) | The first half alone | No |
| The Saved tab, pressed after Save the trip, showed Trips (runs 1 and 2) | All shots | No |
| The message to a friend does not say where to stand (sharing) | "Stand 710 m NE of Big Ben" in it | Not run again |
| "Big Ben" is a list of Australian peaks (sharing, People) | Wikipedia is asked twice; it had not answered | Not run again |
| An icon beside Follow with no words (People) | Ask to be friends, in words, in the three dots | Not run again |

Reported and checked, not so: "Back from the viewfinder skips the shot" (runs 2 and 3): the pictures show the shot, then the trip.

## Left
- **Android's permission questions with no word first** (4 of 6 runs). In 6.42 the app asked before Android did, and testers complained of being asked twice.
  Neither pleases; one question is fewer presses.
- **The link is long** until the server is updated (every run).
- **The plan's wait**, 1 to 2 minutes (3 runs), mostly Claude.
- "Use 32 mm (1.3x on a phone)" is jargon to some (3 runs); a photographer needs it.
- The viewfinder is dense for a first look (run 4).
