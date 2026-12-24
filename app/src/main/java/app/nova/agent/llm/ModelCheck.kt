package app.nova.agent.llm

import app.nova.agent.ui.components.ModelChoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Проверяет ключ и наличие модели, возвращает понятный текст для экрана настроек. */
suspend fun checkProvider(choice: ModelChoice, key: String, model: String): String =
    withContext(Dispatchers.IO) {
        try {
            val ids = fetchModelIds(choice, key)
            val wanted = model.removePrefix("models/")
            when {
                ids.isEmpty() && choice == ModelChoice.GigaChat ->
                    "✅ Ключ принят (GigaChat OAuth прошёл). Модель будет «${wanted.ifBlank { "GigaChat" }}»."
                ids.isEmpty() -> "Ключ принят (список моделей недоступен или пуст)."
                wanted in ids -> "✅ Ключ работает, модель «$wanted» доступна."
                else -> {
                    val token = wanted.split('-', '/', ':').firstOrNull { it.length > 2 }.orEmpty()
                    val similar = ids
                        .filter { token.isNotEmpty() && it.contains(token, ignoreCase = true) }
                        .take(8)
                        .ifEmpty { ids.take(8) }
                    "Ключ работает, но модели «$wanted» нет. Попробуйте одну из: " +
                        similar.joinToString(", ")
                }
            }
        } catch (e: Exception) {
            "❌ " + friendlyMessage(e)
        }
    }

private fun fetchModelIds(choice: ModelChoice, key: String): List<String> = when (choice) {
    ModelChoice.Gemini -> {
        val json = JSONObject(
            httpGet(
                "https://generativelanguage.googleapis.com/v1beta/models?pageSize=200",
                mapOf("x-goog-api-key" to key),
            ),
        )
        val arr = json.optJSONArray("models") ?: JSONArray()
        (0 until arr.length()).mapNotNull { i ->
            val m = arr.getJSONObject(i)
            val methods = m.optJSONArray("supportedGenerationMethods")
            val supports = methods != null &&
                (0 until methods.length()).any { methods.getString(it) == "generateContent" }
            if (supports) m.optString("name").removePrefix("models/") else null
        }
    }
    ModelChoice.Groq -> openAiIds("https://api.groq.com/openai/v1/models", key)
    ModelChoice.GigaChat -> {
        val token = GigaChatEngine.obtainAccessToken(key.trim())
        try {
            openAiIds("https://gigachat.devices.sberbank.ru/api/v1/models", token)
        } catch (_: Exception) {
            emptyList()
        }
    }
    ModelChoice.Local -> emptyList()
}

private fun openAiIds(url: String, key: String): List<String> {
    val json = JSONObject(httpGet(url, mapOf("Authorization" to "Bearer $key")))
    val arr = json.optJSONArray("data") ?: JSONArray()
    return (0 until arr.length()).map { arr.getJSONObject(it).optString("id") }
}
