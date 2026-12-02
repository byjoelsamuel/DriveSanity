// A tiny service that Shizuku starts in a shell-user process (the identity adb has), so the Android
// package installer can be launched in a way that keeps the Google Play mark. Ported from UnknownAuto (MIT).
package io.github.byjoelsamuel.drivesanity.install;

import android.content.Intent;

interface IShellService {
    // Shizuku convention: destroy() must use this transaction id so unbind can stop it.
    void destroy() = 16777114;
    // Run a command as the shell user; returns its output, with "[exit N]" added when it fails, or null.
    String run(in String[] cmd) = 1;
    // Start an activity as the shell user with the caller's activity as its result target.
    // Returns "ok", or the reason it was not started.
    String startForResult(in Intent intent, IBinder resultTo, int requestCode) = 2;
}
