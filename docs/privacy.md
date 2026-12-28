# Privacy

DriveSanity has no account, no ads and no analytics, and there is no DriveSanity server. Your drives, settings, saved
places and car readings stay on your phone. Deleting the app deletes them.

## What leaves the phone

Some screens need the internet. Each request goes straight from your phone to the service, which sees your internet
address, as any website does, along with what's in this table.

| When | What is sent | To |
|---|---|---|
| The map is showing, or you open a drive or make a picture of one | Which pieces of the map are needed, so roughly where you are or where the drive was | OpenFreeMap |
| You search for a place | What you typed, and your position rounded to about 10 km so nearby results come first | Nominatim (OpenStreetMap Foundation) |
| You start a route, or leave it | Your position and the destination | FOSSGIS (OSRM) |
| The app is running and knows where you are | The square of about 3 by 4 km you're in, for its speed limits | Overpass API |
| The Clock screen is showing | Your position rounded to about 1 km, every half hour | Open-Meteo |
| Lyrics are on and a song is playing | The song's title, artist, album and length | LRCLIB |
| You share a place from Google Maps | The link you shared | Google |
| Once a day, and when you check for updates | Nothing about you: it asks for the newest version and the current addresses of the services above | GitHub |

**Speak** in "Where to?" uses your phone's own speech recogniser, which on most phones is Google's and sends the
recording to Google. Type the address instead to avoid that.

If you share a picture or a file of a drive, it goes to the app you pick. The first and last 250 m are left off the picture's path
unless you change that. The spreadsheet file has the whole path in it.

## What the app asks for

- **Location**, for speed, trips and the map. It's used while the app is open, on the car screen, or recording.
- **Bluetooth**, only for an OBD2 adapter. The app reads from the car and never writes to it.
- **Notification access**, only if you turn on the Music screen or carrying on a Google Maps route. The app reads what's playing
  and Google Maps' directions. Other notifications are ignored, and nothing from them is saved or sent.
- **Notifications**, to show that it's running.

## Deleting

**Settings → Storage** deletes trips, raw recordings and the saved map. Uninstalling removes everything.

Questions: [open an issue](https://github.com/byjoelsamuel/DriveSanity/issues), or see [Security](../SECURITY.md) to
report something privately.
