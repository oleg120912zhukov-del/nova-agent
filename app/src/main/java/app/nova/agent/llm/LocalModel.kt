package app.nova.agent.llm

import android.content.Context
import android.os.SystemClock
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Файл локальной модели и его скачивание (с докачкой). */
object LocalModel {
    const val DEFAULT_URL =
        "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B.litertlm"
    private const val MIN_SIZE = 50L * 1024 * 1024

    data class State(
        val ready: Boolean = false,
        val downloading: Boolean = false,
        val done: Long = 0,
        val total: Long = 0,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    fun file(context: Context): File = File(context.filesDir, "model.litertlm")
    private fun part(context: Context): File = File(context.filesDir, "model.litertlm.part")
    fun isReady(context: Context): Boolean = file(context).let { it.exists() && it.length() > MIN_SIZE }
    fun sizeBytes(context: Context): Long = file(context).let { if (it.exists()) it.length() else 0L }
    fun hasPartial(context: Context): Boolean = part(context).exists()

    fun refresh(context: Context) {
        if (!_state.value.downloading) _state.update { it.copy(ready = isReady(context)) }
    }

    fun start(context: Context, url: String) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        _state.value = State(ready = false, downloading = true)
        job = scope.launch {
            try {
                download(app, url)
                _state.value = State(ready = true)
            } catch (e: CancellationException) {
                _state.value = State(ready = isReady(app))
                throw e
            } catch (e: Exception) {
                _state.value = State(ready = isReady(app), error = friendlyMessage(e))
            }
        }
    }

    fun cancel() { job?.cancel() }

    suspend fun delete(context: Context) {
        cancel()
        LocalLlm.unload()
        file(context).delete()
        part(context).delete()
        _state.value = State(ready = false)
    }

    private suspend fun download(context: Context, url: String) {
        val partial = part(context)
        var existing = if (partial.exists()) partial.length() else 0L
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 20_000
        conn.readTimeout = 30_000
        if (existing > 0) conn.setRequestProperty("Range", "bytes=$existing-")
        try {
            val code = conn.responseCode
            val append: Boolean
            when (code) {
                206 -> append = true
                200 -> { append = false; existing = 0L }
                401, 403 -> throw LlmException("Доступ к файлу закрыт (модель требует входа на Hugging Face). Укажите другую ссылку.")
                404 -> throw LlmException("Файл не найден по этой ссылке. Проверьте ссылку на модель.")
                416 -> {
                    partial.delete()
                    throw LlmException("Недокачанный файл повреждён. Нажмите «Скачать» ещё раз.")
                }
                else -> throw LlmHttpException(code, "")
            }

            val remaining = conn.contentLengthLong
            val total = if (remaining > 0) existing + remaining else -1L
            if (total > 0) {
                val needed = total - existing + 100L * 1024 * 1024
                if (context.filesDir.usableSpace < needed) {
                    throw LlmException("Не хватает места на телефоне: нужно ещё около ${needed / 1_048_576} МБ.")
                }
            }

            var done = existing
            var lastUpdate = 0L
            _state.update { it.copy(done = done, total = total) }
            conn.inputStream.use { input ->
                FileOutputStream(partial, append).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastUpdate > 300) {
                            lastUpdate = now
                            _state.update { it.copy(done = done, total = total) }
                        }
                    }
                }
            }
            if (total > 0 && partial.length() != total) {
                throw LlmException("Скачано не полностью. Нажмите «Скачать» ещё раз, загрузка продолжится.")
            }
            if (partial.length() < MIN_SIZE) throw LlmException("Файл слишком маленький. Проверьте ссылку на модель.")
            val target = file(context)
            target.delete()
            if (!partial.renameTo(target)) throw LlmException("Не удалось сохранить файл модели.")
        } finally {
            conn.disconnect()
        }
    }
}
