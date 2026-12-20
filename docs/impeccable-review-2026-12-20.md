# SunWhere 6.30: review, fixes and the social overhaul (2026-12-20)

⚠️ DEGRADED: single-context (the critique was one design review of the screen tests' pictures, made by a helper agent, plus
this session's own look; the impeccable detector reads web markup only, so it does not apply to this Java app).

Asked by the owner with five phone screenshots: "some of the buttons don't look great; when in map editing mode, make it a
full screen mode; enhance animations for each transition going back and forth; trip shots collapsed by default; a thorough
review; the social aspect requires a lot of work, to feel more like a social media app."

The full critique is in `docs/design-critique-2026-12-20.md` (P0 to P3 and the social items S-1 to S-16).

## Done in 6.30

- **Edit buildings is a full screen mode** (owner): the step bar, the sheet, the tabs, the map's other keys and a tour step
  aside; a paper head ("Edit buildings", one line, ✕) and a foot (Done, Draw a building; while drawing, Undo corner,
  Finish) frame the map, which fills the rest. Leaving puts everything back.
- **Transitions both ways** (owner): pages come in and go out (tabs fade and rise 12 dp, the planner pushes from the side,
  search and the viewfinder rise), the old page leaving on the overlay so the new one is live at once; a step's sheet
  slides by the direction walked (forward from the right, back from the left). Exponential ease out in, ease in out.
  Nothing moves with animations off.
- **Saved: a trip's shots are folded under its row** (owner), a chevron key opens them, kept per trip.
- **Buttons** (critique P1-1): one secondary look, a 1.5 dp ink outline on paper at the key's radius (the grey fill read
  as disabled; the pills broke "no pills"); the main key filled.
- **Now** (owner): the day is one stepper (‹ day ›, one line, never wrapped) and **Now** a key of the same shape; Now has
  no Back arrow (it is a tab).
- **The masthead never cuts the step's name** (owner): "3 of 4" on its own small line over the name, which shrinks to fit;
  the Sun / Moon key is its icon alone there.
- **The viewfinder's row** (owner): what is lined up on its own line, then "‹ Last lined up" and "Next lined up ›" as two
  equal keys; Now a key at the end of the day row.
- **Pages never scroll under the status bar** (owner's screenshot): Saved, People, Settings and the planner paint the bar's
  inset in the paper.
- **The bar that says what happened** is ink on paper (critique P1-3: navy was off the palette) and rises in.
- **A full sheet meets the masthead** instead of running under it; a map too short for its credit or a label leaves them
  out.
- **Saved's empty page** has a picture, "No shots yet", a line and **Plan a shot**; "Open a file" a file icon.
- **The social overhaul** (owner; critique P0-1, P0-3, S-2, S-3, S-5, S-6, S-9, S-10, S-11), with the server 0.8:
  - People without an account says why to make one, with **Make an account** and **I have an account** (Settings' form),
    and shows **Explore** under them (it was a sentence and nothing else).
  - Feed has **Following | Explore** (everyone's newest public guides); a quiet feed points to Explore.
  - A post is the author ("@omar · Al Khobar · 2 h"), the drawn cover edge to edge (no card in a card), then the actions:
    the heart (flips at the tap, a small pop, back only if the server says no), comments with their count, Share, and ⋯
    (Copy the link, Report this guide, Block). A double tap on the cover likes it, a heart bursting under the finger.
  - **Comments** on an open guide: the writer's disc, name, how long ago, the words; a press and hold takes yours down
    (the owner of the guide: any); the box and the send key under them.
  - **Activity** behind a bell in People's title: who liked, commented, followed, asked or accepted, newest first; a dot on
    the bell and on the People tab while something is new; opening it marks all seen.
  - Search **as you type** (a third of a second after the last key), by name or handle; the page under it hides meanwhile.
  - Friends' rows show the relation as the key (Friends, Asked, Following); its menu holds Unfriend / Cancel / Unfollow and
    Block. Follow and the rest no longer say "Following @x." in the bar: the key says it.
  - A shared guide's shot never says "177° off the line".

## Not done in 6.30, done in 6.31.0 (owner: "Do the not done, show photos first when a guide has them, and do the alternative for point 1")

- S-7: People's pages in a title row at the top (your picture opens You, Friends a row on it), the default; Settings, Sharing
  online, People's pages: At the foot brings the bar back to compare.
- S-1: a guide with its own photos opens on them (swiped, dots); the drawn cover stays for one with none.
- S-4 Save the guide as a trip; S-8 Guides · Photos · Map on a profile; S-12 a handle at sign-up, checked as typed;
  S-14 Light this week; S-15 grey posts while the feed comes and pull to refresh; the feed in pages of 20 (server 0.9).
- P0-2 a sheet's half stop is at most 62% of the screen; P1-5 When's side switch above its two tabs; P1-6 the viewfinder's
  band in two lines in its own ink, the lens a pill over the picture, the top bar's keys in five equal slots: the picture is
  about half the screen upright.

## Done in 6.32.0

- Changing a handle from the profile page (checked as typed; shut, with the day it may change again, within 30 days).
- The Camera layout: its status on a line of its own.
- With the owner's phone screenshots: the bar never over a key, walking to a metre from the subject, a round You on the walk
  map, the lens as its own row, each shot opening on its own body, no snapping on the time scale (a buzz instead), modes that
  move as they are chosen and left, Home's Sun / Moon without the flick, Choose your subject on Your subject.

## Not done (for later, or the owner's call)

- Nothing left from this review.
