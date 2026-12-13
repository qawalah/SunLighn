# First start: welcome, account, gear (6.9.0) — design

Owner, 2026-12-13: "Make a proper fresh install startup process, asking user to sign up, setting up his gear, skip signup
option, setting his gear then sign up while still keeping his changes and shots, playing tutorial of course once at home,
make an animated startup screen at the sign up option." Approved as proposed ("Proceed").

## Intent
A new install is set up once: offered an account (never forced), asked for its gear before the first plan, then lands on
Home where the How it works overview plays once. Someone who skips signs up later from Settings and loses nothing.

## What the person meets
1. **Welcome** (`Welcome.java`, a full page over everything, tabs hidden). Pocket-map paper. An animated picture across the
   top half: a drawn skyline on a ruled line, the sun rising behind it on an arc, a pin dropping onto the line, then dusk and
   the moon taking the sun's place, looping slowly (still with animations off). Under it "SunWhere", one line ("Know where to
   stand, and when the sun or moon will be there."), then **Make an account** (filled), **I have an account**, **Skip for now**.
   - Make an account / I have an account open a form on the same page (the picture shrinks to a band and keeps moving): name,
     password, (sign-up) email optional; the main key, a line for errors, Forgot password (sign-in). The same rules and server
     calls as Settings' dialog (`Social.signUp`, `recover`, `validName`, 8+ characters, the no-email warning).
   - The recovery code, when the server gives one, is shown as Settings shows it.
2. **Your gear** (step 2 of 2): "What do you shoot with?" The cameras as rows to tick (as the Trip planner's), with none
   saved "My phone · 0.5x 1x 3x" ticked; Edit and Add a camera open the camera form (`CameraDialog`). **Done** saves the list
   (the guess becomes a real camera) and goes Home. A note says the gear is kept in the account when signed in, or "kept on
   this phone; it joins your account when you make one" when not.
3. **Home**, then How it works (the overview) once, as before.

## Rules
- Shown only on a fresh start: the overview never finished (`tutorial_done` false), `welcome_done` false, no account, no
  saved shot and no camera on the phone. Phones that had the app never see it (they set `welcome_done` the first time).
- Steps kept in `welcome_step` (0 welcome, 1 form, 2 gear): a restart of the screen resumes there.
- Back: the form → Welcome; gear → Welcome; Welcome → leaves the app (the system default). A dialog over it closes first.
- **Keeping changes on a later sign-up**: shots and trips already merge both ways (`SavedSync`). Cameras: the first pass after
  signing in (or up) merges the phone's list with the account's (the phone's first, then the account's not already on it,
  the same camera once by what it is: `Cameras.merge`), saves it on both. This replaces "the phone's list overwrites the
  account's" when you sign in after setting gear offline. `cameras_pulled` resets on sign-out.

## Approaches
- **A page of its own over Home (chosen)**: like Settings and the AI planner; no Flow step, so tools, Continue and the guides
  are untouched.
- A Flow tool with steps on the map: the map is not needed and the step bar would look like a mode.
- Guides-style cards (`Tutorial`): a form does not fit a swipeable card and Skip already means something there.

## Left to the builder
The picture's timings; the exact words; landscape (the picture beside the keys when sideways).
