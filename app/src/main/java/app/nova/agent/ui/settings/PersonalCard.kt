package app.nova.agent.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.nova.agent.llm.SettingsStore

@Composable
fun PersonalCard(store: SettingsStore) {
    var text by remember { mutableStateOf(store.customInstructions()) }
    var saved by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Обо мне и пожелания", style = MaterialTheme.typography.titleLarge)
            Text(
                "Нова учитывает это в каждом ответе. Например: «Меня зовут Олег. " +
                    "Отвечай коротко и на «ты»». Не пишите сюда пароли и личные данные: " +
                    "текст уходит облачным моделям вместе с вопросом.",
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it.take(1000)
                    saved = false
                },
                label = { Text("Что Нова должна знать") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = {
                store.setCustomInstructions(text)
                saved = true
            }) {
                Text("Сохранить")
            }
            if (saved) Text("Сохранено", style = MaterialTheme.typography.bodyMedium)
        }
    }
}
