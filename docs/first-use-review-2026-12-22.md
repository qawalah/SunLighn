# First-time user review, 2026-12-22 (6.40.0)

Owner: "for review runs make multiple to ensure good results". "Ali" and "Mona", Haiku models playing first-time users, drove the
real app on a computer (`AliDriver`, a fresh install, every guide seen, the phone in London), blind. **Five runs of the eight
shot tasks** as every release since 6.15, and **four of People** against practice servers of this repository's 0.11 with invented
people. Round 1 (three and two) ran before the fixes below, round 2 (two and two) on the code released, but for
the last two fixes, which its last run led to. No crash in any.

## The shot tasks
Complexity, difficulty and confusion, 1 (easy) to 5 (hard) each, added: 3 to 15, lower is better.

| Task | 6.38.0 | 6.39.0 (2 runs) | Run 1 | Run 2 | Run 3 | Run 4 | Run 5 | **6.40.0, average** |
|---|---|---|---|---|---|---|---|---|
| T1 Sunset behind Big Ben | 8 | 7, 7 | 5 | 6 | 7 | 8 | 7 | **6.6** |
| T2 Sun down Oxford Street | 12 | 8, 13 | 8 | 7 | 8 | 7 | 7 | **7.4** |
| T3 "Full moon over Tower Bridge" | 7 | 5, 8 | 9 | 7 | 6 | 7 | 5 | **6.8** |
| T4 3 days in Paris from next week | 9 | 7, 8 | 9 | 9 | 10 | 8 | 9 | **9.0** |
| T5 Viewfinder at the moment | 5 | 7, 8 | 4 | 4 | 6 | 6 | 5 | **5.0** |
| T6 Save, reminder, find in Saved | 7 | 6, 6 | 6 | 8 | 7 | 9 | 7 | **7.4** |
| T7 Sun and moon now | 6 | 6, 4 | 5 | 4 | 6 | 4 | 6 | **5.0** |
| T8 Share | 7 | 12, 5 | 6 | 5 | 6 | 6 | 5 | **5.6** |
| **Sum** | **61** | **58, 59** | **52** | **50** | **56** | **55** | **51** | **52.8** |
| Commands | 68 | 90, 84 | 55 | 72 | 64 | 58 | 55 | **61** |

Every run is below every sum since 6.35.0 (58 to 67): the first gain in five releases that is larger than the spread between
runs. The commands went from about 87 to 61. **The street**, the hardest task of every release, came from 10 to 13 down to 7 or 8:
its name alone answers it. What is left is the **trip** (its wait of 2 to 4 minutes) and the words of the first answer.

## People
| Task (Ali) | Run 1 | Run 3 | | Task (Mona) | Run 2 | Run 4 |
|---|---|---|---|---|---|---|
| Find what others share | 6 | 5 | | Make an account | 6 | 4 |
| Something into my plans | 9 | 8 | | Rome's guides, keep one | 3 | 5 |
| Make an account | 10 | 6 | | Follow the maker | 5 | 3 |
| Follow, find a friend | 7 | 6 | | Like and comment | 4 | 5 |
| Like and comment | 5 | 6 | | Plan and publish | 12 | 14 |
| Plan and publish | 6 | 9 | | **Take my guide down** | **13, not done** | **6, done** |
| My profile | 7 | 6 | | Any reactions? | 3 | done, not scored |
| Report or block | 6 | 6 | | Send a guide to a friend | 8 | done, not scored |
| **Sum** | **56** | **52** | | **Sum** | **54** | (first six: **37**, were 43) |

## What they met, checked
| Runs | What | Verdict | Done |
|---|---|---|---|
| s2 | **24 steps looking for how to take a guide down; a second copy of the shot; an empty "Publish the shot"** | **App**: a shot opened from your own guide was a new shot | Edit or take down on your guide; it opens as your saved shot; an equal shot is never saved twice; "Published: edit or take down" in Saved |
| 1, 3 (2 too) | "Next week" made 3 days 7 | **App** (new in 6.40) | The days you set stay |
| 1, 2, 3 | Saved opened on Trips after a shot was kept | App | Opens where the last shot was kept |
| 1, 2, 3 | "Sun rises 8:43" under "Lined up 8:59" on the ruler | App | The second name goes to the needle's other side |
| 1, 2, 3 | "Higher ground hides the sooner times", 74 days away | App words | "Before then, higher ground hides the sun." |
| 1, 3 | A paragraph over the plan; "About a minute" for 3 | App | One line; "Often 1 to 4 minutes" |
| s1 | The account under Sharing online, last in Settings | App | Account, the first card |
| s2 | "Pick other days": every spot was on water | App words | "Tap the map where you can stand, or change the distance." |
| 3 | Which arc is the sun's on Now | App | Sun and Moon in their colours in the two lines |
| s4 | **Find it gave nothing, twice, "no error"** (the practice server has no Claude) | **App**: the reason was a bar that went after some seconds | It stays in red under the words until the next try |
| s4 | Tower Bridge was "House, 9 m, on the map" | **App**: the height mapped under the bridge's middle | A bridge takes the usual 30 m, never what is under it |
| s4 | "This spot is on water" on every day at Tower Bridge | True: the river is on that side at 86 m | The note says what to do; she found a spot by tapping |
| s4 | A tap on the map hit the pencil key | Hers, on the key | - |
| s4 | A guide's link says localhost | The practice server's address | - |
| 1 | "Moon behind Luxor Obelisk (Luxor Obelisk)" in a shared text | App | Said once |
| 1, 4 | Home or a shot "turned to the moon by itself" | The testers' own tap on Moon at Home | - |
| 4 | The bell went off "with no message" | It said "Reminder taken off" with Undo | - |
| 2, 4 | Find it "moved" when the ✕ came | The driver's numbers, not the screen (6.38) | - |
| 5 | "Allow SunLighn" | The driver's drawing of Android's question | The driver says SunWhere |
| all | The phone's share sheet has no friend in it | The driver | - |

Two code reviews ran beside them: 15 findings in the app and 14 in the server, all fixed before release. The worst: a photo taken off a
trip's guide stayed online while the app said it was off; one request without an account could stop the server; anyone could lock
anyone's account; "Open in SunWhere" gave the exact spot of a guide that does not show it.

## Not checked
A real phone; Claude's answers through the new server (the practice servers have no key); a deploy.
