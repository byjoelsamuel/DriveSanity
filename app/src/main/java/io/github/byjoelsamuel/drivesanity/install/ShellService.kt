package io.github.byjoelsamuel.drivesanity.install

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import java.lang.reflect.InvocationTargetException
import kotlin.system.exitProcess

/**
 * Runs in the process Shizuku starts as the shell user (uid 2000). Ported from UnknownAuto's ShellService
 * (MIT, (c) 2026 GitMag, see licenses/UnknownAuto-MIT.txt), trimmed to what installing one APK needs.
 * Shizuku tries the (Context) constructor first, then the empty one.
 */
@Suppress("SpreadOperator") // Method.invoke takes its arguments as varargs
class ShellService() : IShellService.Stub() {
    @Suppress("UNUSED_PARAMETER")
    constructor(context: Context) : this()

    override fun destroy() = exitProcess(0)

    override fun run(cmd: Array<String>): String? = try {
        val p = ProcessBuilder(cmd.toList()).redirectErrorStream(true).start()
        val out = p.inputStream.use { it.readBytes() }.take(MAX_OUTPUT).toByteArray().toString(Charsets.UTF_8)
        val code = p.waitFor()
        if (code == 0) out else "$out\n[exit $code]"
    } catch (_: Throwable) {
        null
    }

    /**
     * Starts [intent] as the shell, with [resultTo] (one of the app's activities) as its result target, so the
     * installer sees the app as its caller and the shell as its launcher. `am start` can't do that. Hidden API,
     * which is fine here: this process isn't an app.
     */
    override fun startForResult(intent: Intent, resultTo: IBinder, requestCode: Int): String = try {
        val atm = if (Build.VERSION.SDK_INT >= 29) {
            Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null)
        } else {
            ActivityManager::class.java.getMethod("getService").invoke(null)
        }
        val type = intent.type
        var result = "no usable startActivity on ${atm!!.javaClass.name}"
        for (m in atm.javaClass.methods.filter { it.name == "startActivity" }) {
            val p = m.parameterTypes
            val args: Array<Any?> = when {
                // API 30+: caller, callingPackage, callingFeatureId, intent, resolvedType, resultTo, resultWho, requestCode, flags, profilerInfo, options
                p.size == 11 && p[3] == Intent::class.java ->
                    arrayOf(null, SHELL, null, intent, type, resultTo, null, requestCode, 0, null, null)
                // API 26-29: the same without callingFeatureId
                p.size == 10 && p[2] == Intent::class.java ->
                    arrayOf(null, SHELL, intent, type, resultTo, null, requestCode, 0, null, null)
                else -> continue
            }
            val res = m.invoke(atm, *args) as Int
            result = if (res >= 0) "ok" else "startActivity returned $res"
            break
        }
        result
    } catch (e: InvocationTargetException) {
        e.cause.toString()
    } catch (t: Throwable) {
        t.toString()
    }

    private companion object {
        const val SHELL = "com.android.shell"
        const val MAX_OUTPUT = 256 * 1024
    }
}
