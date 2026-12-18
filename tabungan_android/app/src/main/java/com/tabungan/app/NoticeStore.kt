package com.tabungan.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class AppNotice(
    val id: String,
    val title: String,
    val message: String,
    val isWarning: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

object NoticeStore {
    private const val PREFS_NAME = "tabungan_notices_prefs"
    private const val KEY_LIST = "notices_json"
    private const val KEY_UNREAD = "unread_count"
    private const val MAX_NOTICES = 50

    fun load(context: Context): List<AppNotice> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_LIST, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        AppNotice(
                            id = obj.getString("id"),
                            title = obj.getString("title"),
                            message = obj.getString("message"),
                            isWarning = obj.optBoolean("isWarning", false),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun getUnreadCount(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_UNREAD, 0)
    }

    fun clearUnread(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putInt(KEY_UNREAD, 0).apply()
    }

    fun addOrUpdate(context: Context, notice: AppNotice) {
        val current = load(context).toMutableList()
        val isDuplicate = current.any { it.id == notice.id }
        current.removeAll { it.id == notice.id }
        current.add(0, notice)
        val trimmed = current.take(MAX_NOTICES)

        saveList(context, trimmed)
        if (!isDuplicate) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putInt(KEY_UNREAD, getUnreadCount(context) + 1).apply()
        }
    }

    fun remove(context: Context, noticeId: String): List<AppNotice> {
        val updated = load(context).filterNot { it.id == noticeId }
        saveList(context, updated)
        return updated
    }

    fun clearAll(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove(KEY_LIST)
            .putInt(KEY_UNREAD, 0)
            .apply()
    }

    private fun saveList(context: Context, list: List<AppNotice>) {
        val arr = JSONArray()
        list.forEach { n ->
            arr.put(
                JSONObject().apply {
                    put("id", n.id)
                    put("title", n.title)
                    put("message", n.message)
                    put("isWarning", n.isWarning)
                    put("createdAt", n.createdAt)
                }
            )
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_LIST, arr.toString()).apply()
    }
}
