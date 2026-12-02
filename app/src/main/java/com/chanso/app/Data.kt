package com.chanso.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

const val PREFS = "chanso"
const val KEY_ON = "enabled"

data class Rule(val id: Long, val pattern: String, val enabled: Boolean)
data class LogItem(val id: Long, val number: String, val pattern: String, val time: Long)

/** Chuẩn hóa về dạng nội địa: +84xxx / 0084xxx -> 0xxx, bỏ khoảng trắng, dấu chấm, gạch. */
fun normalize(raw: String): String {
    val t = raw.trim()
    var s = (if (t.startsWith("+")) "+" else "") + t.filter { it.isDigit() }
    if (s.startsWith("+84")) s = "0" + s.drop(3)
    else if (s.startsWith("0084")) s = "0" + s.drop(4)
    return s
}

class Db private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "chanso.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE rules(id INTEGER PRIMARY KEY AUTOINCREMENT, pattern TEXT NOT NULL UNIQUE, enabled INTEGER NOT NULL DEFAULT 1)")
        db.execSQL("CREATE TABLE logs(id INTEGER PRIMARY KEY AUTOINCREMENT, number TEXT NOT NULL, pattern TEXT NOT NULL, time INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    companion object {
        @Volatile private var inst: Db? = null
        fun get(ctx: Context): Db = inst ?: synchronized(this) {
            inst ?: Db(ctx.applicationContext).also { inst = it }
        }
    }

    fun addRule(pattern: String): Boolean {
        val cv = ContentValues().apply { put("pattern", pattern); put("enabled", 1) }
        return writableDatabase.insertWithOnConflict("rules", null, cv, SQLiteDatabase.CONFLICT_IGNORE) != -1L
    }

    fun rules(): List<Rule> {
        val out = mutableListOf<Rule>()
        readableDatabase.rawQuery("SELECT id, pattern, enabled FROM rules ORDER BY id DESC", null).use { c ->
            while (c.moveToNext()) out.add(Rule(c.getLong(0), c.getString(1), c.getInt(2) == 1))
        }
        return out
    }

    fun setEnabled(id: Long, on: Boolean) {
        writableDatabase.execSQL("UPDATE rules SET enabled=? WHERE id=?", arrayOf<Any>(if (on) 1 else 0, id))
    }

    fun deleteRule(id: Long) {
        writableDatabase.delete("rules", "id=?", arrayOf(id.toString()))
    }

    /** Trả về đầu số khớp (đang bật) nếu số gọi đến bắt đầu bằng đầu số đó, ngược lại null. */
    fun match(number: String): String? {
        val n = normalize(number)
        readableDatabase.rawQuery("SELECT pattern FROM rules WHERE enabled=1", null).use { c ->
            while (c.moveToNext()) {
                val p = c.getString(0)
                if (n.startsWith(p)) return p
            }
        }
        return null
    }

    fun addLog(number: String, pattern: String) {
        val w = writableDatabase
        val cv = ContentValues().apply {
            put("number", number); put("pattern", pattern); put("time", System.currentTimeMillis())
        }
        w.insert("logs", null, cv)
        w.execSQL("DELETE FROM logs WHERE id NOT IN (SELECT id FROM logs ORDER BY id DESC LIMIT 1000)")
    }

    fun logs(): List<LogItem> {
        val out = mutableListOf<LogItem>()
        readableDatabase.rawQuery("SELECT id, number, pattern, time FROM logs ORDER BY id DESC", null).use { c ->
            while (c.moveToNext()) out.add(LogItem(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3)))
        }
        return out
    }

    fun clearLogs() {
        writableDatabase.delete("logs", null, null)
    }
}
