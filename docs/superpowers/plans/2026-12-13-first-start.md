# First start Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A fresh install opens on an animated Welcome (account or skip), then Your gear, then Home with the overview once.

**Architecture:** One new full-page view, `Welcome.java`, added by `MainActivity` over everything (as Settings is); the
account form calls `Social`; the gear page reuses `CameraDialog`. Cameras merge on the first sync after signing in.

**Tech Stack:** Java Android Views, Robolectric screen tests.

**Spec:** `docs/superpowers/specs/2026-12-13-first-start-design.md`

## Global Constraints
- `applicationId` unchanged; versionCode 183, versionName "6.9.0".
- Words: "Make an account", "I have an account", "Skip for now", "Your gear", "Done" (CLAUDE.md's words table).
- No pills (`Ui.chip` stays out); animations still when the phone's animations are off.

## Review Focus
- A phone upgraded from 6.7 (tutorial seen, shots saved) never sees Welcome: `ScreensTest` setups keep `tutorial_done`.
- Back on Welcome while a form is open goes to the three keys, not out of the app.
- Sign-up with no network keeps the form and says why (the Social error in the form's red line).
- Skip, add a camera, sign up later: the camera is in the account (merge, `CamerasMergeTest`).
- A screen restart mid-setup resumes the same step (`welcome_step`).

---

### Task 1: Cameras merge on sign-in
**Files:** Modify `Cameras.java` (`static List<Camera> merge(List<Camera> phone, List<Camera> account)`: phone's first, then
the account's whose `describe()` is on none of the phone's), `Social.java` (`syncCameras`: when `cameras_pulled` is false,
GET `/api/me/cameras`, merge, save locally and mark dirty if it differs from the account's, set `cameras_pulled`; `signOut`
removes `cameras_pulled`). Test: `CamerasMergeTest` (phone [A], account [A', B] where A' describes as A → [A, B]; empty phone →
account's; empty account → phone's).

### Task 2: Welcome page
**Files:** Create `Welcome.java` (`Welcome(Context, Ui.Palette, Host)`, `Host { void welcomeDone(); void say(String); }`,
`int step()`, `boolean back()` true when it handled Back, `setInsets(int top, int bottom)`; inner `Scene` view drawing the
animation). Modify `MainActivity` (show when fresh, hide tabs, Back, `onSaveInstanceState` via prefs `welcome_step`, on done:
`welcome_done` true, Home, then the overview). Test: `ScreensTest.firstStartWelcomesThenGearThenGuide` (fresh prefs →
"Skip for now" shown; tap; "Your gear" shown; Back → "Skip for now"; Skip, Done → Home and "Sun or moon" guide; a camera
saved) and `...welcomeBackFromForm` (Make an account → form; Back → the three keys). Pictures `60-welcome-*`.

### Task 3: Docs and release
CLAUDE.md (6.9.0 decisions, the Step table rows, Back rows, the file list), ROADMAP if it lists onboarding, versions, build,
commit, push to main.
