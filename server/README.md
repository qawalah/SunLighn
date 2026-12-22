# SunWhere server

Guides shared from the app (a shot or a trip), their result photos and card, ratings and reports, and the web pages
that open them (city and month pages, link previews for X and the rest). One process, one SQLite file, one folder of
media: one Docker image that runs on Fly.io or on any machine.

An independent Gradle build (not part of the app's `settings.gradle`), so the app's release is never touched by it.

## Run it here

```
../gradlew -p . test            # 41 tests against the real server on a random port
ADMIN_TOKEN=changeme PUBLIC_URL=http://localhost:8080 ../gradlew -p . run
```

## Settings (environment variables)

| Variable | Default | Meaning |
|---|---|---|
| `PORT` | 8080 | where it listens |
| `DATA_DIR` | `data` (`/data` in the image) | the database, `media/`, `backup/` |
| `PUBLIC_URL` | `http://localhost:8080` | the address people reach it by (links, og:image, sitemap) |
| `ZONE_LOOKUP` | on | `off`: never ask Open-Meteo for the time zone of a guide published without one (0.11) |
| `ADMIN_TOKEN` | empty (admin off) | header `X-Admin-Token` for hide / unhide |
| `ANTHROPIC_API_KEY` | empty (Claude off) | the owner's Anthropic key: the app asks Claude through `/api/claude` (0.4) |
| `CLAUDE_PER_ACCOUNT`, `CLAUDE_PER_ADDRESS`, `CLAUDE_PER_DAY` | 60, 20, 600 | Claude requests a day: per signed-in account, per address without one, for everyone together |
| `RESEND_API_KEY`, `MAIL_FROM` | empty (reset by email off) | password reset mail through resend.com; `MAIL_FROM` like `SunWhere <hello@yourdomain.com>` on a domain verified there |
| `TRUST_PROXY` | false | true behind Fly or any proxy: the client's address comes from `Fly-Client-IP` / `X-Forwarded-For` |
| `HOLD_SECONDS` | 600 | a new account's listed guides show in city pages after this long |

## Any machine

```
docker build -t sunwhere-server server/
docker run -d --restart unless-stopped -p 8080:8080 -v sunwhere-data:/data \
  -e PUBLIC_URL=https://guides.example.com -e ADMIN_TOKEN=... -e TRUST_PROXY=true sunwhere-server
```
Put any TLS proxy in front (Caddy, nginx, Traefik). Back up the volume: the server also writes a copy of the database
to `/data/backup/` every day and keeps seven.

## Fly.io

```
cd server
fly launch --copy-config --no-deploy      # keep fly.toml; pick a free app name and edit PUBLIC_URL to match
fly volumes create sunwhere_data --region fra --size 1
fly secrets set ADMIN_TOKEN=$(openssl rand -hex 24)
fly deploy
fly certs add guides.example.com          # when you have a domain; then set PUBLIC_URL and deploy again
```
Keep exactly one machine (`fly scale count 1`): SQLite is one file on one volume.
Moving later is: `fly ssh sftp` (or `fly volumes snapshots`) the `/data` folder to the new machine and start the image.

## The API (first slice)

Accounts have no email: `POST /api/accounts {name}` gives a **token** (kept on the phone) and a **recovery code**
(shown once). `POST /api/accounts/recover {name, recovery}` gives a new token. `Authorization: Bearer <token>`.

| | |
|---|---|
| `PUT /api/guides/{id}` | publish or update: `{title, city, country?, month, year, summary?, listed, shots:[{name, code}]}` (`code` = the app's shot link code); `listed:false` is link-only |
| `PUT /api/guides/{id}/card` | the share card PNG (the preview picture), at most 1.5 MB |
| `PUT` / `DELETE /api/guides/{id}/photos/{1-3}` | result photos, JPEG, at most 3 MB |
| `DELETE /api/guides/{id}` | take it down |
| `POST /api/guides/{id}/rating {stars}` | 1 to 5; your own guide cannot be rated |
| `POST /api/guides/{id}/report {reason}` | three accounts' reports hide it |
| `GET /api/guides/{id}`, `/api/cities`, `/api/cities/{slug}/guides` | what the app reads |
| `DELETE /api/me` | the account, its guides and media, gone |
| `GET /`, `/c/{city}`, `/g/{id}`, `/g/{id}/card.png`, `/sitemap.xml` | the web pages (see below) |
| `POST /api/admin/guides/{id}/hide` and `/unhide` | with `X-Admin-Token` |

## Claude (server 0.4)

`POST /api/claude/v1/messages` takes the Anthropic Messages API's own body (the app's SDK only changes its base address)
and forwards it with `ANTHROPIC_API_KEY`; the key never leaves the server. A token (`Authorization: Bearer`) counts against
the account's day, else the address's. Only `claude-*` models, no streaming, `max_tokens` at most 16000. An answer that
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
| `/s/#CODE`, `/s/?d=CODE` | a shared shot: read in the browser, or drawn by the server (nothing kept) |

"Same picture again" and an old guide's time zone are worked out beside the requests and kept in `web_cache`; a page never waits for them.
`Astro.java` is the app's own file with another package line: `WebTest` fails when the two differ.
