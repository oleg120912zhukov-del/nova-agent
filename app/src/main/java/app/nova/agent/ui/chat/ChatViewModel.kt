package app.nova.agent.ui.chat

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.nova.agent.agent.AgentMessage
import app.nova.agent.data.ChatRepository
import app.nova.agent.data.ChatSummary
import app.nova.agent.llm.EngineRouter
import app.nova.agent.llm.SettingsStore
import app.nova.agent.llm.friendlyMessage
import app.nova.agent.ui.components.ModelChoice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    /** Ждём первый кусок ответа (показываем «печатает»). */
    val isThinking: Boolean = false,
    /** Идёт генерация ответа (показываем кнопку «стоп»). */
    val isGenerating: Boolean = false,
    val model: ModelChoice = ModelChoice.Gemini,
    val chats: List<ChatSummary> = emptyList(),
    val currentChatId: Long? = null,
)

class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val store = SettingsStore(application)
    private val router = EngineRouter(application, store)
    private val repo = ChatRepository(application)

    private val _state = MutableStateFlow(ChatUiState(model = store.selectedModel()))
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private var job: Job? = null

    init {
        viewModelScope.launch {
            try {
                val chats = repo.chats()
                _state.update { it.copy(chats = chats) }
                val last = chats.firstOrNull()
                val s = _state.value
                if (last != null && s.currentChatId == null && s.messages.isEmpty() && !s.isGenerating) {
                    loadChat(last.id)
                }
            } catch (e: Exception) {
                // A broken/unavailable history database must never prevent the chat UI from opening.
                Log.e("NovaAgent", "Unable to restore chat history; starting with an empty chat", e)
                _state.update {
                    it.copy(chats = emptyList(), messages = emptyList(), currentChatId = null)
                }
            }
        }
    }

    fun send(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || _state.value.isGenerating) return
        val model = _state.value.model

        _state.update { it.copy(isThinking = true, isGenerating = true) }

        job = viewModelScope.launch {
            var chatId = -1L
            var agentId = -1L
            var received = false
            var finalText = ""
            var finalError = false
            try {
                chatId = _state.value.currentChatId ?: repo.createChat(titleFrom(clean)).also { id ->
                    _state.update { it.copy(currentChatId = id) }
                }
                val userId = repo.addMessage(chatId, clean, fromUser = true)
                _state.update { it.copy(messages = it.messages + ChatMessage(userId, clean, true)) }

                val history = _state.value.messages
                    .filter { !it.isError }
                    .map { AgentMessage(it.text, it.fromUser) }
                agentId = repo.addMessage(chatId, "", fromUser = false)

                router.reply(history, model).collect { partial ->
                    received = true
                    finalText = partial
                    upsert(chatId, agentId, partial)
                }
                if (!received) {
                    finalText = "Модель вернула пустой ответ. Попробуйте ещё раз."
                    finalError = true
                    upsert(chatId, agentId, finalText, isError = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ensureActive()
                val existing = _state.value.messages.firstOrNull { it.id == agentId }
                if (existing == null) {
                    finalText = friendlyMessage(e)
                    finalError = true
                } else {
                    finalText = existing.text + "\n\n⚠ " + friendlyMessage(e)
                    finalError = false
                }
                upsert(chatId, agentId, finalText, finalError)
            } finally {
                withContext(NonCancellable) {
                    if (agentId > 0) {
                        if (finalText.isBlank()) {
                            repo.deleteMessage(agentId)
                        } else {
                            repo.updateMessage(agentId, finalText, finalError)
                        }
                    }
                    _state.update { it.copy(isThinking = false, isGenerating = false) }
                    runCatching { refreshChats() }
                        .onFailure { Log.e("NovaAgent", "Unable to refresh chat list", it) }
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
    }

    fun newChat() {
        job?.cancel()
        _state.update {
            it.copy(
                messages = emptyList(),
                currentChatId = null,
                isThinking = false,
                isGenerating = false,
            )
        }
    }

    fun openChat(id: Long) {
        job?.cancel()
        viewModelScope.launch {
            try {
                loadChat(id)
            } catch (e: Exception) {
                Log.e("NovaAgent", "Unable to open chat $id", e)
            }
        }
    }

    fun deleteChat(id: Long) {
        if (_state.value.currentChatId == id) newChat()
        viewModelScope.launch {
            try {
                repo.deleteChat(id)
                refreshChats()
            } catch (e: Exception) {
                Log.e("NovaAgent", "Unable to delete chat $id", e)
            }
        }
    }

    fun selectModel(model: ModelChoice) {
        store.setSelectedModel(model)
        _state.update { it.copy(model = model) }
    }

    private suspend fun loadChat(id: Long) {
        val messages = repo.messages(id)
        _state.update {
            it.copy(
                messages = messages,
                currentChatId = id,
                isThinking = false,
                isGenerating = false,
            )
        }
    }

    private suspend fun refreshChats() {
        val chats = repo.chats()
        _state.update { it.copy(chats = chats) }
    }

    private fun titleFrom(text: String): String {
        val oneLine = text.replace('\n', ' ').trim()
        return if (oneLine.length > 40) oneLine.take(40) + "…" else oneLine
    }

    private fun upsert(chatId: Long, id: Long, text: String, isError: Boolean = false) {
        _state.update { s ->
            if (s.currentChatId != chatId) return@update s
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
