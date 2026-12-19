package app.nova.agent.llm

import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

const val SYSTEM_PROMPT =
    "Ты — Нова, дружелюбный ИИ-ассистент в смартфоне. Отвечай на языке пользователя " +
        "(по умолчанию по-русски), кратко и по делу. Не выдумывай факты: если не знаешь, " +
        "так и скажи."

open class LlmException(message: String) : Exception(message)

class LlmHttpException(val code: Int, val serverMessage: String) :
    LlmException("HTTP $code: $serverMessage")

fun friendlyMessage(e: Throwable): String = when (e) {
    is LlmHttpException -> {
        val base = when (e.code) {
            400 -> "Запрос отклонён. Часто это неверный ключ или недоступный в вашем регионе сервис."
            401, 403 -> "Ключ не подошёл или нет доступа. Проверьте ключ в настройках (причиной может быть регион, тогда нужен VPN)."
            404 -> "Модель не найдена. Проверьте название модели в настройках."
            429 -> "Лимит бесплатного тарифа исчерпан. Подождите немного или выберите другого провайдера."
            in 500..599 -> "Сервис сейчас недоступен. Попробуйте позже."
            else -> "Ошибка сервера (код ${e.code})."
        }
        if (e.serverMessage.isNotBlank()) "$base\n(${e.serverMessage.take(200)})" else base
    }
    is LlmException -> e.message ?: "Ошибка"
    is UnknownHostException, is SocketTimeoutException, is ConnectException ->
        "Нет связи с сервисом. Проверьте интернет (в некоторых регионах нужен VPN)."
    is IOException -> "Сбой сети: ${e.message ?: "соединение прервано"}"
    else -> "Что-то пошло не так: ${e.message ?: e::class.java.simpleName}"
}

internal fun extractError(raw: String): String = try {
    val obj = JSONObject(raw)
    when (val err = obj.opt("error")) {
        is JSONObject -> err.optString("message")
        is String -> err
        else -> raw.take(200)
    }
} catch (e: Exception) {
    raw.take(200)
}

/** Обычный GET, возвращает тело ответа как строку. Вызывать не из главного потока. */
internal fun httpGet(url: String, headers: Map<String, String>): String {
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.connectTimeout = 15_000
    conn.readTimeout = 30_000
    headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
    try {
        val code = conn.responseCode
        if (code !in 200..299) {
            val err = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            throw LlmHttpException(code, extractError(err))
        }
        return conn.inputStream.bufferedReader().use { it.readText() }
    } finally {
        conn.disconnect()
    }
}

/**
 * POST-запрос с потоковым ответом (Server-Sent Events).
 * Выдаёт содержимое каждой строки `data: ...`. Остановка потока обрывает соединение.
 */
internal fun sseLines(url: String, headers: Map<String, String>, body: String): Flow<String> =
    callbackFlow {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 15_000
        conn.readTimeout = 90_000
        conn.doOutput = true
        conn.setRequestProperty("Accept", "text/event-stream")
        headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }

        launch(Dispatchers.IO) {
            try {
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code !in 200..299) {
                    val err = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    throw LlmHttpException(code, extractError(err))
                }
                conn.inputStream.bufferedReader().use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.startsWith("data:")) {
                            this@callbackFlow.send(line.removePrefix("data:").trim())
                        }
                    }
                }
                this@callbackFlow.close()
            } catch (e: Throwable) {
                if (isActive) this@callbackFlow.close(e) else this@callbackFlow.close()
            }
        }

        awaitClose { conn.disconnect() }
    }

/** Пожелания пользователя («Обо мне»), добавляются к системной инструкции. */
@Volatile
var activeInstructions: String = ""

fun systemPrompt(): String =
    if (activeInstructions.isBlank()) {
        SYSTEM_PROMPT
    } else {
        SYSTEM_PROMPT + "\n\nДополнительные сведения о пользователе и его пожелания:\n" +
            activeInstructions.trim()
    }
