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
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.nova.agent.ui.components.ChatInputBar
import app.nova.agent.ui.components.EmptyChatState
import app.nova.agent.ui.components.MessageBubble
import app.nova.agent.ui.components.ModelPickerSheet
import app.nova.agent.ui.components.NovaTopBar
import app.nova.agent.ui.components.TypingIndicator
import kotlinx.coroutines.launch

@Composable
fun ChatScreen(
    onOpenSettings: () -> Unit,
    viewModel: ChatViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    var input by rememberSaveable { mutableStateOf("") }
    var showSheet by rememberSaveable { mutableStateOf(false) }

    // Список перевёрнут (reverseLayout): индекс 0 — самое свежее сообщение внизу.
    val reversed = remember(state.messages) { state.messages.asReversed() }

    LaunchedEffect(state.messages.size, state.isThinking, state.currentChatId) {
        if (state.messages.isNotEmpty()) listState.animateScrollToItem(0)
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ChatDrawerContent(
                chats = state.chats,
                currentChatId = state.currentChatId,
                onNewChat = {
                    viewModel.newChat()
                    input = ""
                    scope.launch { drawerState.close() }
                },
                onOpen = {
                    viewModel.openChat(it)
                    scope.launch { drawerState.close() }
                },
                onDelete = { viewModel.deleteChat(it) },
            )
        },
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                NovaTopBar(
                    modelName = state.model.title,
                    newChatEnabled = state.messages.isNotEmpty(),
                    onMenu = { scope.launch { drawerState.open() } },
                    onModelClick = { showSheet = true },
                    onNewChat = {
                        viewModel.newChat()
                        input = ""
                    },
                    onSettings = onOpenSettings,
                )
            },
            bottomBar = {
                ChatInputBar(
                    text = input,
                    onTextChange = { input = it },
                    isGenerating = state.isGenerating,
                    onSend = {
                        viewModel.send(input)
                        input = ""
                    },
                    onStop = { viewModel.stop() },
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
            if (state.messages.isEmpty()) {
                EmptyChatState(
                    onSuggestion = { viewModel.send(it) },
                    modifier = Modifier.padding(padding),
                )
            } else {
                LazyColumn(
                    state = listState,
                    reverseLayout = true,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (state.isThinking) {
                        item(key = "typing") {
                            TypingIndicator(Modifier.animateItem())
                        }
                    }
                    items(reversed, key = { it.id }) { message ->
                        MessageBubble(message, Modifier.animateItem())
                    }
                }
            }
        }
    }

    if (showSheet) {
        ModelPickerSheet(
            selected = state.model,
            onSelect = {
                viewModel.selectModel(it)
                showSheet = false
            },
            onDismiss = { showSheet = false },
        )
    }
}
