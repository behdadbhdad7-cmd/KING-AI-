package com.kingai.assistant

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** تنها پیام‌رسان فعال KING AI در حال حاضر: تلگرام */
class MessengerHubActivity : Activity() {
    private val green = 0xFF39FF14.toInt()
    private val bg = 0xFF020604.toInt()
    private val muted = 0xFFA9CDB4.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(22), dp(22), dp(22), dp(22))
            setBackgroundColor(bg)
        }
        val back = TextView(this).apply {
            text = "‹   بازگشت"
            textSize = 17f
            setTextColor(green)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.RIGHT
            setOnClickListener { finish() }
        }
        root.addView(back, LinearLayout.LayoutParams(-1, -2))

        val logo = ImageView(this).apply {
            setImageResource(R.drawable.king_ai_brain_icon)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        root.addView(logo, LinearLayout.LayoutParams(dp(112), dp(112)).apply {
            topMargin = dp(38)
        })
        root.addView(TextView(this).apply {
            text = "مدیریت حساب تلگرام"
            textSize = 22f
            setTextColor(green)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })
        root.addView(TextView(this).apply {
            text = "اتصال، افزودن و مدیریت نشست‌های تلگرام در KING AI"
            textSize = 13f
            setTextColor(muted)
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(9) })

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(22), dp(20), dp(22))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFF10251A.toInt(), 0xFF07130C.toInt())
            ).apply {
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), 0xFF39FF14.toInt())
            }
        }
        card.addView(TextView(this).apply {
            text = "TELEGRAM"
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        })
        card.addView(TextView(this).apply {
            text = "مدیریت حساب‌های متصل و ورود به حساب جدید"
            textSize = 12f
            setTextColor(muted)
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        val button = TextView(this).apply {
            text = "ورود به مدیریت حساب‌های تلگرام  ←"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(0xFF031006.toInt())
            setPadding(dp(14), dp(16), dp(14), dp(16))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(green)
            }
            setOnClickListener {
                startActivity(Intent(this@MessengerHubActivity, TelegramAccountsActivity::class.java))
            }
        }
        card.addView(button, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(22) })
        root.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(34) })
        setContentView(root)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
