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
    // Versioned query prevents stale manifest responses from CDN/proxy caches.
    private const val MANIFEST_URL =
        "https://raw.githubusercontent.com/behdadbhdad7-cmd/KING-AI-/main/update.json?v=14"
    private const val APK_FILE = "KING-AI-update.apk"
    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    fun checkAndPrompt(activity: HomeActivity, force: Boolean = false) {
        executor.execute {
            val info = try {
                val connection = (URL("$MANIFEST_URL&t=${System.currentTimeMillis()}").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 15000
                    requestMethod = "GET"
                    setRequestProperty("Cache-Control", "no-cache, no-store, max-age=0")
                    setRequestProperty("Pragma", "no-cache")
                    setRequestProperty("Accept", "application/json")
                }
                try {
                    val responseCode = connection.responseCode
                    if (responseCode !in 200..299) {
                        if (force) main.post {
                            showError(activity, "سرور آپدیت پاسخ نامعتبر داد (HTTP $responseCode).")
                        }
                        return@execute
                    }
                    JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                } finally {
                    connection.disconnect()
                }
            } catch (error: Exception) {
                if (force) main.post {
                    showError(
                        activity,
                        "بررسی آپدیت ناموفق بود: ${error.javaClass.simpleName}: ${error.message ?: "خطای نامشخص"}"
                    )
                }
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
        fun label(value: String, size: Float, color: Int, bold: Boolean = false) =
            TextView(activity).apply {
                text = value
                textSize = size
                setTextColor(color)
                if (bold) typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                textDirection = android.view.View.TEXT_DIRECTION_RTL
                setLineSpacing(dp(3).toFloat(), 1.06f)
            }

        val dialog = android.app.Dialog(activity)
        val panel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = android.view.View.LAYOUT_DIRECTION_RTL
            setPadding(dp(20), dp(20), dp(20), dp(18))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFF10251A.toInt(), 0xFF06100A.toInt())
            ).apply {
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), 0xFF39FF14.toInt())
            }
        }
        val brandRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = android.view.View.LAYOUT_DIRECTION_RTL
        }
        val logo = android.widget.ImageView(activity).apply {
            setImageResource(R.drawable.king_ai_brain_icon)
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        }
        brandRow.addView(logo, LinearLayout.LayoutParams(dp(42), dp(42)))
        brandRow.addView(label("KING AI", 23f, 0xFF39FF14.toInt(), true),
            LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(10) })
        panel.addView(brandRow)
        panel.addView(label("نسخه جدید آماده نصب است", 14f, Color.WHITE),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7) })

        val version = label("نسخه  $versionName", 13f, 0xFFC9FFC2.toInt(), true).apply {
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = GradientDrawable().apply {
                cornerRadius = dp(30).toFloat()
                setColor(0x2239FF14)
                setStroke(dp(1), 0x8839FF14.toInt())
            }
        }
        panel.addView(version, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(16)
        })
        panel.addView(label("✨  تغییرات این به‌روزرسانی", 15f, 0xFF39FF14.toInt(), true).apply {
            gravity = Gravity.RIGHT
        }, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(18)
            bottomMargin = dp(8)
        })

        val notesBox = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(0xFF0B1A11.toInt())
            }
        }
        val lines = releaseNotes.lines().map { it.trim() }
            .filter { it.isNotBlank() }
        lines.forEach { line ->
            val clean = line.removePrefix("•").removePrefix("-").trim()
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutDirection = android.view.View.LAYOUT_DIRECTION_RTL
            }
            row.addView(label("✓", 16f, 0xFF39FF14.toInt(), true),
                LinearLayout.LayoutParams(dp(26), -2))
            row.addView(TextView(activity).apply {
                text = clean
                textSize = 13f
                setTextColor(0xFFE5F3E8.toInt())
                gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
                textDirection = android.view.View.TEXT_DIRECTION_RTL
                setLineSpacing(dp(3).toFloat(), 1.06f)
            }, LinearLayout.LayoutParams(0, -2, 1f))
            notesBox.addView(row, LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(6)
                bottomMargin = dp(6)
            })
        }
        panel.addView(android.widget.ScrollView(activity).apply {
            isFillViewport = false
            isVerticalScrollBarEnabled = false
            overScrollMode = android.view.View.OVER_SCROLL_NEVER
            addView(notesBox)
        }, LinearLayout.LayoutParams(-1, dp(170)).apply { topMargin = dp(2) })

        panel.addView(label("برای نصب نسخه جدید، به‌روزرسانی را انتخاب کن.", 12f,
            0xFFA9CDB4.toInt()), LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(14)
            bottomMargin = dp(14)
        })
        val actions = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = android.view.View.LAYOUT_DIRECTION_RTL
        }
        fun actionButton(title: String, primary: Boolean, click: () -> Unit) =
            TextView(activity).apply {
                text = title
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (primary) 0xFF06100A.toInt() else 0xFFB8D5BF.toInt())
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    if (primary) {
                        setColor(0xFF39FF14.toInt())
                    } else {
                        setColor(0xFF10251A.toInt())
                        setStroke(dp(1), 0x6646A85A)
                    }
                }
                setPadding(dp(18), dp(13), dp(18), dp(13))
                isClickable = true
                isFocusable = true
                setOnClickListener { click() }
            }
        actions.addView(actionButton("به‌روزرسانی", true) {
            dialog.dismiss()
            downloadAndInstall(activity, apkUrl)
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        actions.addView(actionButton("بعداً", false) {
            dialog.dismiss()
        }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(10) })
        panel.addView(actions)

        dialog.setContentView(panel)
        dialog.setCancelable(true)
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setDimAmount(0.72f)
            addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setLayout(activity.resources.displayMetrics.widthPixels - dp(36),
                android.view.WindowManager.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.CENTER)
        }
    }

    private fun downloadAndInstall(activity: HomeActivity, apkUrl: String) {
        if (activity.isFinishing || activity.isDestroyed) return
        val density = activity.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val neon = 0xFF39FF14.toInt()
        val muted = 0xFFA9CDB4.toInt()

        val panel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = android.view.View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(22), dp(22), dp(22))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFF10291B.toInt(), 0xFF030A06.toInt())
            ).apply {
                cornerRadius = dp(26).toFloat()
                setStroke(dp(1), 0xFF39FF14.toInt())
            }
        }
        val logo = android.widget.ImageView(activity).apply {
            setImageResource(R.drawable.king_ai_brain_icon)
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        }
        panel.addView(logo, LinearLayout.LayoutParams(dp(68), dp(68)))
        panel.addView(TextView(activity).apply {
            text = "KING AI  •  به‌روزرسانی هوشمند"
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(neon)
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        panel.addView(TextView(activity).apply {
            text = "در حال دریافت و آماده‌سازی نسخه جدید"
            textSize = 12f
            setTextColor(muted)
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7) })

        val status = TextView(activity).apply {
            text = "در حال اتصال امن به سرور..."
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        panel.addView(status, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(24)
        })

        val percent = TextView(activity).apply {
            text = "۰٪"
            textSize = 30f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(neon)
            gravity = Gravity.CENTER
        }
        panel.addView(percent, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(8)
        })

        val progress = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            isIndeterminate = true
            progressDrawable = android.graphics.drawable.LayerDrawable(arrayOf(
                GradientDrawable().apply {
                    cornerRadius = dp(20).toFloat()
                    setColor(0xFF17251C.toInt())
                },
                android.graphics.drawable.ClipDrawable(
                    GradientDrawable().apply {
                        cornerRadius = dp(20).toFloat()
                        setColor(neon)
                    }, Gravity.LEFT, android.graphics.drawable.ClipDrawable.HORIZONTAL
                )
            )).apply {
                setId(0, android.R.id.background)
                setId(1, android.R.id.progress)
            }
        }
        panel.addView(progress, LinearLayout.LayoutParams(-1, dp(12)).apply {
            topMargin = dp(15)
        })

        val details = TextView(activity).apply {
            text = "لطفاً تا پایان دریافت، برنامه را نبند."
            textSize = 11f
            setTextColor(muted)
            gravity = Gravity.CENTER
        }
        panel.addView(details, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(13)
        })
        panel.addView(TextView(activity).apply {
            text = "SECURE DOWNLOAD  •  KING AI"
            textSize = 9f
            letterSpacing = 0.12f
            setTextColor(0xFF547B60.toInt())
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(20) })

        val dialog = android.app.Dialog(activity)
        dialog.setContentView(panel)
        dialog.setCancelable(false)
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setDimAmount(0.82f)
            addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setLayout(activity.resources.displayMetrics.widthPixels - dp(38),
                android.view.WindowManager.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.CENTER)
        }

        executor.execute {
            val apk = File(
                activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                APK_FILE
            )
            try {
                apk.parentFile?.mkdirs()
                val connection = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20000
                    readTimeout = 30000
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/vnd.android.package-archive")
                    setRequestProperty("Cache-Control", "no-cache")
                    instanceFollowRedirects = true
                }
                try {
                    val code = connection.responseCode
                    if (code !in 200..299) throw IllegalStateException("HTTP $code")
                    val total = connection.contentLengthLong
                    var received = 0L
                    connection.inputStream.buffered().use { input ->
                        apk.outputStream().buffered().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                output.write(buffer, 0, count)
                                received += count
                                val percentValue = if (total > 0L)
                                    ((received * 100L) / total).toInt().coerceIn(0, 100)
                                else -1
                                val receivedMb = received / (1024 * 1024)
                                val totalMb = if (total > 0L) total / (1024 * 1024) else -1L
                                main.post {
                                    if (dialog.isShowing) {
                                        if (percentValue >= 0) {
                                            progress.isIndeterminate = false
                                            progress.progress = percentValue
                                            percent.text = "$percentValue٪"
                                            status.text = "در حال دریافت بسته به‌روزرسانی"
                                            details.text = "$receivedMb از $totalMb مگابایت دریافت شد"
                                        } else {
                                            status.text = "در حال دریافت بسته به‌روزرسانی"
                                            percent.text = "$receivedMb مگابایت"
                                            details.text = "دریافت فایل ادامه دارد..."
                                        }
                                    }
                                }
                            }
                            output.flush()
                        }
                    }
                    if (apk.length() < 1024) throw IllegalStateException("Downloaded APK is empty")
                } finally {
                    connection.disconnect()
                }
                main.post {
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        status.text = "دریافت کامل شد"
                        percent.text = "۱۰۰٪"
                        progress.isIndeterminate = false
                        progress.progress = 100
                        details.text = "در حال بازکردن نصب‌کننده اندروید..."
                        panel.postDelayed({
                            if (dialog.isShowing) dialog.dismiss()
                            installDownloaded(activity)
                        }, 650)
                    } else if (dialog.isShowing) {
                        dialog.dismiss()
                    }
                }
            } catch (_: Exception) {
                apk.delete()
                main.post {
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        if (dialog.isShowing) dialog.dismiss()
                        showError(activity, "دریافت نسخه جدید کامل نشد. اتصال اینترنت را بررسی و دوباره تلاش کن.")
                    }
                }
            }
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
                .setMessage("برای نصب نسخه جدید، اجازه نصب برنامه از KING AI را در تنظیمات اندروید فعال کن.")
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
