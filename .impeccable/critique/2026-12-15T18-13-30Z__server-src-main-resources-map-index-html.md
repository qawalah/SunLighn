---
target: the web map
total_score: 24
max_score: 40
na_heuristics: 
p0_count: 0
p1_count: 3
target_identity: "file:/home/user/SunLighn/server/src/main/resources/map/index.html"
target_fingerprint: "sha256:283faf905771f5d4b32d351f6b7452fba1e052946f79ef465ecb48c0dbad62b8"
target_path: /home/user/SunLighn/server/src/main/resources/map/index.html
timestamp: 2026-12-15T18-13-30Z
slug: server-src-main-resources-map-index-html
---
# Critique: SunWhere web map (/map)

## Design Health Score
| # | Heuristic | Score | Key Issue |
|---|---|---|---|
| 1 | Visibility of System Status | 3 | Progress bar and bar messages; the answer is never announced, "Zoomed in…" lingers |
| 2 | Match System / Real World | 2 | "Lined up" has no height: 31° up counts as lined up |
| 3 | User Control and Freedom | 3 | Undo everywhere and browser Back; Plan it here leaves the sheet full over the map |
| 4 | Consistency and Standards | 2 | Drift from DESIGN.md (orange, red, pills, shadowed selection); /s/ page unrelated |
| 5 | Error Prevention | 2 | No height or light filter; "Big Ben" lands in the Philippines |
| 6 | Recognition Rather Than Recall | 2 | No map key: blue pin, black dot, two suns, guide pins unexplained |
| 7 | Flexibility and Efficiency | 3 | Hash keeps the shot, coordinates and Google links paste, strip has arrow keys |
| 8 | Aesthetic and Minimalist Design | 2 | Ten identical list rows, two suns, hour labels on the line |
| 9 | Error Recovery | 3 | Never lines up explains the closest approach, Line it up with Undo |
| 10 | Help and Documentation | 2 | Nothing says what lined up means; "level ground" at the very foot |
| **Total** | | **24/40** | **Acceptable** |

## Design Specificity Verdict
About 60% authored: the sheet (paper, quarter disc swapping sun and moon, accent rewritten everywhere, Plex with mono time, night edition) is SunWhere. The chrome around the map (floating pill search with a shadow, accent-filled pill Sun/Moon, pill buttons, full-colour OSM tiles) is any maps app. Deterministic scan: index.html exit 0 (4 advisory); map/ folder 58 findings, 18 in Leaflet's own files and the Plex font-face names are false positives; real: off-token colours (#FF7A3D night sun, icon colours), and 11 undersized AM/PM suffixes (7.56px in each time row, 9.24px on the clock). The detector missed the day-token drift (--sun #EE5A1E vs #D9640A, --bad #B8321F vs #DC2626) and the pills, which the review caught.

## Priority Issues
1. [P1] "Lined up" has no height, so the answer is rarely a photograph (map.js:241-256, 507-521). Fix: a height choice defaulting to low (0-8°) or Sunset/Sunrise, with Any; runs of days collapsed to one row, grouped Sunset / Sunrise. Command: $impeccable clarify / shape.
2. [P1] The one filled button ("Open in SunWhere", map.js:393) is a door most web visitors cannot use; /s/ mentions Obtainium, has no way back. Fix: Directions or Share as the main action, Open in SunWhere a named key, /s/ in the map's look with Back to the map. Command: $impeccable onboard.
3. [P1] Keyboard and screen-reader path broken: every guide marker in the world is a tab stop and scrolls the map pane blank; the answer is never announced; radio groups need Tab per part. Fix: skip link to the answer, aria-live summary, roving tabindex, markers off the tab order. Command: $impeccable harden.
4. [P2] Off-system shapes and colours: pills (radius 22-26px) and a shadowed selected part against DESIGN.md's 12 dp corners and "No pills"; orange and red off-token; AM/PM at 7.56px; the wide cover's disc broken (map.css:200 shrinks the box to 112px but its circle stays 264px). Command: $impeccable polish.
5. [P2] The answer's map contradicts itself: two suns (badge and body-now dot), hour labels on the line, the badge's label under the subject on a west line; a polar sun path drawn over streets. Fix: day path only while the Day section is in use, one sun. Command: $impeccable distill.

## Persona Red Flags
- Jordan: unexplained orange guide pin reads as "the sun"; no key for pin vs dot; "31.3° up" means nothing; main button leads to an install page.
- Casey: search and Sun/Moon at the top; the bar covers the locate key; after Plan it here the map is gone; sticky :hover band on touch.
- Sam: ~17 tab stops to the answer through world-wide markers; no live region; map label says "Tap".
- Photographer at golden hour: no countdown ("in 23 min"); no low-sun filter; theme cannot be forced dark; "below the horizon" beside "Lined up" at 0.0°.

## Minor Observations
- Search is global: "Big Ben" with London on screen lists Lipa first; no Wikipedia, no distance, no Farther away fold.
- Placeholder cut in the 320px panel; on desktop the whole panel scrolls the answer away (make the head sticky).
- Guide row with no card shows an empty grey box; guide shot line repeats its name.
- Mono colon spaces the time out ("1 : 44"); "Afternoon, going down" wraps at 390px; only 400 and 600 loaded.

## Questions to Consider
- If the web visitor has no app, why is the only filled button a door into it?
- Is a sun 31° up behind a subject ever "lined up" for a photographer?
- The product is "not a sun path to read"; who is the polar sun path on the answer's map for?
