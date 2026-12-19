package app.nova.agent.llm

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import app.nova.agent.ui.components.ModelChoice

data class ProviderConfig(val key: String, val model: String)

class SettingsStore(context: Context) {
    private val prefs: SharedPreferences = createPrefs(context.applicationContext)

    fun config(choice: ModelChoice): ProviderConfig = ProviderConfig(
        key = prefs.getString("${choice.name}_key", "").orEmpty(),
        model = prefs.getString("${choice.name}_model", null) ?: defaultModel(choice),
    )

    fun save(choice: ModelChoice, key: String, model: String) {
        prefs.edit()
            .putString("${choice.name}_key", key.trim())
            .putString("${choice.name}_model", model.trim().ifEmpty { defaultModel(choice) })
            .apply()
    }

    fun selectedModel(): ModelChoice {
        val name = prefs.getString("selected_model", null)
        return ModelChoice.values().firstOrNull { it.name == name } ?: ModelChoice.Gemini
    }

    fun setSelectedModel(choice: ModelChoice) {
        prefs.edit().putString("selected_model", choice.name).apply()
    }

    fun localModelUrl(): String =
        prefs.getString("local_model_url", null)?.takeIf { it.isNotBlank() } ?: LocalModel.DEFAULT_URL

    fun setLocalModelUrl(url: String) {
        prefs.edit().putString("local_model_url", url.trim()).apply()
    }

    fun autoFallback(): Boolean = prefs.getBoolean("auto_fallback", true)

    fun setAutoFallback(enabled: Boolean) {
        prefs.edit().putBoolean("auto_fallback", enabled).apply()
    }

    fun customInstructions(): String = prefs.getString("custom_instructions", "").orEmpty()

    fun setCustomInstructions(text: String) {
        prefs.edit().putString("custom_instructions", text.trim().take(1000)).apply()
    }

    companion object {
        fun defaultModel(choice: ModelChoice): String = when (choice) {
            ModelChoice.Gemini -> "gemini-3.5-flash-lite"
            ModelChoice.Groq -> "llama-3.3-70b-versatile"
            ModelChoice.OpenRouter -> "meta-llama/llama-3.3-70b-instruct:free"
            ModelChoice.Local -> ""
        }

        private fun createPrefs(context: Context): SharedPreferences = try {
            val masterKey = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            EncryptedSharedPreferences.create(
                context,
                "nova_secure_prefs",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        } catch (e: Exception) {
            context.getSharedPreferences("nova_prefs_fallback", Context.MODE_PRIVATE)
        }
    }
}
