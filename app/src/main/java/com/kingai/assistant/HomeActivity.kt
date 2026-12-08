package com.kingai.assistant

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

class HomeActivity : ComponentActivity() {
    private lateinit var messages: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var brainHero: ImageView
    private lateinit var hero: LinearLayout
    private lateinit var quickActions: LinearLayout
    private var busy = false
    private var activeConversationId: String? = null
    private val green = 0xFF39FF14.toInt()
    private val muted = 0xFFA9CDB4.toInt()
    private var pendingSelfie = false
    private var pendingExport = ""
    private val cameraLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.getStringExtra(CameraCaptureActivity.EXTRA_PHOTO_URI)
        if (result.resultCode == RESULT_OK && !uri.isNullOrBlank()) {
            val id = activeConversationId ?: ConversationStore.create(this).also { activeConversationId = it }
            val caption = if (pendingSelfie) "سلفی‌ات گرفته شد و در گالری هم ذخیره شد." else "عکس گرفته شد و در گالری ذخیره شد."
            ConversationStore.add(this, id, "assistant", caption)
            ConversationStore.add(this, id, "assistant", "[[KING_IMAGE:" + uri + "]]")
            addBubble(caption, false)
            addBubble("[[KING_IMAGE:" + uri + "]]", false)
        } else {
            addBubble("گرفتن عکس انجام نشد یا مجوز دوربین داده نشد.", false)
        }
        pendingSelfie = false
    }
    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null && pendingExport.isNotBlank()) {
            try {
                contentResolver.openOutputStream(uri)?.use { it.write(pendingExport.toByteArray(Charsets.UTF_8)) }
                android.widget.Toast.makeText(this, "فایل ذخیره شد.", android.widget.Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                android.widget.Toast.makeText(this, "ذخیره فایل ناموفق بود.", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
        pendingExport = ""
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(2, 6, 4)
        window.navigationBarColor = Color.rgb(2, 6, 4)
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        setContentView(buildUi())
        startBrainAnimation()
        UpdateManager.checkAndPrompt(this)
    }

    override fun onResume() {
        super.onResume()
        UpdateManager.resumePendingInstall(this)
    }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF020604.toInt())
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(14), dp(16), 0)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brainMark = ImageView(this).apply {
            setImageResource(R.drawable.king_ai_brain_icon)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "نشان هوش مصنوعی KING AI"
        }
        header.addView(brainMark, LinearLayout.LayoutParams(dp(48), dp(48)))
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brand.addView(text("KING AI", 23f, green, true))
        brand.addView(text("دستیار هوشمند شما", 11f, muted))
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(9) })
        val menu = TextView(this).apply {
            text = "☰"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(green)
            background = glassBackground()
            contentDescription = "منوی اصلی"
            isClickable = true
            isFocusable = true
            setOnClickListener { showMenu(it) }
        }
        header.addView(menu, LinearLayout.LayoutParams(dp(48), dp(48)))
        page.addView(header, LinearLayout.LayoutParams(-1, -2))

        // کارت مستقل اتصال API در صفحه اصلی واقعی (HomeActivity)
        val apiCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(16), dp(13), dp(16), dp(13))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFF10291B.toInt(), 0xFF07130C.toInt())
            ).apply {
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), 0xFF39FF14.toInt())
            }
            isClickable = true
            isFocusable = true
            setOnClickListener {
                startActivity(android.content.Intent(this@HomeActivity, ApiSettingsActivity::class.java))
            }
        }
        apiCard.addView(text("اتصال هوش مصنوعی", 17f, green, true))
        apiCard.addView(
            text("تنظیم آدرس سرویس، توکن و مدل API", 12f, muted),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(5) }
        )
        val apiButton = TextView(this).apply {
            text = "تنظیم و اتصال API"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.BLACK)
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(green)
            }
            setPadding(dp(12), dp(11), dp(12), dp(11))
        }
        apiCard.addView(apiButton, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(11) })
        page.addView(apiCard, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(13)
            bottomMargin = dp(4)
        })

        hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        brainHero = ImageView(this).apply {
            setImageResource(R.drawable.king_ai_brain_icon)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "مغز شناور هوشمند KING AI"
            background = null
            setPadding(0, 0, 0, 0)
            elevation = dp(10).toFloat()
        }
        hero.addView(brainHero, LinearLayout.LayoutParams(dp(158), dp(158)).apply {
            topMargin = dp(0)
            bottomMargin = dp(5)
        })
        val welcome = text("سلام! من KING AI هستم", 19f, green, true).apply {
            gravity = Gravity.CENTER
        }
        hero.addView(welcome, LinearLayout.LayoutParams(-1, -2))
        hero.addView(text("هر چیزی می‌خواهی بپرس یا یک فرمان بده", 13f, muted).apply {
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(5) })
        page.addView(hero, LinearLayout.LayoutParams(-1, -2))

        quickActions = buildQuickActions()
        quickActions.visibility = if (quickPanelEnabled()) View.VISIBLE else View.GONE
        page.addView(quickActions, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(14)
            bottomMargin = dp(4)
        })

        scroll = ScrollView(this).apply {
            isFillViewport = true
            isSmoothScrollingEnabled = true
            descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
        }
        messages = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, dp(12))
        }
        scroll.addView(messages)
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply {
            topMargin = dp(8)
        })

        val composer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = glassBackground()
            setPadding(dp(10), dp(7), dp(7), dp(7))
        }
        input = EditText(this).apply {
            hint = "پیام خود را بنویسید..."
            setHintTextColor(0xFF789581.toInt())
            setTextColor(Color.WHITE)
            textSize = 15f
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEND
            background = null
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_SEND) { send(); true } else false
            }
        }
        composer.addView(input, LinearLayout.LayoutParams(0, dp(48), 1f))
        val send = TextView(this).apply {
            text = "➤"
            textSize = 23f
            gravity = Gravity.CENTER
            setTextColor(Color.BLACK)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(green)
            }
            isClickable = true
            setOnClickListener { send() }
        }
        composer.addView(send, LinearLayout.LayoutParams(dp(46), dp(46)))
        val bottom = FrameLayout(this).apply {
            setPadding(dp(12), dp(8), dp(12), dp(8))
            addView(composer, FrameLayout.LayoutParams(-1, -2))
        }
        root.addView(page, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(bottom, LinearLayout.LayoutParams(-1, -2))
        return root
    }

    private fun startBrainAnimation() {
        if (!::brainHero.isInitialized) return
        brainHero.animate().cancel()
        brainHero.animate()
            .translationY(-dp(7).toFloat())
            .scaleX(1.035f)
            .scaleY(1.035f)
            .alpha(0.94f)
            .setDuration(1700)
            .withEndAction {
                if (isFinishing || isDestroyed) return@withEndAction
                brainHero.animate()
                    .translationY(0f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .alpha(1f)
                    .setDuration(1700)
                    .withEndAction { startBrainAnimation() }
                    .start()
            }
            .start()
    }

    private fun buildQuickActions(): LinearLayout {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(1), dp(3), dp(1), dp(2))
        }
        panel.addView(TextView(this).apply {
            text = "قابلیت‌های سریع"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(muted)
            gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
            setPadding(dp(5), 0, dp(5), dp(8))
        })

        val actions = listOf(
            listOf(
                Triple(KIcon.GALLERY, "گالری", "gallery"),
                Triple(KIcon.CAMERA, "دوربین", "camera"),
                Triple(KIcon.TORCH, "چراغ‌قوه", "torch")
            ),
            listOf(
                Triple(KIcon.APPS, "فرمان آفلاین", "offline"),
                Triple(KIcon.BLUETOOTH, "بلوتوث", "bluetooth"),
                Triple(KIcon.WIFI, "Wi-Fi", "wifi")
            )
        )
        actions.forEach { actionRow ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                gravity = Gravity.CENTER
            }
            actionRow.forEachIndexed { index, item ->
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    layoutDirection = View.LAYOUT_DIRECTION_LTR
                    setPadding(dp(5), dp(8), dp(5), dp(7))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(18).toFloat()
                        setColor(0xFF07130C.toInt())
                        setStroke(dp(1), 0xCC39FF14.toInt())
                    }
                    elevation = dp(2).toFloat()
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        performQuickAction(item.third)
                        it.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                    }
                }
                val iconBadge = FrameLayout(this).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(0x2239FF14)
                        setStroke(dp(1), 0x5539FF14)
                    }
                    addView(IconView(this@HomeActivity, item.first, green),
                        FrameLayout.LayoutParams(dp(25), dp(25), Gravity.CENTER))
                }
                card.addView(iconBadge, LinearLayout.LayoutParams(dp(42), dp(42)))
                card.addView(TextView(this).apply {
                    text = item.second
                    textSize = 12f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    maxLines = 1
                }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(5) })
                row.addView(card, LinearLayout.LayoutParams(0, dp(92), 1f).apply {
                    if (index > 0) marginStart = dp(7)
                })
            }
            panel.addView(row, LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(7)
            })
        }
        return panel
    }

    private fun performQuickAction(action: String) {
        when (action) {
            "torch" -> showQuickActionResult(
                TorchController.set(this, !TorchController.isOn)
            )
            "camera" -> {
                pendingSelfie = false
                cameraLauncher.launch(android.content.Intent(this, CameraCaptureActivity::class.java))
            }
            "gallery" -> showQuickActionResult(SystemActions.openGallery(this))
            "wifi" -> showQuickActionResult(SystemActions.openWifi(this))
            "bluetooth" -> showQuickActionResult(SystemActions.openBluetooth(this))
            "offline" -> showOfflineCommands()
        }
    }

    private fun showQuickActionResult(result: CommandResult) {
        addBubble(result.message, false)
        val id = activeConversationId ?: ConversationStore.create(this).also {
            activeConversationId = it
        }
        ConversationStore.add(this, id, "assistant", result.message)
    }

    private fun showOfflineCommands() {
        val commands = arrayOf(
            "چراغ‌قوه روشن",
            "چراغ‌قوه خاموش",
            "دوربین را باز کن",
            "گالری را باز کن",
            "وای‌فای",
            "بلوتوث",
            "تایمر ۵ دقیقه",
            "به خاطر بسپار ...",
            "چی یادت هست؟"
        )
        android.app.AlertDialog.Builder(this)
            .setTitle("فرمان‌های آفلاین KING AI")
            .setItems(commands) { _, which ->
                val command = commands[which]
                if (command == "به خاطر بسپار ...") {
                    input.setText("به خاطر بسپار ")
                    input.setSelection(input.text.length)
                    input.requestFocus()
                } else {
                    input.setText(command)
                    send()
                }
            }
            .setNegativeButton("بستن", null)
            .show()
    }

    private fun send() {
        if (busy) return
        val question = input.text.toString().trim()
        if (question.isEmpty()) return
        input.setText("")
        if (activeConversationId == null) activeConversationId = ConversationStore.create(this)
        val conversationId = activeConversationId!!
        ConversationStore.add(this, conversationId, "user", question)
        addBubble(question, true)
        if (hero.visibility != View.GONE) {
            hero.animate().cancel()
            hero.animate().alpha(0f).setDuration(160).withEndAction {
                hero.visibility = View.GONE
                hero.alpha = 1f
                quickActions.visibility = View.GONE
                scrollToBottom()
            }.start()
        }
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(input.windowToken, 0)

        val normalized = FaText.normalize(question)
        val selfieRequest = normalized.contains("سلفی") || normalized.contains("دوربین جلو") ||
            normalized.contains("از من عکس") || normalized.contains("ازم عکس")
        val cameraRequest = selfieRequest || normalized.contains("عکس بگیر") ||
            normalized.contains("شات بگیر") || normalized.contains("دوربین رو باز کن") ||
            normalized.contains("دوربین را باز کن")
        if (cameraRequest) {
            pendingSelfie = selfieRequest
            val cameraIntent = android.content.Intent(this, CameraCaptureActivity::class.java)
                .putExtra(CameraCaptureActivity.EXTRA_FRONT_CAMERA, selfieRequest)
            cameraLauncher.launch(cameraIntent)
            return
        }

        val local = CommandRouter(this).handle(question)
        if (local.success) {
            addBubble(local.message, false)
            ConversationStore.add(this, conversationId, "assistant", local.message)
            HistoryStore.add(this, question, local.message)
            return
        }
        if (!ApiConfig.hasToken(this) || ApiConfig.getBaseUrl(this).isBlank() ||
            ApiConfig.getModel(this).isBlank()) {
            val note = "برای پاسخ‌گویی هوشمند، اتصال API را از منوی تنظیمات فعال کن."
            addBubble(note, false)
            ConversationStore.add(this, conversationId, "assistant", note)
            return
        }

        busy = true
        val waitingRow = addBubble("در حال فکر کردن...", false)
        val history = ConversationStore.get(this, conversationId)?.messages.orEmpty()
        ApiClient.sendConversation(this, history) { response ->
            if (isFinishing || isDestroyed) return@sendConversation
            busy = false
            messages.removeView(waitingRow)
            addBubble(response.message, false, true)
            ConversationStore.add(this, conversationId, "assistant", response.message)
            HistoryStore.add(this, question, response.message)
        }
    }

    private fun addBubble(value: String, fromUser: Boolean, canSave: Boolean = false): View {
        if (value.startsWith("[[KING_IMAGE:") && value.endsWith("]]")) {
            val uriText = value.removePrefix("[[KING_IMAGE:").removeSuffix("]]")
            val image = ImageView(this).apply {
                setImageURI(android.net.Uri.parse(uriText))
                scaleType = ImageView.ScaleType.CENTER_CROP
                contentDescription = "عکس گرفته‌شده با KING AI"
                setOnClickListener {
                    try {
                        val viewIntent = android.content.Intent(android.content.Intent.ACTION_VIEW)
                            .setDataAndType(android.net.Uri.parse(uriText), "image/jpeg")
                        startActivity(viewIntent)
                    } catch (_: Exception) { }
                }
            }
            val imageRow = LinearLayout(this).apply {
                gravity = Gravity.END
                setPadding(0, dp(5), 0, dp(5))
                addView(image, LinearLayout.LayoutParams(dp(240), dp(240)))
            }
            messages.addView(imageRow)
            scrollToBottom()
            return imageRow
        }
        val bubble = TextView(this).apply {
            text = value
            textSize = 15f
            setTextColor(if (fromUser) Color.WHITE else 0xFFE7F5EA.toInt())
            setLineSpacing(dp(2).toFloat(), 1.08f)
            setPadding(dp(15), dp(12), dp(15), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(if (fromUser) 0xFF075D37.toInt() else 0xFF0A1510.toInt())
                setStroke(dp(1), if (fromUser) 0xFF28C45A.toInt() else 0x6646A85A)
            }
            maxWidth = (resources.displayMetrics.widthPixels * 0.82f).toInt()
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (fromUser) Gravity.START else Gravity.END
            addView(bubble)
            bubble.setOnLongClickListener {
                copyToClipboard("پاسخ KING AI", value)
                true
            }
            if (canSave) {
                addCodeCopyActions(this, value)

                val fence = 96.toChar().toString().repeat(3)
                val html = Regex(fence + "(?:html)?\\s*([\\s\\S]*?)" + fence, RegexOption.IGNORE_CASE)
                    .find(value)?.groupValues?.getOrNull(1)?.trim()
                val isHtml = html != null && html.contains(Regex("<\\s*(html|!doctype)", RegexOption.IGNORE_CASE))
                val payload = if (isHtml) html!! else value
                val fileName = if (isHtml) "KING-AI-Website.html" else "KING-AI-Answer.txt"
                val save = TextView(this@HomeActivity).apply {
                    text = "↓  ذخیره فایل  •  " + fileName
                    textSize = 12f
                    setTextColor(green)
                    setPadding(dp(10), dp(8), dp(10), dp(5))
                    setOnClickListener {
                        pendingExport = payload
                        exportLauncher.launch(fileName)
                    }
                }
                addView(save)
            }
        }
        val row = LinearLayout(this).apply {
            gravity = if (fromUser) Gravity.START else Gravity.END
            setPadding(0, dp(5), 0, dp(5))
            addView(content)
        }
        messages.addView(row)
        scrollToBottom()
        return row
    }

    private fun addCodeCopyActions(container: LinearLayout, answer: String) {
        val fence = 96.toChar().toString().repeat(3)
        val blocks = Regex(fence + "([\\w+#.-]*)\\s*\\n([\\s\\S]*?)" + fence).findAll(answer).toList()
        blocks.forEachIndexed { index, match ->
            val language = match.groupValues[1].ifBlank { "متن" }
            val code = match.groupValues[2].trim()
            if (code.isNotBlank()) {
                val copy = TextView(this).apply {
                    text = "▣  کپی کد ${index + 1} • $language"
                    textSize = 12f
                    setTextColor(green)
                    setPadding(dp(10), dp(9), dp(10), dp(7))
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { copyToClipboard("کد ${index + 1} ($language)", code) }
                }
                container.addView(copy)
            }
        }
    }

    private fun copyToClipboard(label: String, value: String) {
        val clipboard = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText(label, value))
        android.widget.Toast.makeText(this, "متن کپی شد.", android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun scrollToBottom() {
        // صبر می‌کنیم اندازه‌ی حباب و ارتفاع ScrollView به‌روز شود.
        scroll.post {
            messages.post {
                scroll.smoothScrollTo(0, messages.height)
            }
        }
    }

    private fun showMenu(anchor: View) {
        val dialog = android.app.Dialog(this)
        val density = resources.displayMetrics.density
        fun d(v: Int) = (v * density).toInt()
        val drawer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(d(18), d(24), d(18), d(18))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFF10251A.toInt(), 0xFF06100A.toInt())
            ).apply {
                cornerRadius = d(22).toFloat()
                setStroke(d(1), 0xFF39FF14.toInt())
            }
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(d(4), d(4), d(4), d(18))
        }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.king_ai_brain_icon)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        header.addView(logo, LinearLayout.LayoutParams(d(54), d(54)))
        val identity = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(d(12), 0, 0, 0)
            addView(text("KING AI", 19f, green, true))
            addView(text("دستیار هوشمند شما", 12f, muted))
        }
        header.addView(identity, LinearLayout.LayoutParams(0, -2, 1f))
        val close = TextView(this).apply {
            text = "×"
            textSize = 28f
            gravity = Gravity.CENTER
            setTextColor(muted)
            setOnClickListener { dialog.dismiss() }
        }
        header.addView(close, LinearLayout.LayoutParams(d(36), d(44)))
        drawer.addView(header)
        val divider = View(this).apply { setBackgroundColor(0x5546A85A) }
        drawer.addView(divider, LinearLayout.LayoutParams(-1, d(1)))

        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, d(10), 0, d(8))
        }
        fun item(icon: String, label: String, action: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                setPadding(d(12), d(13), d(12), d(13))
                isClickable = true
                isFocusable = true
                background = android.util.TypedValue().let {
                    val out = android.util.TypedValue()
                    theme.resolveAttribute(android.R.attr.selectableItemBackground, out, true)
                    if (out.resourceId != 0) getDrawable(out.resourceId) else null
                }
                setOnClickListener { dialog.dismiss(); action() }
            }
            row.addView(TextView(this).apply {
                text = icon
                textSize = 19f
                gravity = Gravity.CENTER
                setTextColor(green)
            }, LinearLayout.LayoutParams(d(38), d(30)))
            row.addView(TextView(this).apply {
                text = label
                textSize = 15f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER_VERTICAL
            }, LinearLayout.LayoutParams(0, -2, 1f))
            list.addView(row, LinearLayout.LayoutParams(-1, -2))
        }
        item("⟳", "بررسی به‌روزرسانی KING AI") {
            UpdateManager.checkAndPrompt(this, force = true)
        }
        item("✉", "مدیریت حساب تلگرام") {
            startActivity(android.content.Intent(this, TelegramAccountsActivity::class.java))
        }
        item("♧", "مجوزهای گوشی و دستیار") {
            startActivity(android.content.Intent(this, AgentPermissionsActivity::class.java))
        }
        item(if (quickPanelEnabled()) "◉" else "○",
            if (quickPanelEnabled()) "غیرفعال‌کردن پنل قابلیت‌های سریع" else "فعال‌کردن پنل قابلیت‌های سریع") {
            val enabled = !quickPanelEnabled()
            getSharedPreferences("king_home_ui", MODE_PRIVATE).edit()
                .putBoolean("quick_panel_enabled", enabled).apply()
            quickActions.visibility = if (enabled) View.VISIBLE else View.GONE
            android.widget.Toast.makeText(this,
                if (enabled) "پنل قابلیت‌های سریع فعال شد." else "پنل قابلیت‌های سریع غیرفعال شد.",
                android.widget.Toast.LENGTH_SHORT).show()
        }
        item("＋", "گفت‌وگوی جدید") {
            activeConversationId = null
            messages.removeAllViews()
            hero.visibility = View.VISIBLE
            hero.alpha = 1f
            quickActions.visibility = View.VISIBLE
        }
        item("Aa", "اندازه نوشته‌های گفتگو") {
            val sizes = arrayOf("۱۴", "۱۶", "۱۸", "۲۰", "۲۲")
            val values = floatArrayOf(14f, 16f, 18f, 20f, 22f)
            val selected = values.indices.minByOrNull { kotlin.math.abs(values[it] - getChatTextSize()) } ?: 1
            android.app.AlertDialog.Builder(this)
                .setTitle("اندازه نوشته‌های گفتگو")
                .setSingleChoiceItems(sizes, selected) { choice, which ->
                    appearancePrefs().edit().putFloat("text_size", values[which]).apply()
                    applyChatAppearance()
                    choice.dismiss()
                }
                .setNegativeButton("بستن", null)
                .show()
        }
        item("文", "فونت گفتگو") {
            val names = arrayOf("پیش‌فرض دستگاه", "سریف", "تک‌فاصله")
            val keys = arrayOf("default", "serif", "mono")
            val selected = keys.indexOf(getChatTypefaceKey()).coerceAtLeast(0)
            android.app.AlertDialog.Builder(this)
                .setTitle("فونت گفتگو")
                .setSingleChoiceItems(names, selected) { choice, which ->
                    appearancePrefs().edit().putString("font_family", keys[which]).apply()
                    applyChatAppearance()
                    choice.dismiss()
                }
                .setNegativeButton("بستن", null)
                .show()
        }
        item("▤", "گفتگوهای قدیمی") {
            startActivity(android.content.Intent(this, ConversationsActivity::class.java))
        }
        item("◷", "تاریخچه فرمان‌ها") {
            startActivity(android.content.Intent(this, HistoryActivity::class.java))
        }
        item("▣", "حافظه‌ی KING AI") {
            val saved = MemoryStore.all(this)
            android.app.AlertDialog.Builder(this)
                .setTitle("حافظه‌ی محلی")
                .setMessage(if (saved.isEmpty()) "حافظه خالی است." else saved.mapIndexed { i, v -> "${i + 1}. $v" }.joinToString("\\n"))
                .setNegativeButton("بستن", null)
                .setNeutralButton("پاک‌کردن همه") { _, _ ->
                    android.app.AlertDialog.Builder(this)
                        .setMessage("همه‌ی موارد حافظه پاک شوند؟")
                        .setNegativeButton("لغو", null)
                        .setPositiveButton("پاک کن") { _, _ -> MemoryStore.clear(this) }
                        .show()
                }
                .show()
        }
        val scrollMenu = ScrollView(this).apply {
            isFillViewport = false
            isVerticalScrollBarEnabled = false
            addView(list)
        }
        drawer.addView(scrollMenu, LinearLayout.LayoutParams(-1, 0, 1f))
        drawer.addView(View(this).apply { setBackgroundColor(0x5546A85A) },
            LinearLayout.LayoutParams(-1, d(1)))
        drawer.addView(TextView(this).apply {
            text = "KING AI  •  منوی اصلی"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(muted)
            setPadding(0, d(14), 0, d(4))
        })

        dialog.setContentView(drawer)
        dialog.setCancelable(true)
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setDimAmount(0.62f)
            addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setLayout((resources.displayMetrics.widthPixels * 0.90f).toInt().coerceAtMost(resources.displayMetrics.widthPixels - d(16)),
                android.view.WindowManager.LayoutParams.MATCH_PARENT)
            setGravity(Gravity.RIGHT or Gravity.CENTER_VERTICAL)
        }
        dialog.show()
        dialog.window?.setLayout((resources.displayMetrics.widthPixels * 0.90f).toInt().coerceAtMost(resources.displayMetrics.widthPixels - d(16)),
            android.view.WindowManager.LayoutParams.MATCH_PARENT)
        drawer.translationX = drawer.width.toFloat()
        drawer.animate().translationX(0f).setDuration(260).start()
    }

    private fun quickPanelEnabled(): Boolean =
        getSharedPreferences("king_home_ui", MODE_PRIVATE)
            .getBoolean("quick_panel_enabled", true)

    private fun appearancePrefs() = getSharedPreferences("king_chat_appearance", MODE_PRIVATE)

    private fun getChatTextSize(): Float =
        appearancePrefs().getFloat("text_size", 16f).coerceIn(14f, 22f)

    private fun getChatTypefaceKey(): String =
        appearancePrefs().getString("font_family", "default") ?: "default"

    private fun getChatTypeface(): Typeface = when (getChatTypefaceKey()) {
        "serif" -> Typeface.SERIF
        "mono" -> Typeface.MONOSPACE
        else -> Typeface.DEFAULT
    }

    /** اعمال ظاهر انتخاب‌شده روی حباب‌های صفحه اصلی و کادر نوشتن */
    private fun applyChatAppearance() {
        val size = getChatTextSize()
        val face = getChatTypeface()
        if (::input.isInitialized) input.textSize = size
        if (::messages.isInitialized) {
            for (i in 0 until messages.childCount) {
                val row = messages.getChildAt(i) as? LinearLayout ?: continue
                val content = row.getChildAt(0) as? LinearLayout ?: continue
                val bubble = content.getChildAt(0) as? TextView ?: continue
                bubble.textSize = size
                bubble.typeface = face
            }
        }
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun glassBackground() = GradientDrawable().apply {
        cornerRadius = dp(24).toFloat()
        setColor(0xCC07120B.toInt())
        setStroke(dp(1), 0xCC39FF14.toInt())
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
