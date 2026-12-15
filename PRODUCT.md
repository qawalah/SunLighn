# Product

<!-- impeccable:product-schema 1 -->

Written 2026-11-16 from `CLAUDE.md` (the product's own record) and the owner's answers that day; brought up to date
on 2026-12-15 (version 6.23, server 0.8) with the owner's answers that day. Facts not confirmed by the owner are
marked "inferred". `CLAUDE.md` stays the detailed record; this file holds what product decisions rest on.

## Platform

android

The Android app is the product. The web is a companion (owner, 2026-12-15): the web map at `/map` and the guide pages
served by the SunWhere server.

## Users
Photographers in general (owner, 2026-12-15), the owner among them: people who want the sun or the moon in an exact
place in a photo: sitting on a building's top, at the end of a street, on the horizon behind a subject, beside the
sun or between two towers. They plan at home or before a trip, then use the app on location, often at golden hour or
at night, holding the phone in one hand. Others follow and publish guides in People; people without the app open a
shared shot or guide, or plan one, in the web map.

## Product Purpose
SunWhere gives the answer, not a sun path to read: say the shot, and it says where to stand and when the sun or moon
sits exactly there, and shows the shot as the camera will see it. Success is a photographer standing on the right
spot at the right minute without having interpreted a chart.

## Positioning
PhotoPills and similar tools draw sun paths for the user to read. SunWhere works backwards from the picture, through
two ways in of equal weight (owner, 2026-12-15):
- **Trip planner**: a city and days; Claude names the subjects and how to shoot them, and the app works out every time
  and spot (`Spots.find`), never Claude.
- **Shot planner**: one shot, from words (Describe it), a subject, a street, or a spot you already know (Where I'll
  stand); compose it yourself is a branch.
Now, the one sun path to read, is its own tab.

## Operating Context
- Home (the Plan tab) offers the two planners; tabs Saved, Now, Plan, People, Settings.
- A plan is a few steps on a map with a sheet that rises from the bottom, ending on Your shot (the moment, the
  viewfinder, Save, Remind me, Directions, Share).
- The viewfinder is full screen, with an AR mode over the camera.
- Saved holds shots and named trips (a trip opens as a book). People holds accounts, friends, follows and guides.
- Phone upright or on its side, tablets and split screen (5.1).
- Released through DevStore to the owner's phone; the server runs on Fly.io.

## Capabilities and Constraints
- Custom Android Views in Java (no Compose, no Material components); MapLibre for the 3D map, osmdroid for the flat
  one; keyless map tiles except the owner's MapTiler key for Satellite.
- Server: Javalin and SQLite in one Docker image; the web map is plain HTML, CSS and JS with Leaflet, served by it.
  The web map works on level ground only.
- Claude (Anthropic) is asked through the server with the owner's key, or with a user's own key; it never gives times
  or spots.
- Light and dark themes, both kept; light by default since 6.17.
- The flow, Back behaviour, the three questions every step answers, and the vocabulary in `CLAUDE.md` (Words) stay
  as recorded there.
- The accent follows the body: amber for the sun, violet for the moon (owner, 2026-11-16).
- Font: IBM Plex Sans Arabic, bundled, so Arabic and right-to-left stay possible (owner, 2026-11-16). English only
  for now.
- No pills; one shape per meaning (the Controls table in `CLAUDE.md`).
- Never change the `applicationId` (`dev.qawalah.sunlighn`), the package or the repository's name.

## Brand Commitments
- Name: **SunWhere** on the phone since 3.9.0 (owner, 2026-11-16); SunLighn stays only in the repository, the package
  and the `applicationId`.
- Store icon: a map pin split day and night, its head half a sun and half a moon (6.0.1); the "pin is a window"
  alternative is kept in `docs/design/icon/window/`.
- Look inspired by Braun (owner's reference images, 2026-11-16: folded city maps, map booklets, handheld
  navigators); the owner does not want a copy of their mock. Three designs to choose from in Settings: Pocket map
  (the default), Readout and Almanac.
- A shared picture says "SunWhere" once; screens inside the app do not repeat the name (owner, 4.12, 4.18).

## Evidence on Hand
- Screen-test pictures in `app/build/screens/` (made by the tests, not committed); web map screenshots in
  `docs/web-map/`.
- First-use and phone reviews in `docs/` and the `AUDIT-*.md` files.
- No real phone screenshots for the store (`store/screenshots/` is empty). Times and places in mock-ups and test
  data are illustrative. No testimonials, user counts or press exist: never invent them.

## Product Principles
1. The answer first: the time and where to stand are never pushed below chrome.
2. Every step answers: what can I do next, what can I change, will I see the change.
3. One shape, one meaning; one word per idea.
4. Colour carries meaning (the body, you, the line, can't), never decoration.
5. Claude suggests, the app computes: every time and spot shown comes from the app's own sums.

## Accessibility & Inclusion
Used outdoors in low sun and at night: contrast and large targets (48 dp for small keys, 5.1.6) matter (inferred).
