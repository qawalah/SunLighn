# Lessons learned in this app

What this app taught us, so it is not repeated here or in the next app. The shared list for every app is in
DevStore: https://raw.githubusercontent.com/qawalah/devstore/main/docs/lessons/LESSONS.md

Add a lesson in the same change that fixes the mistake: the rule first, then what went wrong, with the date.
Mark a lesson that would help other apps with `→ DevStore`; once it has been added to DevStore's list, change the
mark to `→ DevStore (sent <date>)`. See DevStore `docs/lessons/README.md`.

<!-- Example:
- **Back never throws work away without asking.** Back during a long reading cancelled it silently. (2026-11-14) → DevStore (sent 2026-11-14)
-->

- **A new mark on a map names itself, and is looked at on the tilted map too.** 6.50.0 drew a thin circle for the horizon and explained it only
  behind a ?; the owner's first words were "what's the circle?". It was also drawn flat over a map tilted in 3D, which no test
  picture showed, because the tests only have the flat map. A word on the mark, and a tilt the tests can set. (2026-12-25) → DevStore
- **A direction has no meaning straight overhead: draw height with it.** The day's path was drawn by bearing alone, on a ring. The
  moon passed 89° up over Madinah, its bearing turned 150° in twenty minutes, and the path became a straight cut across the map. The tests used
  London and Khobar in winter, where nothing gets that high. Seen from above (height as the distance from the middle) there is no
  such jump. Test sky drawings with a body passing overhead. (2026-12-25)
- **Test the way the user did it, not the state they ended in.** A tester let the time play past midnight and "Lined up" went to
  tomorrow. The fix was tested by jumping the time 22 hours, which passed; playing goes through another path (it changes the
  day as it runs), so 6.44.0 went out with the bug still there for the very case reported. (2026-12-24) → DevStore
- **When people keep guessing a direction wrong, give them a way with no direction.** Nearly every tester dragged the time scale
  the other way first. A tap on a time goes there; nobody has to know which way it runs. (2026-12-24) → DevStore
- **A test driver that copies the phone must also copy what the phone does after the app closes.** Back on Home closed the
  app, but Robolectric kept the closed screen. Every later Back then read "the app closed", and the location answer was
  dropped (the app ignores a closing screen). Ali scored two tasks hard for a bug that was only in the driver. Check a tester's
  worst findings against the driver before fixing the app. (2026-12-21) → DevStore
- **Read a map building's base as well as its top.** OpenFreeMap tiles give `render_min_height` for a part that starts
  above the ground (a bridge deck, a big wheel's capsules, an overhang). The app read only the top, so the London Eye's
  capsules, 131 to 136 m up, were walls from the ground to 136 m. It told Ali that the Eye hid Big Ben's sunset from where
  he stood. A floating part hides only the band it covers. (2026-12-21) → DevStore
- **A message for one step waits for that step.** Describe it worked out where to stand in the background. Its "Moved 90 m
  along the line" bar, and its "a moon shot, from your words" note, were said while another step showed, then replaced
  before the step they were about came up. Keep such a message and say it when its step shows. (2026-12-21) → DevStore
- **A key named Change goes to where the thing is changed, whichever way the step was reached.** Where to stand's Change
  stepped back, which from Describe it meant the words, not the choices the user wanted to change; Ali (6.36.0) expected
  How you want it. (2026-12-21) → DevStore
- **One thing on the map is one search row.** "Oxford Street" came back as five rows, the map's stretches of one street,
  told apart only by "1.7 km" to "2.7 km"; merge them before listing. (2026-12-21) → DevStore
- **One rule for which day a moment falls on, used by every count and every list.** A trip's book headed its days by the
  place's calendar but counted its shots by the phone's: a 12:28 AM moon over Paris was Dec 28 in Paris and Dec 27 on a London
  phone, so "Save the trip · 11 shots" gave a book and a cover of 10 while Saved's Shots said 11. (2026-12-21) → DevStore
- **A word the user said is a condition, not a preference the app may trade away.** Describe it read "sunset … sun on top of
  Big Ben", then lifted the heights to where the lens framed the tower a third of the picture, and answered 12:56 PM at 14°.
  Keep what was said (the low sun) and give way on what was not (the subject's size), and say what was given up. (2026-12-21)
  → DevStore
- **A view asks for the height it draws.** The day chart measured 132 dp and drew about 184 (the plot, the light strip, the
  hours under it): on every screen its foot was cut, which the owner read as "the graph is squeezed", and three releases
  moved the sheet round it instead of looking at the view's own `onMeasure`. When a drawing looks cut, compare what
  `onMeasure` asks for with the lowest thing `onDraw` paints first. (2026-12-20) → DevStore
- **Every screen is checked in every window class it can open in.** Phone upright, phone on its side, upright tablet,
  tablet on its side, split screen: the tests walked the phone and a few wide screens, so the viewfinder's time scale
  on a phone on its side was a sliver under its keys, Edit buildings' head and foot took half that window, and Home on a
  tablet left half its page empty, all unseen. A test that walks the main path in each class and saves the pictures
  (`WideAuditTest`) is the cheap guard. (2026-12-20) → DevStore

- **A hint never takes the room of what it hints at.** Now's "Pull up for the whole day" stood over its own chart, and the
  half height's cap (66%, set for map steps) cut the chart under it: the owner saw a cut graph and a useless key. A step whose
  half height already holds what matters has no hint, and its half height is its content's. (2026-12-20) → DevStore
- **A step made of choices opens at the height that shows them, and its Back is the step before.** How you want it kept the
  last step's small height ("Pull up for every choice"); opened full, its Back still halved the sheet first, a wasted press.
  (2026-12-20) → DevStore
- **A script that cuts a file between two markers finds the end marker after the start and checks each is unique.** A
  slice from `index(start)` to `index(end)` matched the wrong occurrences and wiped 4,400 lines of MainActivity; caught only
  because the compile failed. (2026-12-20) → DevStore
- **A view put back into the tree runs its attach code again.** Moving a leaving page to the overlay to animate it out
  re-attached Saved (which releases its maps on detach) and the viewfinder (sensors, camera); those go at once instead.
  (2026-12-20) → DevStore
- **A page that animates out leaves the view tree first.** Left in place while it faded, it still took touches and the
  tests' finds; on the overlay it only draws. (2026-12-20) → DevStore
- **A social tab never ends in a sentence pointing elsewhere.** People signed out said "Make an account in Settings" with
  no key and nothing to look at; it now has the key and the public guides under it. (2026-12-20) → DevStore
- **A saved item's "unchanged" check covers every field the person can edit.** A shot counted as the same while its points
  and moment were, so a line of sight (no height) chosen on a saved shot was never written, and the Saved key did nothing.
  (2026-12-17) → DevStore
- **One screen's own setting never changes another screen's answer.** Closing the viewfinder on an upright phone saved
  "portrait", and Find the spot read it for its distances: "590 m to 730 m" became "no distance works" after a look in the
  viewfinder. (2026-12-15) → DevStore
- **A request that takes more than a few seconds counts its seconds and can be stopped; leaving or starting over drops it.**
  Describe it waited minutes with no way out, and an answer asked for before Back landed in the next, empty Describe it.
  (2026-12-15) → DevStore
- **When the app passes over the best answer for a reason, it says so where the answer is shown, not only in a passing bar.**
  The soonest spot was on the river, so another day was picked; the list still marked the river spot "Soonest" and the
  head and the list disagreed. (2026-12-15) → DevStore
- **After the first screen, a path keeps the name the person chose it by.** They picked "A subject" or "A street", then met
  "Find the spot" and "Line up a street" on Continue and in the guides, and the step count restarted in each branch.
  (2026-12-15) → DevStore
- **A timer that redraws a screen never restarts the work the screen is waiting for.** Where to stand redrew itself every
  second to count its seconds, and each redraw started the same search again: a search longer than a second never came
  back ("Working it out… 40 s"). A monkey test caught it as a hang. (2026-12-16) → DevStore
- **"Skip" skips.** Skip for now led to a setup step (Your gear); two runs in a row read it as not skipping. (2026-12-15) → DevStore

- **A thing set aside from one list for another must be drawn by the other, or put back.** The viewfinder took every building
  within 15 m of the subject's pin out of the buildings to draw it as the subject, then drew it as the subject only when its
  height matched: a tower beside the pin, its height set by the owner, was drawn by neither and vanished. (2026-12-15) → DevStore
- **Before keying anything on an id from someone else's data, check on real data that the id names one thing.** OpenFreeMap's
  tiles pack a block of buildings into one feature under one id (a Khobar tile: hundreds of buildings, four ids), so editing a
  second building's height undid the first, and the 3D map hid the whole block. Match a building by its outline. (2026-12-14) → DevStore
- **When an AI reads a request it cannot meet as said, the app moves it to the nearest one that works and says what it
  moved, before showing anything.** "Full moon over Tower Bridge" came back as on top at 0° to 6°, where no distance the
  lens frames could work: a red "no distance works" was all the tester got. (2026-12-14) → DevStore
- **An answer that sends the person elsewhere starts clean, even inside one path: what a sibling answer set is not kept.**
  Back to the Shot planner's question and on to A street kept Big Ben as the far end; Describe it kept the last task's
  sentence and new words were typed into its middle. (2026-12-14) → DevStore
- **A long list's one main key is also at its top, and a time in another zone names the zone and keeps it when saved.**
  Ten planned shots took 9 to 26 scrolls to reach Save the trip; a card said 2:35 AM and the saved trip 1:35 AM. (2026-12-14) → DevStore
- **The reason for a permission comes before Android's question, in the app's own words, every time.** Save the trip
  asked for notifications with no reason first. (2026-12-14) → DevStore

- **A tour is offered, never pushed: the end of a guide is Got it, and the tour waits as its own key where the person
  starts (Home), glowing until it is first used.** 6.11 ended the first overview on "Take the tour / Not now"; the owner
  read it as being forced into a tour. (2026-12-13) → DevStore
- **A guide's example is one plain, real shot ("Sunset behind Big Ben"), never a clipped clever line.** "Even the sun
  between two towers." read as nonsense, and a card made only of examples taught nothing. (2026-12-13) → DevStore
- **What the AI reads from someone's words is carried to the end, field by field; a hand-off never resets a choice to its
  default.** "A full moon, high, the moon lit" became a 23% moon at 11:35 in daylight: Describe it's schema had no field
  for how full or how dark, and the hand-off to Find the spot set How full to Any outright. Give the model a field for
  every condition a user can say, tell it no condition may be dropped, and test the whole path with the user's own words.
  (2026-12-13) → DevStore
- **A tour over the real app points and waits; it never acts and never takes a touch outside its own card.** It reads the
  app's state to move on, so a press, a point set or Back each show the step that fits where the person is; a tour that
  counts taps or blocks the screen breaks the moment someone does it their own way. (2026-12-13) → DevStore
- **A mode's guide starts with the same card as the mode picker, then its steps; a point that has more to say is a real
  key (a bordered row with a chevron) that opens it in place.** The owner found the picker's card (what you give, what you
  get) clearer than every mode's own guide, and the guides' flat points left nowhere to go for the why. (2026-12-13) → DevStore
- **A guide's picture is an illustration of the world, never a drawn copy of the app's controls.** The overview drew the
  Sun / Moon switch and a filled "Stand here" in the same accent as the real Next, and other guides drew key discs, chips,
  a three-part switch and text fields with a caret; people read them as keys to press now. Show the city, the map or the
  view; say a control's name in the words. (2026-12-13) → DevStore
- **A bar that says what happened never squeezes its words into a column beside its keys.** A long tip with two actions
  was laid out in one row and wrapped to five lines a few words wide; a long message, or one with two keys, takes the
  bar's width with its keys on a row under it. And a first-time tip that repeats what the sheet already says is noise:
  the sheet is the instruction. (2026-12-13) → DevStore
- **A step that asks for a point on the map does not take the first tap at the whole world's zoom.** On a fresh install
  with no location the map opens on a continent, and one tap put the far end in another country; a tap there zooms in on
  where it landed, and the next one places the point. (2026-12-13) → DevStore
- **A search over days never stops at the first empty stretch: it looks to the end of the days asked.** Build the shot's
  search for the sun at a height gave up after three days without a pass, so under the midnight sun (which reaches a low
  height only weeks later) it said "never gets there" while the shading, which looks at every day, allowed it. (2026-12-13)
- **A test helper that waits for a screen names something that screen still has.** The screen tests' way Home waited for a
  card removed in 6.0, pressed Back once too often and closed the app; five tests then failed far from the cause.
  (2026-12-13) → DevStore
- **A release that adds or renames a way in updates its guides in the same change: the overview, the chooser, a guide of
  its own, its first-time tip, Settings' list and the "How … works" behind the three dots.** 6.1 to 6.7 added the Trip and
  Shot planners, Describe it and Where I'll stand with no guide; the three dots on those screens opened Line up a street's
  guide, and the overview still said "Pick a mode". A test now draws every guide and fails on a cut line. (2026-12-13)
  → DevStore
- **A Paint kept between frames sets its own alpha before every shader it draws.** A gradient is drawn at the paint's
  alpha, which was whatever the last `setColor` left: Welcome's night sky came out at 35% (a crater's colour from the frame
  before), so an animation would flicker on the phone. Seen only because a test drew the frames to a picture.
  (2026-12-13) → DevStore
- **A check limited by distance says what it skipped, or checks everything.** The ground check stopped at 3 km and returned
  "unknown", which the screen read as fine: a spot 4 km out at sea showed with no warning and Stand here allowed it.
  (2026-12-08) → DevStore
- **A door into another screen remembers where it was opened, and Back returns there.** Change it by asking on Your shot
  opened the AI planner's trip page; Back went to the trip's book (looking like an old plan), and when the shot's edit page
  could not open, the whole plan showed. The same lesson as 4.27.1 and 5.12: every new door needs its own way back.
  (2026-12-08) → DevStore
- **A screen that holds a text field never rebuilds itself on an inset change.** Home rebuilt on every change of its
  bottom inset; the keyboard is one, so the field was replaced as soon as the keyboard came up and the keyboard closed
  ("I can't enter any text"). Only pad for the new inset; and if a rebuild must happen, carry the words and the focus
  over. (2026-12-08) → DevStore
- **A bar that moves pages to the front must keep the tab bar on top, and nothing that hides "what is under the top
  page" may hide the tabs.** The message bar brought People over the tabs, then the layer under it was made invisible:
  any message in People took the tabs away. (2026-12-08) → DevStore
- **A key that can only refuse is not a key.** Your own guide's heart was a dimmed key that said "You cannot like your
  own guide"; show the count instead. A Follow or Friend key that does not know the state offers what is already done:
  each row asks the network and names the state (Following, Asked, Friends). (2026-12-08) → DevStore
- **A form dialog stays open until its answer is in.** A taken name closed Make an account and lost what was typed,
  password included; the dialog now keeps it and says why under the fields. (2026-12-08) → DevStore
- **A kept copy of a thing follows the thing.** The planner kept each shot's idea; a shot turned to the moon later kept
  the sun's idea, and its edit page said Sun. When the shot and its kept idea disagree, the shot wins. (2026-12-08)

- **Keep what a picture was drawn from, not only the picture, when it is shown at more than one size.** The trips'
  covers reused the city's 3:1 banner with the sun disc baked in: on the shelf the disc started halfway down the card (the
  corner looked wrong) and on its side the card grew to half the screen. 5.2.0 keeps Claude's design and draws the skyline
  and the disc for each card's own size and corner. (2026-12-06) → DevStore
- **A key's touch area is 48 dp even when its icon is small.** The ?, the three dots and Saved's row keys were 36 to 40 dp,
  found only by measuring the code (B of the 5.1.4 critique); pictures of the screens never show a touch area. Size the
  key, not the icon. (SunLighn, 2026-12-06) → DevStore
- **The extra room of a big screen must not undo what the phone folds, nor lead with a chart where the app answers.**
  5.1 opened every Build the shot setting beside the picture "since there is room", which cut When to "Tomorrow to De…" and
  lost the answer among choices; the tablet viewfinder pinned its keys 600 dp under the lens; tablet Home's largest thing was
  a sun-path chart. Keep the phone's folding, keep related controls together whatever the height, and put the answer in words
  above any chart. (SunLighn, 2026-12-05) → DevStore
- **On a big screen, fill the room with what the product is for, never with the phone's screen made wider.** Home on a
  tablet on its side was the phone's contents in a wide page, the lower half empty; the owner marked it. The fix was
  content that belongs there (Today: the day's light where the map is, the answer first), shown only where the window is
  tall enough. And a Robolectric qualifier change does not resize the decor view: judge resize pictures with that in mind,
  and test a resized window by its layout pass, not its picture. (SunLighn, 2026-12-05) → DevStore
- **Landscape is a new layout, not the portrait column stretched or split.** 5.1 put Home's cover in a pane of its own
  (three panes with the rail) and stretched the trip book's column, and the owner called both lazy. Ask what the wider shape
  is for: Home's contents in two columns under one masthead, an open trip as an open booklet's two pages. (SunLighn, 2026-12-04) → DevStore
- **A help key sits by the words it explains, never in a column beside a control.** Settings put each ? at the right end of
  its row, so it met the edge of a full-width switch on one row and a narrower dropdown on the next, unaligned even upright.
  The ? now follows the setting's name, and every control spans the card. (SunLighn, 2026-12-04) → DevStore
- **Undo beats "are you sure?".** Remove and Delete trip asked first, so every removal cost two taps and a reading; acting
  at once with Undo in the bar is as safe and quicker. Keep a question only where both answers are wanted (Replace / New
  shot). (SunLighn, 2026-12-04) → DevStore
- **A new field on a full screen pushes the last row off it.** Home's ask box sent Continue under the tab bar; a layout
  test that measures the last row against the bar caught it. Give way elsewhere (the tagline) when the screen is fullest.
  (SunLighn, 2026-12-04)
- **Say one thing in one set of words.** Your shot said "Sunset at Big Ben · 2° up", the plan card "Afternoon, going down ·
  7.4° up" and the trip card "Distance 452 m · 7° up", so the same shot read as three. One formatter (`Fmt.shotLine`) for
  every place that describes it. (SunLighn, 2026-12-02) → DevStore
- **An empty answer is a failure of the asker, not the user.** The planner could return no shot at all when every idea was
  asked too narrowly; widen what was asked by itself, and say what was widened. (SunLighn, 2026-12-02) → DevStore
- **A fallback that adds items by date undoes a membership field.** 4.25 gave each shot its trip, but kept "a shot of no
  trip shows in every trip on its days"; deleting a trip unnamed its shots, and they spread into every trip on those days,
  later ones too. Belonging is decided once, when the item is made, and shown only from the field. (SunLighn, 2026-12-02) → DevStore
- **Marks and answers come from one calculation.** The edit page marked distances from the body's highest point and answered from
  the full search, so it said "works 20 m to 10 km" over "Nothing works". Derive the hints by running the same code the answer
  runs. (SunLighn, 2026-12-02) → DevStore
- **Never offer a time already past.** The planner searched from the first day's midnight, so at 15:04 it offered 07:30 today.
  Every list of future moments starts from now. (SunLighn, 2026-12-02) → DevStore
- **A Back rule covers every new way in: list the entry points and test Back from each in the same change.** The rule
  "Back returns to where the screen was opened from" was written in 4.20 for the planner; 4.27 then added Plan it (a
  trip's To plan opening Find the spot) and Back walked the tool's steps to Your subject instead of the trip. Each new
  button that opens a screen gets its row in the Back table and a test that presses Back. (SunLighn, 2026-12-01) → DevStore
- **Dedupe by the whole thing, not its name.** To plan kept one entry per landmark, so a sunrise and a moonrise of the
  same tower became one and the owner saw a single subject. Two items are the same only when every field that makes
  them differ matches. (SunLighn, 2026-12-01) → DevStore
- **Never rebuild a page from inside a view's own touch callback: post it.** The edit page called removeAllViews()
  from its slider's ACTION_UP listener; on the phone Android's layout pass then walked a removed child and crashed
  (NullPointerException in dispatchCollectViewAttributes). Robolectric never showed it. (SunLighn, 2026-12-01) → DevStore
- **Membership is a field, not a date range.** Trips found their shots by date, so two trips on the same days showed each
  other's. Give the item the id of what it belongs to. (SunLighn, 2026-12-01) → DevStore
- **An item opened to be changed is saved over itself, or the user is asked.** A saved shot opened from Saved and
  changed in the viewfinder was saved as a new shot without a word, so edits looked lost and copies piled up. Remember
  where it came from and ask: Replace it, or New shot. (SunLighn, 2026-11-30) → DevStore
- **Back returns to where the screen was opened from, not to its usual parent.** The AI planner opened from a trip's
  Change the plan went Home on Back; the owner was furious. A screen reached from several places remembers which. (SunLighn,
  2026-11-30) → DevStore
- **"Change" edits what is there; it never starts from scratch.** Change the plan opened an empty form and replaced the
  whole trip; the owner wanted to move one shot. Open the existing items with their own controls, and keep their ids so
  photos and reminders survive. (SunLighn, 2026-11-30) → DevStore
- **Never trust a search's order to name a picture: check the result's own name and place.** The Madinah station got the
  city's article (the Prophet's Mosque) because it came first and stood within 5 km. Require a shared distinctive word (not
  the city's) and a short distance, nearest first. (SunLighn, 2026-11-30) → DevStore
- **When an AI picks parameters that the app turns into something physical, tell it the consequence and cap it.** Claude
  chose low sun heights for tall landmarks, which the geometry turned into spots 2 km away. Give the AI the rule with an
  example, cap the result in code, and show the working on a debug page. (SunLighn, 2026-11-30)
- **Ask for what a feature needs before the form, not after it.** The AI planner asked for its API key only at Make the
  plan, after the whole form was filled; a first-time tester gave up there. Say what is missing at the top, with the key
  that fixes it. (SunLighn, 2026-11-30) → DevStore
- **The answer names what the user chose between.** Light "Any" gave a sunrise to a tester who wanted a sunset, and Your
  shot never said "sunrise". When a result could be either of two things, its headline says which. (SunLighn, 2026-11-30)
- **Pages of the same rank get the same head.** Saved and People had a Back arrow on the left and Settings a × on the
  right, all three tabs that do the same thing; each was added in a different release copying a different neighbour.
  When a screen is added beside others of its rank, copy their head (one helper, `Ui.pageTitle`), and a tab's page has
  no Back key at all. (SunLighn, 2026-11-29) → DevStore
- **A message bar is placed against everything it can cover, not only the sheet.** On Now the tall sheet pushed the bar
  over the step bar and its Back. Cap its position under the top bar. (SunLighn, 2026-11-29)
- **A screen that shares "the trip" shares the trip, not everything.** Send the trip and Share as a picture passed every
  saved shot; the owner's card said 8 shots for a 4-day trip. Name what a key acts on and pass exactly that. (SunLighn,
  2026-11-29) → DevStore (sent 2026-11-29)
- **A picture shared out must mean something to someone who has never seen the app.** The trip card drew each shot as a
  block, a line and a dot; the owner could not tell what it was. Show real things (the cities' landmarks, photos) and say
  in words what it is. (SunLighn, 2026-11-29) → DevStore (sent 2026-11-29)
- **Every place that suggests a spot runs every check the others run.** Find the spot refused spots on water from 2.1; the
  AI planner (4.2) reused its sums but not its checks, and suggested spots in the water. When a new screen reuses an
  answer, list the checks the old screen makes on it and share them in one function (`Planner.problem`). (SunLighn,
  2026-11-29) → DevStore (sent 2026-11-29)
- **A result many views wait for tells every one of them.** Two cards asked for one landmark photo; the second call was
  dropped as "under way" and its placeholder never filled. Keep a list of everyone waiting and tell them all. (SunLighn,
  2026-11-29)
- **Test the very view the owner named, not a neighbour that shows the same idea.** 4.10's "both on Now's timeline" set
  Both on Line up a street's Day chart (two charts, one helper each); the test read Now's text readout, which did show both,
  so it passed while Now's chart drew the sun alone. Fixed in 4.11.0, and the test now asks Now's chart itself.
  (SunLighn, 2026-11-29) → DevStore (sent 2026-11-29)
- **An opaque full-screen page does not stop Android drawing what is under it: hide what it covers.** SunWhere's pages
  (Home, Saved, Settings...) lay over the live map, its sheet and Home; every frame of every animation drew them all.
  Settings becoming a page over Home (4.9) made three full screens a frame and the owner found every animation laggy.
  Fixed in 4.10.1: the views under the top page are made invisible while it is there. (SunLighn, 2026-11-29) → DevStore (sent 2026-11-29)
- **A Java library that passes its tests on a computer can still miss methods on Android: run its code path on a phone,
  and never let a background job's failure reach the crash handler.** The Anthropic Java SDK's class-based structured
  output (`outputConfig(Design.class)`) derives the schema with `Field.getAnnotatedType`, which Android's runtime does not
  have: the first city cover crashed the app with `NoSuchMethodError`, and `catch (Exception e)` did not catch it (an
  `Error`). Fixed in 3.31.0 by writing the JSON schema by hand (`JsonOutputFormat.Schema`) and catching `Throwable` in the
  cover's thread. Robolectric runs on the JVM, so it could not show this. (SunLighn, 2026-11-24) → DevStore
- **A cloud Claude session has no Android SDK and no way to build until you give it one.** Fetch
  `https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip`, put it in
  `cmdline-tools/latest`, accept licences, install `platforms;android-35` and `build-tools;35.0.0`, set
  `sdk.dir` in `local.properties` (git-ignored). Then run `./gradlew testDebugUnitTest assembleRelease`.
  Gradle downloads through the proxy fail at random when run in parallel: use `--max-workers=1` and just run it
  again. (SunLighn, 2026-11-14) → DevStore (sent 2026-11-14)
- **A push to a session branch is not built by CI.** The release workflow runs for `main` and pull requests only,
  so a branch push proves nothing. Build and run the tests locally before the push that releases.
  (SunLighn, 2026-11-14) → DevStore (sent 2026-11-14)
- **Save the user's work as you go, so Back never needs a question.** SunLighn stores the line and map position on
  every change; Back just leaves, and Clear has an Undo instead of a confirmation. (SunLighn, 2026-11-14)
- **Fetch a map tile and look at it before choosing a tile server.** Free tile servers change terms; CARTO's dark and
  light maps now return an "API KEY REQUIRED" picture instead of a map, and a build still succeeds. Download one tile
  with curl, open it, and keep the credit text the server's licence asks for on screen. For a dark map without a
  dark server, invert + rotate hue 180 degrees + dim and tint (not a plain inversion). (SunLighn, 2026-11-14) → DevStore (sent 2026-11-14)
- **Reuse the shared icons as vector drawables, not hand-drawn copies.** The CrossPaths `icons.js` path data goes
  straight into `res/drawable/ic_*.xml` (stroke 1.8, round caps, tinted in code); Android reads the SVG arcs as they
  are. My first hand-drawn "locate", "help" and "layers" icons drifted from the set and had to be redone. Bundle the
  shared font in `assets/` and load it with `Typeface.createFromAsset` (works on every API level). (SunLighn, 2026-11-14) → DevStore (sent 2026-11-14)
- **When Gradle says "Could not find x.jar" for a file that downloads fine with curl, it has cached the miss.**
  Stop the daemon (`./gradlew --stop`), delete `~/.gradle/caches/modules-2/metadata-*`, and run again. Do not loop
  this: every wipe makes Gradle ask Maven Central for everything again, and after a few rounds it answers 429 Too
  Many Requests; wait a few minutes then. (SunLighn, 2026-11-14) → DevStore (sent 2026-11-14)
- **No emulator in a cloud session (no KVM): check screens with Robolectric.** A test that launches the real
  activity, presses its keys by text or description, presses Back and saves PNGs (`@GraphicsMode(NATIVE)`) caught
  layout and Back mistakes without a phone. It needs `android.useAndroidX=true` and
  `unitTests.includeAndroidResources = true`. (SunLighn, 2026-11-14) → DevStore (sent 2026-11-14)
- **osmdroid's `zoomToBoundingBox` never returns on a map that has no size yet.** Calling it from a result that arrives
  before the first layout (a background search finishing fast) freezes the app. A Robolectric test that pressed
  through the screen found it; guard with `isLayoutOccurred()` and `addOnFirstLayoutListener`. (SunLighn, 2026-11-14) → DevStore (sent 2026-11-14)
- **One container, one job.** When a card has grown tabs inside flows inside a scroller, stop adding to it: give
  the answer a sheet that can be pulled (peek, half, full) and give any view that needs the screen the whole
  screen. Seven releases each added a feature to SunLighn's one bottom card until the viewfinder was a stamp and
  the answer was the smallest text on it. (SunLighn, 2026-11-14) → DevStore (sent 2026-11-14)
- **One shape, one meaning, for controls too.** Tabs, an either/or switch, filter chips and values (a slider, a
  pinch) must not share a look. SunLighn used the same pill for all four, two rows of them stacked. Keep a small
  table of shapes in the app's `CLAUDE.md`. (SunLighn, 2026-11-14) → DevStore (sent 2026-11-14)
- **A tap never moves work that is already placed.** A tap may place what is missing; moving a placed thing takes
  a drag or a press-and-hold that asks. SunLighn's third tap silently moved whichever point was nearer.
  (SunLighn, 2026-11-14) → DevStore (sent 2026-11-14)
- **The headline is the answer, not the measurement.** The largest text on SunLighn's card was the bearing
  ("230° SW · 451 m"); the time the user came for was a list row. (SunLighn, 2026-11-14) → DevStore (sent 2026-11-14)
- **Render test pictures at a phone's density.** Robolectric defaults to 1 pixel per dp, so a 1080 px picture
  shows the screen three times too small to judge. Add `qualifiers = "w360dp-h780dp-xxhdpi"` to `@Config`.
  (SunLighn, 2026-11-14) → DevStore (sent 2026-11-14)
- **Size a pager's pages while measuring, never from onSizeChanged, and test that a page has a size.** SunLighn sized
  its tutorial cards in onSizeChanged; the test picture was empty, this file called that a quirk of the test, and
  in 3.1.0 the owner saw the same empty pages on the phone. A blank test picture is a bug until shown otherwise:
  assert the page's width and its words' size after a real layout. (SunLighn, 2026-11-14, corrected 2026-11-15) → DevStore (sent 2026-11-15)
- **Test the screens on someone who knows nothing, before the owner does.** Give a small model (Haiku) only the
  pictures of the real screens and one neutral line on how each was reached; no code, no docs. Ask what each is
  for, what it would press, and where it would give up. Then tell it what the app does and ask what the app should
  have said itself. SunLighn 2.0.0 looked finished and the tester gave up at the viewfinder: five unlabelled icons
  and a word ("the line") that was never introduced. (SunLighn, 2026-11-15) → DevStore (sent 2026-11-15)
- **A list that repeats itself is one row.** Seven days of "Stand 350 m ENE" are one row with a date range.
  (SunLighn, 2026-11-15) → DevStore (sent 2026-11-15)
- **"Never" is an answer, and it comes with the nearest thing that works.** SunLighn said "never lines up" and
  stopped; it now shows the closest it comes and a key that makes it work. (SunLighn, 2026-11-15) → DevStore (sent 2026-11-15)

- **Every route ends on a screen that says what you can do next.** In 2.1.0 "Stand here" placed the pin and
  opened the viewfinder, and the owner was left on a map wondering "now what?". 3.0.0 ends every tool on "Your
  shot": the moment, then Open the viewfinder, Save, Remind me, Directions. (SunLighn, 2026-11-15) → DevStore (sent 2026-11-15)
- **Back walks back through the steps before it leaves the app.** 2.1.0 closed overlays and then left, so on the
  map Back felt like "minimise". Model the route as steps (tool, step) and let Back pop one; only the first screen
  leaves. Test Back on every step. (SunLighn, 2026-11-15) → DevStore (sent 2026-11-15)
- **Never change the layout from inside a layout pass.** A layout-change listener rebuilt the Home screen while
  the map was being laid out; the new cards kept a size of zero and the screen was blank in the test picture. Post
  the change (`view.post(...)`) and skip a rebuild when nothing changed. (SunLighn, 2026-11-15) → DevStore (sent 2026-11-15)
- **A test that reads the clock must not depend on which event comes first today.** A Saved test waited for "Sun
  behind subject"; later in the day the moon came first and it failed with no code change. Assert what holds at
  any hour (" behind subject · "). (SunLighn, 2026-11-15)
- **A mode the whole app is in is shown, not only written.** SunLighn's Sun / Moon was a word in a switch, and the
  tool cards were numbers; the owner asked for icons and for the colours to follow the mode. Give each mode and
  tool a drawn icon (in the middle of its card, words beneath), let the accent follow the mode, and change the
  colours with a circle that grows from the finger over a picture of the old screen, never a restart flash.
  Rewrite the palette object in place; only a theme change needs a restart. (SunLighn, 2026-11-15) → DevStore (sent 2026-11-15)
- **Robolectric's `idle()` runs a short animation to its end.** To test or picture a transition half way, act on the
  view without idling (`performClick()` then look), and end the animation by hand before the next picture.
  (SunLighn, 2026-11-15) → DevStore (sent 2026-11-15)
- **A dark screen is not a black screen.** The viewfinder drew the night sky, the land and the subject all within a
  few steps of black, plus dark pills over them, and the owner called it unreadable. Keep the sky a deep blue,
  the land clearly darker with a horizon line, the subject a silhouette with a lit edge, the one thing that
  matters (the sun or moon) the brightest, and words on a scene as text with a shadow. A view for planning can use
  a calm planning sky instead of the real one. (SunLighn, 2026-11-15) → DevStore (sent 2026-11-15)
- **Opening a view over one with a shadow: give it a higher elevation, and test that it is on top, not that it
  exists.** Android draws and touches children by elevation first, order second. 3.1.1 gave the viewfinder's sheet a
  12 dp shadow; the Move map added later lay beneath it, invisible and untouchable, while the test that found it in
  the view tree passed. (SunLighn, 2026-11-15) → DevStore
- **Never rebuild a list under a finger.** Answers that arrive by themselves (a background search, a name from the
  network) rebuilt Saved's rows; a row being pressed and held was thrown away and "press and hold to rename" did
  nothing. Defer the rebuild until the finger lifts, and rebuild only what the answer changes. (SunLighn, 2026-11-15) → DevStore
- **A choice is not a fact about the answer.** The user picked "Light: Sunset"; the rows printed "Sunset" beside a
  sun 10° up at 2:40 PM, and the tester stopped trusting every answer. Print what the answer is (the light and the
  height at that moment), and say how to get what was asked for. (SunLighn, 2026-11-15) → DevStore
- **Reading the map's colours, lines and names are drawn over the ground.** Ferry routes and their pale edges over
  the Thames read as land, and a spot was put in the river. Count tints of the water's colour as water and leave
  line colours out of the count. (SunLighn, 2026-11-15)
- **Let the tester drive the app, not look at pictures.** Pictures miss what appears only after a scroll, a hold or a
  drag. `AliDriver` (Robolectric, real network) takes commands and answers with a picture and what can be pressed;
  a Haiku tester walked 250 steps and found the hidden Move map, the rename hold and the river spot. Check each
  finding before fixing: some come from the driver. Android allows one permission request at a time (answer through
  the framework's flag), a pinch starts only past ~27 mm, typing replaces the selection, and a picture taken before
  a 1 s animation ends looks empty. (SunLighn, 2026-11-15) → DevStore
- **An answer tied to a point goes stale when the point moves.** SunLighn's Your shot kept its moment after You was
  moved on the map or in the viewfinder, so it showed a time when nothing lined up, and "Sun lined up" jumped to
  it. Whatever is worked out from a point is worked out again when the point moves, and the user is told.
  (SunLighn, 2026-11-15) → DevStore
- **A test driver sends a gesture's events to the window the finger went down on.** Since Android 11 a dialog
  closes on a lift outside it; the driver sent the lift of the holding finger into the rename box it had opened,
  closed it, and reported "press and hold does nothing". (SunLighn, 2026-11-15) → DevStore
- **Every step answers three questions: what can I do next, what can I change, and will I see it.** Keep a table
  of the steps against them in the app's `CLAUDE.md` and check each change against it; "words only" in the last
  column is a gap. SunLighn's criteria step and Your shot were words only, and in Build the shot the picture could
  not be framed, only the sun moved. (SunLighn, 2026-11-15) → DevStore
- **Never shorten a weekday to a word the app uses for something else.** "Sun, Nov 22" on a moon answer read as the
  sun. Write the weekday in full, or leave it out where space is short. (SunLighn, 2026-11-15) → DevStore
- **`TextView.setSingleLine(true)` resets the minimum height to one line.** Set the minimum height again after it,
  and test that keys are whole and on screen, not only that their words fit. SunLighn's three keys under Your shot
  shrank to half height when made single-line. (SunLighn, 2026-11-15) → DevStore
- **A long weekday cuts the time off a headline.** Put the answer (the time) where it cannot be cut, the weekday on
  the line under it. (SunLighn, 2026-11-15)
- **Show only what the user is working on.** The viewfinder of a sun shot told where the moon was ("Moon is 93° to
  the left", a moon line, "Moon lined up") and covered the height scale with it; the owner: "I don't care where the
  moon is". One body per shot, everywhere. (SunLighn, 2026-11-15) → DevStore
- **A setting the user rarely changes folds into one row that names it.** Build the shot spent half its panel on
  Light, Look in, On foot / Drone and a Days field; the owner called it wasted space. Fold them, put the choice
  that changes the answer (When) beside the main key, and put the how-to behind Help. (SunLighn, 2026-11-15) → DevStore
- **A choice that narrows the answer offers "Any", and the answers come grouped by type.** SunLighn made you pick
  sunset or sunrise before seeing either; with Any, the spots come under a Sunset and a Sunrise heading, never mixed.
  (SunLighn, 2026-11-15) → DevStore
- **Starting a task from the start screen starts clean, with "use the last" one tap away.** An old pin from the
  last task sat on the map while the new one asked for a point. (SunLighn, 2026-11-15) → DevStore
- **In AR, the phone's compass is the weak part, not the positions.** A GPS fix is plenty for the sun's direction;
  the compass is often 5 to 20° off. Let the user point at any landmark they can see (picked on a map) and correct
  the compass from its true bearing. (SunLighn, 2026-11-15) → DevStore
- **In a Robolectric test, waiting means moving the clock, not only sleeping.** With the paused looper, `idle()`
  runs only what is due now; a `postDelayed` (the shading, 250 ms) waits for ever unless the clock moves
  (`idleFor`). A test had passed only because another screen's animation happened to move the clock; removing
  that screen (Where to stand, 3.6) made it fail with nothing wrong in the app. Wait loops use `idleFor`.
  (SunLighn, 2026-11-16) → DevStore
- **Merging two tools keeps the old one's saved route working.** A route stored as numbers ("2,0,1") must still
  open somewhere sensible after the tool is gone: keep its number reserved and map its steps onto the new tool
  (`Flow.decode`), with a test. (SunLighn, 2026-11-16) → DevStore
- **A sheet over a map squeezes the map; it never covers what it changes.** SunLighn's When sheet hid the map, so
  moving the day chart changed a sun nobody could see ("I don't see shit when I adjust the day timeline"). The map
  now ends where the sheet begins and refits the line when the sheet rests. (SunLighn, 2026-11-16) → DevStore
- **Show the choices, not one answer and a button.** When showed the soonest time with "Use the soonest" and kept the
  other times below the fold, repeating the soonest there; the owner saw no options. Put the list in sight, never
  repeat the lead item in it, and say "Pull up for more" when the sheet hides some. (SunLighn, 2026-11-16) → DevStore
- **No pop-up that offers the old data back on a fresh start.** "New shot: pick your points. Use the last" came up every
  time a tool started and the owner found it "so annoying". Starting clean is enough; Continue already brings the old
  work back. (SunLighn, 2026-11-16) → DevStore
- **Both tools of an app ask for the same things in the same order.** Line up a street asked where you stand first,
  Build the shot asked for the subject first; the owner called it inconsistent. Both start with the subject now.
  (SunLighn, 2026-11-16) → DevStore
- **A year of answers is grouped, not listed.** Eight daily rows of nearly the same time ("2 Apr 05:33", "3 Apr
  05:36"...) each with the same two tags read as clutter. Days in a row are one run with its range of days, times and
  heights, under month headings, and open to the days on a tap. (SunLighn, 2026-11-16) → DevStore
- **The last step of a flow has a way out.** Your shot had Back and nothing else; the owner asked for a "closure".
  Every flow's last screen gets a Close (or Done) beside its main action. (SunLighn, 2026-11-16) → DevStore
- **Ask what the thing is when it is placed, not later behind a key.** SunLighn drew the owner's building as a 1.8 m
  person because the subject's kind was left from an earlier shot and asked for only in the viewfinder's Height key.
  The subject step now asks "What is it?" as soon as it is on the map. (SunLighn, 2026-11-16) → DevStore
- **"On the horizon" means the real horizon.** SunLighn listed sunsets at 0° that a hill or rising ground beyond the
  subject would hide; the owner asked. Read the terrain along the line (40 points to 25 km, earth's curve and
  refraction) and leave out what it hides. (SunLighn, 2026-11-16) → DevStore
- **A coarse elevation model is not the ground at short range.** SunLighn trusted Open-Meteo's 90 m surface model 63 m
  from a building and stood the photographer 12 m above its foot, so the building sank below the horizon. Use height
  differences only between points several cells apart (300 m here), and keep terrain-horizon samples beyond the
  town's roofs (1 km). (SunLighn, 2026-11-16) → DevStore
- **Try a new web source from the app's own code against real data before release, and say on screen when it fails.**
  SunWhere 3.14.0 fetched buildings from Overpass, which could not be reached from the build container; it shipped
  tested on made-up buildings only, and on the owner's phone in Al Khobar nothing was drawn and nothing said why.
  3.14.1 moved to map tiles from a CDN (OpenFreeMap), added a live test that fetches a real place on demand, and a
  line saying "getting / could not be fetched / N near". (SunLighn, 2026-11-17) → DevStore
- **A library with native code needs a twin the tests can run, and a guard against dying at start.** MapLibre cannot
  run in Robolectric, so SunWhere 3.15 put the map behind one interface (`GeoMap`) with the old osmdroid map as the
  twin the screen tests use; and a native crash while the map starts would kill the app on every launch with Settings
  out of reach, so the start is marked and a mark still there at the next launch brings the flat map back.
  Also: native libraries are stored uncompressed by default (26 MB APK); `jniLibs.useLegacyPackaging true` made it
  12 MB. (SunLighn, 2026-11-17) → DevStore
- **A style borrowed for a working screen lends its type, colour, density and one signature, never its layout.**
  SunLighn's first Braun viewfinder concepts dressed the screen as a calculator's case and a wall poster; the owner
  asked for the design skill to be used, and its rule (a working screen keeps ordinary controls and layout) showed
  both were costumes. The second round kept standard keys and put Braun into one detail each: a radio's tuning scale,
  a single coloured key. Before showing concepts, ask what the screen must show first and what bothers the owner now.
  (SunLighn, 2026-11-17) → DevStore
- **A class named in the manifest must be public, and only a phone shows it.** `Reminders` (a receiver) was package-private; Android makes it with `Class.newInstance` from another package and the app crashed at the first broadcast (every install and boot) in 3.19.0 and 3.19.1, while Robolectric passed. `ManifestComponentsTest` now checks it; run a release on a real phone and read `adb logcat -b crash` once. (SunLighn, 2026-11-20) -> DevStore
- **A custom view never rebuilds the screen from inside its own touch.** `RangeBar` ran `buildSheet()` on the finger's lift, which removed the slider while it was still handling the touch; the next layout pass met a null child and the app crashed on every drag of the sun height slider (3.18 to 3.19.2; Robolectric passed because the test called `commit()`, not a finger). Android posts a button's click for this reason: post the rebuild (`decorView.post`). Test custom views with real `MotionEvent`s, and drag every new control once on a phone. (SunLighn, 2026-11-20) -> DevStore
- **Words over a picture are paid for in picture.** The Camera viewfinder's time was 56 sp with four lines under it, a third of the picture the app exists to show. The time and "Lined up" now share a row at 34 sp and the shutter is Take the shot (Save moved onto it). Before adding a line over the scene, ask what it takes from the picture. (SunLighn, 2026-11-20) -> DevStore
- **A note under an answer is a point with an icon, one idea each.** The When sheet ended in four grey paragraphs, each holding two or three ideas (what is shaded, what is red, what hides it, the time zone, how to move a point); the owner circled them and wrote "Bullet point". `Ui.note` now gives every explanation its own line and an icon that says its kind (warning, clock, building...), so the eye finds the one it needs. (SunLighn, 2026-11-20) -> DevStore
- **A screen that shows itself the first time must be marked seen in every test setup, and tested on its own.** SunWhere 3.21 added a guide the first time each tool and the viewfinder open; every screen test that opened them would have been tapping a guide instead of the screen. The setups now mark all guides seen, and one test clears them to check that each comes once, Back closes it, and Help brings it back. Also: a test helper that "opens and closes" a screen (`useSoonest`) closed the guide instead. (SunLighn, 2026-11-20) -> DevStore
- **A fix the app offers must be checked against the same rules as the answer it fixes, and the bar says what was done, not what should follow.** "Line it up" turned the line to the sun's closest approach counting any time above 0°, while the search leaves out a sun behind the land; in Al Khobar the closest was a sunrise at 0° behind a 2.7° horizon, so the bar said "the sun lines up" over a "Never lines up here" card (found by Ali, a first-time-user agent, on a real phone). `Astro.nearest` now takes the same `hiddenBelow` as `search`, aims 0.5° inside the body's reach (`lineUpBearing`), and the bar only says You moved; `LineItUpTest`. (SunLighn, 2026-11-20) -> DevStore
- **Settings that open over an answer must take its place, not sit above it.** SunWhere's Build the shot kept Soonest, When, Stand here and a red warning under the open settings, so the sheet filled the screen with two things at once and the picture shrank to a strip; the owner circled the answer and called it "unorganised". Open settings now replace the answer and end in Done; the warning shows only when that answer has a problem, and the reason for shading sits on the shading. Also: when the owner asks for the same thing a third time (a smaller band), the earlier fixes trimmed instead of rethinking; halve it in one step. (SunLighn, 2026-11-21) -> DevStore
- **A crash that waits for slow data shows only on the phone.** SunWhere drew the map's body label from the moon's answer before it was worked out; the sun had a null check, the moon did not, from 2.0.0 to 3.22.4. The computer tests never chose the moon with a line on the map, so it took an agent that knew every button (phase 3 on the real phone) to find it in minutes, including a crash on every start that only clearing the data cured. Read the same field the same way for every case (sun and moon), and give each feature a run that knows the app as well as one that does not. (SunLighn, 2026-11-22) -> DevStore
- **Two tools are one tool if they start from the same thing; a tool earns its place by what it asks for first.** SunWhere 3.0 had Where to stand and Build the shot, both starting from a subject, one by a form and one by a picture; 3.6 folded them and lost the spot map, the picture, Behind you, distance first and the lens range. The owner asked for a third tool again; 3.24 brought it back as Find the spot by giving each tool a different input (a line, a subject and a height, a picture) and a different answer (when, every spot and day, one spot), and wrote what a merge loses into the roadmap before it is done. (SunLighn, 2026-11-22) -> DevStore (sent 2026-11-22)
- **When Maven Central answers 429 to a cloud container, point Gradle and Robolectric at Google's mirror of it, locally.** A `~/.gradle/init.d/mirror.gradle` (not committed) adds `https://maven-central.storage-download.googleapis.com/maven2/` first to `pluginManagement` and `dependencyResolutionManagement` (`repos.addFirst`), and sets the test task's `robolectric.dependency.repo.url` to it: Robolectric downloads its Android jar at test time from Maven Central on its own, so every screen test failed with "Failed to fetch maven artifact" while the build itself had passed. (SunLighn, 2026-11-22) -> DevStore (sent 2026-11-22)
- **A key with its name under it is a column: hide the column.** Hiding only the icon of the viewfinder's Remind me, Move and Height keys (Now has no subject) would have left their names standing alone; the test that looked for the name on screen caught it before it shipped. (SunLighn, 2026-11-22)
- **Two settings that fix each other are one input and one result: let one drive, show the other, and let the user swap which.** Find the spot 3.24.0 gave the sun's height and the distance each a slider, though on a subject one decides the other, and folded half its other settings behind a row while leaving the rest open; the owner: "distance should be a driven variable unless fixed by user", "some are collapsed while others are not, which is confusing; the collapsed ones are critical too". 3.24.1 gave the choice its own step with everything open, the distance worked out from the height (Auto) unless Fixed. Fold only what is rarely changed, and fold all of that, never half of what matters. (SunLighn, 2026-11-22) -> DevStore (sent 2026-11-22)
- **Say each thing once, where it first matters.** SunWhere's guides each had their own "Your subject", "Your shot" and map cards, and How it works repeated every mode; the owner: "avoid repetition, the viewfinder if viewed once don't repeat for other tutorials, and the actions as well; make the first a very brief overview, no jargon". 3.24.2 split them: a three-sentence overview, a which-mode comparison (what you give, what you get), a guide per mode with only its own steps, and the shared parts (the map, the result screen, the viewfinder) as their own guides shown once, the first time they matter, never stacked. (SunLighn, 2026-11-22) -> DevStore (sent 2026-11-22)
- **A setting that changes nothing the user can see is a bug, even when the sums use it.** Find the spot's lens range only chose the focal length named under the picture, and its Auto distance read the same as Fixed (Fixed started from Auto's value); the owner: "the distance doesn't change when setting to auto, and the camera lens doesn't change anything". 3.24.3 made the lens give the distances (and so the shaded area on the map) and Fixed a range of its own. Check each control: move it, and name what moved on screen. (SunLighn, 2026-11-23) -> DevStore (sent 2026-11-23)
- **`Ui.segmented` raises only the part it was built with: rebuild it with what it switches.** The calibration's Sun /
  Moon / Landmark switch first stood above the part it changed, so a pick changed the words under it but left Sun
  raised (and a second press on Sun did nothing, since the press compares with the part it was built with). Caught in
  the screen test's picture before release. (SunLighn, 2026-11-23)
- **Work out a bearing from where the person is, not from where the plan is.** The compass was set from a landmark's
  bearing from the shot's spot, but people calibrate wherever they stand, often far from it; the owner asked for "my
  actual location". 3.26 uses the phone's location when it may be read. (SunLighn, 2026-11-23) → DevStore
- **A copy function copies every field, and a test reads one back.** `Trip.addShot` built the saved shot field by field
  and never copied `tool` (3.25) or `city` (3.29), so "a saved shot reopens in the tool it was made in" never worked:
  every shot reopened in Line up a street. Found while the AI planner saved Find the spot shots (2026-11-28). The
  planner's screen test now reads `tool` and `city` back from Saved. (SunLighn, 2026-11-28) → DevStore (sent 2026-11-28)
- **Let the model choose, and let the app's own maths answer.** The AI planner asks Claude only for what it knows (the
  city's landmarks, what the words mean, how to share out the days) and runs every sun and moon fact through the
  tested sums of Find the spot; an idea that does not work is left out with its reason, never shown as Claude said it.
  (SunLighn, 2026-11-28) → DevStore (sent 2026-11-28)
- **On Android 11 and later, declare the system services you look for in the manifest's `<queries>`.** Text-to-speech
  (`android.intent.action.TTS_SERVICE`) finds no engine without it and fails quietly; declare the speech intent too.
  Caught while adding Read aloud to the AI planner (4.5), before release. (SunLighn, 2026-11-29) → DevStore (sent 2026-11-29)
- **A test's "contains" search can match a sentence that only mentions the words.** The planner's test waited for "Save the
  trip" and found the note "nothing is saved until Save the trip" while the plan was still being made, so it failed only
  when the machine was slow. Wait for the key's own full label. (SunLighn, 2026-11-28) → DevStore (sent 2026-11-29)
- **When what a record means changes, check every list built from it.** Shots became a moment each (a spot for one day and
  height) in 3.x, but Saved's Trip still listed every time the line lined up, at any height and for both bodies, as when
  shots were lines: six planned shots read as 36 moments (owner, 2026-11-29). (SunLighn, 2026-11-29)
- **A number a model gives that the app's sums depend on is shown with its source and can be corrected.** The AI planner
  took Claude's 235 m for a 126 m tower and put the spot twice too far; the owner found it only in the viewfinder. Ask the
  model whether it is sure, say "estimate" on screen, let the owner type the real value. (SunLighn, 2026-11-29) → DevStore (sent 2026-11-29)
- **Give every text field the app's own text colours when the app draws its own day and night.** The activity ran on
  Android's dark theme, so fields left alone wrote white; in a light dialog it was white on white, in several places
  (owner, 2026-11-29). (SunLighn, 2026-11-29) → DevStore (sent 2026-11-29)
- **A list that the app draws in its own screen opens behind a dialog.** Inside a dialog use a system list (an AlertDialog
  with single-choice items), and make an either/or switch restyle itself at the tap, since nothing rebuilds a dialog
  (owner: the sensor list "appears beneath", the switch "not clear it switched", 2026-11-29). (SunLighn, 2026-11-29) → DevStore (sent 2026-11-29)
- **Choose a layout by the window's size, not by the phone's turn or "landscape".** 5.1 keyed every side layout on "wider
  than tall": a phone's split screen (400 dp) got a side panel with no room for the map, and an upright tablet (800 dp) got the
  phone's sheet stretched across it. Use the window's dp (`Configuration.screenWidthDp`) with minimums, and a camera's picture
  turned from the device's natural way (on most tablets that is on its side). (SunLighn, 2026-12-05) → DevStore
- **Judge a place by the finest data you have, not a coarse picture of it.** The planner asked a map tile's colours whether
  a spot stood in a building, over a 25 m square: in Seville's old town every street is narrower than that, so six of eight
  ideas were "inside a building or behind one". The buildings' outlines were already read for the same spot. When a check
  rejects nearly everything, look at what it measures before widening the search. (2026-12-07) → DevStore

- **A search by name needs more than the map's own names** (2026-12-08). Nominatim matches OpenStreetMap's names only:
  "Riyadh, Kingdom Tower" (Kingdom Centre on the map) and "big ben" (Elizabeth Tower) found nothing useful. Ask a fuzzy
  search (Photon) and Wikipedia beside it, merge, and group by city with the city typed first. → DevStore

- **Every door into a screen names its way back, and a test walks each door** (2026-12-08). A shot opened from a People
  guide closed People and cleared `fromSaved`, so Back fell to the tool's steps or Home: the 4.27.1 and 3.2.2 lessons again,
  for a new door. Rule: when a screen opens a tool's step, keep the opener (set aside, not destroyed) and a flag that Back
  and Close read first; add the door to CLAUDE.md's Back table and a screen test that presses Back from it. → DevStore
- **A date a trip owns stays inside the trip on every path** (2026-12-08). The edit page kept to the trip's days, but Any
  date…, Reschedule and the viewfinder's Save did not, and a shot slipped off its trip. Bound every picker and search by
  the trip, and say the days on the page.
- **"The subject's own building" is decided by the subject's size, not a fixed few metres** (2026-12-08). The cover check
  left out only buildings within 15 m of the pin, so Kingdom Centre (302 m, the pin on its plaza) was "hidden" by itself
  from 2.2 km. A building near the pin and nearly as tall as the subject is the subject; and any judgement read from
  map data (a building in the way, water) needs a way for the person to overrule it. → DevStore
- **One value, one place** (2026-12-08). The height note said "205 m, on the map" above a menu that said "Tower · about
  100 m": two answers to one question. The chosen line of a choice says the value in use and where it came from. → DevStore
- **An override the person gives is read by every part that makes the same judgement** (2026-12-08). Ignoring a building in
  Find the spot left the AI planner ruling out the same spot for the same building. The setting lives with the check
  (`Buildings.ignored`), not with the screen that offers it. → DevStore
- **A key that switches among three states names the one shown, not one of them** (2026-12-08). The viewfinder's "Both" key
  read "Both" whether both showed or not. → DevStore
- **A once-only move of old data marks itself done when the app writes new data** (2026-12-09). 4.25's move of shots into
  trips ran at the first opening of Saved on a fresh install, after the AI planner had made a trip, and pulled a shot saved by
  itself into it. Anything the new code writes should mark the old move as not needed. → DevStore
- **Scrolled content stops at the system bars; padding is not enough on a clear bar** (2026-12-09). A sheet padded for the
  navigation bar still scrolled its words under it, and they read on the bar's keys on a phone with a clear bar. Use a margin
  on the scroll view, top and bottom. → DevStore
- **A word of a place's own name does not name its town** (2026-12-13). Search put a village in Ireland above London's
  Tower Bridge, because the village's town is called Tower and "Tower Bridge" contains it; the rule "a city named in the
  words comes first" (5.11) never asked whose word it was. A city or country counts as named only when its words are not
  the place's own; and a place near the map comes before far ones. Found by a first-time-user agent. → DevStore
- **A test driver's tap must do what a finger does to focus** (2026-12-13). `AliDriver` sent touches that never moved the
  focus, so with several text fields every "type" went into the last one, and the tester reported the Trip planner's city
  field broken. Check a blocking finding by hand in the driver before fixing the app; the fix was in the driver.
  → DevStore
- **A bar placed over a sheet is placed again when the sheet changes size** (2026-12-13). On Now the location bar was
  placed while the sheet was short; the sheet then grew to hold the day and its answer sat under the bar. → DevStore
- **Keys at a card's foot keep their places from card to card** (2026-12-14). On a guide's last card Got it spread across
  Skip's room, so a tap meant for Skip closed the guide and the next tap fell on Home's Sun / Moon switch, which changed
  the whole app with no word said. Hide a key that is not needed, keep its room; and a switch that changes the whole app
  says what it did, with Undo. → DevStore
- **A wait that the app cannot promise to end says its seconds and offers a way out** (2026-12-14). A tester saw
  "Working it out…" twice and took it for a freeze; the worker caught only RuntimeException, so an Error would have left
  it waiting for ever. Count the seconds, offer Cancel, and catch Throwable in a worker whose result a screen waits on.
  → DevStore
- **Check a driver fix with the exact failing steps before trusting it** (2026-12-14). 6.14 made a tap focus a field, but
  `type` still chose its field by `getCurrentFocus`, so two later runs again reported fields that "cannot be typed in"
  and lost two tasks to it. A three-command replay (tap the field, type, look) would have shown it. → DevStore

- **A column of keys over a map must fit the room the map leaves, or wrap; and a key over a picture needs an edge of its own.**
  (2026-12-15, SunWhere 6.23.4) The map's side keys grew to five; on a short map the fifth ran under the bottom sheet, and
  their fill matched the 3D map's grey buildings, so they vanished. → DevStore

- **Text that changes while something plays must keep its size: fixed widths for numbers, one line, fixed heights.**
  (2026-12-15, SunWhere 6.24.0) In the viewfinder, the time's width (9:05 against 10:05), lines that shrank to fit and a line
  that wrapped to two changed the band's size at every step of fast forward, so the picture under it shook. → DevStore
- **A hint about something off screen goes at a fixed place on the edge, never over the middle of the picture.**
  (2026-12-15, SunWhere 6.24.0) "Moon is 124° to the right" sat a fifth of the way down the viewfinder, over the subject. → DevStore
- **An accent colour that is fine as a fill can fail as words: give it a text twin and pick it in the one text helper.**
  (2026-12-18, SunWhere 6.27.0) The sun's orange `#D9640A` reads 3.05:1 on the paper colour, so every link, tag and "More
  choices" drawn in it failed WCAG AA, though the filled main key (dark ink on that orange, 4.78:1) passed. `Ui.text` and
  `Ui.Note.color` now swap it for `#A84A05` (about 5:1); fills and lines keep the orange. → DevStore
- **A custom slider or time strip is invisible to TalkBack until it says it is a SeekBar.** (2026-12-18, SunWhere 6.27.0)
  The Sun height, Distance and Lens sliders (`RangeBar`), the viewfinder's time ruler and Now's day chart were bare Views:
  a screen-reader user could not set the app's main question. Each now reports `SeekBar`, its range and spoken value, and
  moves on scroll forward/backward. → DevStore
- **An Undo bar must be announced and must not time out under TalkBack.** (2026-12-18, SunWhere 6.27.0) Since 5.0 the app
  prefers Undo to "are you sure?", but the bar was never read out and went after 10 s, so a deleted trip was lost for a
  TalkBack user. It is now announced, uses the phone's recommended timeout, and stays while TalkBack is on. → DevStore
- **A group's place in a list is scored from every member, not from the first one in.** (2026-12-19, SunWhere 6.28.0)
  "Riyadh, Kingdom Tower" listed London first: the Riyadh group took its score from its first row, the city's own article,
  which never counts as "the city named in the words", so London's "near the map" bonus won. Every row now counts and the
  group keeps its best. `SearchGroupsTest` checks it with the map on London. → DevStore
- **A dialog's theme follows the screen it opens over, and its views are made in that theme.** (2026-12-19, SunWhere 6.28.0)
  A dozen dialogs were forced dark so their Spinner, CheckBox and fields (made in the activity's dark theme) stayed
  readable, which flashed a dark box over the paper day screens. Now the dialog is light by day, dark at night and over the
  always-dark viewfinder, and its views are made in a `ContextThemeWrapper` of the same theme (`Ui.dialogContext`). → DevStore
- **Opt into the Back callback before a targetSdk bump does it for you.** (2026-12-19, SunWhere 6.28.0) With
  `enableOnBackInvokedCallback` left to its default, targetSdk 36 stops calling `onBackPressed`, so every carefully specified
  Back would leave the app. The manifest opts in and one `OnBackInvokedCallback` runs the same Back on Android 13+;
  `onBackPressed` still serves older phones and the tests. → DevStore
- **A Back callback registered for good kills the system's predictive back on the first screen.** (2026-12-19, SunWhere
  6.29.0) With one `OnBackInvokedCallback` always on, Back on Home was the app's, so Android could not show its peek at the
  launcher. Take the callback off while Back would leave the app (Home, nothing over it) and put it back as soon as anything
  opens over it; a layout listener keeps it right for lists and pages added from anywhere. → DevStore
- **A screen test waits for what a worker thread makes; "fails only in the full suite" means it did not.** (2026-12-19,
  SunWhere 6.29.0) `LandscapeTest.yourShotAndTheViewfinder` looked for the soonest's key right after opening the step; alone
  it passed, after the other classes the workers were busy and it failed for weeks, read as a broken screen. Poll for it
  (sleep and idle) as the other tests' `waitFor` helpers do. → DevStore
- **A gesture on a view that holds a scroller reads the touches before the scroller takes them.** (2026-12-20, SunWhere
  6.31.0) The double tap that likes a guide sat in `onTouchEvent` of the cover's frame; once the cover held a sideways photo
  pager, the pager took every touch and the double tap never came. Feed the detector in `dispatchTouchEvent` and pass the
  event on. → DevStore
- **A page's cursor is the last item's time and its id.** (2026-12-20, SunWhere server 0.9) Paging by `updated < before`
  alone skips the guides changed in the same second as the last one shown; the next page asks `updated < t OR (updated = t
  AND id > last id)`, ordered by both. → DevStore
- **A snapshot for a colour change is taken of the screen as it is at the change's end.** (2026-12-20, SunWhere 6.32.0) Home's
  Sun / Moon switch played its own motion, reset its morph to the start, then asked for the change; the picture of "before"
  was the switch put back, so the old look flashed before the new colours opened. Reset after the picture is taken, and fade
  the picture rather than open a second motion over one already played. → DevStore
- **A choice the user makes for one item is not remembered for the next.** (2026-12-20, SunWhere 6.32.0) The viewfinder kept
  the Sun / Moon / Both key's last choice for every shot; the owner opened a sun shot and saw the moon. A view opens on what
  the item is; a choice made inside it stays inside it. → DevStore
- **Transient messages never lie over a screen's keys.** (2026-12-20, SunWhere 6.32.0) The bar at the screen's foot covered
  the viewfinder's walking panel and its Done. Place it per screen by where the keys are (over a picture's top when keys run
  along the foot). → DevStore
- **A step is named by its id, never by its place in the path.** (2026-12-20, SunWhere 6.35.1) Where to stand's Save and
  Remind me checked `flow.step == Flow.SHOT`: `step` is the step's place in the path (3), `SHOT` its id (6), so for a month
  both keys went to Your shot and kept nothing; no test pressed them. Compare with `flow.current()`, and give every key a
  test that presses it and checks what it kept.
- **A name search answers from several sources; every one must lead to the same next step.** (2026-12-21, SunWhere 6.39.0) A
  street's two ends came from the map's row; the row picked was the same street's Wikipedia article, which has no line, so the
  shortcut never ran and the tester was back at the hardest step. When a row lacks what the step needs, fetch it after the
  pick. → DevStore
- **Two dates on one screen need the reason on the first.** (2026-12-21, SunWhere 6.39.0) The answer named a later day than the
  list's first, twice: once with the reason beside a second date, once with no reason. Say what the day is ("First day with a
  spot on land") and keep the other date to its own row. → DevStore
- **Ask for a permission once.** (2026-12-21, SunWhere 6.39.0) A tick, then a bar with Allow, then Android's own question: three
  askings for one reminder. When a visible choice has given the reason, go straight to the system's question. → DevStore
- **Use the app's own list, not a system box.** (2026-12-21, SunWhere 6.39.0) Share's system list had five long names and no
  words on what each does; the app's list has an icon and a line for each. → DevStore
- **A question keeps what it asks about.** (2026-12-21, SunWhere 6.39.0) "Save it anyway" read the screen's points when it was
  answered; the screen had been rebuilt under the dialog and one was gone, so the app stopped. Hold the values when asking.
  It showed as one flaky test under load: read a flaky failure's stack before calling it a race. → DevStore
- **A default must not undo a choice.** (2026-12-22, SunWhere 6.40.0) "Next week" set a trip to seven days; two testers had set
  three. A ready-made choice changes only what its name says. → DevStore
- **What you made, you must be able to take back, from where you see it.** (2026-12-22, SunWhere 6.40.0) A tester published a guide
  and spent 24 steps looking for how to take it down: the key was on the shot it came from, not on the guide. → DevStore
- **Opening your own thing from the public side opens the thing, not a copy.** (2026-12-22, SunWhere 6.40.0) A shot opened from
  your own guide was new to the app: Save made a second one and it read as never published. → DevStore
- **Clear an error at the start of a try, never at its end.** (2026-12-22, SunWhere 6.40.0) The send noted its refusal, then its own
  "something moved" cleared it: the page said Publishing… for ever, or Published when nothing had changed. → DevStore
- **Say it is done when it is done.** (2026-12-22, SunWhere 6.40.0) "Taken down. Nobody sees it any more." was said when the request
  was put in the queue; with no network the guide was still up. For privacy this matters most. → DevStore
- **Open on what was just made.** (2026-12-22, SunWhere 6.40.0) Saved opened on Trips after a shot was kept; three testers of three
  went looking for it. → DevStore
- **A confirm page nobody changes is a page too many.** (2026-12-22, SunWhere 6.40.0) Each path ended in a page that repeated the one
  before with other keys; putting Save there took a third of the presses away. → DevStore
- **One run says little; several say what is common.** (2026-12-22, SunWhere 6.40.0) Three blind runs on one version scored 50, 52 and
  56, further apart than most versions were. Fix what two or three meet, and check a lone finding against its pictures. → DevStore
- **A release step that has never worked is not a release step.** (2026-12-22, SunWhere 6.40.0) The server's deploy workflow had
  failed on every push since it was made (a missing secret), and nobody was told. Look at the first run of a new workflow. → DevStore
- **A failure stays where the press was.** (2026-12-22, SunWhere 6.40.0) Describe it said why Claude could not answer in a bar that went
  after some seconds; a tester waited, saw the same page and wrote "nothing, no error", twice. A bar is for what is done; what failed is
  said beside its key until the next try. → DevStore
- **Check the guides against the app at every release.** (2026-12-23, SunWhere 6.41.0) Seven lines of the guides said something that had
  stopped being true over ten releases (a key that moved, a step that went). A changed control is not done until the words that name it are;
  search for its old name in the guides, the tours, the ? texts and the notes. → DevStore
- **The same words must do the same thing.** (2026-12-23, SunWhere 6.41.0) "Send to someone" sent a link from one screen and map
  coordinates from another. When a second screen needs an action, call the first one's code. → DevStore
- **One form per job.** (2026-12-23, SunWhere 6.41.0) Three sign-up forms had grown apart, and the newest left out the email, so a lost
  password meant a lost account. Copying a form forgets the reasons in it. → DevStore
- **Look at what the other person gets.** (2026-12-23, SunWhere 6.41.0) Links and share pictures were tested for being made, never looked at in a
  chat: every link had the same preview, because what comes after a # never reaches a server. Check a share by its preview, and show the
  sender the picture before it goes. → DevStore
- **A date range must not end at midnight.** (2026-12-23, SunWhere 6.41.0) Android's `formatDateRange` counts an end at 00:00 as the day before: a
  three-day trip read "Dec 28 to 29". Give it noon of the last day. → DevStore
- **What arrives from another phone needs what this phone looks up when you make it here.** (2026-12-23, SunWhere 6.41.1) A place's time zone was asked
  when a shot was opened; a trip from a link was never opened, so its times were an hour off. List every way data comes in, and check each. → DevStore
- **Time a wait before you explain it.** (2026-12-23, SunWhere 6.42.0) "The plan takes 3 to 4 minutes: Claude's time" stood in three reviews. The tester
  had added up the seconds it asked to wait, which its remote control cut to 20 each; it was 75 s, half of it the app's own requests, one
  after another. Read the clock on the files, then find whose seconds they are. → DevStore
- **A box ticked by the app is not the person's choice.** (2026-12-23, SunWhere 6.42.0) Reminders were ticked by default, so Android's permission question
  came after Save with no reason in sight. Ask for a permission at the press that needs it, never as the tail of another one. → DevStore
- **When a field is added to a record, find every place that copies it.** (2026-12-23, SunWhere 6.42.0) `addShot` copies a shot field by field; the second
  subject and the lens were set by the caller and dropped there (as `tool` and `city` once were). One test that saves a full record
  and reads it back finds all of them. → DevStore
- **A search that stops at a number says "none" when it means "I stopped".** (2026-12-24, SunWhere 6.43.0) The app tried 24 days for a spot on land, then
  said "This spot is on water" as the answer; the 27th was fine. Look through all of it (with a time limit, not a count), and while it looks,
  say so: an answer still being worked out must not look finished. → DevStore
- **Changed words are not better words until a stranger has read them.** (2026-12-24, SunWhere 6.43.0) The line that says why a street has to wait was
  rewritten three times in two releases; each version was clear to its writer and stopped the next tester. After the second
  rewording the words are not the fault, the place is: it stood beside the answer and seemed to deny it. Move it or drop it. → DevStore
- **Fewer controls on screen is not simpler until someone has to use it.** (2026-12-24, SunWhere 6.44.0) The viewfinder went from about twenty keys to
  seven; it was meant to be calm and scored worse (52 against 49), because play and "next time" had gone under More choices and testers hunted for them.
  Before folding a control away, list what people come to the screen to do; those stay. Run the same tasks on the old and the new
  build, not only the new. → DevStore
- **Two ways to the same result need the same checks.** (2026-12-24, SunWhere 6.44.0) Save asked about a moment with the sun down, Remind me (which
  saves too) did not, and a reminder was set for a sunset at 11:35 PM. Put the check where both pass. → DevStore
- **A report's empty table is a missing step, not an empty result.** (2026-12-24, SunWhere 6.44.0) "How hard each screen was" stayed blank for seven
  releases because nothing filled it, and the owner had to ask. When a report gains a section, the run that feeds it asks for it, and
  the page says where a figure came from. → DevStore
- **Fit what you draw to what can be seen, not to the view.** (2026-12-24, SunWhere 6.46.0) The sun's path was a fixed size round the middle of the map view; the
  bar and the sheet cover its ends, so on a phone the path lay under the sheet. The screen tests' own pictures showed it for weeks and nobody looked for it.
  Take the free rectangle between everything laid over the view, and test that the drawing is inside it. → DevStore
- **A finished thing needs a way back into every choice that made it.** (2026-12-24, SunWhere 6.47.0) A saved shot could be moved or put on another day, but not composed again:
  its steps were behind Back, and Back from a saved shot goes to Saved. Whatever a wizard makes, its result offers the wizard's steps again, set from the
  result itself (not from the last-used choices), and leaving a step untouched changes nothing. → DevStore
- **What is posted for the next frame checks what it needs again.** (2026-12-24, SunWhere 6.47.0) Opening a shot posted "fit the map to both points"; opening its Compose step in the same
  tap had already taken one point away, and it crashed. → DevStore
- **Two screens that show the same scene draw it with the same parts.** (2026-12-24, SunWhere 6.48.0) The viewfinder drew the subject's own building since 5.23; the
  composer and the small picture on Where to stand, made with the same view, kept the plain shape, because one was switched off by a flag and the other never
  handed over the buildings. When a drawing gets better, list every place that shows it, in the same change. → DevStore
- **A passing message takes the place of something idle, never of what is being looked at.** (2026-12-24, SunWhere 6.49.0) The bar had been moved off the keys to the top of the
  viewfinder's picture (6.32); that is where the subject is, so it hid it at every step of walking. The screen's title says nothing new while you work: words stand
  there. And before placing a message better, ask whether the screen already says it (the band did). → DevStore
- **Ask for what can be known exactly before trusting a sensor.** (2026-12-25, SunWhere 6.53.0) A photo's compass direction is missing on many phones and up to 10° off on the
  rest; the sun in the same photo gives it to a tenth of a degree for one tap. Look for something in the data whose true place is known. → DevStore
- **A limit says itself beside the control.** (2026-12-25, SunWhere 6.53.0) The Rotate slider ends where the days end: the reason and the way past it (Whole year) stand under
  the slider, not in a passing message. → DevStore

- **A height from a terrain model already holds the thing on the ground.** A mountain's ground at its summit is its top: a height added on top of
  it doubles it. Know which heights a model includes before adding another to them. (2026-12-30: a peak drawn floating its own height over its
  summit.) → DevStore
