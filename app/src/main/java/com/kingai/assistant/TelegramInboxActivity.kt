package com.kingai.assistant

import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class TelegramInboxActivity : ComponentActivity() {
    private lateinit var list: LinearLayout
    private lateinit var manager: TelegramAccountManager
    private lateinit var countLabel: TextView
    private val screenScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        manager = TelegramAccountManager.get(this)
        window.statusBarColor = Color.rgb(3, 10, 6)
        window.navigationBarColor = Color.rgb(3, 10, 6)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(Color.rgb(3, 10, 6))
            setPadding(dp(16), dp(22), dp(16), dp(14))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val mark = TextView(this).apply {
            text = "K"
            textSize = 23f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.BLACK)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Neon.GREEN)
            }
        }
        header.addView(mark, LinearLayout.LayoutParams(dp(46), dp(46)))
        val titleColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(11), 0, 0, 0)
        }
        titleColumn.addView(TextView(this).apply {
            text = "تاریخچه تلگرام"
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Neon.GREEN)
        })
        titleColumn.addView(TextView(this).apply {
            text = "پیام‌های خصوصی ذخیره‌شده روی دستگاه"
            textSize = 12f
            setTextColor(0xFF9FB8A7.toInt())
            setPadding(0, dp(3), 0, 0)
        })
        header.addView(titleColumn)
        root.addView(header)

        countLabel = TextView(this).apply {
            textSize = 12f
            setTextColor(0xFFB8D5C2.toInt())
            setPadding(dp(2), dp(14), 0, dp(10))
        }
        root.addView(countLabel)

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val refresh = NeonButton(this, "به‌روزرسانی", true)
        refresh.setOnClickListener { renderMessages(manager.messages.value) }
        val clear = NeonButton(this, "پاک‌کردن تاریخچه", false)
        clear.setOnClickListener {
            android.app.AlertDialog.Builder(this)
                .setTitle("پاک‌کردن تاریخچه")
                .setMessage("پیام‌های ذخیره‌شدهٔ هر سه حساب از این دستگاه پاک شوند؟")
                .setNegativeButton("لغو", null)
                .setPositiveButton("پاک کن") { _, _ ->
                    listOf(
                        TelegramAccountManager.ACCOUNT_ONE,
                        TelegramAccountManager.ACCOUNT_TWO,
                        TelegramAccountManager.ACCOUNT_THREE
                    ).forEach { manager.clearMessages(it) }
                    renderMessages(manager.messages.value)
                }.show()
        }
        actions.addView(refresh, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginEnd = dp(6) })
        actions.addView(clear, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginStart = dp(6) })
        root.addView(actions)

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
        }
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, dp(8))
        }
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(3) })
        setContentView(root)

        screenScope.launch {
            manager.messages.collect { renderMessages(it) }
        }
    }

    private fun renderMessages(all: Map<String, List<TelegramAccountManager.IncomingMessage>>) {
        list.removeAllViews()
        val messages = all.values.flatten().sortedByDescending { it.date }
        countLabel.text = "تعداد پیام‌های ذخیره‌شده: ${messages.size}"
        if (messages.isEmpty()) {
            val empty = TextView(this).apply {
                text = "هنوز پیامی در تاریخچه ذخیره نشده است. حساب تلگرام را متصل نگه دار."
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(0xFFB5C9BC.toInt())
                setPadding(dp(18), dp(36), dp(18), dp(36))
                background = cardBackground()
            }
            list.addView(empty, LinearLayout.LayoutParams(-1, -2))
            return
        }
        messages.forEach { item ->
            val accountName = when (item.accountId) {
                TelegramAccountManager.ACCOUNT_ONE -> "حساب اول"
                TelegramAccountManager.ACCOUNT_TWO -> "حساب دوم"
                else -> "حساب سوم"
            }
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(15), dp(14), dp(15), dp(14))
                background = cardBackground()
                elevation = dp(2).toFloat()
            }
            val top = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val avatar = TextView(this).apply {
                text = (item.sender.trim().firstOrNull()?.toString() ?: "؟").uppercase(Locale.getDefault())
                textSize = 17f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.BLACK)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Neon.GREEN)
                }
            }
            top.addView(avatar, LinearLayout.LayoutParams(dp(42), dp(42)))
            val identity = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), 0, 0, 0)
            }
            identity.addView(TextView(this).apply {
                text = item.sender.ifBlank { "کاربر تلگرام" }
                textSize = 16f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
            })
            identity.addView(TextView(this).apply {
                text = accountName
                textSize = 11f
                setTextColor(Neon.GREEN)
                setPadding(0, dp(3), 0, 0)
            })
            top.addView(identity, LinearLayout.LayoutParams(0, -2, 1f))
            card.addView(top)

            val message = TextView(this).apply {
                text = item.message
                textSize = 15f
                setTextColor(0xFFE4F1E8.toInt())
                setTextDirection(TextView.TEXT_DIRECTION_FIRST_STRONG)
                setLineSpacing(dp(2).toFloat(), 1.08f)
                setPadding(0, dp(13), 0, dp(8))
            }
            card.addView(message)

            val footer = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val dateText = try {
                SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.getDefault())
                    .format(Date(item.date.toLong() * 1000L))
            } catch (_: Exception) { "" }
            footer.addView(TextView(this).apply {
                text = dateText
                textSize = 10f
                setTextColor(0xFF91A99A.toInt())
            }, LinearLayout.LayoutParams(0, -2, 1f))
            val status = TextView(this).apply {
                text = if (item.autoReplySent) "پاسخ خودکار ارسال شد" else "پاسخ خودکار ارسال نشد"
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (item.autoReplySent) Neon.GREEN else 0xFFFFC56B.toInt())
                setPadding(dp(9), dp(6), dp(9), dp(6))
                background = GradientDrawable().apply {
                    cornerRadius = dp(20).toFloat()
                    setColor(if (item.autoReplySent) 0x2228D878 else 0x22FFC56B)
                    setStroke(dp(1), if (item.autoReplySent) 0x6640D987 else 0x66FFC56B)
                }
            }
            footer.addView(status)
            card.addView(footer)
            list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(11) })
        }
    }

    private fun cardBackground() = GradientDrawable().apply {
        cornerRadius = dp(18).toFloat()
        setColor(Color.rgb(12, 27, 19))
        setStroke(dp(1), 0x8840D987.toInt())
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        screenScope.cancel()
        super.onDestroy()
    }
}