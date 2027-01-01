# The screens

The phone app has three tabs: **Home**, **Trips** (your recordings) and **Settings**. Settings is a list of
grouped pages like a phone's own settings app, ordered by how often you'd open them: **Everyday** (car screens,
colours, units, alerts, recording and fuel price), **Setting up** (Android Auto, the OBD2 adapter, your
car, the phone check), **Car health** (fault codes, maintenance, battery), then **Extras** (startup, music, demo,
storage, calibration) and **About and updates**. That's 15 rows; see [Extras](extras.md) for what moved and why. What you tap on a page shows at once, but nothing takes effect until you press **Apply** on the bar at the bottom and confirm; **Discard** drops it, each page has **Reset to Default**, and **Reset all settings** at the foot of the list puts everything back. **Extras → Storage and data** shows what trips, raw recordings and the map cache take up, and clears them. **Home** is the main screen. Until it's all done (or you tap **Hide**), it opens with a **Getting started** card:
set the app up for Android Auto and connect an OBD2 adapter if you have one. Each step
has its own button and ticks itself off when it's done, and **Try a Demo Drive** runs the app with no car. Under
that it shows the screen the car is showing, live; tap **Screen** under it to pick another (the car's Screens button does the same). Above it, one strip shows the GPS, the OBD2 adapter and where the g-force figure comes from (car speed, GPS, or the phone); press a part that needs doing. Under the car screen: speed and gear, anything the car is warning about, "Where to?", the engine readings, this trip, your last drive, braking and g-force, and at the bottom, under Extras, the **0–60 timer** (tap **Open the Timer**). The record button sits at the foot of the screen.

The phone app follows Apple's Human Interface Guidelines, in the app's own colours: each tab opens on a large title that shrinks into a thin bar as you scroll, settings and stats sit in grouped lists with values on the right, the tab bar marks the open tab in the tint colour, and anything that is simply on or off is a switch.

The car shows one of ten dashboards. Pick it in Settings → Car screens, or in the car's list of screens. Both list
Gauges, Cluster, Midnight, 80s Digital, Map, Clock and OBD2 first, then the extras: Music, Retro and 0–60. The car's
list leaves out 0–60, which is set up on the phone: pick 0–60 on the phone and the car lists it while it's showing. A car only shows
a set number of rows, often six, so when they don't all fit the car's list has a **More** button at the top for the rest.

**In the car.** Android Auto's app list has one entry, **DriveSanity**, and it fills the whole display. A Screens button
at the top opens the list of screens. It has to register as a navigation app to get the whole display, and Android Auto
runs one navigation app at a time, so opening it ends a route in Google Maps, and starting a route there takes the
screen back. DriveSanity then carries on to the same place with a route of its own; see [Map](map.md). (Versions up to 1.1 had a second entry, DriveSanity + Maps. It was removed in 1.2.0.)

**The top buttons.** Every car screen has a red dot to start recording (a red square while it records). Some
screens add one more in front: a pin for **Where to?** on Map, a lyrics button on Music, **Read codes** on OBD2 Diagnostics, and **Clear run** or **Start 3-2-1** on 0–60. They are icons
where an icon is clear, because Android Auto draws an app's top buttons itself and an icon gets a small round
button instead of a wide pill. Calibrate is on the phone only (Settings → Extras → Calibration) and optional: it sets up the
phone's own motion sensor, which is only used when neither the car's speed nor GPS is coming in.

**Colours**: **Settings → Colours** has two parts, with a preview.

- **Car screen lights** (the rev bar, the gauge bars and the highlights): seven presets (Classic green, GR86 orange,
  Ice blue, Track red, White, Violet and Neon pink), or **Your own colour**, mixed with three sliders for the colour, how
  strong it is and how bright. The Home tab has the same picker under the car preview.
- **This app**: the buttons, switches and highlights on the phone. Quiet blue, the same colour as the car screens, or a
  colour of your own.

A colour too dark to read on the near-black background is lightened a little. Warnings stay amber and red whatever you
pick. Retro and 80s Digital keep their own colours.

**Layout**: every screen keeps one margin from the edge and one gap between parts, no caption is smaller than a set size,
and colour only marks state: your lights, amber and red. What a screen shows depends on the shape of the space it gets,
the way Android Auto and CarPlay arrange their own:

| Shape | Typical display | What changes |
|---|---|---|
| Ultra-wide | 1920 × 720, 1280 × 480 | Three columns, with six readings on Gauges |
| Ordinary | 800 × 480, 1280 × 720 | Two columns, with three readings |
| Split screen | Beside Android Auto's own cards | The speed, the revs and two readings, in larger type |
| Upright | 720 × 1280 | One column |

Where there isn't room for every reading, one that's out of range always gets a place. A reading your car doesn't report
gives its place to the next one.

**While you're navigating or playing music.** Gauges, Cluster and Map make room for what's going on: the next turn first,
then the song (its cover, title, artist and how far through it is), then the ordinary readings. It follows
the music app, so it changes when the song does. On Gauges and Cluster the song goes away when you pause it; on Map it
stays, with a pause mark on the cover. In a split screen it isn't shown, because Android Auto has its own card for it there. On cars that pass
touches on to apps, a tap on the song opens the Music screen. **Settings → Car screens → Song on the driving screens**
turns it off. The song needs notification access, like the Music screen.

None of these layouts have been seen in a car yet. They were checked in tests and as pictures at the usual display sizes.

**Gauges**: plain and flat, with nothing on it that isn't a reading. One bar of upright ticks shows the revs across the
top, in your colour, turning red over the last stretch before the redline; the highest recent revs stay lit for a moment.
Under it are a very large speed and the gear, with the unit, the posted limit when it's known and the speed in the other
unit in small type below. The readings are in columns split by thin lines: oil, water and fuel on an ordinary display, with
intake air, battery and economy added on an ultra-wide one. The strip along the bottom shows the throttle, plus the
engine load on a wide display, until there's a turn or a song to show. The top-right corner only says something when it
needs to: no GPS, no OBD2 adapter, or recording. Everything on it comes from the car and the GPS speed, nothing from the
phone's motion sensor.

![The Gauges screen, with sample data](../car-screen.png)

While the engine is still cold (coolant under 70 °C, or oil under 60 °C when the car reports oil), that reading's name says **COLD** and it turns sand. Go easy on the revs until it changes.

**Cluster** (experimental): the revs climb both sides of the speed at once and close over the top of it. The red part is in
the middle of the top, so the gap between the two sides is how far you are from the redline. The speed is in the middle
with the gear under it. The columns of readings come from the first digital Gauges screen (0.8), the lights over the top
from the old Sport screen (0.9), and the tick bars from 0.27. The panel at the side is new. It shows your next
turn or the song, and otherwise the last 20 seconds of driving: the throttle as ticks, with your speed as a line over them.
It may change or go, depending on how it works out on the road.

![The Cluster screen, with sample data](../cluster-screen.png)

**Midnight**: ten seconds of night driving, on a loop, across the whole screen. The footage was recorded in
[TORCS](https://torcs.sourceforge.net), an open-source racing game, and changed from day to night for this app. It moves
faster as your car does and stops when you stop. The readings are along the bottom: oil, water, intake air and volts on
the left, the gear and a large speed on the right, and the revs as a row of ticks under them in your colour. At the
redline the whole row flashes red. The track and the car in the footage are other people's work under the Free Art
License; `licenses/Midnight-footage.txt` names them. Some places don't allow moving pictures where the driver can see
them, so check your local rules before using this one on the road.

**80s Digital**: round dials lit magenta from behind, with red needles. The two large ones are speed and revs. The first
2,000 rpm are squeezed together, which leaves more room for the revs you drive at, and the rim flashes red at the
redline. The gear is in the speed dial, above an LCD with the trip distance. A second LCD, in the rev dial, shows the
exact speed. Three small dials with white needles show water, oil and intake temperature, and two wedges with green marks
show fuel and battery volts. A reading that's too high or too low turns red and blinks. Scales follow your units.

The dials are drawn for this app and carry no car or game maker's name.

**Clock**: the oil, intake and outside temperatures in a slim strip across the top, each a number and a bar of
ticks. Oil and outside temperature come from the car only if it reports them (standard OBD2 readings 5C and 46);
otherwise they show a dash. Under the strip, the clock is on the left and the weather where you are on the right
(stacked on a tall screen).

The clock shows the date in small capitals and the time large in the thin weight of Chakra Petch, as 08:05 or
8:05 PM depending on how the phone is set. A row of twelve ticks under it fills through the minute.

The cards are tinted glass over a background coloured by the weather, as two soft pools of colour. One is for
how warm it is: blue-grey when it's freezing, muted green around 15 °C, dusty sand from 30 °C. The other is for
the sky: the same colour when it's clear, greyer as the cloud thickens, slate for rain, pale for snow and
violet-grey for a storm. Without a forecast, the car's outside temperature sets the colour.

The weather card works like a roadside flip billboard: its upright slats turn, one just after the next, to
change the picture every 12 seconds. It shows three pictures in turn: the weather now (temperature, sky,
today's high and low), the hours ahead (their temperatures as a dotted hill, then a column per hour with the
hour, the sky and the temperature), and today in large type. The shading is dithered into dots in a 4 × 4
pattern, so it looks printed, while the text on top stays sharp. The sky is a 16 × 16 pixel picture rather
than a word, so the hour columns stay apart however narrow the screen is. Until the first forecast arrives,
the card doesn't flip and says it's loading.

The weather is from [Open-Meteo](https://open-meteo.com), which needs no account: the app
sends your position rounded to two decimal places (about 1 km) at most every half hour while the Clock
screen is showing, and shows "Needs an internet connection" when it can't reach it.

**Map**: laid out like the map view of a digital cockpit (Audi's and VW's put the map between the
instruments). The map fills the screen with your car in the middle and the road ahead above it. In the
bottom-left corner: the revs as a number over a bar of leaning ticks, and the gear. In the bottom-right:
the speed, with the posted limit when it's known. Between them, a bar with what's playing: the
cover, title, artist and how far through it is. With nothing loaded there's no bar, and it says so if the app hasn't been
given notification access. The next turn shows as a card on the right when you've set a destination in the app. Tick bars instead of round dials, in your colour. While something is playing, previous, play/pause and next appear at the corner when you turn the knob.
In a split screen only the next turn and the speed are left.

**By day** the map turns light and its corners stay dark. It follows the day and night setting in Android Auto, which most
cars switch with the headlights. **Settings → Car screens → Light map by day** keeps it dark all the time.


**0–60**: one big thing at a time, with room around it. It says **READY** when the car is stopped,
then the clock runs on its own from the moment the car moves off, and when you're done it shows your
time to 60 mph and to 100 km/h. A row of thin ticks fills towards 60 mph (or 100 km/h) as the speed
climbs. The **countdown is optional** (a switch on the phone's **0–60** tab turns it on): with it on, the
first car button becomes **Start 3-2-1**, and the screen counts 3, 2, 1 and GO. Moving off before the
GO is flagged **TOO EARLY**. The clock always starts when the car moves, never from the countdown.
With the countdown off, that first button just clears the last run.

![The 0–60 screen, with sample data](../launch-screen.png)

**Music**: only what's playing. The whole screen takes the colours of the album cover as a soft blur, darkened just enough
to read white words on. The cover is on the left. On the right are the song and artist, previous, play/pause and next, and
a thick bar with the time so far and the time left. The top right has the lyrics button and the music app's icon. A name too
long to fit slides sideways so you can read all of it. It reads whatever the phone is playing, so YouTube Music,
Spotify or a podcast app all work.

**Lyrics.** Tap the lyrics button (lines and a note) on the picture, press the same one in Android Auto's top row, or turn on **Settings → Extras → Music →
Lyrics on the Music screen**. The words take the place of the buttons, and the song's short title goes under the cover in small type (no
"(feat. …)" or "Remaster"). They run three lines at a time: the line being sung in full white
and a little bigger, the previous and next lines smaller and faded. A long line wraps onto up to three rows (after
that it ends in "…"), and the lines around it move out of its way. When the song moves on, the lines glide up and
the next one grows into place on spring physics (the model React Spring uses: tension 170, friction 26), so the
movement builds up and settles with no bounce, drawn at 60 frames a second while lyrics show; a seek or a new song
jumps straight to the right line. Gaps in the singing show as ♪. Pressing it again puts the usual screen back. The lyrics come from
[LRCLIB](https://lrclib.net), an open database that needs no account: with lyrics on, the app sends each
song's title, artist, album and length there once. Songs it has no timed lyrics for say "No timed lyrics for
this song", and without internet it says so.

**The buttons.** The ones on the picture work by touch, on cars that pass touches on to apps (this hasn't been tried in a
car yet). A knob can't reach them, so Android Auto's own previous, play/pause and next still appear at the corner when
you turn the knob or touch the screen, and go away again.

![The Music screen, with a stand-in song](../music-screen.png)

To read what's playing, Android needs you to allow DriveSanity under **notification access**
(Settings → Extras → Music → Allow notification access). That's how any app is allowed to see another app's
playback. For music the app only looks at what's playing. The one notification it reads is Google Maps' directions,
to carry on its route (see [Map](map.md)); that's switched off in Settings → Extras → Google Maps.

**Retro**: everything in Saab green, after early-2000s dashboards.

![The retro screen, with sample data](../retro-screen.png)

Its side panel shows one of two things; pick in Settings → Car screens, under the Retro choice:

- **G-force** (the default): a round scope of the car's g-force, with a short trail.
- **Road**: a small dot-matrix screen. Your car is an arrow at the bottom and the road runs up
  from it. If this app is guiding you, that's the route itself, to scale, about 450 m ahead and
  turned the way you're facing. Without a route, it's the road
  straight ahead with its centre marks sliding past. A line over it gives the next turn or your
  heading, and an inverted CURRENT SPEED bar under it has your speed in km/h and mph.

**OBD2**: the check-engine lamp, fault codes, live engine readings and facts about the car.
For parked moments.

![The OBD2 screen, with sample data](../obd-screen.png)

Speed counts up and down smoothly, with digits that roll like an odometer. The map screen
also shows the speed limit.

*The map picture was made where the map server can't be reached, so its streets are a
stand-in. In the app the map is the real OpenStreetMap.*

The bars are rows of thin, close-set ticks, like the bars on an old LED tachometer, and the one
a reading is partway through fades in so they fill smoothly. Everything is set in Chakra Petch.

Everything glides: bars and numbers ease to their new values between readings instead of
jumping, and the car screen redraws about 30 times a second.

