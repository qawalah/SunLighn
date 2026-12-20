# Tablet and landscape audit (6.33.0 → 6.34.0, 2026-12-20)

Owner: "Now audit and critique the tablet version and landscape version, do your best."

**Method.** The screen tests' pictures in every window class the app lays out for: a phone on its side (780 x 360 dp),
an upright tablet (800 x 1280), a tablet on its side (1280 x 800), split screen (420 x 380) and resized windows.
`LandscapeTest` (L*) and `TabletTest` (T*) were there; `WideAuditTest` is new and walks the main path (the Shot planner,
Your subject, How you want it, More choices, Where to stand, Edit buildings, Now, People, Welcome) in three classes
(W*, U*, X*). Each finding was checked against the code before it was fixed.

**Score** (Nielsen's ten, 0 to 4, as the earlier reviews): 24/40 before, about 31/40 after. The losses were
visibility (cut charts and scales), aesthetic and minimalist design (empty halves, stretched keys) and flexibility
(screens laid out for the phone and stretched).

## P0: broken on a window class

| # | Where | What | Fix |
|---|---|---|---|
| 1 | Every screen with the day chart (Now, When's Day chart) | `DayChart.onMeasure` asked for 132 dp and drew about 184: the light strip and the hours were cut. On a tablet the chart stopped at the horizon | It asks for what it draws |
| 2 | Viewfinder, phone on its side | The time scale (Answer band) was a sliver under the keys pinned at the column's foot; the Camera layout's lens scale and time slider were not on screen | The scales sit under the picture, across its width |
| 3 | Edit buildings, phone on its side | The head and the foot took half the height; the map was a strip | One head row with the keys, no foot, under 480 dp tall |

## P1: works, but laid out for a phone

| # | Where | What | Fix |
|---|---|---|---|
| 4 | Home, wide | Two columns of thin rows: the left empty under the Trip planner, half an upright tablet blank, no pictures | The phone's picture cards side by side, then Continue and the links |
| 5 | Home, tablet on its side | The disc at the centred page's corner, mid-screen | In the window's corner |
| 6 | Home, wide | The tagline broke after "where" with a wide gap | One sentence, tight lines |
| 7 | Map beside the side panel | The sun's badge on the scale's "km"; the line fitted low | Even room all round; the badge stops above the scale |
| 8 | The side panel | A full-height card with an empty half; no sign it scrolls | As tall as it holds; its foot fades |
| 9 | Now, phone on its side | The chart below the fold, under Look through the camera | The camera key after the chart on a short window |
| 10 | Settings and Saved, phone on its side and upright tablet | One column 700 dp wide, keys 700 dp wide | Two columns and the grid from 640 dp; single keys 320 dp |

## P2: done in 6.35.0

- Split screen (420 x 380): Home's disc took about 40% of the height. Now 96 dp on a window under 560 dp tall.
- Phone on its side: the band's second line ended in "…" ("distanc…"). Now two lines beside the picture.
- Side layout: the bars that ask for the location covered the map's foot. Now at the top of the map, between the panel and
  the map's keys.
- Upright tablet viewfinder: dimmed bands above and below the picture. Now the picture's part fits its frame (12% of scene
  round it), and the room left parts the lens, the time's controls and the keys.

Not seen on a real tablet or a foldable.
