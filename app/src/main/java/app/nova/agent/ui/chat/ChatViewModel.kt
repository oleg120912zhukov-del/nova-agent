package app.nova.agent.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.nova.agent.agent.AgentEngine
import app.nova.agent.agent.AgentMessage
import app.nova.agent.agent.FakeAgentEngine
import app.nova.agent.ui.components.ModelChoice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    /** Ждём первый кусок ответа (показываем «печатает»). */
    val isThinking: Boolean = false,
    /** Идёт генерация ответа (показываем кнопку «стоп»). */
    val isGenerating: Boolean = false,
    val model: ModelChoice = ModelChoice.Local,
)

class ChatViewModel : ViewModel() {

    private val engine: AgentEngine = FakeAgentEngine()

    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private var nextId = 1L
    private var job: Job? = null

    fun send(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || _state.value.isGenerating) return

        val userMessage = ChatMessage(nextId++, clean, fromUser = true)
        val agentId = nextId++

        _state.update {
            it.copy(
                messages = it.messages + userMessage,
                isThinking = true,
                isGenerating = true,
            )
        }
        val history = _state.value.messages.map { AgentMessage(it.text, it.fromUser) }

        job = viewModelScope.launch {
            try {
                engine.reply(history).collect { partial -> upsert(agentId, partial) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                upsert(agentId, "Не удалось получить ответ: ${e.message ?: "неизвестная ошибка"}")
            } finally {
                _state.update { it.copy(isThinking = false, isGenerating = false) }
            }
        }
    }

    fun stop() {
        job?.cancel()
    }

    fun newChat() {
        job?.cancel()
        _state.update { it.copy(messages = emptyList(), isThinking = false, isGenerating = false) }
    }

    fun selectModel(model: ModelChoice) {
        _state.update { it.copy(model = model) }
    }

    private fun upsert(id: Long, text: String) {
        _state.update { s ->
            val exists = s.messages.any { it.id == id }
            val messages = if (exists) {
                s.messages.map { if (it.id == id) it.copy(text = text) else it }
            } else {
                s.messages + ChatMessage(id, text, fromUser = false)
            }
            s.copy(messages = messages, isThinking = false)
        }
    }
}
