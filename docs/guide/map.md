# The map

**Look:** OpenStreetMap's roads, water, parks and names, drawn by the app in its own dark colours, or light ones by day on the car screen. The names stay upright
while the map turns with the car. It needs mobile data and is credited on the map.

**On the car,** the Map screen is the map with revs, speed, what's playing and the next turn (see [Screens](screens.md)). The pin button
at the top opens **Where to?**: end the route, Home, Work and the last places you went. These appear at the corner when
you turn the knob or touch the screen:

- **+ and −** zoom. The map picks its own zoom from your speed; these move it closer or further from that.
- **The route button** shows the whole route with north up. After any of these, the arrow goes back to following the car.
- **The note** shows while something is playing. It swaps the corner buttons for previous, play/pause and next; the pin
  there swaps them back.

**On the phone,** tap **Where to?** on the Home tab to open the map. Type an address, or press **Speak** and say it, and
pick a result. Home, Work and recent places are under the map, and the car lists the same ones. The app only looks a
place up when you submit it, not on every letter, because the free address service doesn't allow search-as-you-type.
**Open in Google Maps** hands the route over to Google Maps.

The app gives turn-by-turn directions with distance, time left and arrival time, says when a second turn follows
within 300 m, and finds a new route if you leave the planned one. If a route can't be fetched, for example with no signal
in a garage, it tries again on its own.

## With Google Maps

Android Auto runs one navigation app at a time, and DriveSanity has to be one to fill the display. Opening it ends a
route in Google Maps, and starting a route there takes the screen back. DriveSanity doesn't answer "navigate to …", so
the Assistant and the car always hand those to Google Maps.

**Carrying on its route.** If Google Maps is navigating when you open DriveSanity, or stopped in the last 90 seconds, the
app starts its own route to the same place and says so. It's on by default, needs notification access (the same one the
Music screen uses), and is switched off in **Settings → Extras → Google Maps** (or **Google Maps** on the map page). How it works, and where it can fail:

- It reads the destination and the next turn from Google Maps' own navigation notification. Google doesn't publish what
  that looks like. If yours doesn't name the destination, the app says so and doesn't guess.
- The notification has a name, not a position, so the app looks the name up on OpenStreetMap. A result only counts if
  it's about as far away as Google said was left to drive.
- "Home" and "Work" use the ones saved in DriveSanity.
- The new route is OpenStreetMap's. The roads can differ from Google's, extra stops are dropped, and it doesn't know about traffic.
- While Google Maps keeps navigating on the phone, the turn box shows Google's own words, marked "Google Maps".

**Sharing a place.** In Google Maps, open the place or the directions, tap **Share** and pick **DriveSanity**. The link
usually has the exact position in it, so this doesn't depend on the notification. The app opens the link to read it, and only ever
opens Google's own addresses.

- **Map:** OpenStreetMap, from OpenFreeMap, dark and turning with the car. It needs mobile data. Areas you've driven in the last two months still show without it.
- **Speed limit:** from OpenStreetMap, fetched a few kilometres at a time and kept for a month. Many roads don't have theirs mapped, so the sign only
  shows where one is known.
- **Gear:** most cars don't report gear over OBD2, so it's worked out from speed and RPM. It
  shows a dash while shifting.

OpenFreeMap has no limit on requests. The others are free, shared and small, and ask apps to keep traffic light. If one says it's busy, the app
leaves it alone for a while and says so where you'd notice. Their addresses are in [`services.json`](../../services.json),
which the app reads once a day, so a service can be replaced without an update.

| Service | Used for |
|---|---|
| [OpenFreeMap](https://openfreemap.org) | The map |
| [Nominatim](https://nominatim.org) | Address search |
| [OSRM, run by FOSSGIS](https://routing.openstreetmap.de) | Directions |
| [Overpass API](https://overpass-api.de) | Speed limits |
| [Open-Meteo](https://open-meteo.com) | The weather on the Clock screen |
| [LRCLIB](https://lrclib.net) | Lyrics on the Music screen, when they're on |

[Privacy](../privacy.md) says what each one is sent. Something wrong on the map? Anyone can
[fix it on OpenStreetMap](https://www.openstreetmap.org/fixthemap).

Map data © OpenStreetMap contributors, © OpenMapTiles. Weather data by Open-Meteo.com (CC BY 4.0).

