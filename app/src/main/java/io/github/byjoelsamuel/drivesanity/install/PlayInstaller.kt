package io.github.byjoelsamuel.drivesanity.install

import android.app.Activity
import android.content.ComponentName
import android.content.ContextWrapper
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import androidx.core.content.FileProvider
import io.github.byjoelsamuel.drivesanity.BuildConfig
import io.github.byjoelsamuel.drivesanity.PhoneCheck
import rikka.shizuku.Shizuku
import java.io.File

/**
 * Installs an APK so Android Auto will list the app, with no other app in between. Android Auto only
 * accepts an app that Android records as installed by Google Play, and the ordinary installer drops that
 * record. Shizuku (a helper app you start once) lets us start the system installer as the shell user, and
 * the shell may name Google Play as the source.
 *
 * Ported from UnknownAuto (MIT, (c) 2026 GitMag, see licenses/UnknownAuto-MIT.txt), reduced to one job:
 * install one APK, the app's own copy or a downloaded update.
 */
object PlayInstaller {
    enum class State { MISSING, STOPPED, NEEDS_PERMISSION, READY }

    const val SHIZUKU = "moe.shizuku.privileged.api"
    private const val VENDING = "com.android.vending"
    private const val GOOGLE_INSTALLER = "com.google.android.packageinstaller"
    private const val AOSP_INSTALLER = "com.android.packageinstaller"
    private const val APK_TYPE = "application/vnd.android.package-archive"
    private const val REQ_PERMISSION = 7301
    private const val REQ_INSTALL = 7302
    private val ui = Handler(Looper.getMainLooper())

    /** How far along Shizuku is: not installed, not started, not yet allowed for this app, or ready. */
    fun state(ctx: Context): State = when {
        PhoneCheck.versionOf(ctx, SHIZUKU) == null -> State.MISSING
        !alive() -> State.STOPPED
        runCatching { Shizuku.checkSelfPermission() }.getOrDefault(PackageManager.PERMISSION_DENIED) !=
            PackageManager.PERMISSION_GRANTED -> State.NEEDS_PERMISSION
        else -> State.READY
    }

    private fun alive() = runCatching { Shizuku.pingBinder() && !Shizuku.isPreV11() }.getOrDefault(false)

    /** Shows Shizuku's "allow DriveSanity?" prompt. [then] runs when the answer is yes. */
    fun requestPermission(then: () -> Unit) {
        val listener = object : Shizuku.OnRequestPermissionResultListener {
            override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                if (requestCode != REQ_PERMISSION) return
                Shizuku.removeRequestPermissionResultListener(this)
                if (grantResult == PackageManager.PERMISSION_GRANTED) then()
            }
        }
        Shizuku.addRequestPermissionResultListener(listener)
        Shizuku.requestPermission(REQ_PERMISSION)
    }

    /**
     * What the buttons call: gets Shizuku's permission if it's missing, then installs [apk], or the running copy
     * when [apk] is null. [say] gets anything the person has to act on.
     */
    fun start(ctx: Context, apk: File? = null, say: (String) -> Unit) {
        val a = generateSequence(ctx) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()
            ?: return say("Open DriveSanity first.")
        fun go() = if (apk == null) installSelf(a) { it?.let(say) } else install(a, apk) { it?.let(say) }
        when (state(a)) {
            State.READY -> go()
            State.NEEDS_PERMISSION -> requestPermission(::go)
            State.STOPPED -> say("Open Shizuku and tap Start. Wireless debugging has to be on.")
            State.MISSING -> PhoneCheck.fix(a, PhoneCheck.Fix.GET_SHIZUKU)
        }
    }

    /** Reinstalls the copy that is running, with the Play mark. Same version, same key, settings kept. */
    fun installSelf(activity: Activity, done: (String?) -> Unit) {
        val copy = File(activity.filesDir, "updates").apply { mkdirs() }.resolve("DriveSanity.apk")
        runCatching { File(activity.applicationInfo.sourceDir).copyTo(copy, overwrite = true) }
            .onFailure { return done("Couldn't copy the app to install it again: ${it.message}") }
        install(activity, copy, done)
    }

    /** Starts Android's installer for [apk] as the shell. [done] gets null once it is open, or what went wrong. */
    fun install(activity: Activity, apk: File, done: (String?) -> Unit) {
        if (state(activity) != State.READY) return done("Shizuku is not ready.")
        // Android 14 and older ask the installer's caller for "Install unknown apps"; 15 and newer do not.
        val asResult = Build.VERSION.SDK_INT <= 34
        if (asResult && !activity.packageManager.canRequestPackageInstalls()) {
            activity.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}")),
            )
            return done("Allow \"Install unknown apps\" for DriveSanity, then try again.")
        }
        val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.files", apk)
        val target = systemInstaller(activity, uri) ?: return done("This phone has no system package installer.")
        // The shell cannot grant the file to the installer itself, so the app does.
        for (p in setOf(GOOGLE_INSTALLER, AOSP_INSTALLER, VENDING, target.packageName)) {
            runCatching { activity.grantUriPermission(p, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        val intent = Intent(Intent.ACTION_INSTALL_PACKAGE).setComponent(target).setDataAndType(uri, APK_TYPE)
            .putExtra("android.intent.extra.INSTALLER_PACKAGE_NAME", VENDING)
            .putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
            .putExtra("android.intent.extra.INSTALL_REASON", 1)
            .putExtra(Intent.EXTRA_REFERRER_NAME, "android-app://$VENDING")
            .putExtra(Intent.EXTRA_RETURN_RESULT, true)
        if (asResult) {
            val token = activity.window.attributes.token
            withShell(activity, done) { it.startForResult(intent, token, REQ_INSTALL) }
        } else {
            val cmd = arrayOf(
                "/system/bin/am", "start", "-n", target.flattenToString(),
                "-a", "android.intent.action.INSTALL_PACKAGE", "-d", uri.toString(), "-t", APK_TYPE,
                "--es", "android.intent.extra.INSTALLER_PACKAGE_NAME", VENDING,
                "--ez", "android.intent.extra.NOT_UNKNOWN_SOURCE", "true",
                "--ei", "android.intent.extra.INSTALL_REASON", "1",
                "--es", "android.intent.extra.REFERRER_NAME", "android-app://$VENDING",
            )
            withShell(activity, done) { s -> s.run(cmd)?.let { if ("Error" in it || "[exit " in it) it else "ok" } }
        }
    }

    /** The system's own installer, Google's first. A third-party installer app would drop the Play mark. */
    private fun systemInstaller(ctx: Context, uri: Uri): ComponentName? {
        val probe = Intent(Intent.ACTION_INSTALL_PACKAGE).setDataAndType(uri, APK_TYPE)
        val order = listOf(GOOGLE_INSTALLER, AOSP_INSTALLER)
        return runCatching {
            ctx.packageManager.queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY)
        }.getOrNull().orEmpty()
            .filter { it.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0 }
            .minByOrNull { order.indexOf(it.activityInfo.packageName).let { i -> if (i < 0) order.size else i } }
            ?.let { ComponentName(it.activityInfo.packageName, it.activityInfo.name) }
    }

    /** Binds the shell service, makes one call, then lets it go. [done] gets null when the call said "ok". */
    private fun withShell(ctx: Context, done: (String?) -> Unit, call: (IShellService) -> String?) {
        val args = Shizuku.UserServiceArgs(ComponentName(ctx.packageName, ShellService::class.java.name))
            .daemon(false).processNameSuffix("shell").debuggable(false).version(BuildConfig.VERSION_CODE)
        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                val self = this
                Thread {
                    val out = runCatching { call(IShellService.Stub.asInterface(binder)) }.getOrNull()
                    ui.post { done(if (out == "ok") null else "The installer did not start: ${out ?: "no answer"}") }
                    runCatching { Shizuku.unbindUserService(args, self, true) }
                }.start()
            }

            override fun onServiceDisconnected(name: ComponentName) = Unit
        }
        runCatching { Shizuku.bindUserService(args, conn) }.onFailure { done("Could not reach Shizuku: ${it.message}") }
    }
}
