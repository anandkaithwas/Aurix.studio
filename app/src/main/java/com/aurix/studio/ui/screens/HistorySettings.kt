package com.aurix.studio.ui.screens

import com.aurix.studio.R
import com.aurix.studio.data.HistoryPause
import com.aurix.studio.tr

/** "until 3:05 PM", "until Tue 3:05 PM" or "until you turn it back on": how long history stays paused. */
internal fun pausedUntilText(until: Long, now: Long = System.currentTimeMillis()): String {
    if (until == HistoryPause.FOREVER) return tr(R.string.hist_paused_until_on)
    val zone = java.time.ZoneId.systemDefault()
    val sameDay = java.time.Instant.ofEpochMilli(until).atZone(zone).toLocalDate() == java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return tr(R.string.hist_paused_until, formatAt(until, com.aurix.studio.localDates(if (sameDay) "jmm" else "EEEjmm")))
}

/** [ms] on the phone's clock, written by [format] (a [com.aurix.studio.localDates] format: "j" an hour, "MMMd" a day…). */
private fun formatAt(ms: Long, format: java.time.format.DateTimeFormatter): String =
    format.format(java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()))
