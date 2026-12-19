package app.nova.agent.ui.chat

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nova.agent.data.ChatSummary

@Composable
fun ChatDrawerContent(
    chats: List<ChatSummary>,
    currentChatId: Long?,
    onNewChat: () -> Unit,
    onOpen: (Long) -> Unit,
    onDelete: (Long) -> Unit,
) {
    ModalDrawerSheet {
        Text(
            text = "Чаты",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 28.dp, vertical = 20.dp),
        )
        NavigationDrawerItem(
            label = { Text("Новый чат") },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            selected = false,
            onClick = onNewChat,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp, horizontal = 28.dp))
        if (chats.isEmpty()) {
            Text(
                text = "Пока нет сохранённых чатов",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
            )
        }
        LazyColumn {
            items(chats, key = { it.id }) { chat ->
                NavigationDrawerItem(
                    label = {
                        Text(chat.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    selected = chat.id == currentChatId,
                    onClick = { onOpen(chat.id) },
                    badge = {
                        IconButton(onClick = { onDelete(chat.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Удалить чат")
                        }
                    },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        }
    }
}
