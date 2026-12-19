package app.nova.agent.data

import android.content.ContentValues
import android.content.Context
import app.nova.agent.ui.chat.ChatMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ChatSummary(val id: Long, val title: String, val updated: Long)

class ChatRepository(context: Context) {

    private val helper = ChatDb(context)

    suspend fun chats(): List<ChatSummary> = withContext(Dispatchers.IO) {
        helper.readableDatabase.rawQuery(
            "SELECT id, title, updated FROM chats ORDER BY updated DESC",
            null,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(ChatSummary(c.getLong(0), c.getString(1), c.getLong(2)))
                }
            }
        }
    }

    suspend fun messages(chatId: Long): List<ChatMessage> = withContext(Dispatchers.IO) {
        helper.readableDatabase.rawQuery(
            "SELECT id, text, from_user, is_error FROM messages WHERE chat_id = ? ORDER BY id",
            arrayOf(chatId.toString()),
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        ChatMessage(
                            id = c.getLong(0),
                            text = c.getString(1),
                            fromUser = c.getInt(2) == 1,
                            isError = c.getInt(3) == 1,
                        ),
                    )
                }
            }
        }
    }

    suspend fun createChat(title: String): Long = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("title", title)
            put("updated", System.currentTimeMillis())
        }
        helper.writableDatabase.insert("chats", null, values)
    }

    suspend fun addMessage(
        chatId: Long,
        text: String,
        fromUser: Boolean,
        isError: Boolean = false,
    ): Long = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("chat_id", chatId)
            put("text", text)
            put("from_user", if (fromUser) 1 else 0)
            put("is_error", if (isError) 1 else 0)
            put("created", now)
        }
        val id = db.insert("messages", null, values)
        val touch = ContentValues().apply { put("updated", now) }
        db.update("chats", touch, "id = ?", arrayOf(chatId.toString()))
        id
    }

    suspend fun updateMessage(id: Long, text: String, isError: Boolean) =
        withContext(Dispatchers.IO) {
            val values = ContentValues().apply {
                put("text", text)
                put("is_error", if (isError) 1 else 0)
            }
            helper.writableDatabase.update("messages", values, "id = ?", arrayOf(id.toString()))
            Unit
        }

    suspend fun deleteMessage(id: Long) = withContext(Dispatchers.IO) {
        helper.writableDatabase.delete("messages", "id = ?", arrayOf(id.toString()))
        Unit
    }

    suspend fun deleteChat(id: Long) = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.delete("messages", "chat_id = ?", arrayOf(id.toString()))
            db.delete("chats", "id = ?", arrayOf(id.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
