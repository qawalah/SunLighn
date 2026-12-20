# SunWhere 6.29: design critique (Pocket map, day)

Source: the Robolectric pictures in `app/build/screens/` (rendered 2026-12-18/19, 1080x2340), `CLAUDE.md`, `PRODUCT.md`,
`server/src/main/java/.../server/*.java`, `PeopleScreen.java`, `Social.java`. I edited nothing in the repo.
Note: maps that show as a beige grid (e.g. `02-build-subject-step`, `41-line-far-end`) are tests without tiles, not a bug.

---

## 1. Strengths (keep these)

1. **Home is the best screen in the app** (`01-home`, `01b-home-moon`). The quarter disc, the two-colour headline ("Get the
   **sun** exactly **where**") and the two picture cards (Trip planner, Shot planner) give a clear identity in one look.
   The art is in the brand (paper, greys, one accent) and the moon version reads as the same product.
2. **The answer is set like an answer.** "Today · **9:25 AM**" with the time in the body's colour (`44-find-spots`,
   `46-find-your-shot`, `42-line-when` at 34 sp), the trip book's readout cards (`13d-trip-guide-shots`: the time large,
   the side of the day in the accent, a rule, the landmark) and the share card (`card-shot-photo`) feel like a printed
   almanac. That is the product's voice; the rest of the app should match it.
3. **Calm palette with colour that means something.** Amber = sun, violet = moon, blue = you, ink = subject, red = can't
   (`17-build-the-shot` shading, `43-planner-plan` "Claude's estimate"). The only off-palette element is the navy snackbar
   (see P1-3).

---

## 2. Issues by priority

### P0: blocks or breaks trust

**P0-1. People, signed out, is a dead end** (`18-people-signed-out`, `50c-tabs-people`).
A whole tab says "Make an account in Settings, Sharing online…" with no button. A tab that sends you to another tab to
read a paragraph is the weakest screen in the app, and it is the first thing a curious user sees of the social side.
*Fix:* a filled **Make an account** button under the text (opens the same form as `60b-welcome-make`) and a quiet
"I have an account". Under them, show the public content that needs no account: `/api/cities` and
`/api/cities/{slug}/guides` are public on the server (no token needed), so a signed-out People can show "Guides near
you" and the city posters. Client-only.

**P0-2. The map vanishes on the steps that are about the map** (`42-line-when`, `43-find-how-you-want-the-sun`,
`45-find-list`, `20-never-lines-up`, `16b-your-shot-pulled-up`).
At the sheet's half stop the map is a 40 to 50 dp strip under the masthead, where the credit, the scale, a label
("Distance 209 m to 600 m", "Sun 3:44 PM") and a pin's head pile up and are cut by the masthead's rule. On `16b` the map
keys go into a row over the labels. PRODUCT.md principle 2 ("will I see the change?") fails: you change Sun height or
Behind you and nothing visible moves.
*Fix:* make the half stop leave at least 38% of the window to the map (`Sheet.setHalfMark` clamps to
`max(content, 0.62 * h)`), let content past that scroll inside the sheet. When the map is under ~160 dp, hide the
credit + scale + labels and show a single "Map ▾" grab (tap = sheet to peek). Never lay map keys horizontally over the
map's labels: hide them under 150 dp, as 6.23.4 already does elsewhere.

**P0-3. State that lies after an action** (`22-people-find`, `22b-people-person`).
After **Follow**, the search list goes blank ("People matching "om"" over nothing), and on the person page the bar says
"Following @omran." while the button still says **Follow**. Cause in code: `PeopleScreen.then()` waits for the network,
then `render()` rebuilds and refetches the whole page; the old rows are dropped first. On a slow network every follow,
like and accept blanks the page.
*Fix:* optimistic toggles. Flip the key's state at the tap (Follow → Following, heart filled + count+1 with a 180 ms
scale pop), keep the rows, send in the background, roll back with a bar only on error. Re-render only the row/key, not
the page. No success bar ("Following @omran." is what the button now says). Client-only.

### P1: clearly visible inconsistency or friction

**P1-1. Seven button shapes for the same kinds of action.** The Controls table promises "one shape, one meaning";
the pictures show:
- filled accent, 16 dp radius (Next, Open the viewfinder) ✓
- **grey filled** block (Close `46`, Change the plan `13b`, New trip… `51c-trip-shelf`, Done `17d`, Skip `51-guide-overview`,
  Make an account `60-welcome`, Change it by asking `44-describe-found`) — reads as *disabled* on paper;
- **outlined pill** (Edit profile, Unfriend, Unfollow `21`, Search inside the field, List / Pictures `26b`, Open a file
  `12`, Add a camera `41`, Pick a date `42`, Viewfinder `04b`) — and pills are against the owner's "No pills" rule;
- outlined rounded squares (map keys, Back on `13b`, `41-planner-form`, `60b`; pencil/trash `43-planner-plan`);
- circles with a name under them (Save, Remind me `46`) ✓ (namedKey);
- **dark rounded squares** on Build the shot's top bar (`17-build-the-shot`) vs bare icons on the viewfinder's (`3-frame`);
- text links with a ▲ ("Fewer choices ▴" `43`) and the glowing pill "Take the tour" (`01-home`).
*Fix:* three button styles only, in `Ui`: **Primary** (filled accent), **Secondary** (1.5 dp ink-40% outline on paper,
ink text, same 12 dp radius and 48 dp height as primary), **Quiet** (text in accent). Replace every grey-fill and every
pill with Secondary (Close, Change the plan, New trip, Done, Skip, Unfriend, Edit profile, List, Pick a date). Grey
fill becomes the disabled look only. Build the shot's top keys become the viewfinder's bare icon+name keys.
"Take the tour" becomes Quiet text with the play icon; keep its glow as a 2 dp accent ring that breathes, not a tinted pill.

**P1-2. Three different Backs.** Bare arrow in the masthead (`02`, `42`), an outlined square on paper (`13b-trip-guide`,
`41-planner-form`, `60b-welcome-make`, `60c`), and a bare arrow on a line of its own under the "People" title
(`26-people-guide`, `22b-people-person`, which also repeats "@omran" next to it). Now (`49-now`) is a tab yet has a Back
arrow; Saved, People and Settings have none.
*Fix:* one `Ui.backKey`: 48 dp bare arrow, ink, at the start of the page's title row. On a pushed page (guide,
person, trip book) the title row *is* "← @omran" / "← Khobar at sunset"; drop the big "People" title there. Remove
Back from Now's masthead (it is a tab) or keep it and add none-to-all consistently; pick one.

**P1-3. The snackbar is a navy slab that covers what it talks about** (`02-build-subject-step`, `02b`, `49-now`,
`56-now-both-half`, `08-your-shot-saved`, `43-planner-plan`).
On Now it covers the whole visible map and half a map key; on Your subject it sits over the map you are told to tap;
it is the only colour in the app that is not in the palette (a near-black blue, not ink). Questions ("Start the map at
your location?", "Where are you?") live in it for 20 s.
*Fix:* (a) colour: ink `#1C1B19` (night: paper) with paper text and the accent for its key, 12 dp radius = the cards;
(b) place: just above the sheet's top edge, never over the map keys column (inset end by the keys' width when keys
show); (c) questions are not toasts: put "Start the map where you are? [Use my location]" as a row at the top of the
step's sheet (it already holds the step's instruction), and on Now put Use my location as the sheet's main key while no
place is set.

**P1-4. The masthead cuts its own title** (`44-find-spots`, `45-find-list`: "Where to s…"; `02`: the disc runs behind
the Sun dropdown's border). The Sun/Moon dropdown (~130 dp) plus the 72 dp disc leave the step name ~180 dp.
*Fix:* make the body key icon-only (the sun/moon glyph + chevron, 56 dp, content description "Sun. Change"), so the
title gets ~110 dp more; move "4 of 5" above the title in 12 sp grey (as Your gear's "Step 2 of 2", `60c`) so the
title starts at the left edge. Keep the disc fully clear of the key (end margin = disc radius).

**P1-5. Two identical-looking switches stacked** (`42-line-when`, `20-never-lines-up`): "All times | Day chart" (big tabs)
and "At the far end | Behind you" (segmented) are both words over an accent underline, one under the other. One
switches the view, the other changes the answer; they look the same.
*Fix:* keep big tabs (icon over word, underline) for views only; restyle the segmented control in tools as the
either/or it is: two parts in a hairline track with the chosen part filled ink-10% and bold. Or move "At the far end /
Behind you" above the answer card (it changes the answer), keeping the view tabs right above the list they switch.

**P1-6. The viewfinder gives the picture a third of the screen** (`3-frame`, `10-viewfinder-move`).
Portrait: top keys 100 dp + orange band 130 dp + picture ~360 dp + day row + ruler + lens + keys ~450 dp. The band's
secondary lines are dark brown on orange (`Golden hour`, about 3:1); the ruler stacks "Lined up 3:44 PM / Sun sets
3:52 PM" over the playhead; the top bar has an uneven gap between Turn and Remind me; ‹ Last / Next › are bordered keys
but "Now" beside them is bare text.
*Fix:* band to one 56 dp row (time 28 sp + one line "Lined up · Today · Golden hour"; the bearing/distance line moves
under the picture where it already has a line); band text ink on amber at full opacity, never brown-on-orange; give
the top bar five equal slots (Back, Help, Turn, Remind, Share = `weight 1` each); make "Now" a bordered key like Last/Next.
Target: picture ≥ 50% of the window height in portrait.

**P1-7. Empty states that do nothing** (`12-saved-empty`, `24-people-friends-empty`, `19-people-offline`,
`22-people-find` no results, `22b-people-person` "No public guides yet. Friends also see friends-only o…").
Saved empty is a sentence and "Open a file" with a **bookmark** icon (wrong glyph; it is a file). The same three-dot
logo stands in for every social empty state.
*Fix:* each empty state = a small drawing in the product's language (a pin and the sun on a ruled line for Saved; two
discs for Friends), one line, and the action that fills it: Saved → **Plan a shot** (primary, opens the Shot planner)
+ "Open a file" (secondary, `ic_file`); Friends → **Find photographers** (opens Explore, see S-2); search with no match →
"No one called "om". Handles start with what you type." Offline feed → show the cached feed (Social has a cache)
with a top line "Offline · showing what you saw last".

### P2: polish that adds up

**P2-1. Body line spacing is too loose** (everywhere: `02` "What do you want to / photograph?", the Home cards'
"A city and your days: / a plan of shots.", `46` head lines, `21-people-friends` empty text). Lines look ~1.6x; titles
that wrap fall apart into two separate lines.
*Fix:* `setLineSpacing(0, 1.25f)` for body, `1.1f` for titles ≥ 20 sp in `Ui.text`; check the one-line notes keep 48 dp
targets with padding, not leading.

**P2-2. Truncation in places with room or in instructions** — "London in win…" with half the card empty
(`51c-trip-shelf`), "Dec 20 to 24 · 5 days · 3 sh…" (`51f-trip-book-head`), "Hejaz Railway …" + "Sun going do…" in a
half-width grid tile (`23b`), "The Trip planner pla…" in the gear tile (`20-people-me`), "On top of the subject, low to
me…" (`45-find-list`), "Riyadh · 3° above the ho…" on the share card (`card-shot-photo`), hints cut mid-word ("Drag the pin
to mo…" `02b`, "Line it up moves you round the far end, the same dist…" `20`).
*Fix:* allow two lines for names on covers and tiles (title 2 lines, meta 1); rewrite instruction notes to fit one line
at 360 dp rather than relying on the bubble (an instruction you must tap to read is not an instruction); on the share
card shorten to "Riyadh · 3° up".

**P2-3. Trip covers with an empty half** (`51c-trip-shelf`, `23b-people-me-guides-down`, feed cards `25-people-find`):
without a drawn skyline, the cover is a disc and a rule with 120 dp of blank paper. *Fix:* when no skyline exists, draw
the landmarks' pictograms (`FrameView` already has Aicher pictograms per kind) on the rule, or the first shot's poster
(`FeedMedia.Poster`) in the lower half; shrink the card to 120 dp when there is nothing to show.

**P2-4. Card inside card** (`25-people-find`, `26-people-guide`): the guide's cover card has its own border and radius
inside the post card's border. *Fix:* the cover goes edge to edge inside the post (no own border, top corners follow
the post's radius), author row above it, actions below.

**P2-5. Landscape and tablet Home drop the picture cards** (`L01-home`: two text rows and 60% empty paper;
`T06-tablet-wide-home`: 11 sp text, tiny rail icons). *Fix:* keep the two picture cards side by side in landscape
(height = available − head), and scale type on tablets by `Ui.windowDp` (min 14 sp body, 24 dp rail icons).

**P2-6. Technical copy shown to the public** — "Sun 177° off the line" and "Moon 24° off the line" on a shared guide
(`26b-people-guide-cards`), "Sun 49° off the line" and "Shot 0" in a trip (`51f-trip-book-head`). 6.28 said planned shots
no longer say "off the line"; the guide card still does. *Fix:* hide "off the line" for Find-the-spot/Describe/planner
shots everywhere (shared `Trip.Line.tool` check), number new shots from 1.

**P2-7. Build the shot wastes the middle** (`17-build-the-shot`): ~120 dp of dark nothing between the frame and the lens
pill; the lens control is a white pill floating on navy. *Fix:* let the picture grow to the card's top; put the lens −/+
on the picture's bottom edge as the viewfinder's lens key (same component), so the two screens share controls.

### P3: minor
- `01-home`: the mode art's sun sits on the art's rounded corner and is clipped by it; inset it 8 dp.
- `01b-home-moon`: the craters are large flat circles (five, two overlapping the edge); fewer, smaller, a shade apart.
- `41-planner-form`: "Today" is a grey filled key next to an outlined "14 days" dropdown: same field, two looks; make
  both dropdown-shaped (label "First day").
- `49-now`: "69% / lit" breaks across lines; keep "69%\u00a0lit" together (Ui.glue). The disabled-looking "Now" key while
  already at now: hide it instead.
- `44-describe-found`: the "South tower" label is covered by the sun badge ("S"); run labels through the same collision
  pass as the badge (6.29 did this for the credit only).
- `L02-when`: the "Sun" badge sits on the scale bar ("km" hidden).
- `60b-welcome-make`: no handle field although the server accepts one (`createAccount` reads `handle`); users get a
  derived handle they never chose.
- `54-settings-top`: each setting's label + ? + control stack makes Look alone a full screen; put Theme/Accent/Viewfinder
  dropdowns as label-left / value-right rows (48 dp each).
- `11b-search-grouped`: every result is a bordered card; a plain row list with hairlines (as Settings' guides list,
  `55-settings-bottom`) reads faster and fits twice as many.
- `card-shot-photo`: "SunWhere" wordmark with the three-point mark is good; the place line is cut (see P2-2).

---

## 3. Social: make it feel like a social app

What it is today: People = a page title, a search box with a "Search" button, a following-only feed of guide cards whose
picture is a drawn cover (quarter disc + text), cities as identical sunset posters, a Friends list of rows with
Unfriend/Unfollow buttons, and a profile card with a generic drawn sky, four numbers, a gear tile and a two-column grid
with one tile. Every action is a round trip + full re-render + a bar of text. There are no photos up front, no comments,
no notifications, no discovery, no way to act on a guide (other than open a shot), and two tab bars stacked at the foot
(`19`, `20`, `26`).

What fits this product: it is a planning community, closer to **Strava routes / AllTrails / Letterboxd** than to
Instagram. The unit is a *guide* (a plan someone made, often with the photo they got). The social verbs that matter:
*see a great photo → see exactly where and when → save it to my trip → go shoot it → post mine back.* Build around that
loop.

Legend: **[client]** app only; **[server]** needs new server work; **[both]**.

### Must do (S-1 to S-6)

**S-1. Photo-first posts. [client]** The feed card should lead with the photograph, not a typography cover.
Layout per post: author row (avatar 36 dp, name, "@handle · Al Khobar · 2 d") → media full-bleed 4:5 → action row
(♥ count, 💬 count when S-6 lands, ⤓ Save, ↗ Share) → title (16 sp bold) → caption (2 lines, "more") → "Dec 18 · 1 sun ·
1 moon" meta. Media = the guide's result photos as a horizontal pager (up to 3, dots), else the landmark photo
(`Landmarks`, with credit), else the drawn poster. The server already stores 3 photos per guide and per-photo likes
(`photoLikes`, `photoLiked` in `describe`): show the per-photo heart on double-tap of that photo (heart burst at the
finger, 400 ms). Overlay on the photo's bottom-left the moment as a small almanac tag "5:12 PM · Sunset · 3° up" — that
is the thing no other social app shows.

**S-2. Discovery: a "Following | Explore" switch on Feed. [both]** A new user's feed is empty (the feed query is
`follow` + `friend` only, 30 rows, no paging). Explore = public guides: *Near you* (city of your location), *This
month's light* (guides whose moments fall in the next 30 days at places you can reach), *Popular* (most likes in 7
days), then cities. Client-only v1: build Explore from `/api/cities` + `/api/cities/{slug}/guides` (public, no token).
Server v2: `GET /api/explore?lat=&lon=&cursor=` ranking by recent likes and distance, and `cursor` paging for
`/api/feed` (`ORDER BY updated DESC LIMIT 30` today).

**S-3. Optimistic, animated interactions. [client]** See P0-3. Heart: outline → filled accent with a scale 1→1.25→1
(220 ms, ease-out), count ticks. Follow: filled accent "Follow" → secondary "Following ✓" in place. Accept: the request
row collapses (200 ms) and the person appears in Friends. No "Following @x." bars on success.

**S-4. "Save to my trip" and "Plan this" on every guide. [client]** The product's unique social action. On an open
guide: a primary key **Save the guide** (all shots into a new trip named after it, days moved to the next dates that give
the same pictures via `Reschedule`) and on each shot **Plan it for me** (opens Find the spot with the subject and the
look, moved to the coming days). Count it publicly later as "42 saves" [server: a `save_` table like `like_`].

**S-5. Activity / notifications. [server]** Nothing tells you someone liked, followed, asked to be friends or posted.
Server: an `activity` table written in `Likes.like`, `People.follow/friend`, `putGuide` (to followers);
`GET /api/me/activity?cursor=` and `POST /api/me/activity/seen`. App: a bell in People's title row with an unread dot,
a list "Dina liked Khobar at sunset · 2 h" with the guide's thumbnail; a dot on the People tab (`TabBar` badge).
Interim [client]: badge the People tab with `requests_in` from `/api/me/network`, which exists.

**S-6. Comments, and "I shot it" replies. [server]** A guide with only a heart is a gallery, not a conversation.
Server: `comment(id, guide_id, author, text, photo?, created)`, `GET/POST /api/guides/{id}/comments`, `DELETE` own,
rate limit like likes, hidden by the existing report flow. The photography-specific twist: a reply can carry a photo
taken with that guide ("Shot it on Dec 20") — the Letterboxd "log" / Strava "did this route" pattern, and the best
growth loop this app can have. App: comment count on the action row, a sheet with the thread, input with the photo key.

### Should do (S-7 to S-12)

**S-7. People's navigation. [client, owner decision]** Two bars at the foot (Feed/Friends/Me over the app's tabs) cost
~90 dp and read as a second app. The owner asked for them at the foot (5.24/5.25), so propose, don't impose: title row
"People" with a search icon and your avatar at the end (tap = your profile, which replaces "Me"); under it the
"Following | Explore" switch (S-2); Friends becomes a section of your profile ("Friends 3 · Requests 1"). This is the
Instagram/Strava arrangement and frees the foot.

**S-8. Profiles that show work. [client]** On `20-people-me` / `22b-people-person`: title row = "← @omran" (not
"People"); the banner = their best-liked photo (else the drawn sky); stats with labels people know ("2 guides · 3
followers · 4 following"), each tappable to a list; under them tabs **Guides | Photos | Map**: Photos = 3-column square
grid of every result photo (Instagram pattern), Map = their spots as numbered pins (the trip map component, `TripMap`),
which is uniquely useful to photographers. "Followed by @bader and 2 others" under the bio [server: one query on
`follow`]. Gear stays, but under the stats as one line ("Shoots with GH4 · 12–60 mm"), not a dashed tile.

**S-9. Friends list rows. [client]** Rows today put **Unfriend** / **Unfollow** as the trailing action on every row
(`21-people-friends`): the destructive action is the most prominent thing. Show the relation as the button
("Following", "Friends") in Secondary style; tapping it opens a small menu (Unfollow / Unfriend / Block). Followers you
don't follow get "Follow back" in Primary.

**S-10. Search people by name, as you type. [both]** `GET /api/people?q=` matches handle prefix only and needs 2 chars
plus a press on "Search" (an in-field button). Server: `OR lower(name) LIKE ?` (one line in `People.search`). App: drop
the Search button, debounce 300 ms, show avatar rows with Follow keys, then "Guides in <city>" if the words match a
city. Empty: "No one called "om"."

**S-11. Report and block from content. [client]** The server has `POST /api/guides/{id}/report` (three reports hide a
guide) and `rating`, but the app never calls report. Play's user-generated-content policy expects a report action on
every post. Add ⋯ on each post: Report, Hide @handle's guides (block), Copy link. Drop ratings (likes already do it) or
remove the endpoint.

**S-12. Sign-up made for a social profile. [client]** Welcome's form (`60b-welcome-make`) asks a name, a password and an
email; add **Handle** with live "@sara is free" (server already validates and returns 409 on taken), and an optional
avatar step after Your gear ("Add a picture so friends know it's you"). The server supports both today.

### Could do (S-13 to S-16)
- **S-13. Share a guide's story card from the post [client]:** ↗ in the action row offers the existing 1080x1920 story card
  (`card-story-photo`) with the guide's link, not just the web page.
- **S-14. "Light this week" posts [both]:** the feed can resurface a guide when its light comes back ("The sun sits on
  Kingdom Centre again from Friday — saved by 12"), computed on the phone from the guide's shots (`Reschedule`), server
  only for counts. This is the reason to open the feed that no generic social app can copy.
- **S-15. Pull to refresh and skeletons [client]:** feed loading shows grey post skeletons (author row + 4:5 block), not a
  blank page; pull down refreshes with the disc spinning in.
- **S-16. Mentions/tags of who shot with you [server]:** later, after comments.

Server endpoints that exist today (for reference): accounts (create with optional handle, recover, forgot/reset),
`/api/me` (+ profile, avatar, cameras, saved, guides, network), `/api/people` search, `/api/people/{h}` (+ guides,
follow, friend, block), guides (put, delete, card, photos 1–3, rating, report), likes on guides and photos, `/api/feed`
(following/friends only, 30, no paging), `/api/cities` and `/api/cities/{slug}/guides` (public), admin stats/ban/hide.
Missing for the above: activity, comments, saves, explore/ranking, feed paging, name search, mutual followers.

---

## 4. Minor observations
- The quarter disc is a strong mark; on the step masthead it competes with the Sun dropdown (P1-4). Consider the disc
  only on Home, the trip cover and People profiles, and a 4 dp accent rule under the masthead in tools.
- `43c-question-guides` / `43-path-question`: the glowing book key is a tinted circle; the other books are bare. Glow as a
  ring keeps one shape.
- The "Lined up" yellow chip in the viewfinder (`3-frame`) duplicates the band's "Lined up · Today"; one is enough in
  the Answer band layout (keep the chip in the Camera layout, where there is no band).
- `17d-build-the-shot-settings-open`: "Where it sits" label is grey like a disabled control while "Distance from the
  subject" is ink: use one label colour.
- Tour cards (`60-tour-home`, `61-tour-subject`) sit over the search field the step uses; place the card under the
  masthead only when the target is lower, else above the sheet.
- Settings' Guides list (`55-settings-bottom`) is the cleanest list in the app: hairline rows, icon, chevron. Use it as
  the template for search results, Friends and Saved's shots.
