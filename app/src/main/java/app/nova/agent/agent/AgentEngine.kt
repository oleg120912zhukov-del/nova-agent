package app.nova.agent.agent

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

data class AgentMessage(
    val text: String,
    val fromUser: Boolean,
)

/**
 * Движок ответа. Каждое значение потока: полный текст ответа на данный момент.
 * На этапе 6 сюда подключатся локальная и облачные модели.
 */
interface AgentEngine {
    fun reply(history: List<AgentMessage>): Flow<String>
}

/** Временная заглушка: «печатает» ответ по словам. */
class FakeAgentEngine : AgentEngine {
    override fun reply(history: List<AgentMessage>): Flow<String> = flow {
        delay(900)
        val question = history.lastOrNull { it.fromUser }?.text.orEmpty()
        val answer = "Вы написали: «$question». Это тестовый ответ: настоящий ИИ " +
            "подключим на следующем этапе. Сейчас вы видите, как будет выглядеть " +
            "потоковый вывод: текст появляется постепенно, а ответ можно остановить."
        val builder = StringBuilder()
        for (word in answer.split(" ")) {
            if (builder.isNotEmpty()) builder.append(' ')
            builder.append(word)
            emit(builder.toString())
            delay(70)
        }
    }
}
