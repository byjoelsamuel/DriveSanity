# Trips and recordings

## Recording on its own

Drives record without pressing anything, as long as the app is running (open, in the background, or on the car
screen). A recording starts when:

- Android Auto opens DriveSanity,
- the OBD2 adapter sees the engine start, or
- the car has gone faster than walking pace (about 12 km/h) for 20 seconds.

It stops a minute after the engine goes off, or once the car has stood still for 4 minutes (10 minutes if the engine is
still running, since that's more likely a queue than a car park). A recording that never got past 200 m is thrown
away, since that was the car being started and moved, not a drive.

The **Record** button still works the same: it starts a recording, or stops the one running. Stop one by hand and the
app won't start another until the car has been parked for a few minutes. Turn the whole thing off in **Settings →
Recording and fuel price**.

## What each drive shows

Each drive gets a summary saved next to it: start and end time, distance, driving time, top speed, and how many hard
brakes, launches and turns it had. With the adapter connected it also has the fuel used and the average economy, both
estimated from the air flow reading. Enter your fuel price in **Settings → Recording and fuel price** and each drive
also shows what it cost. Recordings made before this version get a summary worked out from their rows, without fuel.

The **Trips** tab adds the drives up for this week and this month: distance, driving time, fuel and cost. **Share Your Month** under the totals makes a picture of the month for Instagram; see [Sharing](sharing.md).

## The recording file

Every recording is a spreadsheet (CSV) with a row **every five seconds**, plus an extra row
(never more than one a second) the moment something happens: speed changes by 10 km/h, you turn
15 degrees, or you pull 0.35 g. Each row also carries the hardest braking, acceleration and
cornering and the highest revs since the last row, so a hard stop between two rows isn't lost.
That's about 100 KB an hour, instead of several MB at ten rows a second.

Each drive in **Trips** is a card with its numbers and the shape of the road it took. Tap one for the path on the map,
green where you were slow and red where you were fast, its distance, time, top and average speed and peaks, and speed
and revs against time. Drag along the graph to move the dot on the map. The newest 15 are listed first, with **Show Older Drives** under
them. A drive joins the list when its recording ends. Older recordings still open.

