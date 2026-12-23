# SunWhere server

Guides shared from the app (a shot or a trip), their result photos and card, ratings and reports, and the web pages
that open them (city and month pages, link previews for X and the rest). One process, one SQLite file, one folder of
media: one Docker image that runs on Fly.io or on any machine.

An independent Gradle build (not part of the app's `settings.gradle`), so the app's release is never touched by it.

## Run it here

```
../gradlew -p . test            # against the real server on a random port
ADMIN_TOKEN=changeme-locally PUBLIC_URL=http://localhost:8080 ../gradlew -p . run
```

## Settings (environment variables)

| Variable | Default | Meaning |
|---|---|---|
| `PORT` | 8080 | where it listens |
| `DATA_DIR` | `data` (`/data` in the image) | the database, `media/`, `backup/` |
| `PUBLIC_URL` | `http://localhost:8080` | the address people reach it by (links, og:image, sitemap) |
| `ZONE_LOOKUP` | on | `off`: never ask Open-Meteo for the time zone of a guide published without one (0.11) |
| `ADMIN_TOKEN` | empty (admin off) | the word that opens `/admin` (header `X-Admin-Token`); 24 letters or more, the log warns about a shorter one. Ten wrong ones from an address close it for an hour |
| `ANTHROPIC_API_KEY` | empty (Claude off) | the owner's Anthropic key: the app asks Claude through `/api/claude` (0.4) |
| `CLAUDE_USD_PER_DAY` | 10 | what Claude may cost a day (UTC), counted from each answer's own usage and kept in the database; one person may use half of it, and everyone without an account together 40% (0.11) |
| `CLAUDE_PER_ACCOUNT`, `CLAUDE_PER_ADDRESS`, `CLAUDE_PER_DAY` | 60, 10, 600 | Claude requests a day: per signed-in account, per address without one (an IPv6 /64 is one address), for everyone together |
| `CLAUDE_MODELS` | the one the app uses | the models that may be asked for, with commas. Add the new one here before an app that uses it goes out |
| `RESEND_API_KEY`, `MAIL_FROM` | empty (reset by email off) | password reset mail through resend.com; `MAIL_FROM` like `SunWhere <hello@yourdomain.com>` on a domain verified there |
| `TRUST_PROXY` | false | true behind Fly or any proxy: the client's address comes from `Fly-Client-IP` / `X-Forwarded-For` |
| `CLIENT_IP_HEADER` | `Fly-Client-IP` | behind another proxy: the header it sets with the visitor's address, and only it |
| `REPORT_AGE_DAYS` | 7 | how old an account must be for its report to help hide something |
| `HOLD_SECONDS` | 600 | a new account's listed guides show in city pages after this long |

## Any machine

```
docker build -t sunwhere-server server/
docker run -d --restart unless-stopped -p 8080:8080 -v sunwhere-data:/data \
  -e PUBLIC_URL=https://guides.example.com -e ADMIN_TOKEN=... -e TRUST_PROXY=true sunwhere-server
```
Put any TLS proxy in front (Caddy, nginx, Traefik).

## Fly.io

```
cd server
fly launch --copy-config --no-deploy      # keep fly.toml; pick a free app name and edit PUBLIC_URL to match
fly volumes create sunwhere_data --region cdg --size 1   # the same region as fly.toml
fly secrets set ADMIN_TOKEN=$(openssl rand -hex 24)
fly deploy
fly certs add guides.example.com          # when you have a domain; then set PUBLIC_URL and deploy again
```
Keep exactly one machine (`fly scale count 1`): SQLite is one file on one volume.
Moving later is: `fly ssh sftp` (or `fly volumes snapshots`) the `/data` folder to the new machine and start the image.

A push to `main` that touches `server/` runs the tests, deploys, and checks that the new version answers
(`.github/workflows/fly-deploy.yml`, with the repository secret `FLY_API_TOKEN`).

## Backups

The server keeps, in `/data/backup/`: `sunwhere-DAY.db`, one a day, the last seven (made after a start when the newest is over
20 hours old, since a stopped machine never runs for a day); `media-DAY.zip`, the pictures, the last two, while they are under
100 MB together; `before-shape-11.db`, once, before 0.11 changed the tables (it goes
after 30 days: it holds emails and older password hashes). With under 100 MB to spare no copy is made, and `/admin` says so. `/admin`, Server says when the last was made and has
**Back up now**. Fly keeps its own daily snapshots of the whole volume, 14 days (`fly volumes snapshots list <volume>`).

**They are all with Fly.** To have one elsewhere, from a computer, now and then:
```
fly ssh sftp get /data/backup/sunwhere-2026-12-22.db          # the newest; it holds emails: keep it somewhere private
fly ssh sftp get /data/backup/media-2026-12-22.zip
```

To put one back:
```
fly ssh console
cd /data && cp backup/sunwhere-2026-12-22.db restore.tmp      # and, for pictures: apt-get update; apt-get install -y unzip; unzip -o backup/media-....zip -d media
chown -R sunwhere restore.tmp media && mv restore.tmp restore.db
exit
fly machine restart <machine>
```
The start puts `restore.db` in the database's place, when nothing has the old one open, and keeps the old one as
`before-restore.db`; delete that (`rm /data/before-restore.db*`) once all is there: it holds emails. Look at `/admin`, Server. A whole volume: `fly volumes create sunwhere_data --snapshot-id <id>`, attach it by deploying,
and remove the old volume only when all is there.

## The API (first slice)

`POST /api/accounts {name}` gives a **token** (kept on the phone) and, when no password was sent, a **recovery code**
(shown once). `POST /api/accounts/recover {name, recovery}` gives a new token. `Authorization: Bearer <token>`.

| | |
|---|---|
| `PUT /api/guides/{id}` | publish or update: `{title, city, country?, month, year, summary?, listed, shots:[{name, code}]}` (`code` = the app's shot link code); `listed:false` is link-only |
| `PUT /api/guides/{id}/card` | the share card PNG (the preview picture), at most 1.5 MB |
| `PUT` / `DELETE /api/guides/{id}/photos/{1-3}` | result photos, JPEG, at most 3 MB |
| `DELETE /api/guides/{id}` | take it down |
| `POST /api/guides/{id}/rating {stars}` | 1 to 5; your own guide cannot be rated |
| `POST /api/guides/{id}/report {reason}` | a report (0.11 below) |
| `GET /api/guides/{id}`, `/api/cities`, `/api/cities/{slug}/guides` | what the app reads |
| `DELETE /api/me` | the account, its guides and media, gone |
| `GET /`, `/c/{city}`, `/g/{id}`, `/g/{id}/card.png`, `/sitemap.xml` | the web pages (see below) |

## Claude (server 0.4)

`POST /api/claude/v1/messages` takes the Anthropic Messages API's own body (the app's SDK only changes its base address)
and forwards it with `ANTHROPIC_API_KEY`; the key never leaves the server. A token (`Authorization: Bearer`) counts against
the account's day, else the address's. No streaming, `max_tokens` at most 16000 (0.11 below: what else it takes). An answer that
takes over 20 s comes as 200 with spaces before the JSON, so Fly's proxy keeps the connection open.

## People (server 0.2)

Accounts have a unique **handle** (`@handle`, 3 to 20 lowercase letters, digits or underscores; changed once in 30 days) beside
the display name, a bio (160), and public stats. Guides have a **level**: `link`, `public` (city pages, followers' feeds) or
`friends` (friends only; 404 on the web). The old `listed` flag still works (true is public).

| | |
|---|---|
| `PUT /api/me/profile {handle?, name?, bio?}`, `GET /api/me` | my profile |
| `GET /api/me/cameras`, `PUT /api/me/cameras [..]` | my cameras for the AI planner (0.3): a JSON list of at most 12, 8 KB, private to the account |
| `PUT /api/me/avatar` (JPEG, 1 MB), `DELETE /api/me/avatar`, `GET /u/{handle}/avatar.jpg` | your picture (0.6): public; `avatar` (when it was set, 0 for none) rides on `/api/me`, a person, the network's rows and a guide's `authorAvatar` |
| `GET /api/me/saved`, `PUT /api/me/saved {lines, trips, gone}` | my saved shots and trips (0.5): one document the phones merge (each item's `u` is when it changed, `gone` the ids removed and when), at most 5000 shots, 500 trips, 3 MB, private to the account |
| `GET /api/people?q=` | search by handle prefix or any part of the name (0.8), handle matches first (20) |
| `GET /api/people/{handle}` | profile, stats and my relation (404 when blocked either way) |
| `POST` / `DELETE /api/people/{handle}/follow` | follow (instant; public guides) |
| `POST` / `DELETE /api/people/{handle}/friend` | ask or accept; cancel, decline or unfriend |
| `POST` / `DELETE /api/people/{handle}/block` | block cuts follow and friendship both ways |
| `GET /api/me/network` | followers, following, friends, requests in and out, blocked |
| `POST` / `DELETE /api/guides/{id}/like`, `.../photos/{n}/like` | like (not your own) |
| `GET /api/feed?before=&after=` | newest 20 a page (0.9; was 30): public guides of people I follow, public and friends-level of friends |
| `GET /u/{handle}` | the profile page |
| `GET /admin` | the owner's page (asks for `ADMIN_TOKEN`); `GET /api/admin/stats`, `POST /api/admin/accounts/{handle}/ban` and `/unban` |

A 0.1 database is migrated when 0.2 starts (handles are made from the names; `listed` becomes `level`).

0.6 (app 5.24): a guide holds up to 20 photos, and each shot may name its own (`"photo": n` in `shots`); a friends-only
guide's photos are served to its friends when the app sends its token.

0.7 (app 5.26): a shot in `shots` may carry `"about"` (up to 400 characters: the AI planner's words for the picture),
kept and given back with the guide.

0.8 (app 6.30): comments, activity and Explore.

| | |
|---|---|
| `GET /api/guides/{id}/comments`, `POST {text}` (1 to 500, 100 a day) | a guide's comments, oldest first, each `{id, handle, name, avatar, text, created, mine, canDelete}`; anyone who may see the guide reads them, people blocked either way are left out; the POST gives the list back |
| `DELETE /api/comments/{cid}` | its writer, or the guide's owner |
| `GET /api/me/activity`, `POST /api/me/activity/seen` | `{unread, items}`: likes, follows, friend asks and acceptances, comments on my guides (newest 60); a like or follow undone is taken back, and one given again replaces the old |
| `GET /api/explore?before=&after=` | the newest public guides (20 a page since 0.9), no account needed |

A guide's description carries `comments` (how many).

0.10 (app 6.32): `GET /api/me` also says `handleNext`, when the handle may change again (Unix seconds; 0 = now), so Edit
profile can say the day.

0.9 (app 6.31): pages and handles.

| | |
|---|---|
| `?before=<updated>&after=<id>` on `/api/feed` and `/api/explore` | the next page: guides older than the last one shown (`updated` in seconds; on a tie, ids after it). `before` that is not a number is a 400 |
| `GET /api/handles/{h}` (300 an hour an address) | `{handle, free, reason}`: reason is the rule broken, `reserved` or `taken`; the app checks a handle while it is typed at sign-up |
| `POST /api/accounts {name, handle?, password, email?}` | a handle chosen at sign-up (else made from the name); the app asks for one since 6.31 |

## Server 0.11

A 0.10 database is changed in place at the first start (a copy is made first). Older apps keep working: everything below is new
or an extra field.

**Signing in.** Each phone has its own token (`session`), so signing in on one leaves the others signed in. Passwords are kept
as PBKDF2 with a salt; one kept the old way is written again at its next sign-in. A reset code lasts 30 minutes and five tries.
Ten wrong passwords an hour close an account's sign-in for the network they came from (200 from everywhere close it for all); who
is signed in can still change the password.

| | |
|---|---|
| `PUT /api/me/password {old, new}` | signs the other phones out |
| `GET /api/me/sessions`, `DELETE /api/me/sessions/{id}`, `DELETE /api/me/sessions` | `[{id, device, created, seen, current}]`; one signed out; all but this one |
| `POST /api/me/signout` | this phone |
| `POST /api/accounts`, `/api/accounts/recover` | take `device` (its name in the list); `emailNote` says when the email belongs to another account |
| `GET /api/version`, `GET /api/status` | `{version}`; `{version, features, claude, mail}` |

**Sharing.**

| | |
|---|---|
| `PUT /api/guides/{id}` | also `spot: true` (the web page shows where to stand) and a shot's `zone` (`Europe/London`; an unknown one is dropped) |
| a guide's answer | its shots' `code`s come to whoever may see the guide, `spot` or not, since the app opens them: a code holds where to stand, so `spot` keeps the place off the web pages, not from someone who reads the API. Also `results`, `resultBy`, `saves`, `saved`, `spot`, `lat`, `lon` (the first subject, to 0.01°, public guides only); to its owner `held`, `state` (`shown`, `held`, `hidden`), `stateReason` |
| `PUT /api/results/{rid} {guide, shot?, words?, taken?}`, `PUT /api/results/{rid}/photo` (JPEG, 3 MB), `DELETE` | your photo of someone's shot: three a guide, not your own guide, shown once its photo is there |
| `GET /api/guides/{id}/results`, `GET /api/people/{handle}/results`, `GET /r/{rid}.jpg` | seen by whoever sees the guide |
| `POST` / `DELETE /api/guides/{id}/save`, `GET /api/me/saves` | guides kept for later |
| `POST /api/guides/{id}/comments {text, parent?}` | an answer to a comment; the list gives the newest 200, `?before=<comment id>` the ones before |
| `GET /api/me/activity?kinds=2` | also `result`, `save`, `reply`; without it only the kinds an older app knows |
| `GET /api/people/suggested`, `GET /api/search?q=`, `GET /api/places` | people to follow; people, cities and guides by a word; where the public guides are |
| `POST /api/report {kind, id, reason?}` | kind: guide, comment, result, person. One a person a thing |

**Reports.** Three hide a guide, a comment or a result when they come from accounts over a week old with an email or a guide of
their own, on three networks. Others are listed in `/admin` and hide nothing. A person is only listed. What the owner of the
server keeps is not hidden by reports again; what is taken down cannot be published again under the same id or with the same card.

**Admin.** `/admin`: To do (what is reported, and warnings), Guides, People, Comments, Numbers, Server. Every answer is written to
`admin_log`. The calls behind it are at the top of `Admin.java`.

**Pictures** are opened before they are kept (at most 4000 px a side, 12 megapixels), and what a camera wrote into them (place,
time) is taken out. An account has room for 200 MB; under 100 MB free, new pictures and saved shots that grow are refused (507) and the rest works.

**Claude** takes only what the app sends: text, a schema, an effort up to high, `fallbacks: "default"`, the models in
`CLAUDE_MODELS`. Tools, links, pictures, other betas are a 400. Eight at once, two a person (a third waits up to 45 seconds for a place);
the next is told to try again. The day's cap here
does not replace a monthly spend limit in the Anthropic Console: set one there too.

## Server 0.12: short links

What "Send to someone" sends: `/s/k3Xr9TqB`, with a preview in the chat. No account needed.

| | |
|---|---|
| `POST /api/links {title, shots:[{name, code, zone?}]}` | 1 to 20 shots, 64 KB. `{id, url}`: 201, or 200 with the same `id` when the same title, names and codes were sent before. A code that is no shot is a 400. 60 an hour a network, 300 a day. `zone` (`Asia/Riyadh`) is the place's; without it the server asks for it, and a preview made before the answer says UTC |
| `GET /api/links/{id}` | `{title, shots:[{name, code}]}`, 404 when there is none; 600 an hour a network, pages and pictures counted too |
| `DELETE /api/admin/links/{id}` | the admin's: also in `/admin`, Server. The count is in the numbers (`links`) |

**The server keeps what a short link holds**: the names, where to stand and the times (table `link`), until nobody has opened it for 400
days; then the daily round deletes it. The page says so. It is in the backups like the rest. A long link (`/s/#CODE`, what the app
sent before) never reaches the server, and a `/s/?d=CODE` one is drawn and not kept. In the app: `sunwhere://link?id=ID`.

`LinkCard.draw(title, moments)` draws the preview picture, 1200 x 630, with `Poster.java` (the app's own file with another package line: `WebTest` fails when the two differ), in the app's typeface (`resources/fonts/*.ttf`: Java reads no woff2).
Pictures are never uploaded with a link. On a machine that cannot write words it is the sky alone, and `/admin` says why.

## The web pages (server 0.11)

`Pages.java` (home, a city, a person, files), `GuidePage.java` (a guide, a shared shot), `Site.java` (the frame, headers, fonts).
No script (but the one on `/s/`), nothing loaded from elsewhere, a strict CSP: colours and sizes go in `site.css` as classes, never as `style=`.

| | |
|---|---|
| `/g/{id}` | the shots by themselves: day, time, light, next times. Where to stand (the sentence, the plan, Directions, maps, a place in the calendar) **only when the guide was published with `spot: true`**. `#s2` is its second shot |
| `/g/{id}/shot/{n}.ics`, `/g/{id}/all.ics` | calendars, a reminder 30 minutes before |
| `/g/{id}/shots.sunwhere` | the app's shots file, only with `spot` |
| `/g/{id}/card.jpg`, `/g/{id}/photo/{n}-800.jpg`, `/sky/{s or m}{height}.jpg` | small pictures, made once and kept beside the originals; the drawn sky |
| `/g/{id}/report` | a report without an account: table `web_report`, never hides a guide by itself |
| `/s/{id}`, `/s/{id}.jpg`, `/s/{id}/shot/{n}.ics`, `/s/{id}/all.ics` | a short link (0.12): one shot or a trip, its preview picture, calendars; kept until not opened for 400 days |
| `/s/#CODE`, `/s/?d=CODE`, `/s/card.jpg?d=CODE` | a long link: read in the browser, or drawn by the server, with its picture (0.12); nothing kept; 60 an hour a network |

"Same picture again" and an old guide's time zone are worked out beside the requests and kept in `web_cache`; a page never waits for them.
`Astro.java` is the app's own file with another package line: `WebTest` fails when the two differ.
