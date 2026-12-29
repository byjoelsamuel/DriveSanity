# For developers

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
| `DashPainter.kt`, the other `…Painter.kt` files | Draw the dashboards for the phone and the car |
| `CarKit.kt`, `DashKit.kt`, `Readings.kt` | What they share: the layout for each shape of display, the big speed, a reading with its bar, the song and the next turn, and when a reading is a warning |
| `MainActivity.kt`, `ui/` | The phone app (Jetpack Compose) |
| `car/` | The Android Auto screen |
| `obd/` | The OBD2 Bluetooth connection |
| `map/`, `nav/` | Map tiles, zoom, address search, directions, saved places and speed limits; `GoogleNav`, `GoogleHandoff` and `SharedPlace` take over a route from Google Maps |

The built-in demo drive comes from `tools/make_demo.py`; run it to rebuild `demo.dsr`. The tests
include one that plays the whole demo through the app (`DemoFlowTest`) and checks the car is shown as live, it moves, and the 0–100 time comes out.

The font is [Chakra Petch](https://fonts.google.com/specimen/Chakra+Petch), used under the SIL Open Font
License (see `licenses/ChakraPetch-OFL.txt`). The footage on the Midnight screen is under the Free Art License (see
`licenses/Midnight-footage.txt`).
