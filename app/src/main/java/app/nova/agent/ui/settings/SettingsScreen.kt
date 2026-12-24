package app.nova.agent.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.nova.agent.llm.LocalModel
import app.nova.agent.llm.SettingsStore
import app.nova.agent.llm.checkProvider
import app.nova.agent.ui.components.ModelChoice
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { SettingsStore(context) }
    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Настройки") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            LocalModelCard(store)
            PersonalCard(store)

            Text(
                text = "Облачные ключи",
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = "Без ключей работают команды телефона и локальная модель. " +
                    "С ключами Нова отвечает умнее и быстрее. Все три ключа бесплатные, нужен только аккаунт. " +
                    "Ключи хранятся на телефоне в зашифрованном виде и уходят только к Groq / Google / Сбер.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Groq — основная
            ProviderCard(
                title = "Groq · основная быстрая модель",
                howTo = """
1. Откройте https://console.groq.com/keys
2. Войдите через Google или почту
3. Нажмите Create API Key и дайте любое имя, например «nova»
4. Сразу скопируйте ключ: он начинается с gsk_ и больше не покажется
                """.trimIndent(),
                choice = ModelChoice.Groq,
                store = store,
            )

            // Gemini — запасная
            ProviderCard(
                title = "Gemini · запасная цепочка",
                howTo = """
1. Откройте https://aistudio.google.com/apikey
2. Войдите аккаунтом Google
3. Нажмите Create API key, выберите или создайте проект
4. Скопируйте ключ: он начинается с AIza
                """.trimIndent(),
                choice = ModelChoice.Gemini,
                store = store,
            )

            // GigaChat — без VPN
            ProviderCard(
                title = "GigaChat · бесплатно и без VPN (Россия)",
                howTo = """
1. Откройте https://developers.sber.ru/studio и войдите по Сбер ID
2. Создайте проект «GigaChat API» и примите соглашение
3. В проекте откройте «Настройки API» → «Получить ключ» и скопируйте Authorization key
4. Бесплатно 365 млн токенов на 12 месяцев — на обычные разговоры хватит с запасом
                """.trimIndent(),
                choice = ModelChoice.GigaChat,
                store = store,
            )

            Text(
                text = "Куда вставить: выберите модель выше → вставьте ключ → Сохранить. " +
                    "Можно оставить маршрут «Гибрид» и включить «Использовать ИИ-модель». " +
                    "Никому ключи не пересылайте. Groq и Gemini в некоторых странах открываются через VPN, " +
                    "GigaChat в России работает без него.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

private fun mb(bytes: Long): Long = bytes / 1_048_576

@Composable
private fun LocalModelCard(store: SettingsStore) {
    val context = LocalContext.current
    val state by LocalModel.state.collectAsState()
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf(store.localModelUrl()) }
    var auto by remember { mutableStateOf(store.autoFallback()) }
    LaunchedEffect(Unit) { LocalModel.refresh(context) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Локальная модель (офлайн)", style = MaterialTheme.typography.titleLarge)
            Text(
                "Работает на телефоне без интернета и без лимитов. Скачивается один раз " +
                    "(около 0,6 ГБ): лучше по Wi-Fi и при открытом приложении. Модель небольшая " +
                    "и отвечает проще облачных.",
                style = MaterialTheme.typography.bodyMedium,
            )
            when {
                state.downloading -> {
                    if (state.total > 0) {
                        LinearProgressIndicator(
                            progress = { (state.done.toFloat() / state.total).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text("${mb(state.done)} из ${mb(state.total)} МБ")
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text("Скачано ${mb(state.done)} МБ")
                    }
                    OutlinedButton(onClick = { LocalModel.cancel() }) { Text("Пауза") }
                }
                state.ready -> {
                    Text("✅ Модель скачана (${mb(LocalModel.sizeBytes(context))} МБ)")
                    OutlinedButton(onClick = { scope.launch { LocalModel.delete(context) } }) {
                        Text("Удалить модель")
                    }
                }
                else -> {
                    Button(onClick = {
                        store.setLocalModelUrl(url)
                        LocalModel.start(context, store.localModelUrl())
                    }) {
                        Text(if (LocalModel.hasPartial(context)) "Докачать" else "Скачать")
                    }
                }
            }
            state.error?.let {
                Text(text = it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text("Ссылка на модель (.litertlm)") },
                supportingText = { Text("Менять только если знаете, что делаете") },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Switch(
                    checked = auto,
                    onCheckedChange = {
                        auto = it
                        store.setAutoFallback(it)
                    },
                )
                Text(
                    "Если облако не отвечает, отвечать локальной моделью",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun ProviderCard(
    title: String,
    howTo: String,
    choice: ModelChoice,
    store: SettingsStore,
) {
    val initial = remember { store.config(choice) }
    var key by remember { mutableStateOf(initial.key) }
    var model by remember { mutableStateOf(initial.model) }
    var status by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(
                howTo,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = key,
                onValueChange = { key = it },
                label = { Text("API-ключ / Authorization key") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                label = { Text("Модель") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    store.save(choice, key, model)
                    status = "Сохранено"
                }) { Text("Сохранить") }
                OutlinedButton(
                    enabled = !checking && key.isNotBlank(),
                    onClick = {
                        store.save(choice, key, model)
                        checking = true
                        status = "Проверяю…"
                        scope.launch {
                            status = checkProvider(choice, key.trim(), model.trim())
                            checking = false
                        }
                    },
                ) { Text("Проверить") }
            }
            status?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}
