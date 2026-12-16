package com.onecast.app.core.util

import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedDeque

object DiagnosticLog {
    private const val MAX_LINES = 200
    private val entries = ConcurrentLinkedDeque<String>()
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    fun log(tag: String, message: String) {
        runCatching { Log.d("OneCast/$tag", message) }
        val stamp = synchronized(fmt) { fmt.format(Date()) }
        entries.addLast("[$stamp][$tag] $message")
        while (entries.size > MAX_LINES) {
            entries.pollFirst()
        }
    }

    fun dump(): String = if (entries.isEmpty()) "No diagnostic events recorded yet." else entries.joinToString("\n")
    fun clear() = entries.clear()
}
