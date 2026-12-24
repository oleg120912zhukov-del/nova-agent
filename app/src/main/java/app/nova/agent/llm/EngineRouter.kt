package app.nova.agent.llm

import android.content.Context
import app.nova.agent.agent.AgentEngine
import app.nova.agent.agent.AgentMessage
import app.nova.agent.ui.components.ModelChoice
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

private const val GROQ_URL = "https://api.groq.com/openai/v1/chat/completions"
private const val GIGACHAT_URL = "https://gigachat.devices.sberbank.ru/api/v1/chat/completions"
private const val FALLBACK_NOTICE = "⚡ Облако недоступно, отвечает локальная модель.\n\n"

class EngineRouter(
    private val appContext: Context,
    private val store: SettingsStore,
) {
    fun reply(history: List<AgentMessage>, choice: ModelChoice): Flow<String> {
        activeInstructions = store.customInstructions()
        val prepared = prepareHistory(history)
        if (choice == ModelChoice.Local) return local(prepared)

        val config = store.config(choice)
        if (config.key.isBlank()) {
            return flow {
                throw LlmException(
                    "Не задан ключ для «${choice.title}». Откройте настройки " +
                        "(шестерёнка вверху) и вставьте бесплатный ключ.",
                )
            }
        }

        val engine: AgentEngine = when (choice) {
            ModelChoice.Gemini -> GeminiEngine(config.key, config.model)
            ModelChoice.Groq -> OpenAiCompatEngine(GROQ_URL, config.key, config.model)
            ModelChoice.GigaChat -> OpenAiCompatEngine(GIGACHAT_URL, config.key, config.model)
            ModelChoice.Local -> throw IllegalStateException("unreachable")
        }
        val cloud = engine.reply(prepared)
        if (!store.autoFallback() || !LocalModel.isReady(appContext)) return cloud

        return flow {
            var emitted = false
            try {
                cloud.collect {
                    emitted = true
                    emit(it)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (emitted || !isFallbackable(e)) throw e
                LocalLlm.reply(appContext, prepared).collect { emit(FALLBACK_NOTICE + it) }
            }
        }
    }

    private fun local(history: List<AgentMessage>): Flow<String> {
        if (!LocalModel.isReady(appContext)) {
            return flow {
                throw LlmException(
                    "Локальная модель не скачана. Откройте настройки (шестерёнка вверху), " +
                        "раздел «Локальная модель», и нажмите «Скачать» (около 0,6 ГБ).",
                )
            }
        }
        return LocalLlm.reply(appContext, history)
    }

    private fun isFallbackable(e: Exception): Boolean =
        (e is LlmHttpException && (e.code == 429 || e.code >= 500)) || e is IOException

    private fun prepareHistory(history: List<AgentMessage>): List<AgentMessage> {
        val merged = mutableListOf<AgentMessage>()
        for (m in history.takeLast(20)) {
            val last = merged.lastOrNull()
            if (last != null && last.fromUser == m.fromUser) {
                merged[merged.lastIndex] = AgentMessage(last.text + "\n\n" + m.text, m.fromUser)
            } else {
                merged.add(m)
            }
        }
        while (merged.isNotEmpty() && !merged.first().fromUser) merged.removeAt(0)
        return merged
    }
}
