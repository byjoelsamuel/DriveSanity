# Car health over time

With the OBD2 adapter connected, the app keeps an eye on a few things across drives and tells you in plain words when
one needs attention. Everything stays on the phone. Nothing here has been checked against a real Mazda yet.

## Battery

**Settings → Battery and read-only → Battery history** shows three voltages for each drive:

- **Parked**: with the engine off, before starting. Only counted once the engine has been off for half an hour or
  more, because a battery reads high for a while after driving.
- **Starting**: the lowest voltage while the engine turned over.
- **Driving**: the typical voltage once the engine has run for a minute.

The app reads the adapter's own voltage, which is usually a little under the battery's, about once a second while the
engine is off. That doesn't wake the car. A very short dip while starting can still fall between two readings.

The limits are general rules of thumb for a 12-volt battery, not Mazda's own figures:

| Reading | Fine | Worth watching | Worth acting on |
| --- | --- | --- | --- |
| Parked | 12.4 V or more | 12.2 to 12.4 V | under 12.2 V |
| Starting | 10.0 V or more | 9.6 to 10.0 V | under 9.6 V |
| Driving | 13.0 to 15.0 V | 12.6 to 13.0 V | under 12.6 V or over 15 V |

Many recent cars, Mazdas included, ease off the charging at times to save fuel, so one drive at 12.8 V is no worry.
You get a phone notification when a drive lands in the last column.

## Fault codes

The app reads the stored, pending and permanent fault codes once at the start of each drive, and whenever you press
**Read Codes**. It only reads them: clearing codes is blocked inside the app. **Settings → Fault codes → Seen before**
lists every code the app has read, with the date it first and last showed up. A code the app has never seen before
sends a phone notification.

## Fuel trim

Fuel trim is how much the engine computer adds or takes away from its base fuel to keep the mixture right. The app
reads the short- and long-term trims every 10 seconds with the engine warm and keeps each drive's average.
**Settings → Fault codes → Fuel trim** says what the last drive's number means and whether the last three drives have
moved away from the ones before. Within 10% either way is normal. Positive means the engine is adding fuel (it's seeing
more air than expected, often a small air leak or a dirty air flow sensor); negative means it's taking fuel away. Around
25% the car usually sets a fault code of its own.

## Maintenance

**Settings → Maintenance** reminds you about oil changes and tire rotations by distance and by time. Type the odometer
in once; the app adds the distance it measures by GPS while it's running. That misses drives made without the app, so
correct it now and then. On cars that report their own odometer (standard reading A6), the app uses that instead.

Press **Done Today** after each service and the app counts from there. The starting intervals (12,000 km, and 12 months
for oil) are common ones, not Mazda's schedule: check your owner's manual and set your own. A phone notification comes
when a service is within 500 km or two weeks, and again once it's overdue.
