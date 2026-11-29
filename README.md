# DriveSanity

Live driving data on your phone and on your car's Android Auto screen: speed, braking,
g-force, RPM, gear, fuel economy and engine temperatures.

![The 0–60 screen, with sample data](docs/launch-screen.png)

## Install

Pick the one that matches what you want. Both start by downloading the app:

**[Download DriveSanity.apk](https://github.com/byjoelsamuel/DriveSanity/releases/latest/download/DriveSanity.apk)**
(open this link on your phone).

### Just on the phone

1. Open the downloaded file and tap **Install**. If Android asks, allow your browser or
   Files app to install unknown apps.
2. Open DriveSanity and allow location.

That's all. The car screen won't show up this way.

### On the phone and in the car (Android Auto)

Android Auto only lists apps that were installed from Google Play, so a normal install
doesn't appear in the car. [UnknownAuto](https://github.com/GitMag/UnknownAuto/releases) installs the
app so Android Auto accepts it. It needs a helper app called **Shizuku**, which you set up once.

**Set up once** (about five minutes, Android 11 or newer, needs Wi-Fi but not internet):

1. Install **UnknownAuto**. Open it and allow it to install unknown apps when it asks.
2. In UnknownAuto, tap **Install Shizuku**, or get Shizuku from Google Play.
3. Turn on Developer options: Settings → About phone → tap **Build number** seven times.
4. Open Shizuku and, under **Start via Wireless debugging**, tap **Pairing**. Allow
   notifications.
5. Open Settings → Developer options → **Wireless debugging**, turn it on, then tap
   **Pair device with pairing code**. Leave that box open.
6. Pull down the notification from Shizuku, tap **Enter pairing code**, and type the six
   digits.
7. Back in Shizuku, tap **Start**. The screen should say **Shizuku is running**.

**Install DriveSanity:**

1. Open UnknownAuto → **Load APK or XAPK…** → pick the `DriveSanity.apk` you downloaded.
2. Tap **Install DriveSanity for Android Auto** and confirm. The first time, Shizuku asks to
   let UnknownAuto in: choose **Allow all the time**.
3. UnknownAuto shows a green tick when Android Auto will accept the app.
4. Open Android Auto on the car screen. DriveSanity is in the app list.

### Updating

New versions are on the [Releases page](https://github.com/byjoelsamuel/DriveSanity/releases).
The app doesn't update itself.

1. Download the new `DriveSanity.apk` from the same link as above.
2. Install it the same way you did the first time (UnknownAuto, if you use the car screen).
   It installs over the old one and keeps your settings.

After a phone restart, Shizuku has to be started again before you can install: turn
**Wireless debugging** back on and tap **Start** in Shizuku. No new code is needed.

### Phone settings that stop the app running

Open **Settings → Phone check**. It lists what the app needs (precise location, notifications,
Nearby devices for Bluetooth, and battery set to unrestricted), ticks what's fine, and has a
button to fix each thing that isn't. It also says whether the app was installed with the Play
mark that Android Auto wants. Phone makers add their own battery savers on top of Android's, so
the check shows steps for Samsung, OnePlus, Oppo, Realme, Xiaomi, Huawei and Vivo when it sees
one.

Below it, a **Car** section says how the car side is doing: whether Android Auto and UnknownAuto are on
the phone, when Android Auto last opened DriveSanity (and how many times), and the last error the car
screen hit. If a car screen ever fails to draw, it says so on the screen and carries on instead of
closing the app; the error shows here, with a **Clear** button. If the copy was installed without the
Play mark, Home also shows a warning with a button that opens UnknownAuto. The ones that matter most:

- **Samsung:** Settings → Battery → Background usage limits → turn off "Put unused apps to
  sleep" and add DriveSanity to "Never sleeping apps".
- **OnePlus / Oppo / Realme:** Settings → Apps → DriveSanity → Battery usage → "Allow
  background activity", then lock the app in the recent apps view so it isn't cleared.

### If something goes wrong

- **"Installed, but without the Google Play mark"** (red message in UnknownAuto, mentioning
  "installer started as shell"): Shizuku isn't running. Open Shizuku, make sure it says
  **Shizuku is running** (turn on Wireless debugging and tap **Start** if not), then tap
  Install in UnknownAuto again. If you haven't set Shizuku up yet, do the steps above.
- **Shizuku won't pair:** keep the pairing box open, stay on Wi-Fi, allow notifications for
  Shizuku, and set its battery use to unrestricted.
- **Installed fine, but not in the car:** first, the UnknownAuto message must be green. If it
  says "without the Play mark", Shizuku wasn't running (see above). If it's green, try these in
  order:
  1. In Android Auto's settings, tap **Version** about 10 times, open the three-dot menu →
     **Developer settings** and turn on **Unknown sources**.
  2. In Android Auto's settings, open **Customize launcher** and make sure DriveSanity is
     ticked.
  3. Force stop Android Auto (phone Settings → Apps), then reconnect to the car.
  4. Update Android Auto and Google Play services.
  5. Open DriveSanity once on the phone and allow location.
- **Phone says it can't install over the old version:** the old one was installed a different
  way. Uninstall DriveSanity and install it again.
- **Other trouble with UnknownAuto:** its own page has more help.

## First drive

1. Mount the phone firmly, facing you or lying flat with its top pointing forward.
2. Stop on level ground and tap **Calibrate** (Home tab, or in Settings). The app uses this to
   find which way is forward. Do it again if you move the mount.
3. Drive. To record, tap **Start Recording** on the Home tab. Recordings show up in **Trips**:
   tap one to see its path and graphs, share it as a spreadsheet (CSV), or delete it.

Without an OBD2 adapter you still get speed, braking, g-force and trip stats.

**No car handy?** **Settings → Demo and recordings → Start Demo** plays a made-up drive
through the whole app (all the screens, the car screen, the 0–60 timer), so you can try
everything first.

## The screens

The phone app has four tabs: **Home**, **0–60**, **Trips**
(your recordings) and **Settings**, a list of grouped pages like a phone's own settings app: car and sensors, connection, the car screens, and more. What you tap on a page shows at once, but nothing takes effect until you press **Apply** on the bar at the bottom and confirm; **Discard** drops it, each page has **Reset to Default**, and **Reset all settings** at the foot of the list puts everything back. **Storage and data** shows what trips, raw recordings and the map cache take up, and clears them. **Home** is the main screen. At the top it shows the screen the car is showing, live; tap **Screen** under it to pick another (the car's own Screens button does the same). Under that: speed and gear, anything the car is warning about, "Where to?", the engine readings, this trip, your last drive, and the record button.

The phone app follows Apple's Human Interface Guidelines, in the app's own colours: each tab opens on a large title that shrinks into a thin bar as you scroll, settings and stats sit in grouped lists with values on the right, the tab bar marks the open tab in the tint colour, and anything that is simply on or off is a switch.

The car shows one of seven
full-screen dashboards. Pick it in Settings → Car screens, or with the **Screens** button at the top of the
car screen, which lists all seven.

**Gauges**: built like a sports car's display, with no round dials. One long rev bar of leaning ticks
runs across the top, growing taller towards the redline, with a marker that holds your highest recent
revs. In the middle: the gear in a leaning frame, a very large speed, and the trip and fuel economy.
Along the bottom: the throttle and the engine load as two wide bars, then coolant, intake air, battery,
fuel and the four tire pressures. Everything on it comes from the car and the GPS speed; nothing from the
phone's motion sensor. Everything is sized from the space it's given, so it fills
any shape of screen. The numbers meant for restyling it are together at the top of `GaugesPainter.kt`.

![The Gauges screen, with sample data](docs/car-screen.png)

**Map**: the map takes the left half of the screen, with the next turn in a box over its top edge. On
the right is a large player card, laid out differently from the Music screen but in the same style: the
cover's colours as a blurred backdrop (which also spills as a soft glow onto the map), the cover on the
left with the time in big numbers beside it and whether it's playing, then the song and artist across the
card and the waveform under them. Long names slide sideways. **Search** is the first button on the top
row, and previous, play/pause and next appear at the corner when you turn the knob. No gauges or driving
numbers.

![The map screen, with sample data](docs/map-screen.png)

**0–60**: one big thing at a time, with room around it. It says **READY** when the car is stopped,
then the clock runs on its own from the moment the car moves off, and when you're done it shows your
time to 60 mph and to 100 km/h. A row of thin ticks fills towards 60 mph (or 100 km/h) as the speed
climbs. The **countdown is optional** (a switch on the phone's **0–60** tab turns it on): with it on, the
first car button becomes **Start 3-2-1**, and the screen counts 3, 2, 1 and GO. Moving off before the
GO is flagged **TOO EARLY**. The clock always starts when the car moves, never from the countdown.
With the countdown off, that first button just clears the last run.

![The 0–60 screen, with sample data](docs/launch-screen.png)

**Music**: only what's playing. The whole screen, right to its edges, takes the colours of the album cover as a soft blur,
with the cover in a rounded square on top, then the music app's icon and name, the song and artist,
and the song's length as a waveform that fills in as it plays (the bars near the playhead move while it
plays). A song or artist name too long to fit slides sideways so you can read all of it. It reads
whatever the phone is playing, so YouTube Music, Spotify or a podcast app all work.

**The buttons.** Previous, play/pause and next are Android Auto's own buttons, not part of the picture.
They appear at the corner of the screen when you turn the knob or touch the screen, and go away again,
which is how Android Auto shows an app's buttons on every car. The picture itself has no buttons on it,
so the cover, the song and the waveform get the whole screen. (Buttons drawn in the picture, or kept on
screen beside it, were tried: a knob can't press the first, and the second took half the screen.)

![The Music screen, with a stand-in song](docs/music-screen.png)

To read what's playing, Android needs you to allow DriveSanity under **notification access**
(Settings → Music → Allow notification access). That's how any app is allowed to see another app's
playback. The app only looks at what's playing: it doesn't read, keep or send your notifications, and
nothing leaves the phone.

**Retro**: everything in Saab green, after early-2000s dashboards.

![The retro screen, with sample data](docs/retro-screen.png)

**OBD2**: the check-engine lamp, fault codes, live engine readings and facts about the car.
For parked moments.

![The OBD2 screen, with sample data](docs/obd-screen.png)

Speed counts up and down smoothly, with digits that roll like an odometer. The map screen
also shows the speed limit.

*The map picture was made where the map server can't be reached, so its streets are a
stand-in. In the app the map is the real OpenStreetMap.*

The bars are rows of thin, close-set ticks, like the bars on an old LED tachometer, and the one
a reading is partway through fades in so they fill smoothly. Everything is set in Poppins.

Everything glides: bars and numbers ease to their new values between readings instead of
jumping, and the car screen redraws about 30 times a second.

## 0–60

Stop the car, then launch. 0–60 mph and 0–100 km/h are timed on their own, from the moment the car
moves off, using the car's own speed when the OBD2 adapter is connected (a lot better than GPS for
this) and GPS, which is slower to react, when it isn't. The start is worked out from when the speed
first rises, so a slow first reading doesn't cost you time. The last run shows on the car's **0–60**
screen and the **0–60** tab, where you can also turn the optional **3-2-1 countdown** on, start it,
clear the run, or make a picture to share. Do it somewhere safe and legal.

## Trips and recordings

Every recording is a spreadsheet (CSV) with a row **every five seconds**, plus an extra row
(never more than one a second) the moment something happens: speed changes by 10 km/h, you turn
15 degrees, or you pull 0.35 g. Each row also carries the hardest braking, acceleration and
cornering and the highest revs since the last row, so a hard stop between two rows isn't lost.
That's about 100 KB an hour, instead of several MB at ten rows a second.

Tap a recording in **Trips** to see its distance, time, top and average speed, peaks, the path
drawn on a plain map and coloured by speed, speed and revs against time with a scrubber you drag
along the drive. Older recordings still open.

## Sharing to Instagram

Open a recording in **Trips** and scroll to **Share**. The app draws a picture on your phone (nothing
is uploaded) in two shapes: **Story** (9:16) and **Post** (4:5, for the feed). You decide what's on it:

- **Background:** put your own photo behind it (from your gallery; a copy is kept in the app and
  **Remove** deletes it), and choose how dark it goes behind the numbers.
- **Panels:** *Glass*, *Solid* or *None* (just the text, with a soft shadow), and whether the stack sits
  at the top, middle or bottom. If there's more than fits, the stack shrinks to fit.
- **What's on it:** blocks grouped by genre, with each genre in one panel. Switch a whole genre on or
  off, or pick the blocks inside it:

  | Genre | Blocks |
  |---|---|
  | Details | Title, car, date |
  | Trip | Distance, time, drives |
  | Route | The path, coloured by speed |
  | Speed | Top speed, average |
  | Performance | Braking, acceleration, cornering (peak g) |
  | Engine | Highest revs |
  | 0–60 | 0–60 mph, 0–100 km/h |

  A block only appears when there's data for it (no 0–60 run, no 0–60 panel). What you chose is
  remembered for next time.
- **Source:** *This drive*, or *My profile*, which adds up every recording you have: drives, total
  distance and time, top speed, hardest braking, acceleration and cornering, highest revs. A 0–60 run is shared from the **0–60** tab.

![A drive picture with a photo behind it](docs/share-card.png)

**Instagram** opens Instagram with the picture, which then asks whether it's for a Story, a post or
a message; **Share…** sends it to any app; **Save** puts it in Pictures/DriveSanity (Android 10 or
newer). I haven't registered the app with Meta, so there's no one-tap "Add to Story" sticker
button; Instagram's own chooser does the job.

**Your home stays off it.** Drives usually start and end at home, so the first and last 250 m of the
path are left out by default (a drive under 750 m shows no path at all), and the picture has no map
tiles, street names or coordinates, only the shape. **Show whole path** is there if you want it.

(Apps like MEZGR share a link to a page of the drive. That needs a server to host the pages, so this
sends a picture instead.)

## Demo mode and raw recordings

**Settings → Demo and recordings → Start demo** plays a made-up drive in place of the real car,
GPS and motion sensor: a standing start, then three laps of a loop, with the Mazda3's gears, revs and
g-forces. It runs every screen and the car screen too, and the standing start gets timed on the 0–60
screen. (It's a
simulation, built by `tools/make_demo.py`; nothing in it is a real person's drive.)

**Record a raw session** writes what the GPS, the motion sensor and the adapter report into one
small file. **Share last** sends it, for a bug report with exactly what the car said, and **Play
it** replays it through the app like a demo. It's off until you start it.

## OBD2

Any ELM327 Bluetooth adapter works, classic or Bluetooth LE. It's what gives RPM, throttle,
temperatures, battery voltage and fault codes.

1. Plug the adapter into the OBD2 port under the dashboard and turn the ignition on.
2. A classic Bluetooth adapter has to be paired in Android's Bluetooth settings first (PIN
   usually 1234 or 0000). Bluetooth LE adapters don't.
3. In the app: **Settings** → **OBD2 adapter** → **Choose adapter**. You only do this once.

**If it keeps disconnecting**

- Android settings → Apps → DriveSanity → Battery → **Unrestricted**.
- Open the app on the phone before you drive. That starts the notification that keeps the
  link alive when you switch apps or the screen turns off.
- Close other apps that talk to the adapter (its own app, Torque, Car Scanner). Most adapters
  allow one connection at a time.
- **Settings → OBD2 adapter → Diagnostics** shows how often the link restarted and why.
  "Adapter stopped answering" points at the adapter or car; "Adapter disconnected" means
  Bluetooth dropped.

The fault codes are on the OBD2 screen and in **Settings → Fault codes**. They are only read when you ask: press **Read codes** (the first button on the OBD2 screen's top row, or the button in Settings). Until then the screen says so, and they're cleared again when you leave the screen.

**Read-only.** The app only asks the car questions. Anything that could change something (clearing
fault codes, writing a setting, starting a test, diagnostic sessions, security requests) is blocked
inside the app before it reaches the adapter, and there's a test for that. The extra
manufacturer-specific reads used to look for fuel level and tire pressure are still only reads, and
they're **off until you turn them on** in Settings.

**Letting the car sleep.** A car that's being asked questions can't go to sleep, which drains the
battery and can stop a dashcam from going into parking mode. So once the engine has been off for a
little while (20 seconds if the car stops answering, two minutes if it's on but not running), the
app stops asking and only reads the adapter's own voltage, which doesn't touch the car. It wakes
when you open the app, the car connects to Android Auto, you drive off, or the voltage shows the
engine running. If the car isn't answering when the app connects, it waits longer between tries,
up to two minutes, instead of asking every few seconds. It's on by default; **Settings → Battery and read-only,
and the car's battery** turns it off. If the car sits for days, unplug the adapter anyway: cheap
adapters keep drawing a little current.

## Your car

Pick your car in **Settings → My car**. It decides how the gear is worked out and where the red
zone starts.

| Car | Gears | Redline |
|---|---|---|
| Mazda3 2.5 AWD (2023), 6-speed automatic | Known: ratios from Mazda's spec sheet | 6,300 rpm |
| Hyundai Alcazar 1.5 turbo petrol, 6-speed manual or 7-speed DCT | Learned while you drive | A guess: 6,000 rpm |
| Hyundai Alcazar 1.5 diesel, 6-speed manual or 6-speed automatic | Learned while you drive | A guess: 4,800 rpm |
| Honda Amaze 1.2 petrol, 5-speed manual | Learned while you drive | A guess: 6,600 rpm |
| Honda Amaze 1.2 petrol, CVT | None: it shows CVT | A guess: 6,600 rpm |

- **Learned gears:** the app watches speed against RPM and sorts it into gears. Drive through
  the gears for a few minutes and the gear number appears. It's remembered per car.
- **Redlines marked "a guess"** are only a starting point. Use **−** and **+** under Redline
  to match your tachometer.
- If you have exact gear ratios and the final drive, they can go into `CarProfiles` in
  `Cars.kt`.

## Throttle and pedal

Many cars, including newer Mazdas, move the throttle valve themselves to hold the revs, so the
standard "throttle position" reading follows RPM, not your foot. The app asks the car for the
accelerator pedal reading instead (the standard readings for pedal position and relative
throttle), and uses the first one the car has. If the car has none of them, it takes the
throttle valve and rescales it so idle reads 0% and the widest it has opened reads 100%, and
that is only an estimate. **Settings → OBD2 adapter → Diagnostics** says which one is in use
("Pedal reading").

## Fuel, tires and economy

Standard OBD2 data doesn't include fuel level on a 2023 Mazda3, and tire pressures aren't
standard on any car. They need manufacturer-specific requests, and I couldn't find a verified
set for the 2019+ Mazda3. So those two show a dash for now. **Settings → OBD2 adapter → Fuel and tires → Ask the
car for fuel and tires** sends a few read-only requests used on other Mazdas and shows the raw
replies under Diagnostics. Compare them with the car's own screen to work out the decoding.

**Fuel economy** is estimated instead: the engine's air flow (MAF), divided by the air/fuel
ratio, gives fuel use. Coasting with the fuel cut off counts as zero. It's shown as L/100 km
or MPG, and as litres or gallons per hour when you're stopped. The trip total is in **Trips**.

- It's an estimate, a few percent off either way. Use it to compare drives.
- Petrol engines only (the Alcazar diesel is left out), and the car has to report air flow.

## Shift light and alerts

- **Shift light:** a thin strip along the top of every screen except Retro turns sand at 92% of
  the redline and flashes red at 98.5%. The redline is set per car in Settings.
- **Alerts:** a banner for a hot engine (above 108 °C / 226 °F), low battery (under 11.8 V, or
  12.5 V with the engine running), a flat tire (under 27 psi), low fuel when the car reports
  it, and going 5 mph (8 km/h) over the posted limit.
- Both are visual only, and both can be turned off in **Settings → Alerts and shift light**.

## Startup animation and sound

The app opens with a soft old-TV power-on: a glowing line swells until light fills the
screen and the name fades in. It plays on the phone, and in the car when Android Auto
connects. Tap to skip, or turn it off in Settings → Startup.

A sound plays with it: by default a recording of a Japanese Toyota ETC card reader switching
on, like the reader at a toll gate. Choose Off, **Reader**, Chime, Voice or **My file** in
**Settings → Startup**.

- **Reader** is "JDM Toyota ETC card reader turning on" by qopsinonstudios, from Freesound.
- The chime is a short rising sound I made for the app.
- The voice is your phone's own Japanese text-to-speech saying "ETC card inserted" after the
  chime. If none is installed you get just the chime.

## Updates

The app looks for a newer release on GitHub when it opens (at most every few hours, and you can turn
that off in **Settings → About and updates**). If there is one, a box offers **Update**, **Not Now** or
**Skip This Version**, with what's new. Update downloads it with a progress bar, checks it matches what
GitHub published, and then hands it to Android to install; an app can't install itself silently. A copy is
also saved in your Downloads folder.

**With Android Auto,** install it the way you did before, with UnknownAuto. When UnknownAuto is on the phone,
the button says **Open in UnknownAuto** and hands the file straight to it, so you only tap Install there
(Shizuku needs to be running). If it isn't on the phone, pick UnknownAuto when Android asks what to open
the file with, or use **Send to Another App**. Installing through Android's own
installer replaces the app fine, but Android Auto stops listing it until it's installed with UnknownAuto
again. **Check for updates** in the same place looks by hand.

## The map

**Look:** OpenStreetMap's standard map, turned dark. It needs mobile data and is credited on the
map. (CARTO's ready-made dark maps were tried and need an API key, so they're not used.)

**On the car,** the Map screen is the map on the left and what's playing on the right: the cover, the
song and artist, and the waveform. There are no gauges or driving numbers on it. **Search** is the first
button on the top row. When something is playing, the corner buttons that appear when you turn the knob
are search, previous, play/pause and next.

**Google Maps directions.** If you navigate with Google Maps on the phone, the box over the map shows its
next turn, how far away it is, and the distance left, minutes left and arrival time. That's read from the
words of Google Maps' own navigation notification (with the same notification access as the Music screen),
so it isn't a screen recording and needs no Google account or key, and the arrival time and minutes left
are Google's own figures, which include traffic. The roads on the map aren't coloured for traffic, and
Google doesn't publish what that notification looks like, so if a Google Maps update changes it the box
simply doesn't show. Turn it off in **Settings → Google Maps directions**.

**Google Maps itself on the car screen (experimental).** There's no way to put Google Maps' own map inside
this app, so the one trick left is copying the phone's screen. Under **Settings → Google Maps directions →
Google Maps on the car screen**, tap **Share Google Maps**. Android asks what to share (choose **A single app**
and Google Maps, not the whole screen, or your notifications would show on the car too), then opens Google
Maps. Pick the **Google Maps** screen on the car and it shows what's on the phone. Things to know:

- It's view-only. Taps on the car screen can't reach Google Maps, so search and change the route on the phone.
- Google Maps has to stay open on the phone, with the screen on. Android shows its own recording indicator and
  a notification with a Stop button while it runs. Nothing is saved or sent anywhere; the pictures only go to
  the car screen.
- Held upright, a phone's screen is a narrow strip on a wide car screen. Turn the phone sideways and the copy
  follows, filling the car screen.
- It stops when the car disconnects, when you tap Stop, or from the car's **Stop sharing** button.
- It uses more battery, and it's untested in a real car. Only set it up while parked, and keep your eyes on
  the road.

**On the phone**, tap **Where to?** on the Home tab and type an address.

**On the car screen**, show the Map screen and tap the magnifying glass over the map. Android
Auto opens its keyboard (only while you're parked) and a microphone, so you can type or say the
place. Pick a result and the route starts. The same screen has **End route**. The app only
looks the place up when you submit it, not on every letter, because the free address service
doesn't allow search-as-you-type.

**By voice through the Assistant**, "navigate to …" can hand a place to the app when it's
chosen as the navigation app. Whether your car and Assistant offer DriveSanity for that depends
on Android Auto, so treat it as a bonus.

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

Map data © OpenStreetMap contributors.

## Things to know

- Hills show up as a small amount of acceleration, because the motion sensor can't tell a
  slope from speeding up.
- Speed comes from the car (OBD2) when the adapter is connected, since it updates several
  times a second, and from GPS (once a second) when it isn't.
- Keep your eyes on the road. The car screen is made for quick glances.

## For developers

Every change goes through a pull request. When it's merged into `main`, GitHub Actions runs
the tests, builds the app, signs it and publishes it as a release. To publish a new version,
raise `appVersion` in `gradle.properties` before merging. Signing uses four repository
secrets: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` and
`ANDROID_KEY_PASSWORD`.

To build it yourself, open the project in Android Studio, or run `./gradlew assembleDebug`
with JDK 17 and the Android SDK. `./gradlew testDebugUnitTest` runs the tests.
`tools/lint.sh` runs the Kotlin style check (ktlint) and static analysis (detekt); `tools/lint.sh format` fixes
style. GitHub also runs Android lint and CodeQL on every change, and Dependabot opens pull requests for outdated
libraries. See `SECURITY.md` for reporting a problem.

| Folder or file | What's in it |
|---|---|
| `DriveMath.kt` | Calibration, braking levels and trip stats |
| `DriveEngine.kt` | Reads GPS and the motion sensor |
| `DashPainter.kt`, `ClusterPainter.kt` | Draw the dashboards for the phone and the car |
| `MainActivity.kt`, `ui/` | The phone app (Jetpack Compose) |
| `car/` | The Android Auto screen |
| `obd/` | The OBD2 Bluetooth connection |
| `map/`, `nav/` | Map tiles, address search, directions and speed limits |

The built-in demo drive comes from `tools/make_demo.py`; run it to rebuild `demo.dsr`. The tests
include one that plays the whole demo through the app (`DemoFlowTest`) and checks the car is shown as live, it moves, and the 0–100 time comes out.

The font is [Poppins](https://fonts.google.com/specimen/Poppins), used under the SIL Open Font
License (see `licenses/Poppins-OFL.txt`).
