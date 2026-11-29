package com.kingai.assistant

import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Optional in-app updater. The APK must be published as a GitHub Release asset
 * named KING-AI.apk and signed with the same signing key as the installed app.
 */
object UpdateManager {
    private const val MANIFEST_URL =
        "https://raw.githubusercontent.com/behdadbhdad7-cmd/KING-AI-/main/update.json"
    private const val APK_FILE = "KING-AI-update.apk"
    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    fun checkAndPrompt(activity: HomeActivity, force: Boolean = false) {
        executor.execute {
            val info = try {
                val connection = (URL(MANIFEST_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 12000
                    requestMethod = "GET"
                    setRequestProperty("Cache-Control", "no-cache")
                }
                try {
                    if (connection.responseCode !in 200..299) return@execute
                    JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                } finally {
                    connection.disconnect()
                }
            } catch (_: Exception) {
                return@execute
            }

            val latestCode = info.optInt("versionCode", 0)
            val latestName = info.optString("versionName", "")
            val apkUrl = info.optString("apkUrl", "")
            val notes = info.optString("releaseNotes", "بهبود عملکرد و امکانات برنامه")
            if (latestCode <= BuildConfig.VERSION_CODE || latestName.isBlank() ||
                !apkUrl.startsWith("https://") || !apkUrl.endsWith(".apk", true)) {
                if (force) main.post {
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        AlertDialog.Builder(activity)
                            .setMessage("در حال حاضر نسخه جدیدی پیدا نشد.")
                            .setPositiveButton("باشه", null)
                            .show()
                    }
                }
                return@execute
            }

            main.post {
                if (activity.isFinishing || activity.isDestroyed) return@post
                showUpdateDialog(activity, latestName, notes, apkUrl)
            }
        }
    }


    private fun showUpdateDialog(
        activity: HomeActivity,
        versionName: String,
        releaseNotes: String,
        apkUrl: String
    ) {
        val density = activity.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        fun makeText(value: String, size: Float, color: Int, bold: Boolean = false) =
            TextView(activity).apply {
                text = value
                textSize = size
                setTextColor(color)
                if (bold) typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.RIGHT
                textDirection = android.view.View.TEXT_DIRECTION_RTL
                setLineSpacing(dp(3).toFloat(), 1.05f)
            }

        val panel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(18))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFF10251A.toInt(), 0xFF07110B.toInt())
            ).apply {
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1), 0xFF39FF14.toInt())
            }
        }
        panel.addView(makeText("KINGTEST", 22f, 0xFF39FF14.toInt(), true).apply {
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, -2))
        panel.addView(makeText("نسخه جدید آماده نصب است", 14f, Color.WHITE).apply {
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(5) })

        val version = TextView(activity).apply {
            text = "نسخه  $versionName"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFFB8FFB0.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(30).toFloat()
                setColor(0x2239FF14)
                setStroke(dp(1), 0x8839FF14.toInt())
            }
        }
        panel.addView(version, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(14)
        })
        panel.addView(makeText("✨  تغییرات این به‌روزرسانی", 15f, 0xFF39FF14.toInt(), true),
            LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(18)
                bottomMargin = dp(8)
            })

        val notesBox = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(0xFF0B1A11.toInt())
            }
        }
        releaseNotes.lines().map { it.trim() }.filter { it.isNotBlank() }.forEach { line ->
            val clean = line.removePrefix("•").removePrefix("-").trim()
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutDirection = android.view.View.LAYOUT_DIRECTION_RTL
            }
            row.addView(makeText("✓", 15f, 0xFF39FF14.toInt(), true).apply {
                gravity = Gravity.CENTER
            }, LinearLayout.LayoutParams(dp(24), -2))
            row.addView(makeText(clean, 13f, 0xFFE5F3E8.toInt()),
                LinearLayout.LayoutParams(0, -2, 1f))
            notesBox.addView(row, LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(5)
                bottomMargin = dp(5)
            })
        }
        panel.addView(android.widget.ScrollView(activity).apply {
            isFillViewport = false
            overScrollMode = android.view.View.OVER_SCROLL_IF_CONTENT_SCROLLS
            addView(notesBox)
        }, LinearLayout.LayoutParams(-1, dp(190)).apply { topMargin = dp(2) })
        panel.addView(makeText("برای دریافت نسخه جدید، گزینه «به‌روزرسانی» را بزنید.",
            12f, 0xFFA9CDB4.toInt()).apply {
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })

        val dialog = AlertDialog.Builder(activity)
            .setView(panel)
            .setPositiveButton("به‌روزرسانی", null)
            .setNegativeButton("بعداً", null)
            .setCancelable(true)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.apply {
                setTextColor(0xFF07110B.toInt())
                background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(0xFF39FF14.toInt())
                }
                setOnClickListener {
                    dialog.dismiss()
                    downloadAndInstall(activity, apkUrl)
                }
            }
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(0xFFB8D5BF.toInt())
        }
        dialog.show()
    }

    private fun downloadAndInstall(activity: HomeActivity, apkUrl: String) {
        try {
            val request = DownloadManager.Request(Uri.parse(apkUrl))
                .setTitle("دانلود بروزرسانی KINGTEST")
                .setDescription("فایل بروزرسانی در پس‌زمینه دریافت می‌شود")
                .setMimeType("application/vnd.android.package-archive")
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(activity, Environment.DIRECTORY_DOWNLOADS, APK_FILE)
            val manager = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val downloadId = manager.enqueue(request)
            activity.getSharedPreferences("king_update", Context.MODE_PRIVATE)
                .edit().putLong("download_id", downloadId).apply()
            android.widget.Toast.makeText(
                activity,
                "دانلود شروع شد. پس از پایان دانلود، دوباره برنامه را باز کن تا نصب نسخه جدید انجام شود.",
                android.widget.Toast.LENGTH_LONG
            ).show()
        } catch (_: Exception) {
            showError(activity, "شروع دانلود بروزرسانی ممکن نشد.")
        }
    }

    private fun installDownloaded(activity: HomeActivity) {
        val apk = File(activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), APK_FILE)
        if (!apk.isFile || apk.length() < 1024) {
            showError(activity, "فایل بروزرسانی معتبر یا کامل نیست.")
            return
        }
        if (android.os.Build.VERSION.SDK_INT >= 26 &&
            !activity.packageManager.canRequestPackageInstalls()) {
            AlertDialog.Builder(activity)
                .setTitle("اجازه نصب بروزرسانی")
                .setMessage("برای نصب نسخه جدید، اجازه نصب برنامه از KINGTEST را در تنظیمات اندروید فعال کن.")
                .setPositiveButton("رفتن به تنظیمات") { _, _ ->
                    activity.getSharedPreferences("king_update", Context.MODE_PRIVATE)
                        .edit().putBoolean("awaiting_install_permission", true).apply()
                    activity.startActivity(
                        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + activity.packageName))
                    )
                }
                .setNegativeButton("بعداً", null)
                .show()
            return
        }
        try {
            val uri = FileProvider.getUriForFile(
                activity, activity.packageName + ".fileprovider", apk
            )
            activity.getSharedPreferences("king_update", Context.MODE_PRIVATE)
                .edit().remove("download_id").remove("awaiting_install_permission").apply()
            val install = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activity.startActivity(install)
        } catch (_: Exception) {
            showError(activity, "بازکردن نصب‌کننده اندروید ناموفق بود.")
        }
    }

    fun resumePendingInstall(activity: HomeActivity) {
        val prefs = activity.getSharedPreferences("king_update", Context.MODE_PRIVATE)
        if (prefs.getBoolean("awaiting_install_permission", false)) {
            if (android.os.Build.VERSION.SDK_INT < 26 ||
                activity.packageManager.canRequestPackageInstalls()) {
                installDownloaded(activity)
                return
            }
        }

        val downloadId = prefs.getLong("download_id", -1L)
        if (downloadId <= 0L) return
        try {
            val manager = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val cursor = manager.query(DownloadManager.Query().setFilterById(downloadId))
            cursor?.use {
                if (!it.moveToFirst()) return
                when (it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                    DownloadManager.STATUS_SUCCESSFUL -> installDownloaded(activity)
                    DownloadManager.STATUS_FAILED -> {
                        prefs.edit().remove("download_id").apply()
                        showError(activity, "دانلود بروزرسانی ناموفق بود. دوباره تلاش کن.")
                    }
                }
            }
        } catch (_: Exception) {
            showError(activity, "بررسی وضعیت دانلود بروزرسانی ممکن نشد.")
        }
    }

    private fun showError(activity: HomeActivity, message: String) {
        if (activity.isFinishing || activity.isDestroyed) return
        AlertDialog.Builder(activity)
            .setTitle("بروزرسانی انجام نشد")
            .setMessage(message)
            .setPositiveButton("باشه", null)
            .show()
    }
}
