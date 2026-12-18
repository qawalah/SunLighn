---
target: whole app, Pocket map
total_score: 25
max_score: 40
na_heuristics: 
p0_count: 0
p1_count: 5
target_identity: "file:/home/user/SunLighn/app/src/main/java/dev/qawalah/sunlighn"
timestamp: 2026-12-18T20-43-35Z
slug: app-src-main-java-dev-qawalah-sunlighn
---
Method: dual-agent (A: design review of screen-test pictures · B: native code audit). Pocket map, 6.25.0. Score 25/40; audit 13/20.

# SunWhere — Pocket map critique (Assessment A: design review + clarify pass)
Reviewed ~45 Robolectric screens (phone, Pocket map, day + night). Blank map areas ignored (no tiles in Robolectric).

## Design specificity verdict
**Authored, not generic — but the authorship is concentrated in a few places and dilutes as you go deeper.**
Welcome, Home (quarter-disc cover, "Get the **sun** exactly **where**"), the drawn mode cards, the How-you-want-it
pictograms, the trip shelf covers and the guides' city-map pictures are clearly this product's own Braun/booklet
language. Inside the tools it falls back to a "generic map app with a bottom sheet": stacked grey segmented
tracks, outlined pills, round icon keys, many grey sub-lines joined by "·". The viewfinder and Build the shot
abandon Pocket map's paper entirely (graphite + a second, lighter orange), so the design reads as three products.

## Nielsen heuristics (0–4)
| # | Heuristic | Score | Why |
|---|---|---|---|
| 1 | Visibility of system status | 3 | Step counter, "Working it out… 7 s", planner step list, Pull-up hints. Hurt by "Pull up for the day chart" shown while the chart is visible. |
| 2 | Match with real world | 2 | Photographer language is good ("Golden hour", "Silhouette") but "Lined up", "Far end", "Where it sits", "0° to 1° up", bearings, "177° off the line" are engineer words; "Sun behind subject" on a street that has no subject. |
| 3 | User control & freedom | 3 | Back table is thorough, Undo everywhere, Close/Home. |
| 4 | Consistency & standards | 1 | Same idea, many names (see Words list); Close as a filled button on Your shot but a round named key on Where to stand; two oranges; green vs body-coloured line; Viewfinder demoted to an outline chip on When. |
| 5 | Error prevention | 3 | Dimmed Next says why, red distances on slider, refusal of water spots. |
| 6 | Recognition over recall | 2 | Choices summarised twice on How you want it; map keys unlabelled (pencil = Edit buildings is unguessable); many ? bubbles needed. |
| 7 | Flexibility & efficiency | 3 | Describe it, Continue, Your spots, search links, tours. |
| 8 | Aesthetic & minimalist | 2 | Viewfinder says "Lined up" six times; Where to stand shows 7 actions before the picture; long "·" strings wrap. |
| 9 | Error recovery | 3 | Never-lines-up offers a fix ("Put the sun on the horizon"); truncated reasons hide the why. |
| 10 | Help & docs | 3 | Guides, tours, ? bubbles — rich, maybe too rich (Home + question both push the tour). |
| | **Total** | **25/40** | |

## Strengths
1. **Home and Welcome are genuinely distinctive.** The quarter-disc cover, the coloured "sun / where" headline and the two drawn mode cards (`HomeScreen`, `ModeArt`) are memorable and brand-true; the Sun/Moon swap re-colours the whole page with purpose (01, 01b).
2. **The answer is large and first** on When (`3:44 PM`, bearing beside it, 42-line-when) and Your shot (`Jan 1 · 9:27 AM`), and the Trip guide's day pages with big times read like a printed booklet (13b).
3. **How you want it's four pictograms** (43-find-how-you-want-the-sun, `Presets`) turn abstract parameters into pictures a photographer recognises instantly — the best piece of IA in the app.

## Priority issues

### P1-1 · "Lined up" is said six times on one viewfinder (3-frame, 6c-frame-camera)
Band "Lined up · Tomorrow", yellow pill "Lined up" over the subject, "‹ Last lined up", centre label "Lined up", "Next › lined up", ruler pin "Lined up 3:44 PM" (Camera layout adds "● Lined up"). The yellow pill (`FrameView.java:1212`, `pill(c, "Lined up", …)`) is exactly the kind of label-over-the-subject the owner removed in 6.24, and it reappears on Your shot's still picture (16b, 45-find-list).
**Why**: noise on the one screen used at golden hour; the pill covers the very point (sun on subject) the user is judging.
**Fix**: keep the ring as the only in-scene mark; drop the pill when the ring is drawn (or move it to the fixed side-chip slot from 6.24). Rename the step keys "‹ Earlier" / "Later ›" with the band already saying "Lined up"; drop the centre "Lined up" label between them (show the offset "4 h before" only when not lined up).

### P1-2 · Same concept, many names (copy consistency) — app-wide
- Where the body is placed on the subject: "Where it sits on the subject" (MainActivity:7316, PlannerScreen:1584), "Where the sun sits on the subject" (17d, ComposeScreen), keys "Horizon / Middle / On top", but guides and summaries say "On the horizon / Behind the middle / Just on top" (`Tutorial.java:1842`, `ComposeScreen.java:53`) and presets "Sun on top".
- Side of line: "Behind subject" (MainActivity:3116) vs "Behind the subject" (PlannerScreen:1577) vs "Where the sun is" heading.
- On a street (no subject by the Words rule) the answer line says "Sun behind subject · on the horizon" (5-answer-dark) while the same screen in 1-answer says "Sun at the far end".
**Why**: CLAUDE.md "one word per idea"; users can't tell if "Just on top" and "On top" are different settings.
**Fix**: one label "Where it sits" with "Horizon / Middle / On top" everywhere (guides, SITS_WORDS, summaries: "On top of the subject"); one side label "Behind the subject / Behind you"; on streets always "at the far end".

### P1-3 · Primary action demoted on When (42-line-when, 1-answer, 30-pocket-night-3-when)
The step's main action (open the viewfinder) is a small outlined chip "Viewfinder" (`MainActivity.java:2972, 3080`, `Ui.smallButton`). The Controls table says the main action is a **filled accent button** ("See it in the viewfinder (When)"). On every other step the filled key exists (Next, Open the viewfinder, Look through the camera).
**Fix**: filled accent key "Open the viewfinder" under the time (matching Your shot); keep the ⋮ beside.

### P1-4 · Where to stand's head is an action pile-up (44-find-spots, 45-find-list)
Under the answer: Next + "Compose it yourself" (wraps to two lines, unequal height) + Save, Remind me, Close round keys, then the picture is pushed below the fold. Close here is a round "named key" (meaning "something done to the shot") while on Your shot Close is a rectangular secondary button — same word, two shapes. "Soonest · Tomorrow to Dec 31 · 13 days" repeats "Tomorrow" from the headline.
**Fix**: Next full-width; move "Compose it yourself" to a quiet text row (it's already on How you want it); keep Save / Remind me as named keys; Close becomes the same secondary button as Your shot (or lives in ⋮). Tag line → "13 days in a row, to Dec 31".

### P1-5 · Two oranges and a stray green break the palette
- Covers/ShareCard use `DISC = 0xFFEE5A1E` (`Covers.java:567`, `ShareCard.java:35`) next to the UI accent `0xFFD9640A` (`Ui.java:130`); on the trip shelf (51c) the red-orange disc sits beside the app's orange tab line. Build the shot / viewfinder use the night amber (`0xFFF5A524`, "Fly here", 17) in a light-theme session.
- Route green `0xFF34C759` (`Ui.ROUTE_GREEN`) draws the line on the Trip map (`TripMap.java:136`) and the walk mini-map (`FrameScreen.java:2110`) while every Pocket map line is the body's colour (46, 42). Mini-map dots are orange/blue, not the You-pin/ink-subject marks of 6.19.2.
**Fix**: one sun orange per theme (cover disc = `Ui` accent); line = body colour on all maps; mini-map uses the same pin/ink-dot vocabulary.

### P2-6 · How you want it says the same summary twice and over-labels (43-find-how-you-want-the-sun, 43a)
The head summary "Just on top of the subject, low to medium · 3° to 8° · Distance 209 m to 600 m" is repeated verbatim under More choices; the map chip "Distance 209 m to 600 m" collides with the OSM credit/scale (43, 43a). Unselected preset labels are grey and read as disabled.
**Fix**: show the summary once (head); under More choices only the chevron. Keep map chips clear of the credit (shift credit or chip). Keep unselected labels in ink, selected = ring + bold.

### P2-7 · Wrap/truncation defects in key lines
- "in 19 h" breaks before "h" (42, 1-answer): `Fmt.until` (`Fmt.java:96`) uses a plain space → use `\u00a0` ("in 19 h", "in 40 min", "in 3 days").
- Leading "·" orphans: "· Night" (49-now), "· Distance 209 m to 600 m" (43), "14 days ·\n1 shot" (13b), "on the horizon ·" (13b card).
- Truncated reasons hide the why: "No afternoon, going down in the coming year puts th…" (47, `MainActivity.java:3187`), "Shaded: the heights the sun really is on this line in t…" (42, :3190), "Takes about a minute. You can leave this screen: not…" (41b).
**Fix**: non-breaking space before units and after "·" joins (glue each "· item" with NBSP, break only before "·"); shorten the sentences (rewrites below) so they fit one line.

### P2-8 · Describe it's answer isn't an answer (44-describe-found)
Headline "60 days" — a count, not a time and place, against Principle 1 ("the answer first"). Map labels "S" overlap the South tower dot. "Pull up for more" is vague.
**Fix**: headline = soonest "Tomorrow · 1:52 PM", sub-line "and 59 more days"; "Pull up for every day".

### P2-9 · Copy on first-run screens (60c-welcome-gear, 60-welcome, 60b)
"Step 2 of 2" with no visible step 1 on the account path is fine, but "Plans pick the lens for it, in millimetres or as your phone's zoom." is jargon; "Make it" is a vague button. The faded "Sunset · lined up" label bleeds through at the top-right of the gear step's art.
**Fix**: rewrites below; hide the art's label when the art is a header band.

### P2-10 · Two stacked tab bars on People (20-people-me, 26b)
Feed/Friends/Me drawn as the app's own tab bar directly above the app's tab bar: two identical rows of icon-over-name, two accent lines — users read 8 peers. Also guide cards show "Sun 177° off the line" (a published shot that looks broken) and "Distance 2.3 k…".
**Fix**: Feed/Friends/Me as `Ui.tabs` (words with a line under one) at the top, as Saved's Shots/Trip; hide the "off the line" sub-line above ~10° (it's the planner framing, not an error) or say "Framed beside the line".

### P3-11 · Shot planner question over an empty map (43-path-question)
Half the screen is a blank map with three map keys (incl. Edit buildings pencil) while the step asks a non-map question; four glowing books compete with each other; "New here? Take the tour…" duplicates Home's glowing "Take the tour".
**Fix**: let the question sheet take the full height (or hide map keys on ASK); glow only the first unused book; drop the in-sheet tour line once Home's has been seen.

### P3-12 · Search ignores the city typed (11b-search-grouped)
"Riyadh, Kingdom Tower" lists London first (7 results) and Riyadh last, contradicting 5.11/6.19.1 ("a city named in the words still first"). Probably the "near the placed point" rule winning — verify in `Places.grouped`.

## Copy rewrites (old → new; file)
| Old | New | File |
|---|---|---|
| "Start the map where you are?" | "Start at your location?" | MainActivity.java:4455 |
| "Make it" (account) | "Make my account" | Welcome.java:254, SettingsSheet.java:437 |
| "What do you shoot with? Plans pick the lens for it, in millimetres or as your phone's zoom." | "What do you shoot with? Plans tell you which lens or zoom to use." | Welcome.java:343 |
| "Shots and gear stay on this phone either way." | "Your shots stay on this phone either way." | Welcome.java:235 |
| "Kept in your account too." | "Also saved to your account." | Welcome.java:416 |
| "Pull up for more" | "Pull up for every day" (Describe it) | Sheet.java:130 (default) / caller |
| "Pull up for the day chart" (shown while the chart is visible) | "Pull up for the whole day" | MainActivity.java:3032 |
| "Pull up for the other times" | "Pull up for every time" | MainActivity.java:3032 |
| "Shaded: the heights the " + bn + " really is on this line in the coming year, …" | "Shaded: heights the " + bn + " reaches here this year." | MainActivity.java:3190 |
| "No time in the coming year puts the " + bn + " on this line above the horizon." | "This year the " + bn + " never lines up here above the horizon." | MainActivity.java:3187 |
| "Orange is the sun" / "Purple is the moon" | "The curve: the sun's height through the day." / "…the moon's…" (colour-free) | MainActivity.java:3710 |
| "Red on the slider: distances that don't work." | "Red: distances with no result." | ComposeScreen.java:801 |
| "Takes about a minute. You can leave this screen: nothing is saved until Save the trip." | "About a minute. Nothing is saved until Save the trip." | PlannerScreen.java:486 |
| "Read aloud is on: answers are spoken. The speaker key at the top turns it off." | "Read aloud is on. Tap the speaker to turn it off." | PlannerScreen.java:204 |
| "Its time zone could not be looked up: this phone's time is used." | "Times are in this phone's time zone." | PlannerScreen.java:1219 |
| " · a guess: Edit to say yours" | " · a guess (Edit to set yours)" | PlannerScreen.java:401 |
| "Place not known yet" | "Place not named yet" | Trip.java:647 |
| "Tap a shot to open it. Hold it to rename it." | "Tap to open. Hold to rename." | Trip.java:816 |
| "What is it? sets its height." | "Pick what it is to set its height." | Tutorial.java:324, 371 |
| {"On the horizon", "Behind the middle", "Just on top"} | {"Horizon", "Middle", "On top"} (match the keys) | Tutorial.java:1842, ComposeScreen.java:53 |
| "Behind the subject's middle" / "Just on top of the subject" | "Middle of the subject" / "On top of the subject" | MainActivity.java:6876 |
| "Behind the subject" (segment) | "Behind subject" (match the tools) | PlannerScreen.java:1577 |
| "Where it sits on the subject" vs "Where the sun sits on the subject" | "Where it sits" everywhere | MainActivity.java:7316, PlannerScreen.java:1584, ComposeScreen |
| "New here? Take the tour of a first shot." | "New here? Take the tour." | MainActivity.java:6377 |
| "Viewfinder" (When's small key) | "Open the viewfinder" (as filled main key) | MainActivity.java:2972, 3080 |
| "Soonest " + whenShort (no separator, 2-day) | "Soonest · " + … (same as :3074) | MainActivity.java:2966 |
| "Distance … NE of the subject" (walk panel) | "451 m NE of the subject" | FrameScreen.java:2048 |
| "in " + n + " h" | "in " + n + "\u00a0h" (also min, days) | Fmt.java:95-97 |
| "The sun can't be here" | "Out of the sun's reach" (or keep; shorter OK) | FrameView.java:789 |
| "Free days" | "No shots planned" | Trip.java:1087 |
| "Now shows the light where you are. Use your location, or tap the map." | "Where are you? Use your location, or tap the map." (and only when the sheet isn't already asking) | MainActivity.java:7928 |
| answer "° off the line" on published/trip cards | hide below a threshold, or "framed beside the line" | Trip.java:92, MainActivity.java:2869 |
| street answer "Sun behind subject" | "Sun at the far end" (street() branch) | check Trip.java:81 "behind subject" & answer builder |

## Minor observations
- Viewfinder top bar has an uneven gap between Height and Remind me (3-frame); Answer band's grey "Golden hour" on orange has weak contrast.
- Map chips collide with scale bar/credit: "Sun 9:27 AM" over the scale (46), "Far end" under the credit (2-day), "Distance … m" under the credit (43).
- Trip shelf cover: disc square-clips the card's rounded corner and forces "London in win…" truncation; empty skyline leaves a lone ruled line (51c).
- Trip guide card icons (pencil, bin, bell) are unlabelled, against the "named key" rule used on Your shot (13b).
- Edit the shot from a trip still titled "Trip planner" (13f); "Your trip: Yesterday to Dec 30" mixes relative and absolute dates.
- Now: "Now" key looks disabled when already at now (fine) but the location bar duplicates the sheet's question in 49 ("Use my location" twice possible).
- Settings: every row is label + ? + full-width control — tall and repetitive; consider ? only where the name isn't self-explaining (Theme, Accent don't need it).
- Continue card: "A street, The far end" — capital "The" mid-sentence (01); "Shot 1" default names everywhere feel placeholder-like.
- Night When (30-pocket-night-3) "Big Ben" labelled where Line up's far end should say "Far end" — the subject word leaks into the street mode.
- Guides grid (guide-find): the "Where to stand" card lacks the mode icon other titles have; bullets wrap single words ("it.", "area.").
