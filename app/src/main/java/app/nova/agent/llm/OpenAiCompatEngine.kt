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

/** Движок для любого API формата OpenAI (Groq, OpenRouter и др.). */
class OpenAiCompatEngine(
    private val url: String,
    private val apiKey: String,
    private val model: String,
) : AgentEngine {

    override fun reply(history: List<AgentMessage>): Flow<String> {
        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", systemPrompt()))
        history.forEach { m ->
            messages.put(
                JSONObject()
                    .put("role", if (m.fromUser) "user" else "assistant")
                    .put("content", m.text),
            )
        }
        val body = JSONObject()
            .put("model", model.trim())
            .put("stream", true)
            .put("messages", messages)
            .toString()

        val headers = mapOf(
            "Content-Type" to "application/json",
            "Authorization" to "Bearer $apiKey",
        )

        return sseLines(url, headers, body)
            .map { deltaOf(it) }
            .scan("") { acc, delta -> acc + delta }
            .filter { it.isNotEmpty() }
            .distinctUntilChanged()
    }

    private fun deltaOf(data: String): String {
        if (data == "[DONE]") return ""
        return try {
            val json = JSONObject(data)
            val error = json.optJSONObject("error")
            if (error != null) throw LlmException(error.optString("message", "Ошибка сервиса"))
            val delta = json.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("delta")
                ?: return ""
            if (delta.isNull("content")) "" else delta.optString("content", "")
        } catch (e: LlmException) {
            throw e
        } catch (e: Exception) {
            ""
        }
    }
}
