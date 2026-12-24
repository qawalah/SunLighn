# First-use review of 6.43.0 (2026-12-24)

Owner: "Do the open ones and reduce confusion, and full test for difficulty scoring and confusion".

Testers who had never seen the app, on fresh installs, did fixed tasks in the real app through a remote control (no phone: Android simulated on
a computer, the real map and search). Each task is scored 1 (easy) to 5 (hard) for complexity, difficulty and confusion, so a task is 3 to 15.

**Round A** was on the first build of 6.43.0; what it hit was fixed; **round B** was on the finished build.

## Round A: what it hit, and what was changed

| Seen | Changed |
|---|---|
| A plan's times moved by an hour once saved (the city's time zone could not be asked) | The country's own time zone, when it keeps one |
| "Golden hour" and "Sun rises" on a moon shot in the viewfinder | Moon words only |
| Saved opened on Trips; the shot just saved was under All shots | The Saved tab opens on All shots |
| "Before then the sun sets too far south of this street": what does that mean? | "Until then the sun sets to the left of the street." |
| Which end of Oxford Street do I stand at? | The answer starts "Look west down Oxford Street" |
| "Also every day to Dec 31": which day do I go? | "or any day to Dec 31" |
| "A moon shot, from your words.": what is it telling me? | Gone |
| "The service is busy or the account is out of credit", with no account | "Claude is busy." and what to do |
| "6° off the line" on a shot sent by a friend | "6° to the right of Eiffel Tower" |
| No Share under a shot's three dots in Saved | Send to someone |
| Names cut in Saved: "Eiffel Tower, m…" | The name alone; Moon or Sunset is on the line under it |

One tester's plan was refused three times by Claude's service that hour; the other's worked, so its T4 (13 of 15) is the service, not the app.
