package com.kingai.assistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** تاریخچهٔ پیام‌های خصوصی تلگرام؛ محلی و جداگانه برای هر حساب. */
object TelegramMessageHistory {
    private const val PREFS = "telegram_message_history"
    private const val KEY = "items"
    private const val MAX_ITEMS = 300

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun read(context: Context): JSONArray =
        try { JSONArray(prefs(context).getString(KEY, "[]") ?: "[]") }
        catch (_: Exception) { JSONArray() }

    fun load(context: Context): List<TelegramAccountManager.IncomingMessage> {
        val array = read(context)
        val result = ArrayList<TelegramAccountManager.IncomingMessage>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val accountId = item.optString("account")
            if (accountId !in setOf(
                    TelegramAccountManager.ACCOUNT_ONE,
                    TelegramAccountManager.ACCOUNT_TWO,
                    TelegramAccountManager.ACCOUNT_THREE
                )) continue
            result.add(
                TelegramAccountManager.IncomingMessage(
                    accountId = accountId,
                    chatId = item.optLong("chat"),
                    messageId = item.optLong("id"),
                    sender = item.optString("sender", "مخاطب تلگرام"),
                    message = item.optString("message"),
                    date = item.optInt("date"),
                    autoReplySent = item.optBoolean("replied", false)
                )
            )
        }
        return result.takeLast(MAX_ITEMS)
    }

    @Synchronized
    fun add(context: Context, message: TelegramAccountManager.IncomingMessage) {
        val array = read(context)
        for (i in 0 until array.length()) {
            val old = array.optJSONObject(i) ?: continue
            if (old.optString("account") == message.accountId &&
                old.optLong("chat") == message.chatId &&
                old.optLong("id") == message.messageId) return
        }
        array.put(JSONObject().apply {
            put("account", message.accountId)
            put("chat", message.chatId)
            put("id", message.messageId)
            put("sender", message.sender)
            put("message", message.message)
            put("date", message.date)
            put("replied", message.autoReplySent)
        })
        val trimmed = JSONArray()
        val start = (array.length() - MAX_ITEMS).coerceAtLeast(0)
        for (i in start until array.length()) trimmed.put(array.get(i))
        prefs(context).edit().putString(KEY, trimmed.toString()).apply()
    }

    @Synchronized
    fun markAutoReplySent(context: Context, accountId: String, messageId: Long) {
        val array = read(context)
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            if (item.optString("account") == accountId &&
                item.optLong("id") == messageId) item.put("replied", true)
        }
        prefs(context).edit().putString(KEY, array.toString()).apply()
    }

    @Synchronized
    fun clearAccount(context: Context, accountId: String) {
        val old = read(context)
        val kept = JSONArray()
        for (i in 0 until old.length()) {
            val item = old.optJSONObject(i) ?: continue
            if (item.optString("account") != accountId) kept.put(item)
        }
        prefs(context).edit().putString(KEY, kept.toString()).apply()
    }
}
