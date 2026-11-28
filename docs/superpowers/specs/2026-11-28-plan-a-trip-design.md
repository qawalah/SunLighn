# AI planner (proposed, 2026-11-28; owner's answers the same day)

Owner: "an interactive AI support feature, prompt-like: you tell it the city and the time of your visit and it creates a
plan of shots, the camera you have, how you want the shots and so on." A future feature: nothing here is built. This is
the proposal, with the questions the owner has to answer before it is.

## The idea in one line

You talk to it like a person ("Lisbon, 3 to 6 June, a phone and a 70-200, I love sunsets behind towers, no drones"),
it asks what it still needs, and it hands back **a trip**: a list of shots, each a real SunWhere shot (subject, where
to stand, the moment, the lens), ready in Saved under the city, with the days set and the reminders one press away.

## What makes it SunWhere and not a chatbot

**Claude never works out where the sun is.** The app's maths does, as it does today. Claude does what the app cannot:
knows the city, picks the landmarks worth shooting, understands "moody", "not too early", "I'll have a car", and puts
the days together. Every sun or moon fact in the plan comes from a call into the app's own code, so a plan is as right
as Find the spot is.

That is Claude with **tools** (tool use): the app offers Claude a handful of functions, Claude calls them, the app
answers from its own code, and Claude writes the plan from those answers.

| Tool Claude can call | Answered by | Gives |
|---|---|---|
| `find_place(name, near)` | `Places` (Nominatim) | a landmark's point, its kind and height tag |
| `find_spots(subject, sits, sun_height, lens, distance, light, days, on_foot)` | `Spots.find` with an `Ask` | each day's spot and moment, or why none |
| `line_up_street(far_end, you, days)` | `Street` / `Astro.search` | the lined-up times along a street |
| `sun_and_moon(place, day)` | `Astro`, `Light` | sunrise, sunset, golden and blue hour, the moon and % lit |
| `check_spot(you, subject)` | `Ground`, `Buildings`, `Heights` | water, a building, the ground, what hides it |
| `propose_shot(...)` | the app | one shot in the draft plan, shown at once |

Claude answers only with what the tools returned; a shot with no answer is left out and said ("The Belém Tower's
sunset is behind you every day of your visit: I left it out").

## The flow (each step answers the three questions)

1. **Start.** Saved, Trip tab: **Plan with Claude** (and a row on Home under the modes, once proven). First time: the key,
   as City covers asks for it (the same key, the same check).
2. **Tell it.** One text box, and under it the things it will ask anyway, already open so nothing is hidden: the city
   (search), the days (the Trip's own day picker), **Your camera** (below), Sun / Moon / Both, On foot / Drone. Typing is
   enough; the choices are a shortcut.
3. **It asks.** Claude asks only what it needs, one question at a time, each with its answers as a dropdown or a
   segmented choice (no pills) and Anything / Any where it makes sense ("Any" rule). "Sunrises too, or only evenings?"
4. **The draft.** While it works, each shot appears as it is proposed, as a row in the Trip's own look (day, moment,
   subject, lens, distance), with the map showing the spots. One line under says what it is doing ("Checking the sunset
   behind the Ponte 25 de Abril…").
5. **Change it by talking or by hand.** "Swap day 2 for something with the moon", "closer to the hotel", or open a shot:
   it is a normal shot, opened in the tool it came from (Find the spot), so everything the app has works on it.
6. **Keep it.** **Save the trip**: the shots go to Saved under the city, the Trip's days are set, and **Remind me for all**
   sets the bells. After that it all works offline, like any saved shot.

Back: closes a question's dropdown; from the draft, back to the chat (the draft stays); from the chat, back to Saved
(the conversation and the draft are kept until Save or Discard).

## Your camera (useful on its own, comes first)

A setting, **Your camera**, also asked in the chat: **Phone** (1x, and which of 0.5x, 2x, 3x, 5x it has) or **Camera**
(the sensor: full frame, APS-C, Micro Four Thirds; the lenses as ranges). Find the spot's Lens range, the viewfinder's
lens scale and the plan all start from it, so nobody is offered 400 mm with a phone. (Today the app assumes full frame
everywhere and says 1x, 3x, 5x beside the millimetres.)

## Where it runs and who pays

- **Phase 1, the owner's key on the phone**, as City covers (3.30): model `claude-opus-5-5`, the Anthropic Java SDK
  already in the app, server-side fallback, the schema written by hand (the 3.31 crash: no `outputConfig(Class)`).
  Each plan is a conversation with maybe 10 to 40 tool calls; its cost is to be measured, the screen says it before
  starting, from the first real runs.
- **Phase 2, through the SunWhere server** (`server/`): the server holds the key, the phone signs in with its account
  (3.36), limits per account per day. Needed before anyone but the owner can use it. The tools still run on the phone
  (the maths is there), the server only relays the conversation.

## Privacy

Sent to Anthropic: what you type, the city, the days, the camera, and the tools' answers (landmark points, times).
Never your location, unless you ask for "near where I am" and say yes. The words say so before the first message.

## Not in it (first version)

Weather (still an open item), opening hours and tickets, travel time between spots beyond "these two are 3 km apart",
booking anything, photos of the places, sharing the conversation. A plan for many cities at once: one city per plan.

## Questions for the owner

1. **Where does it live?** In Saved's Trip tab (a trip is what it makes), as a fifth card on Home, or both?
2. **Name.** "Plan with Claude", "Plan a trip", or something else? (Words rule: one name, used everywhere.)
3. **Your key only, or the server from the start?** Phase 1 is quick but only you can use it.
4. **Your camera** as its own setting first (a small release that helps Find the spot today), then the chat?
5. **How chatty?** A real chat (it talks back, you can steer it freely), or a short form with one "make the plan" press
   and changes afterwards?
6. **Sun and moon in one plan?** Elsewhere they are never in one list; a trip may want both (two groups, as the "grouped
   by type" rule).

## Owner's answers (2026-11-28)

1. **Home.** A card on Home (with the modes).
2. **Name: AI planner.** Used everywhere (the card, the screen, the guide). "Plan with Claude" in this file reads as AI planner.
3. **The owner's key in the app for now** (the City covers key), the server later (phase 2).
4. **Cameras are kept in the user profile**: on the phone now, and in the account's profile on the server once
   signed in (People, 0.2), so they follow the person. More than one camera can be saved; the planner asks which one.
5. **A short form plus edits**: the form (city, days, camera, sun / moon, on foot / drone, a line of words), one press
   makes the plan, then changes by hand or by asking. Claude asks back **only when it must** (a city it cannot place,
   a wish it cannot read); otherwise no chat.
6. **Sun and moon in one plan, as two groups** (Sun shots, then Moon shots, each under its name).

## As built in 4.2.0 (2026-11-28)

One change from the design above: **no tool loop**. Claude answers once with the ideas (structured output), the app looks
each landmark up on the map and runs Find the spot's sums over the days, then shares the days out (90 minutes apart, the
first ideas first). Same rule ("Claude never says when or where the sun is"), one request instead of tens, and the answer is
the same. A change asked of the plan sends the plan's ideas back with the words and gets a whole new list. See CLAUDE.md,
Decisions for 4.2.0.
