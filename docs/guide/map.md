# Directions and speed limits

DriveSanity has no map of its own. Navigate with Google Maps, and the **Turns** screen shows its next turn
large: the arrow, how far away it is, the street, and the distance left, minutes left and arrival time.

That's read from the words of Google Maps' own navigation notification (with the same notification access as
the Music screen), so it isn't a screen recording and needs no Google account or key, and the arrival time and
minutes left are Google's own figures, which include traffic. Google doesn't publish what that notification
looks like, so if a Google Maps update changes it the turn simply doesn't show. Turn it off in
**Settings → Google Maps directions**.

DriveSanity can't connect to the car's built-in navigation.

- **Speed limit:** from OpenStreetMap. Many roads don't have theirs mapped, so the sign only
  shows where one is known.
- **Gear:** most cars don't report gear over OBD2, so it's worked out from speed and RPM. It
  shows a dash while shifting.

The free services below ask apps to keep traffic light, so they suit personal use.

| Service | Used for |
|---|---|
| [Overpass API](https://overpass-api.de) | Speed limits |
| [Open-Meteo](https://open-meteo.com) | The weather on the Clock screen |
| [LRCLIB](https://lrclib.net) | Lyrics on the Music screen, when they're on |

Speed limit data © OpenStreetMap contributors. Weather data by Open-Meteo.com (CC BY 4.0).

