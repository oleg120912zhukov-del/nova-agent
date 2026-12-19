package app.nova.agent.ui.chat

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.nova.agent.agent.AgentMessage
import app.nova.agent.llm.EngineRouter
import app.nova.agent.llm.SettingsStore
import app.nova.agent.llm.friendlyMessage
import app.nova.agent.ui.components.ModelChoice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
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
    val model: ModelChoice = ModelChoice.Gemini,
)

class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val store = SettingsStore(application)
    private val router = EngineRouter(store)

    private val _state = MutableStateFlow(ChatUiState(model = store.selectedModel()))
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private var nextId = 1L
    private var job: Job? = null

    fun send(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || _state.value.isGenerating) return

        val userMessage = ChatMessage(nextId++, clean, fromUser = true)
        val agentId = nextId++
        val model = _state.value.model

        _state.update {
            it.copy(
                messages = it.messages + userMessage,
                isThinking = true,
                isGenerating = true,
            )
        }
        val history = _state.value.messages
            .filter { !it.isError }
            .map { AgentMessage(it.text, it.fromUser) }

        job = viewModelScope.launch {
            var received = false
            try {
                router.reply(history, model).collect { partial ->
                    received = true
                    upsert(agentId, partial)
                }
                if (!received) {
                    upsert(agentId, "Модель вернула пустой ответ. Попробуйте ещё раз.", isError = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ensureActive()
                val existing = _state.value.messages.firstOrNull { it.id == agentId }
                if (existing == null) {
                    upsert(agentId, friendlyMessage(e), isError = true)
                } else {
                    upsert(agentId, existing.text + "\n\n⚠ " + friendlyMessage(e))
                }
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
        store.setSelectedModel(model)
        _state.update { it.copy(model = model) }
    }

    private fun upsert(id: Long, text: String, isError: Boolean = false) {
        _state.update { s ->
            val exists = s.messages.any { it.id == id }
            val messages = if (exists) {
                s.messages.map { if (it.id == id) it.copy(text = text, isError = isError) else it }
            } else {
                s.messages + ChatMessage(id, text, fromUser = false, isError = isError)
            }
            s.copy(messages = messages, isThinking = false)
        }
    }
}
