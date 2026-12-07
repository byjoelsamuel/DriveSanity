# Security

DriveSanity reads your car's data over a read-only OBD2 link and your phone's location. It sends nothing to
any account, and only fetches map tiles, routes, addresses and speed limits from OpenStreetMap-based services, the
weather for the Clock screen from Open-Meteo (with the position rounded to about 1 km), lyrics from LRCLIB while
they're switched on (the song's title, artist, album and length), and release notes and
updates from GitHub.

The one exception is voice search. Pressing the microphone on the car's Map screen, or **Speak** in "Where to?"
on the phone, records you and hands that recording to whatever speech recogniser your phone uses, which on most
phones is Google's and sends the audio to Google. The app records only while that screen is open, and never in
the background. Typing the address instead avoids this entirely.

## Reporting a problem

Please report a vulnerability privately, not in a public issue: open
[Security → Report a vulnerability](https://github.com/byjoelsamuel/DriveSanity/security/advisories/new) on
this repo. It's a one-person project, so expect a reply in days, not hours.

## What's checked

- Every change runs the tests, Android lint, ktlint and detekt, and CodeQL scans the Kotlin code.
- Dependabot opens pull requests for outdated libraries and GitHub Actions, and GitHub's secret scanning with
  push protection watches for leaked keys.
- Release APKs are signed with a key kept only in the repo's Actions secrets, and the in-app updater checks the
  download against the checksum GitHub publishes before offering to install it.
