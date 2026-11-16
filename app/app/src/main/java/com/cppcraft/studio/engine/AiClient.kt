package com.cppcraft.studio.engine

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Minimal OpenAI-compatible chat client (OpenAI / DeepSeek / Moonshot / Ollama / LM Studio ...).
 * Supports function calling (tools) so the assistant can read and edit the project.
 */
class AiClient(
    private val baseUrl: String,
    private val apiKey: String,
    private val model: String,
) {
    data class ToolCall(val id: String, val name: String, val arguments: String)
    data class Reply(val content: String, val toolCalls: List<ToolCall>)

    private fun endpoint(): String {
        val base = baseUrl.trim().trimEnd('/')
        if (base.endsWith("/chat/completions")) return base
        if (base.endsWith("/v1")) return base + "/chat/completions"
        return base + "/chat/completions"
    }

    fun chat(messages: List<JSONObject>, tools: JSONArray): Reply {
        val body = JSONObject()
            .put("model", model)
            .put("temperature", 0.2)
            .put("messages", JSONArray().apply { messages.forEach { put(it) } })
            .put("tools", tools)
            .put("tool_choice", "auto")
        val conn = (URL(endpoint()).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 30_000
            readTimeout = 180_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            if (apiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer " + apiKey)
        }
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.readText().orEmpty()
            if (code !in 200..299) {
                val apiMessage = try {
                    JSONObject(text).optJSONObject("error")?.optString("message")
                } catch (e: Exception) {
                    null
                }
                throw IllegalStateException("HTTP " + code + ": " + (apiMessage ?: text.take(400)))
            }
            val json = JSONObject(text)
            val message = json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
            val content = message?.optString("content").orEmpty()
            val calls = ArrayList<ToolCall>()
            val arr = message?.optJSONArray("tool_calls")
            for (i in 0 until (arr?.length() ?: 0)) {
                val call = arr?.optJSONObject(i) ?: continue
                val fn = call.optJSONObject("function") ?: continue
                calls += ToolCall(call.optString("id"), fn.optString("name"), fn.optString("arguments"))
            }
            return Reply(content, calls)
        } finally {
            conn.disconnect()
        }
    }
}
