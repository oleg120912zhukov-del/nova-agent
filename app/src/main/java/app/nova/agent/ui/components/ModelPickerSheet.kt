package app.nova.agent.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class ModelChoice(val title: String, val subtitle: String) {
    Local("Локальная", "Скоро: на телефоне, офлайн, без лимитов"),
    Gemini("Gemini", "Облако Google, нужен бесплатный ключ"),
    Groq("Groq", "Облако, очень быстрая, нужен бесплатный ключ"),
    OpenRouter("OpenRouter", "Облако, много бесплатных моделей, нужен ключ"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelPickerSheet(
    selected: ModelChoice,
    onSelect: (ModelChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(),
    ) {
        Text(
            text = "Выбор модели",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        ModelChoice.values().forEach { option ->
            ListItem(
                modifier = Modifier.clickable { onSelect(option) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                headlineContent = { Text(option.title) },
                supportingContent = { Text(option.subtitle) },
                leadingContent = {
                    RadioButton(selected = option == selected, onClick = null)
                },
            )
        }
        Spacer(Modifier.navigationBarsPadding().height(16.dp))
    }
}
