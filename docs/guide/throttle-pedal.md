# Throttle and pedal

Many cars, including newer Mazdas, move the throttle valve themselves to hold the revs, so the
standard "throttle position" reading follows RPM, not your foot. The app asks the car for the
accelerator pedal reading instead (the standard readings for pedal position and relative
throttle), and uses the first one the car has. If the car has none of them, it takes the
throttle valve and rescales it so idle reads 0% and the widest it has opened reads 100%, and
that is only an estimate. **Settings → OBD2 adapter → Diagnostics** says which one is in use
("Pedal reading").

