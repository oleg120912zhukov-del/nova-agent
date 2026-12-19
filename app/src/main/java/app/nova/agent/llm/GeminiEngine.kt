package app.nova.agent.llm

import app.nova.agent.agent.AgentEngine
import app.nova.agent.agent.AgentMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.scan
import org.json.JSONArray
import org.json.JSONObject

class GeminiEngine(
    private val apiKey: String,
    private val model: String,
) : AgentEngine {

    override fun reply(history: List<AgentMessage>): Flow<String> {
        val contents = JSONArray()
        history.forEach { m ->
            contents.put(
                JSONObject()
                    .put("role", if (m.fromUser) "user" else "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", m.text))),
            )
        }
        val body = JSONObject()
            .put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt()))),
            )
            .put("contents", contents)
            .toString()

        val modelId = model.trim().removePrefix("models/")
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:streamGenerateContent?alt=sse"
        val headers = mapOf(
            "Content-Type" to "application/json",
            "x-goog-api-key" to apiKey,
        )

        return sseLines(url, headers, body)
            .map { deltaOf(it) }
            .scan("") { acc, delta -> acc + delta }
            .filter { it.isNotEmpty() }
            .distinctUntilChanged()
    }

    private fun deltaOf(data: String): String {
        return try {
            val json = JSONObject(data)
            val error = json.optJSONObject("error")
            if (error != null) throw LlmException(error.optString("message", "Ошибка Gemini"))
            val parts = json.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: return ""
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                if (!part.optBoolean("thought", false)) sb.append(part.optString("text", ""))
            }
            sb.toString()
        } catch (e: LlmException) {
            throw e
        } catch (e: Exception) {
            ""
        }
    }
}
