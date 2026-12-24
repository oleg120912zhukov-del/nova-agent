package app.nova.agent.llm

import app.nova.agent.agent.AgentEngine
import app.nova.agent.agent.AgentMessage
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.emitAll
import org.json.JSONArray
import org.json.JSONObject

/**
 * GigaChat: Authorization key из Studio → OAuth access_token → chat/completions.
 * Ключ из developers.sber.ru хранится как есть; токен получаем на лету.
 */
class GigaChatEngine(
    private val authKey: String,
    private val model: String,
) : AgentEngine {

    override fun reply(history: List<AgentMessage>): Flow<String> = flow {
        val token = obtainAccessToken(authKey.trim())
        val engine = OpenAiCompatEngine(
            url = "https://gigachat.devices.sberbank.ru/api/v1/chat/completions",
            apiKey = token,
            model = model.ifBlank { "GigaChat" },
        )
        emitAll(engine.reply(history))
    }.flowOn(Dispatchers.IO)

    companion object {
        private const val OAUTH_URL = "https://ngw.devices.sberbank.ru:9443/api/v2/oauth"

        /** Authorization key из Studio → короткоживущий access_token. */
        fun obtainAccessToken(authKey: String): String {
            val conn = URL(OAUTH_URL).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("RqUID", UUID.randomUUID().toString())
            // Ключ из Studio уже в Base64 (client_id:client_secret) или как Bearer-ready.
            val authHeader = if (authKey.startsWith("Basic ", ignoreCase = true)) {
                authKey
            } else {
                "Basic $authKey"
            }
            conn.setRequestProperty("Authorization", authHeader)

            try {
                conn.outputStream.use { it.write("scope=GIGACHAT_API_PERS".toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    throw LlmHttpException(code, extractError(body).ifBlank { body.take(200) })
                }
                val token = JSONObject(body).optString("access_token")
                if (token.isBlank()) throw LlmException("GigaChat: access_token пустой")
                return token
            } finally {
                conn.disconnect()
            }
        }
    }
}
