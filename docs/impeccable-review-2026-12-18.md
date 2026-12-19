# Impeccable review, Pocket map (2026-12-18, on 6.25.0)

Owner: "use most of impeccable skills to audit / critique / enhance / clarify for the whole app; focus on Pocket map".
Method: dual-agent. A, a design review of the screen tests' pictures (Pocket map, day and night, phone); B, a native code
audit. The HTML detector does not read Java Views (not applicable). What 6.27.0 fixed is listed in CLAUDE.md's Decisions
for 6.26.0 (6.27.0); 6.28.0 did the rest (CLAUDE.md, Decisions for 6.28.0).

## Scores
- Critique (Nielsen, 0 to 4 each): **25/40**. Visibility 3, match 2, control 3, consistency 1, error prevention 3,
  recognition 2, flexibility 3, minimalism 2, recovery 3, help 3.
- Audit: **13/20**. Accessibility 2, performance 3, theming 3, platform 2, adaptivity 3.

---

# A. Design review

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

---

# B. Code audit

# SunWhere: technical audit (native Android, Pocket map design)

Scope: `app/src/main/java/dev/qawalah/sunlighn/`, the Pocket map design (day paper and the navy night edition). I read the code only. I edited nothing and ran no build. I computed the contrast ratios with the WCAG 2.x formula from the literal palette in `Ui.Palette` (`Ui.java:174-181`, `130-131`, `193`, `197`).

## Scores

| Area | Score (0-4) | Why |
|---|---|---|
| 1. Accessibility (TalkBack, targets, contrast) | **2** | Most keys have descriptions and many have selected states. But the core value inputs (sliders, the time ruler, the day chart) cannot be operated with TalkBack. The Undo bar is never announced. The sun's amber fails as text on paper. Several touch targets are 24 to 42 dp. |
| 2. Performance | **3** | Typefaces are cached, there is a covers memory cache, photos are subsampled, and animations stop when hidden. But the viewfinder allocates per projected point on every frame, and the Saved list decodes full JPEGs on the UI thread for every row on every rebuild. |
| 3. Theming | **3** | The palette goes through `Ui.Palette` throughout. Most literals are intentional (always-paper covers, white over photos). Gaps: about a dozen dialogs force the dark theme over the day UI, and white digits sit on the amber at night. |
| 4. Platform conformance | **2** | Back works today only through the deprecated `onBackPressed`. That path breaks when targetSdk moves to 36, and there is no predictive back. Insets ignore the display cutout in landscape. IME handling relies on the deprecated `getSystemWindowInset*`. |
| 5. Adaptivity | **3** | Tablet, landscape and split screen are handled deliberately (`Ui.wide`/`sideways`, the rail, two columns). The one real breakage is the cutout under the rail (see P2-7). |

**Total: 13/20**

---

## Contrast: Pocket map palette (WCAG ratios)

Day: bg `#ECEBE7`, panel `#F8F7F4`, raised `#E3E1DC`. Night: bg `#121722`, panel `#1A2030`, raised `#222A3C`.

| Pair | Day | Night | Verdict |
|---|---|---|---|
| text `#1C1B19` / `#ECEAE4` on bg / panel / raised | 14.4 / 16.1 / 13.2 | 14.9 / 13.5 / 11.9 | Pass |
| muted `#5E5B55` / `#9AA1AF` on bg / panel / raised (hints, labels, notes) | 5.67 / 6.32 / 5.18 | 6.91 / 6.26 / 5.52 | Pass |
| **accent sun `#D9640A` text on bg / panel / raised** | **3.05 / 3.39 / 2.78** | `#F5A524`: 8.8 / 8.0 / 7.0 | **Day fails 4.5 for body text**; raised fails even 3:1 |
| accent moon `#5747CC` / `#AE9FFF` on bg / panel / raised | 5.54 / 6.17 / 5.06 | 7.9 / 7.1 / 6.3 | Pass |
| you `#1F5FD1` / `#5B95FF` on bg / panel / raised | 4.87 / 5.42 / 4.44 | 6.1 / 5.6 / 4.9 | Pass, except borderline on raised by day |
| **bad `#DC2626` / `#F87171` on bg / panel / raised** (warning notes, red tags) | **4.05** / 4.51 / **3.70** | 6.5 / 5.9 / 5.2 | Day fails on bg and raised for 12.5 sp text |
| main key: ink `#1B1A18` on sun `#D9640A` | 4.78 | ink on `#F5A524`: 8.5 | Pass |
| main key: white on moon `#5747CC` (day) / `#14121F` on `#AE9FFF` (night) | 6.6 | 8.1 | Pass |
| **white digit on amber disc** (`Trip.java:2010`, `:1574`) | **3.63** | **2.04** | Fails; night is unreadable |
| **white digit on violet disc** (same places) | 6.6 | **2.28** | Night fails |
| "said" bar: text `#F3F5FA` on `#0F172A` (day) / `#0F172A` on `#E8EEFC` (night) | 16.4 | 16.4 | Pass |
| **"said" bar's key in the other theme's accent: sun day `#D9640A` on `#E8EEFC`** (shown at night) | — | **3.13** | Fails for the Undo key text |
| route green `#34C759` line on the paper map (`TripMap.java:136`, alpha 170) | 1.86 (less with alpha) | — | Non-text graphic, under 3:1 |
| hairline `line` on bg | 1.29 | 1.47 | Decorative only. Fine, but nothing structural may rely on it. |

---

## Findings

### P1-1. The core value controls cannot be operated with TalkBack (RangeBar, TimeRuler, DayChart)
- **Location:** `RangeBar.java:13` (a bare `View`: no content description, no accessibility delegate or actions). It is used for Sun height, Distance and Lens at `MainActivity.java:3147, 7618, 7665, 7699` and `PlannerScreen.java:1611, 1639`. `TimeRuler.java:76` and `DayChart.java:60` carry a static description only. `getAccessibilityClassName`, `setStateDescription`, `AccessibilityDelegate` and `AccessibilityNodeInfo` appear nowhere in the code base.
- **Impact:** A TalkBack user cannot set the sun height, distance or lens range on How you want it, and cannot set the time of day on Now. The day row's ‹ › only changes the day. This is the app's main question, so the controls are effectively unusable for screen-reader users.
- **Recommendation:** In each of the three views:
  - Override `onInitializeAccessibilityNodeInfo`. Set `setClassName(SeekBar.class.getName())` and `setRangeInfo(RangeInfo.obtain(RANGE_TYPE_FLOAT, min, max, value))`. Add `AccessibilityAction.ACTION_SCROLL_FORWARD`/`BACKWARD` (plus `ACTION_SET_PROGRESS` on API 24+).
  - Handle these in `performAccessibilityAction`, stepping 0.5° for heights, one stop for the lens, and 10 minutes for time.
  - Call `setStateDescription(...)` on API 30+ with "3° to 15°" or "5:42 PM, golden hour" whenever the value changes.
  - For `RangeBar` with two thumbs, expose two virtual children through an `ExploreByTouchHelper`-style `AccessibilityNodeProvider`. Alternatively, treat focus as the low thumb and a double tap as switching to the high thumb.

### P1-2. The "said" bar (Undo for Remove, Delete trip and pin moves) is never announced, and it times out
- **Location:** `MainActivity.java:1831-1837` builds the bar. `MainActivity.java:2021` sets fixed `postDelayed(hideSnack, 4000/7000/10000/20000)`. Neither `setAccessibilityLiveRegion` nor `announceForAccessibility` is called. The only `announceForAccessibility` in the app is `Tour.java:232`.
- **Impact:** Since 5.0 the app uses "Undo, not 'are you sure?'". A TalkBack user deletes a trip, hears nothing, and the Undo disappears before they can reach it. This loses data in practice.
- **Recommendation:**
  - Call `snack.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE)` once at creation.
  - On API 29+, compute each timeout as `am.getRecommendedTimeoutMillis(ms, FLAG_CONTENT_TEXT | FLAG_CONTENT_CONTROLS)`.
  - When `am.isTouchExplorationEnabled()`, do not auto-hide a bar that has an Undo key.

### P1-3. The sun's amber is used as text on paper and fails contrast (Pocket map, day)
- **Location:** `HomeScreen.java:317` ("How it works", 15 sp) and `:335` ("Take the tour"). In `MainActivity.java`: `:5900`, `:6366` ("New here? Take the tour…", 14 sp), `:6672` ("Save this spot"), `:7284` ("More choices", 14 sp) and `:7469` (Where to stand's days line, 13 sp). Also `PlannerScreen.java:851` (12.5 sp), `:1724`, `SearchScreen.java:321`, `TodayPanel.java:58`, `Tour.java:179` (12 sp) and `MapLookSheet.java:162` (12 sp, the chosen look). `Ui.tag` with `p.accent` or `p.amber` covers "Soonest", "Low sun" and "Golden hour" (`MainActivity.java:3482, 3486, 3536, 7788`, 12.5 sp bold). `Trip.java:1797` colours the word "Sun" amber.
- **Impact:** These sit at 3.05 on bg and 3.39 on panel, against a 4.5 requirement. The night edition (8+) and the moon (5+) pass, so this only shows in the default state: day, sun, the light theme since 6.17.
- **Recommendation:**
  - Add `Palette.accentText`. It stays the accent everywhere except the Pocket and Almanac day sun, where it is a darker amber: `#A84A05` gives about 5.0 on panel and 4.5 on bg. Check `#9C4504` if raised surfaces matter.
  - Use it for every accent-coloured `TextView` and span, and for `Ui.tag`.
  - Keep `p.accent` for fills, lines, the disc and the main key (ink on fill already passes at 4.78).

### P1-4. Back is wired only through the deprecated `onBackPressed`; targetSdk 36 breaks it and there is no predictive back
- **Location:** `MainActivity.java:4467` (`onBackPressed`). The comment at `:4462-4465` relies on "targetSdk 35 and no enableOnBackInvokedCallback". The manifest's `<application>` (`AndroidManifest.xml:32`) does not set `android:enableOnBackInvokedCallback`.
- **Impact:** The app works on Android 15 today. Once targetSdk is raised to 36 (Play requires it within about a year), predictive back is on by default: `onBackPressed` is no longer called and Back leaves the app from every screen. CLAUDE.md's Back table is the most heavily specified behaviour in the app. There is also no back-preview animation.
- **Recommendation:** Do both now:
  1. Set `android:enableOnBackInvokedCallback="false"` explicitly on `<application>`, so a future targetSdk bump cannot silently change Back.
  2. Plan the migration. On API 33+, register one `getOnBackInvokedDispatcher().registerOnBackInvokedCallback(PRIORITY_DEFAULT, this::handleBack)` and move the body of `onBackPressed` into `handleBack()`. On Home, unregister it (or call `finish()`) so the system's back-to-home animation plays.

### P2-1. The viewfinder allocates per point, per frame
- **Location:** `FrameView.at()` (`FrameView.java:623-627`) returns `new float[]`. `FrameMath.project` (`FrameMath.java:174`) returns `new double[]`. Both run for every sample in `drawPath` (`:839-876`), twice per frame (sun and moon), and again for the labels. The labels loop also recomputes `at(sunAz, sunAlt)` per label (`:861`). Per frame, the code also creates a `new DashPathEffect` (`:852, :887, :681`), a `new LinearGradient` for the sky (`:802`), `new RadialGradient`s for the sun and moon glow (`:815, :895, :909, :952`), a `new Path` (`:730`), and `new float[corners][]` in the buildings code (`:997`). `Shadows.on(getContext())` (`:324`) reads SharedPreferences inside `onDraw`.
- **Impact:** Play, fast forward (a 40 ms tick), the drag that turns the camera and AR all redraw continuously. The garbage that results causes GC jank on mid-range phones (the owner's test phone is a Note 8).
- **Recommendation:**
  - Add `private boolean at(double az, double alt, float[] out)` and a `FrameMath.project(..., double[] out)` overload, and reuse two scratch arrays.
  - Cache the `DashPathEffect`s as final fields (they depend only on `k`).
  - Cache the sky shader keyed on `(h, sunAlt rounded to 0.1°, compose)` and the glow shaders keyed on `(radius, colour)`.
  - Hoist `Shadows.on` into a field set by the screen.

### P2-2. Saved decodes full 960×540 landmark JPEGs on the UI thread for every row, on every rebuild, with no cache
- **Location:** `Landmarks.kept` (`Landmarks.java:92-96`) calls `BitmapFactory.decodeFile` with no options and no cache. Callers are `Trip.thumb` (`Trip.java:1768`, a 56 dp square, per shot row in `:1839`), `Trip.loadPhoto` (`:1702`) and `MainActivity.java:5446`. `Trip.render` (`:793-798`) rebuilds the whole list (`removeAllViews`) inside a `ScrollView`/`LinearLayout`; the app has no `RecyclerView` or `ListView` anywhere.
- **Impact:** A Saved tab with 30 shots runs 30 disk reads and decodes of about 2 MB ARGB each on the main thread whenever it rebuilds (open, remove, Undo, sync). That means jank, and memory pressure from roughly 60 MB of short-lived bitmaps.
- **Recommendation:**
  - Give `Landmarks` an `LruCache<String,Bitmap>` sized at 1/8 of `maxMemory`.
  - Add `kept(c, name, lat, lon, int targetPx)`, which uses `inJustDecodeBounds` plus `inSampleSize` as `Photos.java:44-51` already does. Pass `dp(56)` for thumbs.
  - Decode off the main thread and set the image with `post`. The thumb already starts from a drawn `FeedMedia.Poster` placeholder, so an asynchronous load is invisible to the user.

### P2-3. The icon keys and row keys expose no "button" role or on/off state to TalkBack
- **Location:** `Ui.IconButton extends View` (`Ui.java:1124`). It is used for every map key, the ? key, the bell, the three dots and the viewfinder keys. `setLit` (`:1188`) changes only the tint. The `LinearLayout` keys (`iconKey` `:447`, `namedKey` `:1413`, `roundKey` `:1397`, Home's link rows, Saved rows) are similar, and nothing in the code base overrides `getAccessibilityClassName`.
- **Impact:** TalkBack reads "Remind me, double-tap to activate" with no "Button" role and no "on" or "off". Lit keys (the 3D map, the reminder set, Both) sound identical to unlit ones.
- **Recommendation:**
  - In `IconButton`, override `getAccessibilityClassName()` to return `android.widget.Button.class.getName()`. In `setLit`, call `setStateDescription(on ? "On" : "Off")` on API 30+, or append it to the content description.
  - Add one helper, `Ui.asButton(View)`, that installs an `AccessibilityDelegate` setting `info.setClassName(Button.class.getName())`. Call it from `pressable(...)`, since every key already goes through `pressable`.

### P2-4. Touch targets under 48 dp
- **Location:**
  - `Ui.segmented` parts: `setMinHeight(dp(38))` (`Ui.java:679`), and 42 dp with icons (`:724`). These are Behind subject / Behind you, On foot / Drone, Horizon / Middle / On top, and Right behind it / Beside it.
  - `Ui.smallButton`: 40 dp (`Ui.java:647`).
  - `Ui.iconKey`: 44 dp (`Ui.java:450`; People, Saved's file keys).
  - Home's "How it works": 15 sp text with 6, 9 or 12 dp vertical padding (`HomeScreen.java:318-319`), about 31 to 43 dp. "Take the tour" has a 40 dp minimum (`:330`).
  - "More choices" / "Fewer choices": 12 + 4 dp padding on 14 sp text (`MainActivity.java:7287`; `PlannerScreen.java:1724`; `SearchScreen.java:321`), about 34 dp.
  - The sheet's grab zone: 24 dp tall (`Sheet.java:102`).
  - Viewfinder keys and lens −/+: 44 dp (`FrameScreen.java:409-410, 533, 1793`).
- **Impact:** Mis-taps on the controls used most in the Shot planner. The Material minimum is 48×48 dp.
- **Recommendation:**
  - Raise `segmented` parts to `setMinHeight(dp(42))` inside the 3 dp track, so the whole control is at least 48 dp, and make the track's padding part of each part's hit area (an expanded `TouchDelegate`, or a 0 dp track padding with an inset background).
  - Set `smallButton` and `iconKey` to 48 dp.
  - Give link-style TextViews `setMinHeight(dp(48))` with `Gravity.CENTER_VERTICAL` instead of padding.
  - Make the grab zone 32 to 40 dp tall (it is full width).

### P2-5. White digits on the body colour are unreadable at night (and fail by day)
- **Location:** `Trip.java:2010` (`numberMark`: `0xFFFFFFFF` on `p.amber`/`p.violet`) and `Trip.java:1574` (a shot card's number on `bodyColour`).
- **Impact:** 2.04 on amber and 2.28 on violet at night; 3.63 on amber by day. These numbers tie the trip's list to its map, so they carry meaning.
- **Recommendation:** Use `p.ink` instead. It is already defined as the readable ink on the accent: `#1B1A18` on the sun and `#14121F` on the night moon. Or pick per colour, dark on `amber` and on the night `violet`, white on the day `violet`.

### P2-6. About a dozen map-screen dialogs force the dark theme over the paper day UI
- **Location:** In `MainActivity.java`: `:1179` (the map's press-and-hold menu), `:1389` (the building height dialog), `:1445`, `:1481`, `:470`, `:488`, `:518`, `:5372` and `:5456`. Each uses `THEME_DEVICE_DEFAULT_DARK` unconditionally, while about eight others use `p.night ? DARK : LIGHT` (e.g. `:342`, `:4505`, `:5244`). `:8317` uses the activity theme (`Theme.DeviceDefault`, `AndroidManifest.xml:37`, which is dark). `:1381` hardcodes `0xFFFF8A80` for "Hide this building", which is only readable on the dark dialog.
- **Impact:** On a day phone, pressing and holding the map or editing a building flashes a dark system dialog over paper. That is inconsistent with the Pocket map look, and the hardcoded salmon key is tied to that accident.
- **Recommendation:**
  - Add `Ui.dialog(Context c, Palette p)`, which returns `new AlertDialog.Builder(c, p.night ? THEME_DEVICE_DEFAULT_DARK : THEME_DEVICE_DEFAULT_LIGHT)`, and route every builder through it. Keep DARK only over the viewfinder, where it is commented as such at `:3949`.
  - Replace `0xFFFF8A80` with `p.bad`.
  - Run `Ui.ink(EditText, p)` on the dialog fields; `heightField` likely already does.

### P2-7. Insets ignore the display cutout; landscape can put the rail or step bar under a punch-hole
- **Location:** `MainActivity.java:236-242` reads only `getSystemWindowInset*`. There is no `getDisplayCutout`, no `layoutInDisplayCutoutMode` and no `WindowInsets.Type`. The window is edge to edge (`setupWindow`, `:574-581`), and the app turns since 5.1.
- **Impact:** Edge to edge is forced at targetSdk 35, so cutout mode defaults to ALWAYS. On a phone held sideways, the cutout sits on the left or right edge, where `getSystemWindowInsetLeft/Right` is usually 0. The `TabBar` rail and the left sheet column can then be drawn under the camera hole.
- **Recommendation:** On API 30+, read `insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout())` for left, top and right. Read `Type.systemBars() | Type.ime()` for bottom, which is explicit rather than the deprecated compat union. On API 28-29, fold in `insets.getDisplayCutout().getSafeInset*()`.

### P2-8. The warning-red notes fail on page backgrounds by day
- **Location:** `Ui.Note.color(p.bad)` (`Ui.java:522-526`) at 12.5 sp. The red tags are `Ui.tag(..., p.bad)` (`MainActivity.java:7787`).
- **Impact:** 4.05 on bg and 3.70 on raised, which matters where notes sit on Settings' page background or in raised cards. These are the "why it won't work" messages.
- **Recommendation:** Set the Pocket day `bad` to `#C21F1F` (about 5.4 on bg and 4.9 on raised), or add `badText` alongside `accentText` (P1-3).

### P3-1. Canvas text uses linear `scaledDensity` (Android 14+ non-linear font scaling ignored)
- **Location:** `FrameView.java:98`, `TimeRuler.java:72`, `DayChart.java:59`, `MainActivity.java:8550`, `Tutorial.java:1164, 1225`, `LibreMap.java:124`, `OsmMap.java:41`, and the line height at `Ui.java:516`.
- **Impact:** At 200% font scale, ruler and chart labels double in size and collide, where the system would scale them non-linearly. `scaledDensity` is deprecated in API 34.
- **Recommendation:** Use `TypedValue.applyDimension(COMPLEX_UNIT_SP, v, metrics)`, which applies the non-linear curve on API 34+.

### P3-2. The sheet's grab zone is reachable but uninformative for TalkBack
- **Location:** `Sheet.java:98-101`.
- **Impact:** The description is always "Pull the sheet up or down", even while the zone is invisible and not pullable. The current height is never said.
- **Recommendation:** Set `grabZone.setImportantForAccessibility(pullable ? YES : NO)`. Describe it as "Sheet, half height. Double-tap to expand." (or use `setStateDescription`), and add `ACTION_EXPAND`/`ACTION_COLLAPSE`.

### P3-3. Animated scenes allocate on every frame
- **Location:** `Welcome.java:542` (`new LinearGradient`), `:605` (`new Path`) and `:634` (`new DashPathEffect`) in a 13 s loop. Also `PlannerAnim.java:155, 177` (`DashPathEffect`), `FeedMedia.java:231, 254, 269`, `TripMap.java:127, 145, 150`, `Ui.Glow.draw` (`Ui.java:1066, 1076`: two `RectF` per frame, breathing forever on Home's Take the tour), and `DayChart.java:165, 182` (`new RectF`, `String.format` for 24 hour labels per draw).
- **Impact:** Small, steady GC churn while Welcome, the planner scene or Home's glow is on screen.
- **Recommendation:** Hoist these into fields; precompute the hour labels `"00".."24"` once.

### P3-4. The IME relies on the deprecated insets union and an unspecified `windowSoftInputMode`
- **Location:** The manifest `<activity>` has no `windowSoftInputMode`. `insetBottom` comes from `getSystemWindowInsetBottom()` (`MainActivity.java:238`).
- **Impact:** Whether the keyboard height is included depends on the system's guess of adjustResize. 5.10 already had to work around Home rebuilding on IME changes.
- **Recommendation:** Declare `android:windowSoftInputMode="adjustResize"`. On API 30+, read `Type.ime()` separately and apply it only to the screen holding the focused field, never to the tab bar's padding.

### P3-5. The route green on the trip map is low contrast
- **Location:** `TripMap.java:136`.
- **Impact:** `withAlpha(ROUTE_GREEN, 170)` on the paper map is under 1.9:1 for a meaningful line (the subject's line).
- **Recommendation:** In Pocket map, use the body colour (as the main map does since 3.7) or `p.you`.

---

## Patterns

- **Accessibility metadata is per call, not per primitive.** Content descriptions are good almost everywhere, but role, state and value are never set centrally. Putting `asButton` in `Ui.pressable`, a state description in `IconButton.setLit`, and range info in the three custom value views would fix most of category 1 in about four places.
- **One accent serves two jobs.** `p.accent` is used both as a fill (where it passes with `p.ink`) and as text colour (where the day sun fails). A separate `accentText` (and `badText`) token would fix every instance in one place.
- **Draw code allocates in the hot loops.** The draw code is clear but allocates freely (`new float[]` returns, per-draw shaders and path effects). This is fine for still screens; it costs frames in the viewfinder, which is the one screen that animates continuously.
- **Lists are rebuilt wholesale.** Lists are `LinearLayout`s rebuilt with `removeAllViews()`. This is acceptable at the current sizes only if what each row does is cheap, which the landmark decode is not.
- **System dialog theming is ad hoc** (forced DARK, light-or-dark by `p.night`, or the activity default).

## Positive findings

- Text sizes go through `setTextSize(sp)` (`Ui.text`, `Ui.java:427-436`). Canvas text multiplies by `scaledDensity`, so the user's font scale is honoured throughout, and there are no px font sizes beyond the deliberate shrink-to-fit in `Ui.oneLine`.
- Content descriptions are broad and specific: tabs say "shown", `PickSheet` rows say "chosen", the dropdown says "label: value" (with the 6.14 "null" fix), and `TabBar` and the segmented parts use `setSelected`. Headings use `setAccessibilityHeading` (`Ui.pageTitle`, Settings, People, Search, Trip).
- `IconButton.small()` was already raised to 48 dp (5.1.6). The tab keys, dropdowns (52 dp), `PickSheet` rows (48 and 72 dp), `bigTabs` (48 dp), `spotKey` (48 dp) and `namedKey` meet the target.
- The core Pocket palette (ink and muted on paper, the whole night edition, the main key's ink on its fill, the moon accent) passes AA comfortably. The night edition passes every pair tested except the white digits.
- Typefaces are created once and cached (`Ui.font`, `Ui.mono`). `Covers.cached` has a memory cache. `Photos` subsamples with `inJustDecodeBounds` and `inSampleSize`.
- Animations respect "remove animations" (`areAnimatorsEnabled` in Home, Sheet, Reveal, PlannerAnim, Trip, People, FeedMedia). Looping scenes stop when not shown (`isShown()` and `onVisibilityAggregated` in `Welcome.java:526`, `PlannerAnim.java:87-89, 204`).
- The pages under the top page are hidden (`hideUnderPages`, 4.10.1), which removes overdraw of the map under full-screen pages.
- Window resizes, folds and split screen are handled without a restart (`configChanges`, the root layout listener at `MainActivity.java:246`). The ? bubble flips above its key when the nav bar would cover it (`Ui.java:633-641`).
