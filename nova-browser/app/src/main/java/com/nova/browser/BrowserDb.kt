package com.nova.browser

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class Entry(val id: Long, val title: String, val url: String, val time: Long, val subtitle: String = "")

class BrowserDb(context: Context) : SQLiteOpenHelper(context, "nova.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE bookmarks (id INTEGER PRIMARY KEY AUTOINCREMENT, url TEXT UNIQUE NOT NULL, title TEXT NOT NULL, time INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE history (id INTEGER PRIMARY KEY AUTOINCREMENT, url TEXT NOT NULL, title TEXT NOT NULL, time INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX idx_history_time ON history(time DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS bookmarks")
        db.execSQL("DROP TABLE IF EXISTS history")
        onCreate(db)
    }

    fun addBookmark(url: String, title: String) {
        val cv = ContentValues().apply {
            put("url", url)
            put("title", title)
            put("time", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("bookmarks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun removeBookmark(url: String) {
        writableDatabase.delete("bookmarks", "url = ?", arrayOf(url))
    }

    fun isBookmarked(url: String): Boolean =
        readableDatabase.rawQuery("SELECT 1 FROM bookmarks WHERE url = ?", arrayOf(url)).use { it.count > 0 }

    fun bookmarks(): List<Entry> = query("bookmarks", "time DESC")

    fun addHistory(url: String, title: String) {
        if (url.startsWith("file://") || url.startsWith("data:")) return
        val cv = ContentValues().apply {
            put("url", url)
            put("title", title)
            put("time", System.currentTimeMillis())
        }
        writableDatabase.insert("history", null, cv)
    }

    fun history(filter: String = ""): List<Entry> {
        return if (filter.isBlank()) {
            query("history", "time DESC", 300)
        } else {
            val like = "%$filter%"
            readableDatabase.rawQuery(
                "SELECT id, title, url, time FROM history WHERE title LIKE ? OR url LIKE ? ORDER BY time DESC LIMIT 300",
                arrayOf(like, like)
            ).use { c -> buildList {
                while (c.moveToNext()) add(Entry(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3)))
            } }
        }
    }

    fun deleteEntry(table: String, id: Long) {
        require(table == "bookmarks" || table == "history")
        writableDatabase.delete(table, "id = ?", arrayOf(id.toString()))
    }

    fun clearTable(table: String) {
        require(table == "bookmarks" || table == "history")
        writableDatabase.delete(table, null, null)
    }

    private fun query(table: String, order: String, limit: Int = 500): List<Entry> =
        readableDatabase.rawQuery(
            "SELECT id, title, url, time FROM $table ORDER BY $order LIMIT $limit", null
        ).use { c -> buildList {
            while (c.moveToNext()) add(Entry(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3)))
        } }
}
