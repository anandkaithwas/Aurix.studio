package com.aurix.studio

import android.os.ParcelFileDescriptor
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/** Who uses the processor while nothing should be going on, and what's on the screen: timing checks mean little on a busy device. */
object Busy {
    private fun shell(cmd: String) = ParcelFileDescriptor.AutoCloseInputStream(InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(cmd)).bufferedReader().readLines()

    private fun used() = File("/proc/self/task").listFiles().orEmpty().mapNotNull { t ->
        runCatching {
            val x = File(t, "stat").readText(); val p = x.substringAfterLast(')').trim().split(' ')
            t.name to (x.substringAfter('(').substringBeforeLast(')') to p[11].toLong() + p[12].toLong())
        }.getOrNull()
    }.toMap()

    fun log(tag: String) {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.packageName
        shell("dumpsys gfxinfo $app reset")
        val before = used(); Thread.sleep(5_000); val after = used()
        val mine = after.map { (id, v) -> v.first to v.second - (before[id]?.second ?: 0) }.filter { it.second > 0 }.sortedByDescending { it.second }
        Log.i(tag, "in 5 s this app used ${mine.sumOf { it.second } * 10} ms of processor: ${mine.take(6).joinToString { "${it.first} ${it.second * 10}" }}")
        Log.i(tag, "in 5 s: " + shell("dumpsys gfxinfo $app").filter { "Total frames" in it || "Janky frames:" in it }.joinToString { it.trim() })
        val says = ArrayList<String>()
        fun walk(n: AccessibilityNodeInfo?) { if (n == null || says.size > 25) return; (n.text ?: n.contentDescription)?.let { says += it.toString().take(40) }; for (i in 0 until n.childCount) walk(n.getChild(i)) }
        runCatching { walk(InstrumentationRegistry.getInstrumentation().uiAutomation.rootInActiveWindow) }
        Log.i(tag, "in 5 s, on screen: $says")
        shell("top -b -n 1 -m 5 -s 9").filter { it.isNotBlank() }.forEach { Log.i(tag, "top: $it") }
    }
}
