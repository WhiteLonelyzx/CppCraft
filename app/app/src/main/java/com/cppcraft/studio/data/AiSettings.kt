package com.cppcraft.studio.data

import android.content.Context

data class AiConfig(
    val apiKey: String = "",
    val baseUrl: String = "https://api.deepseek.com/v1",
    val model: String = "deepseek-chat",
    val autoApply: Boolean = true,
)

/** AI settings live in their own prefs file (kept apart from editor settings). */
class AiSettings(context: Context) {
    private val prefs = context.getSharedPreferences("ai_settings", Context.MODE_PRIVATE)

    fun load(): AiConfig = AiConfig(
        apiKey = prefs.getString("apiKey", "") ?: "",
        baseUrl = prefs.getString("baseUrl", "https://api.deepseek.com/v1") ?: "https://api.deepseek.com/v1",
        model = prefs.getString("model", "deepseek-chat") ?: "deepseek-chat",
        autoApply = prefs.getBoolean("autoApply", true),
    )

    fun save(config: AiConfig) {
        prefs.edit()
            .putString("apiKey", config.apiKey)
            .putString("baseUrl", config.baseUrl)
            .putString("model", config.model)
            .putBoolean("autoApply", config.autoApply)
            .apply()
    }
}
