# 6.0.0: one path instead of four modes (2026-12-12)

## Intent
Owner: "Having four modes and a search function is confusing for the user; make the app act more like a linear
process; search inside the modes is less confusing." Chosen: option B (owner: "exactly").

A first-time user should answer one simple question at a time, never pick a mode before they know what it means.

## Goals
- Home (the Plan tab): Sun / Moon, then two cards: **AI planner** ("A city and your days: a plan of shots.") and
  **Plan one shot** ("Your subject, how you want the sun, where to stand."). Continue under them; How it works at the foot.
- "What do you want to shoot?" (the ask box) goes from Home. Search stays where it already is: the step bar's
  "Search a place" on every step that asks for a point.
- **Plan one shot** is one path: Your subject → How you want it → Where to stand → Your shot (Find the spot's steps).
  The other two tools become branches on it:
  - Your subject has **It's a street**: the path turns into Line up a street from its first step (the far end),
    the point kept.
  - How you want it has **Compose it myself** under the four pictures: Build the shot's compose view with the same subject.
  - Where to stand's Build the shot key branches the same way.
- Back from a branch's first step returns to the step it left (Your subject, How you want it, Where to stand),
  choices kept. Continue, Saved and old saved routes reopen in the tool they were made in, as before.

## Non-goals
- No change inside the three tools' own steps, the AI planner, Now (a tab) or Saved.
- The guides' drawings stay; only words change where they spoke of picking a mode.

## Anti-goals
- A saved route or shot that no longer opens; a Back that jumps Home from inside the path.

## Approaches
- A: only take the ask box off Home and ask "a street or a subject?" first. Smaller, but the three tools stay three ways in.
- **B (picked)**: one path, the other tools as branches along it.
- C: merge the three tools' code into one tool. Rejected: a large rewrite of tested screens for the same result B gives.

## How (Claude's calls)
- `Flow` gets a branch: `branch(tool, stepId)` remembers the tool and step it came from; `back()` from the branch's
  entry step returns there. Encoded as a fourth field, so 5.x routes still decode.
- `Flow.toolName(FIND)` is "Plan one shot" (Continue, Your shot's other-tool row). Line up a street and Build the shot
  keep their names; their guides show the first time they are branched into.
- Home's Which mode? link goes (the guide stays in Settings, Guides). The overview's "Pick a mode" card becomes
  "Answer a few questions".
- `Ask.java` and its test go (nothing else uses them).
- Version 6.0.0 (versionCode 170).
