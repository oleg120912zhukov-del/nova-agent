package app.nova.agent.llm

import app.nova.agent.agent.AgentEngine
import app.nova.agent.agent.AgentMessage
import app.nova.agent.ui.components.ModelChoice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

private const val GROQ_URL = "https://api.groq.com/openai/v1/chat/completions"
private const val OPENROUTER_URL = "https://openrouter.ai/api/v1/chat/completions"

/**
 * Выбирает движок по выбранной модели.
 * На этапе 6б сюда добавится локальная модель и автопереключение на неё при сбоях облака.
 */
class EngineRouter(private val store: SettingsStore) {

    fun reply(history: List<AgentMessage>, choice: ModelChoice): Flow<String> {
        if (choice == ModelChoice.Local) {
            return flow {
                throw LlmException(
                    "Локальная модель появится на следующем шаге. Пока выберите Gemini, " +
                        "Groq или OpenRouter и добавьте бесплатный ключ (шестерёнка вверху).",
                )
            }
        }

        val config = store.config(choice)
        if (config.key.isBlank()) {
            return flow {
                throw LlmException(
                    "Не задан ключ для «${choice.title}». Откройте настройки " +
                        "(шестерёнка вверху) и вставьте бесплатный ключ.",
                )
            }
        }

        val prepared = prepareHistory(history)
        val engine: AgentEngine = when (choice) {
            ModelChoice.Gemini -> GeminiEngine(config.key, config.model)
            ModelChoice.Groq -> OpenAiCompatEngine(GROQ_URL, config.key, config.model)
            ModelChoice.OpenRouter -> OpenAiCompatEngine(OPENROUTER_URL, config.key, config.model)
            ModelChoice.Local -> throw IllegalStateException("unreachable")
        }
        return engine.reply(prepared)
    }

    /** Последние 20 сообщений, соседние реплики одного автора склеены, начинается с пользователя. */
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
