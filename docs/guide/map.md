# The map

**Look:** OpenStreetMap's standard map, turned dark. It needs mobile data and is credited on the
map. (CARTO's ready-made dark maps were tried and need an API key, so they're not used.)

**On the car,** the Map screen is the map with revs, speed and the next turn (see [Screens](screens.md)).
When something is playing, previous, play/pause and next appear at the corner when you turn the knob.

**Where to?** is on the phone: tap it on the Home tab, then type an address or press **Speak** and say it.
Pick a result and the route starts; the car's Map screen shows it. The app only looks the place up when you
submit it, not on every letter, because the free address service doesn't allow search-as-you-type. The car
screen has no search of its own.

The car then shows turn-by-turn directions with distance, time left and arrival time, and
finds a new route if you leave the planned one. If a route can't be fetched, for example with no signal in a garage, it
tries again on its own.

**With other navigation apps.** Android Auto runs one navigation app at a time, and DriveSanity has to be one to fill the
display. Opening it ends a route in Google Maps, and starting a route there takes the screen back. DriveSanity doesn't
answer "navigate to …", so the Assistant and the car always hand those to Google Maps. It no longer reads Google Maps'
directions either: with DriveSanity on the car screen there's no Google Maps route left to read.

- **Map:** OpenStreetMap, dark and turning with the car. It needs mobile data. Areas you've driven in the last two months still show without it.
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

