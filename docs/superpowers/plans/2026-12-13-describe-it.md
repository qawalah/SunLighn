# Describe it Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Plan one shot's first answer, Describe it: words in, Claude reads them, the app finds the days, spot and time,
including the body between two subjects and the sun and moon together.

**Architecture:** `OneShot.java` holds Claude's half (prompt, hand-written schema, parse, ask; `fake` for tests) and the
app's sums (`between`, `together`), plain Java on top of `Spots`. MainActivity gets the tool `Flow.AI` with two steps
(`DESCRIBE`, `FOUND`) and hands a `subject` shot to Find the spot's Where to stand. FrameView draws extra subjects.

**Tech Stack:** Java Android Views, Anthropic Java SDK (as `Planner`), JUnit, Robolectric screen tests.

**Spec:** `docs/superpowers/specs/2026-12-13-describe-it-design.md`

## Global Constraints
- Never change `applicationId`; bump versionCode to 175, versionName 6.3.0.
- Claude never gives times or spots; the app works them out (as `Planner`).
- On foot no spot farther than `Planner.ON_FOOT_MAX` (1500 m); a drone has no limit (`Spots.FARTHEST`).
- No pills (dropdowns only); words as CLAUDE.md's Words: Describe it, Find it, Change it by asking.
- The Claude request goes through `Covers.client(key)` (the server when no key of your own).

## Review Focus
- Two subjects almost behind each other on every day → no days, said in words ("they stand nearly behind each other").
- The moon never in frame with the lens range in the coming year → no days, said with what to widen (a wider lens).
- Claude places a subject far from where the map finds it → the map's point only within 3 km (as the planner).
- No network / no key → the same words as the planner's failures (`Planner.reason`).
- Back from Found or Your shot → the step before; from Describe it → the question, words kept.

---

### Task 1: OneShot sums (between, together)

**Files:** Create `app/src/main/java/dev/qawalah/sunlighn/OneShot.java`; Test `app/src/test/java/dev/qawalah/sunlighn/OneShotTest.java`

**Interfaces:**
- Produces: `static final class Want { int mode; /*SUBJECT=0, BETWEEN=1, TOGETHER=2*/ List<Thing> things; boolean moon, behindYou, drone; int sits, light; double lo, hi, lensLo, lensHi; long from; int days; String said; }`,
  `static final class Thing { String name, wiki; double lat, lon, height; int kind; }`,
  `static final class Found { long timeMs; double alt, bodyAz, youLat, youLon, subLat, subLon, dist, focal, pan; boolean rises; double otherAz, otherAlt, lit; }`,
  `static List<Found> between(Want w, Thing a, Thing b, boolean rises, long from, int days)`,
  `static List<Found> together(Want w, Thing s, boolean rises, long from, int days)`.

- [ ] Test `betweenStandsOnTheLineThroughTheGap`: two points 300 m apart north-south in Riyadh, sun setting 0–5°, 30 days: every Found has bearing(you → midpoint) within 0.5° of bodyAz, A and B on opposite sides of that bearing, dist ≤ 1500.
- [ ] Test `betweenSkipsSubjectsInLine`: A and B on the east-west line through the sunset azimuth band → empty list.
- [ ] Test `togetherKeepsBothInTheFrame`: a subject, sun on the horizon, lens 14–200, a year: non-empty; for each, |diff(otherAz, bodyAz)| ≤ 0.8·fovH(focal) and otherAlt > 0.5; the moon lit ≥ 0.02.
- [ ] Run, watch fail; implement; run, pass (`FlowTest`-style plain JUnit run if Robolectric is blocked: these are plain Java).
- [ ] Commit.

### Task 2: OneShot Claude's half

**Files:** Modify `OneShot.java`; Test `OneShotTest.java`

**Interfaces:** `static String prompt(String words, double lat, double lon, String near, double[] lens, boolean drone, long today, TimeZone tz, List<String[]> answers)`; `static JsonOutputFormat.Schema schema()`; `static Answer parse(String json, double[] lens, long today, TimeZone tz)` with `Answer { Want want; String question; List<String> options; }`; `static Answer ask(String key, String prompt, ...)`; `static Fake fake`.

- [ ] Test `parseReadsBetween` (mode between, two subjects, sits horizon, lens clamped to the camera range), `parseQuestion` (question and options, no want), `parseDefaultsTheYear` (empty from → today, days 365).
- [ ] Implement; schema required keys: question, options, mode, said, body, sits, side, light, height_low, height_high, lens_low_mm, lens_high_mm, from, days, drone, subjects[name, lat, lon, kind, height_m, wiki].
- [ ] Commit.

### Task 3: The Describe it steps

**Files:** Modify `Flow.java` (tool `AI=9`; steps `DESCRIBE=11`, `FOUND=12`; STEPS `{DESCRIBE, FOUND, SHOT}`; names, titles, decode), `FlowTest.java`, `MainActivity.java` (renderAsk's first row; `renderDescribe`, `renderFound`, worker; subject mode → `findFrom(Want)` then `branchTo`-like into FIND at SPOTS; between/together picked run → you, subject, cursorMs, shotPan, focal → SHOT; `aiExtras`, `aiBoth` into `showFrame`; map dots for extras; save as BUILD with `extra`, `both`), `Trip.java` (`extra` JSON, `both`), `FrameScreen.java` / `FrameView.java` (`Line.extras`, `hideSubject`; `setExtras`).

- [ ] FlowTest `describeItIsTwoStepsThenYourShot`: start ONE, branch AI at DESCRIBE, next → FOUND, next → SHOT, back ×3 → ASK; encode/decode keeps AI.
- [ ] ToolsTest `describeItFindsTheGap` with `OneShot.fake` answering a between: Describe it → type → Find it → Found lists days → tap the first → Your shot; the viewfinder opens; Back walks back.
- [ ] Compile; run FlowTest with plain JUnit.
- [ ] Commit.

### Task 4: Docs and release
- [ ] CLAUDE.md: decisions 6.3.0, step table rows (Describe it, Found), Back rows, Words.
- [ ] Bump 175 / 6.3.0, commit, push the branch and main, watch the Release workflow.
