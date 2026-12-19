package app.nova.agent.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class ChatDb(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "nova.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE chats (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "title TEXT NOT NULL, " +
                "updated INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE messages (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "chat_id INTEGER NOT NULL, " +
                "text TEXT NOT NULL, " +
                "from_user INTEGER NOT NULL, " +
                "is_error INTEGER NOT NULL DEFAULT 0, " +
                "created INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX idx_messages_chat ON messages(chat_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Пока миграций нет.
    }
}
