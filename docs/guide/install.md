# Install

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
doesn't appear in the car. DriveSanity can fix that for itself: it installs itself again so Android
sees the Google Play mark. It needs a helper app called **Shizuku**, which you set up once. No other
installer app is needed.

**Set up once** (about five minutes, Android 11 or newer, needs Wi-Fi but not internet):

1. Install the app normally, as above, and get **Shizuku** from Google Play or its
   [releases page](https://github.com/RikkaApps/Shizuku/releases).
2. Turn on Developer options: Settings → About phone → tap **Build number** seven times.
3. Open Shizuku and, under **Start via Wireless debugging**, tap **Pairing**. Allow
   notifications.
4. Open Settings → Developer options → **Wireless debugging**, turn it on, then tap
   **Pair device with pairing code**. Leave that box open.
5. Pull down the notification from Shizuku, tap **Enter pairing code**, and type the six
   digits.
6. Back in Shizuku, tap **Start**. The screen should say **Shizuku is running**.

**Then in DriveSanity:**

1. On Home, tap **Enable for Android Auto**. The first time, Shizuku asks to let DriveSanity in: choose
   **Allow all the time**.
2. Android's installer opens. Tap **Update** (or **Install**).
3. Open Android Auto on the car screen. DriveSanity is in the app list twice: **DriveSanity** fills the screen,
   and **DriveSanity + Maps** keeps Google Maps running beside it (see [Car screens](screens.md)).

Want to stop needing Shizuku altogether? [Install options](install-options.md) compares the ways, such as a Google Play
internal testing track.

The installer step is adapted from [UnknownAuto](https://github.com/GitMag/UnknownAuto) (MIT), whose code
this app now includes, so you no longer need it.

### Updating

New versions are on the [Releases page](https://github.com/byjoelsamuel/DriveSanity/releases), and the app
offers them when it opens. If you use the car screen, tap **Install for Android Auto** in the update box. It
installs over the old one and keeps your settings. Otherwise download the new `DriveSanity.apk` and install it
the normal way.

After a phone restart, Shizuku has to be started again before you can install for Android Auto: turn
**Wireless debugging** back on and tap **Start** in Shizuku. No new code is needed.

### Phone settings that stop the app running

Open **Settings → Phone check**. It lists what the app needs (precise location, notifications,
Nearby devices for Bluetooth, and battery set to unrestricted), ticks what's fine, and has a
button to fix each thing that isn't. It also says whether the app was installed with the Play
mark that Android Auto wants. Phone makers add their own battery savers on top of Android's, so
the check shows steps for Samsung, OnePlus, Oppo, Realme, Xiaomi, Huawei and Vivo when it sees
one.

Below it, a **Car** section says how the car side is doing: whether Android Auto and Shizuku are ready
on the phone, when Android Auto last opened DriveSanity (and how many times), and the last error the car
screen hit. If a car screen ever fails to draw, it says so on the screen and carries on instead of
closing the app; the error shows here, with a **Clear** button. If the copy was installed without the
Play mark, Home also shows a warning with an **Enable for Android Auto** button. The ones that matter most:

- **Samsung:** Settings → Battery → Background usage limits → turn off "Put unused apps to
  sleep" and add DriveSanity to "Never sleeping apps".
- **OnePlus / Oppo / Realme:** Settings → Apps → DriveSanity → Battery usage → "Allow
  background activity", then lock the app in the recent apps view so it isn't cleared.

### If something goes wrong

- **"The installer did not start"** (a message on the phone): Shizuku isn't running. Open Shizuku, make sure it says
  **Shizuku is running** (turn on Wireless debugging and tap **Start** if not), then tap
  **Enable for Android Auto** again. If you haven't set Shizuku up yet, do the steps above.
- **Shizuku won't pair:** keep the pairing box open, stay on Wi-Fi, allow notifications for
  Shizuku, and set its battery use to unrestricted.
- **Installed fine, but not in the car:** first, Home must no longer show the "Android Auto can't see
  DriveSanity" warning. If it does, tap **Enable for Android Auto** (Shizuku has to be running). If it's gone, try these in
  order:

  1. In Android Auto's settings, tap **Version** about 10 times, open the three-dot menu →
     **Developer settings** and turn on **Unknown sources**. Google says this switch doesn't cover apps built like
     DriveSanity, so it may change nothing, but it does no harm.
  2. In Android Auto's settings, open **Customize launcher** and make sure DriveSanity is
     ticked.
  3. Force stop Android Auto (phone Settings → Apps), then reconnect to the car.
  4. Update Android Auto and Google Play services.
  5. Open DriveSanity once on the phone and allow location.
- **Phone says it can't install over the old version:** the old one was installed a different
  way. Uninstall DriveSanity and install it again.
