# Installing without Shizuku: the options

Today the car screen needs the [Shizuku steps](install.md): DriveSanity reinstalls itself so Android records Google Play
as its installer, because Android Auto only lists apps from a trusted source. This page compares the ways to stop
needing that. Nothing here has been set up; it's a write-up for deciding.

**Short version:** a Google Play **internal testing** track is the one option that removes Shizuku and the reinstall
for good. It costs a one-time USD 25 developer registration, an identity check, and a separate "Play" build of the
app. The other options either still need a computer or don't work for this kind of app.

## Why Android Auto's own "Unknown sources" switch doesn't solve it

Android Auto has a developer setting, **Unknown sources**, for sideloaded apps. Google's
[testing page](https://developer.android.com/training/cars/testing) says it "applies to media, messaging
notifications, and parked apps but doesn't apply to apps built using the Android for Cars App Library". DriveSanity's
car side is built with that library (`androidx.car.app`), so the switch doesn't help it. The troubleshooting list in
[Install](install.md) now says so.

## The options

| Option | One-time cost | Each update | Removes Shizuku? |
|---|---|---|---|
| **Play internal testing** | USD 25, identity check, Play Console set-up, privacy policy, a Play build | Upload to Play Console; phones update from the Play Store | **Yes** |
| **Play internal app sharing** | Same Play Console account | Upload, then open a new link on the phone each time | Yes, but every update is a manual link |
| **Install from a computer** (`adb install -i com.android.vending`) | A computer with platform-tools, USB or wireless debugging | Run the command again from the computer | Yes, but needs a computer each time |
| **Keep Shizuku** (today) | Five minutes of set-up | Start Shizuku after a phone restart, then **Install for Android Auto** | No |
| **Play closed, open or production tracks** | Same as internal testing, plus Google's car app review | Upload; Play Store updates | Yes, if the review passes (see below) |

## Play internal testing, in detail

Google's [distribution page](https://developer.android.com/training/cars/distribute) lists the car app review per
track: internal app sharing and internal testing get **no** review, closed testing gets a non-blocking one (you're told
about problems but it's still released), and open testing and production are **blocked** until it passes. So internal
testing is the track that works without Google judging whether DriveSanity fits Android Auto's rules.

**Steps** (none of these done):

1. Register a Google Play developer account (USD 25, once) and complete the identity check.
2. Create the app in Play Console with the same package name, `io.github.byjoelsamuel.drivesanity`.
3. Fill in the store listing basics, the data safety form (location, Bluetooth, notification access) and a privacy
   policy page. The policy could be a page in this repo saying what the app stores: everything stays on the phone, and
   it contacts OpenStreetMap services, Open-Meteo and lrclib.net.
4. Add a **play** build of the app that leaves out the Shizuku installer (`install/`), the in-app updater (`update/`)
   and the `REQUEST_INSTALL_PACKAGES` permission. Play restricts that permission, and Play updates the app itself, so
   neither belongs in a Play build. The GitHub build keeps them.
5. Let CI build an app bundle (`.aab`) for the play build and upload it, by hand at first. Automating the upload needs a
   Play service account key stored as a GitHub secret, never in the repo.
6. Add your own Google account (and anyone else's) as an internal tester, open the opt-in link on the phone, and install
   from the Play Store.

**What changes for you:**

- No Shizuku, no Wireless debugging after a restart, no **Enable for Android Auto** button. Updates arrive through the
  Play Store.
- Play signs the app with Google's key (Play App Signing), so it can't install over the GitHub copy. Uninstall the GitHub
  copy once before installing from Play. Its trips and settings go with it, so share any trips you want to keep first.
- Releases would go out in two places: GitHub for the APK and Play for the testers. The release notes can be the same.

**Open questions to check before paying:**

- The tester limit and how fast a new upload reaches testers. Google's Play help page on internal testing couldn't be
  fetched from here.
- Whether Play's general policies (not the car review) object to a notification listener used to read Google Maps'
  directions and the music app. The data safety form has to explain it either way.

## Why not the review tracks

DriveSanity declares the **navigation** car category so it can draw its own screens, and the
[navigation rules](https://developer.android.com/training/cars/apps/navigation) say navigation templates are for
navigation apps, which draw "only map content" on the surface, with directions in the template's own fields. Gauges,
Clock and OBD2 are not map content, so the car app review for closed, open or production tracks would likely flag
them. Internal testing avoids that review, which is why it's the recommendation and the others aren't.

## Recommendation

1. Keep Shizuku as the documented way for now. It works and costs nothing.
2. If the reinstall after every update gets tiresome, set up **Play internal testing** with a separate play build, as
   above. Budget an evening for the Play Console forms and the build change, plus USD 25.
3. Don't aim for the public Play Store: the car screens don't fit the navigation category's rules, and as far as
   Google's pages say, navigation is the only category that lets an app draw its own screen.
