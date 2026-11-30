package com.kingai.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.Switch
import androidx.activity.ComponentActivity

/** مدیریت مجوزهای واقعی اندروید و مجوزهای داخلی دستیار. */
class AgentPermissionsActivity : ComponentActivity() {
    private lateinit var host: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyNeonWindow()
        val (root, content) = neonScreen(this)
        content.addView(topBar(this, "مجوزهای گوشی و دستیار KING AI"), vlp(0))
        content.addView(
            label(this, "وضعیت مجوزهای گوشی را ببین و برای تغییر آن‌ها وارد تنظیمات رسمی اندروید شو.", 13f, Neon.TEXT_DIM),
            vlp(12)
        )
        host = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(host, vlp(0))
        setContentView(root)
        render()
    }

    override fun onResume() {
        super.onResume()
        if (::host.isInitialized) render()
    }

    private fun has(permission: String): Boolean =
        if (Build.VERSION.SDK_INT < 23) true
        else checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun openAppPermissionSettings() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }

    private fun openOverlaySettings() {
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } catch (_: Exception) {
            openAppPermissionSettings()
        }
    }

    private fun addSystemPermission(
        title: String,
        detail: String,
        granted: Boolean,
        action: () -> Unit
    ) {
        val card = neonCard(this)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val textColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        textColumn.addView(label(this, title, 15f, Neon.GREEN, true))
        textColumn.addView(label(this, detail, 12f, Neon.TEXT_DIM), vlp(5))
        row.addView(textColumn, LinearLayout.LayoutParams(0, -2, 1f))
        val status = label(
            this,
            if (granted) "روشن" else "خاموش",
            12f,
            if (granted) Neon.GREEN else 0xFFFFB36B.toInt(),
            true
        )
        row.addView(status)
        card.addView(row)
        val button = NeonButton(this, if (granted) "مدیریت مجوز" else "فعال‌سازی / مدیریت", true)
        button.setOnClickListener { action() }
        card.addView(button, vlp(12))
        host.addView(card, vlp(10))
    }

    private fun render() {
        host.removeAllViews()
        host.addView(label(this, "مجوزهای خود گوشی", 17f, Neon.GREEN, true), vlp(8))
        addSystemPermission(
            "دوربین",
            "برای گرفتن عکس و استفاده از دوربین",
            has(Manifest.permission.CAMERA),
            ::openAppPermissionSettings
        )
        addSystemPermission(
            "میکروفون",
            "برای قابلیت‌هایی که به ضبط صدا نیاز دارند",
            has(Manifest.permission.RECORD_AUDIO),
            ::openAppPermissionSettings
        )
        val notificationsGranted = Build.VERSION.SDK_INT < 33 ||
            has(Manifest.permission.POST_NOTIFICATIONS)
        addSystemPermission(
            "اعلان‌ها",
            "برای نمایش اعلان‌های برنامه",
            notificationsGranted,
            ::openAppPermissionSettings
        )
        addSystemPermission(
            "نمایش روی برنامه‌های دیگر",
            "برای پنل شناور KING AI",
            Settings.canDrawOverlays(this),
            ::openOverlaySettings
        )
        val settingsButton = NeonButton(this, "بازکردن صفحه تنظیمات همه مجوزها", false)
        settingsButton.setOnClickListener { openAppPermissionSettings() }
        host.addView(settingsButton, vlp(12))

        host.addView(label(this, "مجوزهای داخلی دستیار", 17f, Neon.GREEN, true), vlp(22))
        host.addView(
            label(this, "این کلیدها فقط اجازه استفاده KING AI از قابلیت‌های داخلی را کنترل می‌کنند؛ مجوزهای سیستمی بالا همچنان باید در اندروید تأیید شوند.", 12f, Neon.TEXT_DIM),
            vlp(7)
        )
        val engine = AgentEngine(this)
        AgentPermission.values().forEach { permission ->
            val card = neonCard(this)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            texts.addView(label(this, permission.title, 15f, Neon.GREEN, true))
            texts.addView(label(this, permission.detail, 12f, Neon.TEXT_DIM), vlp(5))
            row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
            val toggle = Switch(this).apply {
                isChecked = engine.isEnabled(permission)
                text = if (isChecked) "روشن" else "خاموش"
                setOnCheckedChangeListener { _, checked ->
                    engine.setEnabled(permission, checked)
                    text = if (checked) "روشن" else "خاموش"
                }
            }
            row.addView(toggle)
            card.addView(row)
            if (permission.risk == AgentRisk.SENSITIVE || permission.risk == AgentRisk.DESTRUCTIVE) {
                card.addView(
                    label(this, "توجه: فعال‌بودن این گزینه، تأیید همان عملیات را حذف نمی‌کند.", 11f, Neon.TEXT_DIM),
                    vlp(8)
                )
            }
            host.addView(card, vlp(10))
        }

        val traceCard = neonCard(this)
        traceCard.addView(label(this, "گزارش فعالیت‌های Agent", 15f, Neon.GREEN, true))
        val trace = engine.traceSnapshot().takeLast(12).asReversed()
        traceCard.addView(
            label(this, if (trace.isEmpty()) "هنوز فعالیتی ثبت نشده است." else trace.joinToString("\\n"), 11f, Neon.TEXT_DIM),
            vlp(8)
        )
        host.addView(traceCard, vlp(12))
    }
}
