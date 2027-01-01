# DevStore app repo rules (Android)

This app is released through DevStore. Pushing to `main` builds it, and a new
`versionCode` publishes a GitHub Release that installs itself on the user's
phone through Obtainium.

- **Never change `applicationId`.** The phone would treat it as a different app.
- **Bump `versionCode` (+1) and `versionName`** in `app/build.gradle(.kts)` for
  every change the user should receive. No bump means no release (the build
  still runs as a check).
- **Don't add a release `signingConfig`** and don't commit keystores. CI signs
  every release with the DevStore key, or with the app's own key if its repo
  has `DEVSTORE_KEY_ALIAS` set.
- Keep `gradlew`, `gradlew.bat` and `gradle/wrapper/*` committed.
- When a change is done: commit and push to `main`. That push *is* the
  release. If the environment allows it, run `./gradlew assembleRelease` first.
- If the Release workflow fails, read its log in the Actions tab and fix it.
- `HANDOVER.md` (if present) holds history from the original Claude chat.
  Read it before making larger changes.
- `ROADMAP.md` holds what is planned or proposed (and waiting for the owner). Read it before larger changes; move
  an item out of it into the decisions below when it is done.

## Lessons learned
- **Before changing screens, flow or links between devices**, read the shared lessons:
  `https://raw.githubusercontent.com/qawalah/devstore/main/docs/lessons/LESSONS.md`
  (or `docs/lessons/LESSONS.md` in a DevStore checkout). Follow them unless this file says otherwise.
- **Capture.** When a bug, an audit or the owner's feedback shows something a rule would have prevented, add it to
  this repo's `LESSONS.md` in the same change: the rule, then what went wrong, with the date.
- **Feed back.** Mark a lesson that would help other apps with `→ DevStore`. If this session can reach
  `qawalah/devstore` (`add_repo` with push access), add it to DevStore's `docs/lessons/LESSONS.md` under the right
  heading with this app's name and date, push, and change the mark to `→ DevStore (sent <date>)`. If it cannot,
  leave the mark; a DevStore session collects it later.

## SunWhere (was SunLighn): what it is
The app is called **SunWhere** on the phone since 3.9.0 (owner, 2026-11-16). The repository, the package and the
`applicationId` keep the old name (`dev.qawalah.sunlighn`): never change them.

Photography helper. Pick your subject (search for it or tap it); the app says where to stand and when the sun and
the moon will sit exactly on that line, and shows the shot as the camera will see it. It gives the answer, not a
sun path to read, which is the point: PhotoPills does the latter. Rebuilt as 2.0.0 after the audit in
`AUDIT-2026-11-14.md`, and as 3.0.0 around Home and three tools (`docs/superpowers/specs/2026-11-15-three-tools-design.md`;
read it before changing screens); two tools since 3.6.0 (Where to stand folded into Build the shot); three tools and
Now since 3.24.0 (owner, 2026-11-22: each tool starts from something else); **one path since 6.0.0** (owner, 2026-12-12:
"four modes and search are confusing, make it a linear process"): Home offers the **Trip planner** (was AI planner) and the **Shot planner** (was Plan one shot, 6.4) (since 6.3 its first answer is **Describe it**: the shot in words, `OneShot.java`, `OneShotClaude.java`)
(Find the spot's steps); Line up a street and Build the shot are branches taken on that path
(`docs/superpowers/specs/2026-12-12-one-path-design.md`).

**The route (3.0; three tools and Now since 3.24).** The app opens on **Home** (`HomeScreen.java`, the **Plan** tab since 4.1;
the tabs Saved, Now, **Plan** (the middle one, the main one, since 4.8), People, Settings at the foot, `TabBar`): Sun / Moon (each with its
icon), the **AI planner** first (4.8), then three tools under **Manual planner** (two sections of the same weight since 5.28, the tools standing in under their heading, How it works and Which mode? at their foot; Now a tab since 4.1), simplest first, each a row card with its name and one line of words on the left and its icon on the
right (Now a mode card like the rest since 3.24.2, owner), then a Continue card for the tool left unfinished, then How it
works and **Which mode?**, all on one screen (3.3, owner's sketch; was
icon in the middle, 3.1). Each tool is a few steps (`Flow.java`: tool, body, step; Back walks back). Every tool ends on
**Your shot**: the moment, Open the viewfinder, Save, Remind me, Directions, and another tool (with the same subject).
Each tool starts from something else (3.24): a line, a subject and a height, a picture.
1. **Line up a street** (a line, not a subject, 3.24): The far end (of the street; no "What is it?") → Where you stand
   → When (that body's times; **Sun height**, a range slider from the horizon, Any height by default, judged against
   the land, the buildings and the ground at the far end; **along the street**: where the body clears the buildings at
   the far end, as distances from it, or, when every time is hidden from You, the nearest point along the street that
   sees one, with **Move along the street**; All times / Day chart) → Your shot. `Street.java` (tested).
2. **Find the spot** (3.24, `Flow.FIND`; 3.24.1 steps Your subject → **How you want it** (`Flow.SUN`) → **Where to stand**
   (`Flow.SPOTS`) → Your shot; the step bar says "The sun" / "The moon" for step 2 since 3.24.3). How you want it: every
   choice open on one page, none folded (owner, 3.24.1), the picture they make on top and Next in the head: Behind subject /
   Behind you, **Where it sits on the subject** (Horizon / Middle / On top), **Sun height** (a range, 0° to 40°, 3.24.3),
   **Lens** (a range of stops, in mm and as a phone's zoom: 1x about 24 mm, 3x 72, 5x 120, `Spots.phoneZoom`),
   **Distance from the subject** (**Auto**: the lens range's distances, where it makes the subject about a third of the
   picture, `Spots.distanceForLens`; **Fixed**: a range of your own; either way the app says which distances work with
   the heights: for Middle and On top each height is its own distance, `Spots.distanceFor`, the higher the closer),
   Light (Any / Sunset / Sunrise), How full (moon), On foot / Drone. Where to stand: every day of the coming year, the
   body at each height in the range and the spot each asks for, kept when its distance is in the range; the day's
   answer is its middle height (`Spots.find` with an `Ask`, tested). The map shows the **pie**: everywhere you could
   stand, each day's stretch from its nearest to its farthest spot, filled (owner, 3.24.3: "like a pie, not only an
   arc"; on step 2 the ring of distances until the days are worked out), the days' spots as dots on it (days in a
   row with nearly the same spot are one run, never across a month); the head: the picked run's next day, where to
   stand, Stand here (Fly here) and Build the shot; under it the picture from the spot (a tap: Stand here and the
   viewfinder at once), a row naming the choice with **Change** (the step before), then the runs under Sunset and
   Sunrise, by month. A tap on a dot or a row picks its run. On foot, a spot on water or in a building is said and Stand
   here refuses. Worked out on level ground (said in a note); Your shot and the viewfinder count the ground.
3. **Build the shot**: Your subject → the compose view (drag the body from its ring; drag anywhere else to frame
   the picture, swing and tilt, with Centre to reset; pinch the subject; **Where the sun sits**: Horizon / Middle /
   On top, keys that snap the body there and keep it there as the subject, lens or distance change, none lit once
   it is dragged; heights it can never reach in the days chosen, or with every spot on water or in a building, are
   shaded red (the reason on the shading); folded Settings: Light, Look in, How full for the moon, Distance from the
   subject, On foot / Drone, which open in the answer's place with Done (3.22); When, the days found, beside Stand here) → Your shot. The framing travels to Your shot, the viewfinder and the
   saved shot (3.3). (Where to stand, the 3.0 tool between these two, was folded in here in 3.6.0; a saved route
   in it continues here, `Flow.decode`.)

**Now** (3.24, `Flow.NOW`, one step `Flow.HERE`; since 4.10 its step bar offers **Sun / Moon / Both**, Both the default: both
paths on the map, both curves on the day chart, a readout line for each, the camera's view with both; since 5.26 the half
height holds the whole day, the notes behind the day row's ?, and Now sits in that row): the fourth mode card on Home (3.24.2; it was a key under the tools). Where you are (your location, or a tap or a drag of
its pin on the map; `here`, kept apart from every tool's You and subject, never "continued"), the body's day path round
it and the body at the time on the **day chart** (drag the chart or the body on the map), Now (back to the time now),
the shadows of the buildings on the 3D map at that time, and **Look through the camera**: the viewfinder with no subject
(`FrameScreen.Line.free`, `FrameView.setFree`: no line, nothing lined up, no Remind me, Share, Save, Height or Move),
Compass and AR as usual.

**AI planner** (4.2, `Flow.PLAN`, no steps: a screen of its own, `PlannerScreen.java`, like Saved; the tabs step aside over it): the first card on Home (4.8; under it, Manual planner and the three tools).
A short form (where, the first day and how many days, **Your cameras** (4.8: rows to tick, several at once; the plan uses
what they reach together and each shot says which camera and its own setting, "38 mm on GH4"), Sun / Moon / Both, On foot / Drone, a line of your own
words, **Already planned?** (4.5: your plans; a planned place that can be photographed joins on its day, a planned time
gets no shot)), **Make the plan**; a **microphone** beside each text field (4.5: the phone's own voice typing) and a
**speaker** key in the head (**Read aloud**: the steps, the question and the plan spoken; speaking turns it on); while it
works, a scene (`PlannerAnim`, 5.7: the city sliding past right to left, each stage's drawn icon sliding in on a paper disc, a roamer per stage: a hovering magnifier, pins dropping, the body on its arc, numbered pins) over the **steps** (done ones ticked,
the one under way with what it is doing and its seconds); Claude asks one question back only when it must (a dropdown of its answers, or your words, Go on).
The plan: the shots **in time order** under a heading per day (4.11, owner; Sun shots and Moon shots were two groups until
then), each a card with **the landmark's photo** across its top (4.11, `Landmarks.java`: free photos from Wikipedia and
Commons, cut to 16:9 and graded alike, the credit on it) and (when, the subject, the side and height, Distance, the lens in mm and
x, why), with **Sunset / Sunrise** (4.4: the other side of the day; "Going down / Going up" above 6°), **Another day** (every
day it works, then **Any date…**, 4.4), the **height** and where it came from (4.7: the map, published, Claude's
estimate in red, or yours) with a **Height** key (the shot is worked out again) and Remove (a move into another shot's hour says so); **Left out** (with why); **Change it by asking**; **Save the
trip** puts the shots in Saved under the city (Find the spot's shots: they reopen there), sets the trip's days and opens
Saved's Trip. Claude (`Planner.ask`, the owner's key, as City covers) only names the subjects and how to shoot each; every
time and spot comes from `Spots.find` (`Planner.assemble`, tested), no two shots within 90 minutes.
The step bar on top of the map says `3 of 4 · When` (Now: just `Now`), has Back, the house (Home) and, only where the body is a choice (6.43: How you want it, Compose it yourself, Now), a Sun / Moon dropdown. Sun and moon
are never in one list. Saved and Settings are on Home.

- `Astro.java` sun and moon positions plus the search. Plain Java, tested in `app/src/test` against PyEphem values.
- `GeoMap.java` the main map behind one face (3.15): `LibreMap` (MapLibre Native 13.7.1, BSD, no key: tilts with two
  fingers or the **3D key**, turns, and stands OpenFreeMap's buildings up while tilted, at the heights the sums use;
  the same raster looks, graded with the same colour matrices through the TextureView's layer paint) and `OsmMap`
  (osmdroid: the screen tests, Settings' **3D map: Off**, phones without OpenGL ES 3 or an Arm chip). Zoom is
  osmdroid's everywhere (MapLibre's is one less). The app's line and pins are a `GeoMap.Layer` drawn on top from the
  map's projection; a finger landing on a pin is the layer's. A start that dies is caught at the next launch: the flat
  map comes back and the bar says so (`map3d_starting`). Only Arm phones get MapLibre's engine (`abiFilters`), stored
  compressed: the APK is about 12 MB. The viewfinder's small maps (Move, Calibrate) are still osmdroid.
- `MainActivity.java` the map (`GeoMap`, OpenStreetMap tiles, no key), the step bar and search, the map keys, the line,
  each step's sheet (one section per tool), Your shot, and saving as you go. A subject on higher ground hides the
  body below its ground: Line up a street leaves those lined-up times out and says so (`Astro.search` with
  `hiddenBelow`, 3.6).
- `Sheet.java` the sheet that rises from the bottom: a grab bar, a head that always shows (the answer in one line
  and the main key) and a body that scrolls. Three heights (peek, half, full); drag the head, fling, or tap the bar.
  With nothing to pull (the first steps) it is as tall as its words.
- `Turns.java` (6.53) the sides of the subject the days chosen can give, one day a side: what Compose it yourself's Rotate slider runs over (tested).
- `PhotoShot.java` + `PhotoPage.java` (6.53) **From a photo**: a photo's place, time, lens and direction read from the file, the sun (or moon) and the
  subject's top marked in it, the building found that way; made into a shot framed as the photo is. The sums are plain Java (`PhotoShotTest`).
- `ComposeScreen.java` Build the shot's compose view. `Sky.java` where the sun or moon can and cannot be for it
  (tested). `PickSheet.java` the list a dropdown opens; `Ui.oneLine` keeps a dropdown's value on one line (When).
- `FrameScreen.java` + `FrameView.java` + `TimeRuler.java` the **viewfinder**: full screen and always dark, in one of
  two layouts chosen in Settings (3.16, `Ui.viewfinder`): **Answer band** (the default: the time on screen in a one-row band
  of the body's colour (3.22; the lined-up moment until 6.6), a tap on it goes to the lined-up moment; the picture; the time on screen with Now; a radio-style **tuning scale**
  for time, `TimeRuler.TUNING`; the keys) or **Camera** (the picture on the whole screen, the time over the
  sky (the time on screen; how far from lined up under it, 6.6.1), a lens scale of focal lengths, a slider for time, `TimeRuler.SLIM`, and one orange **Lined up** key between
  the keys, filled at the moment, a ring elsewhere). The subjects are pictograms (3.16).
  The scene (sky colour and glow from the sun's height, a deep blue night that is never black, stars, the sun and moon at real size on their paths with
  the hours marked, the land, the subject to scale when its height is set, a compass along the top, heights down
  the side, bright corners for what the lens takes in). Pinch or the − + keys change the lens (snaps to 14 to
  400 mm), drag the ruler for time (it settles on "on the line", sunrise, sunset), sideways on the sky turns the camera (6.5), up/down tilts,
  double tap aims again. **Since 6.44 three layers** (owner: "simplify the viewfinder"): always there, Back, the subject's name, the
  time's band, the picture, the day over its scale with ▶ before it and one key after it (**Next time ›** at the moment, **Lined up** elsewhere; **Now** with no subject), and **AR**
  (follows the phone, the camera behind), **Sun**, **Save**, **Moon** (6.45: each turns the picture to it), **Move**; under **More choices** (kept open or folded, `vf_more`) the lens, the sun
  and the moon together, **‹ Last time**, fast forward, Now and the degrees down the side; under **⋯** Remind me, Share, Subject's height, Turn the camera,
  Help. Move (a joystick to walk where you stand: up towards the subject, sideways
  sideways; the scene follows live, the answers are worked out again on letting go and the time stays, 5.23; 3.4; beside it a small map
  following you, with the subject and the line, zoomed with two fingers (5.23); since 6.19 it turns with the way you look and shows the lens's field of view as a wedge, and the stick's up walks that way; while walking the map and the stick take the lower part of the
  screen, in the sheet's place, and the picture sits above, 3.4.3). It shows only the shot's body: nothing about the other
  (3.4). Maths in `FrameMath.java`, tested.
- `CameraFeed.java` (3.5) the back camera's live picture (Camera2, no library) behind the viewfinder in AR: it
  fills the screen (centre-crop) and gives the lens of what the screen shows, so the drawn path lies on the real sky.
  AR is the AR key (named Compass until 3.26) with the camera allowed: no drawn sky, land or dimmed edges; the subject a ring; the lens
  bar hidden (the camera's lens is the lens). **Calibrate the compass** (under the scene while AR is on): **Sun / Moon / Landmark** (3.26; the sun first when
  it is up, else the moon, else a landmark): point the centre cross at the real sun or moon (its place now is worked
  out), Set; or tap a landmark you can see on a small map (the subject is offered first; any tower, mast or hilltop
  will do), seen from **Where I am** (the phone's location, the default when it may be read) or **The shot's spot**,
  point the centre cross at it, Set; the correction (true bearing less the compass) is kept (`compass_offset`), Reset
  removes it. `FrameMath.headingOffset`, tested.
- `Light.java` the names of the light by the sun's height (Daylight, Golden hour, Blue hour, Twilight, Night) and
  one colour for each, used on the ruler, the answers and the Day read-out.
- `Heights.java` the ground's height above the sea where you and the subject stand (Open-Meteo elevation, free,
  no key, a 90 m terrain model: ground, not buildings; up to 100 points per request; remembered per spot of ~11 m).
  `FrameMath.rise` = the subject's ground less yours less your eye (1.6 m). Used by Build the shot (the distance), Your shot (the words) and the viewfinder (the
  subject's foot and top, a hill under a subject on higher ground). Without a network the ground is level.
- `Buildings.java` (3.14) buildings that hide a low sun or moon: OpenStreetMap's buildings as OpenFreeMap vector tiles
  (zoom 14, free, no key, a CDN; read by hand, no library; since 3.14.1, Overpass refused the phone). The tiles round
  you and along the line; kept: within 300 m of you, a corridor 80 m wide to 1.5 km, tall ones to 5 km. Tiles kept a
  month in the cache folder. The tile's 5 m means "not mapped": 9 m (about three floors) is guessed. They stand on
  your ground. `horizon` (tested): the highest top the line's ray crosses, leaving out the building you stand in and
  the subject's own. Optional: Settings, **Buildings** (Count them / Leave out); When and the viewfinder always say
  what the buildings are doing (getting them, could not be fetched, how many, guessed). `BuildingsLiveTest` fetches
  Al Khobar for real when `BUILDINGS_LIVE` is set.
- `MySpots.java` (6.20) **Your spots**: places saved with a name, kept on the phone, offered first by the search.
- `ShotLink.java` (3.18) a shot as a link and back (tested); `ShotFile.java` + `ShotFileProvider.java` (3.28) shots as a
  `.sunwhere` file (plain text: each shot's name and its `sunwhere://shot?d=` link), sent through the share menu and opened
  from a chat, a file manager or Saved, Open a file (tested); `RangeBar.java` the two-thumb slider; `UserBuildings.java` the
  buildings the owner drew and the mapped ones given a height or hidden (6.23, Edit buildings).
- `Welcome.java` (6.9) the **first start**, once on a fresh install: Welcome (an animated picture: a pin drops, the sun comes
  down a dashed line onto a tower's top, dusk, the moon rises into the same place; Make an account, I have an account, Skip for
  now), the account's form on the same page, **Your gear** (the cameras, as the Trip planner's rows), then Home and How it
  works once. `Welcome.due` (no overview seen, no account, shot or camera; `welcome_done`, `welcome_step`).
  `Cameras.merge`: the gear set before an account joins the account's on the first sync (`CamerasMergeTest`).
- `Tour.java` (6.11) the **first-shot tours** over the real app: a card and a ring on the control to press, moving on as the
  app's state says the step is done (`Tour.Host`); three (A subject, A street, Where I'll stand). `ToolsTest.theTourMakesAFirstShot`.
- `Taste.java` (5.8) the shots planned by hand, said to Claude with every plan so it learns their taste.
- `Planner.java` (4.2) the AI planner: Claude's half (`prompt`, a hand-written `schema`, `parse`, `ask`; `fake` for the
  tests) and the app's half (`assemble`, `pickDay`, `line`), tested in `PlannerTest`; `PlannerScreen.java` its screen;
  `Cameras.java` your cameras (a phone's zooms, or a sensor and lenses, all said in full-frame mm), kept on the phone and in
  the account's profile (`Social.syncCameras`, server `GET/PUT /api/me/cameras`).
- `Landmarks.java` (4.11) a real photo of each planned landmark: its Wikipedia article (Claude names it, `Idea.wiki`), else
  articles placed within 1 km, else a search, else Commons photos within 1 km, else a Commons search; since 4.20 each only when
  it shares a word of the landmark's own name and stands within 3 km, the nearest first; the Wikidata picture when an article's
  lead is not a photo; JPEG photos only; cut to 16:9 a
  little above the middle and given one matte, warm grade so a plan reads as a set; kept in `files/landmarks` with its credit
  (author, licence); a search with nothing is not repeated for a week (`LandmarksTest`).
- `TodayPanel.java` (5.1.3) Home's foot on a tall wide window: one line that answers first ("Sunrise tomorrow at 7:50 AM",
  5.1.5), the day's times, then today's sun and moon across the hours (140 to 260 dp tall); a tap opens Now.
- `Weather.java` (4.22) the forecast at a shot's hour (Open-Meteo, free, no key, 16 days, fetched again every hour, kept per
  ~5 km): a one-line note on the planner's and the trip's shot cards, green when it helps, red when it may spoil it
  (`WeatherTest`); Settings, Weather: Show / Hide.
- `Social.java` (3.36) the phone's side of the server: account, outbox, publish, offline first (`SocialTest`); since 5.18
  the saved shots and trips ride along (`SavedSync.java`). Since 5.17
  Claude is asked through the server too when no key of your own is kept (`Covers.key`, `Covers.client`).
- `PeopleScreen.java` (3.36, a social app since 5.19) **People**: the feed (Following / Explore, pages of 20, Light this week),
  a guide (its photos first, its shots, comments, Save the guide as a trip), a person's page and yours (Guides · Photos · Map),
  Friends, Activity; its own pages in a title row at the top (6.31) or in a bar at the foot (Settings, People's pages).
  `HandleField.java` (6.31) the handle at sign-up, checked as it is typed.
- The social side since 6.40, each with its test in `PeopleStoryTest` (against practice servers of 0.11 and 0.10):
  `OverPage.java` a page laid over whatever shows, and on it `PublishSheet`, `ResultSheet` (I shot this), `AccountSheet` with
  `AccountFields` (the account asked for in place); `Results.java` and `GuideSaves.java` what waits on the phone for a network;
  `NearLight.java` the strip over the feed, worked out on the phone; `Notes.java` the quiet notifications (`AfterShoot`, `LightBack`,
  `PeopleCheck`), never a sound, never more than one shoot or light notice a day. A thing the server does not know (0.10) is not shown.
- `server/` (2026-11-26) the SunWhere server: Javalin + SQLite, one Docker image for Fly.io or any machine; own Gradle build, own
  tests, `server/README.md` has the settings, the deploy steps, the backups and the API. Since 0.11: `Site`, `GuidePage`, `Plan`,
  `Ics` the web pages; `Claude`'s budget; `Passwords`, `Media`, `Reports`, `Backup`; `Shape11` moves an older database over. Its
  `Astro.java` is a copy of the app's: change both. **An app version that asks Claude for another model needs that model in
  `CLAUDE_MODELS` first**, or every plan is refused.
- Sharing since 6.41: `ShareCard.java` draws one poster in three shapes (post 1080 x 1350, story 1080 x 1920, wide 1200 x 675 for guides on the
  web), its art by `Poster.java` (plain Java, tested; **the server has a copy, change both**: the sky at that hour, the subject by its name or
  kind, the sun or the moon where it will stand, the moon as lit as it is), or your photo over the same dark ground; `CardSheet.java`
  shows it before it is sent. `ShotLink.make` asks the server for a **short address** (`/s/k3Xr9TqB`, server 0.12 `Links.java`, `LinkCard.java`
  the chat's preview); with no server the long `/s/?d=CODE`. A test never asks the real server for one.
- `Photos.java` + `ShareCard.java` (3.35) result photos (up to three a shot, cleaned of EXIF, scaled to 1600 px, kept in
  `files/photos`, gone with their shot) and the share card (1200 x 675 or a 1080 x 1920 story, drawn in the Pocket-map
  look; a shot or a trip; sent with the phone's share sheet; tested: `PhotosTest`, `ShareCardTest`).
- `Covers.java` (3.30) **City covers** over Saved's city headings (Settings, City covers: Off / Claude, or Saved's own
  **City covers** key, which asks for the key; the owner's Anthropic API key kept on the phone; Photo and GPT went in
  3.31): Claude designs the skyline as shapes (Anthropic Java SDK, a JSON schema written by hand, `claude-opus-5-5`,
  server-side fallback) and the app draws it as a pocket map's booklet cover (paper, an orange quarter disc, grey
  skyline on a ruled line); made once per city, kept in `files/covers` (tested; `ScreensTest.savedCityCovers`).
- `Terrain.java` (6.56) the hills' shadows over the map and the skyline round a spot, from free height tiles (tested: `TerrainTest`).
- `Shadows.java` (3.17) the ground shadow of a standing thing from the sun's or moon's height and bearing (tested); drawn
  by the viewfinder and by the 3D map's `shadows` layer; Settings, Shadows.
- `Fmt.java` words for times, days, distances. `Zones.java` the place's time zone (Open-Meteo, free, no key,
  remembered per place; the phone's zone until the answer comes or without a network).
- `Places.java` + `SearchScreen.java` search by name (since 5.11 three at once, one request each per press, never while
  typing, a real User-Agent: Wikipedia's articles with a place, OpenStreetMap's Nominatim and Photon by komoot; merged,
  each place once, under "City, Country" headings, the city or country named in the words first, `Places.grouped`,
  tested in `SearchGroupsTest`; the AI planner still asks Nominatim alone) or typed coordinates; the result is the point
  the step asks for. `Places.reverse`
  names a saved shot by its place (one request per save, only with a network).
- `Trip.java` the **Saved** screen, two tabs, both grouped under city headings (3.29, `Trip.byCity`); since 4.12 trips are
  named and several (`TripDef`: a Trip dropdown, the days in one key, Rename, New trip…): **Shots** (saved
  shots: a line, a moment or "any time", a name, the bell, **Another day** (was Reschedule until 6.41; 4.4, `Reschedule.java`, tested: the next 60 days
  that give the same picture, the trip's marked; a street keeps You, Find the spot and Build the shot move You round the
  subject at the same distance and height); press and hold to rename) and **Trip** (by city, then date) (the days away and every moment on the saved shots' lines, each line
  once however many shots are on it, 3.6; under each city's heading its own **map**, `TripMap.java`, 4.3, per city since 4.6: every place you
stand there, numbered from 1 in the list's order, joined by a dashed line, each moment row with its place's number; since
4.6 a shot with a time is its own one moment, and only a line saved with no time lists every time it lines up). A shot opens Your shot at its moment. `Shoots.java` keeps what a reminder needs (lens, place) by its key.
- `Reminders.java` the bell: a notification 30 minutes before a planned shoot; alarms set again after a restart.
- `Tutorial.java` the **guides** (3.21; split in 3.24.2, owner: "break the tutorial into multiple ones and avoid
  repetition; the first a very brief overview, no jargon, short sentences; then a help to choose a mode"). Swipeable
  cards, each an animated picture, a title, one short line and a few points with icons (`Ui.note`). Each thing is
  explained once, where it first matters: **How it works** (`Kind.INTRO`, three cards: Sun or moon, Where and when (6.10), See it
  first; pictures only, never a drawn key (6.10); the first start, then **Which mode?** (`CHOOSE`: each mode, what you give and what you get); **a guide per mode**
  (`LINE`, `FIND`, `BUILD`, `NOW`: only that mode's own steps, the first time it starts; the first mode started also
  carries the **Using the map** card, `MAP`, then never again); **Your shot** (`SHOT`, once, the first time Your shot
  shows without the viewfinder over it); **the viewfinder** (`FRAME`, once, the first time it opens). Replayed from
  Settings, Guides (all twelve, 6.8: also `TRIP`, `ONE`, `DESCRIBE`, `STAND`), Home's How it works and Which mode?, a mode's three dots or Help, the viewfinder's
  Help. Seen once closed (`Tutorial.seenKey`); Skip always there; Back closes; a tap on a picture plays it again. The
  screen tests mark them all seen in their setups (`guide_choose`, `guide_map`, `guide_now`, `guide_shot` too).
- `Reveal.java` the change of colours (Sun / Moon, Theme, Accent): a picture of the old screen lies on top and a
  circle grows from the finger until the new one fills it (560 ms, CrossPaths ease-out). With animations off it is
  immediate. Sun / Moon changes in place (`Palette.setMoon`); Theme and Accent restart the screen and reveal after.
- `SettingsSheet.java` **Settings**, a full page since 4.9 (the Settings tab) of cards: **Look** (Design, Theme, Accent,
  Viewfinder), **Map** (Map look, Map colours, 3D map, Shadows), **Buildings**, **Claude** (the Anthropic key, City covers),
  **Account** (first since 6.40), **People** (its pages, the quiet notifications, the server address), **Guides**; each setting is its control and a **?** that opens what it does in a bubble (`Ui.bubble`);
  (before 4.9: the gear's sheet: Design, Viewfinder, Theme, Accent and Map look as dropdowns, the 3D map,
  Shadows and Buildings, then **Guides** at the foot (3.26, owner: How it works first, then the eight guides). Accent starts on
  **Sun and moon** (amber for the sun, violet for the moon), then the five fixed accents.
  A theme or accent change restarts the screen (`recreate()`); everything is saved as you go and the sheet reopens.
- Icons are the CrossPaths set (`docs/design/reference/mobile/icons.js` in DevStore) as vector drawables
  (`res/drawable/ic_*.xml`, same path data, 1.8 stroke), tinted from code. Add new icons the same way. SunLighn's
  own, drawn in that style (3.1): `ic_sun`, `ic_moon`, `ic_tool_line` (a street running to the sun on the horizon),
  `ic_tool_build` (a viewfinder, the sun just on top of the subject). (`ic_tool_stand` went with Where to stand.) The sun and moon
  pictures (`Ui.GlyphView`) and the pin (`Ui.drawPin`) are drawn in the same style. Font: IBM Plex Sans Arabic,
  bundled in `assets/fonts` (SIL OFL, licence beside it); weight carries the hierarchy, never a second typeface.
- **Design** (3.7, `Ui.design`, Settings, a two-part switch since 4.13, three parts since 4.31): **Pocket map** (the default: a printed city
  map, paper and map greys, the line in the body's colour, Home a booklet cover with the body as a quarter disc, a
  **map key** under the answer: `Ui.mapKey`/`keyRow`) and **Readout** (a handheld navigator: grey case, a graphite
  **readout** with the answer in large figures and three numbers under it, round keys: `Ui.readout`, `cells`,
  `roundKey`, `namedKey`). Mock-ups in `docs/design/redesign-2026-11-16.html`. **Classic** (3.6) and **Appliance** (3.19)
  and their code went in 4.13 (owner); a phone left on either opens in Pocket map. **Almanac** (4.31, stored as 4,
  `Ui.ALMANAC`, `Ui.almanac`): Pocket map's layouts on one graphite ramp; the accent only for the main key, the line and
  the moment (`Palette.mark()`: selections in ink); sizes on 12/14/16/20/28/40 (`Ui.scaled`), weights up to 600, spacing
  on a 4 dp grid (`Ui.dp`), times in IBM Plex Mono (`Ui.figures`), and the **horizon mark** (`Ui.horizonMark`,
  `withMark`): the body at its height over a short horizon, beside a moment (When's soonest, a plan card, a trip's card).
- `Ui.java` colours and shapes from the DevStore design language (`docs/design/DESIGN.md` in DevStore): navy night
  and pale day themes, one accent (rewritten in place when the body changes; never captured), flat bordered surfaces, drawn line icons, route green and blue for the line.
- Map looks: `Map` (OpenStreetMap, tinted navy at night), `Terrain` (OpenTopoMap), `Clear streets` (Humanitarian
  OSM, 3.8) and `Satellite` (MapTiler, 3.27: the owner's free key in `MainActivity.MAPTILER_KEY`, limited in MapTiler's
  dashboard to the User-Agent `SunWhere`, which `Places.USER_AGENT` sends; never inverted, only dimmed at night), and the map's colours (Soft, Natural, Paper, Grey, Dark), chosen in `MapLookSheet` from the layers key (as thumbnails
since 4.11: each look a tile of the map where it is, each colour that tile graded its way)
  or in Settings, and remembered. All but Satellite need no key. The credit text on the map is required by their licences: keep it, update it per style.
- `app/src/test/.../ScreensTest.java` presses through the real screens (Robolectric, at a phone's density) and saves
  pictures in `app/build/screens/`. Extend it when a screen changes, and look at the pictures. `LandscapeTest`, `TabletTest` and
  `WideAuditTest` (6.34: the main path on a phone on its side, an upright tablet, a tablet on its side) do the same for wide windows.
- `app/src/test/.../AliDriver.java` a remote control for a tester agent ("Ali", a Haiku model playing a first-time
  user): runs the real app in Robolectric with the real network (map tiles, search, heights) and answers each
  command (tap, hold, swipe, scroll, pinch, type, back, allow/deny, wait, reopen, dark) with a picture and the list
  of what can be pressed. Skipped unless `ALI_DIR` is set: `ALI_DIR=dir ./gradlew testDebugUnitTest --tests
  '*AliDriver*' --rerun`, then write `dir/cmd.1`, `cmd.2` ... and read `out.N.txt`/`out.N.png` after `done.N`.
  Run it after a larger change: first blind, then told the design; check each finding against the code, since some
  are the driver's (see LESSONS.md). On a real phone over USB: `docs/ali-on-a-phone.md` (5.1.6).
- `store/icon.png` the DevStore icon, the app's own (6.0.1): a map pin split day and night, its head half a sun and half a moon (`docs/design/icon/README.md`; the kept alternative there). Put real phone screenshots in `store/screenshots/` (1.png, 2.png ...).

## Every step answers three questions (owner, 2026-11-15; keep it so)
**What can I do next? What can I change here? Will I see the change?** Check every new or changed step against
this table and add its row. A "words only" in the last column is a gap.

| Step | What next | What I can change | What I see |
|---|---|---|---|
| Welcome (first start, 6.9) | **Start** (6.40; Home), Make an account ("Optional: keeps your shots on every phone."), I have an account | nothing: one tap each | the animated picture; the next step |
| Make an account / I have an account (6.9) | Make it / Sign in (then Your gear), Forgot password, Skip for now | name, password, email (optional) | what went wrong in red under the fields; Your gear once made |
| Your gear (first start, 6.9) | Done (Home, then How it works once) | tick a camera, Edit, Add a camera | the rows ticked; where it is kept (here, or the account too) |
| Home (the Plan tab) | (6.0) the Trip planner or the Shot planner (6.4 names; two cards, each its own section), Continue, How it works, Take the tour (6.13, glowing until first pressed); the tabs at the foot: Saved, Now, Plan, People, Settings (4.1; Plan in the middle since 4.8); on a tablet, Today (its answer in a line, then the day; opens Now, 5.1.3, 5.1.5) | Sun / Moon | the colours change (Reveal) |
| The street (A street, 6.39) | the search, open at once (6.40): a street's name sets both its ends and opens When; **Tap the map instead** (the far end, then Your spot) | search, tap, drag the pin | "Which street?"; the pin "Far end" |
| The Shot planner's question (6.1) | Describe it (a box, 6.39), A subject, A street, Where I'll stand (each opens its path), **From a photo** (6.53); each row's book (its guide, until a shot was saved that way, 6.40); New here? Take the tour | nothing: one tap each | the path's first step; the guide |
| A tour (6.11) | press the ringed control (the app's own); Next on its card where nothing is pressed; ✕ ends it; Done at the end | anything the step offers: the tour follows | the ring moves to the next control and the card says the next step ("3 of 8") |
| Describe it (6.3) | Find it (or Go on, a question's answer) | the words (typed or spoken; ✕ clears them, 6.37), a question's answer | what it is doing, step by step; then the days, or Where to stand for one subject |
| The days (Describe it, 6.3) | a run (Your shot at its first day), Change it by asking | pull the sheet | what was understood; the soonest on the map with both subjects; the runs by month |
| Where I'll stand (6.1) | Next (What to look at, 6.32) | tap, search, drag the pin, my location | the sun's and moon's arcs round the spot on the map (6.2); "Next: what you will look at." |
| What to look at (Where I'll stand's second step, 6.32) | A subject (Tap it on the map / Search for it; then Next opens the viewfinder turned to it), Look freely (the viewfinder with no subject) | a tap or a hold on the map is the subject; ✕ drops it; in the viewfinder: drag to turn, the day row (‹ › and any date; ▶ plays the hours, ▶▶ fast forwards a day a second, 6.4), the time scale, Move, Save (the main key at the foot, 6.2) | the sun's and moon's arcs round the spot on the map (6.2); the view from the spot at that day and time, moving as it plays |
| Your subject (Find the spot, Build the shot) | the search, open at once (6.40): a place whose height is known goes straight to How you want it; else What is it?, then Next; **Tap the map instead** | search (a name, an address, a Google Maps link; Your spots first), tap, drag the pin, What is it?; Save this spot in the ⋯ (6.40) | the pin; What is it?'s chosen line says the height used and where it came from |
| Your spot (was Where you stand, 6.40; a street whose far end was tapped) | Next (dimmed until placed; the tap says why) | my location, tap, drag, search; Save this spot in the ⋯ | the line; in red when you stand on another street than the far end (6.37) |
| When | **Open the viewfinder** (6.41), **Save** beside it (then Done, 6.40), another time (opens the viewfinder); Move along the street when hidden from here | a street by name: **Looking west / Looking east** (6.40); All times / Day chart (opens on the line-up); **More choices** (one row, 6.40: which end, how high, which day); drag a pin, drag the sun on its day path, hold the map to add a building | the answer card and the line redraw; "Before then, a building hides the sun." when the soonest is weeks away |
| How you want it (Find the spot) | **tap the picture you want** (6.40: it goes on to Where to stand); Next only with More choices open; Compose it yourself | Light and Days above the pictures (6.40), the subject's height with Change, the four pictures, More choices (each a card with its icon: which side, where it sits, height, lens, distance, moon and sky, how you get there) | the picture a choice makes; the summary once; the ring on the map at the distance |
| Where to stand (Find the spot; the last step since 6.40) | **Open the viewfinder** (or tap the picture), **Save** (then Done), Remind me, Change; with a building in the way, Ignore this building | pick a run (a row or a dot), or tap anywhere on the map: that spot's own days (4.28) | the dots on the map and the picked one; why the soonest was passed over, on its own row; on water, "Tap the map where you can stand" (6.40) |
| Edit a shot (4.30; Quick changes in the Edit list since 6.47) | Save to the trip (or Done), Ask Claude, More choices; Back is where Edit was tapped: the trip's book, or Shots (6.41) | the four ready-made choices (5.8: Sun on top, Silhouette, Sunset behind, Lit by low sun), Sunset / Sunrise, the Day, Closer / Farther; under More choices the body, side, where it sits, the sliders, the height | the answer under them (time, distance, height, how many days) |
| AI planner | Make the plan; on the plan, Save the trip (Save the changes for a trip, 4.20), Ask Claude (change it by asking), City and days (the form; 6.41), Debug the plan (4.20: the working, Ask Claude, Copy all), a shot's Edit (4.21: its own page, Done or Save to the trip) | city, first day, days, Your camera (Add, Edit, Remove), Sun / Moon / Both, On foot / Drone, your words, Already planned (4.5); speak into any field, Read aloud on / off (4.5); the cameras, sun or moon, on foot and your plans under Camera, light and plans (6.39); on the plan Edit and Remove a shot, Remind me 30 minutes before each shot (6.39); a question's answer | the plan's cards in time order under their days (4.11), each with the landmark's photo, its time, spot and lens, "From your plans"; the times kept clear; what Claude is doing, step by step, as a scene and a list (4.5), and spoken with Read aloud; Left out with why |
| Now | Look through the camera; Now (a key at the day stepper's end, 5.26, 6.30) and its ? (how to use it); no "Pull up" line, the half height holds the whole chart (6.33) | the time (day chart, or drag the body on the map), the day (arrows, date), where you are (tap, drag the pin, my location), Sun / Moon / Both (4.10, Both first) | the body and its path on the map; the read-out; the shadows on the tilted map |
| Build the shot | Stand here (beside When) | drag the body, Where the sun sits (Horizon / Middle / On top), frame (drag the picture), pinch, lens, height, turn, When, Settings (folded: Light incl. golden hour, Look in, How full, Distance, On foot / Drone; open, they replace the answer, Done folds them; the row is More choices since 6.41); Turn and Help behind ⋯ (6.41) | the picture itself; one line of words; the lit key; **Rotate** (6.53): the building turns, with its day and spot |
| From a photo (6.53, a page: `PhotoPage`) | Open the shot (dimmed until the place, the time and the subject are known; what is missing is the line over it) | tap the sun or moon and the subject's top in the photo; your spot and the subject on the map (tap or search); Taken, Lens (Change) | the marks; the map's wedge and lines; "You stood 600 m ESE of …" |
| Your shot | Open the viewfinder (**Another day** once its day is over, 6.53; or tap the picture), **Save**, which becomes **Done** once saved (6.40; no Close); a shot in a trip: Change it by asking; named keys: **Edit** (6.47: every step again, set as this shot is), Remind me, Directions, Share (Send to someone, Share as a picture, Publish online, Send as a file); after its time, **How did it come out?** (6.40: add the photo); Your photos (up to three) | move a point (a new moment, said in the bar); pull the sheet | the still picture of the shot; the map above the sheet; the bar after Save: Undo (Remind me is in the sheet, 6.41) |
| Publish the shot, or the trip (6.40, a page: `PublishSheet`) | Publish; the account made in place when there is none; once up: See it, Share, Publish the changes, Take it down | the photo, your words, who sees it (Everyone, Friends, Only with the link) | the page a guide gets; "Published" with where it is; waiting for a network, said |
| I shot this (6.40, on someone's guide: `ResultSheet`) | Add your photo, Post it | the photo, your words | "Shot by 3 people" on the guide, your photo among them |
| Guides you saved (6.40, a row in Saved) | open a guide, Plan it as a trip | the bookmark drops one | the guides kept, with their next light |
| Edit buildings (6.23; a full screen since 6.30: only the map, a head and a foot) | Draw a building, Done, ✕; Finish once three corners are drawn | a mapped building's height (Set), Hide it, Map's height / Show it; your building's height, Remove; Undo corner | the outline lit while asked; yours amber, changed ones with their height, hidden ones red; the 3D map stands them up |
| Viewfinder | Back; **Year** (6.59: every lined-up moment of the year as dots, a tap goes there; the year's paths faint); Save (the main key, the middle of the foot; Take the shot in the Camera layout); Sun and Moon beside it (6.45: turns the picture to it); AR; Move (the time in one line while walking, 6.45); the key by the day (6.44): **Next time ›** at the moment, **Lined up** back to it from elsewhere; ▶ plays the hours; ⋯: Remind me, Share, Subject's height, Turn the camera, Help | the time (the scale: a tap goes to that time, 6.45; the day), the framing (drag sideways turns, up and down tilts, a pinch zooms); **More choices**: the lens, the sun and the moon together, ‹ Last time (6.22), fast forward, Now; with AR on, Calibrate the compass; the layout in Settings | the scene, live as you walk; the real sky in AR; the band and the time on screen |
| Saved | (5.0: Remove and Delete trip at once, Undo in the bar) a trip's row in Shots (its book, 4.30; its shots listed under it since 6.25; under its city's heading since 6.36, the city's shots of no trip after it under "Not in a trip"), open a shot, the bell, Another day (in a shot's ⋯ since 5.22, was Reschedule: the picture kept, 4.4), Open a file, Send as file (3.28), City covers (3.31: asks for the key); Trip (a picture guide, 4.17): a shot's card (Your shot, 4.17.1), Share (a picture or a file, the trip's own shots), Change the plan (the AI planner on its days), a shot's Edit (4.21: the pencil beside its bell; Save to the trip keeps it in the trip), To plan's Plan it (4.27: Find the spot on a landmark the planner could not place; the shot saved takes its place), a number on the trip's map (its first moment, 4.3) | rename (hold), remove (Undo); Trip: which trip, New trip…, its days (first, then last day), Rename, Redraw the cover, Delete the trip (one ⋯, 6.41); City covers in Settings (3.30); move and zoom the trip's map | the list under city headings (3.29), each a cover once made (3.30); a file's shots offered to save; the trip's places on a map, numbered as the list (4.3) |
| A person's page (People, 5.10) | Follow, Ask to be friends (or Accept), open a guide, Block; Back to the list | follow / unfollow, ask / cancel, unfriend | the keys turn to Following, Asked, Friends; the bar says it; their guides |
| People (5.24) | (6.31, the default) the feed under a title row: search, the bell and your picture (You: your profile, Friends in a row on it); Settings' People's pages: At the foot gives 5.25's Feed, Friends, Me bar; Save the guide as a trip (6.31); the next page as you scroll, pull down to refresh; Light this week's tiles open their guide; a profile's Guides · Photos · Map (6.31); the bell (Activity, 6.30); search a name or handle as you type (Feed and Friends); Following / Explore (6.30); a post's heart, comments, Share, ⋯ (Copy the link, Report, Block); double tap a cover to like; open a guide: a shot's card or row opens it; its comments and the box to write one; signed out: Make an account, I have an account, Explore Since 6.40: a guide's bookmark (Guides you saved), **I shot this**, Plan it as a trip; Follow on a post; ⋯ on a comment (Reply, Report, Block, Take it down); the search finds people, cities and guides; your own guide has **Edit or take down**. | your picture (a tap on your disc), List / Pictures on a guide's shots, likes, comments (yours taken down by a hold), the relation's menu | the part lit (its accent line); the heart filled at the tap; a comment in the list at once; the dot on the bell and the People tab; a held photo replaced by another; your picture on your profile; the shots as cards with photos (yours marked as yours, the landmark's with its source) or as a list; a guide with photos opens on them, swiped (6.31); grey posts breathing while the feed comes; "Saved N shots to a new trip" with Open |

## Choices have "Any", results are grouped by type (owner, 2026-11-15; keep it so)
Where a choice narrows the answer (Light, How full, ...), it offers **Any** unless Any means nothing (Where the sun
sits, a lens). With Any, the results come **grouped by type**, each group under its name (Sunset, then Sunrise),
never mixed in one list. Done for Light and How full in Build the shot (3.4.1, 3.6).

## Starting clean (owner, 2026-11-15)
A tool started from Home starts with no points where it asks for one (no old You pin when picking the subject).
Since 6.40 it also starts with no choices of the last one (days, lens, heights, sky, drone), and nothing is lost by looking: the shot in
progress is put aside until the new one has its first point, and Back to Home brings it back.
Continue keeps everything as it was. (The bar offering **Use the last** went in 3.8: the owner found it annoying.)

## Controls (one shape, one meaning; keep it so)
| Shape | Means | Where |
|---|---|---|
| Words with a line under one (`Ui.tabs`) | Switches what is shown below | Shots, Trip; a profile's Guides · Photos · Map (6.31) |
| A round key on the map's side (outlined, 6.23.4; a second column when the map is short) | Changes the map, not the answer | Map look (layers), Go to my location (6.17: on a point step it asks to place the pin there), 3D map (cube: tilts it and stands the buildings up; again, flat and north up), North up (3.20: its needle points to north; only where the map turns; 6.17: again, back to the way it was turned), Edit buildings (6.23: a pencil; the mode in which a tap sets a building's height or draws one) |
| Big tabs: equal parts, an icon over each name (`Ui.bigTabs`, 3.8) | Switches what the sheet shows below | All times, Day chart (When) |
| A tab bar of its own at the foot, drawn as the app's tabs (5.25) | Switches a tab's own pages | People: Feed, Friends, Me (only with People's pages At the foot, 6.31) |
| A title row with your picture at its end (6.31) | People's own pages: your picture opens You, Friends is a row on You, the magnifier opens the search | People (the default) |
| Photos side by side, dots under them (6.31) | A guide's own photos, swiped; the drawn cover when it has none | People's posts and an open guide |
| Pull the page down past its top (6.31) | Gets it again (the sun turns while it does) | People's feed |
| Two or three parts in one track (`Ui.segmented`, one line each; Pocket map since 6.28: words over a rule, the chosen one over an accent bar, as Home's Sun \| Moon) | An either/or setting; with none raised, keys that put something in place and stay lit while it is there | Right behind it / Beside it (Find the spot, 6.12); Design (Settings: Pocket map / Readout / Almanac, 4.13, 4.31); Screen (Settings: Turns / Upright, 5.1); Sun / Moon on Home (with their icons); Behind subject / Behind you; On foot / Drone; Buildings (Settings: Count them / Leave out); 3D map (Settings: On / Off); Where the sun sits in Build the shot (Horizon / Middle / On top, none lit once dragged) |
| Dropdown (`Ui.dropdown`, opens `PickSheet`) | Pick one from a list | Light, How full, Look in, When; Theme, Accent, Map, Viewfinder; Sun / Moon in the step bar |
| A row of thumbnails: a square picture, its name under it, the chosen one ringed in the accent (4.11) | Pick a look by how it looks | Map look: Style and Colours |
| **More choices**: a row with a gear, what is set under it, a chevron (`Ui.moreRow`, 6.41: one row everywhere) | Opens the choices most shots do not need; open, it reads Fewer choices | When, How you want it, Compose it yourself (the card also pulls by dragging), a shot's edit page; the Trip planner's Camera, light and plans; the viewfinder (6.44) |
| A card per choice: its icon on a disc in the body's colour, its name, its value under it (6.33) | One setting, kept apart from the next | How you want it's More choices |
| Slider, pinch, ruler | A value | Distance (Build the shot's Settings); Rotate (6.53: only the sides the days chosen give, red where the spot is on water or in a building); lens; time |
| Filled accent button | The one main action of the step | Next; Open the viewfinder (When, Where to stand, The days, Your shot); Stand here (Compose it yourself) |
| A round key with its name under it (`Ui.namedKey`, 4.0) | Something done to the shot | Your shot: Save, Remind me, Directions, Share |
| A tab: an icon with its name under it, in the bar at the foot (`TabBar`, 4.1); the shown one has an accent line over its icon | Goes to a top-level screen | Saved, Now, Plan (Home, the middle, 4.8), People, Settings; hidden inside a tool, the viewfinder, search and the guides |
| A key over the viewfinder | Always an icon with its name under it (its play key has none, 6.44) | Top: Back, Year (6.59), ⋯; foot: AR, Sun, Save (Take the shot in the Camera layout), Moon, Move (6.45) |
| A guide: swipeable cards, a picture, points with icons, Skip and Next (`Tutorial`); a mode's opens on its Which mode? card, its points rows with a chevron that open what they say more (6.11) | How a part of the app works, said once | How it works and Which mode? (first start); each mode, the map, Your shot and the viewfinder the first time; replayed from Settings, Guides, Home, the three dots, Help |
| A line with a cloud (4.22) | The forecast at the shot's hour, green good, red bad | Plan cards, a trip's shot cards |
| A double tap on a guide's cover (6.30) | Like it (a heart bursts where the finger is) | People's posts and an open guide |
| An outlined key: a 1.5 dp ink line on paper (`Ui.secondary`, 6.30) | Another action than the step's main one | Close, Done, Change the plan, New trip…, Edit profile, a relation (Friends, Following) |
| A day stepper: ‹ day › in one track (`Ui.dayStepper`, 6.30) | The day before or after; the day itself picks a date | Now, When's Day chart |
| A chevron key on a row (6.30) | Opens or folds what belongs to the row | Saved, Shots: a trip's shots |
| A press and hold on a landmark's photo (5.25) | Find another photo of it | A plan card, a trip's shot card, a guide's shot card |
| A pencil key (4.21) | Edit this one shot | A plan card (beside Remove), a trip's shot card (beside the bell) |
| A bookmark (6.40); filled when kept | Keeps a guide of someone else's | People's posts and an open guide; the kept ones in Saved |
| Save beside the filled key, outlined; Done once saved (6.40) | Keeps the shot; then leaves the path | When, Where to stand, Your shot |
| A picture of a choice, tapped (6.40) | The choice and the way on in one | How you want it's four pictures |
| The bell / Remind me | The shot's reminder (saves the shot too); lit when set; in the viewfinder, of the sun or the moon looked at (6.46) | Your shot, Shots, Trip moments, the viewfinder's ⋯ |
| A house on the masthead's disc (6.39) | Goes Home from any step | Every step in Pocket map and Almanac, upright; not on Now (it has the tabs) |
| Three dots | What has no key of its own, always the app's own list (`PickSheet`, 6.41) | A path's steps: The moon instead / The sun instead (6.43, on an answer), Save this spot, Swap the two ends, Guide: (the path), Clear (not on Your shot); a saved shot: Edit, Another day, Send to someone (6.43), Rename, Published online, Remove; a trip: its days, name, cover, delete; the viewfinder: Remind me, Share, Subject's height, Turn the camera, Help (6.44); Compose it yourself: Turn the camera, Help |
| A row card: name and words on the left, icon on the right | Starts a mode | Home (6.0: AI planner and Plan one shot, each under its own rule, the same size) |
| A row with a tick box (4.8) | Taken or left out, several at once | AI planner: Your cameras |
| A small still picture of the shot | What the moment looks like; a tap opens the viewfinder | Your shot |
| A microphone beside a text field (4.5) | Speak instead of typing (the phone's voice typing) | AI planner: the city, your words, your plans, a question's answer, Change it by asking |
| The bar in the title's place, or above the sheet when long (`say`, 6.49); a tap puts it away | What just happened, with Undo | Cleared; a pin moved (6.19.3); You off the map; reminders; hints |
| A ? key right after a setting's name (4.9; after the name since 5.1.1) | What it does, in a bubble beside it (`Ui.bubble`); a tap anywhere closes it | Settings; Sun height, Distance, Lens, Where it sits |
| A note: a small line icon, then one idea in words (`Ui.note`, 3.20); one line since 4.14 (a red warning two), what does not fit ends in "…" and a tap opens it whole in a small bubble | Explains, warns (red, the warning icon) or says what is left out; never a paragraph of several ideas | Under the answers on When and Your shot, the Day chart, Build the shot's Help and Distance, Settings, Calibrate the compass |

**No pills** (owner, 2026-11-15): a pick from a list is always a dropdown; `NoPillsTest` keeps `Ui.chip` out.

Map touches: on a step that asks for a point (Where you stand, Your subject) a **tap** places or moves that
point, and so does a press and hold. A tap that lands on a pin is a tap too (6.38): only a drag moves a pin. On other steps a tap moves nothing. **Drag** a point to move it (it rides above the finger). **Press and
hold** the map (past the point steps) to be asked what this place is: the subject, your spot, or a building to edit (6.41). Tap the sun badge at the end of the line to send it to the
other end.

## Back (test this on every screen after any change)
| Where | Back does |
|---|---|
| A dropdown list, a ? bubble (4.9), a guide (How it works, a tool's, the viewfinder's), Settings, a dialog, the share menu, the joystick, the compass calibration | Closes it, nothing changed |
| Edit buildings (6.23) | Drops the building being drawn, then ends the mode (6.30: the step bar, sheet and tabs come back) |
| A tour running (6.11) | What it does without the tour (the tour takes no key); the tour shows the step that fits where you land |
| Viewfinder | Back to the step it was opened from (Your shot). Lens, orientation and height are saved as you go |
| Your shot opened from Saved | Back to Saved (3.2.2) |
| The step an Edit opened (6.47) | The shot, exactly as it was, with every choice made since dropped; a later step: the step before. Once a change is taken (Your shot again): Keep the changes? (Replace it, New shot, Leave it) when it was opened from Saved |
| A picture about to be shared (6.41) | Closes it: Your shot, or the trip, as it was |
| From a photo (6.53) | Closes it: the Shot planner's question |
| A shot opened from a photo (6.53) | The photo's page as it was, marks and all |
| A shot opened from People (a guide, a person's page, 5.12) | Back (and Close) to that page as it was, its tab lit |
| Build the shot, compose step | One step back (Your subject); the picture's points stay |
| Find the spot, How you want it / Where to stand | One step back (Your subject / How you want it); the choices stay |
| Now | Home. The tools' points and Continue are untouched; a restart stays on Now |
| AI planner | From the plan or a question, the form (kept); while a plan is being worked out, it asks first (Keep waiting / Stop, 4.29); from the form, Home. Opened from a trip's Change the plan (4.20): from its plan, the trip's book; from the form or a question, its plan. Debug the plan: back to the plan. A shot's edit page: the plan, or the trip when opened from it, nothing changed (4.21); opened by Change it by asking on Your shot, Your shot (5.16), on Save too. Nothing is saved until Save the trip; a restart goes to Home |
| Search | Back to the step, nothing set |
| The search that opens a path (6.40) | The step with its two keys (Search a place, Tap the map); again: the question |
| When of a street found by name (6.40) | The street (or Describe it, when the words named it) |
| Publish, the account, I shot this, a whole photo (6.40) | Closes it: what lay under is as it was; Publish keeps what was typed |
| Guides you saved (6.40) | Saved, its tab lit |
| A guide or person opened from a link (6.40) | People's page beneath, then Home |
| Find the spot opened from a trip's To plan (Plan it, 4.27.1) | From How you want it (its first step), or from Your shot once saved or Closed: the trip's book; between the later steps, the step before |
| Saved | Back to Home (where it is opened). Saved as you go. An open trip (4.19) closes onto the shelf first |
| Sheet pulled to full | Goes back to half (6.33: not on How you want it, which opens full: Back is the step before) |
| A tool, step 2 or later | The step before. Points and settings stay |
| A tool, step 1 | Home |
| A branch's first step (6.1: a path opened from Plan one shot's question; Where to stand's Build the shot) | The question (or the step it left), choices kept |
| Describe it's days, Where to stand opened from Describe it (6.3) | Describe it, the words kept; Your shot: the days. Where to stand's Change (6.37) opens How you want it, set as read; Back from there: Describe it |
| Where I'll stand's viewfinder (6.1) | What to look at (6.32; was its spot); Back again: its spot |
| Done on a saved shot (6.40; was Close) | Home; or Saved, the trip or the People page the shot was opened from |
| The house on the masthead's disc (6.39) | Home from any step, as the three dots' Home; Continue comes back |
| The three dots' Home (6.25) | Home from any step that has them; Continue comes back; Describe it's request is dropped |
| Home | Leaves the app (the system default for the first screen) |
| Welcome (6.9) | Leaves the app; from the account's form or Your gear, Welcome (what was set up kept) |
| Turning the phone (5.1), or resizing its window (split screen, a fold, 5.1.2) | Nothing: the same screen, laid out for its shape; Back does what it did |
| People, an open guide (5.4) | Back to the list it was opened from; the tab stays |
| People, a search (5.24) | Clears it: the page it was typed on (6.31, at the top: the search box closes) |
| People at the top (6.31) | Friends → You → the feed; then Home |
| People, Activity (6.30) | The page it was opened over (a guide or person opened from it closes onto it first) |
| People, a person's page (5.10) | Back to the list it was opened from (a guide opened from it closes onto it first); the tab stays |
| A tab (4.1) | Saved, People and Settings open over Home, so Back comes Home (their pages have a title only, no Back or close key, 4.13); Now's Back is Home as before; pressing Plan closes whatever is over Home |

Entering Build the shot or Find the spot sets You aside (they exist to find it): "Stand here" places a new You,
and back on Home the old one returns. Build it is kept as it was left while Your shot shows. A screen restart
(dark mode at sunset) returns to the same step. Switching Sun / Moon on Your shot steps back to choose again.
The phone's permission dialogs have no other layers. If a screen is added, add its row.

## Words (one word per idea)
Added in 6.59.0: **Year** (the viewfinder's key) = every time it lines up in the coming year, and the sun's and moon's paths through it.
Added in 6.58.0: **What it is** / **How tall** = the subject's two rows (were one What is it? row); a peak's height is said **over the land round it**.
Added in 6.56.0: **behind the hills** = the land hides the sun or moon from where you are (Now).
Added in 6.53.0: **Rotate** (Compose it yourself) = turns the subject, and with it the day and where you stand; **Whole year** = its key that
looks at every day, for more sides; **From a photo** = the Shot planner's way in from a photo you took; **From your photo** = its shot's title; **Another day**
also = the main key of a shot whose day is over: **From the same spot** or **From another spot**.
Added in 6.51.0: **Horizon** (on the map) = the circle the day's paths rise from and set at.
Added in 6.47.0: **Edit** (on Your shot, and in every timed shot's three dots in Saved) = the shot's steps again; **Quick changes** = a trip's shot on its
own page (its day, closer or farther, Ask Claude; was Edit).
Added in 6.45.0: **Sun / Moon** (keys at the viewfinder's foot) = shows that body and turns the picture to it; **Go there** = to the time it rises;
**Sooner spots are on water** = why a later day was picked (was The soonest with a spot on land).
Added in 6.44.0: **Lined up** (a key) = back to the lined-up moment, in the viewfinder; **Next time / Last time** = the next and the last
time it lines up from there (were Next lined up, Last lined up); **From your spot** = the viewfinder's title from Where I'll
stand; **Zoom: 1.3x on a phone, 32 mm on a camera** = the lens to set (was Use 32 mm (1.3x on a phone)).
Added in 6.43.0: **All shots** = Saved's first tab (was Shots); **The moon instead / The sun instead** = the other body, in an answer's three
dots; **Soonest it lines up** = the line under a street's day and time; **The soonest with a spot on land** (a clear view, a spot outdoors);
**or any day to Dec 31** = a run's other days (was Works every day to); **The soonest with a spot on land** = said alone; **On water / Inside a building / Behind a
building** = why a day in Where to stand's list was passed over; **Lined up behind you** = the viewfinder's band when the body stands behind you; **A shot sent to you** / **A trip sent to you** = what a link or a file opens; **6° to the right of Eiffel Tower** =
a body beside its subject (was 6° off the line); **Look west down Oxford Street** = a street's answer; **Not sooner: today the sun sets 49° left of the street's end** = why
it has to wait, over its times (was Before then … too far south); **Move steps you past it** = what to do about a building in the viewfinder; **Sun / Moon** = a shot's side of the day when the body is above 6° (was
Sun going down, Moon going up; the choices between the two sides keep Afternoon, going down).
Added in 6.42.0: **Before then the sun sets (rises) too far south (north) of this street** = why a street has to wait; **Looking west · sunset** = a
street's way and its side of the day; **may hide** = a building whose height is a guess; **Use 32 mm (1.3x on a phone)** = the lens to set;
**Clear the words** also = the search's ✕. Gone: "No reminders" after Save the trip.
Added in 6.41.0: **Post / Story** = the two shapes of a shared picture (were Feed / Story); **Save the trip** = keeps a trip someone sent; **Tap** = the one word for a press (Press and hold stays); **More choices / Fewer choices** = every folded row of choices (Build
the shot's Settings went); **Open the viewfinder** = the one name of that key (See it in the viewfinder went); **Another day** = a saved
shot on another day (was Reschedule); **City and days** = back to the Trip planner's form from a plan (was Change); **Ask Claude** = the
key that sends your words about a plan or a shot, under **Change it by asking** (a trip keeps **Change the plan**); **Count buildings**,
**Weather on planned shots** = switches in Settings, Map; **Edit the shot** = the planner's page title for one shot; **Everyone / Friends / Only
with the link / Hidden** = who sees a guide, in the app and on the web; **On / Off** = every switch in Settings; **Only your trip's days** = the note
over a trip's shot being edited; **None in the coming year.** = an empty side on Where to stand; **the shaded area** = where a distance works (was
pie). Gone: Low sun / Low moon as a label (the light's name says it), Press to…, Never puts the sun there, Changing (a trip).
Added in 6.40.0: **Tap the map instead** = the search page's other way; **Looking west / Looking east** (north, south) = which way you
look down a street (was Turn round); **Your spot** = the step where you stand (was Where you stand); **Tap the picture you want** =
How you want it's one line; **Usual settings** = More choices with nothing changed; **Done** = a saved shot's key that leaves the path (was
Close); **How did it come out?** = the question after a shot's time; **Publish the shot / the trip** = the page; **I shot this** = your
photo of someone's guide; **Guides you saved** = the guides kept with the bookmark; **Plan it as a trip** = a guide's shots on your own
days (was Save the guide as a trip); **Edit or take down** = your own guide's key; **Account** and **People** = Settings' cards (were one,
Sharing online); **Trips** = Saved's second tab (was Trip). Gone: Turn round, Close on a shot, "Next: …", The line, Bearing.
Added in 6.39.0: **Which street?** = A street's first question, its step now **The street** (was The far end); **Turn round** = you at
the street's other end; **Tap the map** = a point step's second key; **Or step by step** = over the Shot planner's other three ways;
**Camera, light and plans** = the Trip planner form's folded row; **Remind me 30 minutes before each shot** = the tick under Save the
trip; **Send to someone** = Share's first choice.
Added in 6.38.0: **Lines up on one day** = a run of one day on Where to stand (was "Only"); **Sooner times are hidden** = a
street's head when its soonest is weeks away behind a building; **This weekend**, **Next week**, **In two weeks** = the Trip
planner's first days.
Added in 6.37.0: **Clear the words** = Describe it's ✕; **Street** = a search row that is a street (its stretches as one).
Added in 6.36.0: **Not in a trip** = a city's shots in Saved that belong to no trip, under that city's trips ("In your trips" and
"Shots by themselves" went).
Added in 6.33.0: **More choices** / **Fewer choices** = a row with what it holds ("Where it sits, height, lens, distance,
light"); **Light and sky** = the moon's Light card; **How you get there** keeps its name, now a card's.
Added in 6.32.0: **Choose your subject** = Your subject's key (Tap it on the map / Search for it); **What to look at** = Where
I'll stand's second step; **Look freely** = its choice of no subject (6.21's "Choose a subject to look at" key went into it).
Added in 6.31.0: **Save the guide as a trip** (one shot: **Save the shot to a trip**) = an open guide's key that makes a trip
of its shots; **Light this week** = the feed's strip of the guides' next moments; **People's pages** = the setting (At the top / At
the foot); **Handle** = the sign-up field; **You** = your own page in People at the top (was Me).
Added in 6.30.0: **Explore** = Feed's other part (everyone's newest public guides); **Activity** = the bell's page; **Comments**
= a guide's conversation; **Plan a shot** = Saved's empty Shots key; **No shots yet** = its title; **Report this guide** = a
post's ⋯ item.
Added in 6.25.0: **A street**, **A subject**, **Compose it yourself** = the paths' names everywhere on screen (were Line up a
street, Find the spot, Build the shot on Continue, the guides and the step bar); **Viewfinder** = When's small key (was See it);
**Home** = the three dots' last item.
Added in 6.23.0: **Edit buildings** = the map's pencil key and its mode; **Draw a building** = its key that adds one by its corners;
**Hide this building** / **Map's height** = a mapped building's choices.
Added in 6.21.0: **Choose a subject to look at** = Where I'll stand's key for its subject (was Search a subject to look at); **Tap it on the map** / **Search for it** = its two ways.
Added in 6.20.0: **Your spots** = places saved with a name of your own (the search's first list); **Save this spot** = the row under a point step's point that keeps it.
Added in 6.19.1: **Farther away** = the folded results of a search more than 300 km from the point it looks round.
Added in 6.19.0: **Search a subject to look at** = Where I'll stand's key for a subject of its own.
Added in 6.18.0: **Google Maps link** = a link from Google Maps, pasted into the search or opened from Google Maps' Share.
Added in 6.13.0: **Take the tour** = also Home's key beside How it works (the overview no longer offers it).
Added in 6.12.0: **Sky** = how dark the sky must be for a moon shot (Any, Blue hour or darker, Dark); **Full** = How full's
last choice (within about a day of the full moon); **Right behind it / Beside it** = whether the body is on the line or just
clear of the subject's side.
Added in 6.11.0: **Tour** = a first shot made step by step over the real app (Tour: A subject, A street, Where I'll stand);
**Take the tour** = the overview's last key; **the book** = a row's guide key on the Shot planner's question.
Changed in 6.10.0: the first-time **Tip** in the bar went (the guides stay behind the three dots); the step bar's first
Shot planner step says **Shot planner**; the overview's second card is **Where and when**.
Added in 6.9.0: **Welcome** = the first start's page; **Skip for now** = its key that goes on without an account; **Your gear**
= its last step (the same words as People's strip).
Added in 6.7.0: **Compose it yourself** = the tile on How you want it that opens the compose view (A picture went).
Added in 6.4.0: **Trip planner** = Home's first card and its screen (was AI planner); **Shot planner** = Home's second card
and its path (was Plan one shot); **Fast forward** = the ▶▶ key of the viewfinder's day row (was Play the days).
Added in 6.3.0: **Describe it** = Plan one shot's first answer and its step (the shot in words); **Find it** = its key;
**The days** = its second step (the runs found).
Added in 6.2.0: **Play the hours** / **Play the days** = the two play keys of Where I'll stand's day row.
Added in 6.1.0: **What do you have in mind?** = Plan one shot's first step; **A subject / A street / A picture / Where
I'll stand** = its answers; **Where I'll stand** = the path from a spot you choose to its viewfinder (turn, any day, walk).
It's a street and Compose it myself went (6.0 only). Find the spot is again the name of the subject's path (its guide).
Added in 6.0.0: **Plan one shot** = Home's second card and the one path (Find the spot's steps; was "Find the spot" on
screen); **It's a street** = the key on Your subject that takes Line up a street; **Compose it myself** = the key on How you
want it that takes Build the shot; **branch** (in code) = a tool taken on the path (`Flow.branch`). "What do you want to
shoot?", Manual planner and Which mode? left Home.
Added in 5.13.0: **One of your trips** = the Days row that opens the trips; **Set the height…** = What is it?'s last row;
**Ignore this building** = the key under a building-in-the-way warning.
Added in 5.12.0: **Days** = the days a manual tool looks in (was **Look in** in Build the shot); **Any day of the trip…**
= the plan card's date picker (was Any date…).
Added in 5.1.3: **Today** = Home's day panel on a tablet (the day's light where the map is).
Added in 5.1.2 (in code): **wide** = the window has room for the side layouts; **sideways** = wide and wider than tall.
Added in 5.1.0: **Screen** = the setting that lets the app turn with the phone (Turns / Upright); **rail** (in code) = the tabs
down the left side when the phone is on its side.
Added in 5.0.0: **What do you want to shoot?** = Home's question (the ask box); **More choices** = what folds under
the ready-made choices; **Low / Medium / High** = the body's height in words; **Tip** = a guide's one line in the bar.
Changed in 2.1.0 after a first-time-user test (`AUDIT-2026-11-15-first-use.md`): the words on the left of each
arrow are gone from the screens.
Added in 4.12.0: **Trip** = a named stretch of days and the shots on them (several; the Trip dropdown); **New trip…**,
**Rename**, **Delete trip** = its keys.
Added in 4.11.0: **Sun shots** / **Moon shots** went (the plan is one list in time order, a heading per day).
Added in 4.1: **Plan** = the tab that shows Home; **tabs** = the bar of five at the foot (Plan, Now, Saved, People, Settings).
Added in 4.8.0: **Manual planner** = the heading over the three tools on Home; **Your cameras** = the cameras ticked for a plan.
Added in 4.5.0: **Read aloud** = the AI planner speaks (the speaker key); **Already planned** = the field for the plans you have;
**Kept clear** = a time your plans take, where no shot goes; **From your plans** = a shot of a place you had planned.
Added in 4.2.0: **AI planner** = the card on Home and its screen (never "assistant" or "AI support"); **Your camera** = the
camera the plan is made for (a phone or a camera, in the profile); **Make the plan**, **Save the trip**, **Change the plan**
= its keys; **Left out** = the ideas the app found do not work on the days, with why; **Sun shots** / **Moon shots** = its two
groups.
Added in 3.24.1: **How you want it** = Find the spot's step 2 (the step bar; its sheet asks "How do you want the sun?");
**Auto / Fixed** = whether the distances come from the lens range or are set by the user (3.24.3; 3.24.1: from the
sun's height). **Pie** (in code) = the shaded area of every spot on Find the spot's map. **1x, 3x, 5x** = a phone's zoom,
said beside the millimetres (1x about 24 mm).
Added in 3.24.0: **Far end** = where a street's line ends in Line up a street (it is not a subject: no kind, no usual
height; "At the far end / Behind you" there). **Find the spot** = the tool from a subject and a height; **Where to stand**
= its third step (the dots); **Spot** = one day's place to stand; **Now** = the key on Home and its screen (the light
where you are); **Along the street** = where on the line the body clears the buildings; **Sun height** = the slider of
heights, **Any height** its whole range.
**You** = where the photographer stands. **Subject** = what you photograph, the thing the sun or moon lines up
with (never "object"); the first screens say "what you want to photograph" before using the word.
**Line** = the two together. **Close** (3.9) = the key on Your shot that ends the tool and goes Home. **Run** (in code)
= days in a row the body lines up, one row in All times that opens to its days. **All times** and **Day chart** (3.8, were Times and Day) = the two tabs of When. **Behind subject / Behind you** = which end of the line the sun or moon stands at.
**Lined up** (was "on the line") = the body is exactly on your line. **Distance** (3.19.7, was "Stand 459 m", "stand 99 m back",
"away") = how far you are from the subject, always said "Distance 459 m" (Build the shot's answer and slider, Your shot, the
viewfinder, Share); "Stand here" / "Fly here" stay as the main key's name only. Build the shot's card runs top to bottom:
the settings, then the answer (Soonest, its Distance, the details, When, Stand here); the Distance slider shows where it
gives a result (red where none does). **Soonest** (was "Next") and **Low sun /
Low moon** (was "Low") are the two answers per body. **Times** and **Day** are the two tabs of the sheet.
**Viewfinder** (was "Frame") = the full-screen view of the shot. **Answer band** and **Camera** (3.16) = its two layouts, chosen
under **Viewfinder** in Settings. **Frame** (verb, 3.3) = swing and tilt the
picture in Build the shot; **Centre** = the key that undoes it. **Dates** (3.3): one day "Sunday, Nov 22" (the
weekday in full, never "Sun"), "Nov 22" where a line is short, ranges "Nov 18 to 20"; "Today", "Tomorrow". **Saved** = the screen with the tabs **Shots**
and **Trip** (the days away). **Moment** = one time the sun or moon sits on a line. **Reminder** = a shot's
notification. **Where to stand** = no longer a tool (3.6): the words say where to stand, Build the shot finds it;
its Light names stay: **Sunset, Sunrise** or **Moonset, Moonrise** (for the body chosen). **On foot /
Drone** = whether spots are kept to land. **Design** (3.7) = the look chosen in Settings (Pocket map, Readout since 4.13, Almanac since 4.31); **horizon mark** (in code) = Almanac's signature; **map key** and **readout** name their
signature blocks in code only. **AR** (3.26, was "Compass", before that "Live") = the viewfinder follows the phone (with the
camera behind it when allowed, 3.5). **3D map** (3.15) = the tilted map with the buildings standing up (the key and the setting). **Landmark** = anything you can see whose place you tap on the map, used
to **Calibrate the compass**.
Changed in 3.0.0: **Home** = the first screen. **Line up a street**, **Build the shot** = the tools (Build the shot
replaces "Plan a frame" and, since 3.6, Where to stand). **Your shot** = the last step of every tool. **Shot** = a
saved line with a moment (replaces "Shoot" and saved "Line" in Saved). **Move** = the viewfinder key that moves
You. **Directions** = opens the phone's maps app at the spot. **Where the sun sits** = on the horizon, behind the
middle, just on top (the keys say Horizon, Middle, On top). ("How you want it", the criteria step, went in 3.6.)
Do not introduce other names for these.

## Decisions (Claude's calls on 2026-11-14, not yet confirmed by the owner)
- Answer first. Two taps to the answer, last line remembered. The Day tab (sun and moon paths) is a second view the owner asked for on 2026-11-14; it never replaces the answer.
- Times show in the phone's time zone and the zone name is printed under the answer.
- English only for now (Arabic and right-to-left are in the design language; not done yet).
- "Low" means up to 8 degrees above the horizon; for the moon it also needs 60% or more lit.
- Free tile servers that need no key are few. Do not add CARTO (needs a key since 2026) or Esri imagery (terms unclear). (3.27: Satellite uses the owner's free MapTiler key.)
- Light and dark: follow the phone by default; the owner can force either in Settings (asked 2026-11-14).
- The map is graded, not styled: day is softened to near grey, night is inverted with the hues turned back and tinted navy.
- Frame: full-frame sensor (36 x 24 mm) and lenses 14 to 400 mm; the subject is assumed to stand on the horizon (2026-11-14, owner asked for a frame preview).

## Decisions (Claude's calls on 2026-11-14 for 1.2.0, owner asked for trip plan, reminders and where to stand)
- Trip = a first day plus 1 to 14 days, and any number of lines, each named by the user ("Line 1", "Line 2" if
  left empty). Lines are tied to reminders by id. Removing a line removes its reminders, with Undo.
- The trip lists every moment of the sun and the moon on its lines in those days, moon with % lit, Low marked.
- Reminders come 30 minutes before (sooner if that has passed). Exact when the phone allows exact alarms, else
  Android may deliver a few minutes late. Notification permission is asked at the first bell, and that bell is set
  once allowed.
- Where to stand keeps the subject and the distance, and moves You so the next evening or morning low sun (4 degrees
  up) sits on the line, at whichever end the chips say. Undo move puts You back.

## Decisions (Claude's calls on 2026-11-14 for 1.7.0, owner asked to pick an object and be told where to stand and when)
- The light is the sun or moon at 4 degrees up (Astro.SUGGEST_ALT), rising or setting; the next 7 of each. The moon shows % lit; no brightness filter.
- Where to stand is on the far side of the object from the sun (Behind subject) or on the sun's side (Behind you), at a distance the user picks.
- A tap on the map while only the object is set puts You there, so the user is never forced onto a suggestion.

## Decisions for 2.0.0 (2026-11-14)
Owner's choices, asked and answered on 2026-11-14 after the audit:
- Structure: the map stays home with a pull-up sheet; the Frame is full screen.
- Frame: a drawn scene plus Live compass. No camera picture behind it (no camera permission).
- Features in: place search, subject height and light quality, pick a date and the place's time zone, saved lines
  and sharing a moment. One release, 2.0.0.

Claude's calls inside that (not yet confirmed by the owner):
- The subject comes first by default; "Where I stand first" is the either/or switch on the first sheet.
- These replace earlier decisions: "Low" answers and Where to stand are unchanged in meaning, but the small
  "Where to stand / Move here" block on Times is gone: "Where to stand" there now takes You off the map (with
  Undo) and shows the full list. Clear moved behind the three dots, with Undo in the bar. The lens wedge on the
  map is gone (the Frame covers the map). Frame is no longer a tab.
- Golden hour = sun between -4 and 6 degrees, blue hour -6 to -4, twilight down to -18.
- Subject kinds and usual heights: Person 1.8, Tree 10, House 8, Building 30, Tower 100, Peak 300 m; any height
  can be typed. The outline is a plain shape to scale, not a picture of the thing. Without a height it is a dot.
- In the Frame the sun hidden behind the subject is not drawn over it (that is what the camera sees); the ring
  and "On the line" still show where it is.
- Stars in the Frame are not real constellations; they only say "night".
- Times are the place's time once its zone is known; the sheet says when they differ from the phone's.
- Search and time zone need the network; everything else works without (apart from map tiles). (3.2: so does the
  ground's height; without it the ground is level.)
- Not done, listed in the audit as open: turning the map with two fingers, terrain height, weather, units and
  reminder lead time in Settings, Arabic.

## Decisions for 2.1.0 (2026-11-15)
Owner asked on 2026-11-15 for: a separate tab for planned shoots; planning a frame in the viewfinder (set the
subject's height and where the sun or moon should be, and be told where to stand); Where to stand kept to land
"and other reasonable restrictions", with no limits for a drone; a date range when days repeat; saying when a line
can never line up, with near suggestions. And for a first-time-user test by a Haiku agent, with a free hand to
overhaul from its findings. Claude's calls inside that (not yet confirmed by the owner):
- A shoot is the bell: pressing the bell on any moment plans it (reminder + where and how it is shot, kept by the
  reminder's key in `Shoots.java`). Shoots is the first tab of Saved and opens when there is one.
- Plan a frame (`ComposeScreen.java`) is reached from Where to stand, beside "Stand here". The subject's size in
  the picture and its height give the distance; the body's height gives the time; its place left or right of the
  subject gives the side. A lens change keeps the picture (angles scale with it). It needs a height: until one is
  set it uses the usual height of the subject's kind (Building 30 m). Days that give the same spot are one run.
- Ground (`Ground.java`): water and buildings are read from the colour of the standard OpenStreetMap tile at zoom
  15 (no other service). On foot, a spot on water or in a building moves along its line to the nearest land
  (0.5 to 3 times the distance); if there is none the row says so and "Stand here" refuses. Unknown (no network)
  rules nothing out. Not checked: private land, cliffs, roads, whether the subject can be seen from there.
- Days whose spot is within one degree are one row with a range of dates; up to 45 days are looked at, 8 rows shown.
- Never lines up: the sheet says why (the line points too far north or south), shows the closest the body comes
  (date, how many degrees it misses) and "Line it up" moves You round the subject by that much, with Undo.
- From the first-use test: the first sheet asks "What do you want to photograph?" and explains "subject" in the
  same breath; the "Subject first / Where I stand first" switch became a quiet key; viewfinder keys have their
  names under them; the lens says wide, normal or long instead of degrees; the Day chart and the answers explain
  their colours and labels; "How it works" is first in Settings.

## Decisions for 3.0.0 (2026-11-15)
Owner's choices: a Home with three tools (simplest first) and Sun / Moon at the top; each tool a short series of
steps; sun and moon separated; Back steps back; no pills (dropdowns); change position from the viewfinder;
saving a shot in one press, named by city or place later. Claude's calls inside that (not yet confirmed):
- One activity with a step model (`Flow`), not separate activities or Fragments. Step sheets stay in MainActivity.
- Where the sun sits defaults to "Just on top": the body's lower edge on the subject's top, from height and distance.
  The moon also has How full (Any, Half or more, Nearly full; default Half or more).
- Line up a street starts from where you stand; the other tools from the subject.
- Every tool ends on Your shot (Open the viewfinder, Save, Remind me, Directions).
- Build the shot shades heights only (left or right of the subject is always possible), looked at in the next 2
  weeks, 6 weeks or year. The reason is written under the picture.
- A shot is a saved line with a time; 2.1 lines become shots with no time, 2.1 planned shoots become shots (once).
- Naming asks Nominatim only with a network; until then "Shot N". Unnamed shots are named when Saved opens online.
- Saved and Settings are reached from Home only. The When step's time rows have no bell (Remind me is on Your shot).
- The viewfinder still draws both bodies (it is what the camera sees) and keeps both "lined up" jumps.

## Decisions for 3.1.0 (2026-11-15)
Owner asked for: icons for the tools that say what each does, in the middle of the card with the words beneath
(Where to stand: a question mark with a cross beneath); the CrossPaths language; the accent changing between sun and
moon; icons for Sun and Moon; the transition; and the tutorial. Claude's calls inside that (not yet confirmed):
- The accent follows the body by default: amber for the sun, violet for the moon (the colours the sun and moon
  already had). It is a new Accent choice, **Sun and moon**, first in the list; a fixed accent stays fixed. Saved
  under a new key (`accent2`), so everyone, the owner included, starts on Sun and moon once.
- The change opens as a circle from the finger (`Reveal`), for Sun / Moon, Theme and Accent alike. Sun / Moon
  rebuilds in place (no restart: the map and its tiles stay); the sheet and Home are rebuilt, the step bar's icon
  updates. The numbers on the tool cards are gone: the order (simplest first) stays.
- Tool icons: Line up a street = a street running to the sun on the horizon; Build the shot = a viewfinder with
  the sun just on top of the subject.
- The tutorial gets a first card, Sun or moon, which plays the change in small; the tool cards show their icon.
- The bar that says what happened (inverted colours) now uses the accent of the other theme for its keys
  (it was a fixed teal, against the Read-The-Theme rule).

## Decisions for 3.1.1 (2026-11-15)
Owner: the viewfinder colours were bad ("suggest ways"), then "do all"; and the tutorial showed empty pages.
- The night sky is a deep blue with a glow at the horizon (`KEY_HORIZON`/`KEY_ZENITH` first keys), never black.
  The land is darker than the sky with a fine pale horizon line; the subject is a silhouette with a lit edge.
- Build the shot uses a fixed blue-grey **planning sky** at any hour (no stars, no sun glow): it is for placing
  things. The realistic sky stays in the viewfinder opened from Your shot.
- The moon is off-white with a soft glow; the grip ring and the paths take the body's colour (sun gold, moon
  lilac), stronger. Bodies are drawn at least 7 dp in Build the shot so they can be grabbed.
- Labels on the scene are words with a shadow, not dark pills (the coloured "Lined up" badge and the "is 70° to
  the left" pills stay). "Drag the moon" goes once the body has been dragged.
- Outside the lens is dimmed more (55%), the grey box is gone, the corners are finer.
- Heights the body can never reach: red lines over a faint red, the sky still seen through.
- The sheet under the scene has a lighter edge and a shadow.
- Not done then, done in 3.2.0: the ground's height of You and the subject.

## Decisions for 3.2.0 (2026-11-15)
Owner asked: "automatically fetch ground height" (after asking whether the app takes the height of you and the
subject into account; it did not). Claude's calls inside that (not yet confirmed):
- Open-Meteo's elevation service (the same free, keyless provider as the time zone). Ground only: a subject on a
  roof or you on a balcony is not known; the subject's own height is still typed or taken from its kind.
- Your eye is 1.6 m above your feet, always (it was 0 before: level ground now means the subject's foot 1.6 m
  below your eye).
- Where to stand: the days are found for level ground, then the ground under every spot is asked in one request
  and each day is worked out again for its spot (once; a day the body never gets that high is dropped). The row
  says "18 m lower than the subject's ground" when the difference is 3 m or more.
- Build the shot: for the same picture, a subject on higher ground means standing farther away. Two rounds of
  asking settle the spot. The words under the answer name the difference.
- "On the horizon" means on the subject's ground when that stands above the horizon.
- Your shot and the viewfinder use the two grounds once they come (the sheet and the scene redraw).
- Not done: Line up a street's "lined up" moments do not yet hide a sun that is below the subject's ground; the
  curve of the earth and refraction are left out (under 0.1 degree at these distances).

## Decisions for 3.2.1 (2026-11-15)
Owner asked for a first-time-user test by a Haiku agent ("Ali") walking the real app, blind and then told the
design, and for the app to be improved from it. Claude's calls inside that (not yet confirmed):
- Where to stand rows say the light and the height ("Daylight, 10° up", "Golden hour, 3° up"), not "Sunset": the
  Light choice only says which side of the day. With the sun above golden hour the row adds how far to stand for
  it (the same part of the subject at 4° up).
- Ground: blue tints over water count as water and violet lines (ferry routes, boundaries) are left out of the
  count; the patch is about 25 m square.
- The viewfinder's Move map stands above the sheet (it was drawn and touched beneath its shadow) and fits both
  points. "Sun lined up" there goes back to the shot's moment when opened from Your shot.
- Saved never rebuilds while a finger is on it (press and hold to rename works); the Trip moments rebuild only the
  Trip tab.
- Days drop the year unless over 300 days away. The subject's kind is named without a height (the height is beside
  it). Just under the horizon reads "on the horizon". Search prefers places near the map and says how far each is.
  "Fly" on Your shot when it came from a Drone spot.

## Decisions for 3.2.2 (2026-11-15)
Owner asked for a review of the process flow with a UX audit and a re-run of Ali (`AUDIT-2026-11-15-ux-flow.md`).
Claude's calls inside that (not yet confirmed):
- A point moved on Your shot (hold, drag, or Move in the viewfinder) gives a new moment: the soonest from the new
  spot, said in the bar; the viewfinder goes to it.
- Location is asked once, when the first tool's map opens (not after the tutorial).
- Never lines up: "Line it up" is the main key. Build the shot has its own On foot / Drone (the same setting).
- Saved has no save key of its own; Save on Your shot is the one way. Shots named from one place get " 2", " 3".
- Back from a shot opened in Saved returns to Saved. Back from Your shot keeps the spot row that was picked.
- The Continue card names the step it opens. The viewfinder's light tag sits under the time.



## Decisions for 3.3.0 (2026-11-15)
Owner asked: every step answers "what can I do next, what can I adjust, will I see it"; in Build the shot, move
the frame (composition and tilt), not only the sun; fix "Sun" read as Sunday; all three tools on Home's screen as
in their sketch (name left, icon right; the Build the shot icon redrawn: corners, the sun top left, the subject).
Design: `docs/superpowers/specs/2026-11-15-framing-and-clarity-design.md`. Claude's calls inside that (not yet confirmed):
- A drag that starts on the body's ring (its ring plus a finger's width) moves it; anywhere else frames the picture
  under the finger. Framing keeps the subject and the body in the picture, scales with the lens, and is remembered.
- The framing is kept on the saved shot, not in the reminder's own store; a double tap in the viewfinder re-centres.
- The still picture sits in the sheet's head (How you want it: above Find spots; Your shot: under the moment).
- Home's words were shortened to fit beside the icon.
- After the review and Ali's run: framing margins are in proportion to the lens (15% / 20%), applied on every
  draw; the body stops at the picture's edge and never so high the subject must leave. Headlines and time rows
  say "Nov 26 · 3:28 PM" with the weekday on the line under (the time is never cut). Date ranges come from the
  locale's own range format ("Nov 18 to 20", "18 to 20 Nov"). A saved shot keeps its subject's name; Back from a
  Trip moment returns to Saved.

## Decisions for 3.4.0 (2026-11-15)
Owner, from the phone: "I don't care where the moon is" (a sun shot); a joystick in the viewfinder to move while
looking (asked: it moves where you stand); in Build the shot the words, Days and settings were wasted space
("collapse", "When chooser", "make it ?"), and Light needs golden hour; on How you want it the lens should be a
choice. Claude's calls inside that (not yet confirmed):
- The viewfinder shows only the shot's body: path, disc, ring, "is 93° to the left", readout, lined-up key, ruler
  marks. It aims by that body. (Replaces 3.0's "draws both bodies".)
- Move shows a joystick (replaces the small map): up walks towards the subject, sideways sideways, speed with the
  push (a fifth of the distance a second at full, at least 10 m/s); never closer than 15 m. The scene follows at
  once; letting go moves You everywhere and gives the new soonest moment.
- Build the shot: one line of words (times, light, height, ground); When (the days found) beside Stand here;
  Light, Look in and On foot / Drone folded into one Settings row; the how-to behind a Help key; a red line only for
  a reason (shaded, or no place to stand, when Stand here is greyed). Light adds "Sunset golden hour" and "Sunrise
  golden hour": the sun no higher than 6°.
- How you want it: Lens (Fill a third, or 14 to 400 mm); the picture uses it, the words say how much of the picture
  the subject fills; Stand here opens the viewfinder with it.
- From the review's minors: Save brings a saved shot's framing up to date; a sideways drag keeps the automatic
  tilt; search is near the map only when it shows a town (zoom 8 or more).

## Decisions for 3.4.1 (2026-11-15)
Owner: an old You pin when a tool asks for the subject is annoying; and, as a general note, choices should offer
Any with the results grouped by type. Claude's calls inside that (not yet confirmed):
- Starting a tool from its Home card clears the points it asks for (Line up a street: You and the subject; the
  other two: the subject; You is set aside as before) and offers "Use the last" in the bar. This replaces 3.0's
  "starting a tool clears nothing".
- Light gets Any in Where to stand (spots for both, at most four runs each, under a Sunset and a Sunrise heading)
  and in Build the shot (both sides' days, at most three each, When names each "Sunset · ..."; shading allows a
  height either side reaches). Not given Any: Where the sun sits, Look in, Subject (a kind is needed for a height).

## Decisions for 3.4.2 (2026-11-15)
Owner: the joystick should show on the map where you have got to. Claude's calls inside that (not yet confirmed):
- A small map (to look at, not to touch) beside the joystick: you (accent dot), the subject (blue) and the line
  (green), centred on you and following as you walk, the subject in sight at the start.
- While walking, the joystick and the map take the lens bar's place under the picture (the lens bar comes back on
  closing), so the subject and the sun are not covered.

## Decisions for 3.4.3 (2026-11-15)
Owner: the lens selection should be a range; the map and joystick should take the lower part. Claude's calls
inside that (not yet confirmed):
- Lens on How you want it is a range of stops (14, 16, 20, 24, 28, 35, 50, 70, 85, 105, 135, 200, 300, 400 mm),
  a slider with two thumbs (`RangeBar`); 14 to 400 means any lens (the "Any" rule). The app picks the length in the
  range that fills a third, or the nearest end, and says so ("With 24 to 105 mm: use 70 mm ..."; "... fills 12% at
  105 mm: come closer for a third"). The picture uses it; Stand here opens the viewfinder with it. (Replaces the
  single-lens dropdown of 3.4.0.)
- Walking: the map and the stick fill the lower part of the screen (280 dp) in the sheet's place; the sheet and
  the lens bar come back when Move closes.

## Decisions for 3.5.0 (2026-11-15)
Owner: an AR mode to see the sun or moon over the real view; asked whether positions must be calibrated (answer:
only yours, and the GPS is enough; the compass is what needs setting); the compass is set from any landmark, not
necessarily the subject. Design: `docs/superpowers/specs/2026-11-15-ar-design.md`. This reverses 2.0.0's "no camera
picture behind it (no camera permission)". Claude's calls (not yet confirmed):
- AR lives in the viewfinder's Compass key; the camera is asked for once, at the first Compass press; refused, the
  drawn sky stays (and is not asked again).
- In AR the picture takes the camera's field of view (its focal length, sensor size and the centre-crop), upright.
- Calibrate: a small map, the subject offered first, any point tappable; a cross in the middle of the picture; Set
  stores the correction, Reset clears it; Back closes it. Tilt is not calibrated.

## Decisions for 3.27.0 (2026-11-23)
Owner: "Can u add satellite map view?", then made a free MapTiler key (asked after the free plan's limits: 100k requests a
month, personal use, the map pauses at the limit, the MapTiler logo required). Claude's calls (not yet confirmed):
- **Satellite** is a fourth map look: MapTiler's satellite in 256 px tiles (one request each), to zoom 20, in the flat
  and the 3D map and the viewfinder's small maps. This replaces 2026-11-14's "no keyed tile servers" for this one look.
- The key ships in the app (a map key always does) and is committed; MapTiler only accepts it with "SunWhere" in the
  User-Agent, so osmdroid now sends `Places.USER_AGENT` instead of the package name.
- The colours grade a photo differently: never inverted; Grey takes out colour; Dark and night dim it.
- The map look's Style is a dropdown (four looks).
- Not done: MapTiler's logo is said in the credit's words, not drawn as their image.

## Decisions for 3.26.0 (2026-11-23)
Owner, with a screenshot of Settings: "Make the guides at the bottom. Also for the compass, call it AR, and make more ways
to calibrate, by choosing the sun or moon actual locations and my actual location if it make sense". Claude's calls (not
yet confirmed):
- Settings: How it works joins the guides as their first row, and the list sits at the foot, after Buildings.
- The viewfinder's Compass key is **AR** (its words, the guide, the camera bar). "Calibrate the compass" keeps its name:
  it is the compass being set.
- Calibrate: **Sun / Moon / Landmark**. Sun and moon: point the cross at the real body and Set; the truth is the body's
  bearing now from where you are (the shot's spot when unknown). Offered only above 0.5°; "Look at the screen, never
  straight at the sun"; above 65° it says a landmark is more exact (the compass reads poorly pointing up). The sun is
  offered first when up, then the moon, then a landmark. Heading only, as before: the tilt is not calibrated.
- "My actual location": the landmark's bearing is worked out from **Where I am** (the phone's location; the default when
  location may be read, never asked until that part is pressed) or **The shot's spot** (as before). The shot's spot is
  often not where you stand while calibrating, which made a landmark set from it wrong. The AR scene itself still
  draws from the shot's spot (the subject's bearing depends on it); not changed.

## Decisions for 3.25.1 (2026-11-23)
3.24.3 (this session) and 3.25.0 (another session, from the 3.24.2 testing) were both released as versionCode 64 on the
same day; 3.25.1 joins them. Find the spot keeps 3.24.3's ranges and pie; 3.25.0's B-01 (Fixed and Auto keep what was
shown) and B-02 (a height too high for the subject is refused with its reason) are kept in 3.24.3's terms: Fixed starts
from Auto's range, and when no distance works for the heights, the summary is red, Next says why, and the Distance part
says what to widen. B-11 (the sides named by the height: "Afternoon, going down" above 6°) reads the middle of the range.

## Decisions for 3.25.0 (2026-11-23)
Owner: "run the three phase testing, and implement the improvements". Three rounds on 3.24.2: Ali (first-time user,
four modes), an expert bug hunt on the phone (25 findings, B-01 to B-25, no crash), and a Robolectric sweep with a seeded
monkey (`docs/sweep-3.24.2.md`, C1). Reports: `Documents\SunLighn UX Review 2026-11-23\`. Claude's calls (not yet confirmed):
- **Find the spot.** Fixed keeps the distance Auto was showing, and Auto keeps the height Fixed gave (B-01: the flag
  flipped first, so Fixed jumped to the usual distance and 4.2°). A height too high for the subject is said in the
  summary in red, Next refuses it with the reason, and Where to stand is never shown for it (B-02).
- **Sliders move by their thumb only** (`Ui.ThumbSeek`, `RangeBar`): a press off the thumb does nothing and a scroll
  that starts on the bar scrolls; the thumb follows the finger from where it is (Ali, B-13: 4° became 16°).
- **The day's two sides are named by the height** (B-11): Sunset and Sunrise when the body is low (6° or less, or on
  the horizon), else "Afternoon, going down" and "Morning, going up" (the moon: going down / up); the Light choice
  uses the same names, and the side the soonest is on comes first.
- **A search pick says what it is** (B-05): the map's own type (tower, mast, lighthouse… Tower; peak… Peak; house;
  tree) and its height tag set the subject's kind and height in Find the spot and Build the shot; else the kind
  nearest its height; else as before. Line up a street takes only a height tag (its far end is a point).
- **Now never answers for a place nobody chose** (B-06): with no earlier point and no You, it asks "Where are you?"
  (Use my location, or tap the map). Where it looks from is kept, the place's time is named under the time with the
  phone's beside it (B-07), "Now" follows the clock every 30 s while nobody moves the time, at night the readout says
  when the body comes up, and the camera view open on Now comes back after a restart (B-16).
- **A saved shot reopens in the tool it was made in** (B-14, `Trip.Line.tool`; older shots: Line up a street), and
  Saved and Trip say "N° off the line" for a moment moved off it (B-15; Build the shot frames off the line on purpose,
  so its shots keep the plain words). Trip has one heading per date, each moment on its place's date, said against
  the phone's calendar (B-03).
- Smaller: Drone has no "a building hides the subject" line (B-04); Build's hidden-sun line names the Distance in
  Settings and the height that clears the building instead of "another When" (B-12); a new step opens scrolled to
  its top (B-09); the street's search says "the far end of the street" (B-10); Find the spot from Build's Your shot
  opens How you want it, from the shot's side and height (B-08); "70 mm", not "70 to 70 mm" (B-22); a mode's guide
  says moon with the moon chosen (B-23); the camera is explained in a dialog before Android asks (B-18); Home closes
  up its gaps when Continue shows so How it works and Which mode? clear the navigation bar (B-20); the crash handler is
  installed once per process (sweep C1); a Find the spot run whose days passed while the screen stayed open is worked
  out again on Stand here.
- Not done: B-17 (no "done" after Save; Close exists), B-19 (up to five guides in the first ten minutes), B-21 and
  B-24 (label overlaps in the Camera layout and Build), B-25 (a second of mixed old and new words while solving),
  Build's Drone and lens carried over from Find the spot (B-08 a: they are shared settings on purpose).

## Decisions for 3.24.3 (2026-11-23)
Owner, with three screenshots of Find the spot: "I want the app to display possible distances, not only an arc, it should
be like a pie; also the distance doesn't change when setting to auto, and the camera lens doesn't change anything; lastly
what's the equivalent of phone 1x, 3x, 5x". Claude's calls (not yet confirmed):
- **The pie**: the sun's height is a range again (3.24.1 made it one value), and for Middle and On top every height in it
  is its own distance, so each day is a stretch from near to far; the days together fill a wedge, drawn shaded on the map.
  On the horizon or behind you the height does not set the distance: each day spans the whole distance range.
- **The lens drives the distances (Auto)**: the distances where some lens in the range makes the subject about a third of
  the picture. Fixed is a range of your own (two thumbs). The heights and the distances meet: the app says which
  distances work, or says none do (in red) with what to widen. 3.24.1's "Auto shows the same as Fixed" is gone: Fixed now
  starts from Auto's range and changes the pie at once.
- **Phone zoom**: 1x is about 24 mm on most phones' main camera, 3x about 72 mm, 5x about 120 mm (they differ a little by
  phone). The lens stops include 48, 72, 120 and 240 mm; the lens range, the lens advice and the viewfinder's lens say the
  "x" beside the millimetres.
- The step bar says "The sun" (or "The moon") for step 2: "How you want it" was cut on the phone.
- Not done: on foot, a picked spot on water is still refused, not moved along its stretch to land.

## Decisions for 3.24.2 (2026-11-22)
Owner: "Break down the tutorial into multiple ones and avoid repetition, for example the viewfinder if viewed once don't
repeat for other tutorials and the actions as well; make the first tutorial a very brief overview of the app, avoid jargon
and long sentences; then make a help to choose a mode, a quick comparison between them, what is chosen and what is given by
the app. Make the live view a main mode like the rest." Claude's calls (not yet confirmed):
- Eight guides, each saying one thing once (see `Tutorial.java` above). The overview is three cards of one sentence each;
  Which mode? follows it at the first start and is on Home beside How it works. A mode's guide holds only its own steps;
  the map's taps and pins, Your shot and the viewfinder each have their own guide, shown once when they first matter (the
  map's card rides along with the first mode started, so two guides never stack). Sentences shortened everywhere.
- Now is the fourth mode card on Home (this reverses 3.24.0's call 3, "Now is a key on Home"). The name stays **Now**: the
  owner said "live view", but "Live" was retired in 3.5 for Compass; to be confirmed.
- To fit four modes and Continue on one screen: each mode's words are one line, the Sun / Moon picker is a little smaller,
  Continue's words one line.

## Decisions for 3.24.1 (2026-11-22)
Owner, on 3.24.0's Find the spot (three screenshots, the Distance slider circled): "Step 2 should be setting how you want
the sun; distance should be a driven variable unless fixed by user; some settings are collapsed while others are not, which
is confusing; the collapsed ones are also critical". Claude's calls (not yet confirmed):
- A step of its own, **How you want it** (`Flow.SUN`), between Your subject and Where to stand, with every choice open
  and nothing folded. Where to stand keeps only the answer, the picture, a row naming the choice with Change, and the runs.
- **The sun's height drives the distance** for Middle and On top (`Spots.distanceFor`: where the subject's top or middle
  stands at that height, level ground; the higher, the closer; 20 m to 20 km, and too high for the subject says so).
  On the horizon or behind you the height says nothing about the distance: the usual distance (the top 4° up).
  **Fixed** (Auto / Fixed) sets the distance on a slider, and then the distance gives the height (the height slider
  gives way to a note). Exactly one of the two drives the other.
- Sun height is one value (0° to 40°), not a range: 3.24.0's range was used by its middle only, which read as an odd
  "11.1° up" on the answer. An old 3.24.0 "height" choice reads as On top.
- A route saved in 3.24.0 keeps its place (Find the spot's routes are written with a "+" since this step came, `Flow`).

## Decisions for 4.1.0 (2026-11-28)
Owner: "Is it possible to have 5 tabs in the main screen", then, of Settings or Me for the fifth, "Settings". Claude's calls
(not yet confirmed):
- **Five tabs** (`TabBar`): **Plan** (Home with its three tools and Continue; the icon is the store icon's three points on
  one line, `ic_plan`), **Now**, **Saved**, **People**, **Settings**. Icon over name; the one shown has a short accent line
  over its icon (Home's Sun / Moon underline) and its name in bold; the rest muted. It replaces 4.0's three-key dock.
- **Now left Home's cards** for its tab (Home has the three tools again). Its tab is described "Now, the light where you
  are": the Now screen has its own "Now" key (back to the time now).
- The bar shows on Home, Now, Saved, People and Settings, and steps aside inside a tool's steps, the viewfinder, search,
  the map look and the guides, so the map, the sheet and Back work as before. Saved, People and Settings open over Home
  (from Now, Home first), so Back from them is Home. The screens and Now's sheet leave room for the bar
  (`MainActivity.navBottom`), and the bar over what happened (`say`) sits above it.

## Decisions for 6.59.0 (2027-01-01)
Owner: "I want a button to show all alignment as multiple instances, and all paths of moon and sun through the year as a way to see if it
ever come on that path". Claude's calls (not yet confirmed):
- **Year** (a key in the viewfinder's top bar, beside ⋯; `ic_year`, three arcs over a horizon; lit in the accent while on): the coming year at
  once over the picture (`FrameView.setYear`, worked out off the main thread in `FrameScreen.refreshYear`).
  - **Every time it lines up** as a small disc in the body's colour at its height on the line, with its day beside it where there is room
    ("Mar 10"); **a tap on a disc goes to that moment**. The bar says how many times and how high ("The sun lines up 42 times, 0° to 18° up this
    year. Tap a dot to go there."), or that it never does.
  - **The paths through the year**, faint under the day's own: the sun's on every seventh day, the moon's on every other day (the moon's
    path moves much more from day to day), from midnight today. Where none passes the subject, it never comes there.
  - Follows Sun / Moon / both as the rest of the picture does; with no subject (Now, Look freely) only the paths. Walking works it out again
    where you let go. Not kept: each viewfinder opens with it off.
- Not done: the same on the map (Now's and When's day paths).

## Decisions for 6.58.0 (2026-12-30)
Owner: "When selecting a mountain it assumed it was a tower, and when I changed it to peak, it assumed a different height, then it looked like
shit cuz it was above sea level from point of standing; fix that and make it possible to change type and change height separately and make it
assumed the right thing". Claude's calls (not yet confirmed):
- **Why a tower**: Wikipedia's "Mountain in …" had no class the kind was read from, and the pick fell to the building under the pin (a mast on the
  summit is a tower) or kept the last subject's kind. Now a type that says mountain, hill, peak, volcano or ridge, or a name like "Mount …", "Jabal …",
  "Monte …", is a **Peak** (`Places.kindOf`, `peakName`); a peak is never read from a building on its top. A tap on the map where nothing is built
  becomes a Peak when the land there stands 60 m or more over the land round it.
- **A peak's height is how far it stands over the land round it** (`Heights.prominence`: its top less the lower half of the ground 1.5 and 3 km out,
  one terrain request; the map's `ele` for the top when it gives one), said "How tall: 640 m over the land round it". The usual 300 m only when
  nothing can be read.
- **A peak's top stands on its summit** (`Heights.peakRise`): the terrain model at a peak's point is its top, so its height now hangs down from
  there to its foot. Before, the height was stood on top of the summit's ground, a mountain floating hundreds of metres up. Everywhere the
  subject is drawn or worked out: Your shot's picture, the viewfinder, Compose it yourself, When's hidden heights.
- **What it is and how tall are two controls**: on Your subject the What is it? dropdown with a **How tall** row under it; on How you want it two
  rows, **What it is** and **How tall**, each with its Change. The height key asks the height alone (a peak's: over the land round it, not above the
  sea). Changing what it is keeps a height you set or the map gave; only a usual height follows the kind. The height dialog keeps a typed height
  when the kind in it changes.

## Decisions for 6.57.0 (2026-12-26)
Owner, with Now on the tilted map, the sheet down: "make them even higher specially when minimised and my pin smaller, show minimal
timeseeker when map expanded and menu collapsed". Claude's calls (not yet confirmed):
- **The tilted paths stand as high as the map lets them** (`FrameMath.lift`, `liftFor`, set by `MainActivity.dayRoom` each frame): from 1.7
  times a true half ball when the map is short to 3.2 times with the sheet down; the circle shrinks only when even 1.7 does not fit.
- **Now's pin is about two thirds of its size** (the paths round it are the point there); every other step's pin is as before.
- **A slim time scale on Now's sheet while it is down** (`nowSeek`, `TimeRuler.MINI` on its own dark strip, as the viewfinder's walking
  one): drag it for the time, as the day chart; pulled up to half, the chart is the time and the scale goes. Not on a wide window.
- Not seen on a phone's 3D map (the screen tests run the flat map).

## Decisions for 6.56.0 (2026-12-26)
Owner: "I want terrain shadows". Claude's calls (not yet confirmed):
- **Hills and mountains shade the map** (`Terrain.java`, `GeoMap.setTerrain`, `MainActivity.updateTerrain`) at the time the map shows, on the flat map
  and the tilted one, from zoom 9: Now and the Day chart (they move with the time), When, Where to stand (the picked run's soonest day), Where I'll stand,
  Your shot. The sun's while it is up, else the moon's, fainter. The same **Shadows** switch in Settings.
- **The heights are the Terrain Tiles on AWS** (Mapzen: free, no key, about 20 to 30 m fine), kept in the cache folder (60 MB at most); about 12 small
  pictures, roughly 1 MB, for a new place. Sent: the part of the map in sight. The credit line adds "Terrain: Mapzen" while it shades; the full credits
  are in Settings, Shadows' ?.
- **The shade is worked out on the phone**: every spot of a 256 grid follows the ground towards the body as far as 60 km, the earth's curve
  taken off. While the time is dragged a coarse one is drawn, the full one when it rests. Rises under 12 m and patches under 60,000 m² are roofs in the
  data and left out; the sea is level.
- **Now says when the hills hide the sun**: "Sun behind the hills until 8:54 AM", or, in the hour and a half before, "Sun 12° up · behind the hills from
  4:12 PM", in place of the light on that line (one line, so the chart does not move under the finger).
- With both bodies on Now, the buildings' shadows too are the sun's while it is up (they followed the body chosen last).
- Not done: the viewfinder's ground stays flat (no hills drawn, so none of their shadows); When still reads its hills from Open-Meteo. The 3D
  map's layer has not been seen on a phone (`TerrainLiveTest`, needs `TERRAIN_LIVE`, draws the flat map over Zermatt).

## Decisions for 6.55.0 (2026-12-25)
Owner, with Now on the tilted map (the arcs circled, drawn much taller): "I want the 3d arcs to be higher". Claude's calls (not yet confirmed):
- **The tilted sky stands 1.7 times as high as a true half ball** (`FrameMath.LIFT`, `standUp`): the sun 34° up stood under half the
  horizon's radius over its ground, read as flat. The horizon on the ground, the bearings and the flat map are as before; the line down to
  the ground and the walls follow. The map gives the taller paths their room (`domeTop`: more above the pin), so on a short map they are a
  little narrower. Not seen on a phone (the screen tests run the flat map).

## Decisions for 6.54.0 (2026-12-25)
Owner, with the empty strip under the viewfinder's picture circled: "Next line up and previous should be within the same line, put the focal
length as a small button there". Claude's calls (not yet confirmed):
- **One row right under the picture** (`FrameScreen.timesRow`): ‹ Last time · the lens · Next time › (Lined up when the time is elsewhere). The lens is a
  small key ("35 mm · 1.5x"); a tap lists 14, 24, 35, 50, 72, 85, 120, 200 and 400 mm, each with its phone zoom, the one in use ticked (`pickLens`).
  A pinch still zooms. With no subject (Now, Look freely) the row holds the lens alone; the Camera layout keeps its lens scale and has no lens key.
- **The day row** is ▶ ▶▶ ‹ day › Now. **More choices went from the viewfinder** (nothing was left in it); the − + lens keys went with it.

## Decisions for 6.53.1 (2026-12-25)
Owner, with ▶, Next time, ‹ Last time and ▶▶ circled in four corners: "so messy". Claude's calls (not yet confirmed):
- **The time keys in two groups**: ▶ and ▶▶ together before the day in every viewfinder (▶▶ was under More choices for a shot), Next time
  (or Lined up) after it; **More choices is one row**: the lens on the left, ‹ Last time and Now together on the right (it was two rows, the
  right of the first left empty by 6.52.0).

## Decisions for 6.53.0 (2026-12-25)
Owner: "For the shot composer, since it is using the actual 3d building from the map, does it rotate the building automatically? And can I have the option
to rotate the building manually? But of course with the limitations for the time period set. Next I want a another feature to recalculate the shot based on
the photo I have taken, so it fetche location, time, orientation, etc to re engineer the shot". Claude's calls (not yet confirmed):
- **It does turn by itself**: you stand opposite the sun or moon, so each day and height shows another side.
- **Rotate** (Compose it yourself, a slider in the answer card): it runs over the sides the days chosen can give and no farther (`Turns`), and turning it changes
  the day and the spot with it. Red where the spot is on water or in a building. "As far as it turns in the next 6 weeks." with **Whole year** beside it.
- **From a photo** (the fifth row of the Shot planner's question): place, time, lens and direction come from the file.
  - **The sun or moon tapped in the photo gives the direction** (its place in the sky is known to a tenth of a degree); the phone's compass is used only without it,
    since many phones write none and it can be 10° off. With neither, the subject on the map gives it.
  - **The building that way is found by itself** (its top tapped in the photo helps); a tap on the map or the search puts it right. A height the map
    does not know is measured from the photo.
  - **Android takes a photo's place out** unless photos are allowed: asked once, with why. Refused, or a photo with no place: you put your spot on the map.
  - The photo never leaves the phone; its place is used for the map, the buildings and the time zone, as any spot is. Save keeps the photo with the shot.
- **Another day** is the main key of any shot more than 12 hours past (the picture still opens the viewfinder): the days the same picture comes back
  from the same spot in the coming year (`Reschedule.sameSpot`), or any of the next 60 days from another spot.
- **A composed shot's Lined up is where the body was put**, also well beside the subject (the time scale marked the moment right behind it).
- **Remind me for the moon again** (6.52's two keys had undone 6.46): with both bodies lit, the words, Save and Remind me are about the one last put in the
  picture by its key (`FrameScreen.aimed`).
- Not checked: a real phone's photo with its place, HEIC photos, the permission question.

## Decisions for 6.52.0 (2026-12-25)
Owner, with the viewfinder's Sun, Moon and "Sun and moon" keys circled: "what?". Claude's calls (not yet confirmed):
- **Two keys, not three** (`FrameScreen.toggle`): Sun and Moon at the foot are the only body keys. Each puts its body in the picture
  or takes it out, so both lit is both shown; the last one lit stays lit. Putting one in, or pressing the one shown alone, turns the
  picture to it (6.45). "Sun and moon" under More choices went (6.45 had left it there).

## Decisions for 6.51.0 (2026-12-25)
Owner, with Now on the tilted map: "What's the circle? Not the moon and sun curve, and if the 3d view is enabled will be clear to display the curve in
3d?" Claude's calls (not yet confirmed):
- **The circle says what it is**: "Horizon" written along it, with N, E, S, W on it (small words with a soft edge, no box; the word stands where no path rises
  or sets, and goes when the circle is under 60 dp). Now's ? says it in full.
- **On the tilted map the paths stand up** (`FrameMath.dome` with the tilt, `GeoMap.tilt`): the horizon lies on the ground, the sun's and the moon's
  paths rise over it with a faint wall down to the ground, and the body has a line straight down and a dashed one along the ground, the way it
  stands. It follows the tilt as two fingers make it; flat, it is the circle of 6.50. Dragging the body works on both (`onDome`).
- The 3D key puts the paths in the middle of their room again (tilted they need more above the pin, less below). On Now, When's Day chart and Where I'll stand.
- The tilted map's credit is two lines ("Buildings ©…" ran off the screen).

## Decisions for 6.50.0 (2026-12-25)
Owner, with Now in Madinah and the moon's path cut flat across the map: "Is this moon path normal? It looks weird". Claude's calls (not yet confirmed):
- **The day's paths on the map are the sky seen from above** (`FrameMath.dome`): a thin ring is the horizon, the pin is straight overhead, and
  the higher the body the nearer it is to the pin. Until now it was drawn at one distance whatever its height, so a body passing nearly overhead (the
  moon that night, 89° up; the sun there in summer) went from east to west in minutes and its path was a straight cut. The direction from you to
  the body is as before. On Now, When (no ring on All times) and Where I'll stand; the sun and the moon share the ring (this ends 4.10's and
  6.2's "the moon's inside").
- **Dragging the body follows its path**, by height too (`FrameMath.onDome`), not the bearing alone. High up it stands by the pin: it is drawn
  over the pin, and the nearer of the two takes the finger.
- Now's ? says what the ring is. "You" is no longer written over the pin there. "Rises at" is to the minute (it was up to 5 minutes late).

## Decisions for 6.49.0 (2026-12-24)
Owner, with the bar "You moved. The shot stays at 06:56…" lying on the subject while walking: "The popup locations is annoying". Claude's calls (not yet confirmed):
- **What is said takes the title's place** (`MainActivity.placeSnack`, `inTitle`, `titleSlot`), between Back and the keys, the title back when it goes: always in the
  viewfinder and Compose it yourself (this ends 6.32's bar at the top of the picture), and on the map's steps and Now when it fits the masthead. A long one, or a
  question with two keys, stands over the sheet as before; a page's stands over the tabs; on its side the map keeps 6.35's place.
- **Walking says nothing**: the band says how far from lined up the time is. A tap on the bar puts it away.
- Compose it yourself's Centre key stands left of Height and leaves no gap while it is not needed; the viewfinder's messages are shorter.

## Decisions for 6.48.0 (2026-12-24)
Owner: "When choosing to build the shot, the viewfinder for the composer doesn't show the 3D building but the general subject". Claude's calls (not yet confirmed):
- **Compose it yourself draws the subject's own building** and what stands round it, as the viewfinder does (`ComposeScreen.houses`; this ends 5.23's and 3.14's "not in
  Build the shot"; shadows stay out). They are seen from the spot the picture asks for, live while the distance, the sun or the day changes. Those round the
  subject are read once as it opens (`Buildings.fetchRound`), so its shape is there before the answer; those of the spot 0.7 s after the answer stands still
  (`Buildings.join`: each once). The plain shape stays where the viewfinder has it: nothing mapped there, a mapped height far from the subject's, no network, or Buildings off.
- **The buildings between you and the subject are glass** there, all of them one faint pane (each by itself still hid Big Ben and a Khobar tower, tried on the real map): you must see what you are placing. In the viewfinder it is solid, so the composer says it in the
  red line ("A building 40 m from you hides the lower half of the subject.", the same rules as Where to stand: not on a drone, not when ignored).
- **Where to stand's small picture** draws them too.

## Decisions for 6.47.0 (2026-12-24)
Owner: "When I open a saved shot I want the possibility to go back and edit all options including building the shot". Claude's calls (not yet
confirmed):
- **One Edit** (`MainActivity.editList`): a key on Your shot (before Remind me) and the first line of a timed shot's ⋯ in Saved, in a trip or not. It lists the steps:
  **Quick changes** (a trip's shot: the page Edit used to open), **How you want it**, **Compose it yourself**, **When**, **Your spot**, **Your subject**; a street has When,
  Your spot, The street and Compose it yourself; a shot between two subjects When and Your spot.
- **Each step opens set as the shot is** (`seedFind`, `ComposeScreen.seed`): the choices are read off the shot itself (its day, distance, the body's height and side,
  the lens and framing), not off what was last used, so a shot from the planner, a link or an old version opens right too. The days are the shot's trip's,
  else the coming year (Compose: six weeks, or the weeks round a far day). Compose it yourself and Where to stand open on the shot's own day, not the soonest.
- **Back from the step it opened puts everything back** (`backFromEdit`, `editHeld`: the shot, its choices, the lens). A change taken lands on Your shot, where Save asks
  **Replace it / New shot** (4.23) and Back asks to keep it (5.27). Edit again goes on from the change. The bar says "Edit" where the count was.
- A path started from the Shot planner now clears Compose it yourself's choices too (6.40 cleared How you want it's only).

## Decisions for 6.46.0 (2026-12-24)
Owner, with Now on the phone (a short map, the moon chosen, only an end of its path in sight): "Remind me for the moon, and do the open one. I can't see the
curve on map". Claude's calls (not yet confirmed):
- **Remind me is for the body looked at** (`MainActivity.looksAside`, `remindLook`): the moon shown in a sun shot's viewfinder, away from the line, and Remind
  me sets the moon's reminder at the time on screen. It is kept as a shot of its own (framed as it is seen, "The moon at 23:35: saved, with a
  reminder 30 minutes before."); the sun shot stays as it was. The ⋯ row says which ("For the moon at 23:35"). With the moon down nothing is kept: the bar
  says when it rises, with Go there. With the shot's own body shown it is for the shot, at its lined-up moment (6.44).
- **The day's paths fit the map in sight** (`dayRoom`, `centreDay`): they were 104 dp round a point in the middle of the map view, whose top lies under the
  masthead, so on Now the sun's was wholly under the sheet. Now they take the room between the masthead and the credit, clear of the round keys, with where you are
  in its middle; at least 46 dp. The same on When's Day chart. A thicker line on a paler edge; no "You" beside the pin on a short map. A rise is said
  without its day ("rises at 8:09 AM"), which keeps the words on one line and the map taller.
- **The time scale says it can be tapped** ("Tap a time to go to it, or drag", under its hours) until a tap has been used, or six viewfinders.

## Decisions for 6.45.0 (2026-12-24)
Owner: "Do the open ones and make the moon easier to find, and make scrolling through time possible during moving through the map, minimal
scrolling bar". Claude's calls (not yet confirmed):
- **Sun and Moon stand either side of Save** at the foot of the viewfinder (AR, Sun, Save, Moon, Move), the shown one lit. **Pressing one turns
  the picture to it** when it is out of it (`FrameScreen.look`); the shot's framing is kept (`framed`) and comes back with its own body,
  the lined-up moment, Save or Remind me. Time passing still never moves the picture (owner, 6.4): only a press does. **Below the horizon**
  nothing turns: the bar says when and where it rises, with **Go there**. The words at the picture's edge ("Moon, 92° left") are a key too.
  Both at once is the one choice left under More choices (**Sun and moon**). Now has the two keys as well, both lit.
- **The subject has a chip too** when the picture is turned away from it ("← Big Ben"), and a tap on it comes back.
- **A tap on the time scale goes to the time under it**, or to the moment whose name or tick is there (`TimeRuler.goTo`): the open item was that
  nearly every tester dragged it the other way first. A drag is as before, with no snapping (owner, 6.32).
- **The time while walking**: one slim line over the small map and the stick (`TimeRuler.MINI`: the light, the hours, a tick where it lines up);
  the band says the time. On a phone on its side the scale under the picture stays, so there is no second one.
- **A bug of 6.44.0**: "Lined up" still went to tomorrow's moment when the time had been *played* past midnight (only a jump was tested).
- A tap on the picture stops the play. A look at the other body says "Moon lines up in 9 h", not "9 h before lined up".
- Where to stand: **Sooner spots are on water** (or inside a building, behind a building) in place of "The soonest with a spot outdoors", which
  all three testers asked about; its foot says "Dots: spots for other days. Pull up to list them."

## Decisions for 6.44.0 (2026-12-24)
Owner: "Do the open ones and simplify the viewfinder, and why i cant see scores for 'How hard each screen was'". Claude's calls (not yet
confirmed); the measurements are in `docs/viewfinder-review-2026-12-24.md`:
- **The viewfinder is three layers** (see `FrameScreen.java` above): what every shot needs is on the screen, the lens and which body under **More
  choices**, what is done once under **⋯**. This moves 6.2's five keys at the foot (Turn and Both left it) and 5.14's cycling body key
  (three keys side by side now). The subject's name is the title; "Subject · 330 m tall" under it is its own name; of the light strip only
  Golden is named.
- **Play and the next time stay beside the day.** The first build hid them under More choices, and both testers spent most of their
  commands looking: measured worse than 6.43.0, so they came back, with no row more: ▶ before the day, one key after it.
- **Remind me is about the shot** (`checkedMoment`): after a look at the moon at 11:35 PM it had saved "Sunset behind Big Ben" at 11:35 PM. It now
  goes back to the lined-up moment, sets the reminder there and says so. (Asking which time, as Save does, was built first: both testers who
  met the question had meant neither.) **A look at the other body leaves the shot's own** unless that body is lined up then (narrows 6.22).
- **Lined up goes back to the moment you came from** (`homeHit`), not the nearest one (play into the next day, and tomorrow's was nearer); a day
  picked by hand has its own.
- **The day arrows keep a lined-up moment lined up**: the next day's own (3:38), not the same clock time (3:37).
- **The reason beside Android's question** (`why`): said in the bar as Android asks; still one question (6.43).
- **The lens in the words of a phone's camera first**: "Zoom: 1.3x on a phone, 32 mm on a camera."
- **Search**: it counts its seconds; when Wikipedia refuses and no answer is in the phone's own country, that country is asked for by itself
  (`Places.homeIso`): "Big Ben" was five peaks in Australia.
- **A plan's or trip's card above 6° says its height**, "Sun 9° up" (`Fmt.sideCard`), not "Sun" alone beside "Sunrise" and "Sunset".
- **Where to stand's foot says "Each dot is another day. Pull up for all."**
- **The tracker's screen scores** ("How hard each screen was") were not filled in from 6.37.0 on: an omission. Testers now score each screen; a
  release with none takes the score of the task done on that screen, and says so.

## Decisions for 6.43.0 (2026-12-24)
Owner: "Do the open ones and reduce confusion, and full test for difficulty scoring and confusion". Claude's calls (not yet confirmed):
- **A trip's shots show under it in Saved, All shots, until folded** (`trips_folded`): 6.30 folded them; every blind run since looked for a shot
  it had just saved and saw one row with a chevron.
- **Remind me asks one question, Android's own** (6.16's dialog before it went), and says no clock time: "Reminder set, 30 minutes before the
  shot." ("8:47 AM there (7:47 AM your time)" was two times to hold in mind).
- **The Sun / Moon key left the answers** (When, Where to stand, What to look at): a sun beside the house on a sun was pressed for it by
  mistake. It stays where the body is a choice (How you want it, Compose it yourself, Now); on an answer it is in the three dots
  (`Flow.bodyInMore`).
- **When's head is Where to stand's**: the day and the time large, what it is, then "Soonest it lines up · in 69 days". The day was in small
  grey words over the clock time (3.8, 3.9), and "lines up" was never said. Readout and Almanac keep their own.
- **Less said**: Claude's retelling of your words over Where to stand; a building that hides under a third of the subject while its top is
  clear (`Buildings.coverTold`; a spot's checks still count it); the clouds' percentages ("Low clouds: the sun may be hidden · 9 °C": a bare
  "9°" beside "4° up" read as a height).
- **Claude's thinking time was measured, and kept** (`ClaudeLiveTest`, needs `CLAUDE_LIVE`): a trip at low effort took 22 s, not 47, and kept 3
  shots, not 6; a shot's words 3 s, not 5, but the full moon "over" a bridge came on the horizon, not on top.
- **From the first blind round on it** (`docs/first-use-review-2026-12-24.md`):
  - **A plan and its saved trip say the same times** (two runs: an hour apart): when a city's zone cannot be asked, its country's is used, if the
    country keeps one time (`Zones.ofCountry`, Android's own table); else the phone's, said.
  - **A moon shot in the viewfinder says only moon words**: how lit it is, not "Golden hour"; "Moon rises", not "Sun rises".
  - **The Saved tab opens on All shots, always** (it kept the last tab: a shot just saved was "not there" under Trips). This replaces 6.40's
    "opens on the tab the last shot was kept in" for the tab itself; Save the trip still opens the trip's book.
  - **A street's answer says what to do first**: "Look west down Oxford Street"; and why it waits is said over the list of times, not under
    the answer: "Not sooner: today the sun sets 49° left of the street's end." (three wordings beside "Sunset at its end" read as a contradiction) ("too far south of this street" was asked about by every run on 6.42).
  - **A link's shot says whose it is** ("A shot sent to you"); a body beside its subject is said by degrees left or right of it, not "off the line".
  - **When Claude is refused** the words fit an app user ("Claude is busy.", "Make an account in Settings, or try again tomorrow."), not a key's owner
    ("the account is out of credit").
  - **From the scoring round**: a spot on land is looked for through the whole year (it stopped after 24 days: a full moon over the Thames ended on
    water), "Looking for one on land…" is said meanwhile, and each day passed over says why on its row; the viewfinder's **Saved** is a
    filled bookmark with no disc (three testers took the lit key for one to press); Send to someone says **where to stand** in its words; Wikipedia is
    asked twice ("Big Ben" was a list of Australian peaks when it did not answer once); the lit Saved tab, pressed, goes to All shots;
    a person's **Ask to be friends** is in the ⋯ in words, not an icon beside Follow; People's list is titled **Friends and followers**.
  - "A moon shot, from your words." (6.38) went: with the Sun / Moon key gone there is nothing that turned by itself. A building in the
    viewfinder says **Move steps you past it**. A shot's ⋯ in Saved has **Send to someone**. Rows say the shot's name alone (6.41.1's ", moon" was cut).

## Decisions for 6.42.0 (2026-12-23)
Owner: "Do the open ones and reduce confusion" (what the runs on 6.41.0 left open). Each was measured or looked up before it was changed;
three of them were the test's own (`docs/first-use-review-2026-12-23.md`). Claude's calls (not yet confirmed):
- **The plan's wait is about a minute, not three to four**: the driver's `wait 90` took 20 s and was added up as 90. Claude answers in
  about 40 s; the app's own half (the places, the ground, the buildings, the forecast) is about 15 s, since what the sums need is read while the
  places are still looked up (`Planner.readAhead`; one search a second stays). `PlannerLiveTest` times it. The screen has **one count
  for the whole wait** ("Usually 1 to 2 minutes · 0:48 so far"); it started again at every step.
- **A plan prefers a spot that shows most of the subject** (`Sight.open`, `OPEN_SHARE`): "on top" asked only that the top was clear, so a
  house at the kerb hid two thirds of the Eiffel Tower. Now a clearer place nearby is taken when there is one.
- **A building of guessed height "may hide"** the subject; its height and "(its height is a guess)" went.
- **A street says why it has to wait** (`Street.outOfReach`): "Before then the sun sets too far south of this street." The season comes before
  the buildings. The two ways are **Looking west · sunset** and **Looking east · sunrise**.
- **Remind me 30 minutes before each shot is ticked only when the phone allows notifications**; pressing it asks Android, and Save the trip
  asks nothing. This changes 6.40's "a saved trip's reminders on by default" on a phone not asked yet. The bar's No reminders
  went: it took off every other trip's reminders too.
- **A saved shot keeps its lens** (`Trip.Line.lens`): a plan's card said 0.6x and the viewfinder opened at the last lens used.
- **A bug fixed**: saving Describe it's shot between two subjects, or of the sun and moon together, lost the other subject and body.
- **The lens said as what to set**: "Use 32 mm (1.3x on a phone)."; Claude's sentence of praise over a plan went.
- **Search** has a ✕ (Clear the words) and asks once more by itself before it says there is no answer; a new shot's place is asked again
  after 5 and 15 seconds, so it does not stay under "Place not named yet".
- "Moon going up behind Tower Bridge" (was "Going up, behind Tower Bridge"); on a shared page a long run says only its own end.
- **After two blind runs on it** (54 and 48; 6.41.0 averaged the same 51): the viewfinder's Save reads **Saved** on a saved shot; the Trip planner
  asks the city's time zone twice; a spot that reads as land with water round it is read again on a closer map (`Ground.CLOSE`: of 70 such
  spots on four rivers 18 were water; `GroundLiveTest`, needs `GROUND_LIVE`).

## Decisions for 6.41.1 (2026-12-23)
Owner: "Run Ali again on 6.41.0 and compare". Three blind runs of the eight tasks (58, 51, 43; 6.40.0 averaged 53) and the first of sharing
(`docs/first-use-review-2026-12-23.md`). Claude's calls (not yet confirmed):
- **Shots that come from elsewhere are in their place's time**: `Trip.askZones` asks the time zone of every saved shot whose place is not known
  (a link, a file, the account), and a short link brings its zones along (server 0.12). The trip's days follow.
- **A name two shots share says which it is** in Saved's rows: "Eiffel Tower, moon", "Eiffel Tower, sunset".
- A landmark's other name in brackets is left out ("Big Ben (Elizabeth Tower)"); a soonest that works once says "Only this day".
- `AliDriver` has `open LINK`, to test links.

## Decisions for 6.41.0 (2026-12-23)
Owner: "Do what it takes to reduce complexity, ensure consistency, review descriptions to ensure clarity, u can assign agents as u see
fit". Three audits (every screen's picture, every path and guide against the code, every word of People and the web pages), then the fixes.
Claude's calls (not yet confirmed):
- **One way to say a shot**: Where to stand, Your shot and the trip's card use the same two lines ("Distance 410 m · Sun 4° up" / "Sunset behind
  Big Ben"). Heights are whole degrees everywhere but the viewfinder; the light's names have one spelling; "Low sun" went from When's list
  (each row names its light, a run too when its days share it).
- **One row for what is folded** (`Ui.moreRow`): More choices, on When, How you want it, Compose it yourself and the edit page. Open, it no longer
  repeats what is set.
- **One shape of menu**: every ⋯, the hold menu and the share lists are the app's own list with icons (`PickSheet`); no system popups. Compose it
  yourself's Turn and Help moved behind ⋯, as in the viewfinder.
- **The same key does the same thing**: Send to someone in the viewfinder sends the link that opens the shot (it sent a map address and
  numbers); The days end on Open the viewfinder and Save, as Where to stand (was Next); a saved shot has one ⋯ menu in Shots and in the
  trip's book; "Behind you" for a street is in More choices, never in ⋯.
- **Less said twice**: How you want it's More choices lost four notes (their words are in each ?) and the height card on Horizon; Where to stand's
  choice row no longer repeats the answer's distance; the bar that asks for a tap goes once the map is tapped; Save on Your shot offers
  only Undo; the plan's second Save shows from three shots; "Changing <trip>." went.
- **Settings has two cards fewer**: Count buildings and Weather are rows of Map; Map look is one row that opens the thumbnails; every
  switch is On / Off; the ? texts are shorter. Remove the key no longer turns City covers off.
- **The account's form is one** (`AccountFields`, on `AccountSheet`): in Settings, on Publish, on a like. It has the optional email, with "Without
  it, a lost password cannot be reset." in place of a second dialog (the newest form had no email at all), and Forgot password.
- **The guides were checked against the app** line by line; seven said something untrue (Every mode ends here, tick your cameras,
  Distance in Settings, a double tap points at the sun…). The Shot planner's own guide left Settings' list (Which mode? says it).
  The street's tour rings the key that is there when a street only works the other way.
- **People**: a page has one header (Back and its name); a guide's shot card is the trip's card; covers and rows lead with the time; the server
  says who sees a guide and why one is hidden in the app's own words (redeploy the server for those).
- **Shared links** (owner: "The sharable links were shit"): the shot was after a # in the address, so every chat showed the same picture
  and "A shot from SunWhere", with 150 letters of code. Now a short address with that shot's own name, time, day and picture; a
  whole trip goes in one link too (Trip, Share, Send to someone; the other phone is offered Save the trip). The words are the shot's:
  "Sunset behind Big Ben", the day and time, the link. A shot from a link opens at once, unsaved (it asked to save it unseen).
  This changes 6.40's "the server never sees a shared shot": the server keeps it (where you stand and the time) under its address
  until nobody has opened it for 400 days. Both phones need 6.41 for the short ones.
- **Shared pictures** ("the sharable cards were also shit"): half a photo beside half a page of paper, words cut off, one tower for every
  place. Now a poster of that very shot, seen before it is sent. Known by name: the Eiffel Tower, Big Ben, bridges, mosques, churches,
  lighthouses, pyramids, arches, castles, windmills; else a landmark's outline from its city's cover, else its kind. A trip's picture
  lists its shots by day and time. The words sent with a picture hold no link (a post is public; a link says where you stand).
- A range of days that ended at midnight lost its last day ("Dec 28 to 29" for three days): fixed in `Fmt.range`.
- Kept: the four pictures, Replace it / New shot, People's pages switch, Debug the plan (now a quiet row), the tours, the three designs, the two
  viewfinder layouts.

## Decisions for 6.40.0 and the server 0.11 (2026-12-22)
Owner: "Assign as many agents as u want, to fully audit the ui/ux and process flows, to enhance the app, reduce complexity and
confusion, and enhance the social aspect, and enhance the server in terms of looks and functionality, make decisions on my behalf
then summarise them for me; for review runs make multiple". Five audits (flows, looks and words, social, server, web pages), four
builders, two code reviews, nine blind first-use runs (`docs/first-use-review-2026-12-22.md`). Claude's calls, made on the
owner's word and open to change:
- **Six presses from Home to a saved shot** (was nine; a street five, was eight; `ToolsTest.sixPressesToASavedShot`):
  - **A path opens on its search**; "Tap the map instead" is its other way. A place whose height is known goes straight to How you
    want it (its height in a row there, with Change). A street by name goes straight to When.
  - **A street has Looking west / Looking east** in place of the ends of a line and Turn round: both ways are worked out, and the
    app never turns you by itself.
  - **On How you want it the picture you tap is the answer**: it goes on to Where to stand. Light and Days are above the pictures.
  - **Where to stand is the last step**: Open the viewfinder, Save. No Next, no fourth page to confirm. When has Save too.
  - **Save becomes Done**, which leaves the path (Close went); the bar after Save offers Remind me and Undo. Your shot's row is
    Remind me, Directions, Share.
- **A new shot starts clean**: days, lens, heights, sky and drone of the last one (Describe it's too) no longer leak into it; the shot
  in progress is put aside until the new one has its first point, so looking at a path loses nothing.
- **Less on each screen**: one More choices row on When; the location asked for only when a step needs it; a path's book goes once a
  shot was saved that way; How it works and Take the tour leave Home once a tour has ended (they stay in Settings); the viewfinder's
  top bar is Back, Remind me, Share and ⋯; no scale on the map; Settings has fewer ? and one Guides and tours row.
- **Saved**: tabs **Shots** and **Trips**; an open trip lists its days with shots, then "N free days"; files behind ⋯. It opens on
  the tab the last shot was kept in (three blind runs looked for a shot under Trips). A shot is named by its subject alone.
- **The Trip planner**: This weekend is two days, the other first days keep the number of days you set (two runs asked for 3 and got
  7); "Often 1 to 4 minutes" (was About a minute); the plan's note is one line, the rest a tap away.
- **People**:
  - **Publish is a page**: your photo, your words, who sees it, the account made in place. Your own guide has **Edit or take down**
    (a tester could not take one down in 24 steps); a shot opened from your own guide is your saved shot, never a second copy.
  - **How did it come out?** two hours after a shot with a reminder or in a trip: one quiet notification, at most one a day.
  - **I shot this**: your photo on someone else's guide, so a guide gathers the photos of everyone who stood there.
  - **The bookmark** keeps a guide in Saved (Guides you saved); the app says the evening before when its light is back near you or on
    a trip of yours; **Plan it as a trip** puts it on your own days.
  - **One strip** over the feed: light on your trip, near you, or a landmark near you nobody has published yet.
  - Signed out, Explore is the real one, and an account is asked for only when something needs it. Search finds people, cities and
    guides. Comments have ⋯ (Reply, Report, Block, Take it down).
  - **Notifications** are quiet and few, each with its own switch in Settings, **People**; likes and comments only after you allow them.
  - **Never sent**: your location. Near you is worked out on the phone; Wikipedia is asked for landmarks in a square of 11 km.
  - **Privacy**: a photo taken off a shot comes off its guide too, and the app says so only once it is; a photo added later goes up
    only when you say so (Add them); a web page's link gives the exact spot only when the author agreed.
- **Describe it says why it failed under the words**, in red, until the next try (a bar went before it was read); **a bridge** is never
  a house by the height mapped under its middle (Tower Bridge was 9 m): the usual 30 m, with Change.
- **Settings opens with Account** (a card of its own; a run scrolled past five cards for it under Sharing online), then the rest;
  **People** holds the notifications, People's pages and the server address.
- **The server 0.11** (`server/README.md`):
  - **Claude has a budget**: $10 a day at most (`CLAUDE_USD_PER_DAY`), half of it for one person and 40% for everyone
    without an account together; only the app's own model and settings are taken (`CLAUDE_MODELS`: add a new model there before an app that uses it goes out).
  - **Accounts**: a session per phone (list, sign out one, or all others), change the password, a reset code that really ends after 30
    minutes (it was about 20 days), ten wrong passwords close that account's sign-in to that
    network for an hour (never to its owner elsewhere).
  - **Pictures** are checked, cleaned and limited to 200 MB an account; the database and pictures are backed up daily.
  - **Reports** hide something only from accounts over a week old and from three networks; `/admin` is a tool: To do, Guides, People,
    Comments, Numbers, Server, with Undo.
  - **The web pages are redesigned** as a printed city guide: home, city, guide, person, a shared shot, the report form. A guide says
    where to stand and when, with Directions, a calendar file and Open in SunWhere; exact spots only when the author agreed.
  - **Links open the app** without asking which (`/.well-known/assetlinks.json` names the release's certificate; `autoVerify`).
- **Kept as they were**: a saved trip's reminders on by default; no moon shot from midnight to 5 unless nothing else works; Home's Sun /
  Moon; a shared shot's link carries the whole shot in itself (long, but the server never sees it).
- Not checked: a real phone (app links, notifications, the photo picker, the 3D map without its scale), the Docker image, the live
  Fly settings. Five blind runs of the eight shot tasks: 50 to 56, 53 on average (58 to 67 for 6.35 to 6.39). The deploy on Fly still waits for the repository secret `FLY_API_TOKEN`.


## Decisions for 6.39.0 (2026-12-21)
Owner: "Continue reducing the complexity, difficulty, and confusion, do two rounds". The wording was mostly done in 6.35 to 6.38, so
these are structural: fewer steps, one way to say a thing, nothing that cannot be pressed. Each round ended in a blind run of Ali
(`docs/first-use-review-2026-12-20.md`). Claude's calls (not yet confirmed):
- **A street picked by its name puts both its ends on the map** (`Street.ends`: the straight run of the map's own line, Nominatim's
  `polygon_geojson`, through the place picked; `Places.shapes`, `Place.stretches`; `MainActivity.streetEnds`): A street goes straight
  to Where you stand, "You look down Oxford Street", you at the east end looking west, with **Turn round** (the other end) beside
  Next. A tap or a drag still places a point by hand; a street with no line in the map, as before. The step is called **The street**
  (was The far end), its question "Which street?".
- **Describe it reads a street** ("the sun down Oxford Street"; `OneShot.STREET`): A street's When, both ends set.
- **A point step with no point has two keys**, Search a place and Tap the map, in place of a dimmed Next and a key that opened a list
  of the same two; the bar's own search row waits until the point is set. The map key's rows show once there is a line (Your
  subject said "Big Ben" four times).
- **The Shot planner's question starts with Describe it as a box** (a tap opens it with the keyboard up), then "Or step by step".
- **Home keeps its Sun / Moon** (`home_moon`, `homeBody`, `shotBody`): a moon shot opened from Saved, or read by Describe it, turned
  Home to the moon; Continue goes on with its own shot's body unless Home's switch was pressed since. A bug with it: Describe it's
  moon shot kept the sun's orange.
- **Where to stand** says "works every day to Dec 31" (was "10 days in a row"); "Moved 22 m along the line" is no longer said (nobody had
  seen the spot before).
- **How you want it's summary is a sentence** while More choices is folded ("Sunset: the sun just above the top of Big Ben."); the
  degrees and distances come with More choices, or when nothing works.
- **The Trip planner's form is the city, the days and your words**; cameras, sun or moon, on foot or drone and your plans fold under
  **Camera, light and plans**, which says what they are. A plan's card keeps its time, name, answer and why, with Edit and Remove;
  Sunset / Sunrise, Another day and Height are Edit's (a street's card, with no Edit, keeps them); the height is said on the card
  only when Claude guessed it.
- **Remind me 30 minutes before each shot** is a tick under Save the trip (on by default, kept): 5.0 set the reminders and said so
  only after.
- **No moon shot in the small hours** (midnight to 5) in a plan when another time works, and never before the first morning
  (`Planner.smallHours`).
- **The map's labels go one way until they are free** and keep off the dots drawn after them ("Sun 5:53 AM" lay under the far end's
  dot); the viewfinder writes the subject's name over the buildings in front of it, and its band drops the compass word (it cut the
  distance).
- **Smaller**: Now says "Moon high in the south-west, 60° up"; Share starts with "Send to someone (a link)", the file last; Saved's
  rows keep their time whole, its caption went and City covers sits under the shots; the viewfinder's bell says Reminder set.
- **Round 2** (Ali's first run: the sum 58; five Backs home from When, "two dates", a cut line about a building, a share list of
  five long names):
  - **The masthead's disc is Home** (`homeKey`, `ic_home`): a house on it on every step (Now has the tabs); ⋯'s Home stays.
  - **When's Sun height folds under a row** that says what it is ("Any height"); open while a range is set. The slider and its notes
    stood between the answer and the other times. The head says "A building hides the sooner times." (or Higher ground); which
    building, and how high, is under Sun height. "Line: …" and "To move a point…" went from its foot.
  - **Share is the app's own list** (`PickSheet` with lines and icons), on Your shot and in the viewfinder: Send to someone (a link that
    opens this shot), Share as a picture, Publish online ("Needs an account" without one), Send as a file. It was the phone's
    plain box; Ali's driver pressed its middle row, which was Publish online.
  - **Where to stand's head names one day**: why a sooner one was passed over is on that day's own row in the list (6.25's red
    words), not a second date in the head (this replaces 6.25's and 6.38's head line).
- **From round 2's run** (the sum 59; the street again, and "Jan 23" over a list that starts Dec 23):
  - **A street picked from its Wikipedia article** has no line, so both ends were left to Ali, who stood on Regent Street: the map
    is asked for the line after the pick (`Places.streetLine`, `isStreet`; `MainActivity.askStreetLine`) and the ends are set
    unless a point was placed meanwhile. A street's search lists streets of that name first (`Places.streetsFirst`).
  - **A later day picked for you says what it is**: "First day with a spot on land: Saturday, Jan 23" (or a clear view, a spot
    outdoors); the sooner row says "Soonest, but on water" right under its date.
  - "A moon shot, from your words." is only the step's note (the bar over it said it again).
  - **Android's notification question comes straight after Save the trip** (6.16's bar with Allow asked first, then Android again):
    the tick under the key gave the reason. The bar keeps No reminders.
- **A crash fixed**: Where I'll stand's Save at a wrong moment asks "Save it anyway"; a sheet rebuilt under that question dropped
  the view being saved, and the answer stopped the app (`saveAsked` keeps the points asked about). Found by a test under load.


## Decisions for 6.38.0 (2026-12-21)
Owner: "Do the open ones and reduce confusion. Do 3 rounds, then release" (the open items of Ali's 6.37.0 run,
`docs/first-use-review-2026-12-20.md`). Three rounds of fixes, each followed by a blind run of Ali. Claude's calls (not yet
confirmed):
- **A building part that floats hides only what it covers** (`Buildings.B.base`, `floats`, read from the tile's
  `render_min_height`): the London Eye is mapped as about 60 parts (its rim and capsules, 131 m to 136 m up), each read as a
  wall from the ground, so it "hid" Big Ben's sunset. A floating part is left out of the land's horizon; it hides the subject
  only where its band covers it; the viewfinder draws it from its base; its shadow starts where its foot's would fall
  (`Shadows.part`).
- **A building in the way says what to do**: "Stand nearer than 240 m, in front of it (Distance in More choices), or pick
  other days." when there is room in front of it, else "Pick other days or stand farther away." (`coverAdvice`).
- **Where to stand's messages wait for it** (`sayOnSpots`): "Moved 90 m along the line to a clear spot" was said while the
  step before showed and then lost; it is kept and said when Where to stand shows. Its head no longer says the water twice.
  "Only Dec 23" reads "One day only: Dec 23".
- **Describe it says when it changed the body**: "A moon shot, from your words." (or sun) with what else it moved, said on
  Where to stand.
- **Search knows the phone's country** (`Places.home`, from the network, the SIM or the phone's region): with nothing near the
  map, a place in that country comes first ("Big Ben" gave Big Ben, Ohio first on a fresh install).
- **A street's later answer says why**: when the soonest is more than two weeks away because sooner times are hidden, the
  head says "Sooner times are hidden: a building 680 m this way…".
- **The Saved tab, pressed while a trip's book is open, closes the book** onto the shelf (Ali pressed it to go back).
- **Words**: the viewfinder's band says "Distance 1.0 km" alone (the way you stand from the subject went: it was cut); its day
  row says "Mon, Dec 22"; Now says "Sun down · rises tomorrow at 8:09 AM"; Share's Publish online reads "you choose who sees
  it"; a plan card says where the body sits in a sentence ("The sun just above its top · 1x zoom"); the phone's own camera says
  "2.4x zoom" (was "2.4x on My phone").
- **The day chart names its light** on its strip (Night, Twilight, Golden, Day, where each fits).
- **The map's labels never cover each other**: a label that would lie over one already drawn steps under it, else over it
  ("Sun 6:45 AM" lay over the far end's name).
- **Going Home**: the third Back in a row within four seconds inside a path says, once, "Going Home? It is also under ⋯ on
  every step." with Home.
- **A street picked in the search keeps its name** for the far end (`setRoad`): the map named the point Regent Street (a
  junction on Oxford Street), and When said "You are on Great Marlborough Street, not Regent Street".
- **"It lines up the other way" says it plainly**: "From here the sun is never at the far end. It can be behind you: Show
  Behind you finds when." ("Never at Oxford Street" read as never on Oxford Street.)
- **How you want it's summary names the side of the day first** ("Sunset · on the horizon behind the subject · Distance …"):
  Sunset behind read as no sunset at all.
- **Where to stand**: "Lines up on one day: Saturday, Jan 23" (was One day only); "The spot for the soonest, Dec 23 · 6:06
  AM, is on water: this is the first day with a spot you can stand at."
- **Describe it's ✕ keeps its place while empty** (Find it moved from under the finger as it came).
- **The Trip planner's first day opens a list**: Tomorrow, This weekend, Next week, In two weeks (each with its day), then
  Pick a date…. Its note for ideas widened says their cards say where to stand.
- **AliDriver reopens the app after Back closes it on Home**: Robolectric kept the closed screen, so every later Back read "the
  app closed" and Now's location was dropped (the app does nothing for a closing screen). Ali's two worst round-2 findings
  were this, not the app.
- **A pin moves only when dragged** (past the phone's touch slop): a tap beside the far end on "Where will you stand?" moved
  the far end (a finger landing on a pin was the pin's, and the smallest move took it). A tap on a pin now places the step's
  point, as a tap anywhere else.
- **"A moon shot, from your words." stays on Where to stand** as a note while that body is shown (Ali waited, and the bar
  had gone).
- **When's soonest line is short** ("Soonest · Sat, Apr 10"): the full weekday ran into the Viewfinder key. A label on the map
  keeps off the subject's dot as well as off other labels.
- Kept as designed: saving a trip sets its reminders (5.0, with No reminders in the bar).

## Decisions for 6.37.0 (2026-12-21)
Owner: "Do the open ones and reduce confusion" (the open items of Ali's 6.36.0 run, `docs/first-use-review-2026-12-20.md`).
Claude's calls (not yet confirmed):
- **Describe it's field has a ✕** (Clear the words) while it holds words: retyped words were added to the old ones.
- **Where to stand's Change opens How you want it** also when the step came from Describe it (`Flow.reachBack`: the branch
  now comes in at How you want it, its choices as Claude read them); Back from there is Describe it, the words kept. It went
  back to the words before (6.3's Back table), and Ali wanted the choices. The bar left from Describe it is put away, since
  How you want it opens full and the bar lay over its head.
- **One street, one search row** (`Places.merge`, `Place.road`, `parts`): the map's stretches of a street with one name within
  4 km are one row, named "Street" (Nominatim's "Primary", "Trunk" said nothing). A street of the same name in another city
  stays its own row.
- **A street says when you stand on another street** (`offStreet`, `Places.road`: Nominatim's reverse at street zoom, once per
  ~11 m, only with a network): on Where you stand and When, in red, "You are on Bayswater Road, not Oxford Street. Stand on
  Oxford Street, looking down it." Two spellings of one street ("Oxford St") count as one; nothing is said within 120 m.
- **The viewfinder's words for the body and for you** ("16° up · W · distance 169 m E" read as a contradiction): "16° up in
  the W · Distance 169 m · you stand E of it" (the band and the Camera layout's line).
- **A landmark's Commons photo is never an inside** (`Landmarks.indoors`: interior, room, salle, apartments, chandelier,
  ceiling, gallery, painting, statue, exhibit, stairs, detail, nave…): the Louvre's card showed a room of chandeliers. Not
  seen on the phone (Wikimedia still refuses this machine).
- **Heights in words**: a range from the horizon reads "Low · 0° to 6°", "Low to medium" ("On the horizon to low" read as two
  places).
- Left for the owner: night moon shots in a plan (two Paris moon shots after midnight).

## Decisions for 6.36.1 (2026-12-21)
Owner: "which version to include, then Run Ali again on 6.36.0 and compare, make the artifact possible to choose". Ali ran the
8 tasks blind on 6.36.0: sum 61 (6.35.0: 62), no crash (`docs/first-use-review-2026-12-20.md`, "Again on 6.36.0"). The
tracker "SunWhere Test Runs" has a Compare picker (any releases, kept on the device; Last two by default) and the eight tasks
of every computer run since 6.15. Claude's calls (not yet confirmed):
- **Describe it keeps a low sun asked** (`describeToFind`): when the words ask for a sunset or sunrise (heights up to 6°) and
  the lens cannot frame the subject a third of the picture that low, the distance is set farther (Fixed: Auto's nearest to
  1.5 km on foot) and the bar says "For a sunset you stand 940 m to 1.5 km away, so Big Ben is smaller than a third of the
  picture." 6.16's lifting of the heights stays for anything else. Those words are said again with the clear-spot or
  soonest-spot bar that comes a moment later (`withFindSaid`): it replaced them before.
- **A trip's shot is on its days by its place's calendar** (`Trip.onDays`, the count, the cover and the book): a 12:28 AM
  moon over Paris was left out of the book on a London phone.
- **Describe it's hint** is "Sunset behind Big Ben, any day this year".
- Not done (in the review): a clear key in Describe it's field, Change going to How you want it, a street's segments in the
  search, You off the street, the moon band's two compass words, night moon shots in a plan.

## Decisions for 6.36.0 (2026-12-20)
Owner: "Update the artifact used before, then do the open ones, and reduce confusion and complexity" (the tracker
"SunWhere Test Runs" has the 6.35.0 run, the computer's, as its fifth column; the open ones are in
`docs/first-use-review-2026-12-20.md`). Claude's calls (not yet confirmed):
- **Saved, Shots: one heading a city** (`Trip.render`): under it the city's trips (each a row that opens its book, its shots
  folded under it, as 6.30), then its shots of no trip under a small "Not in a trip". "In your trips" and "Shots by
  themselves" went: Ali found Paris in both. A trip with no city is headed by its name. This replaces 4.30's two lists.
- **A street's words when you stand by a building** (`MainActivity.nextToBuilding`: one within 30 m standing over 20° from
  your eye): "You stand right by a building (10 m away, 22 m tall) that hides the sun. Stand out on the street, with a clear
  view down it to the far end." (behind you: "where nothing tall is close behind you"), not a height of 63.8°. While every
  time is hidden the head says what hides it once: the note under the slider and the list's line no longer repeat it ("Every
  time it lines up here is hidden from where you stand (said above).").
- **Move along the street says the move**: "Step back 220 m along the street, away from the far end, and the sun clears the
  buildings: …" (or "Walk 60 m … towards the far end"), not "Standing 306 m from the far end (you are 86 m from it)".
- **A reminder names its subject** (`Trip.Line.remindWhere`): "Sun behind Eiffel Tower at 3:44 PM", not "Sun behind subject"
  (the Trip planner's, a trip's bell, Reschedule).
- Checked, not a bug: after the Paris trip every shot's reminder was set (the review's open question).
- Not done: the Louvre's photo (look on the phone); the Trip planner's four minutes (Claude through the server).

## Decisions for 6.35.1 (2026-12-20)
Owner: "I am most interested in difficulties, and to compare last Ali runs with today's version". Ali ran 6.35.0 blind, the
same 8 tasks as 6.15 to 6.17.1 (`docs/first-use-review-2026-12-20.md`): sum 62 (6.17.1: 59), no crash. Claude's calls (not
yet confirmed):
- **Where to stand's Save and Remind me keep the shot** (`spotThen`): they compared the step's place in the path with a step
  id, so since 6.23.2 they went to Your shot and kept nothing. `ToolsTest.findTheSpot` presses Save there.
- A street's "306 m to 306 m from the far end" says one distance.
- Not done (in the review): a street's words when your line crosses the buildings beside you; Saved's two homes for a
  city's shots.

## Decisions for 6.35.0 (2026-12-20)
Owner: "Do the not done" (6.34.0's four P2 items, `docs/tablet-landscape-audit-2026-12-20.md`). Claude's calls (not yet
confirmed):
- **Home's disc is 96 dp on a short window** (under 560 dp tall: a split screen; `HomeScreen.discDp`): the 150 dp disc took 40%
  of a 380 dp window and put the two ways in under the tabs; the cover's words clear it as before.
- **The band's numbers take two lines beside the picture** (`FrameScreen.bandLines`: a phone on its side): the light and the
  height, then the way and the distance ("distanc…" was cut); the line comes out of the band's padding, so its keys keep room.
- **The bar that says what happened sits at the top of the map beside the side panel** (`placeSnack`), between the panel and the
  map's keys, coming down into place: at the foot it lay over the credit, the scale and the line's end.
- **On an upright tablet the picture's part is fitted to its frame** (`FrameScreen.fitPicture`): the landscape frame and 12% of
  the scene above and below it, not a part half again as tall between two dark bands; the room left parts the lens, the time's
  controls (the day, the lined-up keys, the scale) and the keys at the foot. A frame turned upright (Turn) takes the room back.
  The Camera layout keeps the whole screen (its words lie over the sky).
- Not seen on a real tablet or foldable.

## Decisions for 6.34.0 (2026-12-20)
Owner: "Now audit and critique the tablet version and landscape version, do your best". Audited from the screen tests'
pictures in every window class (phone on its side, upright tablet, tablet on its side, split screen; a new
`WideAuditTest` walks the main path in three of them, W*, U*, X* pictures), then fixed; report in
`docs/tablet-landscape-audit-2026-12-20.md`. Claude's calls (not yet confirmed):
- **The day chart asks for the height it draws** (`DayChart.onMeasure`: about 184 dp, was 132): its light strip and hours
  were cut on every screen (likely the owner's "the graph is squeezed" on Now).
- **On a phone on its side the viewfinder's scales sit under the picture** (`FrameScreen.foot`, `footed`): the Answer
  band's time scale and the Camera layout's lens scale and time slider were a sliver (or nothing) under the keys pinned
  at the column's foot; the picture keeps the rest of the height, the column keeps the band, the day row and the keys.
  A tall side column (a tablet) is as before.
- **Edit buildings on a short window** (under 480 dp tall): one head row with the title, its line, Done and Draw a
  building (Undo corner and Finish while drawing) and ✕; no foot. Head and foot took half a phone on its side.
- **The side panel is as tall as what it holds** (`Sheet.setSide`), its foot fading when it scrolls (a full-height card
  with an empty half read as broken). On a short window Now's Look through the camera comes after the chart.
- **Wide Home uses the phone's picture cards** (6.17), side by side across the page (150 dp pictures on a tablet, 92 on a
  phone on its side; the examples only on a tablet), then Continue and How it works / Take the tour; the tagline is one
  sentence that wraps where it must. 5.1.1's two columns of thin rows left one column and half an upright tablet empty.
  **The disc lies in the window's corner** (it sat at the centred page's corner, mid-screen on a tablet on its side).
- **Settings in two columns and Saved's shelf as a grid from 640 dp** beside the rail (was 840): a phone on its side and
  an upright tablet too (one column 700 dp wide). Saved's single keys (Plan a shot, New trip…) keep 320 dp on a wide window.
- **The map beside the side panel is fitted with even room all round** (the portrait fit leaves the south short for the
  sheet), and the sun's badge stops above the scale (it sat on "km").
- Not done (in the report): split screen's Home disc, the band's second line cut on a phone on its side, the bars over
  the map's foot in the side layout, an upright tablet viewfinder's dimmed bands. Not seen on a real tablet.

## Decisions for 6.33.0 (2026-12-20)
Owner, with three screenshots of How you want it (at its small height with "Pull up for every choice"; the four pictures
circled; the choices open) and one of Now ("Pull up for the whole day" circled over a cut chart): "This screen should start
with the card pulled up, revise these graphics of the sun position it's too simple, give the last screen more separation
between the options, it's all mixed, it needs more visual cues"; "This button is useless, remove it, and the graph is
squeezed". Claude's calls (not yet confirmed):
- **How you want it opens pulled up** (full: as tall as what it holds, which with the choices folded leaves the map a
  strip above). Back there is the step before, not the half height (a full sheet's Back is its half height everywhere else).
- **The four pictures are small scenes** (`Presets.picture`, 84 dp, was 56): the sky in the choice's light (an afternoon
  for Sun on top, gold for Silhouette, dusk for Sunset behind, a clear sky ahead for Lit by low sun), a far skyline, the
  subject a tower with a crown and a spire, the body with its glow; Sunset behind sets it half under the horizon beside the
  tower with the horizon lit; Lit by low sun shows you, your back to the low sun at the picture's edge, the light going past
  you, the tower lit in its colour with its long shadow. The moon's are night scenes with stars and its seas. Still flat, as
  a printed map's pictures. The chosen one has a 2.5 dp ring. `PresetsArtTest` draws all eight to `app/build/screens/presets.png`.
- **More choices is a row** (a gear, "More choices", what it holds, a chevron that turns), outlined in ink. **Each choice is
  a card** (`choiceCard`): the panel's colour and a hairline, its icon on a disc in the body's colour, its name, then a line
  saying what it does now or its value in the body's colour on its own line (`choiceValue`: beside a long name it was
  squeezed into a column). Seven: Where the sun is, Where it sits (with Right behind it / Beside it), Sun height (the ruler
  icon), Lens (a camera), Distance from the subject (arrows), Light (a clock; the moon's Light and sky with How full and Sky),
  How you get there (an arrow; says what On foot or Drone allows).
- **Now has no "Pull up" line** (`Sheet.setHint(false)`; every other step keeps it) and its half height is its half mark's,
  up to 78% of the window (6.31 capped every half stop at 66%, and the line's room came off the chart too: it was cut).

## Decisions for 6.32.0 and the server 0.10 (2026-12-20)
Owner: "Do the not done: handle change from the profile, Camera layout"; then, with phone screenshots of the viewfinder and
Home, "popup location is annoying preventing me from pressing Done, multiple popups locations are not good revise them all; I
wanted to get closer to my subject but I couldn't, limit can be reduced or removed; the location pin doesn't look good; the
focal length location is not good; I was planning a sun shot and the viewfinder opened in moon mode; the timeline snaps to
sunset sometimes, remove snapping to events, let it vibrate only"; "when choosing a mode it doesn't animate at all, revise all
to and from"; "when switching between sun and moon it still flicks at the end"; "when choosing a subject, make it similar to
Where I'll stand, to search for it or pin in map". Claude's calls (not yet confirmed):
- **The handle on Edit profile** (`HandleField.yours`): checked as it is typed, as at sign-up ("Your handle. It can change once
  in 30 days."; free, taken, kept for the app); changed less than 30 days ago, the field is shut and says the day it may change
  again (server 0.10: `handleNext` on `GET /api/me`, seconds, 0 = now; `Store.HANDLE_DAYS`). An empty or wrong handle saves
  nothing and says why. Redeploy the server for the date; until then the field is open and the server still refuses (429).
- **The Camera layout's status has a line of its own** under the time and the ‹ Last / Next › keys (it was squeezed between
  them and cut: "62 min a…").
- **The bar that says what happened never covers a key** (`placeSnack`): over the map, above the sheet (as before); on a page,
  above the tabs; on the viewfinder and Compose it yourself, at the top of the picture under the band (or the top keys), coming
  down into place (`FrameScreen.messageArea`, `ComposeScreen.messageTop`): it lay over the walking panel's Done.
- **Walking goes up to a metre from the subject** (was 15 m), slower near it (1.5 m/s at a few metres) so the last steps can be
  placed.
- **The walk map's You is a round mark** (a blue dot in a white ring on a halo): the pin turned with the map and read as a
  tipped teardrop; the wedge says where you look.
- **The lens is a slim row of its own** under the picture (6.31's pill over the picture's corner covered the frame and the
  subject's label).
- **Every viewfinder opens on the shot's own body** (Both for a sun-and-moon shot; Now's choice from Now): 5.14 carried the
  key's last choice (`vf_show`) to the next shot, so a sun shot opened on the moon. The key still cycles within a viewfinder.
- **The time scale no longer snaps** to lined up, sunrise or sunset (`TimeRuler.settle` does nothing): the phone buzzes as the
  time passes one, however fast the drag.
- **Choosing a mode moves** (`slideSheet`): from Home the sheet rises in under its step bar, which drops into place; from the
  Shot planner's question into a path, and back, the sheet slides the way you walk (the count runs on through the branches).
- **Home's Sun / Moon ends without a flick**: the picture the new colours come from was taken with the switch put back to its
  start; it is taken at the change's end, and the new colours fade in (`Reveal.fade`) instead of a second circle.
- **Where I'll stand is two steps** (`Flow.LOOK`; owner: "split where I stand first, then an option to choose a subject or look
  freely"): Where you stand (the spot alone; 6.21's subject key and the hold's "This place is…" went), then **What to look
  at**: **A subject** (Tap it on the map, or Search for it; a tap or hold on the map there is the subject; Next opens the view
  turned to it) or **Look freely** (the view from the spot, nothing to line up). The viewfinder's Back is What to look at.
  Its tour has the step too.
- **Your subject has Choose your subject** (Tap it on the map, which lowers the sheet, or Search for it), as Where I'll stand's
  subject; with one set it reads "Subject: Big Ben" and changes it.

## Decisions for 6.31.0 and the server 0.9 (2026-12-20)
Owner, of 6.30's two questions and its not-done list: "Do the not done, show photos first when a guide has them, and do the
alternative for point 1 for me to see it". Claude's calls (not yet confirmed):
- **People at the top** (critique S-7, the alternative asked for, made the default to be seen): no second tab bar at the foot;
  the feed has a title row with a search key, the bell and your picture; your picture opens **You** (your profile), which holds
  **Friends** as a row ("1 request · 2 friends", a count in the accent while someone asks). Back: Friends → You → the feed.
  Settings, Sharing online, **People's pages: At the top / At the foot** (`people_top`) gives 5.25's bar back to compare.
- **Photos first** (S-1): a guide with photos of its own opens on them (4:5, at most 62% of the screen; swiped, dots, "Your
  photo" / "Photo by @omar", the subject and time on it); the drawn cover stays for a guide with none. A double tap still likes.
- **Save the guide as a trip** (S-4): an open guide's key; its shots go into a new trip (at most 14 days), each still to come
  as it is, a past one on its next day with the same picture (`Reschedule`); "Saved N shots to a new trip" with **Open**.
- **A profile's Guides · Photos · Map** (S-8): the guides' grid, their photos three to a row, and a map of every place to stand
  (a number opens its guide). The banner is the most liked guide's photo when it has one.
- **A handle at sign-up** (S-12, Welcome and Settings): filled from the name until typed; said free, taken or kept for the
  app as it is typed (server 0.9 `GET /api/handles/{h}`), "Checked when the account is made" offline.
- **The feed** (S-14, S-15, paging): grey posts that breathe while it comes; pages of 20 as you scroll (server 0.9: `before`,
  `after`), then "You are up to date." / "That is every public guide."; pull down to refresh; **Light this week**: each guide
  shot's next moment in the coming seven days as tiles. Explore leads with the cities; Following shows them only when quiet.
- **The map at the half stop** (P0-2): a sheet's half height is at most 62% of the screen (66% with a half mark), so the map
  keeps room over it.
- **When's switch** (P1-5): At the far end / Behind you sits above All times / Day chart under "Where the sun is", not inside
  All times under Sun height.
- **The viewfinder's picture** (P1-6): the band is two lines in its own ink (how far from lined up and the day; the light,
  height, way and distance), the time at 26 sp; the line under the picture went into it; the lens is a pill over the picture's
  lower left corner; the top bar's five keys are equal slots. The picture is about half the screen upright (was a third).
- **Redeploy the server** for 0.9 (or add `FLY_API_TOKEN` to the repository's secrets so the workflow deploys it): until then
  the feed shows its first page only (an older server ignores `before`) and the handle is checked when the account is made.
- Not done then (done in 6.32): a handle's change from the profile page, the Camera layout's own changes.

## Decisions for 6.30.0 and the server 0.8 (2026-12-20)
Owner, with five phone screenshots: "some of the buttons don't look great; when in map editing mode, make it a full screen
mode, hide the rest to avoid confusion; enhance animations for each transition going back and forth; trip shots should be
collapsed by default; do a thorough review, more freedom to change as you see fit; the social aspect requires a lot of work
to feel more like a social media app". A design critique of the screen tests' pictures (`docs/design-critique-2026-12-20.md`)
and the summary with what was left (`docs/impeccable-review-2026-12-20.md`). Claude's calls (not yet confirmed):
- **Edit buildings is a full screen** (`enterEditScreen`, `leaveEditScreen`, `paintEditCard`): the step bar, the sheet, the
  tabs, the map's other keys and the tour step aside; a paper head under the status bar ("Edit buildings", one line, ✕) and
  a foot over the navigation bar (**Done** outlined, **Draw a building** filled; while drawing, Undo corner and Finish)
  frame the map, which fills the rest. The map draws only the buildings while editing. Back as 6.23.
- **Transitions both ways** (`MainActivity.pageIn`, `pageOut`, `slideSheet`; `Ui.EASE_OUT`, `EASE_IN`): a tab's page fades
  in and rises 12 dp (260 ms), the planner pushes in from the side, search and the viewfinder rise from below; a page leaving
  goes to the root's overlay and fades out (180 ms) so the next one is live at once (Saved and the viewfinder go at once:
  they release maps, sensors and the camera when detached). A step's sheet slides in the way you walked (forward from the
  right, back from the left). Nothing moves with animations off.
- **A trip's shots in Shots are folded** under its row (6.25 listed them open), a 48 dp chevron opens them, kept per trip
  (`trips_open`).
- **Buttons** (critique P1-1): a secondary key is a 1.5 dp ink outline on paper at the key's radius (`Ui.secondary`, in
  `button`, `smallButton`, `iconKey`); the grey fill read as disabled and the outlined pills broke No pills. Readout keeps its
  raised keys.
- **Now's day is one stepper** (`Ui.dayStepper`: ‹ day ›, the day on one line, shrinking) and **Now** a key of its shape
  (`Ui.nowKey`); Line up a street's Day chart uses the stepper too. Now has no Back arrow in its masthead (a tab).
- **The masthead never cuts the step's name**: "3 of 4" on a small line over it, the name shrinking to 16 sp to fit; the
  Sun / Moon key is its icon there.
- **The viewfinder's row**: what is lined up on its own line, then **‹ Last lined up** and **Next lined up ›** as two equal
  keys; **Now** a key at the end of the day row (6.24's keys were cut).
- **Pages paint the status bar** (`Ui.statusScrim`): Saved, People, Settings and the planner no longer scroll under it.
- **The bar that says what happened** is ink on paper in Pocket map (navy was off the palette) and rises in; a full sheet
  stops at the masthead; a map under 96 dp leaves its credit out, and a label with no room is not drawn.
- **Saved's empty Shots**: a picture, "No shots yet", one line and **Plan a shot** (the Shot planner); Open a file has a file
  icon (`ic_file`).
- **People, signed out**, says why an account helps with **Make an account** / **I have an account** (Settings' form opens,
  `SettingsSheet.askAccount`) and shows **Explore** under them (critique P0-1: it was a sentence).
- **Feed: Following | Explore** (`people_explore`; server `GET /api/explore`, the newest public guides, no account needed); a
  quiet feed offers Explore.
- **A post** (critique S-1 to S-3, S-11): the author's row with when it was shared ("@omar · Al Khobar · 2 h"), the drawn
  cover edge to edge (5.24's cover kept; no card in a card), then the heart (flips at the tap with a small pop, back only if
  the server refuses), the comments' bubble and count, Share, and ⋯ (Copy the link, Report this guide, Block); a double tap
  on the cover likes it, a heart bursting under the finger.
- **Comments** (server 0.8, `Talk.java`): on an open guide, oldest first, each the writer's disc, name, how long ago and the
  words; a press and hold takes one down (its writer, or the guide's owner); the box with a send key under them. Signed out:
  read, and "Make an account to comment".
- **Activity** (server 0.8): a bell in People's title opens who liked, commented, followed, asked to be friends or accepted,
  newest first; a dot on the bell and on the People tab (`TabBar.setDot`, checked on resume) while something is new; opening
  it marks all seen. A like or follow undone is taken back on the server.
- **Search as you type** (350 ms after the last key; server 0.8: by name too), the page under it hidden meanwhile; the
  Search key went.
- **Friends' rows show the relation as the key** (Friends, Asked, Following), its menu holding Unfriend, Cancel the request,
  Unfollow and Block (critique S-9); follow, accept and the rest say nothing in the bar: the key says it. A shared guide's
  shot never says "off the line".
- **Redeploy the server** (Deploy on fly.io) for 0.8: until then Explore, comments and the activity say the server could not
  do that, and the rest works as before.
- Not done: photo-first posts (the owner chose drawn covers in 5.24), Save the guide into a trip, profile tabs, a handle on
  sign-up, paging the feed, a bigger map at the sheet's half stop, the viewfinder's picture share.

## Decisions for 6.29.0 (2026-12-19)
Owner: "Fix the two not done and the failing tests" (6.28.0's). Claude's calls (not yet confirmed):
- **A map label keeps clear of the credit** (`MainActivity` layer's `label`): on a short map "Distance 209 m to 600 m" lay
  over "© OpenStreetMap contributors" and under the sheet's rounded top. A label now stays in the map you see (above the
  sheet, under the step bar) and, where it would meet the credit, moves beside it (else above it).
- **Home leaves Back to Android** (`updateBackCallback`, `backLeavesApp`): the app's back callback (6.28) is taken off while
  Home shows with nothing over it, so Android 13+ plays its own predictive back (the peek at the launcher) there; it is put
  back as soon as anything opens over Home (a page, a tool, a list, a guide), checked on every layout.
  `ScreensTest.homeLeavesBackToAndroid`.
- **The two failing tests were the tests**: `joystickWalksYou` still expected the walk map centred on you (since 6.19.1 you
  sit 22% under its middle, so its middle is that far ahead); `LandscapeTest.yourShotAndTheViewfinder` did not wait for the
  soonest, which is worked out off the main thread (it passed alone, failed after the rest of the suite). The whole suite
  passes again.

## Decisions for 6.28.0 (2026-12-19)
Owner, on the 6.27.0 review's questions: "Do everything open in the report, make the tools look like Home". Claude's calls
(not yet confirmed):
- **The tools look like Home** (Pocket map and Almanac, upright): the step bar is a **masthead** (`Ui.Masthead`): the paper
  across the top under the status bar, a rule under it and Home's quarter disc in its corner (the sun, or the moon with its
  craters, in the accent); the step named at 20 sp as Home names the app, "3 of 4" small and grey before it; the Sun / Moon
  key words in a hairline, no grey fill. On its side the step bar stays a card beside the map. The **sheet is paper**
  (`p.bg`, was the lighter panel), so cards in it stand off it as Home's do. **Either/or switches are Home's Sun | Moon**
  (`Ui.segBg`): words over a rule, the chosen one bold over a bar in the accent, the parts parted by a short hairline, 48 dp
  (was a grey track with a raised part). **Titles and answers in Home's voice** (`Ui.bookTitle`, `Ui.keyed`): step titles at
  24 sp with their key word in the body's colour ("How do you want the **sun**?", "**Where** are you?"), and the time of
  every answer head (When's soonest at 34 sp, Where to stand, Your shot, Build the shot, Describe it) in the body's colour.
  **Build the shot's card is paper** in a day session (its palette is no longer forced to night; the picture keeps its
  planning sky), so "Fly here" is the day's orange, not the night amber (review P1-5). The viewfinder stays dark (3.1.1).
- **Where to stand** (review P1-4): Next and **Close** in one row as on Your shot (Close was a round key); Save, Remind me
  and **Compose** as named keys; the run line says "Soonest · 13 days in a row, to Dec 31" (it repeated "Tomorrow").
- **Describe it answers first** (P2-8): "Soonest · Dec 23 · 5:31 AM", "and 59 more days" under it (was "60 days");
  "Pull up for every day".
- **How you want it** (P2-6): the summary is said once (it was repeated under More choices); the presets' names in ink
  (grey read as disabled); "Where it sits" is the one label (was "Where it sits on the subject" / "Where the sun sits on
  the subject"); "Middle of the subject" / "On top of the subject" in the summary.
- **People's Feed / Friends / Me** (P2-10) stay at the foot and drawn as tabs (owner, 5.24, 5.25), but on the raised paper
  with the chosen part's bar under its name, so they read as People's own pages and not three more app tabs. A planned
  shot no longer says "177° off the line" (Find the spot frames beside the line on purpose, as Build the shot).
- **The Shot planner's question** (P3-11): the map's keys step aside; one book glows at a time (the first not yet opened;
  6.13 glowed all four); "New here? Take the tour." only until Home's Take the tour has been pressed or a tour ended.
- **Search** (P3-12): a group is scored by every place in it, so the city named in the words leads even with the map
  elsewhere ("Riyadh, Kingdom Tower" listed London first: Riyadh's first row, the city's own article, never counted as named).
- **Words**: a "·" never starts a line (`Ui.glue`: the space before it does not break); "Pull up for every time" / "the
  whole day"; "Place not named yet"; "No shots planned" (was Free days); "Red: distances with no result."; the walk panel
  "451 m NE of the subject"; Now's bar "Where are you? Use your location, or tap the map."; a street's shot says "at the far
  end"; Welcome's "Your shots stay on this phone either way." and "Also saved to your account."; Welcome's art says "lined
  up" only on its tall picture (it bled into the band over the forms). No "Lined up" chip on a small still picture (the ring
  says it); the walk map draws You as the pin on its halo and the subject as an ink dot, as the main map.
- **The audit's rest**: Back runs through an `OnBackInvokedCallback` on Android 13+ (the manifest opts in; was pinned off,
  6.27); insets include the camera cut-out and the keyboard explicitly (`WindowInsets.Type`), `adjustResize` declared; keys
  made of layouts say "Button" (`Ui.asButton` in `pressable`); small keys, Home's How it works and Take the tour, More
  choices are 48 dp, the sheet's grab zone 28 dp and it tells TalkBack its height with expand / collapse; the map's dialogs
  follow the theme (light by day, dark at night and over the viewfinder; `dlg()`, `Ui.dialogTheme`, `Ui.dialogContext`);
  canvas text uses the system's font curve (`Ui.spPx`); the viewfinder reuses its arrays, dashes, sky and glow shaders,
  and reads Shadows once a showing; Welcome, the glow, the day chart and the planner scene allocate less a frame.
- Not done then (done in 6.29): the map chip "Distance 209 m to 600 m" against the credit on a very short map; Home's
  predictive back animation (the callback stays registered on Home).

## Decisions for 6.27.0 (2026-12-18)
Owner: "use most of impeccable skills to audit / critique / enhance / clarify the whole app; focus on one theme, Pocket map".
Done as an impeccable critique (a design review of the screen tests' pictures, 25/40) and a native audit of the code (13/20),
then clarify and polish fixes; reports in `docs/impeccable-review-2026-12-18.md`. Claude's calls (not yet confirmed):
- **Contrast**: words in the day sun's orange (`#D9640A`, 3.05:1 on paper) are drawn in its darker twin `#A84A05` (about 5:1;
  `Ui.readable`, in `Ui.text` and notes); fills, lines and the main key keep the orange. Pocket map's day warning red is
  `#B91C1C` (was `#DC2626`, 4.05:1). Place numbers on the body's disc are dark on the orange and the night violet, white on the
  day violet (`Ui.onBody`; white on the night orange read 2:1).
- **TalkBack**: Sun height, Distance and Lens (`RangeBar`), the viewfinder's time ruler and Now's day chart are SeekBars with
  their value said ("3 to 15 degrees", "450 m", "8:25 PM") and move on a swipe up or down (a tenth of the range; ten minutes);
  a double tap on a two-thumb slider changes which end moves. Icon keys are buttons and say "On" when lit. The bar that says
  what happened is read out, keeps the phone's accessibility timeout, and a bar with a key stays while TalkBack is on.
- **One look**: the covers' and share cards' orange is the app's sun (`#EE5A1E` went); the trip map's and the walk map's line
  is the body's colour, as the main map's (was route green). (The review also proposed dropping the viewfinder's Lined up
  pill; 6.26.1, made meanwhile in another session, moved it to a corner chip on the owner's word, which is kept.)
- **When's Viewfinder key is filled** in the accent (`Ui.smallMain`): it is the step's main action (Controls table).
- **Words** (clarify): "in 19 h" never breaks before its unit (no-break spaces in `Fmt.until`); Where it sits is Horizon /
  Middle / On top everywhere (the guides and Build the shot's spoken label said On the horizon / Behind the middle / Just on
  top); the planner's edit page says Behind subject (as the tools); Make my account (was Make it); the day chart's note no
  longer leans on colour ("The curve is the sun's height through the day."); shorter planner, gear, Saved and When notes;
  Continue says "A street, the far end".
- **Back** is pinned to the old path in the manifest (`enableOnBackInvokedCallback="false"`), so a later targetSdk 36 cannot
  make Back leave the app from every screen; predictive back waits for a move to back callbacks.
- **Saved's photos**: each row's landmark photo is read once at a quarter size and kept in memory (`Landmarks.keptThumb`).
- Not done (in the reports): Where to stand's crowded action stack, Describe it's headline ("60 days"), People's second tab
  bar over the app's, the search order for "Riyadh, Kingdom Tower", the viewfinder's per-frame allocations, display-cutout
  insets, the screen tests already failing on 6.25.0 (`aiPlannerMakesAPlan`, `joystickWalksYou`,
  `nowShowsBothAndHidesItsNotes`).
## Decisions for 6.26.1 (2026-12-17)
Owner, with Your shot of a shot saved as a line of sight (a tower still drawn): "I saved only line of sight and it didn't save, the
save button was moved from the center, move the Lined up pill to the side, it covers the view, give the buildings an outline".
Claude's calls (not yet confirmed):
- **Why it did not save**: a saved shot counts as unchanged while its points, moment and body are the same, so a new height was never
  written, and Your shot's Saved key does nothing on a saved shot. Now a height chosen for a shot already saved (a height, a kind, or
  a line of sight) is written to it at once, with "Saved as a line of sight (no subject height)." in the bar (`keepHeightOnSaved`,
  `Trip.setHeight`); Save in the viewfinder writes it too. A line of sight is drawn with no subject on Your shot's picture and in the
  viewfinder (`shotHeight`): Find the spot and Build the shot no longer fall back to the kind's usual height there. Their sums still
  use it. `ScreensTest.aSavedShotKeepsALineOfSight`.
- **Save is the middle key again** (Answer band: AR, Height, Save, Both, Move); the Camera layout's row is as before.
- **Lined up is a fixed chip** in the picture's top left corner, under the compass ("● Lined up"), never beside the body; the chips
  that point to an unseen body on the left start one slot lower.
- **Buildings have an outline**: their joined outline is drawn in a light line (stronger against a dark sky).

## Decisions for 6.26.0 (2026-12-17)
Owner, with the viewfinder of a moon shot: a line of sight with no subject should be a clear option, Height at the foot and Turn at
the top, always start in landscape, buildings easier to see at night, and a no-height subject kept when a saved shot is edited.
Claude's calls (not yet confirmed):
- **Line of sight only** (`HeightDialog`, `MainActivity.H_NONE`): a tick box at the top of the Height dialog ("Line of sight only (no
  subject height)", ticked when there is no height; the small "No height" key went) and a last row in What is it?. It is kept as a
  height of 0 (`heightToSave`): the shot is saved, replaced and shared with none, and a shot saved so reopens as a line of sight.
  Before, Find the spot and Build the shot saved the kind's usual height instead, so the choice was lost on editing a saved shot.
- **Keys**: Turn is in the top bar (Back, Help, Turn, Remind me, Share); Height is in the foot row (AR, Height, Save, Both, Move since 6.26.1).
- **The viewfinder opens in landscape** (`FrameScreen`): the picture is a landscape frame whichever way the phone is held; Turn
  changes it, and turning the phone itself still does (`winPortrait`).
- **Buildings at night**: against a dark sky they are lifted towards blue-grey and get a stronger lit edge (`FrameView.drawBuildings`).

## Decisions for 6.25.0 (2026-12-16)
Owner, after the full review of 6.17.1 (`docs/full-review-2026-12-15.md`: a blind run, an expert bug hunt, the suite, the
code): "Proceed" (fixes 1 to 9 of its list; made beside other sessions' 6.18 to 6.24 and released after them). Claude's calls (not yet confirmed):
- **Find the spot's distances no longer read the viewfinder's way round** (`MainActivity.FIND_PORTRAIT`, always the picture
  on its side, as the Trip planner and Describe it): closing the viewfinder on an upright phone saved "portrait", and How you
  want it then said "no distance works" for what had worked (590 m to 730 m). The viewfinder keeps its own way round.
- **Describe it counts its seconds and has Cancel** while Claude works (as Where to stand since 6.15); Back, Cancel, the three
  dots' Home and a new start drop the request (`stopDescribe`: an answer asked for before Back landed in the next Describe it).
- **Where to stand says why it passed over the soonest**: when the soonest spot is on water, inside or behind a building and
  another run was picked (5.16), its row says "Soonest, but on water" in red and the head "The soonest, Dec 23 · 5:31 AM, is on
  water. This is the soonest you can stand at."; the side of the picked run's group comes first in the list.
- **Saved, Shots lists a trip's shots under its row** (soonest first, set in a little; the row still opens the book). This
  replaces 4.30's "a trip's shots live in its book" for the Shots tab.
- **Home in the three dots** (every step that has them; Close stays on Your shot): Home, with Continue to come back.
- **The paths go by the names they are chosen by**: Line up a street is **A street**, Find the spot **A subject**, Build the
  shot **Compose it yourself** (`Flow.toolName`: Continue, the guides' titles, the three dots' "Guide: A subject", Settings,
  Guides, the other-tool row, Where to stand's key). In code the tools keep their names (`Flow.LINE`, `FIND`, `BUILD`).
- **The step count runs on from the Shot planner's question through every branch** (`Flow.position`, `total`): "2 of 5 · Your
  subject", "2 of 4 · Describe it" then "3 of 4 · Where to stand" (it was "1 of 3" then "3 of 4").
- **Now's "Where are you?" sheet leaves the tabs their room**, and the bar with Use my location shows only when Now already has
  a place (the sheet asks otherwise).
- **On The far end, Go to my location only moves the map** (6.17's "Put the far end here?" went: you rarely stand there).
- **Skip for now goes straight Home** (the phone kept as the gear); Your gear stays the step after making an account or
  signing in. This reverses 6.9's Skip to Your gear.
- **Words**: the bells say "Reminder set. Press to take it off" / "Remind me 30 minutes before" ("your shoots" went), the bar
  "Reminder taken off."; gear rows "ticked" (was "taken"); a trip's spoken label says its name without the planner's dates;
  When's small key is **Viewfinder** (was See it); a tab's spoken label says "shown" (was "open"); the Trip planner says "Times
  are Lisbon time." or that the phone's time is used (was "Its time zone: Etc/UTC"); a building in the way is said as a share
  of the subject ("hides the lower third of the subject from here"; "116 m tall hides the lower 118 m" read as a mistake).
- **Where to stand's search is left to finish** (found by the monkey test while testing this release): the tick that counts
  its seconds (6.15) rebuilt the sheet every second and each rebuild started the same search again, so one longer than a
  second never came back. The same days already being worked out are no longer started again (`findWorking`).
- Not done (the review's 10 and 11): Your shot's head keeping its distance, the sun badge on the scale, plan cards' poster,
  Now's readout line, Describe it's height from the map, the order-dependent landscape test, the driver's pop-ups.

## Decisions for 6.24.0 (2026-12-15)
Owner: "Reduce the amount of information in one screen; the viewfinder pills where it says the moon is behind or whatever are
in front and annoying covering the subject, they need to be on the side or in a fixed position; when switching between moon
and sun the app flicks like it's redrawing, I want smooth animation; when playing fast forward the viewfinder shakes, I think
some alignment is the reason; the buttons for next alignment time need to be clearer for their purpose". Claude's calls (not
yet confirmed):
- **Where an unseen body is** (`FrameView.tag`): a small chip hugging the picture's side at a fixed slot just under the compass
  (the sun's first, the moon's under it), left when the body is to the left, else right: "← Moon 124°", "Sun 40° →", "↑ Sun",
  "↓ Sun", "Sun behind you", "Sun down". It was a wide pill a fifth and a third of the way down the picture, over the subject.
- **Sun / Moon / Both fades** (`FrameView.fadeBodies`, `FrameScreen.paintBody`): the body going fades out and the one coming
  fades in (its path, disc, ring and chip), and the band's and Save's colours turn from one to the other, in 320 ms; at once
  with animations off.
- **The picture holds still while the time runs**: the time is as wide as the widest time the phone writes (`timeWidth`), the
  band's lines keep one height each, and the line under the picture, the Camera layout's status, day and read-out are one line
  (cut with "…"). Before, a time like 9:05 against 10:05, a line shrinking to fit or wrapping to two changed the band's size and
  moved the picture under it at every step.
- **Fewer words**: the line under the picture no longer says "· tap the time to go there"; the buildings line says only what
  needs you (a building hiding the subject, or the buildings could not be fetched), not the count of buildings (When says it).
- **‹ › are keys that say it** (`lineKey`): bordered, "‹ Last" or "Next ›" over "lined up".

## Decisions for 6.23.4 (2026-12-15)
Owner, with the Shot planner's question over the 3D map (the Edit buildings key half under the sheet, the keys grey on grey
buildings): "Some of the map buttons are covered by the map: change their location and give them an outline". Claude's calls
(not yet confirmed):
- **The map's side keys never go under the sheet** (`MapKeys`): they stand down the map's right edge as before; when the map
  above the sheet is too short for all five, the rest start a second column to their left, from the top. Hidden only when not
  one fits (was: all hidden under 150 dp of room, and with more room the last ones ran under the sheet).
- **An outline and a shadow** (`Ui.IconButton.onMap`): each map key has a 1.5 dp ring in the ink (60%) and a small shadow, so
  it stands off a map of its own colour.

## Decisions for 6.23.3 (2026-12-15)
Owner, with a subject put between two towers whose heights were set (the viewfinder drawing one tower): "sometimes the
viewfinder doesn't show both towers". Claude's calls (not yet confirmed):
- **Why**: a building within 15 m of the subject's pin was taken out of the buildings to draw it as the subject in its own
  shape (5.23), which happens only when its height is near the subject's; a tower beside the pin, much taller, was drawn by
  neither. "Sometimes": only when the pin landed within 15 m of one of the two.
- **A building beside the pin stays a building** (`FrameView.hOwn`, `drawnAsSubject`): it is drawn (and casts its shadow) as a
  building unless it is drawn as the subject. A building holding the pin is the subject's, as before.

## Decisions for 6.23.2 (2026-12-15)
Owner, with Where to stand (a moon spot picked, "Stand here" and Build the shot under it): "Where I stand doesn't have closure
actions, and the bottom says Stand here when I already defined where I stand". Claude's calls (not yet confirmed):
- **Where to stand's main key is Next** (to Your shot, step 4 of 4), on foot or by drone: the spot is already picked, so
  "Stand here" / "Fly here" read as asking for it again. Build the shot's compose view keeps Stand here (there it places You).
- **Save, Remind me and Close under it** (named keys, as on Your shot): Save and Remind me take the picked spot and keep the
  shot (Your shot then shows it saved, or the reminder set); Close goes Home (or back to the trip's To plan), nothing saved.
  A spot refused (water, a building) says why, as Next does. The tour and the guide say Next.

## Decisions for 6.23.1 (2026-12-14)
Owner: "It's allowing to edit one building only. When I try to edit the next one it returns the first to original heights".
Claude's calls (not yet confirmed):
- **Why**: an edit was matched to its building by the tile's feature id, but OpenFreeMap packs many buildings of a tile into
  one feature under one id (a Khobar tile: hundreds of buildings, four ids), so the second building in the same block found
  the first's edit and replaced it, and the 3D map's filter left out the whole block.
- **An edit is its building's outline** (`UserBuildings.editOf`, `apply`, `merge`): a building is the edit's when its outline
  holds the edit's point; ids are not used to match.
- **The 3D map** (`MainActivity.pushMine`, `Buildings.tilesRound`): each tile feature holding an edit is left out of the map's
  own layer, and all its buildings are stood up from the app's own reading of the tiles round the edit (its tile and the eight
  round it), each at its own height, the edited ones at theirs (a blue-grey), hidden ones not at all. Not done: at zoom 13 the
  map's coarser tiles still show the block as mapped.

## Decisions for 6.23.0 (2026-12-14)
Owner: "Next thing is adding 3d buildings by drawing them would be epic, and adjusting existing maps building heights, if this
can be a map editing feature"; then "Yes, build it as 6.23". Claude's calls (not yet confirmed):
- **Edit buildings** (a pencil key on the map's side, under the others; `MainActivity.toggleEditing`): a card takes the step
  bar's place ("Tap a building to set its true height, or hide it"), with **Draw a building** and **Done**; while it is on, a
  tap on the map is the editing's, not the step's. Back drops a drawing first, then the mode; Home and the viewfinder end it.
- **A mapped building's height**: a tap reads the building there from the same OpenFreeMap tile (`Buildings.mappedAt`),
  outlines it, and asks its height (what the map says, or that it is a guess); **Set**, **Hide this building** (it hides
  nothing and is not stood up), and on one already changed **Map's height** / **Show it**. Each with Undo in the bar.
- **Draw a building**: tap its corners one after another (Undo corner; Finish from three), then its height. Yours are amber;
  a tap on one offers Change its height / Remove it. 3.18's boxes are read as drawn outlines (`UserBuildings.Mine` is an
  outline now); the box dialog (`BuildingDialog`) went. The hold menu offers This building's height… and Draw a building here.
- **Everything counts**: the edits go into every buildings area handed out (`UserBuildings.merge`: a hidden one left out, a
  changed one at its height, not a guess), so the times, the warnings, the viewfinder, the shadows and both planners use
  them; the building under a subject's pin is read with them (`Buildings.buildingAt`), so a subject whose height came from
  the map follows its building's edit.
- **The 3D map stands them up** (`LibreMap` source and layer `mine`, `GeoMap.setMine`): yours amber, a changed one in the
  map's grey; the map's own building of the same id is left out (`buildings-3d`'s filter; the tile's feature id, now read as
  `Buildings.Raw.id`). The flat map draws your outlines always, and while editing the changed ones (in the accent, with their
  height) and the hidden ones (red, dashed).
- Kept on this phone only (`my_buildings`, `building_edits`), as 3.18. Not done: sharing edits, sending them to
  OpenStreetMap, moving or reshaping a mapped building.

## Decisions for 6.22.0 (2026-12-14)
Owner, with the viewfinder of a sun shot showing the moon (its ring and "Lined up" on the moon, the band saying "Night · below
the horizon", Save asking "The sun is below the horizon then"): "Why does it say below horizon? Also I need a button to jump to
line up moments one after another". Claude's calls (not yet confirmed):
- **Why**: the Sun / Moon / Both key showed the moon alone, but the band, the line under the picture, the ruler's Lined up
  pins and Save still spoke of the shot's body, the sun, which was down at 21:47.
- **The words follow the body shown** (`FrameScreen.focusMoon`, `paintBody`): with one body shown alone, the band (its colour
  too), the line under the picture, the Camera layout's status, the ruler's Lined up pins, a tap on the band and Save are about
  that body; with Both, the shot's own. **Save keeps the body shown**: a sun shot saved with the moon shown becomes a moon shot,
  and a wrong moment offers the shown body's nearest lined-up moment instead.
- **‹ and › jump to the last and the next lined-up moment** (`seekLined`): two keys either side of the line under the picture
  (the Camera layout: beside its status); each looks a month at a time, up to a year, for the body shown lined up above the
  horizon, and goes there; none says so in the bar. Hidden in a view with no subject (Now, Where I'll stand without one).

## Decisions for 6.21.0 (2026-12-14)
Owner: "Let the mode of Where I'll stand have the ability to select a subject". 6.19 offered only a search. Claude's calls
(not yet confirmed):
- **Choose a subject to look at** (was "Search a subject to look at") opens two choices: **Tap it on the map** (the next tap
  on the map is the subject, not your spot; the key reads "Cancel: tap the map for your subject" until then, and Back drops
  it) or **Search for it** (as 6.19). With a subject, the key reads "Look at: Name" and opens the same choices; the ✕ drops it.
- **Press and hold the map** on Where I'll stand, once your spot is set, asks **This place is…**: Where I'll stand, or My
  subject. A subject picked on the map gets its height from the building there, as on Your subject, and can be dragged.
- The first subject set says "Your subject is set. Next turns the view to it."; a moved one offers Undo (6.19.3).

## Decisions for 6.20.0 (2026-12-14)
Owner: "Allow me to save a spot, with a label, like office or something, or observation deck". Claude's calls (not yet confirmed):
- **Your spots** (`MySpots.java`, pref `my_spots`): a place of your own with a name, kept on this phone (not in the account
  yet). On every step that asks for a point (Your subject, Where you stand, the far end, Where I'll stand), once the point is
  set, a quiet row under it: **Save this spot** asks a name ("Office, Observation deck…") and keeps it; on a saved point the
  row reads "Saved as Office" and a tap renames or removes it (Undo). A point within 15 m of a spot is that spot; saving there
  again takes the new name.
- **The search shows them first**: before anything is typed, "Your spots" under the hint; with words, the spots whose name
  holds them come before the map's results (and when the map finds nothing). A tap sets the step's point, named by the spot;
  a press and hold renames or removes it.
- Not done: Now's place (it has no search), syncing spots with the account.

## Decisions for 6.19.3 (2026-12-14)
Owner: "If I moved my pin, I need to be able to undo". Claude's calls (not yet confirmed):
- **A pin moved says so with Undo** (`MainActivity.PinsBefore`): dragged, tapped or held to a new place (You, the subject or the
  far end), the bar says "You moved." / "Your subject moved." with **Undo**, which puts both points back as they were (the
  subject's name, kind and height, the saved shot it was). Placing a point for the first time offers none. Now's pin too
  ("Your place moved."). The bar's Undo stays 10 s, as every Undo.

## Decisions for 6.19.2 (2026-12-14)
Owner, with Where I'll stand looking at a subject (a pin marked You, no subject on the map, the key's icons circled): "Where is
the subject, and where is you". Claude's calls (not yet confirmed):
- **The map key draws what the map draws** (`Ui.SwatchView`): You is the pin on a blue halo, the subject an ink dot in a white
  ring. Since the pin became You's mark, the key still showed You as a blue dot and the subject as a pin: the two read swapped.
- **Where I'll stand draws the subject it looks at** and the line to it (it drew only your spot and the day's arcs, so the
  subject 1.3 km away was nowhere); the sun's and moon's arcs stay round your spot.

## Decisions for 6.19.1 (2026-12-14)
Owner, with a search for "Damac" from Where I'll stand (Dubai first) and Move's small map: "The results should be filtered
closest to the location I set where I stand in, and the mini map does not rotate around where I stand as an axis of rotation".
Claude's calls (not yet confirmed):
- **A search about a point already placed looks round it** (`SearchScreen.Host.searchFrom`, `Places.search` with `local`): a
  search for the subject looks round where you stand, one for where you stand round the subject (not on Now). Nominatim is
  asked only within about 110 km of it (`bounded`), Photon is biased to it, and the groups come in order of their nearest
  place, the nearest first in each (a city named in the words still first). A line says "Nearest to where you stand first.";
  groups farther than 300 km are folded under **Farther away · N places ▾**; with nothing near, the nearest found are shown
  and the line says so. Without a placed point, as 6.14.
- **The small map turns round you** (`FrameScreen.headUp`): you stay fixed, a little below its middle (22% of its height), so
  the view has room ahead, and the map turns round that point; its middle is set ahead of you along the way you look. After
  a finger (two-finger zoom, a drag) you come back to that place.

## Decisions for 6.19.0 (2026-12-14)
Owner, with the viewfinder's Move from Where I'll stand: "When in move mode, it rotate in the map, and show my field of view, and
add in where I stand a possibility to search for subject". Claude's calls (not yet confirmed):
- **The small map in Move turns with the way you look** (`FrameScreen.shownAz`, `headUp`): up on it is up in the picture (the
  phone's way in AR), so turning the picture turns the map; 3.10 turned it to the subject. **Up on the stick walks that way**
  too (it walked towards the subject; the same while the picture is not turned).
- **Your field of view on it**: a wedge in the accent from you, as wide as the lens (`FrameMath.fovH`), out past the map's
  edge. A view with no subject (Where I'll stand, Now) draws only the wedge (the 1 km point it looked at went); its words say
  where you look ("Looking SW · 231°").
- **Where I'll stand can look at a subject** (`MainActivity.standTarget`, pref `stand_target`): **Search a subject to look
  at** under its spot (the search, as a subject: a name, an address or a Google Maps link); then "Look at: Name" with a ✕ to
  drop it. The map draws the line to it; Next opens the viewfinder from your spot turned to it, with its shape, the Lined up
  moment, Height and Move as a shot's (the day row and play keys as before); Save keeps it as the subject. Without one, as 6.1.
- Not tested on the computer: Maven Central still refused the screen tests here; the app compiles.

## Decisions for 6.18.0 (2026-12-14)
Owner: "I want the app to be able to open Google Maps links, and search by Google Maps addresses like '3466 Al Qumraa Street,
Ar Rahmaniyyah, RGRA6366, 6366, Riyadh 12342' for subject location and standing location". Claude's calls (not yet confirmed):
- **A Google Maps link in the search** (`Places.mapsLink`, `fromLink`, `GoogleLinksTest`): pasted on any step that asks for a
  point (Your subject, Where you stand, the far end), it is read without the network: the place's pin (`!3d…!4d…`) first,
  then coordinates asked for (`q=`, `query=`, `ll=`, `destination=`), the path's, a `geo:` address, the map's middle (`@`);
  the name from `/place/Name/`. A link with words only is searched for those words. A short link (`maps.app.goo.gl`, as
  Google Maps' Share gives) is followed to the long one (`Places.follow`, Google's consent page read through).
- **Opening a place from Google Maps** (the manifest: Share's text, a tapped `maps.google.com`, `google.com/maps`,
  `maps.app.goo.gl`, `goo.gl/maps` link, a `geo:` address; `MainActivity.openMapsLink`): the bar says it reads the link,
  then a list asks what it is: **the point this step asks for** (only on such a step), **Photograph it: your subject** (the
  Shot planner's A subject with it set) or **Stand there and look around** (Where I'll stand with it set). Android may ask
  which app opens such links; Google Maps' own links still open Google Maps unless SunWhere is picked.
- **An address the map does not know whole** (`Places.addressTries`): when nothing is found and the words hold commas, simpler
  forms are tried, one request a second, at most six: without the building number, the Saudi short address (`RGRA6366`),
  lone numbers and postcodes; the street and the city; the district and the city; each also with the doubled aa, ii, uu, yy
  made single (`folded`: Google's "Ar Rahmaniyyah" is the map's "Ar Rahmaniyah"). Rows found so are marked "nearest to your
  address": in the owner's example the map has the district, not the street (checked on Nominatim), so the pin lands at the
  district's middle and is dragged from there.
- **SunWhere is left out of its own share menu** (`Ui.chooser`), since it now takes shared text.
- Not done: the Saudi short address alone (needs Saudi Post's API, which wants a key); the AI planner's lookups.
- Not tested on the computer: Maven Central still refused this session (429); `GoogleLinksTest` ran with plain JUnit.

## Decisions for 6.17.1 (2026-12-14)
Owner: "Now run a blind test with and without guides to compare before and after". Two first-use runs on 6.17.0 against
6.15.0's (`docs/first-use-review-2026-12-14.md`). Claude's calls (not yet confirmed):
- **"It lines up the other way" names no time** (the other end is searched before its hills and buildings are known, so its
  time could be one Behind you then leaves out): "Turn round: the sun can be behind you. Show Behind you finds when, with the
  hills and buildings that way."
- **A question in the bar (two keys, not Undo) stays 20 s** ("Look from here? Place it / No" went in 7 s, unanswered).
- **Now's zone follows its pin** (it kept the last place worked out: "Paris time" over London).

## Decisions for 6.17.0 (2026-12-14)
Owner, with Home: "Make the two modes bigger with more graphics, and make the app start in light mode, map in map/soft; when I
press go to my location it should ask me to place the pin or not; remove the undo when switching between sun and moon; when
pressing north twice it should return to the previous orientation". Claude's calls (not yet confirmed):
- **The two modes are picture cards side by side** on a phone (`HomeScreen.addModeCard`, `ModeArt`): each a drawn picture
  (the Trip planner: a city's blocks, a river, three numbered pins joined by a dashed route, the body; the Shot planner: a
  skyline at dusk, the body sitting on a tower, a dashed line from where you stand), its name at 20 sp and one line. With
  Continue showing the pictures are lower, so all still fits above the tabs. A wide Home keeps its rows.
- **Light by default**: Theme starts on Light (`Ui`, `theme` 1) unless chosen; Map and Soft were already the map's defaults.
- **Go to my location asks** on a step that asks for a point (Your subject, Where you stand, the far end, Now's place): the map
  goes there and the bar asks "Put your subject here?" with **Place it** / **No**. This reverses 5.31.1 (Now's pin followed).
- **No Undo bar after Sun / Moon on Home** (reverses 6.15's "Moon shots now…" bar): the switch itself shows which is on.
- **North up twice turns back** (`LibreMap.northUp`): the first press keeps the bearing and turns north up; a second press,
  while still north up, turns back to it.

## Decisions for 6.16.2 (2026-12-14)
Owner, with the tours' list ("A subject · Where to stand, and when: about 2 minutes" wrapped over two lines): "not easy to read,
make it clearly separated". Claude's call (not yet confirmed): a list given lines under its names (`PickSheet.open` with
`lines`) shows each choice as a card of its own: its icon, the name in bold on one line, its line in grey under it, a chevron,
10 dp apart. Used by the tours' list; the other dropdowns are unchanged. "About 2 minutes" went. `ToolsTest` (01e-tour-list)
now gives Now its own place (6.16.0 stopped Now taking a tool's You; that test was failing since).

## Decisions for 6.16.1 (2026-12-14)
Owner: "improve slightly them" (the guides). Claude's calls (not yet confirmed): words only, no new cards or pictures. The
overview's Where and when says both start on Home; Describe it's You give names what to say (what, sun or moon, the light);
the Trip planner's Save the trip says it is under the summary and at the foot; Line up a street's When says to turn round
(Show Behind you) when it lines up the other way; Find the spot's distance says it names what to widen when none works.

## Decisions for 6.16.0 (2026-12-14)
Owner: "Do fix" (the four findings still open after the 6.15 first-use runs). Claude's calls (not yet confirmed):
- **Describe it never hands on a shot no distance can give** (`Spots.Ask.fitHeights`, `SpotsTest`): on top or middle, when
  the heights read leave no distance the lens frames, they move to the nearest heights that do, as wide as asked, and the
  bar says so ("Lower than 9° you would stand too far to frame Tower Bridge: the moon is looked for at 9° to 15°."). Claude
  is told that on top or middle with no height named needs a height the lens can frame (a 60 m subject with 1x: 8° to 20°).
- **An answer of the Shot planner's question starts clean** unless it is the one taken last (`askBranch`): A street no
  longer opens on the subject a sibling answer set, and Describe it's words are cleared too.
- **"It lines up the other way"** replaces "Never lines up here" when the other end has times: "Never at the far end. Turn
  round: the sun is behind you Tomorrow …", with **Show Behind you** (or At the far end) the main key and Line it up under it.
- **The Trip planner's plan**: Save the trip also right under the summary; "Times are Paris time, 1 h ahead of this phone."
  when the city's time is not the phone's; the city's zone is kept for each shot's landmark on Save (`Zones.remember`), so
  the trip says the same times; the notes in plain words ("2 ideas needed another height or distance than Claude first
  chose…", "Moved for a better sky: Big Ben to Dec 21 (Dec 20 looks cloudy).").
- **Now opens only on its own place** (where Now last looked from, or your location); never on a tool's You or the trip's
  city. With neither it asks, as 3.25's B-06.
- **The reason before the notification question**: after Save the trip the bar says why with **Allow** (then Android asks)
  and No reminders; the bell asks in a small dialog first (Go on / Not now).

## Decisions for 6.15.1 (2026-12-14)
Two more first-use runs on 6.15.0 (with guides, an account and a tour; a fresh install with no guides). Claude's calls (not yet
confirmed):
- **How you want it says when no distance works** in place of "Distance no distance": the summary ends "no distance works"
  (red) and the reason with what to widen is a note under it at once (it was said only when the dimmed Next was pressed).
- `AliDriver`: typing goes into the field that holds the focus (6.14's fix focused it, but the typing still went by
  `getCurrentFocus`, which named another view: the account form and the Trip planner's city were "broken" again); the
  phone's questions name SunWhere.

## Decisions for 6.15.0 (2026-12-14)
Owner, after the 6.14.0 review ("What else can be made to reduce confusing and complexity?", eight proposals): "Do all and
release 6.15.0". Claude's calls (not yet confirmed):
- **Welcome leads with Skip for now** (filled), then one line on why an account helps ("optional: it keeps your shots and
  gear on every phone, and lets you share guides"), then Make an account (outlined) and I have an account (words). This
  reverses 6.9's order (sign-up first).
- **Sun / Moon on Home says what changed**: "Moon shots now: every tool plans for the moon." with Undo (Ali switched it by
  accident while skipping a guide).
- **A guide's Skip and Next keep their places on every card**: on the last card Skip is hidden but keeps its room, so Got it
  sits where Next was (6.10's Got it across the foot went).
- **Home's cards give an example**: "… Like 3 days in Rome.", "… Like sunset behind Big Ben." (not with Continue showing, nor on
  a wide Home, where the line is one).
- **Where to stand counts its seconds** while it works ("Working it out… 7 s"), with **Cancel** (the step before) and, after
  20 s, **Try again**; an Error in the worker no longer leaves it waiting for ever.
- **The viewfinder's band always answers a tap**: with no subject (Now, Where I'll stand) it says nothing lines up there; with
  no moment in the days, it says so.
- **Where it sits is said in plain words** under Horizon / Middle / On top ("The sun just above the subject's top.").
- Already so: How you want it shows the four pictures and folds the rest under More choices (5.0).
- Not done: hiding the viewfinder's keys behind More (the owner set its keys in 6.2); other words for Lined up and Golden hour
  (each has its ?).

## Decisions for 6.14.0 (2026-12-13)
Owner: a subagent reviews the app as a first-time user, then does tasks and rates them, and the app is improved from it
("Go ahead"). Ali (Haiku) ran 149 commands on a fresh install; report and scores in `docs/first-use-review-2026-12-13.md`.
Claude's calls (not yet confirmed):
- **Search** (`Places.grouped` with the map's middle): a city or country counts as named in the words only when its words
  are not the place's own name ("Tower Bridge" no longer names the Irish town of Tower); a group with a place within
  300 km of the map comes next after a named city; a row's spoken label names its district and city.
- **Where to stand's answer starts with the side of the day** ("Sunset · Distance 397 m NE · Golden hour · 1.3° up").
- **The Continue card** does not say the step again when it is the tool's name ("Shot planner, Big Ben").
- **Describe it starts empty** when the Shot planner is started from Home (Starting clean); Change it by asking keeps the words.
- **A dropdown with no label** has no empty label line and is not read as "null: 3 days".
- **The bar over a sheet is placed again when the sheet changes size** (Now's location bar lay over its answer).
- **A time zone with no city** is said by its short name ("UTC", not "UTC time"); Now's "London time time" went.
- `AliDriver`: a tap on a text field gives it the focus (the Trip planner's "broken" city field was the driver's).
- `LandscapeTest.yourShotAndTheViewfinder` fails on 6.13.0 as on 6.14.0 (not looked into).
- Not done: the long "Working it out…" Ali saw twice (not reproduced: the search itself takes under 0.1 s); a search's
  "Bridge" losing to a small building under its pin ("House · 9 m").

## Decisions for 6.13.0 (2026-12-13)
Owner, with Describe it's "Say it" card ("Even the sun between two towers."): "That's a bullshit page, completely useless,
remove it, and stop using that sentence; clarify one or two examples and that's it. After the first tutorial is done don't
force the user to take a tour: make it in the home page next to How it works, and make it glowing; when pressing the shot
planner, make the guide glowing to invite the user to check the guide; it stops glowing when used". Claude's calls (not yet
confirmed):
- **Describe it's guide is two cards**: its Which mode? card, then The days. "Say it" went. The example everywhere is one
  plain shot: "Sunset behind Big Ben" (the Which mode? card, the Shot planner's guide, the picture's typed words, which now
  draw one subject). One example, not two: the second squeezed the picture to nothing on a small phone with large words.
- **The overview ends on Got it** (6.11's Take the tour / Not now went from its last card).
- **Take the tour on Home**, beside How it works (a play icon and the words), with a breathing halo in the accent
  (`Ui.glow`, a 1.3 s ease in and out; still with animations off) until it is first pressed (`tour_seen`) or a tour has ended
  (`tour_done`); it stays there, plain, after.
- **The Shot planner's books glow** the same way, each until it is pressed (`book_used_<KIND>`); starting the path does not
  stop it (its guide was not seen).

## Decisions for 6.12.0 (2026-12-13)
Owner, with Describe it ("I want a full moon shot, where the full moon is high next to a flag pole, at an elevation close to
the flag pole tip higher or lower in khobar, the moon has to be lit") and what came back (Where to stand: the moon 23% lit
at 11:35, in daylight): "make sure it takes in consideration all relevant variables". Claude's calls (not yet confirmed):
- **Why**: Claude had no field for how full the moon is or how dark the sky must be, so both were dropped; and the hand-off
  to Find the spot set How full to Any outright (`describeToFind`). "High" had no range in the prompt (it came back medium,
  17.5° up), the light was left Any, and the days Claude read were not handed on at all.
- **Two new terms Claude gives** (`OneShotClaude`: `moon_full` any / half_or_more / nearly_full / full, `sky` any /
  blue_hour_or_darker / dark): "full moon" is full (within about a day, 97% lit); a moon lit up, glowing or at night is a
  dark sky; a moon shot with no word on the sky is blue hour or darker (a moon in daylight is pale); a daytime moon only when
  asked. For the sun both are any; for the sun and the moon together the sky is any (the sun is up). Claude is told no
  condition in the words may be dropped, the app's height words (low 0 to 6°, medium 6 to 20°, high 20 to 40°), and that
  "next to the subject's top, at about its height" is On top; `said` names each condition kept.
- **Find the spot keeps them** (`Spots.Ask.sunBelow`, `Spots.SKY_SUN`, `Spots.FULL_LIT`): How full gains **Full** (97%), and
  a moon shot has **Sky**: Any, Blue hour or darker (the sun 4° under the horizon or lower), Dark (6° or lower). Each height
  of a day is kept only when the moon is lit enough and the sky dark enough then; a spot tapped by hand too. A manual Find
  the spot starts on Any sky, as before. Where to stand's choice row names them ("Any light · full · dark sky · …"), and its
  "never" says them. Describe it's days go on as Find the spot's Days (the coming year unless named).
- Describe it's between and together keep how full the moon is (at least 2%, as before) and, for between, the sky.
- **Beside it** (owner: "why not do the not done, point one?": "next to the flag pole" had put the moon right behind the
  tip): Where it sits gets a second switch under Horizon / Middle / On top, **Right behind it / Beside it** (behind the
  subject only; `find_beside`), and Claude a `beside` flag ("next to", "beside"; beside the tip is on_top and beside).
  Beside, you stand a little off the line (`Spots.Ask.besideDeg`, `standBearing`) so the body is to the subject's right by
  half the subject's width as the viewfinder draws it (`FrameMath.KIND_WIDTHS`), its own radius and a gap of a quarter
  degree: its edge just clear of the side, at the height asked (On top: the tip's height). A spot tapped by hand and the
  steps along the line to a clear spot keep it. The four pictures are right behind it (a tap puts it back). The summary
  says "Beside the subject's top". The viewfinder counts that place as lined up (`FrameScreen.Line.offsetDeg`, set for a
  Find the spot or Describe it shot when its moment is 0.3° to 5° off the line, also a saved one), so its band, ring and
  ruler pin name the shot's moment, not the moment the body passes right behind the subject.
- The owner's words now give, in Khobar (the pole 50 m, a tower as drawn, Claude faked in
  `ToolsTest.describeItKeepsTheMoonsTerms`): Dec 23 to 24, 98% lit, 25° up, at night, 105 m away, the moon just right of the
  tip. Not done: a slim pole is drawn as a tower (a fifth of its height wide), so beside it is that far out; the Trip
  planner's moon keeps its half-lit rule and has no sky or beside term; between and together have no beside.

## Decisions for 6.11.0 (2026-12-13)
Owner, with the Shot planner's question (the empty right end of each row circled): "Make the wiki icon for each, make a step
by step tour for the user to make his first shots from start to finish, for at least two modes. The which mode tutorial is
the best one, better than each one; make each one start the same way then elaborate further with interactive buttons: as
the user presses, it tells more context". Claude's calls (not yet confirmed):
- **A guide's book on each answer** (`ic_guide`, an open book in the CrossPaths style; `MainActivity.renderAsk`): Describe
  it, A subject, A street and Where I'll stand each end in a 48 dp book key ("Guide: A subject") that opens that path's
  guide; the row elsewhere starts the path, as before.
- **Every mode's guide opens on its Which mode? card** (`Tutorial.which`): the same picture, name, one line, You give / You
  get and where to find it; then its steps. The Shot planner's guide opens on a card of its own in that shape (the overview's
  scene, "You give what you have in mind… You get where to stand and when"), then "Four ways in".
- **A step's points are keys that say more** (`Page.more`, `Tutorial.pointsPanel`): one bordered panel, a row per point (its
  icon, its line, a chevron, 48 dp), a press opens what it says more under it, a second press folds it; TalkBack reads the
  more once open. A point with nothing more stays plain. The map's, Your shot's and the viewfinder's Swipe card have them too.
  Only real controls look like keys (6.10): these are real.
- **The tours** (`Tour.java`, three: **A subject**, **A street**, **Where I'll stand**): a card over the real app ("Your first
  shot · 3 of 8", what to do and why, ✕ ends it) and a pulsing accent ring round the control to press, the rest dimmed; on a
  step that asks for a point on the map, no dim and no ring. It never acts and never takes a touch outside its card: when you
  press the control, set the point or save, it moves on by itself (read every quarter second from the app's state), and Back
  or a wrong turn shows the step that fits where you are. A subject: Shot planner → A subject → your subject → What is it? and
  Next → a picture and Next → a day and Stand here → Save → Open the viewfinder → Save there if not yet → done when the
  viewfinder closes. A street: … → the far end → Next → where you stand → Next → See it in the viewfinder (or Line it up) →
  Save. Where I'll stand: … → your spot → Next → turn and play (Next on the card) → Save. The card sits under the step bar,
  so the sheet and the keys at the foot stay seen; under the control when it is high. It waits hidden under a list, the
  search, a guide or a page.
- **Where the tours are offered**: the overview's last card ("Take the tour" beside "Not now"), the Shot planner's question
  ("New here? Take the tour of a first shot.", under the four answers), and Settings, Guides ("Tour: A subject" …). Each
  opens the list of three (or starts the one named). Ending one is kept (`tour_done`), for later use.
- Not done: the Trip planner and Describe it have no tour (both wait on Claude and the network); a tour does not survive a
  restart of the screen (dark mode at sunset ends it).

## Decisions for 6.10.0 (2026-12-13)
Owner, with a tip bar squeezed over Line up a street and the overview's first card: "do a fresh install and review every
screen, every popup, make it a professional app; the tutorial is confusing, the buttons confuse the user as if they have to be
pressed now; use impeccable". A fresh install was walked with Ali's driver, then fixed with the impeccable skill. Claude's
calls (not yet confirmed):
- **No first-time tip bars** (`MainActivity.tipOnce`): the sheet of each step already says what to do; the bar over the map
  repeated it in a narrow column. A guide is still marked seen the first time and stays behind the three dots ("How … works"),
  Help, Settings and Home. A step that asks for a point still offers the location once: "Start the map where you are?" with
  Use my location. (5.0's tips went.)
- **The bar** (`say`): a message longer than a short line, or with two keys, takes the bar's whole width with its keys on a
  row under it; a short one keeps its key beside it.
- **The guides' pictures never draw the app's controls** (`Tutorial`): the overview is a scene (Welcome's: the sun comes down
  onto the tower, then the moon), the pie of places to stand ("Where and when"), the viewfinder's scene; the Sun / Moon switch
  and the drawn Stand here went. Elsewhere: keys are a legend (icon and name, lit in turn; no disc, ring or finger); Where it
  sits is said under the picture, not a three-part switch; the Shot planner's answers a list of icons and words; typed words
  are said in quotes, not a field with a caret; the viewfinder's band and day row are captions; What is it? is the subject's
  label, not chips. A mode's icon stands bare beside its name (the tinted disc read as a key); where to find a mode ("In the
  Shot planner") is a note under its panel, not a line over the name. The last card's Got it spans the foot.
- **The overview**: Sun or moon; **Where and when** ("Plan a trip, or a single shot. SunWhere says where to stand, and
  when."); See it first.
- **The step bar says "Shot planner"** on its first step (the question stays in the sheet: "What do you have in mind?" was cut
  in the bar). Its answers' lines fit one line: "Say the shot in your own words.", "A building, a peak or a tree.", "Look
  from a spot you already know." Home's card: "One shot: where to stand, and when."
- **A point step at the world's zoom** (`MainActivity.zoomFirst`): on a fresh install with no location the map shows a
  continent; a tap (or hold) on Your subject, Where you stand, the far end or Now's place zooms in on it (zoom 14 or more)
  and says "Zoomed in. Now tap the exact spot."; from zoom 11 a tap places the point as before.
- Welcome's picture: the sun waits wholly outside it (its glow showed in the corner), and "Sunset · lined up" fits its label.

## Decisions for 6.9.0 (2026-12-13)
Owner: "Make a proper fresh install startup process, asking user to sign up, setting up his gear, skip signup option, setting his
gear then sign up while still keeping his changes and shots, playing tutorial of course once at home, make an animated startup
screen at the sign up option"; the proposal approved ("Proceed"). Design: `docs/superpowers/specs/2026-12-13-first-start-design.md`.
Claude's calls (not yet confirmed):
- **Welcome** (`Welcome.java`, a page over everything, the tabs hidden): the top half an animated picture in the Pocket-map
  colours (a city on a ruled line; a pin drops where you stand; a dashed line from it over a tower's top; the sun comes down that
  line and sits on the tower, "Sunset · lined up"; dusk, the sun goes down behind the city and the moon rises into the same place,
  "Moonrise · lined up"; a 13 s loop, exponential ease-out, still on the sun lined up with animations off). Under it SunWhere, one
  line, **Make an account**, **I have an account**, **Skip for now**.
- **The account's form is on the page**, not a dialog (the picture a band over it): the same rules and calls as Settings (a name,
  8+ characters, the email optional with the no-email warning; Forgot password; the recovery code when the server gives one).
  Made or signed in, the account's shots come down at once and it goes on to Your gear.
- **Your gear** ("Step 2 of 2"): the cameras as rows to tick, with none "My phone · 0.5x 1x 3x"; Edit and Add a camera open the
  camera form. **Done** keeps the phone (the guess becomes a real camera), then Home, then How it works once (as before).
- **Shown once, on a fresh install only**: no overview seen, no account, no saved shot, no camera (`Welcome.due`); any other phone
  is marked done at its first start and never sees it. A restart mid-way resumes its step (`welcome_step`; a form opens again on
  Welcome, a password is never kept).
- **Signing up later keeps everything**: shots and trips already merged both ways (5.18). The gear now does too: the first pass
  after signing in or up merges the phone's cameras with the account's (the phone's first, then the account's that are other gear,
  `Cameras.merge`) and sends the result. Before, the phone's list wrote over the account's.
- Settings' forgot-password and recovery-code dialogs are shared (`SettingsSheet.forgotPassword`, `recoveryCode`).
- The screen tests run again here (Maven Central through Google's mirror, set on this machine only).

## Decisions for 6.8.1 (2026-12-13)
Owner: "Fix the 7 failing tests if still applicable, i think some are no longer needed". Claude's calls (not yet confirmed):
- **Five were stale tests, none of them app bugs**: the screen tests' way Home waited for the Build the shot card (gone from
  Home in 6.0), so it pressed Back on Home and closed the app, and the work after it was dropped (Saved's trip, People, Now's
  location key, walking a trip's shot). It now waits for the Trip planner. Two more expected old words: the band's "Lined up
  · " (6.6) and the Shot planner's question between Where to stand and Home (6.1). None were removed: each still checks
  something the app does.
- **One was the app**: Build the shot said "The sun never gets there here" for a height the midnight sun does reach later in
  the days asked (McMurdo, the sun's lowest coming down through the 6 weeks). The search gave up after three days with no
  pass (`Astro.upcomingPasses`); it now looks on to the end of the days asked, as the shading always did.

## Decisions for 6.8.0 (2026-12-13)
Owner: "Revise the tutorial reflecting the new app modes". Claude's calls (not yet confirmed):
- **Four new guides** (`Tutorial.Kind` `TRIP`, `ONE`, `DESCRIBE`, `STAND`; kept seen as `guide_trip`, `guide_one`,
  `guide_describe`, `guide_stand`), each one card with a picture of its own: the **Trip planner** (the city and days typed
  in, the plan's places dropping in numbered and joined; shown once, as a card, the first time the planner opens), the
  **Shot planner** (its question, the four answers coming in, Describe it tapped), **Describe it** (the words typed, the two
  towers, the sun beyond the gap, where you stand dropping onto the line), **Where I'll stand** (the spot dropped, then the
  view turned by a finger and fast forward running the days). The question, Describe it and Where I'll stand give a tip in
  the bar the first time, like the other modes (they gave none); the three dots' "How … works" opens each one's own guide
  (it opened Line up a street's).
- **Which mode? follows Home**: seven cards, the Trip planner, then the Shot planner's answers (Describe it, A subject,
  Compose it yourself, A street, Where I'll stand), then Now; the small line over each name says where to find it ("On
  Home", "In the Shot planner", "In the Shot planner, after A subject", "In the Now tab").
- **The overview** names Trip planner, Shot planner and Now on its keys. **Settings, Guides** lists them in Home's order.
- **The viewfinder's guide** follows 6.2 to 6.6: a sideways drag turns the picture (the scene slides; it moved the sun), the
  band shows the time on screen, a tap goes to the lined-up moment, Play and fast forward; the keys are AR, Turn, Save (the
  Camera layout's shutter), Both, Move.
- **No point in a guide ends in "…"**: every point shortened to one line on a 360 dp phone with words 15% larger, what it
  gave up said in the card's words. `AllGuidesTest` checks every guide fits and nothing is cut, and draws each to
  `app/build/screens/guide-<kind>.png`.
- Home's Shot planner card reads "Your words, a subject, a street, or your spot." (it still named "a picture", gone in 6.7).

## Decisions for 6.7.0 (2026-12-13)
Owner, with How you want it: "Building the frame composition can be included here I think, removing the separate mode".
Claude's calls (not yet confirmed):
- **Compose it yourself** is a fifth choice on How you want it, a wide tile under the four pictures (the Build the shot icon,
  "Drag the sun anywhere in the frame: get where and when", a chevron): it opens Build the shot's compose view with the
  subject kept (`MainActivity.composeTile`, a branch: Back comes back to How you want it, the choices kept).
- **"A picture" left the Shot planner's question** (Describe it, A subject, A street, Where I'll stand). Build the shot
  stays as the compose view behind that tile and Where to stand's Build the shot; a saved Build the shot shot reopens there.
- Which mode?'s Build the shot card says "Shot planner, A subject, then Compose it yourself."

## Decisions for 6.6.0 (2026-12-13)
Owner, with the viewfinder's band at 11:32 over a picture at 07:58: "Answer card having a different time is confusing, I think
better have show current chosen time and that's it". Claude's calls (not yet confirmed):
- **The band says the time on screen** (Answer band layout): the time, its day ("Lined up · " before it when it is the
  moment), the light (the moon: % lit), the body's height and bearing then and the distance. It no longer names the lined-up
  moment's clock time. This replaces 5.30's "the band names the moment to go to".
- **The line under the picture says how far from lined up**, with no clock time: "4 h before lined up · tap the time to go
  there" (the day in brackets when it is another), "Lined up", or "Not lined up these days". A tap on the band still goes to
  the moment; the ruler's Lined up pin still marks it. 6.6.1 (owner: "do the same for the Camera layout"): its status
  over the sky says "● Lined up", "4 h before lined up" (the day in brackets when another) or "Not lined up these days", never
  the moment's clock time ("Lined up at 11:32 · 3 h later" went); a tap on it still goes there.

## Decisions for 6.5.0 (2026-12-13)
Owner: "Make swiping left and right change composition not slide time in all". Claude's calls (not yet confirmed):
- **A sideways drag turns the camera in every viewfinder** (`FrameView.setTurns(true)`; was Where I'll stand's only, 6.1): it
  frames the photo (`Line.panDeg`), up or down still tilts, a double tap aims again (the framing goes). The time is on the
  scale under the picture, the day row and its play keys, and the band. In AR the phone is the camera, so a sideways drag
  there still moves the time.
- **Save keeps the framing as seen**: the turn and the tilt (`FrameScreen.framePitch` now gives the tilt made by hand too).
- The viewfinder's guide says it: "Sideways turns the camera: frame your photo", "The scale under the picture changes the time".
- Not tested on the computer: Maven Central still refused this session (429); the app and tests compile.

## Decisions for 6.4.0 (2026-12-13)
Owner: "Do the rest, and make seek not skip days but fast forwards, make the map show the two subjects, make the home trip
planner and shot planner, I don't want the viewfinder keeps tilting up when the moon or sun are out of frame but only indicate
where the sun/moon is". Claude's calls (not yet confirmed):
- **The rest of 6.3**: on foot, Describe it's between and together days are kept only when the spot is on land, not inside a
  building, and no building hides most of either subject (`MainActivity.onLand`, `spotClear`; each ~11 m checked once, at
  most 240 checks); The days says how many were left out. Your shot's still picture draws the other subject (and both bodies).
  A shared link or `.sunwhere` file carries the other subjects, the hidden gap and both bodies (`ShotLink`, three fields after
  the 14 older apps read; such a shot reopens as Build the shot's).
- **Fast forward** (was Play the days): ▶▶ runs the time on without skipping, a day a second (an hour each 40 ms tick); ▶
  still plays the hours, an hour a second.
- **The map shows both subjects**: The days fits the map to you, the line and both subjects (it was not fitted at all), the
  other subjects drawn as subjects on top, the gap's point a small cross, not a pin.
- **Home's two cards are Trip planner and Shot planner** (`Flow.toolName`; the words through the app follow).
- **The viewfinder no longer tilts after the body**: it is aimed once, at the body's height when it opens (or Aim again's
  double tap), and keeps that tilt while the time moves (play, fast forward, the scale, the band); a body out of the picture
  is pointed to by the words that say where it is (4.16). Before, every change of time aimed again at the body.
- Not tested on the computer: Maven Central still refused this session (429); the app and tests compile, `OneShotTest` and
  `FlowTest` ran with plain JUnit.

## Decisions for 6.3.0 (2026-12-13)
Owner: "I want an a.i. single shot mode, that can take my desired options as described only, no buttons to choose, and finds
everything; my difficult use case is to find a spot to show the sun between two known subjects, and to be flexible enough to
show me when I can shoot the moon and sun together along with my subject". Design and plan:
`docs/superpowers/specs/2026-12-13-describe-it-design.md`, `docs/superpowers/plans/2026-12-13-describe-it.md`. Claude's calls
(not yet confirmed):
- **Describe it** is Plan one shot's first answer (`Flow.AI`: `DESCRIBE`, `FOUND`, `SHOT`): a text box with a microphone, Find
  it. Claude (`OneShotClaude`, the planner's way: a hand-written schema, the server when no key of your own) reads the words as
  one shot: mode (one subject, between two, sun and moon together), the subjects with coordinates and heights (checked on the
  map within 3 km, the map's height wins), the body, where it sits, the light, heights, lenses (within your cameras; a phone's
  12 to 72 mm with none), the days (the coming year unless named), drone. It may ask one question (its answers as rows, or
  your words, Go on). It never gives times or spots.
- **One subject** goes into Find the spot's Where to stand, set as read (a branch: Back returns to Describe it).
- **Between two** (`OneShot.between`, tested): the body at the heights asked (0 to 6° by default) behind the point halfway
  between them; you on the line from the body through that point, far enough that the gap across the view fills about half
  the picture with the longest lens in range that keeps you within reach (1.5 km on foot); a day the two stand nearly behind
  each other (under 20 m apart across the view) is left out.
- **Sun and moon together** (`OneShot.together`, tested): the anchor body (the sun unless said) behind the subject at each
  height; kept when the other is up (over 0.5°), seen (the moon at least 2% lit) and both fit in the picture (0.8 of the
  lens's width and height) with a lens in range; the longest such lens; the framing turned half the gap; the viewfinder opens
  on Both.
- **The days**: what was understood, then the runs by month (days in a row, the same side, spots within 150 m); the soonest
  on the map with both subjects; a run opens Your shot at its first day with its lens and framing; **Change it by asking**
  goes back to the words, kept.
- **The viewfinder draws the other subject** (`FrameView.setExtras`) and, for between, not the gap's point; saved shots keep
  them (`Trip.Line.extras`, `hide`, `both`) and reopen as Build the shot's.
- Not done (done in 6.4): the spots of between and together are not checked for water or buildings; Your shot's small picture draws one
  subject; a shared link or file drops the second subject.
- Not tested on the computer: Maven Central still refused this session (429); `OneShotTest` and `FlowTest` ran with plain
  JUnit; `OneShotParseTest` and `ToolsTest.describeItFindsTheGap` compile but did not run.

## Decisions for 6.2.0 (2026-12-13)
Owner, with Where I'll stand's viewfinder and its map step: "I want a method to fast forward time and days like a play button;
in the viewfinder Save should be the main button, at the bottom in the middle (five at the bottom is fine); once I select Where
I'll stand show the arcs of sun/moon". Claude's calls (not yet confirmed):
- **Play** (`FrameScreen.play`): Where I'll stand's day row is now ▶ ‹ day › ▶▶. **Play the hours** runs the time an hour a
  second; **Play the days** runs a day every quarter second at the same time of day (a year in about 90 s). The key that plays
  shows Pause in the body's colour; a second press, the other key, ‹ ›, the date or a hand on the time scale stops it; closing
  the viewfinder stops it. 6.2.1 (owner: "in all"): the day row and its play keys are in every viewfinder (a shot's, Now's),
  over the time scale; a jump (the band, Now) updates its day.
- **Save is the main key** in every viewfinder of the Answer band layout: in the middle of the row at the foot, a disc in the
  body's colour (AR, Turn, Save, Both, Move). **Height** went up to the top bar beside Help. The Camera layout keeps its
  shutter (Take the shot). Now's viewfinder has no Save, as before.
- **Where I'll stand's map** draws the day's arcs round your spot as Now does: the sun's outside, the moon's inside, each body
  where it is at the time (today when the path starts; the viewfinder's day and time once it was opened).
- Not tested on the computer: Maven Central still refused this session (429); the app and tests compile.

## Decisions for 6.1.0 (2026-12-12)
Owner, on 6.0: "It needs more questions I think, and I have a scenario in mind where the user has a specific location to stand
in in his mind and wants to see it through the year, so to change time and rotation and can move also if he wishes";
offered the question with four answers; "Go ahead and release". Claude's calls (not yet confirmed):
- **Plan one shot asks first** (`Flow.ONE`, step `ASK`, `MainActivity.renderAsk`): "What do you have in mind?" with four
  rows: **A subject** (Find the spot's steps), **A street** (Line up a street), **A picture** (Build the shot), **Where I'll
  stand** (new). Each is a branch (`Flow.branch`, now nested: a branch inside a branch walks back level by level; kept over a
  restart as `,b7.0.0;4.2.1`). 6.0's It's a street and Compose it myself keys went.
- **Where I'll stand** (`Flow.STAND`, one step, `YOU`): place the spot (tap, search, drag, my location), Next opens the
  viewfinder from there with no subject (`FrameScreen.Line.roam`, free too), aimed at the body when it is up: **a sideways
  drag turns** (`FrameView.setTurns`, `onTurn`; up/down still tilts; the time is on the scale), **a day row** under the
  picture (‹ the day before, › the day after, a tap on the date opens a date picker; the time of day stays), **Move** (walking
  keeps the way you look), **Save** (the view kept as a shot: You, and a point 500 m along the view as its subject, saved as
  Build the shot's, framed straight; no "off the line" question). AR and Calibrate as usual. Back: its spot, then the question.
- Not tested on the computer: Maven Central refused this session (429) for every run, so the screen tests (including the new
  `ToolsTest.planOneShotAsksFirst`) were updated but not run; `FlowTest` was run with plain JUnit.

## Decisions for 6.0.1 (2026-12-12)
Owner, of three icons and then two more on the sun pin (sheets in `docs/design/icon/`): "Make it B for now, and save A somewhere if
i change my mind". Claude's calls (not yet confirmed):
- **The app icon is the sun and moon pin**: a map pin on the paper colour (`icon_bg` #ECEBE7, was navy), its left half the sun's
  orange and its right half night blue, its head half a sun (paper) and half a moon (lilac); a soft shadow under its tip. The
  themed icon is the pin with both halves of its head cut out. The old mark (pin, subject and sun on one line) went.
- **The pin is a window is kept** in `docs/design/icon/window/` as ready Android vectors, with how to switch in its README.

## Decisions for 6.0.0 (2026-12-12)
Owner: "Having four modes and a search function is confusing for the user, make the app act more like a linear process; I
am thinking having the search inside the modes is less confusing". Offered: A (take the ask box off Home, ask "a street or
a subject?" first) or B (one path, the other tools as branches); owner: "option B exactly, proceed with version 6".
Claude's calls (not yet confirmed):
- **Home is two ways in** (`HomeScreen.addModes`): **AI planner** and **Plan one shot** ("Your subject, how you want the
  sun, where to stand."), each under its own firm rule at the same size; Continue; How it works. "What do you want to
  shoot?" (5.0's ask box, `Ask.java`) went; Manual planner and Which mode? left Home (Which mode? stays in Settings, Guides,
  reordered as the path: Plan one shot first, then the two branches and where each is found). Search is the step bar's
  "Search a place", as before, on every step that asks for a point.
- **Plan one shot is Find the spot's path** (`Flow.toolName(FIND)`): Your subject → How you want it → Where to stand →
  Your shot. **It's a street** (beside Next on Your subject) takes Line up a street from its far end, the point kept;
  **Compose it myself** (under the four pictures on How you want it) and Where to stand's Build the shot take Build the
  shot's picture, the subject kept (`MainActivity.branchTo`). Each branch's guide shows the first time it is taken.
- **Back from a branch's first step returns to the step it left** (`Flow.branch`, `back`; kept over a restart as a fourth
  field in the saved route, so 5.x routes still read). Continue, Saved and a shot's link reopen in the tool it was made
  in, as before. Line up a street and Build the shot are no longer started from Home (`startTool` still opens them: the
  tests use it).
- The overview's second card is "Answer a few questions" (the AI planner, or one shot step by step).

## Decisions for 5.32.1 (2026-12-12)
Owner, with Now (the day chart gone, an empty band over "Pull up for the whole day"): "The chart in now sometimes disappears.
When moving myself in Map I cant go back to my actual location, pressing the go to my location doesn't drag the pin".
Claude's calls (not yet confirmed):
- **No empty band over a sheet's body**: 5.29 stopped the scroll above the navigation bar, and the "Pull up" line already
  stood on it, so with that line showing the bar's height (with the tabs, on Now) was left empty twice and lay over the
  chart. The scroll stops above the bar only when the line is not shown (`Sheet.scrollMargin`). And the half height worked
  out before the day was laid out fell back to half the screen, the chart under the "Pull up" line (the "sometimes");
  it is set again once the body is laid out.
- **Go to my location on Now moves where it looks from** (the pin, the paths, the chart), as Use my location does; it only
  moved the map. On every other step it still moves the map alone.

## Decisions for 5.32.0 (2026-12-12)
Owner, with the three Which mode? cards on the phone (the map pictures circled, a pie drawn on Find the spot's): "There are no
map details in the tutorial, it's a blank square; some of the screen is hidden and you have to scroll, make it fit; make Build
the shot clearer that you can place the sun or moon anywhere, 'you give the composition'; show the pie region; improve all".
Claude's calls (not yet confirmed):
- **The guides' maps are a city** (`Tutorial.mapBox`, every guide's map picture): blocks between streets (some split by an
  alley), a main road each way, a river across a corner and a park with trees, in the card's own colours (day and night).
  Line up a street's picture has its street: a wide avenue along the line, from you through the far end to the sun.
- **Find the spot shows the pie**: the sun behind the subject at the map's edge, the shaded wedge of every place you could
  stand opening out from the subject ("Anywhere in here"), then each day's spot inside it, one picked ("Stand here · Tomorrow").
- **Build the shot's picture**: a finger takes the body high left, high right, low on the horizon (each place left as a faint
  ring), then just on top of the subject; the ground says "Drag the sun anywhere", then "Distance 420 m · Nov 22, 5:42 PM".
- **Words**: Line up a street "For the sun or moon at the end of a street." (give the far end, then where you stand; get the
  days and times it sits right down the street); Find the spot gets "every place you could stand (the shaded area), and the
  day for each"; Build the shot gives **the composition**: "drag the sun or moon anywhere in the frame", gets "where to stand,
  and when it looks like that". Now unchanged.
- **Every guide card fits** on a phone: the cards end where the foot (dots, Skip, Next) begins (the pager is padded by its
  height) and the picture takes only what the words leave (at least 116 dp; on a short window the card scrolls). On Which
  mode?'s cards the mode's icon stands beside its name. A tag on a picture stays inside it. `ChooseGuideTest` checks all four
  fit at 360 x 780 dp and at 360 x 628 dp with words 15% larger, and draws them settled and moving to
  `app/build/screens/which-mode.png`.

## Decisions for 5.31.0 (2026-12-10)
Owner, with Which mode? on the phone (four lines cut with "…"): "Each mode needs a full page, the summary has text cutoff;
rephrase all, put in bold what you give and what you get; for Now, instead of you give nothing, explain it takes your current
location and time". Claude's calls (not yet confirmed):
- **Which mode? is four cards** (`Tutorial.choose`), one a mode: its own picture (the street, the spots, the viewfinder, the
  sun's day), its icon, "Which mode?" small over its name, one line on what it is for, then a panel of two sentences that
  wrap and are never cut (`Page.trade`, `tradePanel`), each led in bold in the accent: **You give** / **You get**; Now's is
  **It takes** your location and the time now. `ChooseGuideTest` draws them to `app/build/screens/which-mode.png` and
  checks no line ends in "…".

## Decisions for 5.30.0 (2026-12-09)
Owner, asked what in the 5.26.0 phone audit still made the app harder than it needs to be (five small things): "Sure".
Claude's calls (not yet confirmed):
- **New trip asks the name and the days in one dialog** (audit 11): under the name, two keys, **First day** and **Last day ·
  N days** (today and three days by default); each opens a date picker; moving the first day keeps the trip's length. No date
  picker follows Make it; the shots saved by themselves on its days are offered as before.
- **The viewfinder's band says it is the moment to go to** (audit 4): with the time dragged off it, "Lined up · Today · tap
  to go", and the line under the picture starts "Showing 15:12 · 84 min before lined up".
- **A bar with Undo stays 10 s** (was 7).
- **Make an account opens with the keyboard up, on the name** (the form moved under Ali's finger as the keyboard came, so the
  password went into the name); the keyboard's Next goes from field to field.
- **Turning the phone on a trip's book lays it out again from what it holds** (about 4 s on the phone): it worked every
  moment out again first. Not timed on a phone.

## Decisions for 5.29.0 (2026-12-09)
The PC session's phone audit of 5.26.0 (Note 8, Ali in three rounds; `docs/ux-review-2026-12-09/REVIEW.md` on the branch
`ux-review-2026-12-09`, the tracker's 5.26.0 column): no crash, every task passed, 12 findings. Claude's calls (not yet confirmed):
- **Search hides the tip** (1): a mode's tip in the bar lay over the results; opening the search closes the bar, and a tip
  waiting to show does not show over it.
- **Saved fills in after signing in** (2): signing in or making an account brings the account's shots and trips down at once
  (`MainActivity.syncSaved`), and Saved reloads its trips too, not only its shots (`Trip.reload`).
- **Line up a street says one answer** (3): hidden by the buildings with a place along the street that sees it, Move along the
  street is the only key (Line it up went from the head there); "No time in the coming year…" is not said when it does line up
  behind what hides it; the head keeps its answer while the same line is worked out again (it flipped to "Working it out…").
- **New trips** (5, 6): on a new phone the once-only move of 4.25 (`assignTrips`) ran at Saved's first opening and pulled a shot
  saved by itself into a trip made after it (the bar said 6 shots, the book 7); a trip made by this app now marks the move done.
  A trip whose days are set (New trip, Change the days) offers the shots saved by themselves on those days ("Add it").
- **Nothing under the system bars** (7, 8): a sheet's body stops above the navigation bar (it scrolled under it: "Moon" read on
  the bar); the AI planner's page starts under the status bar.
- **A double tap only zooms** (9): on the 3D map a tap waits for the double tap's time, and is dropped when the map moves.
- **The viewfinder's ruler says "Sun sets" / "Sun rises"** (10): "Sunset 17:32" there read against the card's "Sunset · 17:21"
  (the side of the day).
- **The server address** (12): closed with Back after a change, it says it was not changed.
- Not done: 4 (the viewfinder's band names the lined-up moment and the line under the picture the time shown; as designed),
  11 (New trip asks the name, then the days, in two steps), the three driver findings.

## Decisions for 5.28.0 (2026-12-09)
Owner, with Home (the AI planner's big title and the small grey "Manual planner" marked): "The app currently has two major
modes, manual and AI; that's not represented properly in the home screen, improve that; also the tutorials' location where
they are now is not clear that it's only for manual. Next, after implementing the changes, will be the tutorial content update
in another session". Claude's calls (not yet confirmed):
- **Two sections of the same weight** (`HomeScreen.addManual`, `headTool`, `nestedTool`): under the ask box, each mode under a
  firm rule with its name at the same size (22 sp, 20 on a wide Home): **AI planner** (one tap, as before, its icon beside it)
  and **Manual planner** (a heading with one line, "You pick the subject and the light, step by step."), over its three tools.
- **The tools stand in under their heading**, from a rule down their side, their names a step smaller (17 sp; 16 with
  Continue showing), so they read as the Manual planner's contents.
- **How it works and Which mode? are at the foot of the manual tools**, inside that rule (they were on the Manual planner
  heading's row at the right, read as the whole app's). Their words and the guides' cards are unchanged; the next session
  updates the tutorial content (and may rename them).
- With Continue showing on a phone the manual heading's line is left out and the rows sit closer, so Continue still fits above
  the tabs (`ToolsTest.homeHasThreeToolsAndNow`). On a wide Home the AI planner is in the left column, the Manual planner
  with its tools and help in the right.

## Decisions for 5.27.0 (2026-12-09)
Owner, with Your shot of a trip's shot after walking in the viewfinder (the sheet "21 Dec · 16:48", the map "Sun 16:39"): "it
updated the time (which I asked not to), and also updated the shot when I pressed back (which should be an option), and
updated the planner, but the map shows the old time"; and a cover's "Error reading response … Software caused connection
abort" shown at start. Claude's calls (not yet confirmed):
- **Walking keeps the time** was already so in code since 5.23 (`ScreensTest.walkingATripShotKeepsItsTimeAndSavesNothing`
  walks a planned trip shot and checks the time, Your shot's moment and the saved shot); what read as a new time was the map:
  its badge said the soonest from the new spot. **On Your shot the map's badge says the shot's own moment**, as the sheet does.
  The bar after walking names both: "You moved. The shot stays at 16:48; from here the sun lines up …".
- **Back from a changed shot asks** (opened from Saved or a trip, then walked, moved or given another moment): **Keep the
  changes?** Replace it, New shot (in the same trip), or Leave it (nothing written). Before, Back left it unsaved silently.
- **A dropped connection is no crash**: an error whose cause is a network failure (the SDK wraps it as "Error reading
  response") is not written to the crash log; covers say "The connection dropped… tried again next time Saved opens", the
  planner "The connection to Claude dropped. Try again."
- Not seen: the test report of 2026-12-09 (on the owner's PC, not reachable from this session).

## Decisions for 5.26.0 and the server 0.7 (2026-12-09)
Owner, with a plan card (the line "A slim lattice tower beside a low red sun, seen across the Nile from the east bank" cut to
one line and opened in a bubble) and Now (Now beside Look through the camera; "Pull up for the day" over the chart; the map at
1000 km): "This paragraph is important to show, must not be hidden as info bubble and it should be maintained after the plan
is fixed to be shown in the guide. Pull for the day is not correct here, and it can be hidden in an info bubble, the now button
should not be next to look through camera. When starting the now tab the map is too far zoomed out". Claude's calls (not yet
confirmed):
- **The planner's words for a shot are shown whole** (`Idea.why`): on the plan's card, in full (4.14's one line went); on the
  trip's shot card, under a hairline across its foot (`Trip.about`, read from the idea kept with the shot); and on a published
  guide's shot card in People (sent as `about`, server 0.7: redeploy for it).
- **Now's sheet**: Look through the camera alone across the head; **Now** went to the day's row (‹ day › Now) with a ? whose
  bubble holds the four notes (drag the chart or the body, tilt for shadows, tap to look from elsewhere, the time zone). The
  half height holds the whole day, so "Pull up for the day" no longer shows over the chart.
- **Now opens close in**: the refit when the sheet settled cut short the zoom in that opening Now (or a location) had started,
  leaving the map far out; Now's map is never left further out than zoom 11 (`NOW_LEAST_ZOOM`) when its sheet settles, and
  opens at 15 (`NOW_ZOOM`).

## Decisions for 5.25.0 (2026-12-08)
Owner, with People's floating Feed / Friends / Me pill and a guide's cover (its skyline's landmarks drawn over each other)
circled: "The tabs are not coherent with the rest of the app design, make it similar to the 5 tabs, allow me to request new
photos for the attractions when I long press their photos. Attractions overlay on top of each other's, separate them a bit,
and limit them to 2 attractions". Claude's calls (not yet confirmed):
- **Feed, Friends, Me are a tab bar** (`PeopleScreen.paintSwitcher`): docked on the app's tabs, full width, drawn as `TabBar`
  is (a hairline, three equal parts, an icon over each name, the shown one with the short accent line over its icon and its
  name in bold). The 5.24 pill went.
- **Another photo on a press and hold** (`Landmarks.another`, `offerAnother`): on a landmark's photo on a guide's shot card
  (People; never a photo someone took), a trip's shot card and a plan's card, a small list "Find another photo"; the bar says
  it looks, then the new photo takes the old one's place everywhere it is kept. Every photo shown is remembered per landmark
  (`<key>.src`, `<key>.skip`), so each hold gives the next; when all were turned down the first comes round again; with only
  one, "No other photo of … was found". The sources are the planner's (articles, then Commons photos named after it), for
  the feed's too, since it is asked for by hand. A tap still opens the shot.
- **Two landmarks on a cover, apart** (`Covers.chosen`, `spread`, `CoversTest`): a cover draws at most two (the main ones
  first, then the tallest), moved apart until a clear gap stands between them, both made smaller alike when they do not fit;
  covers drawn before keep their design and are drawn with their two. Claude is asked for two, side by side, not overlapping.

## Decisions for 5.24.0 and the server 0.6 (2026-12-08)
Owner, with People's Feed (the Feed, Friends, Me tabs circled, and the empty foot) and an open trip guide: "Tabs should be
down, find friends should also be in friends tab. I should be able to add an avatar, guides should be similar to the trip
having pictures of the shots when expanded and shots list when collapsed, start expanded, the cover is the drawn one not
compilations of pictures, and if I uploaded pictures for the shot display my picture instead of the online one with
distinction of user right and source". Claude's calls (not yet confirmed):
- **Feed, Friends, Me at the foot** (`PeopleScreen.paintSwitcher`): a pill floating over the page above the tab bar, each
  part its icon and name, the one shown filled in ink; a tap on the one shown goes back to its top; a tap on another closes
  an open guide or person. The title stays "People" (its first tab "Feed" was cut at the screen's edge).
- **The search for people is on Friends too** (`searchBox`), over the lists; a search shows its answer in place of the page,
  with a cross to clear it; Back clears it first.
- **Avatars** (server 0.6, `PUT/DELETE /api/me/avatar`, `GET /u/{handle}/avatar.jpg`; `Social.avatar`, `setAvatar`): a tap
  on your disc on Me (a small camera on it), or Edit profile's Picture, picks a picture with the phone's picker; it is cut to a
  square from its middle, 480 px, without its EXIF. Shown in a circle wherever a person is (profiles, rows, a guide's
  byline); the initial on its tone until it comes, or with none. Kept on the phone per version.
- **A guide's cover is drawn** (`guideCover`): a trip's booklet cover (`Trip.CoverArt`: paper, the disc turning sun and
  moon, the city's skyline when drawn, asked once otherwise), with the title, the days and the sun and moon count (one shot:
  its side of the day and time) on its paper; in the feed card, the open guide and the profile's grid. The photo mosaic went;
  the title is no longer repeated under it.
- **The open guide's shots are picture cards** (`shotCard`, as a trip's book): the photo on the left with the shot's number,
  the time large with its day, the side of the day, the landmark, where the body is and the forecast. **List** in the
  heading folds them to the rows (`guideList`); **Pictures** opens them again. A guide always opens on the cards.
- **Your own photo first**: a published shot names its own photo (`"photo": n`; a trip sends each shot's first photo, up to
  20); a card shows it marked "Taken by @handle" (yours: "Your photo", a camera icon); else the landmark's free photo marked
  with its source and licence ("Photo: … · CC BY-SA 4.0 · Wikimedia Commons", a globe icon); else the moment drawn.
  Guides published before keep their photos unnamed: publish them again for this.
- **Redeploy the server** (Deploy app on fly.io) for avatars and a shot's own photo; until then the app says the server
  needs its update, and every card shows the landmark's photo.

## Decisions for 5.7.2 (2026-12-07)
Owner, with the AI planner's working screen: "I want drawn icons of each stage sliding in from right to left, and other elements roaming around, like sliding buildings, a hover magnifier, a map icon, for each stage". Claude's calls (not yet confirmed):
- **The city slides past** (`PlannerAnim`): two layers of skyline moving right to left (the far one at half the speed), the near one with spires and domes; small muted line icons (a map, a pin, a magnifier, a calendar) drift across the sky.
- **One drawn icon per stage**, in the app's line style (24-unit grid, a 1.6 stroke) on a paper disc in the middle: the old one leaves to the left (320 ms), the new one comes in from the right (620 ms, exponential ease-out, no bounce). Finding the city: a folded map, a pin dropping with a ring where it lands. Claude choosing: a list written line by line, a twinkling spark. Finding the places: the map searched by a magnifier, a pin popping wherever it passed. Working out the light: the body crossing its arc over a horizon with the hours marked (the sun's rays turning; the moon a crescent). Sharing out the days: a calendar whose days are taken one by one.
- **A roamer per stage over the city**: Claude choosing, a magnifier hovers over it and the building under the glass lights in the accent; finding the places, pins drop onto the landmarks as they slide in; the light, the body on the sky's arc with dashed lines to the pins; the days, the pins numbered.
- The stage is the step under way (`steps.size() - 1`: the city is a stage of its own now). (Made beside 5.7.0 and 5.7.1, released after them.) The scene is 168 dp tall (was 150). With animations off it stands still on the stage's icon; it draws only while shown. `PlannerAnimTest` draws every stage at six moments to `app/build/screens/planner-anim-*.png`.
## Decisions for 5.23.0 (2026-12-08)
Owner, with the viewfinder over the Great Sphinx of Giza (a blue upright block on Move): "Once a subject is chosen that has a
3d box from the map, don't show a preliminary subject in the viewfinder. Show the subject itself. When I move in the map, I
don't want the app to update the time to align, I want to move around in the same time, and I want to be able to zoom in the
side map". Claude's calls (not yet confirmed):
- **The subject in its own shape** (`FrameView.ownToDraw`, `ownOutline`, `OwnSubjectTest`): when the buildings are read and
  the subject's own building is mapped (the outline holding the pin, or within 15 m of it), the viewfinder draws its walls
  and roof from where you stand, at the subject's height on its ground, in the subject's blue, instead of the pictogram. A
  building counts when its height is a guess, or within a third of the subject's (a tower's pin on a wide podium keeps its
  pictogram); never wider than 400 m. Its shadow is the outline's. Not in Build the shot (the planning sky).
- **Walking keeps the time** (reverses 3.2.2's "the viewfinder goes to it"): letting go of the joystick moves You and works
  the answers out again, but the time on screen and the shot's moment stay; the bar says "You moved. Same time; from here the
  sun lines up …" and the band (or Lined up) still goes to the new moment. Moving a point on Your shot still gives a new moment.
- **The walk map zooms**: two fingers zoom the small map beside the joystick (zoom 4 to 20); it still follows you.

## Decisions for 5.20.0 (2026-12-08)
Owner, with three screenshots of People's feed on 5.19.0 (a cloudy sky for the Bahrain causeway, a good photo of the Hejaz
station): "The pictures pulled are shit, there is no animations when I open a guide, I don't like it at all, do a better job".
Done with the impeccable skill. Claude's calls (not yet confirmed):
- **Only photos of the landmark** (`Landmarks.strict`, `findArticle`): the feed takes a landmark's photo only from a Wikipedia
  article whose title names it and that stands near it (the article's lead picture is chosen by people); never a Commons file
  found by place or by words, which was any photo taken there. Kept apart from the planner's photos (`s_` keys), which keep
  4.20's wider search.
- **A drawn poster when there is no photo** (`FeedMedia.Poster`): the sky in the moment's light (day, golden hour, blue hour,
  night), the sun or moon glowing at its height, stars at night (the same each time for a place), and along the foot the
  city's own skyline as a dark silhouette when its cover was drawn (`Covers.design`), else a low line of land.
- **Motion** (impeccable's one authored moment, exponential ease-out, no bounce; nothing with animations off): the feed's
  cards rise into place one after another (20 dp, 380 ms, 50 ms apart, the first five); opening a guide scales its card up
  into place (0.94 to 1, 460 ms) and then the picture pushes in slowly (7% over 12 s); a photo fades in as it comes (420 ms);
  the guide's shots rise after its card.
- **Words**: "Friday, Friday 1 Jan" was the weekday said twice (`ShareCard.moment`; the share card too); a guide's words that
  only repeat its title ("Moon behind subject of Hejaz Railway Station") are not shown; the photo's credit is small and quiet
  in its tile's top right corner.

## Decisions for 5.22.0 (2026-12-08)
Owner, after 5.21's People: "Review the rest of the app, and write in very very very short summary before u build". Done
with the impeccable skill (a review of the screen tests' pictures, People left out). Claude's calls (not yet confirmed):
- **A trip's free days are one line**: days in a row with no shot read "Days 4 to 14 · Dec 10 to 20" over "Free days"
  (a 14-day trip with one shot was 13 rows of "Free day"). A single empty day is as before.
- **A trip's shot card draws its moment** until (or unless) its landmark's photo comes (`FeedMedia.Poster`: the sky in
  its light, the body at its height, the city's skyline); it was an empty grey box offline or with no photo.
- **Saved's shots have a picture**: a 56 dp square on each shot with a time (its landmark's photo when kept, else its
  moment drawn); the time on its own line, what it is under it. A shot with no time keeps no mark.
- **Quieter Saved**: the City covers offer is one line with an icon (a tap asks, as the key did); Send as file and Open a
  file are outlined keys with their icons (`Ui.iconKey`, moved out of `PeopleScreen`).
- **Settings' card names** are in sentence case beside an icon (Look, Map, Buildings, Weather, Claude, Sharing online,
  Guides), not spaced capitals.
- **Search says how far only within 300 km**: every row of a search for another city read "4939 km away".
- Then, owner: "Look further in all other screen inside each step":
- **Tags are a dot and a word** (`Ui.tag`: Soonest, Low sun, Golden hour, Closest): the tinted fills read as pills.
- **A height is never cut from its degrees**: "8.0°" and "up" are joined by a no-break space wherever the app says one.
- **A trip's name is said without the dates the planner gave it** (`Trip.shownName`): a trip whose days were changed read
  "Seville, Feb 1 to 5" over "Dec 8 to 12"; its own days are always said beside it (the book's head, its ⋯, Share, the
  Days list: `Window.tripLabel` now always "Name · its days").
- Then, owner: "Look further, dont leave any screen without review" (every picture: landscape, tablet, guides, Readout,
  Almanac):
- **A saved shot's row keeps its bell and one ⋯** (Reschedule, Rename, Remove): three keys squeezed the name onto two
  lines and cut its time. The name is one line.
- **Save the trip's bar is short**: "Trip saved: 2 shots. Reminders 30 min before." with No reminders (three lines were
  cut over the book).
- **Where to stand's choice is two lines**: the choice, then light, lens and on foot, each cut with "…" (was four lines
  under a title); Change as before.

## Decisions for 5.21.0 (2026-12-08)
Owner, after 5.20's feed: "My cameras are at the bottom and out of place, there are no icons, the whole place is a mess.
Revamp the whole thing!!! The whole social thing". Done with the impeccable skill (critique of every People page first:
one plain card per page, the cover's orange disc on everything, keys as outlined words, grey letter discs, cameras last).
Claude's calls (not yet confirmed):
- **Feed, Friends, Me** (was Me, Friends, Find): a social app opens on its feed; a new phone's People opens on Feed (kept
  as `people_tab` 2, 1, 0, so a phone's last tab stays). Find's search and cities are on Feed.
- **One profile for you and everyone** (`PeopleScreen.profile`, `stats`): a banner (a drawn sky at golden hour; the moment
  of their latest guide once it comes, `FeedMedia.Poster`), the person's disc standing over its foot ringed in paper, the
  keys on the right, the name, @handle and line, then four numbers in a row (guides, followers, following, likes; on yours a
  tap on the people opens Friends). Yours: **Edit profile** and **Share** (the server's `/u/handle` page). Theirs: **Follow**
  (filled until you follow; then Following), the friend key (an icon alone until it asks to be accepted), **More** (Block).
- **Your gear** (`cameras`, `gearTile`, owner: "out of place"): right under your profile, a strip of tiles, each its icon (a
  phone or a camera), its name and its reach in mm; the last tile adds one.
- **Guides on a profile are a grid** (`grid`), two to a row: the guide's picture square with its moment on it
  (`FeedMedia` compact), the title, the likes (yours: who sees it). The feed keeps the full cards.
- **Keys have icons** (`iconKey`, owner: "there are no icons"): Follow / Follow back (a person with a plus), Following /
  Friends (a person with a tick), Accept (a tick, filled), Decline, Unfollow, Unfriend (a cross); headings have theirs
  (people, gear, grid, globe). A follower you do not follow is offered **Follow back**; Block moved to their page's More.
- **Discs in colour**: each person's own muted tone from their name, the letter in white.
- **Cities are a strip of posters**: the city at golden hour with its own skyline when its cover was drawn.
- New icons in the CrossPaths style: `ic_camera`, `ic_phone`, `ic_person_add`, `ic_person_check`, `ic_grid`.

## Decisions for 5.19.0 (2026-12-08)
Owner, with People's guides on 5.15.0 (the old grey card circled, "that icon is shit"): "I don't see much improvement, revamp
the whole page, like a social app, feed like cards". Done with the impeccable skill. Claude's calls (not yet confirmed):
- **A guide is a feed card** (`PeopleScreen.guide`, `byline`, `caption`): who made it (their stamp, name, "@handle · City";
  a tap opens their page; yours says "You" and who sees it), then **the picture**, then the like key with the month, the
  title and the guide's own words (two lines). Each thing once. The open guide is the same card made whole, then its shots.
- **The picture is drawn by the phone** (`FeedMedia`, 4:3), never the card the server keeps (cards drawn by older apps
  looked old whatever the app did): a shot's landmark photo (`Landmarks`, as the planner's cards, with its credit), or the
  guide's own result photo when it has one (`Social.guidePhoto`); a trip, up to three of its landmarks as a mosaic. Until a
  photo comes, or with none (offline, a place with no free photo), the shot drawn plain as the share card draws it, at the
  tile's own shape. Written on it over a shade: a shot's time large with its side of the day and day; a trip's shots, days
  and how many sun and moon.
- The server's card stays the picture other apps (X, WhatsApp) unfold from the link.

## Decisions for 5.18.0 and the server 0.5 (2026-12-08)
Owner: "Does my shots save to my account?" (they did not: only the cameras and published guides), then "Do it". Claude's calls
(not yet confirmed):
- **Saved shots and trips are kept in the account** (`SavedSync.java`, `SavedSyncTest`; server `GET/PUT /api/me/saved`, an
  account column, `SavedTest`): one private document `{lines, trips, gone}`. Each shot and trip carries when it last changed
  (`u`, stamped by `Trip.saveLines` / `saveTrips` only for what changed); a removed one leaves its id and time in
  `saved_gone` (forgotten after 400 days), so a removal reaches the other phones.
- **Both ways, offline first**: each pass of the outbox (opening, resuming, a network coming back, every save while signed in)
  brings the account's copy down, merges (every id in either; the newer wins, this phone's on a tie; a removal at or after a
  change wins; this phone's order, the account's new ones after), keeps it and puts it back. Signing in on a new phone brings
  them down; the phone's own shots go up into the account. Saved reloads when shots come in.
- **Not in it**: photos, city covers, reminders (each phone sets its own), the planner's kept ideas. Settings, Sharing online
  says so in a note. Deleting the account deletes the copy there; the phone's shots stay.
- A pass waits for one already running (a save starts one) instead of skipping.
- **Redeploy the server** (Deploy app on fly.io); until then the phone finds no route and changes nothing.

## Decisions for 5.17.0 and the server 0.4 (2026-12-08)
Owner: "I want u to embed the api key into the app". Not done as asked: the repository is public (GitHub's scan has
Anthropic revoke a key committed there within minutes) and a key inside an APK on public Releases is taken with free tools.
Owner agreed to the server instead and set `ANTHROPIC_API_KEY` as a Fly secret. Claude's calls (not yet confirmed):
- **The server asks Claude for the app** (`server/.../Claude.java`, `POST /api/claude/v1/messages`, `ClaudeTest`): the
  Messages API's own body, forwarded with the owner's key; only `claude-*` models, no streaming, `max_tokens` capped at
  16000. **Limits a day** (`RateLimit`, in memory): 60 per signed-in account, 20 per address without one, 600 for everyone
  (Fly env `CLAUDE_PER_*`); over them: "Today's Claude requests are used up. Try again tomorrow, or add your own key".
  An answer slower than 20 s comes as 200 with spaces before the JSON every 15 s (Fly's proxy closes a silent connection).
- **The app needs no key** (`Covers.key`, `Covers.client`, `ClaudeViaServerTest`): with no key of its own the AI planner,
  Debug the plan and City covers ask through the server (`Social.base`, the account's token when signed in); a key typed
  in Settings, Claude ("Your own key (optional)") still goes straight to Anthropic and wins. "Add the key" no longer shows;
  turning City covers on asks for nothing. The planner's note says "Sent to Anthropic through SunWhere's server".
- **Redeploy the server** (Deploy app on fly.io) for the route; until then a plan without a key fails with the server's
  "Not found".

## Decisions for 5.16.0 (2026-12-08)
Owner, with Where to stand (a moon spot 4.3 km out in the Gulf): "A moon shots is still showing places on water"; then, with
Your shot's Change it by asking: "I wrote what I wanted to be changed, it went to the AI planner as a complete plan, that's so
wrong, and when pressing back it pulled a previous result of another AI planner request; once again, the back button is
broken". Claude's calls (not yet confirmed):
- **The ground is read at any distance**: Find the spot read the map's colours only within 3 km, so a spot farther out passed
  as land in silence. Now every spot is read.
- **The soonest on land is picked for you**: when the soonest run was picked by the app (not by a tap) and neither its spot
  nor any other on its line is clear, the runs are tried in time order (up to 24) and the first on land (and not inside or
  behind a building) is picked; the bar says "The soonest spot is on water. The soonest you can stand at: Dec 12."
- **A thin moon shot opens its edit page**: a saved moon shot under half lit could not be worked out again (the planner's
  half-lit rule), so the planner showed the trip's whole plan. A saved shot keeps its own moon (`Idea.minLit` 0 when it was
  thinner than half), and a shot that still cannot be worked out stands as it is, at its own moment (`Planner.fromLine`).
- **Back and Save from Change it by asking come back to Your shot** (`plan_from_shot`), not to the trip's book.

## Decisions for 5.15.0 (2026-12-08)
Owner, with two screenshots of People's guides: "The trip doesn't look good in the public guides, and the shots as well, use
impeccable to enhance. There are too many repeated texts" (marked: "Jeddah, Dec 18 to 22" three times, "Jeddah" and "5 shots"
twice). Done with the impeccable skill. Claude's calls (not yet confirmed):
- **A guide's card says under its picture only what the picture does not** (`PeopleScreen.guide`, `pictured`): who made it
  (yours: Public, Friends only, Link only) and the month; the like key. The title, place and count are on the picture. A guide
  with no picture (friends only, or not come yet) keeps its title, then "N shots · month · who" (the placeholder names the city).
- **The open guide** with a picture sets no title or "city · month · shots" under it (the picture is read out to TalkBack); the
  month joins the author's line; the heading is "The shots" without its count.
- **The trip's card** (`ShareCard.trip`): the name drops the days at its end when they have their own line
  (`ShareCard.withoutDates`: "Jeddah, Dec 18 to 22" → "Jeddah"); the count names the cities only when the title does not; a
  one-city trip's skyline carries no name or count. "Trip guide" stays (5.2.0).
- Not done: cards already on the server are as they were drawn; a guide published again draws the new card.

## Decisions for 5.14.0 (2026-12-08)
Owner, with the viewfinder opened from Now (the Both key circled): "Make the AI planner respect ignored buildings too. That
button should be a toggle: sun, moon, both". Claude's calls (not yet confirmed):
- **The viewfinder's body key cycles Sun, Moon, Both** (`FrameScreen.showing`, `FrameView.setShowing`): its icon and name say
  what shows now (the sun in amber, the moon in violet, both in white); a tap goes on to the next. For a shot it is kept as
  the shot's own body, the other or both (`vf_show` 0/1/2; 4.10's `vf_both` is read once); from Now it starts from Now's choice.
- **The AI planner reads the same ignored list** (`Buildings.ignored`, `setIgnored`, moved out of MainActivity): a spot is
  never ruled out, or warned about, for a building in the way of a subject you said is not hidden. A subject counts within
  150 m of the one ignored (the planner's landmark point and your pin are rarely the same). A plan card's cover warning has
  **Ignore this building** too. A shot left out earlier for a building comes back only when the plan is made again.

## Decisions for 5.13.0 (2026-12-08)
Owner, with three screenshots: "It should be in the same menu, unless I change the height. Group the trips, collapsed by
default. Make Pick the days more clear, it's a main one. I am not sure if the app is considering the subject itself as a
barrier covering the subject, and give me an option to override the building covering." Claude's calls (not yet confirmed):
- **The height is in What is it?**: the separate note went; the chosen line says the height in use and its source ("Tower ·
  205 m, on the map", "Building · about 9 m, a guess (no height mapped)", "… as you set it", "looking it up…"); the other
  kinds say their usual height; **Set the height…** (the last row) opens the height dialog.
- **Days**: Next 2 weeks, Next 6 weeks, The coming year, the choice now when it is a trip or your own dates, **Pick the
  days…** (with the pencil icon), and **One of your trips (N) ›**, which opens the trips in a second list. A trip's name
  already holding a date is said alone (`Window.tripLabel`: the planner names trips "City, Jan 1 to 5").
- **The subject was its own cover**: a building counted as the subject's own only within 15 m of the pin; Kingdom Centre's
  pin on its plaza left its tower out of that. Now also a building within 40% of the subject's height (at most 200 m) of
  the pin and at least 60% as tall is the subject (`Buildings.ownBuilding`, tested).
- **Ignore this building** under Find the spot's cover warning (and on Stand here's refusal, "Ignore it"): the cover is
  ignored for this subject (kept per ~11 m, pref `cover_ignored`), Stand here goes on, Undo in the bar; while ignored a note
  and **Count buildings in the way again**. The viewfinder's and When's cover words are silent for it too. Not done: the
  AI planner still judges covers for itself.

## Decisions for 5.12.0 (2026-12-08)
Owner: "It should be more clear to set dates limits in manual planning, and when I edit a shot from AI planning the
applicable date was outside my trip days. The Back button when opening a shot from friends gets me home, or goes back to
the steps of creating a shot; it should take me back to the user profile or where I came from: the same lesson again".
Claude's calls (not yet confirmed):
- **Days** (`Window.java`, `WindowTest`): Find the spot (on How you want it, above the four pictures, never folded) and
  Build the shot (in its Settings, where Look in was) each have a Days dropdown: Next 2 weeks, Next 6 weeks, The coming
  year, each trip not yet over ("Casablanca · Jan 1 to 5"), and **Pick the days…** (the first day, then the last). Each tool
  keeps its own (`days_find`, the year by default; `days_build`, 6 weeks), as before. Find the spot's words name the days
  ("Not in the next 6 weeks"). Opened from a trip's To plan, Find the spot says the trip's days in a note instead.
- **A trip's shot never leaves its days**: the edit page says "Your trip: Jan 1 to 5 · only these days" over the Day list;
  a plan card's **Any day of the trip…** (was Any date…, 4.4) picks only the trip's days; **Reschedule** of a trip's shot
  offers that trip's days only (else "No other day of <trip> gives this picture"); a viewfinder moment off the trip's days
  asks before saving ("That day is not on <trip>…"). The edit page's own search was already the trip's (checked in
  `ScreensTest.aSunsetPlannedEndsInItsTripBook`); which path the owner took is not known, so every door is closed.
- **Back from a guide's shot** (`openShot(String)`): People is set aside as it was (the guide or the person's page open),
  not closed; Back and Close on that shot (or on When, for a shot with no time) bring it back with its tab; starting a tool
  or a tab forgets it (`from_people`, kept over a restart, which reopens the People tab). `ScreensTest.peopleWithGuides`.

## Decisions for 5.11.0 (2026-12-08)
Owner: "When I select a subject it should tell me what is the guessed height based on info available". Claude's calls (not
yet confirmed):
- **The building under the pin** (`Buildings.buildingAt`, `pick`, tested): when the subject is tapped, dragged or found by a
  search with no height tag, the OpenStreetMap building there (inside its outline, or within 6 m of a wall) is read from the
  OpenFreeMap tile the app already uses for buildings. With a mapped height (or floors) it becomes the subject's height and
  kind (Tower from 80 m, Building from 15 m, else House); with an outline but no height, 9 m (the guess used everywhere,
  about three floors); with none, the kind's usual height stays.
- **One note on the subject step** (`MainActivity.heightWords`, the height icon) says the height and where it came from:
  "42 m tall: its height on the map", "About 9 m: a building with no height mapped, guessed", "About 30 m: a guess for a
  building, set what it is below", "… as you set it" (the viewfinder's Height), "Looking up its height on the map…" while it
  reads. The source is kept (`subject_hfrom`). What is it? sets the kind's usual and says it is a guess.
- Not done: the planner's own heights (4.7 already says their source on each card); Line up a street's far end (no height).

Owner, the same day, with "Riyadh, Kingdom Tower" answered "Nothing found": "Search is shit, it should give me multiple
results grouped by country or city, I was unable to find the subject I wanted, and it should be smarter to detect the city
I am interested in". Claude's calls (not yet confirmed):
- **Why nothing**: Nominatim matches the map's own names, and the map calls it Kingdom Centre; it also has no "Big Ben"
  in London (the map's Elizabeth Tower).
- **Three searches at once** (`Places.searchBoth`): **Wikipedia** (articles with coordinates; their description, "Skyscraper
  in Riyadh, Saudi Arabia", gives the kind, the city and the country) for the famous names; **Nominatim** (10, with
  addresses, in English) as before; **Photon** (komoot's OpenStreetMap search, free, no key, 15) for loose names and
  typos. Merged in that order, each place once (anything within 30 m, the same name within 300 m, or a map place within
  150 m of a Wikipedia one, whose height tag it takes); a Wikipedia place takes the map's city beside it. Bus stops and
  platforms left out.
- **Grouped by "City, Country"**; **the city named in the words** comes first, then a country named (accents and commas
  ignored), then by the best answer; the city's own article last in its group. A row says how far, what the map calls
  it ("Skyscraper", "Mall") and the district. The credit names the three.
- The AI planner keeps Nominatim alone for its landmarks (a loose match could move a landmark).

## Decisions for 5.10.0 (2026-12-08)
Owner, with four phone screenshots: "it says sun while it's a moon shot; Change is broken; when the AI planner starts from
a trip it doesn't start from the beginning and you can't change the pre-selected settings; What do you want to shoot is
broken, the keyboard keeps disappearing; and fix the findings from Ali's run for the social features". Claude's calls (not
yet confirmed):
- **A moon shot's edit page says Moon**: when a saved shot and the idea kept for it disagree (body, side), the shot wins
  (`Planner.fromLine`); the four ready-made pictures take the shot's body colour, not the app's accent (`Presets`).
- **The planner from a trip**: **Change** (the form) works again: it called Back, which does nothing on a trip's plan;
  Back from that form returns to the plan. The form names the trip's own city (`PlannerScreen.tripCity`), not the city
  typed last; a trip with nothing to plan opens on the form.
- **Home's ask box keeps the keyboard**: the keyboard changes Home's bottom inset, and every inset change rebuilt Home,
  replacing the field. Now only the padding follows the foot; a rebuild for any other reason keeps the words and the focus.
- **People, from Ali's run** (5.7.1 report): a **person's page** (a tap on anyone's row: their cover, line, figures, Follow /
  Following and Ask to be friends / Asked / Friends / Accept, their guides, Block; you open Me), over a new server call
  `GET /api/people/{handle}/guides` (public guides; friends-only ones for a friend; all for yourself); **Find's rows say where
  you stand** (from your network); **Friend is "Ask to be friends"**, then "Asked" (a tap cancels); Unfriend and Block ask
  first; **the tab bar stays** (the message bar had brought the page over the tabs and the tabs were hidden under it);
  **Make an account keeps what was typed** on a taken name or a short password and says why in the dialog, and asks
  before making an account with no email ("a forgotten password cannot be reset"); **your own guide's heart is a count**.
- Left for the owner: shots belong to the phone, not the account (Ali's last finding).
- **Redeploy the server** for the person's guides (the page shows "Guides" empty with an older server). The server tests
  could not run here (Maven Central refused the session, 429); the server code compiled.

## Decisions for 5.9.0 (2026-12-07)
Owner: "use impeccable to animate the Home screen too" (after the planner's 5.7.2 scene). Claude's calls (not yet confirmed):
- **One entrance, once a launch** (`HomeScreen.entrance`, `pose`): the cover's disc swings down into its corner from past the
  screen's edge on a slight arc (900 ms), and Home's rows settle in from the top, each faded up and lifted 14 dp into place
  (460 ms, 28 ms apart, the last starting by 440 ms); exponential ease-out, no bounce. Coming back to Home (a tab, Back, a
  restart of the screen) shows it still: Home is where you work from, so it never makes you wait twice.
- **A press answers**: a tool's row sinks a little (98%) and its icon steps 5 dp towards where it leads; both come back on
  letting go.
- With animations off nothing moves. The frames are drawn by `HomeMotionTest` to `app/build/screens/home-entrance.png`, and
  it checks every row ends fully shown and in place.

## Decisions for 5.8.0 (2026-12-07)
Owner: "I want the AI planner to try harder, and widen the search much more; also I asked it to find a famous street and
when the sun/moon lines up, it was not able to do so; additionally I want it to self learn from user planned shots in the
future as well". Claude's calls (not yet confirmed):
- **Streets** (`Idea.street`, `toLat/toLon`, `Planner.streetDays`, `streetWhy`): Claude may give a straight street, avenue,
  bridge or path with both ends of its straight stretch (`street`, `street_end_lat/lon` in the schema); the app finds the
  moments the body stands straight down it (`Astro.searchAll` from either end towards the other), in the height range,
  rising or setting. You stand at one end; the far end is the shot's subject; it is saved as a Line up a street shot.
  No view or ground check (the street is the view), no Height or Edit keys on its card. When it does not line up on the
  trip's days, Left out says the next dates it does ("next May 28 and Jul 12"). `PlannerStreetTest` (42nd Street in late May).
- **Trying harder**: Claude is asked for 8 to 16 ideas (was 4 to 12) and told to offer several angles; an idea that fails as
  asked, even with the camera's whole range, is tried once more by itself, widened (any height from the horizon to 20°, on
  the top or middle: anywhere behind it, any distance the camera frames), **its light kept** (a sunset stays a sunset); the
  plan's note says how many were widened. A spot's view is checked on up to 20 days an idea (was 8).
- **Learning from your shots** (`Taste.java`): with every new plan Claude is sent, as words, up to 12 shots planned by hand
  (saved from the three tools; not the planner's own, which keep its idea), the plan's city first: the subject, its kind and
  height, sun or moon, the side of the day, how high, how far, behind the subject or behind you, the tool. Claude is told to
  lean its ideas that way unless the words say otherwise. Nothing is trained; it stays on the phone except in that request.
- **A quick edit of a planned shot** (owner, with How you want it's four tiles: "show these 4 options for a quick edit of
  the shot from the AI planner"): the edit page starts with the same four pictures (`Presets.java`, shared with Find the
  spot). A tap sets the side, where it sits and the height: on the top or middle the distance where the body stands at the
  choice's middle height, moved to the nearest that works on the trip's days; Sunset behind takes the evening; the answer
  under them is worked out again. The one the shot is now is ringed. Not on a street's card (it has no Edit).

## Decisions for 5.7.1 (2026-12-07)
Owner, with the Debug page of a Seville plan that kept two of eight ideas: "i dont believe it was not able to find only two
shots there is something wrong". That plan was made before 4.27 (its working has no "moved along the line" or "whole range
tried"), but two causes were still there. Claude's calls (not yet confirmed):
- **A narrow street is not a building**: the map's colours judge a 25 m square, and in an old town most of it round a street
  is roofs, so nearly every street spot read "inside a building". When the buildings' outlines could be read they decide
  alone (`Ground.inBuilding`), in the planner and in Find the spot; the colours only when they could not.
- **A wider search round a blocked spot** (`Planner.alternates`, `ALONG_TRIES` 6 → 30): on the horizon, behind you or at any
  height, every 30 m or so of the distances that work, nearest first, and a little to either side of the line (1.5° and 3°
  on the horizon, the body just beside the subject; 5° and 10° behind you). The checks are remembered per place (~10 m) while
  a plan is made, so the days that share a place are not checked again. On the top or middle, unchanged (it must be on the line).
## Decisions for 5.7.0 (2026-12-07)
Owner, with People's Me and Find on the phone: "This is too plain.. use impeccable and other app development skills to improve all
social related pages and feature, the share card". Done with the impeccable skill, in the app's own Pocket-map vocabulary (no new
colours, fonts or controls). Claude's calls (not yet confirmed):
- **Me is a booklet cover of you** (`PeopleScreen.renderMe`): the paper card with the body's quarter disc in its corner
  (`CornerDisc`), your initial as an ink stamp, the name at 28 sp, @handle, your line, Edit profile; at its foot a ruled strip of
  three figures (guides, cities, likes) between hairlines, and one line "0 followers 1 following 0 friends ›" that opens Friends.
  Then Your guides, then Your cameras.
- **A guide is a card** (`guide`): its share card across the top at 16:9 (the shape it is drawn in, so it shows whole, `Wide`), the
  title, where and who, shots and month, the heart. Until the picture comes, or for a friends-only guide (none on the web), a
  placeholder cover: the paper, the disc, the city on a ruled line (`PlaceholderCover`).
- **Friends**: requests stand apart in a panel at the top ("1 person asks to be friends", Accept in the accent, Decline); an empty
  page draws the store's three points (`ThreePoints`) over its words and a filled **Find people**. Keys are 48 dp.
- **Find**: the cities are booklet covers two to a row (name large at the foot, guides under it, the disc in the corner); an open
  city has a Back key beside its name. Notes replace the grey sentences when a list is empty.
- **An open guide**: the picture whole, the title at 28 sp, "city · month · shots", the author between rules with the heart, and
  each shot numbered with its body, its side of the day and day, and its time in large figures.
- **The share card** (`ShareCard.shot`): the picture fills the left half to the edges (the story: a square on top); the paper
  half has the disc in its corner, the place, the title on a rule, then the **time set large in the body's colour**, the day and the
  side of the day ("Sunset · low, 3° up", `ShareCard.moment`), and the mark (three points on one line) with the name at the foot.
  With no photo the picture is the shot drawn plain (`scene`): a sky toned by the light, the horizon, the subject as a dark tower,
  the body at its height behind it. The trip card keeps its layout and takes the new mark.
- Not done: the trip card's own redesign, a published guide's page on the server (it shows the new card once republished).

## Decisions for 5.6.0 (2026-12-06)
Owner: "Can u make the email reset?". Claude's calls (not yet confirmed): an account may have an **email** (optional at **Make an account**, or Settings, Sharing online, **Add an email**). **Forgot password** (in **I have an account**) mails a six-digit code (`POST /api/accounts/forgot`, 30 minutes, five tries, three mails an hour to an address; it answers "sent" whether or not an account has the address); the code and a new password (`/api/accounts/reset`) give the account back with a new token and end the old one. Mail goes out through **Resend**'s HTTP API (`Mailer`): the server needs `RESEND_API_KEY` and `MAIL_FROM` (Fly secrets; a sender on a domain verified in Resend, or `onboarding@resend.dev` which only mails the Resend account's own address); without them reset says it is not set up. Tested with a sink (`ServerTest.aForgottenPasswordIsResetByEmail`). The app is not compiled here.

## Decisions for 5.5.0 (2026-12-06)
Owner: "Why does the app generate password for the user, not the users choosing their own passwords? change it". Claude's call (not yet confirmed): **Make an account** asks for a name and a **password** the person chooses (8 to 100 characters); **I have an account** signs in with the name (or handle) and that password. The server keeps the chosen password hashed exactly as typed (`password` in `POST /api/accounts` and `/recover`); no recovery code is made or shown for it. An older app that sends no password still gets a generated code, and a code already given keeps working (`Store.recover` tries both). Not done: changing a password, an email to reset it. Redeploy the server first. Not compiled here.

## Decisions for 5.4.2 (2026-12-06)
Owner, with the "Save it to your shots and open it?" box over a guide's shot: "it doesn't look right, and has stupid option, u are asking to save a shot before I see". Claude's call (not yet confirmed): a shot tapped in a People guide opens at once as Your shot (`MainActivity.openShot(String)`), saved nowhere; Save on Your shot keeps it, Back and Close go Home. The question stays only for a shot or file that arrives from outside the app (a link, a `.sunwhere` file). Not compiled here.

## Decisions for 5.4.1 (2026-12-06)
Owner: "My camera settings should be in the profile as well". Claude's call (not yet confirmed): Me has **Your cameras** (under the numbers, above Your guides): each camera a row (name, what it is, its range in full-frame mm) that opens the camera form, and Add a camera. It is the planner's own list (`Cameras`, kept in the account), and the form is shared (`CameraDialog`, moved out of `PlannerScreen`). Not compiled here; run the screen tests.

## Decisions for 5.4.0 (2026-12-06)
Owner, with three screenshots of People: "interface is so poor, improve and enhance and enrich", and "the link when pressing a saved shot takes me to the Web, while am already in the app". Claude's calls (not yet confirmed):
- **People is richer** (`PeopleScreen`): Me has an avatar, name, handle, bio, a ruled grid of six figures (guides, cities, likes, followers, following, friends) and **Your guides** (`GET /api/me/guides`: every guide of yours, any level); Friends has person rows with an avatar and a named key (Accept, Follow) and an empty state; Find has a boxed search, the feed and the cities; a guide row has its card as a thumbnail, its city, who, how many shots and a heart key with the count.
- **A guide opens inside the app** (`renderGuide`): its card, title, who made it, the like key, and its shots as rows; a tap on a shot opens it as a link does (offered to save, then Your shot). The web page is one key at its foot (none for friends-only). Back: an open guide closes onto its list first.
- Not compiled in the session (no Android SDK); the screen tests were updated by reading, run them.

## Decisions for 5.3.1 (2026-12-06)
Owner: the share link (`qawalah.github.io/SunLighn/s/`) was always 404 (GitHub Pages was never switched on), "Serve it from fly".
Claude's call (not yet confirmed): the page that hands a shot's code to the app is served by the server at `/s/` (`open.html`, the
same page as `docs/s/index.html`); `ShotLink.PAGE` is `https://sunwhere.fly.dev/s/` and the manifest takes that host too; the old
github.io links are still read. The server's guide pages open shots through `APP_LINK`, which now defaults to its own `/s/`.
The address in the app is fixed to sunwhere.fly.dev (not Settings' server address). Links made before 5.3.1 stay dead unless Pages is on.

## Decisions for 5.3.0 (2026-12-06)
Owner: "I don't see an option to publish trips". Claude's call (not yet confirmed): a trip's **Share** key (the open book's head) has a
third choice, **Publish online**: the trip is one guide on the server (its shots in time order, at most 20; public, friends or link
only; take it down), offline first like a shot (`Social.publishTrip`, outbox key `trip:<id>`, `Social.sendTrip`; the shots are looked
up again when it is sent). The guide's card is the trip's picture (`ShareCard.trip`), its photos the first three of the trip's shots.
Shots with no time and landmarks to plan are left out. Not done: a "published" mark on the shelf's cover; a trip published again after
its shots change goes up again only when Publish online is pressed.

## Decisions for 5.2.2 (2026-12-06)
Owner: "Do not done" (5.2.0's: the open book's head and Saved's city banners still used the banner picture). Claude's calls
(not yet confirmed):
- **Both are drawn from the kept design** (`Trip.CoverArt`, its words' share set per place: 0.56 on a trip's cover and the
  book's head, 0.40 on a city's banner): the disc in their own top corner, each landmark at its own shape. The book's head
  is 120 to 184 dp tall and turns sun and moon like the shelf's cover; a city's banner is the sun's disc (the moon's when its
  first shot is a moon one).
- A city drawn by the older prompt keeps its old picture until it is drawn again (once, by itself, as 5.2.0); **Make covers**
  counts and draws those too. While drawing, the banner is the plain cover with "Drawing the cover…" (`Covers.blank` went).

## Decisions for 5.2.1 (2026-12-06)
Owner: "For now make the user able to recreate cover, to be later limited to the admin in the server only and app logged in
as admin". Claude's calls (not yet confirmed):
- **Redraw the cover** is offered on a trip's cover (press and hold: Rename or delete, Redraw the cover), in the open trip's
  ⋯, and as before on a city's press and hold in Shots. It asks for the Anthropic key first when none is kept, says so with
  no network, and the card says "Drawing the cover…" small in its corner while Claude works (`Trip.redrawCover`).
- **One gate**, `Covers.canRedraw`: true for everyone now; the admin-only rule waits for the server (ROADMAP.md).

## Decisions for 5.2.0 (2026-12-06)
Owner, with Saved's trip shelf on the phone, upright and on its side: "the corner is not correct, the buildings are a lot,
focus on less buildings and more representative main ones, make the buildings recognisable; no need to repeat Trip guide
every time, but keep it when shared; reserve places for the texts: the city on one line, the date on the next, the number
of sun and moon shots; the sun and moon to rotate every 3 seconds if there are both; the landscape size is too big".
Claude's calls (not yet confirmed):
- **A trip's cover** (`Trip.cover`, `Trip.CoverArt`): the disc is a quarter circle in the card's own top corner (it was the
  banner's disc, cut at the picture's top); the left 56% is the words' own place: the trip's name on one line (shrinking to
  15 sp, then "…"; a date at its end, "Casablanca, Jan 1 to 5", is left off since the next line says it), the days ("Jan 1
  to 5 · 5 days"), then "2 sun · 1 moon shots" in the bodies' colours. "Trip guide" went from the card; it is on the
  picture shared out (`ShareCard.trip`). The card is 148 to 184 dp tall (half its width), so on its side it stays a card.
- **Sun and moon both**: every 3 seconds the other body sweeps round the corner like a hand round a dial (0.7 s; at once
  with animations off). The moon is violet with four soft craters.
- **Fewer, truer landmarks** (`Covers.claude`): two or three (the one or two a visitor names first, at most one minor),
  each described in `features` before it is drawn, 40 to 160 points, real proportions; at most four low fillers, or none.
- **The design is kept** (`files/covers/<city>-2-v2.json`, `Covers.design`, `Covers.skyline`): the trip's cover draws the
  skyline at its own size in the right part, each landmark keeping its shape. A city drawn by the older prompt is drawn
  again once (about 2 US cents a city, on the owner's key); until then its trip shows the disc and the line only. Saved's
  city banners are the same picture as before.
- Done in 5.2.2: the open book's head and Saved's city banners.

## Decisions for 5.1.6 (2026-12-06)
Owner, asked what the 5.1.4 critique found on the upright phone: "Fix and release and give me instructions to run Ali on a real
phone". Claude's calls (not yet confirmed):
- **Home fits above the tabs again**: How it works and Which mode? ran under the tab bar with Continue showing. They sit on the
  **Manual planner** heading's row now, where the modes they explain begin; the heading is in sentence case in every design (the
  spaced capitals went).
- **Keys a finger can hit**: a small key (`Ui.IconButton.small`: the ?, the three dots, Saved's bell, clock and bin) is 48 dp,
  was 40; it has no disc, so only its touch area grew. The three dots on Readout's panel 48 dp, was 36. The viewfinder's 44 dp
  keys (discs) stay.
- **The map's sun badge keeps clear of the credit and the scale** at the map's foot, and its time goes beside the badge when
  above it would sit on the subject's dot or name.
- **Ali on a real phone**: `docs/ali-on-a-phone.md` (adb over USB from the PC session, two rounds, the report's place).

## Decisions for 5.1.5 (2026-12-05)
Owner: "Run the full impeccable critique on 5.1.4 and fix". The critique ran as the skill's full protocol: two separate
assessments (A, a design review of the screen tests' pictures, phone, phone on its side and tablet; B, the detector and
measurements: the detector reads only web markup, so on this Java app it found nothing, and the browser step does not apply).
Score 25/40. Claude's calls (not yet confirmed):
- **Today answers before it charts** (P1: the biggest thing on tablet Home was a chart): one line first ("Sunrise tomorrow
  at 7:50 AM", "Golden hour from 2:53 PM", "Golden hour now · sunset in 40 min"), then the times, then the chart, no taller
  than 260 dp; Today no longer stretches to the screen's foot (it scrolls when it is longer). "Where the map is" reads "For
  the place on your map".
- **Build the shot on its side folds as on the phone** (P1: every setting was open beside the picture and When was cut,
  "Tomorrow to De…"): the Settings row and Done are back; open, the settings take the answer's place. Beside the picture
  When takes the column's width and Stand here sits under it. This replaces 5.1.0's "nothing folds".
- **The viewfinder's keys follow the lens in a tall side column** (P1: about 600 dp of nothing between them on a tablet):
  from 640 dp tall (`FrameScreen.TALL_SIDE_DP`) they sit under the lens; a phone on its side still pins them to the foot.
- **The rail's tabs start at the top** (P2: they floated in the middle of a tall rail).
- **An hour on the viewfinder's path is drawn whole or not at all** (P2: "1:00 PM" cut at the picture's edge), and further
  from the body (its "Lined up" tag).
- **Smaller**: When says nothing about "no time in the coming year" while it is still working it out; the Sun-or-moon
  guide's drawn key reads "Stand here" (it looked like a second Next over the real one).
- Not done: small touch targets (the 36 dp three dots, 40 dp small keys), the trailing " ·" in a few lines, Build the shot
  on an upright tablet (dark bands round the picture), Today's chart cut at the foot of a short tablet window (it scrolls),
  "MANUAL PLANNER" in capitals (done in 5.1.6, with the 40 dp keys). Not seen on a real tablet.

## Decisions for 5.1.4 (2026-12-05)
Owner: "Do the not done and release" (5.1.3's: Settings and the other pages in two columns on a tablet; 5.1.1's: Saved's
shelf as a grid). Claude's calls (not yet confirmed):
- **Settings in two columns** when the room beside the rail is at least 840 dp (`SettingsSheet.TWO_COLUMNS_DP`: a tablet on
  its side; an upright tablet and a phone on its side keep one column): Look, Map, Buildings and Weather on the left; Claude,
  Sharing online and Guides on the right; the page up to 1040 dp, centred (`TWO_MAX_DP`).
- **Saved's shelf as a grid** from the same room (`Trip.GRID_DP`): the trips' covers two to a row, an odd last one keeping
  its width, the shelf up to 1040 dp; New trip… under them across the page. An open trip is the booklet as before.
- **Kept one column**: Saved's Shots, People and the AI planner: lists and forms read down, and a second column would split
  what belongs together.
- `TabletTest` checks both (Claude's card beside Look; two covers side by side). Not seen on a real tablet.

## Decisions for 5.1.3 (2026-12-05)
Owner, with Home on a tablet on its side (the lower half marked empty): "Be unbiased and criticise this, use impeccable
critique for the landscape mode and tablet and improve". The critique (one pass, in this session): Home on a tablet was the
phone's contents in a booklet's width, half the page empty and the two columns uneven; the guide on a tablet was a phone's
card in a big window; Settings and the other pages are a 640 dp column (kept). Claude's calls (not yet confirmed):
- **Today on a tall Home** (`TodayPanel.java`, `HomeScreen.TALL_DP` = 560): when the wide Home has a window at least 560 dp
  tall (a tablet either way; never a phone on its side), the page takes the screen's height and its foot is **Today** where
  the map is (or where you were last on Now): the sun's and the moon's day across the hours over the horizon, golden and blue
  hour marked along it, now; and Sunrise, Golden hour, Sunset, Moonrise or Moonset (", tomorrow" when not today) and the
  moon's % lit, in the phone's time. A tap opens Now. It answers first, as Home should, instead of padding.
- **A guide on a big upright window** is a centred 560 dp column, the picture up to 42% of the window's height, the words
  larger, all of it in the middle of the screen.
- **A resized window** (split screen dragged, a fold) fits the map and the sheet again on the root's own layout pass, not
  only on the configuration change (which can come before the new size).
- Not done then (done in 5.1.4): Settings and Saved's shelf in two columns on a tablet; not seen on a real tablet.

## Decisions for 5.1.2 (2026-12-05)
Owner: "Make sure the app is compatible with tablets as well and multiscreen situations". Claude's calls (not yet confirmed):
- **The layouts follow the window, not the phone** (`Ui.windowDp`). **Wide** (`Ui.wide`) = the window at least 560 dp across
  and either wider than tall or at least 640 dp across: the rail, the map's side panel, the pages' column, Home's two columns
  and the trip's booklet. So an upright tablet has them, and a phone's split screen (about 400 dp) keeps the phone's layout.
  **Sideways** (`Ui.sideways`) = wide and wider than tall: only then do the viewfinder, Build the shot and a guide put the
  picture beside their controls (an upright tablet keeps the picture over them). The viewfinder's picture is landscape when
  the window is (`Ui.landscape`), whatever the phone's turn.
- **Measures on big screens**: Home's wide page is at most 1040 dp, centred (`HomeScreen.WIDE_MAX_DP`); the open booklet
  at most 1120 dp (`Trip.SPREAD_MAX_DP`); pages stay 640 dp.
- **A short window** (a split screen under 560 dp tall, upright layout): the viewfinder's picture keeps its share and the
  controls under it scroll (`FrameScreen.SHORT_DP`).
- **Resizing** (split screen dragged, a freeform window, a fold opened) lays the screen out again without a restart, as
  turning does; Home and the trip book also when only the width changed. The manifest is resizeable, with a 320 dp floor,
  and `keyboard|navigation` join `configChanges` (a keyboard or mouse plugged into a tablet restarts nothing).
- **Settings, Screen: Upright** holds on phones only (`Ui.tablet`: smallest width 600 dp): Android ignores a fixed
  orientation on large screens and in split screen anyway.
- **Devices without GPS, a compass or a touch screen** can install it (`uses-feature required=false`): location, the
  compass and the camera were already optional in the code.
- **The camera in AR on a tablet**: its picture comes upright for the device's natural way, which is on its side on most
  tablets; `CameraFeed.fit` now works from that natural way (it assumed a phone). Not seen on a tablet.
- Tests: `TabletTest` (an upright tablet, a tablet on its side, a split screen, a window resized). Not seen on a real tablet.

## Decisions for 5.1.1 (2026-12-04)
Owner, with three phone screenshots of 5.1.0 on its side: the ? keys in Settings "a lot of bad alignments, even in portrait";
Home "a very lazy implementation, remove the 3rd pane, make a better alternative"; the trip book "also lazy, a 3 pane can be
good looking like a booklet, think of better ways for the landscape mode". Claude's calls (not yet confirmed):
- **The ? follows its words** (`SettingsSheet.named`, `nameLine`; `Ui.withInfo`): every setting is its name with the ? right
  after it, then its control across the whole card; a dropdown's own small label is hidden there (`Ui.unlabelled`: the name is
  said above it, the label kept for TalkBack and the list). The same in Line up a street's and Find the spot's slider heads
  (Sun height, Distance, Lens: the name, its ?, the value at the row's end, `Ui.fillEnd`). A switch's part stays on one line
  (it shrinks; "Pocket map" was cut).
- **Home on its side is one page beside the rail** (`HomeScreen.buildWide`): a masthead (the name, the cover's words, a small
  Sun / Moon, the disc in its corner) over one rule, then the contents in two columns, as a booklet's contents page: what you
  want to shoot and the AI planner (How it works, Which mode? under it) on the left, the manual planner's three tools and
  Continue on the right. All of it shows without scrolling. 5.1.0's cover pane went.
- **An open trip on its side is an open booklet** (`Trip.setSpread`): two pages on a desk with a fold between. The left page
  (42%): Back, Share and ⋯, the trip's name and days (or its cover with the skyline), Change the plan and the maps. The right
  page: the days and their shots, To plan. Each page scrolls on its own; opening a trip turns the right page in from the fold.
  The shelf and Shots stay one column. (`MainActivity.fitPages` lets the trip spread across the room: `Trip.fit`.)
- Not done: Saved's shelf as a grid, Settings in two columns on its side.

## Decisions for 5.1.0 (2026-12-04)
Owner: "I want a landscape mode, think thoroughly and make a proper one". Claude's calls (not yet confirmed):
- **The app turns with the phone** (`screenOrientation="fullUser"`: the phone's rotation lock is obeyed). This reverses
  3.23's "Portrait only" (B-06). The activity keeps `configChanges`, so a turn never restarts it: `onConfigurationChanged`
  lays the same views out again (the step, the sheet, the viewfinder's time, a guide's page all stay). Settings, Look,
  **Screen: Turns / Upright** (`portrait_only`) keeps it upright for those who want that.
- **Wide** (`Ui.wide`: wider than tall) changes the shape, not the screens:
  - The **tabs are a rail** on the left (`TabBar.setRail`, 80 dp), the same five, the shown one marked the same way.
  - **Map steps**: the step bar and the sheet are a **column on the left** (46% of the room, 340 to 460 dp; `Sheet.setSide`:
    no pulling, the whole sheet scrolls), the map takes the rest at full height, its keys on its right. The bar that says
    what happened sits at the map's foot.
  - **Home** is two panes: the cover (name, disc, words, Sun / Moon) on the left, the ask box and the cards on the right.
  - **Pages** (Saved, People, Settings, the AI planner, search) keep a column no wider than 640 dp (`Ui.PAGE_MAX_DP`),
    centred beside the rail. A **guide** puts its picture beside its words, the dots and keys in one row under them.
  - **Build the shot**: the picture on the left, the settings and the answer (When, Stand here) together in a scrolling
    column on the right: nothing folds, since there is room for both.
  - **The viewfinder**: the picture on the left at the screen's full height, every word and scale in a column on the right
    (scrolling when short), its keys pinned at the column's foot. The phone on its side is the camera on its side: the
    picture turns to a landscape frame (Turn still swaps it). Walking and Calibrate open in that column. In AR the camera's
    picture is turned for the screen's rotation (`CameraFeed.fit`).
  - Dropdown lists and the map look open as a centred card, not across the whole width.
- The system bars beside the screen (a phone's navigation bar on its side) are kept clear (`insetLeft`, `insetRight`).
- Tests: `LandscapeTest` (eight: turning, Home, the map column, Your shot and the viewfinder, Build the shot, the pages, a
  guide, a turn mid-tool and back). Not seen on a phone: the camera's turned picture in AR.

## Decisions for 5.0.1 (2026-12-04)
Owner, with How you want it on the phone (the four choices as viewfinder pictures, "Lined up" tags over them): "Make the
graphics much simpler, no need for viewfinder views, and you're showing lined up pill that is taking a lot of space".
Claude's calls (not yet confirmed): each ready-made choice is a plain drawing (`presetPicture`: a horizon, the subject as a
slim block, the body in its colour where the choice puts it; Lit by low sun draws the subject lit and the light coming in),
56 dp tall, no labels. The viewfinder picture under More choices went too; the summary line says the choice.

## Decisions for 5.0.0 (2026-12-04)
Owner, after "What other can be implemented to reduce difficulties?" (seven proposals): "Implement all except hiding people
tab, Make it version 5 for me to test". Claude's calls (not yet confirmed):
- **One question on Home** (`Ask.java`, tested `AskTest`; `HomeScreen.askBox`): "What do you want to shoot?" under Sun / Moon.
  "now" opens Now; a city with dates or days ("Seville, Dec 20 to 23", "3 days in Amman", "trip to Lisbon") opens the AI
  planner filled in (a date already past is next year's); a street word opens Line up a street and anything else Find the
  spot, each with the search run on the place; "at sunset", "the moon over…" set the body and the light and are left out of
  the search. The cards stay under it. With Continue showing (Pocket map) the tagline gives way so all fits above the tabs.
- **Ready-made choices on How you want it** (`MainActivity.findPresets`): four pictures, Sun on top, Silhouette, Sunset
  behind, Lit by low sun (moon: Moon on top, Moonset behind, Moonlit); the one matching the choices is ringed. Every other
  choice folds under **More choices ▾** (a summary line when folded).
- **Heights in words** (`Fmt.heightWord`, `Fmt.heights`): "low, 2° up", "Low to medium · 3° to 15°": on the horizon, low (6°
  or less), medium (to 20°), high.
- **Undo, not "are you sure?"**: Remove (a trip's shot) and Delete trip act at once; the bar offers Undo (and, for a trip,
  Keep the shots). A trip's photos go 12 s later unless undone. Replace / New shot stays a question (owner: several angles).
- **Saving a trip turns its reminders on** (30 minutes before each shot); the bar says so with **No reminders**; Android's
  notification permission is asked once.
- **Weather picks the day** (`Planner.preferWeather`, `Weather.blocking`): a planned shot whose forecast looks bad or cloudy
  moves to a day of its run with a better sky, keeping 90 minutes from the others and clear of your plans; the plan's note
  says which moved and why.
- **Guides are tips** (`MainActivity.tipOnce`): the first time a mode starts, or Your shot shows, one line in the bar says what
  to do there, with **How it works** (the whole guide) and, on a tool's first map, **Use my location**. The viewfinder keeps
  its guide; the decks stay in Help, Settings and Home.
- **Change it by asking on Your shot** (`addAskClaude`): a shot in a trip has "Make it later, earlier, closer…"; the words open
  the AI planner's edit page for that shot and are asked of Claude there (`askOne`); nothing changes until Save to the trip.
- Not done: the People tab stays (owner); asking on a shot that is in no trip.
## Decisions for 4.31.0 (2026-12-02)
Owner, with the unslop skill (by @heydamir) installed: "Make an alternative improved theme using the skill", then, of the
proposal (an audit and a direction called Almanac), "Build Almanac and release". Claude's calls (not yet confirmed):
- **The audit** (light slop): about 25 text sizes and weights 300 to 700, tracked capitals (Settings' card titles, Home's
  Manual planner), spacing off a 4 dp grid (6, 10, 14, 22), the accent on every selection, and the system blue and green.
- **Almanac is a third Design**, not a change to the other two: a printed sun-and-moon almanac and a photographer waiting
  at dusk. Character: exact, patient, a little warm. Graphite surfaces day and night (`#F4F4F2` / `#141415`), hairlines,
  You a toned blue, warnings a toned red. The accent (the body's amber or violet) is kept for the main key, the line and
  the moment; tabs, switches and the tab bar mark the selection in ink. Capitals and tracking go (sentence case).
- **Done centrally** in `Ui`, so every screen follows without its own code: `Ui.text` and notes snap sizes to the scale
  (the nearest, the smaller on a tie, so nothing outgrows its room), `Ui.font` draws 700 as 600 and 600 as 500, `Ui.dp`
  snaps whole values above 4 to the 4 dp grid (the smaller step). Text sized elsewhere by hand is not snapped.
- **Mono figures**: IBM Plex Mono (SIL OFL, licence beside it in `assets/fonts`) for When's soonest time, a trip's and a
  plan's card times, and the viewfinder's time. The APK grows by about 270 KB.
- **The horizon mark** beside those moments; on a plan card it takes the place of the small sun or moon icon.
- The map is graded grey (Readout's), so the line and the moments lead. The viewfinder's scene is unchanged (it is the
  moment). The Home cover keeps its disc. Pocket map stays the default.
- Not seen on a phone: the screen tests' pictures only (`ScreensTest.designs`, `30-almanac-*`).

## Decisions for 4.30.0 (2026-12-02)
Owner, after asking what would make the app less difficult (five answers): "Keep the replace/or new, it is good for me cuz i
might want multiple angles"; then "Go ahead with building, all recommendations and release". Claude's calls (not yet confirmed):
- **A trip's shots live in its book**: Saved's Shots lists each trip as one row ("In your trips": its name, days and count,
  a tap opens its book), then only the shots of no trip ("Shots by themselves"). Replace / New shot stays; **New shot** of a
  trip's shot joins the same trip and city (another angle). A trip's shot card in its book has **Remove** (trash, asked
  first: it goes with its reminder and photos), since Shots no longer lists it.
- **The edit page leads with three plain choices**: Sunset / Sunrise, the **Day** (a dropdown of the days it works) and
  **Closer / Farther** (the distance by about a third, `setDistance`); the body, the side, where it sits, the sliders and
  the subject's height fold under **More choices** (`editMore`). The answer and Save to the trip follow as before
  (`Planner.apply` with the day chosen).
- **The planner never comes back empty when it had ideas**: nothing worked as asked, so the same ideas are tried again with
  any light, the body from the horizon to 20° up behind the subject, and any distance the camera frames
  (`Planner.widened`); the plan says so in its note (`Planner.WIDENED`).
- **One way to say a shot** (`Fmt.shotLine`, `Fmt.side`): "Sunset · 2° up · Distance 452 m · 44% lit" on Your shot (with
  "at Big Ben"), a plan's card and a trip's card. Above 6°: "Sun going down", "Moon going up".
- **The flow is tested before a release**: `ScreensTest.aSunsetPlannedEndsInItsTripBook` (a sunset planned, saved as a
  trip, opened from its book and Back, edited and Back, then Saved's Shots shows the trip as a row). Ali on the phone still
  runs from the PC session.

## Decisions for 4.29.0 (2026-12-02)
The PC session's phone audit of 4.28.3 (tracker https://claude.ai/artifact/RCBcc84aBQ33YRkSBUP3rg, 4.28.3 column; report in
`Documents\SunLighn UX Review 2026-12-02\REVIEW.md`); owner: "fix the 4.28.3 audit findings … release when done". Claude's calls
(not yet confirmed):
- **A trip shows its own shots only** (blocker: deleting a trip spread its 5 shots into both other Amman trips, and into a plan
  made later): 4.25's "shots that name no trip show in every trip holding their day" went (`Trip.holds`). A shot saved by itself
  joins a trip once, when it is saved, if exactly one trip holds its day (`Trip.tripFor`); two trips on that day: neither.
- **Delete trip asks** (`Trip.confirmDelete`): "Delete it and its shots" or "Keep the shots" (in Shots, in no trip), or Cancel;
  the last trip can be deleted too. A landmark to plan goes with its trip.
- **No trip nobody made**: Saved made a trip by itself when there was none (the 4.12 move of the one trip of before), so one saved
  shot gave a shelf card. Only a phone that had a trip before 4.12 gets it; a new phone shows "No trip yet".
- **Nothing already past**: the planner, Another day, the sides and the edit page never offer a moment less than ten minutes away
  (`Planner.findAhead`). A trip's shot already past stays in its book, faded and marked "past", so the book and the shelf count
  the same shots.
- **Ask Claude on one shot changes that shot only** (`PlannerScreen.askOne`): Claude is sent that idea alone; what comes back
  changes the edit page (where it is, where it sits, the light, the heights, the lenses, the distance they give), and nothing is
  saved until Save to the trip or Done. It no longer reworks the trip.
- **The moon plan says why**: "the moon is only 31% to 44% lit when it stands there on these days (half lit or more is needed)"
  (`Planner.moonWhy`); Left out says a landmark's reason once; with no shot but landmarks left out, Save the trip keeps them to plan
  by hand ("Save the trip · 3 to plan by hand"), and with nothing at all the key says why when tapped.
- **The viewfinder asks before saving a wrong moment** (`MainActivity.momentProblem`): the body below the horizon, or (not Build
  the shot) 1.5° or more off the line, offers "Save 17:23 instead" (the shot's lined-up moment), "Save it anyway" or Cancel.
- **The edit page agrees with itself**: on the top or middle, the distance marks are the distances at which the answer below works,
  tried one by one (`workingDistances`); with none, the reason (the moon not half lit, not up, or nothing on this side of the day).
- **Smaller**: one rule for Sunset / Sunrise against going down / up, on the height as shown (`Fmt.low`: 6° rounded is low); the
  first guide taps Moon and then Sun again, ending on Sun as the app opens; Back while a plan is made asks (Keep waiting / Stop).
- Not checked here: the PC's REVIEW.md (not reachable from this session); the fixes follow the tracker's notes. Look on the phone.

## Decisions for 4.28.3 (2026-12-01)
Owner, after a 9 m building 4 m from a spot hid the Hassan II minaret (explained: that close, a 9 m wall rises to about 62°
in the view, above the minaret's top at 25°), asked whether Find the spot should step clear by itself: "Yes". Claude's call
(not yet confirmed): on foot, when the spot shown is on water, inside a building or behind one, Find the spot tries others on
the same line, as the AI planner does (`Planner.alternates`: nearer and farther at the same moment; for On top and Middle the
day's other heights, another distance and time), checks each the same way, and takes the first clear one; the bar says
"Moved 90 m along the line to a clear spot" (and the new time when it changed). When none is clear, the red warning stays as
before. This does 3.24.3's "not done" (a spot on water moved along its line to land).

## Decisions for 4.28.2 (2026-12-01)
Owner, with Where to stand opened from a trip's To plan (the moon's spots for the whole year round the Hassan II minaret):
"When I come from the planner with the dates defined, I expect the spots to be limited to the dates; the graph should also
reflect the same". Claude's call (not yet confirmed): Find the spot opened by Plan it looks only at the trip's days (from now
on, to the trip's last moment; `MainActivity.findWindow`): the dots, the pie, the runs by month and a spot tapped by hand. The
head says "· on your trip", "Working it out" names the trip's days, and with nothing on them "Not on your trip's days".
From Home it is the coming year as before. `ScreensTest.tripKeepsLandmarksToPlan`.

## Decisions for 4.28.1 (2026-12-01)
Owner, with Home slid up (the name gone, the orange "where" over the orange disc): "Fix the header when I slide the screen,
and make sure the orange text hides under the sun, orange on orange"; then, with the three tool icons circled: "Put accent
colour in these for the sun or moon". Claude's calls (not yet confirmed):
- **Home's head stays put**: the name sits in a band of the page's colour at the top, and the disc lies over everything, so
  the page slides under both (the tagline goes under the disc, never over it). `ScreensTest.opensOnHome` (`01c-home-slid`).
- **The tools' icons are two-tone** (`Ui.toolIcon`, `ic_tool_*_base`, `_body`, `_rays`): the sun (its disc and rays) in the
  accent, the rest in ink; with the moon, its disc in violet and no rays. On Home only; elsewhere the icons stay one colour.
- **The Sun / Moon (/ Both) lists show their icons** (owner, Now's list: "Put icons"): each row the sun in amber, the moon in
  violet, both in the accent (`PickSheet.open` with icons), in the step bar's dropdown of every tool and of Now.

## Decisions for 4.28.0 (2026-12-01)
Owner, with Where to stand's pie circled: "Why can't I choose locations in this arc? I think I should be able to". Claude's
calls (not yet confirmed):
- **A tap anywhere on the map** at Where to stand that is not on a dot works out that very spot (`Spots.at`, tested): the days in
  the coming year the body lines up from there with the subject, on its side, its light and the moon lit enough, and at the
  height asked: for Middle and On top the height the subject asks at that distance (within 0.75°, about a day's change); on the
  horizon, behind you or at any height, in the height range. The soonest days become a run picked like a dot ("Your spot: Sep
  16 · 17:33, and 4 more days"), with Stand here and Build the shot; it stays at the end of the list until the choices change.
- A spot outside the pie says "From there the sun never lines up as you asked this year: tap in the shaded area."

## Decisions for 4.27.3 (2026-12-01)
Owner, with the Seville trip's book (its name above the skyline, the paper left of the skyline circled empty): "Title is not
inline". Claude's call (not yet confirmed): with the city's skyline drawn, the trip's name (19 sp, two lines at most, shrinking
to fit) and its days (one line) sit inside the cover, in the paper left of the skyline, as on Saved's city covers; the row
above keeps Back, Share and ⋯. With no skyline yet, the name stays beside Back. `ScreensTest.tripTitleInItsCover`.

## Decisions for 4.27.2 (2026-12-01)
Owner, asked whether the planner should always use the camera's whole lens range: "Narrow first, then expand". Claude's call
(not yet confirmed): each idea is tried with Claude's lenses first; when they give no shot for **any** reason (no distance, no
day, every spot on water, in or behind a building, every time taken), it is tried again with the camera's whole range
(`Planner.place`). 4.27 widened only when Claude's lenses left no distance at all. Debug says "your camera's whole range tried"
with why Claude's lenses failed.

## Decisions for 4.27.1 (2026-12-01)
Owner: "It only gave one subject in left out. And when I wanted to plan it and pressed back it followed the process steps,
didn't get back where I came from". Claude's calls (not yet confirmed):
- **Every idea left out is kept** under To plan (`Planner.sameShot`: only the same landmark with the same body, side, light
  and place on the subject is one), even of a landmark with another shot planned. Each row says what it asked for and why
  it was left out ("Sunset · on top · a building hides it…", `Planner.intent`, pref `todo_why_<id>`).
- **Plan it opens How you want it set as the planner asked** (the side, where it sits, the light, the heights).
- **Back from Plan it goes back to the trip's book** (`fromTodo`, pref `from_todo`): from How you want it, and from Your shot
  once the shot is saved; Close does the same. LESSONS.md.

## Decisions for 4.27.0 (2026-12-01)
Owner, with the Debug page of a Seville plan that kept two shots of eight ideas: "implement the counter measure and think of
another one, and make the planner save the monument even if no spots were identified, for manual planning and saving the shot,
so it updates the plan based on the shot time". Claude's calls (not yet confirmed):
- **Why two of eight**: five ideas were lost to the ground check (on water, in a building or behind one), and the "five days
  tried" were the same spot five times (the sun moves little in five days); one was lost to Claude's long lenses.
- **Walk along the line** (`Planner.alternates`): a day's spot that fails tries up to six others before the day is given up:
  with the body on the horizon, behind you or at any height, the same moment nearer and farther on the same line (0.4 to 2.2
  times, within the distances that work); on the top or middle, the day's moments at the range's other heights (another
  distance, another time). Debug says "moved along the line to a clear spot".
- **The second measure, two parts**: when Claude's lens range leaves no distance, the camera's whole range is tried (Debug: "your
  camera's whole range used"); and Claude is told crowded old towns hide spots (prefer views across a river, square, park or
  avenue; a height range of several degrees; for on top and middle a lens reaching wide enough for the close distance).
- **To plan** (`Trip.Line.todo`): Save the trip keeps each landmark left out (once a landmark, not when it has a planned shot or
  the trip has it) in its trip with no time; the book lists them under **To plan** with **Plan it** and Remove. Plan it opens
  Find the spot on it (How you want it), remembering it as where the shot comes from; Save on Your shot then puts the shot in its
  place without asking (`replaceShot`: the same id and trip), so it joins the plan on its day. A landmark to plan is not a shot:
  not in Shots, not counted, no moments.

## Decisions for 4.26.0 (2026-12-01)
Owner, with the edit page's two range sliders and "From the lens" circled: "I don't get this from lens, and I don't get the
sliders, what is driving what, and range is difficult". Claude's calls (not yet confirmed):
- **One value per slider, no ranges** (`RangeBar.setSingle`: one thumb). The page starts from the shot as it is (its
  distance and the body's height).
- **On top / Middle behind the subject: one slider, the distance**, with the body's height said beside it ("Distance 1.2
  km · the sun 7.0° up"): there, where you stand and how high the body is are one choice (the closer, the higher). The
  marks show the distances whose height the body reaches on the trip's days; let go off them and the thumb goes to the
  nearest that works. One note: "Closer, higher sun · works 250 m to 2.5 km".
- **Horizon, Any, Behind you**: the distance alone (no marks: any works), and for Any and Behind you the body's height as
  its own slider, marked up to the highest it gets.
- **From the lens went** (the lens still picks the length for the distance, as on the cards). Changing where it sits,
  the side or the subject's height keeps the distance and works the height out again (`setDistance`).

## Decisions for 4.25.0 (2026-12-01)
The PC session's phone audit of 4.24.0 (tracker https://claude.ai/artifact/RCBcc84aBQ33YRkSBUP3rg, report in
`Documents\SunLighn UX Review 2026-12-01\REVIEW.md`); owner: "It's done" (fix it). Claude's calls (not yet confirmed):
- **Trips keep their own shots** (blocker: a new Amman plan on Dec 2 to 4 took the Qassim trip's shots, and Qassim showed
  Amman's): a shot names its trip (`Trip.Line.trip`); a trip shows its own, and the shots that name no trip (saved by
  themselves) whose day it holds, as before (`Trip.holds`). The planner makes the trip first and names every shot it saves
  for it; Change the plan clears only the trip's own shots. Shots saved before 4.25 go once to the trip whose days hold
  them, or of several to the one named after their city (`Trip.assignTrips`). Deleting a trip unnames its shots.
- **The edit page's crash** (blocker: dragging the distance; `NullPointerException` on `View.mViewFlags` in
  `dispatchCollectViewAttributes`): the page was rebuilt inside the slider's own touch event; it is rebuilt on the next
  frame now, at the same scroll (`PlannerScreen.redrawEdit`). LESSONS.md.
- **Sunsets when asked for** (major: "Citadel at sunset" led with a 07:30 sunrise): Claude is told their words come first
  (sunsets: light "sunset", never "any"); mornings and evenings are spread only when they say nothing.
- **Nothing under the phone's Back / Home bar** (major): the AI planner's page ends above it (the bar shows the page's
  colour); a ? bubble opens above its key when there is no room below it (the Lens one).
- Smaller: the day chart moves the time on a sideways drag or a tap, never on the press (a drag up jumped the time);
  Debug's answers are plain text (no `**`); the planner's examples start "For example:"; the edit page names a high body
  "Going down / Going up" as the cards do; a trip's cover keeps "Dec 2 to 4" on one line; a shot opened from Saved or a
  trip says "Your shot" in the step bar, not "4 of 4"; the viewfinder's "Moon is 124° to the right" keeps clear of the
  heights along the right edge, and the lens caption says "3.5x phone".
- Not done: the day chart opening on Yesterday while the head says Today (not reproduced here); the checks the audit
  could not make (no key, Line it up, a clean first start).

## Decisions for 4.24.0 (2026-12-01)
Owner, with the edit page of a moon shot: "I don't see an option anywhere to change from moon to sun, the applicable ranges
don't appear". Claude's calls (not yet confirmed):
- The edit page starts with **Sun / Moon** (the shot's body; a moon shot keeps the half-lit rule).
- **What works is marked on both sliders** (`RangeBar.setAvailability`, as When's Sun height): the heights from the horizon to
  the highest the body gets on the trip's days (`Planner.highest`; the moon while half lit), kept to those the distances allow;
  the distances the chosen heights give (or the whole range when the height does not set it). A note under each says
  "Works: 0.5° to 12° (marked)", red when nothing does.

## Decisions for 4.23.0 (2026-11-30)
Owner: "The edit options is confusing, cuz when editing in view finder saves as a new shot, so it should ask if new shot or
overwrite". Claude's calls (not yet confirmed):
- A shot opened from Saved or a trip remembers where it came from (`originShotId`, pref `origin_shot`) while it is changed:
  moved (Move, a dragged point), another moment (the viewfinder's time, Save there), the other body. Saving it then asks
  **Save the changes**: **Replace it** (the same id, name, city, photos and trip; the new points, moment, height and
  framing; a reminder moves with it; `replaceShot`) or **New shot** (the old one stays, this one is saved beside it), or
  Cancel. Remind me and Add a photo ask first too, then go on.
- An unchanged shot saves nothing new (as before: its framing is brought up to date). A tool started from Home makes new
  shots, never asks.

## Decisions for 4.22.0 (2026-11-30)
Owner: "Add the possibility to add live weather forecast in the trip plan". Claude's calls (not yet confirmed):
- **Open-Meteo's forecast** (the provider of the time zone and the ground's height; free, no key): hourly total, low, middle
  and high clouds, chance of rain, temperature, weather code, visibility, 16 days ahead. "Live": fetched again when an hour
  old; kept per place (about 5 km) in memory and the cache folder. Sent: the subject's place only.
- **On each shot's card**, in the AI planner's plan and in the trip's book, one line with a cloud: the sky at the shot's
  hour said for photography (`Weather.verdict`): **Clear sky** and, for the sun, **High clouds: they may glow** (high or
  middle clouds over a clear horizon) in green; **Rain likely**, **Fog or haze**, **Low clouds: the sun may be hidden**,
  **Overcast** in red; else **Partly cloudy** in grey; with the temperature. Past the 16 days: "Forecast from Dec 3".
  Nothing offline, and nothing for a shot already past.
- **Settings, Weather: Show / Hide** (its own card). Not done: the forecast in Your shot, the viewfinder or a reminder.
- Open-Meteo refused this session's machine (its daily limit for the shared address), so the parsing and the verdicts were
  tested on a sample answer (`WeatherTest`); look on the phone.

## Decisions for 4.21.0 (2026-11-30)
Owner: "Add the possibility to edit each shot, for example being unrealistic; I can edit and save in the same plan trip".
Claude's calls (not yet confirmed):
- **Edit** (a pencil, `ic_edit`) on every plan card and on every timed shot's card in a trip's book. It opens the shot's own
  page in the AI planner (`PlannerScreen.renderEdit`): where the body is (Behind the subject / Behind you), where it sits
  (Horizon / Middle / On top / **Any**: the height alone, `Spots.HEIGHT`), its height range, **the distance range** (20 m to
  10 km, `Idea.distLo/distHi`, winning over the lens's; From the lens puts it back), the subject's height; the answer under
  them is worked out as they change (`Planner.rework`: the day nearest the old one on its side of the day, its distance and
  height, how many days work; red when none). **Or ask Claude to change it** in words (the rest of the plan kept).
- From the trip the main key is **Save to the trip**: only that shot changes (`saveOne`: the same id, so its photos and
  framing stay; a reminder moves with it), and the trip's book comes back. From the plan it is **Done** (back to the plan,
  saved with Save the changes / Save the trip). Back on the page changes nothing.
- An old shot (no idea kept) opens with its one distance widened to a range round it and "Any" for where it sits.
- Found on the way: Save the changes removed a trip's shot that could not be worked out again; it is now kept as it was.

## Decisions for 4.20.0 (2026-11-30)
Owner, from the phone: Saved's "Claude is drawing the cover of Seville" line → "show the city with a temporary cover and say
inside that cover is being made in small text"; "the AI keeps suggesting ridiculously far shots, I set the camera as 24-200 mm
… allow debugging in the AI planner, preferably inside the planner to check with Claude directly"; "some pictures don't match
the subject, and some places don't have pictures at all"; "changing the plan should not start from scratch, it should allow me
to move the shot to a different day, or sunset or sunrise, or to delete or add more shots using AI; and when I press back it
takes me to home". Claude's calls (not yet confirmed):
- **A cover being drawn** is a plain booklet cover (paper, the disc, the ruled line; `Covers.blank`) with the city and its
  count, and "Drawing the cover…" small in its lower corner; the line above the list went.
- **Why the shots were far**: the lens never set the distance alone. For On top the distance is the subject's height over the
  tangent of the body's height (a 142 m pylon with the sun on top at 5° is 1.6 km away, whatever the lens), and Claude asked low
  heights of tall landmarks; 200 mm also framed a tall subject from 3 km. Now **on foot no spot is farther than 1.5 km**
  (`Planner.ON_FOOT_MAX`, `Idea.maxDist`; a drone has no limit), Claude is told the rule with an example and asked for 150 m to
  1.2 km, and an idea that cannot be nearer is Left out "needs you farther than 1.5 km away".
- **Debug the plan** (a small key at the plan's foot): the request, each shot now (Claude's numbers: kind, height and its
  source, where it sits, the side, the heights, the lens; the app's: the lenses used, the distances they frame it from, the
  distances the heights give, the day's height, distance and lens), the working of every idea when the plan was made
  (`Plan.trace`, with why it was left out), the prompt sent and Claude's answer as it came; **Ask Claude** (or speak) sends all
  of it with your question and shows the answer (a conversation; `Planner.debugAsk`); **Copy all**. Back is the plan.
- **Landmark photos** (`Landmarks.find`, rules-2: photos found before are found again once): an article or a file counts only
  when its title shares a word of the landmark's own name, leaving out the city's words and words like mosque or station, and
  stands within 3 km; the nearest wins, never the search's order (the Madinah station got "Medina", the Prophet's Mosque, and
  "Hejaz railway", Damascus). More sources: Wikipedia articles placed within 1 km, the Wikidata picture when an article's lead
  is a drawing, Commons photos within 1 km, a Commons search. Wikimedia rate-limited this session's machine: checked on the real
  answer for Madinah in a test only; look on the phone.
- **Change the plan opens the trip's own shots** in the planner (`PlannerScreen.openTrip`, `Planner.fromLine`): each shot with
  its keys (Another day, Sunset / Sunrise, Height, Remove), Change it by asking to add, drop or change shots with Claude (a shot of
  the same subject keeps its day and id), **Save the changes** keeps each shot's id, so its photos, framing and reminder stay (a
  moved reminder moves). Each saved plan shot keeps its idea beside it (`plan_idea_<id>`); a shot saved before 4.20 is made into
  one from itself (its subject, side, the body's height at its moment and its distance). **Back goes to the trip's book**
  (`MainActivity.closePlanner` with `plan_replace`), never Home.

## Decisions for 4.19.0 (2026-11-30)
Owner, with the 4.18 Trip tab and its trip picker open: "This is retarded, let each trip be saved and show at the same
time; when I open one it opens in a new page with a book animation and shows me the plan and everything inside".
Claude's calls (not yet confirmed):
- **The Trip tab is a shelf** (`Trip.renderShelf`): every trip at once, each its own booklet cover (paper, its name,
  "Trip guide", its days and shots, the city's skyline and disc along the foot when Saved has drawn one, else the disc
  alone), soonest first, then **New trip…**. Press and hold a cover to rename or delete it. The trip picker went.
- **A tap opens the trip as a book** (`Trip.openBook`): the cover swings open on its left edge, then the trip's page turns
  in (no animation with animations off). The page has no Saved title or tabs: Back to your trips, the trip's name and days
  (a tap changes them), Share and ⋯ (Change the days, Rename or delete), the skyline as a banner, then Change the plan, the
  maps and the day pages as in 4.18. **Back** (the key or the phone's) closes the book onto the shelf; a shot opened from
  the book comes back to it (`trip_reading`); the AI planner's Save the trip and a new trip open their book.
- Fixed: 4.18's cover put the skyline picture under the count and the keys; the cover's words now sit in its upper left,
  the skyline along its foot.

## Decisions for 4.18.0 (2026-11-30)
Owner, with a picture of a Braun-style map booklet ("Riyadh City Map": the name, an orange quarter disc, a grey skyline on a
ruled line) and handheld navigators (a framed screen, the map on one side, large figures on the other): "I want the trip
guide to be similar to this"; then "don't say SunWhere every time, unless when shared". Claude's calls (not yet confirmed):
- **The cover** (`Trip.cover`): the trip opens on a booklet cover in paper whatever the theme: the city's skyline and
  quarter disc when Saved has drawn its cover (`Covers.cached`), else the disc alone (violet for a trip of moon shots) on a
  ruled line; the trip's name large (a tap picks another trip), "Trip guide", its days (a tap changes them), and at the
  foot "5 days · 7 shots" with Share and ⋯. No app name: it is said only on a picture shared out.
- **Day pages**: "Day 1 · Saturday, Dec 21" over a rule, as a booklet's page; "Free day" when it has no shot.
- **Each shot a readout panel** (`Trip.guideCard`): the landmark's photo on the left with its number over it, and on the
  right the time in large figures, the side of the day in the body's colour, a rule, the landmark, "Distance 700 m · 2° up",
  the sun or moon behind the subject, and the bell. Graphite in Readout, paper in Pocket map. A tap opens Your shot.

## Decisions for 4.17.1 (2026-11-30)
Owner: "when I open the shot I don't want to jump to the viewfinder, but show me more about the shot, specially map
location". A shot's card on the Trip tab, and its number on the trip's map, open **Your shot** (the map with where you
stand, the subject and the line; the moment; Save, Remind me, Directions, Share; the picture), Back to the Trip tab; the
viewfinder is one tap from there. A line saved with no time still opens the viewfinder at the moment picked.

## Decisions for 4.17.0 (2026-11-30)
Owner, with a screenshot of Saved's Trip tab (a dropdown, four grey keys, a folded city cover cutting its own count, a
paragraph): "I am not happy with this page"; then "make it more like a picture guide, with photos of the monument, the
ability to re-plan as well" (read "recharge" as re-plan). Claude's calls (not yet confirmed):
- **The Trip tab is a picture guide** (`Trip.renderGuide`): the trip's name large (a tap picks another trip or New trip…),
  its days and how many shots under it (a tap changes the days), **Share** (an icon: Share as a picture, Send as a file) and
  **⋯** (Change the days, Rename or delete, New trip…) beside it. Then **Change the plan**; each city's map of the places to
  stand (numbered across the whole trip, in time order); then **every day of the trip** under its heading, its shots as
  cards: the landmark's photo across the top (4.11's `Landmarks`, the same grade; none offline), the place's number, the time
  and side of the day ("5:42 PM · Sunset"), the landmark's name, one muted line, the bell; a tap opens the viewfinder. A day
  with no shot says "Free day". The city covers, the folding and the explaining paragraph left this tab (they stay in Shots).
- **Change the plan** (`Trip.Host.replan`): the AI planner opens on the trip's city and days (`plan_replace`), says it is
  changing that trip, and its Save the trip **replaces** the trip's shots on its old days and gives the trip the new days,
  keeping its name. A trip with no shots offers "Plan it with the AI planner". From Home the planner still makes a new trip.

## Decisions for 4.16.0 (2026-11-30)
Owner: "fix all" (the seven findings of Ali's phone test that 4.15 left). Claude's calls (not yet confirmed):
- **The Day chart**: which way the finger goes decides. Sideways moves the time; up or down is the sheet's. And a pull up
  from any sheet's body grows the sheet first while it can (Android's sheets do), then scrolls.
- **Line it up** says what it did: "Moved where you stand 120 m, now NW of the far end, so it lines up." with Undo.
- **The terms have their ?** (`Ui.infoKey`, `Ui.withInfo`, the Settings bubble): Sun height (degrees, golden hour), Where
  it sits on the subject (Horizon / Middle / On top), Distance and Lens (mm and a phone's 1x / 3x). The viewfinder's
  buildings line says "heights not mapped, about 9 m used" (was "heights guessed").
- **Overlaps**: the map's labels and the sun's badge keep clear of the round keys on the map's side (the badge walks back
  along the line); the viewfinder's "Lined up" tag goes under the body when above it would meet the compass.
- **A moon guide draws the moon's colour** (violet), not the sun's.
- **The viewfinder says where an unseen body is**: below the horizon, higher up (tilt up), lower (tilt down), or so many
  degrees left or right, for the shot's body and, with Both, the other.
- **Reopened inside a tool** (Android brought the screen back after a minute or more): the bar says "Back where you left
  off: Find the spot, The sun." with Home.
- **Icon keys have their names on press and hold** (a tooltip from the description, every `Ui.IconButton`).

## Decisions for 4.15.0 (2026-11-30)
Ali's two rounds on the owner's Note 8 (4.13.0, a clean install; run by the session on the owner's PC, report in
`Documents\SunLighn UX Review 2026-11-30\REVIEW.md`): 13 findings, every Back as the table says. Owner: "it finished"
(fix them). Claude's calls (not yet confirmed):
- **The AI planner says it needs the key first** (blocker: it was asked only at Make the plan, after the whole form): a
  red note and **Add the key** at the top of the form while no key is kept. Its three notes at the foot are one.
- **Your shot names the side of the day** (Ali wanted a sunset and saved a sunrise without seeing it): "Sunset at Big Ben ·
  2° up", "Sun going down …" above 6° (3.25's B-11 names).
- **Your shot's keys come first** (Save was found only through the three dots): Save, Remind me, Directions and Share sit
  right under the head and show at half height; the picture and the photos follow ("Pull up for the picture and your
  photos").
- **One line where Ali saw two**: Build the shot's folded settings summary, the viewfinder's lens words.
- **The first start shows the overview only** (the modes were explained twice): Which mode? stays on Home.
- Not done (kept as designed or for later): the Day chart's drag moves the time (only the grab bar pulls the sheet), Line it
  up's one-line notice, the words Horizon / Middle / On top and Golden hour (each has its guide), the map labels under the
  North key, the guides' moon pictures, Both with the other body off the picture, Saved's icon labels.

## Decisions for 4.14.0 (2026-11-30)
Owner, after 4.13.0's audit: "I want the most reduction of text on the screen, I want clean screens; if required, info
bubbles, and make them small"; and a test on the USB phone by Ali, blind then knowing the app (asked of the session on the
owner's PC that has the phone; its findings come back for 4.15). Claude's calls (not yet confirmed):
- **Every note is one line** (`Ui.Note`, app-wide: When, the Day chart, Your shot, Build the shot, the planner, Saved,
  People, search, the viewfinder's sheet); a red warning keeps two. What does not fit ends in "…"; a tap on the note opens
  the whole of it in a **small bubble** (13 sp, 260 dp wide, the same bubble as Settings' ?). Nothing was deleted: the
  words are a tap away.
- **Paragraphs that were not notes** became one-line notes or went: the point steps' instructions ("Tap where you will
  stand. Use your location if you are there."; once set, "Next shows when the sun lines up. Drag the pin to move it."), the
  AI planner's intro (the title says it), Now's "Where are you?" sentence (its key and note say it), a plan card's why.

## Decisions for 4.13.0 (2026-11-29)
Owner: "a complete overview of the app, it's overwhelming to use, double check every layout, check UI consistency, every back
button; use impeccable critique and the other app skills"; "delete the standard theme and appliance theme" (asked: the
standard one is Classic); "take decisions once you find issues, and implement". Audit: every screen of the screen tests
(183 pictures, Pocket map, Readout and Appliance, day and night), the Back table against `onBackPressed`, the impeccable
critique and the android-ux skill's M3 audit (the other installed skills are for Kotlin and Compose; this app is Java
Views). Report: `docs/audit-2026-11-29.md`. Claude's calls (not yet confirmed):
- **Classic and Appliance went** with their code (`FaceDrawable`, `LcdDrawable`, `Grille`, Home's device and card tools,
  Classic's green-to-blue line). Design is now a two-part switch (Pocket map / Readout), as every either/or setting.
- **One page head for the tabs**: Saved and People had a Back arrow on the left, Settings a × on the right, for the same
  thing. A tab's page now has its title alone (`Ui.pageTitle`, marked a heading for TalkBack); the phone's Back and the tabs
  go Home as before. The AI planner keeps its Back arrow (it is a screen opened from Home, not a tab).
- **The bar that says what happened never covers the step bar**: on Now the tall sheet pushed "Use my location" over the
  step bar and its Back key; it now stops under the step bar.
- **Fewer words before the content**: Saved's three-line paragraph is one line ("Tap a shot to open it. Hold it to rename
  it.") and only once there are shots; People's two notes are one.

## Decisions for 4.12.0 (2026-11-29)
Owner, with the plan for Taif (a card with a grey photo place that never filled): "The app is still suggesting places in the
water from the AI planner; some of the pictures never load", "also you're making spots inside buildings"; then, with Saved's
Trip tab and a shared trip picture: "the date selection is weird, make it possible to name the trip, otherwise what's the
difference between shots and trips; what is this in the shared trip"; "why are you repeating the app name in every city";
asked, "Keep tabs, fix Trip" and, for the picture, "landmarks of the cities involved". Claude's calls (not yet confirmed):
- **Named trips** (`Trip.TripDef`, prefs `trips` and `trip_pick`; the one trip of before becomes the first, named by its
  cities): the Trip tab starts with a **Trip** dropdown (every trip, then **New trip…**), one key with the trip's days
  ("Dec 1 to 4 · 4 days": the first day, then the last, in the phone's date pickers) and **Rename** (Delete trip there when
  there are others; its shots stay in Shots). Shots stays every saved shot; Trip is a named stretch of days and the shots on
  them. The AI planner's Save the trip makes a trip of its own ("Taif, Jan 20 to 22") and shows it. The shown trip's days are
  still written to `trip_start` / `trip_days` for Reschedule. The long captions under Trip went (one short note).
- **Share as a picture and Send as file send the trip's own shots**: both sent every saved shot (the owner's Khobar picture
  said 8 shots). The picture is the trip's name, its days, "6 shots in Jeddah and Najran", and a tile per city (up to three)
  with its landmarks: the city's drawn cover, else a photo of one of its landmarks (`Landmarks.kept`) or your own photo.
- **No "SunWhere" on each city cover** in Saved; it stays once on a shared picture.
- **Inside a building**: besides the map's colours, the spot is tested against the buildings' real outlines
  (`Buildings.standsIn`, within 2 m of a wall), read even with Buildings left out, in the planner and in Find the spot.
- **Water**: the planner checked only for a building in the way (and only with Buildings counted), never the ground under
  the spot. Now every spot it picks on foot is checked as Find the spot's is: on water or inside a building (the map's
  colours, `Ground`) rules it out, then a building hiding the subject (`Planner.problem`). A day ruled out on the first pass
  (the day of your own plans) was picked unchecked on the second; it stays out now, and days found unfit are not offered
  under Another day. Sunset / Sunrise, Another day, Any date and Height choose new spots on the phone: each card checks its
  spot in the background and says in red "This spot is on water: pick another day, or the other side of the day."
- **Photos**: two cards of one landmark (its sunrise and its moonrise) asked for the same photo; only the first was told when
  it came, so the second's grey place stayed for good. Everyone waiting is told now (`Landmarks.WAITING`).
- Left out now says "every spot that works on your days is on water, inside a building or behind one".

## Decisions for 4.11.0 (2026-11-29)
Owner, with screenshots of the plan, Now and Google Maps' map type: "Make the shots to be in time order, not split by moon or
sun; I want each shot to show the landmark, from a real picture, but I want the pictures to be somewhat consistent; the
timeline graph doesn't show moon elevation; make the map type show thumbnails like in Google Maps". Claude's calls (not yet
confirmed):
- **Time order**: the plan is one list, soonest first, under a heading per day (`Plan.byTime`); each card's time line starts
  with the body drawn in its colour ("Sun · 17:33"). Saving keeps that order. This replaces 4.2's two groups.
- **The landmark's photo** (`Landmarks.java`): free photos only (Wikipedia, Wikimedia Commons; no key), the credit (author and
  licence) written on the photo as the licences ask. Claude names each landmark's English Wikipedia article (a new `wiki` in
  its answer). "Somewhat consistent": every photo is cut to 16:9 the same way and given the same grade (less colour, a little
  warm, lifted blacks), so a plan reads as one set without hiding what the place looks like. A card with no photo to be had
  has none (offline, or none free). Sent to Wikimedia: the landmark's name, the city and the landmark's place; never yours.
  Wikimedia refused this session's machine (rate limit), so the lookup was tested on sample answers only; look on the phone.
- **The moon on Now's chart**: 4.10 set Both on Line up a street's Day chart instead of Now's, so Now's chart drew the sun
  alone. Now's chart draws both; Line up's draws its body as before.
- **Map look as thumbnails** (Google Maps' map type): Style is a row of four square pictures (Map, Terrain, Clear streets,
  Satellite), each one tile of that look where the map is, graded with the colours chosen; Colours is a row of five, the
  same tile in the look chosen, graded each way. The chosen one is ringed in the accent and named in bold. Until a tile has
  come (or with no network) the old swatches and plain squares stand in. Tiles kept in the cache folder.
- Not done: photos on Saved's shots (they are on the plan's cards only).

## Decisions for 4.10.1 (2026-11-29)
Owner: "After the update before last, when settings was full screen, the app animations became very laggy". Claude's calls
(not yet confirmed):
- **The cause**: every full page (Home, Saved, People, Settings, the AI planner, a guide, the viewfinder) is opaque, but
  Android still draws what lies under it on every frame: the map with its graded tiles, the sheet and its keys, and Home
  under the pages over it. Settings as a page (4.9, over Home, over the map) made it three full screens a frame.
- **The fix** (`MainActivity.hideUnderPages`, run whenever a screen comes or goes): what lies under the top page is made
  invisible (its layout kept, so nothing moves or is fitted again) and shown again when the page goes. The map's side keys
  are left alone (they show or hide by the map's room). `ScreensTest.pagesHideWhatIsUnder`.
- Not checked here: a phone's frame times (no emulator in the session); look on the phone.

## Decisions for 4.10.0 (2026-11-29)
Owner, with a screenshot of Now (the notes under its day chart circled): "Remove the Classic theme; for AR and the timeline
there should be an option to show both sun and moon; for Now default to show both; when expanding the timeline remove the
text beneath unless pulled further up". Claude's calls (not yet confirmed):
- **Classic** is no longer offered (Settings, Design: Pocket map, Readout, Appliance); a phone left on it opens in Pocket map.
  Its code paths stay (they are still the base the others draw on).
- **Now: Sun / Moon / Both** in the step bar's dropdown, **Both** the default (`now_both`): both day paths round where you
  are on the map (the other inside), both curves on the day chart (`DayChart.setBoth`), a readout line for each (the tree's
  shadow length went from the line with both, for room), and the camera's view opens with both. Picking Sun or Moon is kept.
- **The viewfinder's Both key** (beside Turn, every layout, AR included; `FrameView.setBoth`): the other body's path and disc
  too; remembered (`vf_both`) for shots; opened from Now it follows Now's choice. This reverses 3.4's "only the shot's body"
  when the key is lit; off by default for a shot.
- **The notes under Now's chart** show only when the sheet is pulled all the way up: the half stop ends under the chart
  (`Sheet.setHalfMark`: the head, the body down to the notes, the tabs and the "Pull up" line).
- Not done: Both on Line up a street's Day chart (its answer is one body's).

## Decisions for 4.9.0 (2026-11-29)
Owner, with a viewfinder ("A building 47 m from you (11 m tall) hides the subject from here") and the Settings sheet: "The app
still suggests locations where the subject is covered by a building; the settings should be a full page, and need cleanup,
group as cards, move most of the descriptions to a ? info bubble". Claude's calls (not yet confirmed):
- **No spot behind a building**: a spot is ruled out when a building between it and the subject hides the part the shot is
  about (`Buildings.blocks`: the top for On top, the middle for Middle, most of it otherwise). The AI planner asks it of each
  spot it would choose (`Planner.Sight`, up to 8 days an idea, buildings read on the worker thread, `Buildings.loadNow`) and
  takes the next day that is clear, or leaves the idea out ("a building hides it from every spot that works on your days").
  Find the spot checks the picked spot with the water check: said in red, and Stand here refuses with why. On a drone, or
  with Buildings left out, nothing is ruled out. Not done: Build the shot and a plan card's Another day still do not ask it.
- **Settings is a page** (the Settings tab, under the status bar, over the tabs), in six cards: Look, Map, Buildings, Claude,
  Sharing online, Guides. The words that explained each setting went behind its **?** (a bubble beside it). The Anthropic key
  has its own row in the Claude card (the AI planner uses it too, not only City covers).
- Tests: `Ground.enabled` (as Heights and Buildings) keeps the computer's screen tests off the real map's water.

## Decisions for 4.8.0 (2026-11-29)
Owner, with four phone screenshots: "The text is white on white background, this is appearing in multiple places; the camera
button is not clear it switched; the sensor size menu appears beneath the camera menu; allow selection of multiple cameras;
make Plan the middle tab as the main one; make the AI planner top on the list, the rest as manual planner". Claude's calls (not
yet confirmed):
- **White on white**: the screen runs on Android's dark theme, so a text field left alone writes white; in a light dialog, or
  People's fields by day, it could not be read. Every field the app makes now takes the app's ink (`Ui.ink`: the text and hint
  colours of the day or night); the dialogs that are always dark (Height, add a building) keep the system's white.
- **The switch** (`Ui.segmented`) restyles itself at the tap, so it shows the change where nothing rebuilds it (a dialog);
  a second tap on the first part works again.
- **The sensor** is a key in the camera dialog that opens a small system list on top (the app's own dropdown list draws in the
  screen behind a dialog). Remove went into the camera dialog (a neutral key).
- **Several cameras**: Your cameras are rows with a tick box; at least one stays taken; a new camera is taken at once. The plan
  uses what they reach together ("Together: 14 to 200 mm full frame"); Claude is told all of them; each shot names the camera
  that reaches its length (else the nearest) and that camera's own setting: a phone's zoom, or the length on its sensor with the
  full-frame length beside it (`Cameras.forLens`, `Camera.say`). `camera_picks` holds the set (4.2's `camera_pick` is read once).
- **Tabs**: Saved and Plan trade places, so Plan is the middle tab (Saved, Now, Plan, People, Settings); the app still opens on Plan.
- **Home**: the AI planner first, then a **Manual planner** heading over the three tools. With Continue showing, the Sun / Moon
  picker is a little smaller so all of it still fits above the tabs.

## Decisions for 4.7.0 (2026-11-29)
Owner, with the viewfinder (a "Tower" 235 m) and a search page (the NCB tower in Jeddah: 126 m): "The tower is much shorter
than what the AI assumed". Claude's calls (not yet confirmed):
- A wrong height is worse than a wrong drawing: for Middle and On top the height sets the distance (235 for 126 m put the
  spot about twice too far). Claude is now asked for the **published** height to the roof or tip and to say when it is
  only an estimate (`height_sure`), never to round a building up, and to call an office, hotel or bank block a building
  (tower only for a slim tower, mast or minaret).
- Each plan card says the height and its source (`Idea.heightFrom`: the map's own tag, which still wins; published, by
  Claude; Claude's estimate, in red; as you set it) with a **Height** key: the typed height works the shot out again on its
  side of the day (`Planner.setHeight`) and the bar says the distance before and after.
- Not done: a shot already saved keeps its spot when its height is changed in the viewfinder (the drawing follows, the
  spot does not); make the plan again, or Find the spot, for it.

## Decisions for 4.6.0 (2026-11-29)
Owner, with phone screenshots of the Trip tab: "I want the map view to be inside each trip, not for all trips at once";
"after the AI was done, there were 6 shots saved, but 32 moments in the trip, why?". Claude's calls (not yet confirmed):
- **Why**: the Trip listed every time the sun *or* the moon lines up with each saved line on the trip's days, at any
  height (3.6's design, from when shots were lines). A Find the spot or Build the shot shot (all the planner's) is right
  for its own day and height only, so the other rows were wrong pictures. Now **a shot with a time is one moment** (when it
  falls on the trip's days); **a line saved with no time** still lists all its moments. Other days: Reschedule (4.4).
- **A map per city** ("trip" read as a city's section, which Saved calls each group): under the city's heading, when it is
  open, numbered from 1 for that city; folded cities show none. The explaining note is under the first map only.

## Decisions for 4.5.0 (2026-11-29)
Owner: "Make the AI work with voice input and return voice if possible, and get more information if the user has a plan
already for the attractions. Let the AI show animation and tell the user more of what's happening, like finding places".
Claude's calls (not yet confirmed):
- **Voice in**: a microphone beside every text field of the planner opens the phone's own voice typing
  (`RecognizerIntent`; no microphone permission of the app's; the words go into the field, added to what is there for your
  words and plans). A phone without voice typing is told how to turn it on.
- **Voice out**: **Read aloud** (the speaker key in the head) speaks the steps' names, Claude's question with its answers,
  the plan (how many shots, the first three with day, time and distance, how many left out) and failures, with the phone's
  text-to-speech in its language. Off by default; **speaking into a field turns it on** (a spoken question gets a spoken
  answer), the bar says so. The manifest declares the TTS and speech queries (Android 11+, LESSONS.md).
- **Your plans**: **Already planned? (optional)**, in your words. Claude makes a planned place an idea when it can be
  photographed from outside (`from_plan`, with your `day`), and lists every planned time as **busy** (morning 9 to 12,
  afternoon 13 to 17, evening 18 to 21 when no hour is given). The app never puts a shot in a busy time or the half hour
  round it (`BUSY_MARGIN`), and gives a planned place its own day first. The plan says "Kept clear: …" for each, and the card
  "From your plans · the day you are there". Claude may ask when a plan is unclear.
- **What is happening**: while it works, a scene (`PlannerAnim`, still with animations off) and the steps: Finding the city
  (its time zone), Claude is choosing (what it reads; then its ideas by name and the times it keeps clear), Finding the
  places on the map (each by name, n of N), Working out the light (for how many days), Sharing out the days (how many shots,
  left out). Every step is real; the one under way counts its seconds.
- Not done: streaming Claude's answer as it comes (one request still takes most of the minute), voice in the other screens.

## Decisions for 4.4.0 (2026-11-29)
Owner: "Add possibility to reschedule a shot in the plan"; asked where (the plan already had Another day): "Both" (after
saving, and more control in the plan). Claude's calls (not yet confirmed):
- **Saved, Reschedule** (a clock key on each shot with a moment): the next 60 days (from today, or the trip's first day if
  later) that give **the same picture**, in a list, the trip's days marked "on your trip"; a pick moves the shot (same id, so
  its photos stay) and says where you stand moved. Line up a street keeps You (the street does not move: its other lined-up
  times); Find the spot and Build the shot keep the subject, the distance, the body's height and the side of the day, and
  move You round the subject (`Spots.find`). A reminder moves with it. Not done: a published guide is not updated.
- **In the plan**: each card has **Sunset / Sunrise** (the other side of the day over the trip's days; said when it never
  works; "Going down / Going up" above 6°, as 3.25's B-11) and **Any date…** at the foot of Another day (a date picker; that
  day on the card's side, added to its days). A move into the hour of another shot says "you cannot be at both"
  (`Planner.clash`); it is not refused.

## Decisions for 4.3.0 (2026-11-28)
Owner: "In the trip view show map showing all locations and numbering them in sequence". Claude's calls (not yet confirmed):
- **A location is a place you stand** (not the subject): the trip is where you go. Moments at the same spot (within 25 m:
  two shots on one line, or one line on many days) are one place.
- **The sequence is the list's order** (by city, then date, then time), so place 1 is the first row and every moment row
  carries its place's number in a disc of the body's colour (replacing the drawn sun or moon there; the colour code of 3.10
  stays). Folded cities keep their numbers.
- **The map** (`TripMap`, osmdroid like the viewfinder's small maps, styled as the main map, 240 dp, over the moments): the
  numbered places (amber sun, violet moon, the accent for both), a dashed line from each place to the next, and each place's
  subject as a small blue dot with the shot's line. It fits them all; a finger moves and zooms it (the page waits); a tap
  on a number opens that place's first moment in the viewfinder.
- Not done: the order as a route to walk or drive (it is the list's order, not the shortest), numbers in the Shots tab.

## Decisions for 4.2.0 (2026-11-28)
Owner: "an interactive AI support feature, prompt like: you tell it the city and time of your visit and it creates a plan of
shots, the camera you have, how you want the shots"; then: on Home, named **AI planner**, the owner's key in the app for now
(the server later), cameras saved in the user profile, "short form plus edits, or back and forth if only required", sun and
moon as two groups; "Build". Spec: `docs/superpowers/specs/2026-11-28-plan-a-trip-design.md`. Claude's calls (not yet
confirmed):
- **Two halves, not a tool loop.** One request to Claude (structured output, the schema by hand as in 3.31, `claude-opus-5-5`
  with the server-side fallback, effort medium) returns up to 12 ideas: a landmark, its coordinates, kind and height, the
  body, where it sits, the side, sunset / sunrise / any, the height range and the lens range. Each landmark is then looked up
  on Nominatim (one a second) and moved to the map's point when it is within 3 km; then `Spots.find` over the days. The spec's
  tool calls (Claude asking the app question by question) were dropped: slower, dearer, and the same answer.
- **Sharing out the days**: ideas in Claude's order; each takes its first day that is 90 minutes clear of the shots already
  taken; one that cannot is Left out ("every time it works another shot is planned"). A moon idea needs the moon half lit.
- **Your camera**: a phone (its zooms; 1x = 24 mm) or a camera (Full frame, APS-C 1.5, Micro Four Thirds 2, 1-inch 2.7; its
  lenses as "24-70, 70-200, 50"); the plan's lenses stay within it. With none saved the form shows "My phone, 0.5x 1x 3x" as a
  guess and saves nothing until Edit (so a profile's cameras are not overwritten by a guess before they come down).
- **The profile** (server 0.3): `GET/PUT /api/me/cameras`, a JSON list of at most 12, 8 KB, private (never on a page). The
  phone sends a change with the outbox's pass (offline first); with none on the phone, the profile's come down once.
- **Save the trip**: the shots go to Saved under the city as typed (cleaned), as Find the spot's shots at their moments; the
  Trip's days become the visit's; Saved opens on the Trip tab. Nothing is saved before that.
- **Privacy**: sent to Anthropic the city, the days, the camera, the words and the answers; never your location.
- **Found on the way**: `Trip.addShot` never copied `tool` or `city`, so every saved shot reopened in Line up a street
  (3.25's B-14 never worked). Fixed; LESSONS.md.
- Not done: the planner through the server (no key on the phone), Remind me for all, the ground, hills and buildings per
  spot (level ground, said on screen, as Find the spot), a restart keeping the screen, more than one city a plan.
- **Released after another session's 4.1.0** (five tabs, Now a tab), made the same day: the planner is Home's fourth card
  (three tools since 4.1, then the AI planner); the tabs step aside over it, as inside a tool, and its Back is its own.

## Decisions for 4.0.0 (2026-11-27)
Owner, with two phone screenshots: Your shot's area under the picture is "messy" ("I dont just want a clean up, I am open
to new suggestions"); on Home, not happy with where the keys sit (Saved, People, Settings over the cover's disc); "build as
release 4.0". Done with the impeccable and android-ux skills. Claude's calls (not yet confirmed):
- **Your shot is split by intent.** The head keeps the answer, Open the viewfinder and Close (the Share icon left it). The
  picture is taller (176 dp) with **Distance** (bottom left) and the light or % lit (bottom right) written on it in white
  with a shadow, and the viewfinder icon in its corner (it opens it); the Pocket map's map key rows under it went (the head
  already says the body, its height and % lit). **One row of named round keys** (`Ui.namedKey`, every design): Save, Remind
  me, Directions, **Share**. Share's menu gains **Publish online** (it was its own row with a sentence beside it); Share is
  lit while the shot is published or waiting, and a note (globe) says so under the keys only then. **Your photos** is its own
  strip: a heading with "N of 3 · kept on this phone", the photos as tiles, an **Add** tile (dashed, the photo icon) while
  there is room. The time-zone note shows only when the place's time is not the phone's. **Another tool** is a ruled row at
  the foot (icon, name, one line, chevron), no label over its name.
- **Home: a dock.** Saved, People and Settings leave the head for a dock at the foot of the screen (a hairline, three keys,
  each an icon with its name under it), in reach of the thumb and never on the disc. The head is the name alone; the cover's
  words stay clear of the disc whatever the status bar's height.
- New icons in the CrossPaths style: `ic_photo`, `ic_globe`.

## Decisions for the server 0.2 (2026-11-26)
Owner: "the app needs user profiles with stats, user handles, possibility to add friends, a tab to manage all of those, server
stats for admin, guides and shots and pictures can be liked"; of friends, "Both" (follow and mutual friends); "Proceed" (spec
`docs/superpowers/specs/2026-11-26-people-design.md`, plan `docs/superpowers/plans/2026-11-26-people.md`). Claude's calls (not yet confirmed):
- **Handles** are Latin-only (`@name`) so a link is plain; the display name can be Arabic. The display name stays unique (a column
  constraint of 0.1): two people cannot share one. Recovery takes the name or the handle.
- **Follow** is one-way and instant and shows public guides; **friends** need a request and its acceptance (both asking is
  accepting) and see friends-level guides. A follower is not a friend. **Block** removes follow and friendship both ways and hides each from the other.
- Guide **levels**: link, public, friends (the 3.36 `listed` flag still works). Friends-level guides are never on the web (no token in a browser).
- **Likes** on a guide and on each photo; not your own; the feed is public guides of those I follow and public or friends-level ones of my friends.
- **Admin**: `/admin` (token kept in the tab) and `/api/admin/stats` (accounts, guides by level, photos, likes, follows, friendships,
  reports, storage, top cities, requests today since the last restart); ban by handle (token dead, guides gone).
- Tests: 41 (`ProfileTest`, `LevelsTest`, `PeopleTest`, `LikesTest`, `PagesTest`, `AdminTest`, `ServerTest`). Not done: web sign-in (liking
  is in the app), push or email for requests, comments.

## Decisions for 3.36.0 (2026-11-26)
Owner, after the server design: "For the time being also allow offline use". Read as: the phone's side of the server never
needs a network (the app already runs offline; the shots' file from 3.28 stays the offline way to share). Claude's calls (not
yet confirmed):
- **Social.java**: publishing is **offline first**. **Publish** on Your shot (a key under Photo; a public guide in the city's
  pages, or link only; Take it down once up) puts the saved shot in an **outbox**; the outbox is sent when the app opens or
  resumes, when Android reports a network, and after the press. An entry that cannot be sent stays, said on Your shot
  ("Waiting for a network to publish."); nothing on screen waits for the network. A shot removed meanwhile is dropped.
- **Sharing online** in Settings (after City covers): Make an account (a name), I have a recovery code, Sign out, Delete my
  account and guides, and the server address (default `https://sunwhere.fly.dev`: the owner's real address replaces it). The
  recovery code is shown once. Making or recovering an account and deleting it need a network, and say so.
- The guide carries the shot's link code, its card (drawn by the phone, `ShareCard`) and its photos (up to three, already
  without EXIF). Private shots are never sent. The guide's page address joins Share's "Send as a link" words once published.
- The server's card limit is now 3 MB (a card with a photo is a big PNG).
- Tests: `SocialTest` (a stub server on a socket: offline waits, goes up, takes down, signs up), `ScreensTest.publishWaitsOffline`.
- Not done: **offline map packs** (the 3D map and satellite need tiles; the flat map caches what it has seen), browsing and
  rating guides in the app, friends, the calendar feed, a "published" mark in Saved.

## Decisions for the server 0.1 (2026-11-26)
Owner: "Domain will be hosted by fly.io for now, a docker image i would say my usual way to host in any machine later".
Phase 2 of `docs/superpowers/specs/2026-11-22-social-guides-design.md` (section "Hosting on Fly.io"); no app release yet
(`server/` is its own Gradle build, outside `settings.gradle`, and `main` builds only the app). Claude's calls (not yet confirmed):
- **One image** (`server/Dockerfile`): Java 21, Javalin, SQLite on `/data`, the web pages and the media in the same process.
  `server/fly.toml` for Fly.io (one machine, one volume, Fly gives HTTPS); the same image runs on any machine with Docker.
  Replaces the spec's Postgres + PostGIS + Caddy for this release.
- **Accounts without email**: a public name, a token kept on the phone, a recovery code shown once. Email sign-in can come later.
- **The card is drawn by the phone** (`ShareCard`) and uploaded with the guide as the page's preview picture; the server draws nothing.
- Guides are **listed** (in city and month pages and the sitemap) or **link-only**; private shots are never uploaded. A new
  account's listed guides wait 10 minutes; three reports hide a guide; limits per address and per account.
- Not done: the app's side (Account in Settings, publish on Your shot, upload queue), friends, the calendar feed, offline map
  packs, `server/` compiling the app's `Astro`/`ShotLink`. The domain and the Fly app name are the owner's to choose
  (`PUBLIC_URL` in `fly.toml`). The image itself could not be built in the session (Docker Hub refused the pull); the
  distribution it holds was built and run, and the 14 server tests pass.

## Decisions for 3.35.0 (2026-11-26)
Owner, going back to the social design: "possibility to add result picture, and share as a whole to social app like X";
"proceed" (plan: `docs/superpowers/plans/2026-11-26-photos-and-share-card.md`; spec sections "Result photos" and "Share out"
in `docs/superpowers/specs/2026-11-22-social-guides-design.md`, phase 0: no server, no account). Claude's calls (not yet
confirmed):
- **Photo** key on Your shot (pull the sheet up): picks a picture with the system picker (`ACTION_OPEN_DOCUMENT`, no
  permission) for the saved shot (saving it first), up to three, shown as thumbnails; a tap offers Remove. Every photo is
  turned upright, scaled to 1600 px and re-encoded, so its EXIF (place, time, camera) is gone; photos stay on the phone.
  Not done: taking a photo with the camera from the key (the picker offers the camera on most phones).
- **Share as a picture** is a third choice under Share on Your shot (Feed 1200 x 675, Story 1080 x 1920) and a key on
  Saved's Trip tab (a collage of up to four shots, dates and the count). The card shows the city, the title, the moment,
  the photo (else a sketch of the line's direction with the sun or moon), "SunWhere"; never coordinates or where You stand.
  The words with it carry the existing share link (opens in SunWhere); the server and a page X can unfold come in phase 2.
- Names fit: the title shrinks to the space left (Arabic and English).

## Decisions for 3.34.0 (2026-11-25)
Owner: "Make the cities collapsible". Claude's calls (not yet confirmed):
- A **tap on a city's heading or cover folds it** (its shots, or in Trip its dates and moments, hide); a tap again opens
  it. The count shows ▾ open, ▸ folded. Folded cities are kept (`folded_cities`), in both tabs.
- **Press and hold** a city now offers **Rename this city** and, with a cover, **Redraw the cover** (the tap that redrew
  it in 3.32 folds now).

## Decisions for 3.33.0 (2026-11-24)
Owner, with screenshots of Saved (Arabic names cut short, "very disappointing" generic skylines): "try much much harder; the
names should be editable and fit; focus on two main landmarks and two minor". Claude's calls (not yet confirmed):
- Claude names the city's **two main and two minor landmarks** and draws each one's **true silhouette as an SVG path**
  (100 x 100 box, even-odd openings; `Covers.svgPath` reads M L H V C S Q T Z, an arc as a line), placed by size; 8 to 20
  plain fillers stay lower. Effort high. Checked live with the owner's key (`CoversLiveTest`, `COVER_KEY`): Riyadh
  (Kingdom Centre, Al Faisaliah, Masmak Fort, TV Tower), Dubai (Burj Khalifa, Burj Al Arab, Frame, Museum of the Future),
  Al Khobar (Water Tower, Ithra, Causeway tower, Corniche Mosque).
- City names come in English (`accept-language=en`) with "Governorate", "Province" and the like taken off
  (`Places.cleanCity`); on a cover the name takes two lines and shrinks to fit; **press and hold** a city's heading or
  cover to rename it for all its shots (the cover keeps). A tap on a cover still offers Redraw.

## Decisions for 3.32.0 (2026-11-24)
Owner: "Make it possible to regenerate, and generate for old ones already created before this update". Claude's calls (not
yet confirmed):
- Saved, Shots, with covers on: a row "1 of 2 cities have a cover." (and how many shots still wait for their city) with
  **Make covers**: it asks old shots for their city and draws every city without a cover, at once. While Claude draws,
  the row says "Claude is drawing the cover of Riyadh (about a minute each)."; a failure is said there.
- A **tap on a cover** asks "Redraw the cover of Riyadh?" (about a minute and 2 US cents); Redraw deletes the old one and
  draws it again (`Covers.redo`).

## Decisions for 3.31.2 (2026-11-24)
Owner: their `sk-ant-usr-…` key was refused by 3.31.1's check, and "worked for my other app" (autotune sends it as
`x-api-key`, the same as the SDK's `apiKey`). The check now takes any `sk-ant-` key and turns away only `sk-ant-oat…`
(a Claude Code sign-in); a 401 says Anthropic's own message. Replaces 3.31.1's "must start sk-ant-api".

## Decisions for 3.31.1 (2026-11-24)
Owner's phone, after entering a key: "caught in cover … 401 authentication_error: Invalid bearer token". The key was
refused by Anthropic, most likely a Claude subscription's sign-in token rather than an API key. Claude's calls (not yet
confirmed):
- The key dialog checks the key before any request: an Anthropic API key starts `sk-ant-api`; anything else is refused
  with why (a subscription's `sk-ant-oat` sign-in is named: other apps cannot use it; make an API key at
  console.anthropic.com, paid from the Console's credit).
- A refused key, a denied model, a busy service or no network is said in Saved and under the setting, not written to the
  crash log (`Covers.expected`); only unexpected failures are.

## Decisions for 3.31.0 (2026-11-24)
Owner, on 3.30.0: "I dont see the option in the app, i want api only for now", then a crash report from the phone
(`NoSuchMethodError: Field.getAnnotatedType` in the SDK's structured output). Asked what "api only" meant (Claude only,
or no SDK), the owner gave no preference; Claude's call (not yet confirmed): Claude only, keeping the SDK.
- City covers are **Off / Claude** (a two-part switch in Settings, as an either/or setting); 3.30's Photo and GPT, and
  their code, went. A phone left on either reads as Off. Turning Claude on without a key asks for it.
- **Saved offers it where the covers show**: under Shots' words, a row "Add a cover over each city, drawn by Claude."
  with a **City covers** key that asks for the key and turns covers on. Shown while covers are off; a failure is said
  in the same place once on.
- **The crash**: the SDK's `outputConfig(Design.class)` derives the schema with a Java method Android lacks. The schema
  is now written by hand (`Covers.schema`) and Claude's answer read with Jackson (`Covers.parse`); the cover's thread
  catches `Throwable`, so a cover can never close the app (LESSONS.md).

## Decisions for 3.30.0 (2026-11-24)
Owner: "Allow me to connect to an api to generate city covers", then "Claude for now, if doesnt consume usage do all,
including gpt", and, with two pictures of Braun-style map booklets (a city name, a large quarter disc, a grey skyline on a
line), "I want to make it like the picture". Claude's calls (not yet confirmed):
- Settings, **City covers**: Off (default) / Photo (free) / Claude / GPT, with Enter / Change / Remove the key. Keys are
  kept only in this phone's settings and sent only to their own service. Both keyed services spend the owner's API
  credit (not a chat subscription), about 2 US cents a city; the setting says so.
- **Claude cannot make pictures**, so it designs the skyline: a list of shapes (block, tower, spire, dome, minaret, arch,
  opening, mast, wheel, hill, tree, bridge) with place, size and distance, as structured output through the official
  Anthropic Java SDK (`com.anthropic:anthropic-java`), model `claude-opus-5-5`, with `fallbacks: "default"` (beta
  `server-side-fallback-2026-07-01`) so a refusal is answered by another model. The app draws it as the picture's
  booklet cover: paper, an orange quarter disc in the top corner, the skyline in greys on the right, paler far away and
  fading to its foot, on a ruled line over a grey band; the city's name, the count and "SunWhere" (never a maker's
  name) in dark type on the left.
- **Photo** is the city's picture from its Wikipedia article (REST summary, no key; drawings such as flags are skipped).
  **GPT** is OpenAI's `gpt-image-1` at low quality, 1536x1024, cut to the banner; both get a shade and white words.
- A cover is made once per city, the first time the city shows in Saved online, and kept in `files/covers`; a failure
  is tried again on the next run and said under the setting.
- The SDK needs core library desugaring (java.time on Android 7) and brings Kotlin and Jackson: the APK grows from about
  12 MB to about 23 MB.
- Not done: a cover for the Trip tab's file, choosing the disc's colour, redoing one city's cover.

## Decisions for 3.29.0 (2026-11-24)
Owner: "Implement the trips to be grouped by city". Claude's calls (not yet confirmed):
- Each saved shot keeps its subject's **city** (`Trip.Line.city`, `Places.cityName`: city, town, village, municipality,
  county or state from the same Nominatim reverse answer that names the shot; no extra request for new shots). Shots
  saved before 3.29 ask once for theirs when Saved opens online, a second apart (up to 20 a visit).
- Saved, **Shots** and **Trip** both group under city headings with a count ("Lisbon · 3 shots"); the Trip tab then has
  its dates under each city. Cities in the order their first shot was saved; "Other places" (the answer named no city)
  and "Place not known yet" (not asked: no network, a shot from a file or link) last.
- Not done: months as a second grouping (the Trip tab is already by date); renaming a city by hand.

## Decisions for 3.28.0 (2026-11-24)
Owner: share with people who have the app, also with no network: "a file that the app can use, for offline users".
Claude's calls (not yet confirmed):
- **A `.sunwhere` file** is plain text: a line saying what it is and how to open it, then each shot's name and its
  `sunwhere://shot?d=CODE` (the 3.18 code, unchanged). Readable by a person, and a pasted link or the share page's
  address in any text is read too. Up to 200 shots, 512 KB.
- **Sending**: Share on Your shot asks "Send as a link" or "Send as a file (works offline)"; Saved has **Send as file** (all
  shots) and the Trip tab **Send the trip as a file** (the same shots; the trip's days are not in it). The file is served
  by the app's own provider (no AndroidX), only the latest kept in the cache.
- **Opening**: the app takes VIEW of `content:`/`file:` files typed octet-stream or `application/x-sunwhere`, and any path
  ending `.sunwhere`; Saved, **Open a file** (the system picker) is the way when a chat does not offer SunWhere. One shot:
  "Save and open" as a link; several: "Save all". A file without a shot says so.
- Not done: a screen test of the two keys; the trip's days in the file.

## Decisions for 3.24.0 (2026-11-22) — Claude's four calls, waiting for the owner's review
Owner, after reading the 3.6 comparison of two tools against three: "I still see the need for a third mode": the first
aligns a street line, not a subject (a line and the sun height as a slider; the app says where along the line and when,
or when from a fixed spot); the second takes the subject and where the sun height should be and gives all possible
locations and dates; the third builds a specific frame, as is; and a last one, "like now or live", with the current
location, shadows, a daytime slider and AR. Then "build a new release, implementing all; u decide the 4 above, remind me
to review your decisions". The four calls (not yet confirmed):
1. **Sun height in Find the spot: both.** Horizon / Middle / On top on the subject (at the distance chosen: one spot a
   day) and the Sun height slider (any height, the middle of the range; lights no key). Behind you there is no top to
   sit on, so only the slider. The distance is its own slider (it was the "lost" item of 3.6), defaulting to where the
   subject's top stands 4° up.
2. **"Where along the line" in Line up a street = what hides the far end.** Along a street the time hardly changes;
   the buildings at the far end stand higher the closer you are. The When step says where along the street the soonest
   time clears them (as distances from the far end), and when every time is hidden from You, the nearest point along
   the street that sees one, with Move along the street (Undo). Only with the buildings counted and fetched.
3. **Now is a key on Home, not a fourth tool card.** (Reversed by the owner in 3.24.2: a mode card like the rest.) It has no steps and asks nothing; it is a sun path to read (what
   CLAUDE.md said PhotoPills does), so it is kept as a side door, under the tools, above Continue. One screen: the day
   chart, the body on the map, the shadows on the 3D map, Look through the camera (the viewfinder with no subject).
4. **Names:** Line up a street (kept), **Find the spot** (new), Build the shot (kept), **Now**. The far end is "Far end".
Also Claude's calls inside that:
- What 3.6 lost comes back in Find the spot: every day's spot on the map at once, the still picture, Behind you, the
  distance before the picture, the lens as a range (stops 14 to 400 mm; the app names the length that makes the
  subject a third and says when none in the range does).
- Line up a street's "Where the sun sits" pictures went (they were about a subject): the Sun height slider is the
  choice; an old Horizon / Middle / On top choice reads as Any height. The subject's top note went with them. A saved
  shot of another tool opened from Saved keeps the subject's words (its height is kept with it).
- Find the spot's spots are on level ground; Your shot and the viewfinder count the ground, hills and buildings. Its
  spots on foot are checked for water and buildings (map pictures, up to 3 km), the picked one only.
- Your shot from Find the spot offers Build the shot; from Build the shot, Find the spot; from Line up a street, Build
  the shot (the far end as the subject).
- Now keeps its own point (`here`), never touches a tool's points or the Continue card, and a restart stays on it.
- Not done: a guide for Now (its notes explain it), search on Now, Find the spot's spots worked out with the ground's
  height, hills and buildings per spot.

## Decisions for 3.23.0 (2026-11-22)
Round 2 of testing on 3.22.4: Ali (first-time user, phone), an expert bug hunt on the phone (phase 3,
`Documents\SunLighn UX Review 2026-11-22\phase3\bugs.md`, B-numbers) and a computer sweep (`docs/sweep-2026-11-22.md`,
`SweepTest`, S-numbers here, B-numbers there). Owner: "fix all at once". Claude's calls (not yet confirmed):
- **Crashes**: the map's body label read the moon's answer before it was worked out (B-01, B-02: every moon use, and a
  crash on every start). Guarded like the sun's.
- **Lined up means lined up** (B-03): a shot's own time is the viewfinder's "Lined up" moment only when the body is on
  the line then (within 0.6°), or in Build the shot (the planned moment). Your shot says "5° off the line" for a time
  saved off it.
- **Build the shot always behind the subject** (B-04): Line up's Behind you no longer leaks into it.
- **Hidden from here** (B-05): when the times on this line are all hidden (a building, hills, the subject's ground), the
  card says so and names it, and does not offer the other side; no greyed key without a reason.
- **Portrait only** (B-06): the screens had no landscape layout and ran under the side navigation bar. Turn still frames
  a landscape picture.
- **Next** is dimmed but never disabled, so the tap says what is missing (B-07). **Save** twice keeps the first bar with
  Undo and Rename (B-10). The reminder bar says one "reminder" and the phone's time when the place keeps another (B-25).
- **Red-area label** also sits in the shaded strip just above the picture (B-08). **Trip** lines stay left to right
  with Arabic names (B-09). **Pull up** hint applied above the navigation bar (B-11). **Sun height** slider reaches the
  heights the body really has, and Any reads "Any height" (B-12).
- **Build the shot**: the folded reason names the distance that works (B-13); the lens pill hides while Settings are
  open (B-14); the subject's size is kept per subject (B-16); while a new answer is worked out the old one is greyed and
  Stand here waits (S1); spots beyond 3 km are never offered as working (S6); heights below the day's lowest are shaded
  (midnight sun, S4) and the advice follows the shading: higher, lower, or Look in: Next year (S4, S5).
- **Viewfinder**: light status icons (always dark, B-19); the day in the time line once it is another day (B-15); Done on
  the walking panel (S7); the buildings line keeps a right margin (B-20).
- **Restarts** keep the viewfinder open and Back to Saved (S8, S9). A guide opened from Settings closes back to Settings
  (S10). The map's location key says why before Android asks; the first-map card stays 15 s.
- **Maps**: a fit never pads more than the map has (froze on a 66 px map, S2); across the date line it centres instead
  of spanning the world (S3); a shot with no time opens When at half height.
- **Height dialog**: Enter sets the height; an empty value keeps the old height. An empty rename says so (B-24).
- Not changed: B-18 (a Build shot opens with Line up's step numbers), B-21 to B-23 and B-26 (pin placement, status bar
  scrim, TalkBack reading hidden screens, location bar contrast), the rest of B-20, and "Shot 1" reused after renames.

## Decisions for 3.22.0 (2026-11-21)
Owner (with screenshots): give the subject in the viewfinder its own colour; the orange card over the viewfinder "still takes a
lot of space, this is my third time asking"; Build the shot is "unorganised, full of jargon, and the options are persistent,
which they shouldn't" (owner chose: the answer block with When and Stand here must not stay under the open settings). Plus the
rest of Ali's 2026-11-20 findings. Claude's calls (not yet confirmed; Gradle could not run on the PC, `javac` checked the code):
- **Subject colour**: in `FrameView.drawSubject` the subject is blue (`Ui.ROUTE_BLUE` darkened, the subject's colour on the
  maps) with a pale blue lit edge and a thin light outline; buildings stay dark grey. Both Build the shot and the viewfinder.
- **Answer band**: one row instead of a 48 sp time over three lines, a rule and a numbers row. The time at 30 sp on the left;
  beside it three short lines: "Lined up · Saturday 23 Jan", "Golden hour · in 63 days", "2.0° up · 247° WSW · distance 99 m
  ENE". About half the height. Lines shrink (API 26+) before they are cut. Tap still goes to the moment.
- **Build the shot, settings open**: they take the answer's place (Soonest, Distance, When, Stand here and its warning are
  hidden); the row on top reads "Settings"; a **Done** key at the bottom folds them. Order: Light and Look in, then "Where the
  sun sits on the subject" (named over Horizon / Middle / On top), then Distance from the subject, then On foot / Drone.
  Hiding Horizon/Middle/On top and On foot/Drone behind a "More" row was considered and left out: with the answer hidden there
  is room, and the sun keys are used often.
- **Plain words**: the folded row says "75 m away" (not "Distance 75 m"). The Distance note speaks only for a problem ("Nothing
  works at 75 m. Nearest that does: 120 m.", "No distance works here: …") or names the red on the slider; the list of ranges
  ("Results: up to 450 m, 520 m to 730 m…") and "Spots beyond 3 km are not checked" are gone.
- **Red warning under the answer only when this answer has a problem** (no ground to stand on, a building in the way).
  "Shaded red: the sun is never that high…" left the panel; the reason now sits on the shading itself, in a small pill near
  the shaded band that shows most in the picture (just under the compass numbers when it starts at the top; above the
  picture when it has no room inside), drawn last and moved below the sun if it sits there. 3.22.3: a band can sit between
  possible heights (the highest count as possible when no sunset passes them), so it no longer looks only for shading
  that reaches the top (3.22.0 to 3.22.2 drew nothing on the phone); 3.22.4 keeps it off the compass numbers and the heights scale. Shortened to "The sun can't be here" when it does not fit.
- **Line up a street, Never lines up here**: when the chosen side (Behind subject / Behind you) never lines up, the other side
  is searched too; the card says when it does line up there and offers **Show Behind you** (or Behind subject) under Line it up.
- **Home**: Continue sits under the two tools, so they never move when it appears (Ali tapped Continue meaning Build the shot).
- **Location**: no longer asked over a tool's first guide. After the guide closes a bar says "Open the map where you are? Your
  location centres the map and can place You." with Use my location; Android asks only after that tap. Already allowed: the
  map just goes there.
- **Next** that cannot go on says why ("Put your subject on the map first.") instead of nothing. Ali's lost Next tap was not
  reproduced in code: nothing makes Next wait; checked on the phone after release.

## Decisions for 3.21.1 (2026-11-20)
Owner asked for a first-time-user test by "Ali" (Haiku) on the real phone (3.21.0, data cleared), then to fix the two bugs it
found. Claude's calls (not yet confirmed; the Gradle build could not run on the PC, plain `javac` checked the edited files and
the Astro tests ran):
- **Line it up** (When, Never lines up here): `Astro.nearest` takes the same `hiddenBelow` as the search, so the closest
  approach is never one behind the land or a building; the line is turned 0.5° inside the body's reach (`lineUpBearing`) so it
  crosses rather than grazes; the bar says only "You moved round the subject, the same distance away." with Undo (the land and
  buildings that way come later and can still hide it; the card says the answer). `LineItUpTest`.
- **Build the shot with no spot to stand on**: the headline says "No spot on land for this picture" (or outside a building)
  instead of "Soonest · …"; the reason for the red shading is said under the ground's reason, not replaced by it; the ground's
  reason names Distance from the subject in Settings as well as the pinch.

## Decisions for 3.21.0 (2026-11-20)
Owner: "revisit the How it works card, revise and add if needed, make a tutorial for each mode, and a tutorial for the
viewfinder: how to navigate it and its main elements, like what swiping does and what pinch does". Claude's calls (not
yet confirmed):
- "Mode" read as the two tools. One `Tutorial` class, four guides (`Kind`), the same card shape: a picture, a title,
  one line, then the points, each with its icon in the accent (the 3.20 notes).
- How it works, revised: the two tool cards say a little more (where the sun sits; hills and buildings counted; red
  shading), and three cards are new: **Your shot** (the keys light one by one), **On the map** (tap, drag a pin, drag
  the sun, tilt, north), **Saved, and more help** (Saved, Trip, the guides). Six cards.
- A tool's guide is one card per step, numbered ("1 · Your subject"); it comes the first time the tool starts from Home
  (not from Continue) and only once. Build the shot's Help opens it instead of the how-to lines under the picture (the
  same words are on card 2).
- The viewfinder's guide comes the first time it opens, over it. Pictures: the scene drawing itself (path, hours,
  compass, heights), a finger swiping sideways (the sun walks, the time changes) then up (the horizon moves: tilt), two
  fingers spreading (24 → 85 mm, the tower and sun grow in fixed corners), the scale dragged to the Lined up pin and the
  band tapped, the keys. Its words follow the layout chosen in Settings.
- Settings: under How it works, **Guides** with three rows (Line up a street, Build the shot, The viewfinder).

## Decisions for 3.20.0 (2026-11-20)
Owner, from the phone: the notes under When, marked "Bullet point": "make these bullet points with icons, apply app
wise"; then "allow me to move the day by dragging the sun, add north button". Claude's calls (not yet confirmed):
- **Notes are points** (`Ui.note`, `Ui.Note`): one idea each, a small CrossPaths-style icon (16 dp at 12.5 sp, the words'
  colour) then the words. Icons by kind: chart (shaded heights), warning (red: hidden, a building hides the subject, no
  result), height (the subject's top), cube (buildings), hill (the land or the subject's ground hides it), viewfinder
  (tap a time), sun / moon, map (the line), clock (time zone), move (drag a point), info (anything else). Paragraphs
  that held several ideas were split. New icons: `ic_warning` (from the CrossPaths set), `ic_info`, `ic_clock`,
  `ic_hill`, `ic_north` (drawn in its style). Headlines, one-sentence choices and row details stay plain words.
- **Drag the sun on the map**: the sun (or moon) drawn on its day path round you follows the finger; the time is where
  its path (every 10 minutes, read between) passes the finger's bearing, the nearest to the time before, a time below
  the horizon only when none above passes there. Its time is drawn over it while dragged. On the Day chart the
  chart's cursor, the read-out and the shadows follow live; on All times, letting go opens the Day chart at that time
  (the bar says so). Dragging You or the subject still wins when the finger lands on a pin.
- **North up**: a round key under the 3D key, its needle turned to where north is as the map turns; a tap turns the map
  north up and keeps the tilt. Only on the 3D map (MapLibre); the flat map never turns, so it has none.
- Built and tested here for the first time in a while: the Android SDK was installed in the session, the whole test
  suite ran (`ScreensTest.dragTheSunMovesTheDay` new).

## Decisions for 3.19.0 (2026-11-19)
Owner sent a picture of Braun-style small appliances: "Make a new theme inspired by attached", then "just dive in, add it
as a fourth design, and release". Claude's calls (not yet confirmed):
- Named **Appliance**, not after the brand (no maker's name or wordmark in the app; the faces say "SunWhere").
- The sun is the picture's signal orange (#EE5A1E, #FF7A3D at night); the moon stays violet (the accent follows the body,
  3.1). Orange marks the one key that matters: the main button, the round key on each tool, a lit key.
- By day an off-white case with lighter faces; by night the black edition (graphite faces, a black LCD).
- Readout's screens are reused as they are (answer, Your shot, the point steps, Continue); Appliance draws them as an LCD
  and its keys as raised faces. The map is graded like Readout's. The viewfinder, Build the shot and Saved take the colours.
- Pocket map stays the default.

## Decisions for 3.19.1 (2026-11-20)
Owner: the app keeps crashing, "when changing the angle" (the Sun height range), and no log to read. Claude's calls:
- `CrashLog.java`: an uncaught exception is written to `last-crash.txt` as the app dies; the next start shows it (version,
  phone, the stack) with Share, Copy and Close. Failures the app survives are written the same way, marked "caught".
- Shadows (map and viewfinder), the added buildings' outlines and the range slider's rebuild fail soft: caught, written
  down, the app goes on. This hides the symptom, not the cause: the cause is still to be found from the shown text.

## Decisions for 3.18.0 (2026-11-18)
Owner, from the roadmap review: "keep offline maps for later, and users; make the shots shareable by a link that the other
person can get and save; implement the rest" (swap, sun height range, a missing 3D building, the hidden-subject bug).
Claude's calls (not yet confirmed; nothing here was compiled or run: Gradle could not fetch its plugins in the session):
- **Share a shot by a link** (`ShotLink.java`, tested): Your shot has a Share key beside Close. The shot (both points, mode,
  moment, body, name, the subject's name, kind and height, framing) is packed into one short code (deflated, URL-safe,
  about 150 characters) in `https://qawalah.github.io/SunLighn/s/#CODE`; no server, no account (users are not built: a link
  needs none). The page (`docs/s/index.html`, needs GitHub Pages switched on for `docs/`) hands the code to the app as
  `sunwhere://shot?d=CODE`; the manifest takes both (`singleTask`, so a link reaches the open app). The app asks "Save it to
  your shots and open it?" and Save and open adds it to Shots (a new id) and opens Your shot.
- **Sun height is a range** (`RangeBar.java`): Where the sun sits' slider has two thumbs (0° to 20°); the times shown are
  those with the body between them, never narrower than ±0.75° (`ANGLE_SLACK`, a day's change). The pictures still set
  it (Any: the whole slider); a drag lights none. `line_lo`/`line_hi` replace `line_angle` (an old angle becomes a range).
- **Swap You and the subject**: in the three dots (not Your shot, not Build the shot); the points trade places, the kind
  and height stay with the subject, its name goes; Undo in the bar.
- **A missing 3D building** (`UserBuildings.java`, `BuildingDialog.java`): press and hold the map (once the line is set)
  asks Move the subject here / Move You here / Add a building here (or Remove the one added here). A box: height, width,
  depth, turn; kept on this phone; merged into every `Buildings.Area` (the sums, the viewfinder, the shadows); drawn as an
  amber outline on the map. Not stood up in 3D, not shared, mapped buildings cannot be corrected or hidden yet.
- **A building hides the subject** (`Buildings.cover`, tested): the ray from your eye to the subject against the buildings
  between (the subject's own and yours left out, flat ground); the sheet (When, Your shot) and the viewfinder say "A building
  40 m from you (12 m tall) hides the subject's lower 12 m" or "hides the subject from here". Only words: the times are
  about the sun and are not left out. Build the shot does not check it yet.
- Not built, kept for later: offline maps with 3D data; users (accounts).

## Decisions for 3.17.1 (2026-11-18)
Owner: "I want the shadows to reflect in real-time as I change the daytime". The viewfinder already redrew them with
every change of time (its sun and moon move with the ruler). The 3D map now does too: on the Day chart the shadows take
the body's place at the chart's cursor (`MainActivity.updateShadows`, called on every drag, a new shape every half
minute of time); elsewhere they stay at the moment the map shows. Not run here (no build); look on the phone.

## Decisions for 3.17.0 (2026-11-17)
Owner: "Can u cast shadows in the viewfinder", then "only implement the shadow feature, for the 3d map view and
viewfinder". Claude's calls (not yet confirmed):
- `Shadows.java` (tested): flat ground, the shadow runs away from the body, length = height / tan(height of the body),
  cut at 400 m, none under 1°; strength fades to nothing as the body comes down (the moon's is 30% of that). A building
  casts the hull of its footprint and the footprint moved; the subject (a pictogram facing you) casts a parallelogram.
- Viewfinder (`FrameView.drawShadows`): the shot's body (the sun unless the shot is the moon's); one dark shape on the
  ground (overlaps do not double), under the far buildings and the subject; not in AR or Build the shot's planning sky.
  Both layouts.
- 3D map (`LibreMap` layer `shadows`, a `fill` layer under the buildings): only while tilted; for the moment the map
  shows (the soonest of the body chosen, `MainActivity.updateShadows`), from the buildings read for the sums (not every
  building the map draws: the 3D buildings of the style beyond that area cast none) and the subject.
- Settings, **Shadows**: On (default) / Off. Needs no restart.
- Not built: the real build could not run here (Gradle cannot fetch its plugins); only `Shadows`'s own tests ran.
  Look on the phone: the viewfinder's shadow direction against the sun, and the map's shadows against the standing
  buildings.

## Decisions for 3.16.0 (2026-11-17)
Owner: "Redesign the viewfinder as a Braun Dieter Rams design and the tree/building, tower, etc. as well, show me two
concepts", then (with the impeccable skill) asked what to see first (the time and Lined up), what bothered them (not
Braun, crude subjects, too busy, the time control unclear) and which keys they use (all: lens, Compass, Move, Height /
Turn); of the two layouts "both, in the settings switchable", and the pictogram subjects. Mock-ups:
`docs/design/viewfinder-concepts-2026-11-17.html`. Claude's calls inside that (not yet confirmed):
- Braun comes through type, colour, density and one signature each; the controls stay ordinary (no instrument case, no
  poster: the first round's costumes were dropped).
- Answer band is the default. Its band names the lined-up moment nearest the time shown (two days either side, or the
  next one), with the day, the light (the moon: % lit), how long until, the height to a tenth, the bearing and where to
  stand; under the picture one line names the time on screen ("4:05 PM · 7 min before lined up · Golden hour").
- Camera: the status says "● Lined up" at the moment, else "Lined up at 4:12 PM · 7 min later". The lens scale's stops
  are 14, 24, 35, 50, 85, 135, 200, 400 mm; a pinch still sets any length, the yellow mark sits between stops.
- The jump keys of 3.8 ("Sun lined up", "Now") became the band (or the orange key) and, in the band, Now.
- Pictograms (after Otl Aicher): circles and straight edges, solid, at the app's proportions (`KIND_WIDTHS`); the house
  has a 45° roof and an open door; the tower a pod and a mast. Lit on the shot's body's side by a thin edge (from the top
  when the body is straight behind); no edge once the body is 6° below the horizon. Used by Build the shot too.
- In AR the camera fills the picture's own part of the screen (in the Answer band that is not the whole screen).

## Decisions for 3.15.0 (2026-11-17)
Owner: "Can I tilt to see the map in 3D? As an option"; offered a 3D view beside the flat map, the whole map moved to
MapLibre, or a drawn bird's-eye view; the owner chose the whole map ("2 is eventual, so do it"). Design:
`docs/superpowers/specs/2026-11-17-3d-map-design.md`. Claude's calls (not yet confirmed):
- MapLibre Native for Android, BSD and keyless, with the app's raster looks (Map, Terrain, Clear streets) and colours as
  before, and OpenFreeMap's vector buildings as a fill-extrusion layer shown only while tilted (more than 8°). No new
  map style: the owner's looks and colours stay.
- Two fingers tilt and turn it; the **3D key** (a cube under Go to my location) tilts it to 55°, and again lays it flat
  with north up. Tilted, the credit adds "Buildings © OpenMapTiles, OpenFreeMap"; the scale hides (no single scale).
- Settings, **3D map**: On (default where the phone can run it) / Off (the flat map of before, osmdroid). The change
  restarts the screen. A failed start falls back to Off by itself and says so once.
- The screen tests and Ali keep the flat map (MapLibre's engine is native code a computer cannot run); the 3D style is
  checked by `MapStyleTest` and the MapLibre style validator, and was rendered once in Chromium over Al Khobar.

## Decisions for 3.14.1 (2026-11-17)
Owner, from the phone in Al Khobar: "I don't see any" buildings, the subject (a tree) put between buildings on purpose.
Overpass (3.14.0's source) refuses many clients, and the app said nothing when it failed. Claude's calls (not yet
confirmed):
- The buildings come from OpenFreeMap's vector map tiles (the same OpenStreetMap buildings, as map tiles from a CDN;
  free, no key; the address of the week's build read from its TileJSON every 3 days). Credit in Settings.
- In Al Khobar no building has a height or floors mapped (618 in one square kilometre, none with either): the tile's
  stand-in 5 m is read as "not mapped" and 9 m is guessed; the words say so.
- Never silent: When says "Getting the buildings this way…", "Buildings could not be fetched (no network?)", or the
  highest building this way and whether heights are guessed; the viewfinder has one line under the body's
  ("Buildings: 361 near · heights guessed (about 9 m)").

## Decisions for 3.14.0 (2026-11-16)
Owner: buildings as obstacles, in the sums and in the viewfinder, optional; the reason: a sunset the app gave went
behind a block (so the times matter most). Asked whether to switch to Google Maps for its data: no (a key and billing,
and its terms forbid using its buildings in our own sums). Design: `docs/superpowers/specs/2026-11-16-buildings-design.md`.
Claude's calls (not yet confirmed):
- OpenStreetMap buildings through Overpass (replaced by OpenFreeMap tiles in 3.14.1); a failed request is not
  repeated for a minute. Building parts and roof shapes are left out; buildings stand on your ground.
- Line up a street: buildings hide the body like the land does (`hiddenAll`); the sheet names the highest ("A building
  680 m this way, 120 m tall, hides the sun below 9.6°: those times are left out", "about" and "its height is a guess"
  when guessed). The subject's own building (holding the subject point or within 15 m of it) and yours never count.
- Build the shot: only the spot shown is checked, towards the body at its first time, after the picture has stood still
  for 1.2 s; a building in the way is said in the red line, Stand here stays enabled (a height can be a guess). Not on a
  drone.
- Viewfinder and Your shot's picture: each building a flat dark silhouette (one wall per edge) with a faint lit top,
  hazier far away; those beyond the subject drawn behind it, nearer ones in front. Not in AR or Build the shot's
  planning sky. While walking the last buildings fetched are drawn; they are fetched again where you let go.
- Settings, Buildings: Count them (default) / Leave out.

## Decisions for 3.13.3 (2026-11-16)
Owner: "the big sun ... moves fully, to be replaced with the moon". Claude's call (not yet confirmed): during the change
the cover's body slides off past the screen's right edge on a slight arc while the other slides down into the corner
(smooth start and stop), instead of the disc changing colour in place; the moon brings its craters with it.

## Decisions for 3.13.2 (2026-11-16)
Owner on Home: "make a cool transition between the two [Sun / Moon], with intermediate transition in between; also make
the Sun and Where bold and coloured, the rest smaller and keep it in two lines only". Claude's calls (not yet confirmed):
- The change plays for 620 ms before the colours change (Reveal, as before): the body leaving dims (the sun eclipsed by
  a passing shadow), the one arriving brightens with a glow (the sun's rays burst), the underline leaves towards the
  other name and arrives from it, and the cover's disc turns from one colour to the other as the moon's craters fade in
  or out. With animations off it is immediate.
- The cover's words: "Get the sun exactly where / you want it in your photo." on two lines; "sun" (or "moon") and
  "where" 28 sp, bold, in the body's colour; the rest 19 sp.

## Decisions for 3.13.1 (2026-11-16)
Owner on the viewfinder's ruler: "This is confusing"; and "complete the moon circle and put some moon face minimal
details" (Home). Claude's calls (not yet confirmed):
- The ruler (`TimeRuler`): each stop is a pin with its name and time ("Lined up 3:21 PM", "Sunset 4:08 PM") on one
  of two lanes so none hides another; the light strip names its stretches (Day, Golden, Blue, Twilight, Night); the
  time shown is a white playhead with a handle, not the accent the marks use. The marks say "Lined up" (the body is
  the shot's).
- Home (Pocket map, moon): the whole disc, no bite, with five soft craters a shade darker and a faint lit rim.

## Decisions for 3.13.0 (2026-11-16)
Owner, after asking whether the subject's height can be changed: "How about you change angle instead of subject
height?" Claude's calls (not yet confirmed):
- Under Where the sun sits (When, Behind subject) a **Sun height** slider, 0° to 20° in tenths. The pictures move it to
  their angle; a drag picks any angle (`line_sits` 4, `line_angle`), lights no picture, and lists the times the body
  lines up within 0.75° of it (`ANGLE_SLACK`: about a day's change). Under the slider: "From here the subject's top is
  3.6° up and its foot -0.2°", so the height only serves as a guide. The kind and Height keys stay as they were.

## Decisions for 3.12.2 (2026-11-16)
Owner on When's new choice: "This is not clear". Claude's calls (not yet confirmed):
- Where the sun sits (Line up a street) is a row of picture tiles (`Ui.sitsChoice`): the subject as a block on the
  horizon and the body drawn where the choice puts it; under the row one sentence says what the choice means from
  here, in degrees ("Just above the subject's top: 3.6° to 4.6° up"). A short line says what hides low times
  ("Hills this way hide the sun below 1.2°").
- The land's horizon ignores lone spikes: each point counts no higher than the lower of its neighbours, so a tower in
  the surface model is not a hill (the owner's flat coast read "the land rises 3.7°").

## Decisions for 3.12.1 (2026-11-16)
Owner: "why is the building under the horizon?" (Build the shot, a spot 63 m from a 30 m building, "12 m above its
ground"). The 12 m was not ground: Open-Meteo's 90 m model is a surface model that holds roofs in towns, and two
points a cell or two apart can differ by a building. Claude's calls (not yet confirmed):
- Closer than 300 m (`Heights.LEVEL_WITHIN`), you and the subject are on level ground: no rise, no "m above its
  ground" words. Farther, the model's difference is used as before.
- The land's horizon is read from 1 km, not 150 m, so a nearby roof in the model is not taken for a hill.

## Decisions for 3.12.0 (2026-11-16)
Owner asked whether Line up a street should offer where the sun sits on the line, and take the ground's height into
account so a sun "on the horizon" is not hidden. Both were missing: every crossing was listed, and only the subject's
own ground hid a low sun. Claude's calls (not yet confirmed):
- When (Behind subject) has **Where the sun sits**: Any (default), Horizon, Middle, On top (`line_sits`). Horizon =
  up to 2° above what hides it; Middle = within a quarter of the subject's height (at least 0.3°) of its middle; On
  top = from the subject's top to 1° above it. The card's Soonest and All times follow the choice; with none in the
  year the card says so and points to Any.
- The land's horizon (`FrameMath.landHorizon`, tested): the ground's height at 40 points along the way the body must be,
  1 km to 25 km from you (Open-Meteo, one request, remembered; from 1 km since 3.12.1), less the earth's curve with standard refraction; the
  highest angle from your eye. Times with the body lower than it, or than the subject's ground behind the subject, are
  left out, and the list says how high the land rises when it does. Ground only: buildings and trees are not counted.

## Decisions for 3.11.0 (2026-11-16)
Owner, from the phone: an empty area under Your shot's keys when pulled up; the tutorial's Line up a street picture
"empty?"; Build the shot's picture should be a "viewfinder". Claude's calls inside that (not yet confirmed):
- A pulled sheet is never taller than what it holds (its full and half heights stop at its content).
- Tutorial: Line up a street plays the subject tapped, you dropped at the other end, the line, and the sun coming to
  the map's edge along it; Build the shot is a viewfinder (sky, horizon, a tower, frame corners) where the sun comes
  down to sit just on top and its ring shows it placed. Each plays over 2.4 s; a tap plays it again. The street card's
  words follow the subject-first order.

## Decisions for 3.10.0 (2026-11-16)
Owner, from the phone: Build the shot's settings should be a card that goes up and down so the picture is bigger, with
the folded settings (the most important) together with When and Stand here; "ask what target" on Your subject;
"color code" sun and moon in Saved; the keys on Home's crescent unreadable; walking, the small map should point to the
subject. Claude's calls inside that (not yet confirmed):
- Build the shot: the panel is a card with a grab bar. Folded: the answer (where to stand, times, light), When and
  Stand here, the red reason, and the row naming the settings. A drag up (or a tap on the row or the grab bar)
  unfolds Where the sun sits, Light, Look in, How full, Distance and On foot / Drone under it; a drag down folds them.
  The picture takes the room the folded card leaves. Help's words show folded or not.
- Your subject asks **What is it?** once placed (Person, Tree, House, Building, Tower, Peak, each with its usual
  height); the pick sets the kind and the height. The map key names them ("Subject: Big Ben, building 30 m").
- Saved: each shot and trip moment starts with the body drawn in its colour (sun amber, moon violet), and "Sun" or
  "Moon" in its words is in that colour.
- Home (Pocket map): Saved and Settings sit on their own paper keys, readable over the disc and the crescent.
- Walking (Move): the small map turns so the subject is straight up, as the stick's up walks towards it.

## Decisions for 3.9.0 (2026-11-16)
Owner, from the phone, on 3.8: "still no map view of the timeline"; the other times should be grouped ("date from - to /
time from to"), opened when interesting, and split by month; "once done there is no closure, put close as an
option"; on Your shot "I can't see the map and it's messy"; the sun should be at the end of the map, not the line's
own length beyond the subject; rename the app SunWhere. Claude's calls inside that (not yet confirmed):
- The name on the phone and in the app is SunWhere; the package, repository and applicationId stay.
- Day chart: the sheet's head is one line ("Soonest Apr 1 · 05:30", See it), the half height is 60% so the chart and
  the time read above it fit, and the map centres on you, showing the path and the body at the chosen time.
- All times: the year's lined-up times (one a day, `Astro.CHOICES` = 370; a full-year scan, about a third of a second
  on a computer) under month headings; days in a row are one run ("Tomorrow to Nov 30 · 3:21 PM to 3:31 PM · 2° to
  5° up · 14 days", Soonest and Low sun tags) that opens to its days and folds again; a single day is its own row.
- When's card: the day in the label ("Soonest · Tomorrow"), the time alone large, the bearing beside it.
- Your shot pulls like When (half height 50%): the answer, Open the viewfinder and **Close** in its head; the picture,
  where you stand, Save / Remind me / Directions and the other tool under it ("Pull up for the picture, Save, Remind
  me"). It opens at half, so the map shows.
- The sun's badge stands where the line leaves the map's open part (under the bar, above the sheet), not at a distance
  from the line's length; map labels stay inside the map.
- The map's credit and scale sit at the foot of the map, above the sheet; the map keys step aside when the map is too
  short for them. The Clear streets credit is one line ("© OpenStreetMap contributors · Tiles HOT, OSM France").

## Decisions for 3.8.0 (2026-11-16)
Owner, from the phone, after trying 3.7: the flow "my location then target" is inconsistent; the "Use the last" bar is
"so annoying, remove it"; wasted space; the viewfinder not improved at all; nothing seen when moving the day chart
("the map should be squeezed when pulling a card"); the card should hint there is more; "It tells me to use the
soonest but I don't see other options"; Times / Day unclear, "separate tabs"; Build the shot should look like the
other tool, with its icon, on the last page; choosing a day should open the viewfinder at once; "more like the
rendering I sent before"; change the map's style and colours. Claude's calls inside that (not yet confirmed):
- Both tools start with the subject; Line up a street then asks where you stand (Use my location first in its words).
- The map ends where the sheet begins (`squeezeMap`) and the line is fitted again when the sheet comes to rest.
- The sheet says "Pull up for ..." under itself while it hides part of its body; a tap on it pulls it up. A sheet with
  nothing to pull is as tall as its head (the empty band under the keys is gone).
- When: the soonest is a card (rendering-style: the time large, the bearing beside it, where the body stands under);
  its key is **See it in the viewfinder**. Under it two big tabs, **All times** (list icon) and **Day chart** (chart
  icon). All times lists the other lined-up times (up to eight, one a day, `Astro.Found.all`) as ruled rows with a
  viewfinder icon; a tap opens the viewfinder at once (Your shot is under it: Back shows it). The soonest is not
  repeated in the list.
- Your shot from Line up a street ends with **Build the shot** as "The other tool", with its icon.
- Viewfinder: the scene fills the screen; Back, Remind me, Share, Save on top; over the scene at the bottom the lens,
  the time large, the day and the light, where the body is, the ruler, and Compass, Turn, Height, Move.
- Home (Pocket map, Readout): Sun / Moon as two large drawn bodies with their names, the chosen one underlined.
- Map look: the layers key opens a sheet with Style (Map, Terrain, **Clear streets**: the Humanitarian OSM style,
  keyless, hosted by OSM France) and **Colours** (Soft, the design's own; Natural; Paper; Grey; Dark), each seen at
  once on the map; the same two are in Settings.

## Decisions for 3.7.0 (2026-11-16)
Owner asked for a redesign inspired by Braun (two reference images: a Braun-style mock of this app, and Braun
navigation concepts), two choices, then "push both to main, so I can switch between them and test". Kept, as the
owner said: the flow and words, amber sun / violet moon, a dark theme, IBM Plex Sans Arabic; not a copy of the mock.
Claude's calls inside that (not yet confirmed):
- One setting, Design, first after How it works in Settings: Classic, Pocket map, Readout. Pocket map is the default so
  the change is seen at once; Classic stays to compare. A change restarts the screen like Theme.
- Both Braun designs: their own neutrals (Pocket: paper #ECEBE7 / navy night edition; Readout: grey case #E2E1DD /
  black), an orange sun and a violet moon (dark ink on the orange), You blue, the subject an ink mark, the line in the
  body's colour (was green to blue). Only with the accent on Sun and moon; a fixed accent stays as it was.
- Pocket map: Home is a cover (the tagline large, the sun as a quarter disc in the corner, the moon bitten into a
  crescent), the tools as ruled rows; the point steps and Your shot end in a map key (You, Subject, Line; Stand, Sun).
  The map keeps more colour, warmed towards the paper.
- Readout: Continue, the point steps and Your shot lead with a graphite readout (the moment or the subject large,
  three numbers under it); main buttons and fields are round; Save, Remind me, Directions are round keys with their
  names under them; the viewfinder's keys are rings. The map is greyer.
- Not redesigned yet in either: Build it, When, Saved, the viewfinder's scene, the tutorial (they take the colours).

## Decisions for 3.6.0 (2026-11-16)
Owner: "proceed with the mode and other items from the roadmap if they do not conflict" (the roadmap's two tools
instead of three, and its open items). Claude's calls inside that (not yet confirmed):
- The name stays **Build the shot** (the owner knows it; one rename fewer). Home and the tutorial show two tools.
- Where the sun sits is three keys in Build the shot (Horizon, Middle, On top) under the words, always in sight; a
  key snaps the body there (centred on the subject) and keeps it there while the subject, the lens, the height or
  the distance change; dragging the body lights none. Starts on On top (3.0's default, the same `stand_place`).
- Distance (a slider, 20 m to 20 km) and How full (moon: Any, Half or more, Nearly full) are in the folded
  Settings; the summary row names them. Distance is the pinch's other face: it sets the subject's size.
- Not carried over: the lens range (Build the shot has its lens bar; `RangeBar` is gone), the spot list on the map
  (the When chooser lists the days, each with its own spot), the still picture of How you want it, Behind you
  (Build the shot places the body in the picture, so it is always behind the subject).
- A route saved in Where to stand continues in Build the shot (subject → subject, the rest → the compose view,
  Your shot → Your shot).
- Line up a street's link "Where to stand" (under the times) is now "Build the shot", keeping the subject.
- Roadmap items done: When stays on one line (the words shrink to 11.5 sp, then end in an ellipsis; When gets more
  room than Stand here); the trip lists each line's moments once; a subject on higher ground hides the times the
  body is below its ground (behind the subject only), with a line saying so; the Terrain map at night is dimmed less
  (72%, not 55%) so its lines and names stay readable (not yet seen on a phone).

