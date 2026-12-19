# OBD2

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

The fault codes are on the OBD2 screen and in **Settings → Fault codes**. They are read once at the start of each drive, and whenever you press **Read codes** (the first button on the OBD2 screen's top row, or the button in Settings). The screen clears them again when you leave it, but every code the app has seen stays in **Settings → Fault codes → Seen before**. See [Car health](car-health.md).

**Read-only.** The app only asks the car questions. Anything that could change something (clearing
fault codes, writing a setting, starting a test, diagnostic sessions, security requests) is blocked
inside the app before it reaches the adapter, and there's a test for that. The extra
manufacturer-specific reads used to look for fuel level and tire pressure are still only reads, and
they're **off until you turn them on** in Settings.

**Mazda-specific readings.** With **Manufacturer-specific reads** on, the app also asks once, each time it connects,
for two temperatures the standard data doesn't carry: transmission fluid (address 7E1, request 22 1E1C) and engine oil
(7E0, 22 1310). These come from what owners of other Mazdas and Ford-built gearboxes have reported, and **neither is
confirmed on a 2023 Mazda3**. Only the ones your car answers with a believable temperature are read again (every
10 seconds); they show on the OBD2 screen's live data, and a working oil reading also fills the oil gauge if the car
doesn't send the standard one. **Settings → OBD2 adapter → Mazda-specific readings** and the car report show what each
request got back, raw bytes included when the reply didn't make sense. Check the numbers against something you trust
before relying on them.

**Letting the car sleep.** A car that's being asked questions can't go to sleep, which drains the
battery and can stop a dashcam from going into parking mode. So once the engine has been off for a
little while (20 seconds if the car stops answering, two minutes if it's on but not running), the
app stops asking and only reads the adapter's own voltage, which doesn't touch the car. It wakes
when you open the app, the car connects to Android Auto, you drive off, or the voltage shows the
engine running. If the car isn't answering when the app connects, it waits longer between tries,
up to two minutes, instead of asking every few seconds. It's on by default; **Settings → Battery and read-only,
and the car's battery** turns it off. If the car sits for days, unplug the adapter anyway: cheap
adapters keep drawing a little current.

