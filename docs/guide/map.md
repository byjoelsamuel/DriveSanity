# The map

**Look:** OpenStreetMap's standard map, turned dark. It needs mobile data and is credited on the
map. (CARTO's ready-made dark maps were tried and need an API key, so they're not used.)

**On the car,** the Map screen is the map with revs, speed and the next turn (see [Screens](screens.md)).
When something is playing, previous, play/pause and next appear at the corner when you turn the knob.

**Google Maps directions.** If you navigate with Google Maps on the phone, the box over the map shows its
next turn, how far away it is, and the distance left, minutes left and arrival time. That's read from the
words of Google Maps' own navigation notification (with the same notification access as the Music screen),
so it isn't a screen recording and needs no Google account or key, and the arrival time and minutes left
are Google's own figures, which include traffic. The roads on the map aren't coloured for traffic, and
Google doesn't publish what that notification looks like, so if a Google Maps update changes it the box
simply doesn't show. Turn it off in **Settings → Google Maps directions**.

**Where to?** is on the phone: tap it on the Home tab, then type an address or press **Speak** and say it.
Pick a result and the route starts; the car's Map screen shows it. The app only looks the place up when you
submit it, not on every letter, because the free address service doesn't allow search-as-you-type. The car
screen has no search of its own: for directions while driving, use Google Maps.

**Using it with Google Maps.** Android Auto runs one navigation app at a time, and opening another one ends
Google Maps' route. So there are two DriveSanity entries in Android Auto's app list. **DriveSanity + Maps**
registers as a weather app (the Clock screen's forecast), so opening it leaves Google Maps navigating beside it;
the cost is a list of screens down one side, which Android Auto always shows on that kind of screen.
**DriveSanity** fills the display but is a navigation app, so opening it ends a Google Maps route. Both need an
Android Auto recent enough for car apps at level 7 (2024 or later). DriveSanity doesn't answer "navigate to …", so the Assistant and the
car always hand those to Google Maps. If Google Maps is navigating, the app shows Google's next turn and
drops any route of its own, so you never get two sets of directions at once and nothing keeps rerouting out
of sight. Once Google Maps stops, enter your destination here again if you still want it.

The car then shows turn-by-turn directions with distance, time left and arrival time, and
finds a new route if you leave the planned one.

- **Map:** OpenStreetMap, dark and turning with the car. It needs mobile data.
- **Speed limit:** from OpenStreetMap. Many roads don't have theirs mapped, so the sign only
  shows where one is known.
- **Gear:** most cars don't report gear over OBD2, so it's worked out from speed and RPM. It
  shows a dash while shifting.

The free services below ask apps to keep traffic light, so they suit personal use.

| Service | Used for |
|---|---|
| [OpenStreetMap tiles](https://www.openstreetmap.org) | The map |
| [Nominatim](https://nominatim.org) | Address search |
| [OSRM, run by FOSSGIS](https://routing.openstreetmap.de) | Directions |
| [Overpass API](https://overpass-api.de) | Speed limits |
| [Open-Meteo](https://open-meteo.com) | The weather on the Clock screen |
| [LRCLIB](https://lrclib.net) | Lyrics on the Music screen, when they're on |

Map data © OpenStreetMap contributors. Weather data by Open-Meteo.com (CC BY 4.0).

