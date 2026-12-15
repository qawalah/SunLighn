---
name: SunWhere
description: Where to stand, and when the sun or moon sits exactly there.
colors:
  sun-orange: "#D9640A"
  sun-orange-night: "#F5A524"
  moon-violet: "#5747CC"
  moon-violet-night: "#AE9FFF"
  you-blue: "#1F5FD1"
  you-blue-night: "#5B95FF"
  cant-red: "#DC2626"
  cant-red-night: "#F87171"
  map-paper: "#ECEBE7"
  sheet-paper: "#F8F7F4"
  raised-paper: "#E3E1DC"
  hairline: "#D3D0C9"
  printers-ink: "#1C1B19"
  pencil-grey: "#5E5B55"
  night-edition: "#121722"
  night-sheet: "#1A2030"
  night-raised: "#222A3C"
  night-hairline: "#2D3549"
  night-ink: "#ECEAE4"
  night-pencil: "#9AA1AF"
  ink-on-sun: "#1B1A18"
  ink-on-moon: "#FFFFFF"
typography:
  page-title:
    fontFamily: "IBM Plex Sans Arabic"
    fontSize: "26sp"
    fontWeight: 700
    lineHeight: 1.25
  answer-time:
    fontFamily: "IBM Plex Sans Arabic"
    fontSize: "30sp"
    fontWeight: 700
    lineHeight: 1.1
  title:
    fontFamily: "IBM Plex Sans Arabic"
    fontSize: "17sp"
    fontWeight: 700
    lineHeight: 1.25
  body:
    fontFamily: "IBM Plex Sans Arabic"
    fontSize: "15sp"
    fontWeight: 400
    lineHeight: 1.25
  label:
    fontFamily: "IBM Plex Sans Arabic"
    fontSize: "12sp"
    fontWeight: 500
    lineHeight: 1.25
  figures:
    fontFamily: "IBM Plex Mono"
    fontSize: "28sp"
    fontWeight: 500
    lineHeight: 1.1
rounded:
  selection: "9dp"
  key: "12dp"
  sheet: "22dp"
  round: "999dp"
spacing:
  xs: "4dp"
  sm: "8dp"
  md: "12dp"
  lg: "16dp"
  xl: "24dp"
components:
  button-primary:
    backgroundColor: "{colors.sun-orange}"
    textColor: "{colors.ink-on-sun}"
    typography: "{typography.body}"
    rounded: "{rounded.key}"
    padding: "12dp 16dp"
  button-ghost:
    backgroundColor: "{colors.raised-paper}"
    textColor: "{colors.printers-ink}"
    typography: "{typography.body}"
    rounded: "{rounded.key}"
    padding: "12dp 16dp"
  dropdown:
    backgroundColor: "{colors.sheet-paper}"
    textColor: "{colors.printers-ink}"
    rounded: "{rounded.key}"
    padding: "8dp 12dp 8dp 14dp"
    height: "52dp"
  segmented-track:
    backgroundColor: "{colors.raised-paper}"
    rounded: "{rounded.key}"
    padding: "3dp"
  segmented-on:
    backgroundColor: "{colors.sheet-paper}"
    textColor: "{colors.printers-ink}"
    rounded: "{rounded.selection}"
    height: "38dp"
  named-key:
    backgroundColor: "{colors.sheet-paper}"
    textColor: "{colors.printers-ink}"
    rounded: "{rounded.round}"
    size: "50dp"
  map-key:
    backgroundColor: "{colors.sun-orange}"
    textColor: "{colors.ink-on-sun}"
    rounded: "{rounded.round}"
  sheet:
    backgroundColor: "{colors.sheet-paper}"
    rounded: "{rounded.sheet}"
---

# Design System: SunWhere

## Overview

**Creative North Star: "The Pocket Map"**

SunWhere looks like a printed city map folded into a pocket: map greys on paper, one line drawn across it in the
colour of the sun or the moon, and a cover with the body as a quarter disc in its corner. The map is the page; a
sheet of paper rises from its foot with the answer at its top. Everything else is ink on that paper. The look comes
from Braun's map booklets and handheld navigators (the owner's references), not from a copy of any one of them.

The colour belongs to the light. The sun is a warm orange, the moon a violet, and the accent of every screen turns
with the body chosen. Where you stand is a blue pin, what cannot be is red; nothing else carries colour. Weight, not
a second typeface, carries the hierarchy, and the answer (the time and where to stand) is always the largest thing
in the sheet.

Pocket map is the default and these tokens are its values. **Readout** and **Almanac** are other editions of the
same map: they keep its layouts, words and controls and change only what Variants below lists. The viewfinder is a
dark instrument in every edition.

**Key Characteristics:**
- Paper by day, a navy night edition by night; both always kept.
- One accent at a time, the body's: amber orange for the sun, violet for the moon.
- Flat surfaces with hairline borders; depth only where something lies over the map.
- IBM Plex Sans Arabic in four weights; times large.
- One shape per meaning, and no pills.

### Variants
- **Readout** (a handheld navigator): grey casework (`#E2E1DD`, black `#0E0E0E` by night), the answer on a
  graphite readout panel (`#1C1C1B`, its words `#F2F0EA`, muted `#A3A09A`) with large figures and three numbers
  under it, round keys everywhere (`rounded.round`), the selected part of a switch a graphite disc, a greyer map.
- **Almanac** (a printed almanac): one graphite ramp (`#F4F4F2` / `#141415` page, `#FBFBFA` / `#1C1C1E` sheet,
  `#18181A` / `#EDEDEB` ink), the accent kept for the main key, the line and the moment while selections are ink,
  type sizes snapped to 12/14/16/20/28/40 sp and weights to 600 at most, spacing on a 4 dp grid, times in IBM Plex
  Mono, toned blue (`#3B6EA8`) and red (`#C2412D`), corners of 10 dp, and its signature, the **horizon mark**: the
  body at its height over a short horizon beside a moment.

## Colors

A paper map with two colours of light on it: everything neutral is warm grey, and the only saturated colours are
the sun, the moon, you and can't.

### Primary
- **Sun Orange** (`sun-orange`, `sun-orange-night`): the accent while the sun is chosen: the main key, the line,
  the sun on the map and in the viewfinder, the cover's quarter disc, a lit key. Dark ink on it, never white.
- **Moon Violet** (`moon-violet`, `moon-violet-night`): the same roles while the moon is chosen; white ink on it by
  day, near-black by night.

### Secondary
- **You Blue** (`you-blue`, `you-blue-night`): where the photographer stands: the pin and its halo. The subject is
  an ink dot in a white ring; the subject in the viewfinder takes a darker blue.

### Tertiary
- **Can't Red** (`cant-red`, `cant-red-night`): what is not possible: heights the body never reaches (shaded red),
  a spot on water or in a building, a warning note.

### Neutral
- **Map Paper** (`map-paper`) / **Night Edition** (`night-edition`): the page behind everything.
- **Sheet Paper** (`sheet-paper`) / **Night Sheet** (`night-sheet`): the sheet, cards, dropdowns and the selected part
  of a switch.
- **Raised Paper** (`raised-paper`) / **Night Raised** (`night-raised`): ghost keys and the track of a switch.
- **Hairline** (`hairline`) / **Night Hairline** (`night-hairline`): every border and rule, 1 dp.
- **Printer's Ink** (`printers-ink`) / **Night Ink** (`night-ink`): words and icons.
- **Pencil Grey** (`pencil-grey`) / **Night Pencil** (`night-pencil`): labels, notes, unselected parts.

### Named Rules
**The Light Owns the Colour Rule.** The accent is the body's and is rewritten in place when the body changes; it is
never captured, never decoration, and never used for anything that is not the main action, the line or the moment.

**The Four Meanings Rule.** Orange or violet (the body), blue (you), red (can't). A fifth saturated colour needs a new
meaning, not a mood.

## Typography

**Body Font:** IBM Plex Sans Arabic (bundled, SIL OFL), 400, 500, 600 and 700
**Figures Font:** IBM Plex Mono (Almanac's times only)

**Character:** one family, so Arabic and right-to-left stay possible; plain and exact, with weight doing the work a
second typeface would.

### Hierarchy
- **Answer time** (700, 30 sp, 1.1): the lined-up moment at the head of a sheet or a card; it never wraps.
- **Page title** (700, 26 sp, 1.25): Saved, People, Settings; marked a heading for TalkBack.
- **Title** (700, 17 sp): a mode, a section, a card's name.
- **Body** (400, 15 sp, 1.25): sentences and key names (keys in 700).
- **Label** (500, 12 sp): a dropdown's label, a named key's name, a note.

### Named Rules
**The Weight Not Face Rule.** Hierarchy is size and weight in one family; never a second typeface for emphasis.

**The One Line Rule.** A note is one line; what does not fit ends in "…" and opens whole in a small bubble.

## Layout

The map is the page. A sheet rises from the foot at three heights (peek, half, full) with a head that always shows
the answer and the main key, and a body that scrolls. When the window is wide (at least 560 dp, and wider than tall
or at least 640 dp across), the tabs become a rail on the left and the sheet a column (340 to 460 dp) beside a
full-height map; pages stay at most 640 dp wide and Home's at most 1040 dp. The tabs (Saved, Now, Plan, People,
Settings) sit at the foot, Plan in the middle. Spacing steps on 4, 8, 12, 16, 24 dp; touch targets are at least
48 dp.

## Elevation & Depth

Flat by default: surfaces are told apart by tone (page, sheet, raised) and 1 dp hairlines, never by shadow. Shadow
appears only where something lies over the map or the page: the sheet, the round keys on the map's side (3 dp), a
bubble (6 dp), the bar that says what happened.

**The Paper Lies Flat Rule.** A card on the sheet has no shadow; if it needs separating, it gets a hairline.

## Shapes

Gently rounded rectangles: 12 dp for keys, fields, cards and switch tracks, 9 dp for the selected part inside a
track, 22 dp for the sheet's top corners. Circles mean a key you press on the map or on a shot (the map's side keys,
named keys, the pin's halo). The pin is the app icon's pin, white with a dark outline, its tip on the point.

## Components

Printed and plain: flat paper with hairlines, like ink on a map. Only the step's one main action is filled.

### Buttons
- **Primary:** filled in the body's colour with its ink, 700, 12 dp corners; one per step (Next, Stand here, Open the
  viewfinder).
- **Ghost:** raised paper with a hairline and ink words.
- **Pressed:** shrinks to 97% (100 ms) and comes back (160 ms); no colour change.

### Switches (segmented)
- **Track:** raised paper, hairline, 3 dp inside; parts at least 38 dp tall, one line each.
- **On:** a sheet-paper part with a hairline, ink 700; off parts pencil grey 500.

### Dropdowns
- A bordered field on sheet paper, 52 dp tall, its label small above the value and a chevron; opens a list from the
  bottom. Every pick from a list is a dropdown, never a row of pills.

### Navigation
- **Tabs at the foot:** an icon over each name; the shown one has a short line in the accent over its icon and its
  name in bold, the rest pencil grey.
- **Word tabs:** plain words, a 3 dp line under the open one, as wide as its word.

### Notes
- A small line icon in the words' colour, then one idea in one line; red with the warning icon for a warning.

### Named keys
- A 50 dp circle on sheet paper with a hairline (1.5 dp), the icon in ink (the accent when lit), its name under it in
  12 sp; used for what is done to a shot (Save, Remind me, Directions, Share).

### Tags
- A 6 dp dot in a colour, then the word in 700 (Soonest, Low sun, Golden hour). Never a filled lozenge.

### The cover (signature)
- Home and a trip's book: paper, the body as a quarter disc in the top corner, the name and words in the paper's open
  part, a skyline drawn in greys on a ruled line along the foot.

## Do's and Don'ts

### Do:
- **Do** keep the time and where to stand at the top of the sheet, at the largest size there.
- **Do** read every colour from the palette of the current theme and body; the accent changes with the body.
- **Do** give every setting its name with a ? right after it, and its control across the card.
- **Do** draw icons in the CrossPaths style: 24-unit grid, 1.8 stroke, round caps.
- **Do** keep both themes; the viewfinder stays dark in both.

### Don't:
- **Don't** use pills or chips (`NoPillsTest` keeps `Ui.chip` out).
- **Don't** add a second typeface for emphasis or decoration.
- **Don't** put a shadow on a card inside the sheet.
- **Don't** use the accent for decoration, or more than one accent at a time.
- **Don't** write the app's name on screens inside the app; it appears once, on a picture shared out.
- **Don't** draw a paragraph of several ideas in a note.
