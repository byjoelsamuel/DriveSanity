# Trips and recordings

Every recording is a spreadsheet (CSV) with a row **every five seconds**, plus an extra row
(never more than one a second) the moment something happens: speed changes by 10 km/h, you turn
15 degrees, or you pull 0.35 g. Each row also carries the hardest braking, acceleration and
cornering and the highest revs since the last row, so a hard stop between two rows isn't lost.
That's about 100 KB an hour, instead of several MB at ten rows a second.

Tap a recording in **Trips** to see its distance, time, top and average speed, peaks, the path
drawn on a plain map and coloured by speed, speed and revs against time with a scrubber you drag
along the drive. Older recordings still open.

