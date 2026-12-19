# Extras

The app's main job is four car screens: **Gauges** (the default), **Map** (with Google Maps' next turn and the speed
limit), **Clock** and **OBD2**. Everything else still works, but it's listed after those, under **Extras**: in
**Settings → Car screens**, in the car's own Screens list, at the bottom of Home, and on **Settings → Extras**. Nothing
was removed in 0.54.0.

This page lists what each extra costs to keep and what I'd do with it. The line counts are the Kotlin files that exist
only for that feature, as of 0.54.0.

| Extra | What it costs | Recommendation |
|---|---|---|
| **Retro screen** | About 620 lines (the screen and its dot-matrix road). Redrawn every frame like the others. It repeats what Gauges shows in another style. | **Keep as an extra.** It's self-contained and has tests; it costs little while nobody changes it. Drop it first if the car screen code needs simplifying. |
| **Music screen and lyrics** | About 1,070 lines (the screen, cover colours, lyrics, the media listener). Needs notification access. Lyrics come from lrclib.net, a free community service the app doesn't control. Lyrics were the only reason the screen ran at 60 frames a second; it's 30 now. | **Keep as an extra.** Android Auto already has its own music screen, so this one is a nice-to-have. If lrclib.net goes away, remove the lyrics and keep the rest. |
| **0–60 timer** | About 365 lines (the screen, the timer, the countdown). Only meant for a closed road or a track, so most drives never use it. | **Keep as an extra.** It's small, and its maths is shared with the trip stats and tested. |
| **Startup looks and sounds** | About 570 lines and 260 KB of sound files. It plays once each time the car connects, and the dashboard waits those few seconds. | **Keep as an extra.** It costs nothing after those first seconds, and it can be turned off. |
| **Own routing and search** ("Where to?") | About 340 lines, plus the route drawing on the map. It depends on two free OpenStreetMap services with fair-use limits (nominatim.openstreetmap.org for search, routing.openstreetmap.de for routes). It has no traffic and no rerouting beyond starting again. Google Maps' next turn on the Map screen covers most drives better. | **Keep, but don't build on it.** It's the only way to see a route on the Map screen without Google Maps running. If the free services start refusing requests, remove it and keep Google Maps' next turn. |

## What changed in 0.54.0

- **Settings** went from 19 rows to 15. Startup, Music, Demo and recordings, Storage and data, and Calibration are
  one row, **Extras**, which opens a page with all five.
- **Car screens** lists the main four first, then Retro, Music and 0–60 under **Extras**. The car's Screens list and
  the Screens button use the same order.
- **Home** moved the 0–60 timer card to the bottom, under **Extras**.
- **Drawing**: the car screen and the phone's preview draw at most 30 frames a second while something moves, and
  10 a second once the car, the revs and the g-force have been still for two seconds. The startup animation and
  gliding lyrics count as moving.
- **Short text on the car screen**: messages there are a few words ("Connect the adapter.", "No answer. Press Read
  codes."). The longer explanations stay on the phone.

None of this has been tried in a car yet.
