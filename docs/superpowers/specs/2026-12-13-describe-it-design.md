# Describe it: the AI single shot (6.3.0)

Owner, 2026-12-13: "I want an a.i. single shot mode, that can take my desired options as described only, no buttons to
choose, and finds everything. My difficult use case: find a spot to show the sun between two known subjects that I know
are possible, and be flexible enough to show me when I can shoot the moon and sun together along with my subject."
Approved as proposed ("Go ahead"), with "anywhere in the frame for the lens" for sun and moon together.

## Intent
One shot, said in words (typed or spoken). The app understands it (Claude), finds the subjects on the map, and works out
the days, the spot and the time itself, as the AI planner does. Two arrangements are new to the app: the sun (or moon) in
the gap between two subjects, and the sun and the moon in one frame with a subject.

## Approaches
- **A. Claude reads, the app solves (chosen).** Claude turns the words into one structured shot (mode, subjects, body,
  where it sits, light, heights, lenses, days, on foot). The app finds every day with its own sums. Same split as the AI
  planner (Claude never gives times or spots), so answers are exact and testable.
- B. Claude asked question by question through tools: slower, dearer, the same answer (dropped in 4.2 for the planner).
- C. Words parsed on the phone (as 5.0's ask box): no understanding of "between X and Y" or named landmarks; the owner
  asked for AI.

## Design
- **Where:** Plan one shot's question gets a first answer, **Describe it** (`Flow.AI`, steps `DESCRIBE`, `FOUND`,
  `SHOT`). Describe it: a text box with a microphone, **Find it**; the steps Claude and the app take are said under it;
  Claude may ask one question back (its answers as rows, or your words).
- **Claude's answer** (`OneShot.schema`, `parse`): mode `subject` | `between` | `sun_and_moon`; subjects (1, or 2 for
  between) with name, coordinates, kind, height, wiki; body (sun / moon; for sun_and_moon the one behind the subject);
  sits (horizon / middle / on_top / any_height); side; light; the body's heights; lens range (within your cameras); the
  days (from, how many; the coming year by default); drone; a one-line summary of what it understood. Each subject is
  checked on the map (Nominatim, within 3 km; the map's height wins), as the planner does.
- **subject**: the shot goes into Find the spot's Where to stand, set as Claude read it (the dots, the pie, the runs).
- **between** (`OneShot.between`, tested): the body's heights in the range (default 0 to 6°) behind the point halfway
  between A and B; you stand on the line from the body through that point, far enough that the gap A to B (as seen across
  the view) fills about half the picture with a lens in the range: d = gap / (2 tan(fovH / 4)), the longest lens whose d
  is within reach (on foot 1.5 km) and at least 40 m. A day where A and B stand nearly behind each other (seen gap under
  20 m) is left out.
- **sun_and_moon** (`OneShot.together`, tested): every day, the anchor body (default the sun) behind the subject at
  each height in the range; the other body at that moment must be up (over 0.5°), visible (moon at least 2% lit) and fit
  in the picture with the anchor: the horizontal gap at most 0.8 of the widest lens's fovH, the vertical gap at most 0.8 of
  its fovV. The lens is the longest that fits both; the framing is turned half the gap so both sit in the picture. The
  spot is as Find the spot's (distance from where the body sits, or from the lens on the horizon).
- **Found** (between, sun_and_moon): what was understood in one line, then the days as runs by month (as Where to stand);
  the picked run on the map: you, the line, both subjects. A run opens **Your shot** at its first day; **Change it by
  asking** goes back to Describe it with the words kept.
- **The viewfinder** draws both subjects for between (the line's point halfway is not drawn) and both bodies for
  sun_and_moon (Both). Play keys work as everywhere.
- **Saving**: as Build the shot's (it keeps the moment and the framing); the second subject and Both are kept with the
  shot (`Trip.Line.extra`, `both`).

## Not done
- On foot, between and sun_and_moon spots are checked for water and buildings only for the picked run.
- A saved between shot reopens in Build the shot with its gap point as the subject.
