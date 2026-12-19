package app.nova.agent.llm

import android.content.Context
import app.nova.agent.agent.AgentMessage
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import java.util.concurrent.Executors
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/** Локальная модель на телефоне; обращения к движку выполняются в одном отдельном потоке. */
object LocalLlm {
    private val dispatcher = Executors.newSingleThreadExecutor { r -> Thread(r, "nova-local-llm") }
        .asCoroutineDispatcher()
    private var engine: Engine? = null
    private var loadedPath: String? = null

    fun reply(context: Context, history: List<AgentMessage>): Flow<String> {
        val appContext = context.applicationContext
        return flow {
            val question = history.lastOrNull()?.takeIf { it.fromUser }
                ?: throw LlmException("Нет вопроса для модели.")
            val earlier = history.dropLast(1).takeLast(6).dropWhile { !it.fromUser }
            val initial = earlier.map { if (it.fromUser) Message.user(it.text) else Message.model(it.text) }
            val path = LocalModel.file(appContext).absolutePath
            val eng = ensureEngine(appContext, path)
            val sampler = SamplerConfig(topK = 20, topP = 0.8, temperature = 0.7)
            val conversation = try {
                eng.createConversation(
                    ConversationConfig(
                        systemInstruction = Contents.of(systemPrompt()),
                        initialMessages = initial,
                        samplerConfig = sampler,
                        thinkingConfig = ThinkingConfig(enableThinking = false),
                    ),
                )
            } catch (e: Exception) {
                eng.createConversation(
                    ConversationConfig(
                        systemInstruction = Contents.of(systemPrompt()),
                        initialMessages = initial,
                        samplerConfig = sampler,
                    ),
                )
            }
            try {
                var acc = ""
                conversation.sendMessageAsync(question.text).collect { chunk ->
                    acc += chunk.toString()
                    emit(acc)
                }
            } finally {
                withContext(NonCancellable) {
                    runCatching { conversation.close() }
                }
            }
        }.flowOn(dispatcher)
    }

    suspend fun unload() = withContext(dispatcher) {
        engine?.let { runCatching { it.close() } }
        engine = null
        loadedPath = null
    }

    private fun ensureEngine(context: Context, path: String): Engine {
        val current = engine
        if (current != null && loadedPath == path) return current
        engine?.let { runCatching { it.close() } }
        engine = null
        loadedPath = null
        val created = Engine(
            EngineConfig(modelPath = path, backend = Backend.CPU(), cacheDir = context.cacheDir.path),
        )
        created.initialize()
        engine = created
        loadedPath = path
        return created
    }
}
