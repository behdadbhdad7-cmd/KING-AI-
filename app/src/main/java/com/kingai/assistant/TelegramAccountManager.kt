
package com.kingai.assistant

import android.content.Context
import io.github.tdlibandroid.ktx.TdClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import org.drinkless.tdlib.TdApi
import java.io.File

class TelegramAccountManager private constructor(context: Context) {

    companion object {
        const val ACCOUNT_ONE = "account1"
        const val ACCOUNT_TWO = "account2"
        const val ACCOUNT_THREE = "account3"

        private fun isSupportedAccount(id: String): Boolean =
            id == ACCOUNT_ONE || id == ACCOUNT_TWO || id == ACCOUNT_THREE

        @Volatile
        private var instance: TelegramAccountManager? = null

        fun get(context: Context): TelegramAccountManager {
            return instance ?: synchronized(this) {
                instance ?: TelegramAccountManager(
                    context.applicationContext
                ).also { instance = it }
            }
        }
    }

    data class AccountInfo(
        val id: String,
        val name: String = "حساب تلگرام",
        val phone: String = "",
        val status: String = "اتصال برقرار نشده",
        val authorized: Boolean = false
    )

    data class IncomingMessage(
        val accountId: String,
        val chatId: Long,
        val messageId: Long,
        val sender: String,
        val message: String,
        val date: Int,
        val autoReplySent: Boolean = false
    )

    private val appContext = context.applicationContext

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO
    )

    private val clients = mutableMapOf<String, TdClient>()

    private val preferences = appContext.getSharedPreferences(
        "telegram_account_sessions",
        Context.MODE_PRIVATE
    )

    private val autoReplyPreferences = appContext.getSharedPreferences(
        "telegram_auto_reply",
        Context.MODE_PRIVATE
    )

    private val _accounts = MutableStateFlow(
        mapOf(
            ACCOUNT_ONE to AccountInfo(ACCOUNT_ONE),
            ACCOUNT_TWO to AccountInfo(ACCOUNT_TWO),
            ACCOUNT_THREE to AccountInfo(ACCOUNT_THREE)
        )
    )

    val accounts: StateFlow<Map<String, AccountInfo>> =
        _accounts.asStateFlow()

    private val _messages =
        MutableStateFlow<Map<String, List<IncomingMessage>>>(
            TelegramMessageHistory.load(appContext)
                .groupBy { it.accountId }
                .let { saved ->
                    mapOf(
                        ACCOUNT_ONE to saved[ACCOUNT_ONE].orEmpty(),
                        ACCOUNT_TWO to saved[ACCOUNT_TWO].orEmpty(),
                        ACCOUNT_THREE to saved[ACCOUNT_THREE].orEmpty()
                    )
                }
        )

    val messages: StateFlow<Map<String, List<IncomingMessage>>> =
        _messages.asStateFlow()

    private val replyLock = Any()
    private val processingChats = mutableSetOf<String>()

    init {
        restoreSavedAccounts()
    }

    private fun updateAccount(
        id: String,
        transform: (AccountInfo) -> AccountInfo
    ) {
        val current = _accounts.value[id] ?: return

        _accounts.value = _accounts.value.toMutableMap().apply {
            put(id, transform(current))
        }
    }

    private fun addIncomingMessage(message: IncomingMessage) {
        val current = _messages.value[message.accountId] ?: emptyList()

        if (current.any {
                it.chatId == message.chatId &&
                it.messageId == message.messageId
            }) return

        val updated = (current + message).takeLast(200)
        TelegramMessageHistory.add(appContext, message)

        _messages.value = _messages.value.toMutableMap().apply {
            put(message.accountId, updated)
        }
    }

    private fun markAutoReplySent(accountId: String, messageId: Long) {
        TelegramMessageHistory.markAutoReplySent(appContext, accountId, messageId)
        val current = _messages.value[accountId].orEmpty()
        _messages.value = _messages.value.toMutableMap().apply {
            put(accountId, current.map {
                if (it.messageId == messageId) it.copy(autoReplySent = true) else it
            })
        }
    }

    fun clearMessages(id: String) {
        if (!isSupportedAccount(id)) return
        TelegramMessageHistory.clearAccount(appContext, id)
        _messages.value = _messages.value.toMutableMap().apply {
            put(id, emptyList())
        }
    }

    fun setAutoReplyEnabled(id: String, enabled: Boolean) {
        if (!isSupportedAccount(id)) return

        autoReplyPreferences.edit()
            .putBoolean("enabled_$id", enabled)
            .apply()
    }

    fun isAutoReplyEnabled(id: String): Boolean {
        if (!isSupportedAccount(id)) return false

        return autoReplyPreferences.getBoolean("enabled_$id", false)
    }

    fun setAutoReplyText(id: String, value: String) {
        if (!isSupportedAccount(id)) return
        autoReplyPreferences.edit()
            .putString("reply_text_$id", value.trim().take(1000))
            .apply()
    }

    fun getAutoReplyText(id: String): String {
        if (!isSupportedAccount(id)) return ""
        return autoReplyPreferences.getString(
            "reply_text_$id",
            "سلام داداش، فعلاً آنلاین نیستم."
        ).orEmpty()
    }

    fun setAutoReplyCooldownMinutes(id: String, minutes: Int) {
        if (!isSupportedAccount(id)) return
        autoReplyPreferences.edit()
            .putInt("cooldown_minutes_$id", minutes.coerceIn(1, 1440))
            .apply()
    }

    fun getAutoReplyCooldownMinutes(id: String): Int {
        if (!isSupportedAccount(id)) return 5
        return autoReplyPreferences.getInt("cooldown_minutes_$id", 5)
    }

    private fun handleNewMessage(
        accountId: String,
        client: TdClient,
        update: TdApi.UpdateNewMessage
    ) {
        val message = update.message ?: return
        if (message.isOutgoing) return

        val content = message.content
        if (content !is TdApi.MessageText) return

        val text = content.text?.text?.trim().orEmpty()
        if (text.isBlank()) return

        scope.launch {
            try {
                val result = client.send(TdApi.GetChat(message.chatId))

                if (result !is TdApi.Chat) return@launch
                if (result.type !is TdApi.ChatTypePrivate) return@launch

                val sender = result.title
                    .takeIf { it.isNotBlank() }
                    ?: "مخاطب تلگرام"

                addIncomingMessage(
                    IncomingMessage(
                        accountId,
                        message.chatId,
                        message.id,
                        sender,
                        text,
                        message.date
                    )
                )

                sendAutoReply(
                    client,
                    accountId,
                    message.chatId,
                    message.id,
                    text
                )
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun sendAutoReply(
        client: TdClient,
        accountId: String,
        chatId: Long,
        messageId: Long,
        text: String
    ) {
        if (!isAutoReplyEnabled(accountId)) return

        val chatKey = "${accountId}_$chatId"
        synchronized(replyLock) {
            if (!processingChats.add(chatKey)) return
        }

        try {
            val lastMessageKey = "last_message_$chatKey"
            val previousMessageId = autoReplyPreferences.getLong(lastMessageKey, 0L)
            if (messageId <= previousMessageId) return

            val now = System.currentTimeMillis()
            val cooldownKey = "last_reply_at_$chatKey"
            val lastReplyAt = autoReplyPreferences.getLong(cooldownKey, 0L)
            val cooldownMs = getAutoReplyCooldownMinutes(accountId) * 60_000L
            if (lastReplyAt > 0L && now - lastReplyAt < cooldownMs) {
                autoReplyPreferences.edit()
                    .putLong(lastMessageKey, messageId)
                    .apply()
                return
            }

            val reply = getAutoReplyText(accountId).trim()
            if (reply.isBlank()) return

            val inputContent = TdApi.InputMessageText(
                TdApi.FormattedText(reply, null),
                null,
                true
            )
            val result = client.send(
                TdApi.SendMessage(chatId, null, null, null, null, inputContent)
            )

            if (result is TdApi.Message) {
                autoReplyPreferences.edit()
                    .putLong(lastMessageKey, messageId)
                    .putLong(cooldownKey, now)
                    .apply()
                markAutoReplySent(accountId, messageId)
            }
        } catch (_: Exception) {
        } finally {
            synchronized(replyLock) {
                processingChats.remove(chatKey)
            }
        }
    }

    fun rememberAccount(id: String) {
        if (!isSupportedAccount(id)) return

        val saved = preferences.getStringSet(
            "saved_account_ids",
            emptySet()
        )?.toMutableSet() ?: mutableSetOf()

        saved.add(id)

        preferences.edit()
            .putStringSet("saved_account_ids", saved)
            .apply()
    }

    private fun forgetAccount(id: String) {
        val saved = preferences.getStringSet(
            "saved_account_ids",
            emptySet()
        )?.toMutableSet() ?: mutableSetOf()

        saved.remove(id)

        preferences.edit()
            .putStringSet("saved_account_ids", saved)
            .apply()
    }

    private fun restoreSavedAccounts() {
        val saved = preferences.getStringSet(
            "saved_account_ids",
            emptySet()
        ) ?: emptySet()

        saved.forEach { id ->
            if (isSupportedAccount(id)) {
                startAccount(id)
            }
        }
    }

    fun startAccount(id: String): Boolean {
        if (!isSupportedAccount(id)) return false
        if (clients.containsKey(id)) return true

        val apiId = BuildConfig.TELEGRAM_API_ID.toIntOrNull()
            ?: run {
                updateAccount(id) {
                    it.copy(status = "API ID تنظیم نشده")
                }
                return false
            }

        val apiHash = BuildConfig.TELEGRAM_API_HASH

        if (apiHash.isBlank()) {
            updateAccount(id) {
                it.copy(status = "API HASH تنظیم نشده")
            }
            return false
        }

        return try {
            System.loadLibrary("tdjni")

            val directory = File(
                appContext.filesDir,
                "telegram_accounts/$id"
            )

            directory.mkdirs()

            val client = TdClient(
                filesDir = directory.absolutePath,
                verbosityLevel = 1,
                apiId = apiId,
                apiHash = apiHash
            )

            clients[id] = client

            updateAccount(id) {
                it.copy(status = "در حال اتصال به تلگرام...")
            }

            scope.launch {
                try {
                    client.updates.collect { update ->
                        when (update) {
                            is TdApi.UpdateAuthorizationState -> {
                                handleAuthorization(id, client, update)
                            }

                            is TdApi.UpdateNewMessage -> {
                                handleNewMessage(id, client, update)
                            }
                        }
                    }
                } catch (e: Exception) {
                    updateAccount(id) {
                        it.copy(
                            status = "خطا در دریافت اطلاعات: ${
                                e.message ?: "نامشخص"
                            }"
                        )
                    }
                }
            }

            client.init()
            rememberAccount(id)
            true

        } catch (e: Exception) {
            clients.remove(id)

            updateAccount(id) {
                it.copy(
                    status = "خطا: ${e.message ?: "اتصال ناموفق"}"
                )
            }

            false
        }
    }

    private fun handleAuthorization(
        id: String,
        client: TdClient,
        update: TdApi.UpdateAuthorizationState
    ) {
        when (update.authorizationState) {

            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                updateAccount(id) {
                    it.copy(status = "در حال آماده‌سازی...")
                }
            }

            is TdApi.AuthorizationStateWaitPhoneNumber -> {
                updateAccount(id) {
                    it.copy(
                        status = "منتظر شماره تلفن",
                        authorized = false
                    )
                }
            }

            is TdApi.AuthorizationStateWaitCode -> {
                updateAccount(id) {
                    it.copy(status = "کد تأیید ارسال شد")
                }
            }

            is TdApi.AuthorizationStateWaitPassword -> {
                updateAccount(id) {
                    it.copy(status = "منتظر رمز دومرحله‌ای")
                }
            }

            is TdApi.AuthorizationStateWaitEmailAddress -> {
                updateAccount(id) {
                    it.copy(status = "منتظر ایمیل تأیید")
                }
            }

            is TdApi.AuthorizationStateWaitEmailCode -> {
                updateAccount(id) {
                    it.copy(status = "منتظر کد ایمیل")
                }
            }

            is TdApi.AuthorizationStateWaitRegistration -> {
                updateAccount(id) {
                    it.copy(status = "نیازمند ثبت‌نام")
                }
            }

            is TdApi.AuthorizationStateReady -> {
                updateAccount(id) {
                    it.copy(
                        status = "متصل",
                        authorized = true
                    )
                }

                scope.launch {
                    try {
                        val me = client.send(TdApi.GetMe())

                        if (me is TdApi.User) {
                            val fullName = listOf(
                                me.firstName,
                                me.lastName
                            ).filter { it.isNotBlank() }
                                .joinToString(" ")

                            updateAccount(id) {
                                it.copy(
                                    name = fullName.ifBlank {
                                        "حساب تلگرام"
                                    },
                                    phone = me.phoneNumber,
                                    authorized = true,
                                    status = "متصل"
                                )
                            }
                        }
                    } catch (_: Exception) {
                    }
                }
            }

            is TdApi.AuthorizationStateClosed -> {
                updateAccount(id) {
                    it.copy(
                        status = "نشست بسته شد",
                        authorized = false
                    )
                }
            }

            else -> {
                updateAccount(id) {
                    it.copy(status = "در حال بررسی وضعیت...")
                }
            }
        }
    }

    fun submitPhone(id: String, phone: String) {
        val client = clients[id] ?: run {
            updateAccount(id) {
                it.copy(status = "خطا: اتصال حساب برقرار نیست")
            }
            return
        }

        val cleanPhone = phone.trim().replace(" ", "")

        if (
            !cleanPhone.startsWith("+") ||
            cleanPhone.length < 8 ||
            cleanPhone.drop(1).any { !it.isDigit() }
        ) {
            updateAccount(id) {
                it.copy(status = "شماره نامعتبر است؛ با کد کشور وارد کن")
            }
            return
        }

        updateAccount(id) {
            it.copy(status = "در حال ارسال شماره...")
        }

        scope.launch {
            try {
                val result = client.send(
                    TdApi.SetAuthenticationPhoneNumber(cleanPhone, null)
                )

                if (result is TdApi.Error) {
                    updateAccount(id) {
                        it.copy(
                            status = "خطای تلگرام ${result.code}: ${result.message}"
                        )
                    }
                }
            } catch (e: Exception) {
                updateAccount(id) {
                    it.copy(
                        status = "خطای ارسال شماره: ${
                            e.message ?: e.javaClass.simpleName
                        }"
                    )
                }
            }
        }
    }

    fun submitCode(id: String, code: String) {
        val client = clients[id] ?: return

        scope.launch {
            try {
                val result = client.send(
                    TdApi.CheckAuthenticationCode(code.trim())
                )

                if (result is TdApi.Error) {
                    updateAccount(id) {
                        it.copy(
                            status = "خطای کد ${result.code}: ${result.message}"
                        )
                    }
                }
            } catch (e: Exception) {
                updateAccount(id) {
                    it.copy(status = "خطای کد: ${e.message ?: "نامشخص"}")
                }
            }
        }
    }

    fun submitPassword(id: String, password: String) {
        val client = clients[id] ?: return

        scope.launch {
            try {
                val result = client.send(
                    TdApi.CheckAuthenticationPassword(password)
                )

                if (result is TdApi.Error) {
                    updateAccount(id) {
                        it.copy(
                            status = "خطای رمز ${result.code}: ${result.message}"
                        )
                    }
                }
            } catch (e: Exception) {
                updateAccount(id) {
                    it.copy(status = "خطای رمز: ${e.message ?: "نامشخص"}")
                }
            }
        }
    }

    fun submitEmail(id: String, email: String) {
        val client = clients[id] ?: return

        scope.launch {
            try {
                val result = client.send(
                    TdApi.SetAuthenticationEmailAddress(email.trim())
                )

                if (result is TdApi.Error) {
                    updateAccount(id) {
                        it.copy(
                            status = "خطای ایمیل ${result.code}: ${result.message}"
                        )
                    }
                }
            } catch (e: Exception) {
                updateAccount(id) {
                    it.copy(status = "خطای ایمیل: ${e.message ?: "نامشخص"}")
                }
            }
        }
    }

    fun submitEmailCode(id: String, code: String) {
        val client = clients[id] ?: return

        scope.launch {
            try {
                val result = client.send(
                    TdApi.CheckAuthenticationEmailCode(
                        TdApi.EmailAddressAuthenticationCode(code.trim())
                    )
                )

                if (result is TdApi.Error) {
                    updateAccount(id) {
                        it.copy(
                            status = "خطای کد ایمیل ${result.code}: ${result.message}"
                        )
                    }
                }
            } catch (e: Exception) {
                updateAccount(id) {
                    it.copy(
                        status = "خطای کد ایمیل: ${e.message ?: "نامشخص"}"
                    )
                }
            }
        }
    }

    fun closeAccount(id: String) {
        if (!isSupportedAccount(id)) return

        clients.remove(id)?.let {
            try {
                it.close()
            } catch (_: Exception) {
            }
        }

        updateAccount(id) {
            it.copy(
                status = "اتصال قطع شد؛ نشست ذخیره است",
                authorized = false
            )
        }
    }

    fun logoutAccount(id: String) {
        if (!isSupportedAccount(id)) return

        val client = clients[id]

        scope.launch {
            try {
                client?.send(TdApi.LogOut())
            } catch (_: Exception) {
            }

            clients.remove(id)?.let {
                try {
                    it.close()
                } catch (_: Exception) {
                }
            }

            forgetAccount(id)
            clearMessages(id)

            updateAccount(id) {
                AccountInfo(id).copy(status = "از تلگرام خارج شد")
            }
        }
    }

    fun removeAccount(id: String) {
        if (!isSupportedAccount(id)) return

        forgetAccount(id)

        val client = clients[id]

        scope.launch {
            try {
                client?.send(TdApi.LogOut())
            } catch (_: Exception) {
            }

            clients.remove(id)?.let {
                try {
                    it.close()
                } catch (_: Exception) {
                }
            }

            val directory = File(
                appContext.filesDir,
                "telegram_accounts/$id"
            )

            try {
                directory.deleteRecursively()
            } catch (_: Exception) {
            }

            clearMessages(id)

            updateAccount(id) {
                AccountInfo(id)
            }
        }
    }

    fun dispose() {
        clients.values.toList().forEach {
            try {
                it.close()
            } catch (_: Exception) {
            }
        }

        clients.clear()
        scope.cancel()
    }
}
