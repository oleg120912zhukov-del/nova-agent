package app.nova.agent.ui.chat

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.nova.agent.ui.components.ChatInputBar
import app.nova.agent.ui.components.MessageBubble
import app.nova.agent.ui.components.ModelChoice
import app.nova.agent.ui.components.ModelPickerSheet
import app.nova.agent.ui.components.NovaTopBar
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ChatScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val nextId = remember { AtomicLong(10L) }

    val messages = remember {
        mutableStateListOf(
            ChatMessage(1, "Привет! Я Нова, ваш личный ИИ-агент.", false),
            ChatMessage(2, "Что ты умеешь?", true),
            ChatMessage(
                3,
                "Скоро смогу ставить будильники и таймеры, создавать события и заметки, " +
                    "искать в интернете и слушать голос. Пока это демо интерфейса.",
                false,
            ),
        )
    }

    var input by rememberSaveable { mutableStateOf("") }
    var model by rememberSaveable { mutableStateOf(ModelChoice.Local) }
    var showSheet by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    fun send() {
        val text = input.trim()
        if (text.isEmpty()) return
        messages.add(ChatMessage(nextId.getAndIncrement(), text, true))
        input = ""
        scope.launch {
            delay(700)
            messages.add(
                ChatMessage(
                    nextId.getAndIncrement(),
                    "Это демо-ответ. Настоящий ИИ подключим на этапе 6.",
                    false,
                ),
            )
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            NovaTopBar(
                modelName = model.title,
                onModelClick = { showSheet = true },
            )
        },
        bottomBar = {
            ChatInputBar(
                text = input,
                onTextChange = { input = it },
                onSend = { send() },
                onMic = {
                    Toast.makeText(
                        context,
                        "Голосовой ввод появится на этапе 8",
                        Toast.LENGTH_SHORT,
                    ).show()
                },
            )
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(messages, key = { it.id }) { message ->
                MessageBubble(message)
            }
        }
    }

    if (showSheet) {
        ModelPickerSheet(
            selected = model,
            onSelect = {
                model = it
                showSheet = false
            },
            onDismiss = { showSheet = false },
        )
    }
}
