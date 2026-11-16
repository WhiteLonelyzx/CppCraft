package com.cppcraft.studio.data

import android.content.Context

/** Very small "learning" layer: remembers how often each completion was accepted. */
class CompletionStats(context: Context) {
    private val prefs = context.getSharedPreferences("completion_usage", Context.MODE_PRIVATE)

    fun count(label: String): Int = prefs.getInt(label, 0)

    fun record(label: String) {
        prefs.edit().putInt(label, count(label) + 1).apply()
    }
}
