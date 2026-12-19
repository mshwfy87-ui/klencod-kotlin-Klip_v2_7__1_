package com.sspro

import android.Manifest
import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.MediaScannerConnection
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.provider.MediaStore
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.Size
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.*
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var prefs: SharedPreferences
    private var isEngineReady = false
    // 0=Auto, 1=8K, 2=4K, 3=2K, 4=1080p, 5=720p, 6=MP3
    private var selectedMode = 0
    private var historyFilterAudio = false
    private var lastSavedUri: Uri? = null
    private var isDark = true
    private var isEn = false
    private var currentTab = 0

    // Theme & Background customization state
    private var accentHex = "#7C3AED"
    private var accent2Hex = "#3B82F6"
    private var btnRadius = 22f
    private var bgType = "default" // default, color, image, video
    private var bgColorHex = "#000000"
    private var bgMediaUri = ""

    // Preview & quality metadata state
    private var currentVideoDurationSec = 0L
    private var currentVideoTitle = ""
    private var currentThumbBitmap: Bitmap? = null
    private var currentMaxHeight = 0
    private val qualitySizesBytes = mutableMapOf<Int, Long>()

    // Trim state
    private var trimEnabled = false
    private var trimStartSec = 0L
    private var trimEndSec = 0L

    // Views
    private lateinit var rootWrapper: FrameLayout
    private lateinit var bgLayer: FrameLayout
    private var bgVideoView: VideoView? = null
    private lateinit var mainContainer: LinearLayout
    private lateinit var topBar: LinearLayout
    private lateinit var bottomNav: LinearLayout

    private lateinit var etUrl: EditText
    private lateinit var btnPaste: Button
    private lateinit var btnClear: Button
    private lateinit var qualityScroll: HorizontalScrollView
    private lateinit var modeRow: LinearLayout
    private val qualityButtons = mutableListOf<Button>()
    private lateinit var tvSizeInfo: TextView
    private lateinit var btnTrim: Button
    private lateinit var tvStatus: TextView
    private lateinit var tvPlatform: TextView
    private lateinit var previewBox: LinearLayout
    private lateinit var ivThumb: ImageView
    private lateinit var tvPreviewTitle: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var btnDownload: Button
    private lateinit var btnOpenLast: Button

    private lateinit var scrollHome: ScrollView
    private lateinit var scrollStatuses: ScrollView
    private lateinit var statusesContainer: LinearLayout
    private lateinit var statusesGrid: LinearLayout
    private var statusFilterVideo = true
    private lateinit var navStatuses: TextView
    private lateinit var scrollDownloads: ScrollView
    private lateinit var scrollSettings: ScrollView
    private lateinit var downloadsGrid: LinearLayout
    private lateinit var etSearchHistory: EditText
    private lateinit var selectionBar: LinearLayout
    private lateinit var tvSelectionCount: TextView

    private lateinit var tabVideo: TextView
    private lateinit var tabAudio: TextView
    private lateinit var navHome: TextView
    private lateinit var navDownloads: TextView
    private lateinit var navSettings: TextView
    private lateinit var rowAutoUpdate: View
    private lateinit var rowThemeCustomizer: View
    private lateinit var rowBgCustomizer: View
    private lateinit var rowShareApp: View
    private lateinit var rowSupportedPlatforms: View

    // Multi-select history state
    private var isSelectionMode = false
    private val selectedUris = linkedSetOf<Uri>()
    private var displayedItems: List<Pair<Uri, String>> = emptyList()
    private var historySearchQuery = ""

    // Preview debounce
    private var lastPreviewUrl = ""
    private val previewHandler = Handler(Looper.getMainLooper())
    private var previewRunnable: Runnable? = null

    // Updater
    private val channelId = "klip_dl_channel"
    private val updateChannelId = "klip_updates_channel"
    private val currentAppVersion = "2.7"
    private val githubLatestReleaseApi =
        "https://api.github.com/repos/mshwfy87-ui/klencod-kotlin-Klip_v2_2/releases/latest"
    private val websiteUrl = "https://mshwfy87-ui.github.io/Klip/"
    private var isCheckingUpdate = false

    // Activity Request Codes
    private val REQ_PICK_BG_IMAGE = 201
    private val REQ_PICK_BG_VIDEO = 202

    // Tutorial Overlay
    private var tourOverlay: FrameLayout? = null
    private var highlightedView: View? = null

    private fun tr(ar: String, en: String): String = if (isEn) en else ar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = getSharedPreferences("klip_prefs", Context.MODE_PRIVATE)
        isDark = prefs.getBoolean("dark_mode", true)
        accentHex = safeHex(prefs.getString("accent_hex", "#7C3AED"), "#7C3AED")
        accent2Hex = safeHex(prefs.getString("accent2_hex", "#3B82F6"), "#3B82F6")
        btnRadius = prefs.getFloat("btn_radius", 22f)
        bgType = prefs.getString("bg_type", "default") ?: "default"
        bgColorHex = safeHex(prefs.getString("bg_color_hex", "#000000"), "#000000")
        bgMediaUri = prefs.getString("bg_media_uri", "") ?: ""

        val savedLang = prefs.getString("app_lang", "system") ?: "system"
        isEn = when (savedLang) {
            "en" -> true
            "ar" -> false
            else -> Locale.getDefault().language.startsWith("en")
        }

        window.statusBarColor = bgPrimary()
        window.navigationBarColor = bgPrimary()

        createNotificationChannels()
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }

        rootWrapper = FrameLayout(this).apply {
            layoutDirection = if (isEn) View.LAYOUT_DIRECTION_LTR else View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(bgPrimary())
        }

        bgLayer = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        applyCustomBackground()

        val hasCustomMediaBg = (bgType == "image" || bgType == "video") && bgMediaUri.isNotBlank()
        mainContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(if (hasCustomMediaBg) Color.TRANSPARENT else bgPrimary())
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        buildTopBar()
        mainContainer.addView(topBar)

        val contentFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        buildHomePage()
        buildStatusesPage()
        buildDownloadsPage()
        buildSettingsPage()

        contentFrame.addView(scrollHome)
        contentFrame.addView(scrollStatuses)
        contentFrame.addView(scrollDownloads)
        contentFrame.addView(scrollSettings)
        mainContainer.addView(contentFrame)

        buildBottomNav()
        mainContainer.addView(bottomNav)

        val devFooter = TextView(this).apply {
            text = "تطوير ᴍ. ꜱʜᴀᴡǫɪ"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setBackgroundColor(cardBgInt())
            setPadding(0, 4, 0, 12)
        }
        applyGoldShimmer(devFooter)
        mainContainer.addView(devFooter)

        // ================= Centered Splash Screen =================
        val splashOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            isClickable = true
        }

        val splashIcon = ImageView(this).apply {
            setImageResource(R.drawable.app_icon)
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = makeRoundBg("#000000", accentHex, 36f)
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(210, 210).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = 28
            }
            scaleX = 0.7f
            scaleY = 0.7f
            alpha = 0f
        }

        val splashTitle = TextView(this).apply {
            text = "Klip"
            textSize = 34f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            alpha = 0f
        }

        val splashSub = TextView(this).apply {
            text = tr("تحميل سريع • بدون علامة مائية", "Fast Download • No Watermark")
            textSize = 13f
            setTextColor(Color.parseColor("#9CA3AF"))
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 26)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            alpha = 0f
        }

        val splashSig = TextView(this).apply {
            text = "تطوير ᴍ. ꜱʜᴀᴡǫɪ"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            alpha = 0f
        }
        applyGoldShimmer(splashSig)

        splashOverlay.addView(splashIcon)
        splashOverlay.addView(splashTitle)
        splashOverlay.addView(splashSub)
        splashOverlay.addView(splashSig)

        rootWrapper.addView(bgLayer)
        rootWrapper.addView(mainContainer)
        rootWrapper.addView(splashOverlay)
        setContentView(rootWrapper)

        // Smooth Splash Entrance Animation
        splashIcon.animate().scaleX(1f).scaleY(1f).alpha(1f)
            .setDuration(550).setInterpolator(OvershootInterpolator(1.2f)).start()
        splashTitle.animate().alpha(1f).setStartDelay(180).setDuration(400).start()
        splashSub.animate().alpha(1f).setStartDelay(280).setDuration(400).start()
        splashSig.animate().alpha(1f).setStartDelay(380).setDuration(450).start()

        Handler(Looper.getMainLooper()).postDelayed({
            splashOverlay.animate().alpha(0f).setDuration(380).withEndAction {
                splashOverlay.visibility = View.GONE
                onSplashFinished()
            }.start()
        }, 1550)

        handleIncomingIntent(intent)

        if (prefs.getBoolean("auto_paste", false) && etUrl.text.isEmpty()) {
            pasteFromClipboard()
        }

        // Silent update check (auto-download if enabled, otherwise notification with 2 buttons)
        val now = System.currentTimeMillis()
        val lastCheck = prefs.getLong("last_update_check_ms", 0L)
        if (prefs.getBoolean("auto_update", false)) {
            checkForAppUpdate(silent = true, autoDownload = true)
        } else if (now - lastCheck > 6 * 60 * 60 * 1000L) {
            prefs.edit().putLong("last_update_check_ms", now).apply()
            checkForAppUpdate(silent = true, autoDownload = false, notifyIfFound = true)
        }

        // Start yt-dlp & FFmpeg engine
        Thread {
            try {
                YoutubeDL.getInstance().init(application)
                FFmpeg.getInstance().init(application)
                isEngineReady = true
                runOnUiThread {
                    btnDownload.isEnabled = true
                    tvStatus.text = tr("جاهز! ألصق الرابط واضغط تحميل", "Ready! Paste a link and tap Download")
                    val cur = extractUrl(etUrl.text.toString().trim())
                    if (cur.startsWith("http")) fetchVideoPreview(cur)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    tvStatus.text = tr("خطأ في التهيئة: ${e.message}", "Init error: ${e.message}")
                }
            }
        }.start()

        switchTab(prefs.getInt("last_tab", 0))
        prefs.edit().putInt("last_tab", 0).apply()
    }

    override fun onResume() {
        super.onResume()
        try {
            bgVideoView?.start()
        } catch (_: Exception) {}
        if (currentTab == 1 && ::scrollStatuses.isInitialized) {
            loadWhatsAppStatuses()
        }
    }

    override fun onPause() {
        super.onPause()
        try {
            bgVideoView?.pause()
        } catch (_: Exception) {}
    }

    private fun onSplashFinished() {
        val lastSeenVersion = prefs.getString("last_seen_version", "") ?: ""
        if (lastSeenVersion != currentAppVersion) {
            prefs.edit().putString("last_seen_version", currentAppVersion).apply()
            showWhatsNewDialog {
                continueAfterWhatsNew()
            }
        } else {
            continueAfterWhatsNew()
        }
    }

    private fun continueAfterWhatsNew() {
        val tourDone = prefs.getBoolean("tour_home_done", false)
        if (!tourDone) {
            Handler(Looper.getMainLooper()).postDelayed({
                startHomeTour()
            }, 450)
        } else {
            maybeShowIslamicReminder()
        }
    }

    // ==================== One-Time What's New Popup ====================
    private fun showWhatsNewDialog(onClosed: () -> Unit) {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 30, 36, 20)
        }

        container.addView(TextView(this).apply {
            text = tr("🚀 الجديد في Klip v$currentAppVersion", "🚀 What's New in Klip v$currentAppVersion")
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, 14)
        })

        val features = listOf(
            tr("• جميع الجودات من 8K إلى 720p + تلقائي + MP3 مع عرض الحجم التقريبي وفحص مساحة الهاتف",
                "• All qualities from 8K to 720p + Auto + MP3 with estimated size & storage check"),
            tr("• قص الفيديو أو الصوت قبل الحفظ (بالمؤشر أو كتابة الدقيقة مثل 10:00 إلى 12:00)",
                "• Trim video/audio before saving (sliders or exact MM:SS like 10:00 to 12:00)"),
            tr("• إشعار ذكي عند توفر تحديث جديد مع زرين «تحديث الآن» و«لاحقاً» وسبب التحديث",
                "• Smart update notification with Update Now / Later buttons & release reason"),
            tr("• دمج لونين يدوياً (Hex) لصنع تدرج خاص بك مع معاينة فورية",
                "• Custom dual-color gradient builder (Hex) with live preview"),
            tr("• خلفية مخصصة للتطبيق: لون، صورة، أو فيديو صامت متكرر من المعرض",
                "• Custom app background: solid color, photo, or looping muted video"),
            tr("• حفظ حالات واتساب وواتساب الأعمال تلقائياً بضغطة واحدة (فيديو وصور)",
                "• Automatic WhatsApp & WA Business Status Saver (videos & photos)"),
            tr("• زر مشاركة التطبيق من الإعدادات وجولة شرح تفاعلية محدّثة",
                "• Share App button in Settings & updated interactive spotlight tour")
        )

        features.forEach { line ->
            container.addView(TextView(this).apply {
                text = line
                textSize = 13.5f
                setTextColor(Color.parseColor("#E5E7EB"))
                setLineSpacing(6f, 1f)
                setPadding(0, 0, 0, 12)
            })
        }

        val dialog = AlertDialog.Builder(this)
            .setView(ScrollView(this).apply {
                setBackgroundColor(Color.parseColor("#111118"))
                addView(container)
            })
            .setPositiveButton(tr("رائع، ابدأ الآن", "Awesome, Let's Go")) { _, _ ->
                onClosed()
            }
            .setCancelable(false)
            .create()
        dialog.show()
    }

    // ==================== Custom App Background Layer ====================
    private fun applyCustomBackground() {
        bgLayer.removeAllViews()
        bgVideoView = null

        when (bgType) {
            "color" -> {
                bgLayer.setBackgroundColor(Color.parseColor(bgColorHex))
            }
            "image" -> {
                if (bgMediaUri.isNotBlank()) {
                    try {
                        val iv = ImageView(this).apply {
                            scaleType = ImageView.ScaleType.CENTER_CROP
                            layoutParams = FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT
                            )
                            setImageURI(Uri.parse(bgMediaUri))
                        }
                        bgLayer.addView(iv)
                        bgLayer.addView(View(this).apply {
                            setBackgroundColor(Color.parseColor("#99000000"))
                            layoutParams = FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT
                            )
                        })
                    } catch (_: Exception) {
                        bgLayer.setBackgroundColor(bgPrimary())
                    }
                } else {
                    bgLayer.setBackgroundColor(bgPrimary())
                }
            }
            "video" -> {
                if (bgMediaUri.isNotBlank()) {
                    try {
                        val vv = VideoView(this).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                Gravity.CENTER
                            )
                            setVideoURI(Uri.parse(bgMediaUri))
                            setOnPreparedListener { mp ->
                                mp.isLooping = true
                                mp.setVolume(0f, 0f)
                                start()
                            }
                            setOnErrorListener { _, _, _ -> true }
                        }
                        bgVideoView = vv
                        bgLayer.addView(vv)
                        bgLayer.addView(View(this).apply {
                            setBackgroundColor(Color.parseColor("#99000000"))
                            layoutParams = FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT
                            )
                        })
                    } catch (_: Exception) {
                        bgLayer.setBackgroundColor(bgPrimary())
                    }
                } else {
                    bgLayer.setBackgroundColor(bgPrimary())
                }
            }
            else -> {
                bgLayer.setBackgroundColor(bgPrimary())
            }
        }
    }

    // ==================== Top Bar ====================
    private fun buildTopBar() {
        topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(36, 40, 36, 26)
            setBackgroundColor(cardBgInt())
        }

        val logoImg = ImageView(this).apply {
            setImageResource(R.drawable.app_icon)
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = makeRoundBg("#000000", borderCol(), 20f)
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(82, 82).apply { marginEnd = 20 }
        }

        val appTitle = TextView(this).apply {
            text = "Klip"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textPrimary())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val proBadge = TextView(this).apply {
            text = "PRO"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(22, 8, 22, 8)
            background = makeGradientBg(accentHex, accent2Hex, 30f)
        }

        topBar.addView(logoImg)
        topBar.addView(appTitle)
        topBar.addView(proBadge)
    }

    // ==================== 1. Home Page ====================
    private fun buildHomePage() {
        scrollHome = ScrollView(this)
        val pageHome = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(30, 30, 30, 30)
        }

        val topInputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        etUrl = EditText(this).apply {
            hint = tr("ألصق رابط الفيديو هنا...", "Paste video URL here...")
            setHintTextColor(Color.parseColor("#8B949E"))
            setTextColor(textPrimary())
            textSize = 14f
            isSingleLine = true
            setPadding(28, 28, 28, 28)
            background = makeRoundBg(bgCard(), borderCol(), btnRadius)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 14
            }
        }

        btnDownload = Button(this).apply {
            text = tr("تحميل", "Download")
            setTextColor(Color.WHITE)
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            isEnabled = false
            background = makeGradientBg(accentHex, accent2Hex, btnRadius)
            setPadding(34, 24, 34, 24)
            isAllCaps = false
        }
        addBounceEffect(btnDownload)

        topInputRow.addView(etUrl)
        topInputRow.addView(btnDownload)
        pageHome.addView(topInputRow)

        val quickRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 18, 0, 22)
        }

        btnPaste = Button(this).apply {
            text = tr("لصق من الحافظة", "Paste from Clipboard")
            setTextColor(textPrimary())
            textSize = 12.5f
            isAllCaps = false
            background = makeRoundBg(bgCard(), borderCol(), btnRadius)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 12
            }
            setOnClickListener { pasteFromClipboard() }
        }
        addBounceEffect(btnPaste)

        btnClear = Button(this).apply {
            text = tr("مسح", "Clear")
            setTextColor(Color.parseColor(accentHex))
            textSize = 12.5f
            isAllCaps = false
            background = makeRoundBg(bgCard(), borderCol(), btnRadius)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.52f)
            setOnClickListener {
                etUrl.setText("")
                lastPreviewUrl = ""
                currentVideoDurationSec = 0L
                currentVideoTitle = ""
                currentThumbBitmap = null
                currentMaxHeight = 0
                qualitySizesBytes.clear()
                resetTrim()
                previewBox.visibility = View.GONE
                tvPlatform.text = tr("تيك توك • يوتيوب • إنستا • فيسبوك • X • بنترست", "TikTok • YouTube • Insta • FB • X • Pinterest")
                tvStatus.text = tr("جاهز! ألصق الرابط واضغط تحميل", "Ready! Paste a link and tap Download")
                tvSizeInfo.text = buildDefaultStorageLine()
                tvSizeInfo.setTextColor(Color.parseColor("#8B949E"))
                btnOpenLast.visibility = View.GONE
                refreshModeButtons()
            }
        }
        addBounceEffect(btnClear)

        quickRow.addView(btnPaste)
        quickRow.addView(btnClear)
        pageHome.addView(quickRow)

        val centerCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(26, 28, 26, 26)
            background = makeRoundBg(bgCard(), borderCol(), 26f)
        }

        tvPlatform = TextView(this).apply {
            text = tr("تيك توك • يوتيوب • إنستا • فيسبوك • X • بنترست", "TikTok • YouTube • Insta • FB • X • Pinterest")
            setTextColor(Color.parseColor("#8B949E"))
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 12)
        }

        previewBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            visibility = View.GONE
            setPadding(0, 8, 0, 12)
        }
        ivThumb = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = makeRoundBg("#000000", borderCol(), 16f)
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 330
            ).apply { bottomMargin = 10 }
        }
        tvPreviewTitle = TextView(this).apply {
            setTextColor(textPrimary())
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
        }
        previewBox.addView(ivThumb)
        previewBox.addView(tvPreviewTitle)

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 18)
        }

        tvStatus = TextView(this).apply {
            text = tr("جاري تهيئة المحرك...", "Initializing engine...")
            setTextColor(textPrimary())
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 16)
        }

        btnOpenLast = Button(this).apply {
            text = tr("تشغيل الفيديو المحمّل", "Play Downloaded File")
            setTextColor(Color.WHITE)
            isAllCaps = false
            background = makeGradientBg(accentHex, accent2Hex, btnRadius)
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 16 }
            setOnClickListener {
                lastSavedUri?.let { uri ->
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, if (selectedMode == 6) "audio/*" else "video/mp4")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(intent, tr("فتح بواسطة", "Open with")))
                }
            }
        }
        addBounceEffect(btnOpenLast)

        val divider = View(this).apply {
            setBackgroundColor(Color.parseColor(borderCol()))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 2).apply {
                bottomMargin = 18
            }
        }

        // Scrollable Quality Row: Auto, 8K, 4K, 2K, 1080p, 720p, MP3
        qualityScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 12 }
        }
        modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 2, 4, 2)
        }

        val qualityLabels = listOf(
            tr("تلقائي", "Auto"),
            "8K",
            "4K",
            "2K",
            "1080p",
            "720p",
            "MP3"
        )
        qualityButtons.clear()
        qualityLabels.forEachIndexed { idx, label ->
            val b = Button(this).apply {
                text = label
                isAllCaps = false
                minimumWidth = 0
                minWidth = 0
                setPadding(30, 16, 30, 16)
                setOnClickListener {
                    selectedMode = idx
                    refreshModeButtons()
                    updateSizeAndStorageInfo()
                }
            }
            addBounceEffect(b)
            qualityButtons.add(b)
            modeRow.addView(b)
        }
        qualityScroll.addView(modeRow)
        refreshModeButtons()

        // Estimated File Size & Storage Check line
        tvSizeInfo = TextView(this).apply {
            text = buildDefaultStorageLine()
            setTextColor(Color.parseColor("#8B949E"))
            textSize = 11.8f
            gravity = Gravity.CENTER
            setPadding(8, 2, 8, 16)
        }

        // Trim Clip Button
        btnTrim = Button(this).apply {
            text = tr("✂ قص المقطع قبل الحفظ (Trim)", "✂ Trim Clip Before Saving")
            setTextColor(textPrimary())
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            isAllCaps = false
            background = makeRoundBg(if (isDark) "#0E0E16" else "#F1F5F9", accentHex, btnRadius)
            setPadding(24, 18, 24, 18)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener { showTrimDialog() }
        }
        addBounceEffect(btnTrim)

        centerCard.addView(tvPlatform)
        centerCard.addView(previewBox)
        centerCard.addView(progressBar)
        centerCard.addView(tvStatus)
        centerCard.addView(btnOpenLast)
        centerCard.addView(divider)
        centerCard.addView(qualityScroll)
        centerCard.addView(tvSizeInfo)
        centerCard.addView(btnTrim)
        pageHome.addView(centerCard)

        // Note: Static "مميزات Klip" card removed in v2.7 and replaced with one-time What's New dialog.
        scrollHome.addView(pageHome)

        // Fast URL watcher (220ms debounce)
        etUrl.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val clean = extractUrl(s?.toString()?.trim() ?: "")
                previewRunnable?.let { previewHandler.removeCallbacks(it) }
                if (clean.startsWith("http")) {
                    detectPlatform(clean)
                    val r = Runnable { fetchVideoPreview(clean) }
                    previewRunnable = r
                    previewHandler.postDelayed(r, 220)
                } else {
                    lastPreviewUrl = ""
                    currentVideoDurationSec = 0L
                    currentVideoTitle = ""
                    currentThumbBitmap = null
                    currentMaxHeight = 0
                    qualitySizesBytes.clear()
                    resetTrim()
                    previewBox.visibility = View.GONE
                    tvPlatform.text = tr("تيك توك • يوتيوب • إنستا • فيسبوك • X • بنترست", "TikTok • YouTube • Insta • FB • X • Pinterest")
                    tvSizeInfo.text = buildDefaultStorageLine()
                    tvSizeInfo.setTextColor(Color.parseColor("#8B949E"))
                    refreshModeButtons()
                }
            }
        })

        // Fast concurrent download with 8K->720p + Auto + MP3 + Optional Trim
        btnDownload.setOnClickListener {
            val url = extractUrl(etUrl.text.toString().trim())
            if (url.isEmpty() || !url.startsWith("http")) {
                tvStatus.text = tr("الرجاء وضع رابط صحيح أولاً", "Please enter a valid URL first")
                return@setOnClickListener
            }
            if (!isEngineReady) return@setOnClickListener

            val isAudio = selectedMode == 6
            val estBytes = qualitySizesBytes[selectedMode] ?: 0L
            val freeBytes = getAvailableStorageBytes()
            if (estBytes > 0 && freeBytes > 0 && estBytes > freeBytes) {
                AlertDialog.Builder(this)
                    .setTitle(tr("تحذير مساحة التخزين", "Low Storage Warning"))
                    .setMessage(tr(
                        "الحجم التقريبي للملف (${formatBytes(estBytes)}) أكبر من المساحة المتاحة (${formatBytes(freeBytes)}). هل تريد المتابعة؟",
                        "Estimated size (${formatBytes(estBytes)}) exceeds free space (${formatBytes(freeBytes)}). Continue anyway?"
                    ))
                    .setPositiveButton(tr("متابعة", "Continue")) { _, _ -> startDownloadJob(url, isAudio) }
                    .setNegativeButton(tr("إلغاء", "Cancel"), null)
                    .show()
                return@setOnClickListener
            }

            startDownloadJob(url, isAudio)
        }
    }

    private fun startDownloadJob(url: String, isAudio: Boolean) {
        btnDownload.isEnabled = false
        btnOpenLast.visibility = View.GONE
        progressBar.visibility = View.VISIBLE
        progressBar.progress = 0
        tvStatus.text = tr("جاري بدء التحميل السريع...", "Starting fast download...")
        showProgressNotification(tr("جاري بدء التحميل...", "Starting download..."), 0, true)

        val localMode = selectedMode
        val localTrim = trimEnabled && trimEndSec > trimStartSec
        val localStart = formatSeconds(trimStartSec)
        val localEnd = formatSeconds(trimEndSec)

        Thread {
            try {
                val tempDir = File(cacheDir, "klip_temp").apply {
                    if (exists()) deleteRecursively()
                    mkdirs()
                }
                val req = YoutubeDLRequest(url)
                req.addOption("--no-playlist")
                req.addOption("--no-warnings")
                req.addOption("--concurrent-fragments", "8")
                req.addOption("--buffer-size", "16K")
                req.addOption("--retries", "3")
                req.addOption("-o", "${tempDir.absolutePath}/%(title).60s.%(ext)s")

                if (localTrim) {
                    req.addOption("--download-sections", "*$localStart-$localEnd")
                    req.addOption("--force-keyframes-at-cuts")
                }

                when (localMode) {
                    0 -> { // Auto best
                        req.addOption("-f", "bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/best")
                        req.addOption("--merge-output-format", "mp4")
                    }
                    1 -> { // 8K
                        req.addOption("-f", "bestvideo[height<=4320]+bestaudio/best[height<=4320]/best")
                        req.addOption("--merge-output-format", "mp4")
                    }
                    2 -> { // 4K
                        req.addOption("-f", "bestvideo[height<=2160]+bestaudio/best[height<=2160]/best")
                        req.addOption("--merge-output-format", "mp4")
                    }
                    3 -> { // 2K
                        req.addOption("-f", "bestvideo[height<=1440]+bestaudio/best[height<=1440]/best")
                        req.addOption("--merge-output-format", "mp4")
                    }
                    4 -> { // 1080p
                        req.addOption("-f", "bestvideo[height<=1080][ext=mp4]+bestaudio[ext=m4a]/best[height<=1080][ext=mp4]/best")
                        req.addOption("--merge-output-format", "mp4")
                    }
                    5 -> { // 720p
                        req.addOption("-f", "bestvideo[height<=720][ext=mp4]+bestaudio[ext=m4a]/best[height<=720][ext=mp4]/best")
                        req.addOption("--merge-output-format", "mp4")
                    }
                    6 -> { // MP3
                        req.addOption("-x")
                        req.addOption("--audio-format", "mp3")
                        req.addOption("--audio-quality", "0")
                    }
                }

                YoutubeDL.getInstance().execute(req) { progress, eta, _ ->
                    val p = progress.toInt().coerceIn(0, 100)
                    showProgressNotification(tr("جاري التحميل ($p%)", "Downloading ($p%)"), p, false)
                    runOnUiThread {
                        progressBar.progress = p
                        tvStatus.text = if (eta > 0) {
                            tr("جاري التحميل: $p% • متبقي ${eta}ث", "Downloading: $p% • ${eta}s left")
                        } else {
                            tr("جاري التحميل: $p%", "Downloading: $p%")
                        }
                    }
                }

                val downloadedFile = tempDir.listFiles()?.firstOrNull()
                    ?: throw Exception("Downloaded file not found")

                val savedUri = saveToMediaGallery(downloadedFile, isAudio)
                downloadedFile.delete()
                lastSavedUri = savedUri

                showDoneNotification(tr("تم التحميل بنجاح", "Download Complete"), downloadedFile.name)
                runOnUiThread {
                    btnDownload.isEnabled = true
                    progressBar.progress = 100
                    tvStatus.text = tr("تم الحفظ بنجاح في المعرض والسجل!", "Saved to Gallery & History!")
                    if (savedUri != null) btnOpenLast.visibility = View.VISIBLE
                }
            } catch (e: Exception) {
                val (reason, solution) = explainDownloadError(e.message ?: "")
                showDoneNotification(tr("فشل التحميل", "Download Failed"), reason)
                runOnUiThread {
                    btnDownload.isEnabled = true
                    progressBar.visibility = View.GONE
                    tvStatus.text = tr("فشل التحميل: $reason", "Failed: $reason")
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle(tr("تعذر إتمام التحميل", "Download Failed"))
                        .setMessage(tr("السبب:\n$reason\n\nالحل المقترح:\n$solution", "Reason:\n$reason\n\nSolution:\n$solution"))
                        .setPositiveButton(tr("إعادة المحاولة", "Retry")) { _, _ -> btnDownload.performClick() }
                        .setNegativeButton(tr("إغلاق", "Close"), null)
                        .show()
                }
            }
        }.start()
    }

    private fun refreshModeButtons() {
        val baseLabels = listOf(
            tr("تلقائي", "Auto"),
            "8K",
            "4K",
            "2K",
            "1080p",
            "720p",
            "MP3"
        )
        qualityButtons.forEachIndexed { idx, b ->
            val label = if (idx == 0 && currentMaxHeight > 0) {
                "${baseLabels[idx]} (${heightLabel(currentMaxHeight)})"
            } else {
                baseLabels[idx]
            }
            b.text = label
            b.textSize = 12f
            val selected = selectedMode == idx
            b.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
            b.setTextColor(if (selected) Color.WHITE else Color.parseColor("#8B949E"))
            b.background = if (selected) {
                makeGradientBg(accentHex, accent2Hex, btnRadius)
            } else {
                makeRoundBg(if (isDark) "#000000" else "#F4F6F8", borderCol(), btnRadius)
            }
            b.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                if (idx < qualityButtons.size - 1) marginEnd = 10
            }
        }
    }

    private fun heightLabel(h: Int): String = when {
        h >= 4000 -> "8K"
        h >= 2000 -> "4K"
        h >= 1300 -> "2K"
        h >= 1000 -> "1080p"
        h >= 700 -> "720p"
        h > 0 -> "${h}p"
        else -> ""
    }

    private fun updateSizeAndStorageInfo() {
        val freeBytes = getAvailableStorageBytes()
        val estBytes = qualitySizesBytes[selectedMode] ?: 0L
        val modeNames = listOf(tr("تلقائي", "Auto"), "8K", "4K", "2K", "1080p", "720p", "MP3")
        val modeName = modeNames.getOrElse(selectedMode) { "Auto" }

        val msg = when {
            estBytes > 0 && freeBytes > 0 && estBytes > freeBytes -> {
                tvSizeInfo.setTextColor(Color.parseColor("#EF4444"))
                tr("⚠ الحجم التقريبي ($modeName): ${formatBytes(estBytes)} — المساحة المتاحة: ${formatBytes(freeBytes)} (غير كافية)",
                    "⚠ Est. ($modeName): ${formatBytes(estBytes)} — Free: ${formatBytes(freeBytes)} (Low)")
            }
            estBytes > 0 -> {
                tvSizeInfo.setTextColor(Color.parseColor("#10B981"))
                tr("الجودة: $modeName • الحجم التقريبي: ${formatBytes(estBytes)} • المتاح: ${formatBytes(freeBytes)}",
                    "Quality: $modeName • Est.: ${formatBytes(estBytes)} • Free: ${formatBytes(freeBytes)}")
            }
            currentMaxHeight > 0 -> {
                tvSizeInfo.setTextColor(Color.parseColor("#8B949E"))
                tr("أعلى جودة متاحة: ${heightLabel(currentMaxHeight)} • المساحة المتاحة: ${formatBytes(freeBytes)}",
                    "Best available: ${heightLabel(currentMaxHeight)} • Free: ${formatBytes(freeBytes)}")
            }
            else -> {
                tvSizeInfo.setTextColor(Color.parseColor("#8B949E"))
                buildDefaultStorageLine()
            }
        }
        tvSizeInfo.text = msg
    }

    private fun buildDefaultStorageLine(): String {
        val freeBytes = getAvailableStorageBytes()
        return if (freeBytes > 0) {
            tr("المساحة المتاحة على الجهاز: ${formatBytes(freeBytes)}", "Free storage: ${formatBytes(freeBytes)}")
        } else {
            tr("اختر الجودة المناسبة أو اتركها تلقائي", "Pick quality or leave on Auto")
        }
    }

    private fun getAvailableStorageBytes(): Long {
        return try {
            val stat = StatFs(Environment.getDataDirectory().path)
            stat.availableBytes
        } catch (_: Exception) {
            0L
        }
    }

    private fun formatBytes(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            String.format(Locale.US, "%.1f GB", mb / 1024.0)
        } else {
            String.format(Locale.US, "%.1f MB", mb)
        }
    }

    private fun formatSeconds(sec: Long): String {
        val s = sec.coerceAtLeast(0L)
        val h = s / 3600
        val m = (s % 3600) / 60
        val r = s % 60
        return if (h > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", h, m, r)
        } else {
            String.format(Locale.US, "%02d:%02d", m, r)
        }
    }

    private fun parseTimeToSeconds(raw: String): Long? {
        val clean = raw.trim()
        if (clean.isEmpty()) return null
        val parts = clean.split(":").map { it.trim().toLongOrNull() ?: return null }
        return when (parts.size) {
            1 -> parts[0]
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> null
        }
    }

    private fun resetTrim() {
        trimEnabled = false
        trimStartSec = 0L
        trimEndSec = currentVideoDurationSec
        btnTrim.text = tr("✂ قص المقطع قبل الحفظ (Trim)", "✂ Trim Clip Before Saving")
    }

    // ==================== Interactive Video/Audio Trim Dialog ====================
    private fun showTrimDialog() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(34, 24, 34, 16)
        }

        if (currentThumbBitmap != null) {
            container.addView(ImageView(this).apply {
                setImageBitmap(currentThumbBitmap)
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = makeRoundBg("#000000", borderCol(), 16f)
                clipToOutline = true
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 240
                ).apply { bottomMargin = 12 }
            })
        }

        if (currentVideoTitle.isNotBlank()) {
            container.addView(TextView(this).apply {
                text = currentVideoTitle
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, 0, 0, 8)
            })
        }

        val hasDuration = currentVideoDurationSec > 0L
        val maxDur = if (hasDuration) currentVideoDurationSec.toInt() else 600

        container.addView(TextView(this).apply {
            text = if (hasDuration) {
                tr("مدة الفيديو: ${formatSeconds(currentVideoDurationSec)} — حدد وقت البداية والنهاية بالمؤشر أو كتابة الوقت",
                    "Duration: ${formatSeconds(currentVideoDurationSec)} — use sliders or type exact timestamps")
            } else {
                tr("اكتب وقت البداية والنهاية (مثال: 10:00 إلى 12:00 أو 01:05 إلى 02:30)",
                    "Type start and end time (e.g. 10:00 to 12:00 or 01:05 to 02:30)")
            }
            textSize = 12f
            setTextColor(Color.parseColor("#8B949E"))
            setPadding(0, 0, 0, 14)
        })

        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 14 }
        }

        val etStart = EditText(this).apply {
            hint = tr("من (00:00)", "Start (00:00)")
            setText(formatSeconds(if (trimEnabled) trimStartSec else 0L))
            isSingleLine = true
            gravity = Gravity.CENTER
            setPadding(18, 18, 18, 18)
            background = makeRoundBg("#14141E", borderCol(), 14f)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#8B949E"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 10 }
        }
        val etEnd = EditText(this).apply {
            hint = tr("إلى (02:00)", "End (02:00)")
            val initialEnd = when {
                trimEnabled && trimEndSec > 0 -> trimEndSec
                hasDuration -> currentVideoDurationSec
                else -> 60L
            }
            setText(formatSeconds(initialEnd))
            isSingleLine = true
            gravity = Gravity.CENTER
            setPadding(18, 18, 18, 18)
            background = makeRoundBg("#14141E", borderCol(), 14f)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#8B949E"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        inputRow.addView(etStart)
        inputRow.addView(etEnd)
        container.addView(inputRow)

        val seekStartLabel = TextView(this).apply {
            text = tr("بداية القص", "Trim Start")
            textSize = 12f
        }
        val seekStart = SeekBar(this).apply {
            max = maxDur
            progress = (if (trimEnabled) trimStartSec else 0L).toInt().coerceIn(0, maxDur)
        }
        val seekEndLabel = TextView(this).apply {
            text = tr("نهاية القص", "Trim End")
            textSize = 12f
            setPadding(0, 10, 0, 0)
        }
        val seekEnd = SeekBar(this).apply {
            max = maxDur
            progress = (if (trimEnabled && trimEndSec > 0) trimEndSec else if (hasDuration) currentVideoDurationSec else 60L)
                .toInt().coerceIn(0, maxDur)
        }

        if (hasDuration) {
            seekStart.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) etStart.setText(formatSeconds(p.toLong()))
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
            seekEnd.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) etEnd.setText(formatSeconds(p.toLong()))
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
            container.addView(seekStartLabel)
            container.addView(seekStart)
            container.addView(seekEndLabel)
            container.addView(seekEnd)
        }

        AlertDialog.Builder(this)
            .setTitle(tr("قص المقطع قبل الحفظ", "Trim Clip Before Saving"))
            .setView(ScrollView(this).apply { addView(container) })
            .setPositiveButton(tr("تطبيق القص", "Apply Trim")) { _, _ ->
                val s = parseTimeToSeconds(etStart.text.toString())
                val e = parseTimeToSeconds(etEnd.text.toString())
                if (s == null || e == null || e <= s) {
                    Toast.makeText(this, tr("تأكد أن وقت النهاية أكبر من وقت البداية", "End time must be after start time"), Toast.LENGTH_LONG).show()
                } else {
                    trimEnabled = true
                    trimStartSec = s
                    trimEndSec = e
                    btnTrim.text = tr("✂ مقصوص: ${formatSeconds(s)} – ${formatSeconds(e)}", "✂ Trim: ${formatSeconds(s)} – ${formatSeconds(e)}")
                }
            }
            .setNeutralButton(tr("تحميل كامل", "Full Video")) { _, _ ->
                resetTrim()
            }
            .setNegativeButton(tr("إلغاء", "Cancel"), null)
            .show()
    }

    // ==================== 2. Downloads Page (Search + Multi-Select Delete) ====================
    private fun buildDownloadsPage() {
        scrollDownloads = ScrollView(this).apply { visibility = View.GONE }
        val pageDownloads = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
        }

        val filterBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, 16)
        }
        tabVideo = TextView(this).apply {
            text = tr("فيديو", "Video")
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, 18, 0, 18)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 10 }
            setOnClickListener {
                historyFilterAudio = false
                exitSelectionMode()
                loadDownloadsGrid()
            }
        }
        tabAudio = TextView(this).apply {
            text = tr("موسيقى MP3", "MP3 Audio")
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, 18, 0, 18)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                historyFilterAudio = true
                exitSelectionMode()
                loadDownloadsGrid()
            }
        }
        filterBar.addView(tabVideo)
        filterBar.addView(tabAudio)
        pageDownloads.addView(filterBar)

        etSearchHistory = EditText(this).apply {
            hint = tr("بحث في السجل...", "Search history...")
            setHintTextColor(Color.parseColor("#8B949E"))
            setTextColor(textPrimary())
            textSize = 13f
            isSingleLine = true
            setPadding(24, 18, 24, 18)
            background = makeRoundBg(bgCard(), borderCol(), btnRadius)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 14 }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    historySearchQuery = s?.toString()?.trim()?.lowercase() ?: ""
                    loadDownloadsGrid()
                }
            })
        }
        pageDownloads.addView(etSearchHistory)

        selectionBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(18, 14, 18, 14)
            background = makeRoundBg(bgCard(), accentHex, 18f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 14 }
        }
        tvSelectionCount = TextView(this).apply {
            text = "0"
            setTextColor(textPrimary())
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnSelectAll = TextView(this).apply {
            text = tr("تحديد الكل", "Select All")
            setTextColor(Color.WHITE)
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setPadding(16, 10, 16, 10)
            background = makeRoundBg("#252532", borderCol(), 14f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = 8 }
            setOnClickListener {
                if (selectedUris.size == displayedItems.size) {
                    selectedUris.clear()
                } else {
                    displayedItems.forEach { selectedUris.add(it.first) }
                }
                updateSelectionBar()
                loadDownloadsGrid()
            }
        }
        val btnDeleteSelected = TextView(this).apply {
            text = tr("حذف المحدد", "Delete")
            setTextColor(Color.WHITE)
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setPadding(16, 10, 16, 10)
            background = makeRoundBg("#DC2626", "#EF4444", 14f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = 8 }
            setOnClickListener { confirmBulkDelete() }
        }
        val btnCancelSelect = TextView(this).apply {
            text = "✕"
            setTextColor(textPrimary())
            textSize = 14f
            setPadding(14, 8, 14, 8)
            setOnClickListener {
                exitSelectionMode()
                loadDownloadsGrid()
            }
        }
        selectionBar.addView(tvSelectionCount)
        selectionBar.addView(btnSelectAll)
        selectionBar.addView(btnDeleteSelected)
        selectionBar.addView(btnCancelSelect)
        pageDownloads.addView(selectionBar)

        downloadsGrid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        pageDownloads.addView(downloadsGrid)
        scrollDownloads.addView(pageDownloads)
    }

    private fun updateSelectionBar() {
        if (isSelectionMode) {
            selectionBar.visibility = View.VISIBLE
            tvSelectionCount.text = tr("محدد: ${selectedUris.size}", "Selected: ${selectedUris.size}")
        } else {
            selectionBar.visibility = View.GONE
        }
    }

    private fun exitSelectionMode() {
        isSelectionMode = false
        selectedUris.clear()
        updateSelectionBar()
    }

    private fun confirmBulkDelete() {
        if (selectedUris.isEmpty()) return
        val count = selectedUris.size
        AlertDialog.Builder(this)
            .setTitle(tr("تأكيد المسح", "Confirm Delete"))
            .setMessage(tr("هل أنت متأكد من حذف $count ملفات محددة؟", "Delete $count selected file(s)?"))
            .setPositiveButton(tr("حذف", "Delete")) { _, _ ->
                var deleted = 0
                selectedUris.toList().forEach { uri ->
                    try {
                        contentResolver.delete(uri, null, null)
                        deleted++
                    } catch (_: Exception) {}
                }
                exitSelectionMode()
                loadDownloadsGrid()
                Toast.makeText(this, tr("تم حذف $deleted ملفات", "Deleted $deleted file(s)"), Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(tr("إلغاء", "Cancel"), null)
            .show()
    }

    // ==================== 3. Settings Page ====================
    private fun buildSettingsPage() {
        scrollSettings = ScrollView(this).apply { visibility = View.GONE }
        val pageSettings = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 28, 28, 28)
        }

        val banner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(30, 30, 30, 30)
            background = makeGradientBg(accentHex, accent2Hex, 24f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 22 }
        }
        banner.addView(TextView(this).apply {
            text = tr("Klip v$currentAppVersion — النسخة الكاملة", "Klip v$currentAppVersion — Full Edition")
            setTextColor(Color.WHITE)
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
        })
        banner.addView(TextView(this).apply {
            text = tr("بدون إعلانات • 8K حتى 720p • قص المقطع • مجاني 100%", "Ad-free • 8K to 720p • Trim • 100% Free")
            setTextColor(Color.parseColor("#E5E7EB"))
            textSize = 12.5f
            setPadding(0, 6, 0, 0)
        })
        pageSettings.addView(banner)

        val swAutoPaste = Switch(this).apply {
            text = tr("لصق الرابط تلقائياً عند فتح التطبيق", "Auto-paste link on launch")
            setTextColor(textPrimary())
            textSize = 14.5f
            isChecked = prefs.getBoolean("auto_paste", false)
            setPadding(26, 26, 26, 26)
            background = makeRoundBg(bgCard(), borderCol(), 18f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 14 }
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("auto_paste", checked).apply() }
        }
        pageSettings.addView(swAutoPaste)

        val swAutoUpdate = Switch(this).apply {
            text = tr("التحديث التلقائي للتطبيق", "Auto-update app")
            setTextColor(textPrimary())
            textSize = 14.5f
            isChecked = prefs.getBoolean("auto_update", false)
            setPadding(26, 26, 26, 26)
            background = makeRoundBg(bgCard(), borderCol(), 18f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 14 }
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean("auto_update", checked).apply()
                if (checked) {
                    Toast.makeText(this@MainActivity, tr("تم تفعيل التحديث التلقائي، جاري الفحص...", "Auto-update enabled, checking..."), Toast.LENGTH_SHORT).show()
                    checkForAppUpdate(silent = true, autoDownload = true)
                }
            }
        }
        rowAutoUpdate = swAutoUpdate
        pageSettings.addView(swAutoUpdate)

        rowThemeCustomizer = makeSettingRow(
            tr("مظهر التطبيق والألوان", "Colors & Button Style"),
            tr("تدرج مخصص بلونين (Hex) وشكل الأزرار", "Custom dual-color gradient (Hex) & shapes")
        ) { showThemeCustomizerDialog() }
        pageSettings.addView(rowThemeCustomizer)

        val bgDesc = when (bgType) {
            "color" -> tr("لون مخصص ($bgColorHex)", "Solid color ($bgColorHex)")
            "image" -> tr("صورة من المعرض", "Gallery photo")
            "video" -> tr("فيديو متكرر من المعرض", "Looping gallery video")
            else -> tr("الافتراضي (أسود OLED)", "Default (OLED Black)")
        }
        rowBgCustomizer = makeSettingRow(
            tr("خلفية التطبيق", "App Background"),
            bgDesc
        ) { showBackgroundCustomizerDialog() }
        pageSettings.addView(rowBgCustomizer)

        pageSettings.addView(makeSettingRow(
            tr("السمة الحالية", "Current Theme"),
            if (isDark) tr("الوضع الأسود الداكن (OLED)", "OLED Dark Mode") else tr("الوضع الفاتح", "Light Mode")
        ) {
            prefs.edit().putBoolean("dark_mode", !isDark).putInt("last_tab", 3).apply()
            recreate()
        })

        val langLabel = when (prefs.getString("app_lang", "system")) {
            "ar" -> "العربية"
            "en" -> "English"
            else -> tr("تلقائي (لغة الجهاز)", "System Default")
        }
        pageSettings.addView(makeSettingRow(
            tr("اللغة / Language", "Language / اللغة"),
            langLabel
        ) { showLanguageDialog() })

        rowSupportedPlatforms = makeSettingRow(
            tr("المنصات المدعومة", "Supported Platforms"),
            tr("عرض كل البرامج والمواقع مع شعاراتها", "View all apps with animated badges")
        ) { showSupportedPlatformsDialog() }
        pageSettings.addView(rowSupportedPlatforms)

        rowShareApp = makeSettingRow(
            tr("مشاركة التطبيق", "Share App"),
            tr("أرسل رابط موقع Klip لأصدقائك", "Send Klip website link to friends")
        ) { shareApp() }
        pageSettings.addView(rowShareApp)

        pageSettings.addView(makeSettingRow(
            tr("إعادة الجولة التعليمية", "Replay Interactive Tour"),
            tr("شرح تفاعلي لجميع الأزرار خطوة بخطوة", "Step-by-step spotlight walkthrough")
        ) {
            prefs.edit()
                .putBoolean("tour_home_done", false)
                .putBoolean("tour_history_done", false)
                .putBoolean("tour_settings_done", false)
                .apply()
            switchTab(0)
            Handler(Looper.getMainLooper()).postDelayed({ startHomeTour() }, 250)
        })

        pageSettings.addView(makeSettingRow(
            tr("تحديث التطبيق", "Update App"),
            tr("الإصدار الحالي v$currentAppVersion — اضغط للفحص", "Current v$currentAppVersion — Tap to check")
        ) { checkForAppUpdate(silent = false, autoDownload = false) })

        pageSettings.addView(makeSettingRow(
            tr("تحديث محرك التحميل", "Update Core Engine"),
            tr("تحديث دعم المنصات في الخلفية", "Refresh platform extractors")
        ) {
            Toast.makeText(this, tr("جاري تحديث المحرك...", "Updating engine..."), Toast.LENGTH_SHORT).show()
            Thread {
                try {
                    val status = YoutubeDL.getInstance().updateYoutubeDL(application)
                    runOnUiThread {
                        val msg = if (status.toString().contains("ALREADY_UP_TO_DATE")) {
                            tr("المحرك محدّث لأحدث إصدار", "Engine is up to date")
                        } else {
                            tr("تم تحديث المحرك بنجاح!", "Engine updated!")
                        }
                        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                    }
                } catch (_: Exception) {
                    runOnUiThread { Toast.makeText(this, tr("تعذر التحديث، تحقق من الإنترنت", "Update failed, check internet"), Toast.LENGTH_LONG).show() }
                }
            }.start()
        })

        pageSettings.addView(makeSettingRow(
            tr("خدمة العملاء", "Customer Support"),
            tr("تواصل معنا للدعم والاقتراحات", "Contact us for support & feedback")
        ) {
            try {
                val mailIntent = Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("mailto:mix712xr@gmail.com")
                    putExtra(Intent.EXTRA_SUBJECT, "دعم تطبيق Klip")
                }
                startActivity(Intent.createChooser(mailIntent, tr("التواصل عبر البريد", "Send Email")))
            } catch (_: Exception) {
                Toast.makeText(this, tr("لا يوجد تطبيق بريد إلكتروني متاح", "No email app found"), Toast.LENGTH_SHORT).show()
            }
        })

        pageSettings.addView(TextView(this).apply {
            text = "Klip v$currentAppVersion • Movies/Klip"
            setTextColor(Color.parseColor("#8B949E"))
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, 26, 0, 20)
        })

        scrollSettings.addView(pageSettings)
    }

    private fun shareApp() {
        val shareText = tr(
            "حمّل تطبيق Klip لتحميل الفيديوهات بدون علامة مائية حتى 8K مع قص المقطع:\n$websiteUrl",
            "Download Klip for watermark-free videos up to 8K with built-in clipping:\n$websiteUrl"
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        startActivity(Intent.createChooser(intent, tr("مشاركة Klip", "Share Klip")))
    }

    // ==================== Bottom Navigation (4 Tabs) ====================
    private fun buildBottomNav() {
        bottomNav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(cardBgInt())
            setPadding(8, 22, 8, 16)
        }
        navHome = makeNavTab(tr("الرئيسية", "Home"))
        navStatuses = makeNavTab(tr("الحالات", "Statuses"))
        navDownloads = makeNavTab(tr("السجل", "History"))
        navSettings = makeNavTab(tr("الإعدادات", "Settings"))

        navHome.setOnClickListener { switchTab(0) }
        navStatuses.setOnClickListener { switchTab(1) }
        navDownloads.setOnClickListener { switchTab(2) }
        navSettings.setOnClickListener { switchTab(3) }

        bottomNav.addView(navHome)
        bottomNav.addView(navStatuses)
        bottomNav.addView(navDownloads)
        bottomNav.addView(navSettings)
    }

    private fun switchTab(tab: Int) {
        currentTab = tab
        scrollHome.visibility = if (tab == 0) View.VISIBLE else View.GONE
        scrollStatuses.visibility = if (tab == 1) View.VISIBLE else View.GONE
        scrollDownloads.visibility = if (tab == 2) View.VISIBLE else View.GONE
        scrollSettings.visibility = if (tab == 3) View.VISIBLE else View.GONE

        navHome.setTextColor(if (tab == 0) Color.parseColor(accentHex) else Color.parseColor("#8B949E"))
        navStatuses.setTextColor(if (tab == 1) Color.parseColor(accentHex) else Color.parseColor("#8B949E"))
        navDownloads.setTextColor(if (tab == 2) Color.parseColor(accentHex) else Color.parseColor("#8B949E"))
        navSettings.setTextColor(if (tab == 3) Color.parseColor(accentHex) else Color.parseColor("#8B949E"))

        when (tab) {
            1 -> loadWhatsAppStatuses()
            2 -> {
                loadDownloadsGrid()
                if (!prefs.getBoolean("tour_history_done", false) && prefs.getBoolean("tour_home_done", false)) {
                    Handler(Looper.getMainLooper()).postDelayed({ startHistoryTour() }, 300)
                }
            }
            3 -> {
                if (!prefs.getBoolean("tour_settings_done", false) && prefs.getBoolean("tour_home_done", false)) {
                    Handler(Looper.getMainLooper()).postDelayed({ startSettingsTour() }, 300)
                }
            }
        }
    }

    // ==================== Automatic WhatsApp Status Saver ====================
    private fun buildStatusesPage() {
        scrollStatuses = ScrollView(this).apply { visibility = View.GONE }
        statusesContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
        }
        statusesGrid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scrollStatuses.addView(statusesContainer)
    }

    private fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requestAllFilesAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val i = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(i)
            } catch (_: Exception) {
                try {
                    startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                } catch (_: Exception) {
                    Toast.makeText(this, tr("تعذر فتح إعدادات الصلاحية", "Could not open permission settings"), Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), 102)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 102 && currentTab == 1) {
            loadWhatsAppStatuses()
        }
    }

    private fun getWhatsAppStatusFiles(videosOnly: Boolean): List<File> {
        val extRoot = Environment.getExternalStorageDirectory()
        val dirs = listOf(
            File(extRoot, "Android/media/com.whatsapp/WhatsApp/Media/.Statuses"),
            File(extRoot, "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses"),
            File(extRoot, "WhatsApp/Media/.Statuses"),
            File(extRoot, "WhatsApp Business/Media/.Statuses")
        )
        val result = mutableListOf<File>()
        dirs.forEach { dir ->
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles()?.forEach { f ->
                    if (f.isFile && !f.name.equals(".nomedia", true)) {
                        val ext = f.extension.lowercase(Locale.US)
                        val isVid = ext == "mp4" || ext == "mkv" || ext == "3gp" || ext == "webm"
                        val isImg = ext == "jpg" || ext == "jpeg" || ext == "png" || ext == "webp"
                        if ((videosOnly && isVid) || (!videosOnly && isImg)) {
                            result.add(f)
                        }
                    }
                }
            }
        }
        return result.sortedByDescending { it.lastModified() }
    }

    private fun loadWhatsAppStatuses() {
        statusesContainer.removeAllViews()

        if (!hasAllFilesAccess()) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(34, 42, 34, 42)
                background = makeRoundBg(bgCard(), accentHex, 24f)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 40 }
            }
            card.addView(TextView(this).apply {
                text = tr("حفظ حالات واتساب تلقائياً", "Auto WhatsApp Status Saver")
                textSize = 18f
                setTypeface(null, Typeface.BOLD)
                setTextColor(textPrimary())
                gravity = Gravity.CENTER
            })
            card.addView(TextView(this).apply {
                text = tr(
                    "اضغط الزر بالأسفل وفعّل «السماح بالوصول لإدارة كل الملفات»، وبعدها سيجلب Klip حالات واتساب وواتساب الأعمال تلقائياً بدون ما تدوّر على أي مجلد.",
                    "Tap below and enable All Files Access. Klip will automatically load WhatsApp & WA Business statuses with no manual folder browsing."
                )
                textSize = 13.5f
                setTextColor(Color.parseColor("#9CA3AF"))
                gravity = Gravity.CENTER
                setLineSpacing(6f, 1f)
                setPadding(0, 16, 0, 26)
            })
            val btnGrant = Button(this).apply {
                text = tr("تفعيل الصلاحية الآن", "Enable Permission")
                setTextColor(Color.WHITE)
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                isAllCaps = false
                background = makeGradientBg(accentHex, accent2Hex, btnRadius)
                setPadding(40, 22, 40, 22)
                setOnClickListener { requestAllFilesAccess() }
            }
            addBounceEffect(btnGrant)
            card.addView(btnGrant)
            statusesContainer.addView(card)
            return
        }

        // Filter row: Videos / Photos / Refresh
        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 16)
        }
        val tabVid = TextView(this).apply {
            text = tr("فيديو", "Videos")
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 16)
            setTextColor(if (statusFilterVideo) Color.WHITE else Color.parseColor("#8B949E"))
            background = if (statusFilterVideo) makeGradientBg(accentHex, accent2Hex, btnRadius) else makeRoundBg(bgCard(), borderCol(), btnRadius)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 8 }
            setOnClickListener { statusFilterVideo = true; loadWhatsAppStatuses() }
        }
        val tabImg = TextView(this).apply {
            text = tr("صور", "Photos")
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 16)
            setTextColor(if (!statusFilterVideo) Color.WHITE else Color.parseColor("#8B949E"))
            background = if (!statusFilterVideo) makeGradientBg(accentHex, accent2Hex, btnRadius) else makeRoundBg(bgCard(), borderCol(), btnRadius)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 8 }
            setOnClickListener { statusFilterVideo = false; loadWhatsAppStatuses() }
        }
        val btnRefresh = TextView(this).apply {
            text = "↻"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(textPrimary())
            setPadding(24, 12, 24, 12)
            background = makeRoundBg(bgCard(), borderCol(), btnRadius)
            setOnClickListener { loadWhatsAppStatuses() }
        }
        filterRow.addView(tabVid)
        filterRow.addView(tabImg)
        filterRow.addView(btnRefresh)
        statusesContainer.addView(filterRow)

        statusesGrid.removeAllViews()
        statusesContainer.addView(statusesGrid)

        val files = getWhatsAppStatusFiles(statusFilterVideo)
        if (files.isEmpty()) {
            statusesGrid.addView(TextView(this).apply {
                text = tr(
                    "لا توجد حالات حالياً.\nشاهد أي حالة داخل واتساب أولاً ثم ارجع واضغط تحديث.",
                    "No statuses found.\nView a status in WhatsApp first, then return and tap refresh."
                )
                setTextColor(Color.parseColor("#8B949E"))
                textSize = 13.5f
                gravity = Gravity.CENTER
                setLineSpacing(8f, 1f)
                setPadding(20, 110, 20, 20)
            })
            return
        }

        var rowLayout: LinearLayout? = null
        files.forEachIndexed { idx, file ->
            if (idx % 2 == 0) {
                rowLayout = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, 0, 0, 14)
                }
                statusesGrid.addView(rowLayout)
            }

            val cardFrame = FrameLayout(this).apply {
                background = makeRoundBg(bgCard(), borderCol(), 20f)
                clipToOutline = true
                layoutParams = LinearLayout.LayoutParams(0, 410, 1f).apply {
                    if (idx % 2 == 0) marginEnd = 12
                }
            }

            val thumb = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
            cardFrame.addView(thumb)

            Thread {
                try {
                    val bmp = if (statusFilterVideo) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            ThumbnailUtils.createVideoThumbnail(file, Size(360, 360), null)
                        } else {
                            @Suppress("DEPRECATION")
                            ThumbnailUtils.createVideoThumbnail(file.absolutePath, MediaStore.Images.Thumbnails.MINI_KIND)
                        }
                    } else {
                        val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                        BitmapFactory.decodeFile(file.absolutePath, opts)
                    }
                    if (bmp != null) runOnUiThread { thumb.setImageBitmap(bmp) }
                } catch (_: Exception) {}
            }.start()

            if (statusFilterVideo) {
                cardFrame.addView(TextView(this).apply {
                    text = "▶"
                    textSize = 22f
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    background = makeRoundBg("#88000000", "#88FFFFFF", 50f)
                    layoutParams = FrameLayout.LayoutParams(78, 78, Gravity.CENTER)
                })
            }

            val actionsRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(10, 10, 10, 10)
                setBackgroundColor(Color.parseColor("#B3000000"))
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM
                )
            }
            val btnSave = TextView(this).apply {
                text = tr("حفظ", "Save")
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(0, 10, 0, 10)
                background = makeGradientBg(accentHex, accent2Hex, 14f)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 8 }
                setOnClickListener {
                    Thread {
                        val saved = saveStatusToGallery(file, statusFilterVideo)
                        runOnUiThread {
                            if (saved != null) {
                                Toast.makeText(this@MainActivity, tr("تم حفظ الحالة في المعرض!", "Status saved to Gallery!"), Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(this@MainActivity, tr("تعذر حفظ الحالة", "Could not save status"), Toast.LENGTH_SHORT).show()
                            }
                        }
                    }.start()
                }
            }
            val btnShare = TextView(this).apply {
                text = tr("مشاركة", "Share")
                textSize = 12f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(0, 10, 0, 10)
                background = makeRoundBg("#262634", "#55FFFFFF", 14f)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    Thread {
                        val uri = saveStatusToGallery(file, statusFilterVideo)
                        runOnUiThread {
                            if (uri != null) {
                                val s = Intent(Intent.ACTION_SEND).apply {
                                    type = if (statusFilterVideo) "video/mp4" else "image/*"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                startActivity(Intent.createChooser(s, tr("مشاركة الحالة", "Share Status")))
                            }
                        }
                    }.start()
                }
            }
            actionsRow.addView(btnSave)
            actionsRow.addView(btnShare)
            cardFrame.addView(actionsRow)

            cardFrame.setOnClickListener {
                Thread {
                    val uri = saveStatusToGallery(file, statusFilterVideo)
                    runOnUiThread {
                        if (uri != null) {
                            val open = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, if (statusFilterVideo) "video/mp4" else "image/*")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            startActivity(Intent.createChooser(open, tr("فتح بواسطة", "Open with")))
                        }
                    }
                }.start()
            }

            rowLayout?.addView(cardFrame)
        }

        if (files.size % 2 == 1) {
            rowLayout?.addView(Space(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
            })
        }
    }

    private fun saveStatusToGallery(sourceFile: File, isVideo: Boolean): Uri? {
        return try {
            val ext = sourceFile.extension.lowercase(Locale.US)
            val mime = if (isVideo) "video/mp4" else when (ext) {
                "png" -> "image/png"
                "webp" -> "image/webp"
                else -> "image/jpeg"
            }
            val collection = if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val displayName = "Klip_WA_${sourceFile.name}"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(
                        MediaStore.MediaColumns.RELATIVE_PATH,
                        if (isVideo) "${Environment.DIRECTORY_MOVIES}/Klip" else "${Environment.DIRECTORY_PICTURES}/Klip"
                    )
                }
                val uri = contentResolver.insert(collection, values)
                if (uri != null) {
                    contentResolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(sourceFile).use { inp -> inp.copyTo(out) }
                    }
                }
                uri
            } else {
                val baseDir = Environment.getExternalStoragePublicDirectory(
                    if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
                )
                val destDir = File(baseDir, "Klip").apply { mkdirs() }
                val destFile = File(destDir, displayName)
                FileInputStream(sourceFile).use { inp -> FileOutputStream(destFile).use { out -> inp.copyTo(out) } }
                MediaScannerConnection.scanFile(this, arrayOf(destFile.absolutePath), arrayOf(mime), null)
                Uri.fromFile(destFile)
            }
        } catch (_: Exception) {
            null
        }
    }

    // ==================== Interactive Spotlight Tutorial Tour ====================
    private fun startHomeTour() {
        val steps = listOf(
            Triple(etUrl, tr("رابط الفيديو", "Video Link"), tr("ألصق هنا رابط أي فيديو من تيك توك، يوتيوب، إنستغرام وغيرها.", "Paste any video URL from TikTok, YouTube, Instagram, and more.")),
            Triple(btnPaste, tr("لصق سريع", "Quick Paste"), tr("يُلصق آخر رابط نسخته في الحافظة ويجلب معاينة الفيديو والحجم فوراً.", "Pastes your copied link and fetches preview and size.")),
            Triple(btnClear, tr("زر المسح", "Clear Button"), tr("يمسح الرابط والمعاينة لتبدأ تحميلاً جديداً بسرعة.", "Clears the URL and preview to start fresh.")),
            Triple(qualityScroll, tr("الجودات (8K إلى 720p)", "Qualities (8K to 720p)"), tr("اسحب يميناً ويساراً لاختيار تلقائي أو من 8K حتى 720p أو MP3 مع عرض الحجم التقريبي.", "Scroll to choose Auto, 8K to 720p, or MP3 with estimated size.")),
            Triple(btnTrim, tr("قص المقطع قبل الحفظ", "Trim Clip"), tr("قص الجزء الذي تريده فقط بالمؤشر أو بكتابة الوقت مثل 10:00 إلى 12:00.", "Save only the part you need using sliders or exact timestamps.")),
            Triple(btnDownload, tr("زر التحميل السريع", "Fast Download"), tr("اضغط هنا لبدء التحميل المتوازي وحفظ الملف في المعرض تلقائياً.", "Tap here for fast parallel download straight to your Gallery.")),
            Triple(navStatuses, tr("حالات واتساب", "WhatsApp Statuses"), tr("احفظ حالات واتساب وواتساب الأعمال تلقائياً بصلاحية واحدة بدون البحث عن المجلدات.", "Save WhatsApp & WA Business statuses automatically with one toggle.")),
            Triple(navDownloads, tr("السجل", "History"), tr("هنا تجد كل الفيديوهات والصوتيات المحمّلة مع البحث والحذف الجماعي.", "Browse, search, share, or bulk-delete saved files.")),
            Triple(navSettings, tr("الإعدادات", "Settings"), tr("خصّص الألوان والخلفيات وشارك التطبيق أو شاهد المنصات المدعومة.", "Customize colors, backgrounds, share the app, and view platforms."))
        )
        runTourSequence(steps, 0, null) {
            prefs.edit().putBoolean("tour_home_done", true).apply()
            maybeShowIslamicReminder()
        }
    }

    private fun startHistoryTour() {
        val steps = listOf(
            Triple(etSearchHistory, tr("بحث سريع", "Quick Search"), tr("ابحث عن أي فيديو أو ملف صوتي بالاسم داخل السجل.", "Filter your downloaded files by name.")),
            Triple(tabVideo, tr("تصفية حسب النوع", "Filter Tabs"), tr("اضغط ضغطة مطولة على أي ملف لتفعيل التحديد المتعدد والمسح الجماعي.", "Long-press any file to multi-select and bulk delete."))
        )
        runTourSequence(steps, 0, null) {
            prefs.edit().putBoolean("tour_history_done", true).apply()
        }
    }

    private fun startSettingsTour() {
        val steps = listOf(
            Triple(rowAutoUpdate, tr("التحديث التلقائي", "Auto-Update"), tr("فعّل هذا الخيار ليحمّل التطبيق التحديثات تلقائياً. عند إيقافه يصلك إشعار بزرّين عند توفر تحديث.", "Enable for automatic updates, or get a 2-button notification when updates arrive.")),
            Triple(rowThemeCustomizer, tr("ألوان مخصصة وتدرج", "Custom Dual-Color Gradient"), tr("اختر باليت جاهزة أو ادمج أي لونين يدوياً (Hex) مع شكل الأزرار.", "Pick a preset or blend any two custom Hex colors and button shapes.")),
            Triple(rowBgCustomizer, tr("خلفية التطبيق", "App Background"), tr("اجعل خلفية التطبيق لوناً مخصصاً أو صورة أو فيديو متكرر من معرضك.", "Set a solid color, photo, or looping video as your background.")),
            Triple(rowShareApp, tr("مشاركة التطبيق", "Share App"), tr("شارك رابط موقع Klip مع أصدقائك بضغطة واحدة.", "Share the Klip website link with friends in one tap.")),
            Triple(rowSupportedPlatforms, tr("المنصات المدعومة", "Supported Platforms"), tr("اضغط هنا لعرض جميع المنصات المدعومة مع شعاراتها.", "Tap here to browse all supported platforms and logos."))
        )
        runTourSequence(steps, 0, scrollSettings) {
            prefs.edit().putBoolean("tour_settings_done", true).apply()
        }
    }

    private fun runTourSequence(
        steps: List<Triple<View, String, String>>,
        index: Int,
        containerScroll: ScrollView?,
        onComplete: () -> Unit
    ) {
        clearTourOverlay()
        if (index >= steps.size) {
            onComplete()
            return
        }

        val (target, title, desc) = steps[index]
        highlightedView = target

        if (containerScroll != null) {
            val scrollY = (target.top - 180).coerceAtLeast(0)
            containerScroll.scrollTo(0, scrollY)
        }

        target.postDelayed({
            val rootLoc = IntArray(2)
            val targetLoc = IntArray(2)
            rootWrapper.getLocationInWindow(rootLoc)
            target.getLocationInWindow(targetLoc)

            val pad = 12f
            val left = (targetLoc[0] - rootLoc[0]).toFloat() - pad
            val top = (targetLoc[1] - rootLoc[1]).toFloat() - pad
            val right = left + target.width.toFloat() + pad * 2f
            val bottom = top + target.height.toFloat() + pad * 2f
            val holeRect = RectF(left, top, right, bottom)
            val rootH = rootWrapper.height.toFloat().coerceAtLeast(1200f)

            target.animate().scaleX(1.04f).scaleY(1.04f).setDuration(200)
                .setInterpolator(OvershootInterpolator(1.25f))
                .withEndAction {
                    target.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
                }.start()

            val overlay = FrameLayout(this).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
                isClickable = true
                alpha = 0f
                setOnClickListener {
                    runTourSequence(steps, index + 1, containerScroll, onComplete)
                }
            }

            val spotlight = object : View(this) {
                private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#DC000000")
                }
                private val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                }
                private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    color = Color.parseColor(accentHex)
                    strokeWidth = 6f
                }
                private val outerGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    color = Color.parseColor(accent2Hex)
                    strokeWidth = 14f
                    alpha = 85
                }
                var pulse = 0f

                init {
                    setLayerType(LAYER_TYPE_SOFTWARE, null)
                }

                override fun onDraw(canvas: Canvas) {
                    super.onDraw(canvas)
                    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrimPaint)
                    val r = (btnRadius + 10f).coerceAtMost(holeRect.height() / 2f)
                    canvas.drawRoundRect(holeRect, r, r, clearPaint)
                    val expand = pulse * 10f
                    val haloRect = RectF(
                        holeRect.left - expand,
                        holeRect.top - expand,
                        holeRect.right + expand,
                        holeRect.bottom + expand
                    )
                    outerGlowPaint.alpha = (110 * (1f - pulse * 0.6f)).toInt().coerceIn(25, 120)
                    canvas.drawRoundRect(haloRect, r + expand, r + expand, outerGlowPaint)
                    canvas.drawRoundRect(holeRect, r, r, glowPaint)
                }
            }
            overlay.addView(spotlight, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            ))

            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 950L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                addUpdateListener { anim ->
                    spotlight.pulse = anim.animatedValue as Float
                    spotlight.invalidate()
                }
                start()
            }

            val targetHeight = (bottom - top).coerceAtLeast(1f)
            val isHugeTarget = targetHeight > rootH * 0.45f
            val targetCenterY = (top + bottom) / 2f
            val placeBelow = targetCenterY < rootH * 0.56f

            val cardGravity = if (isHugeTarget) Gravity.CENTER else if (placeBelow) Gravity.TOP else Gravity.BOTTOM
            val maxMargin = (rootH * 0.62f).toInt().coerceAtLeast(120)

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(34, 28, 34, 26)
                background = makeRoundBg("#14141E", accentHex, 24f)
                elevation = 28f
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    cardGravity
                ).apply {
                    when {
                        isHugeTarget -> setMargins(38, 40, 38, 40)
                        placeBelow -> setMargins(38, (bottom + 28).toInt().coerceIn(100, maxMargin), 38, 28)
                        else -> setMargins(38, 28, 38, (rootH - top + 28).toInt().coerceIn(100, maxMargin))
                    }
                }
                translationY = if (placeBelow) 32f else -32f
            }

            val arrowTv = TextView(this).apply {
                text = if (placeBelow) "▲" else "▼"
                textSize = 16f
                setTextColor(Color.parseColor(accentHex))
                gravity = Gravity.CENTER
            }

            val headerRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val titleTv = TextView(this).apply {
                text = title
                textSize = 18f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val stepTv = TextView(this).apply {
                text = "${index + 1} / ${steps.size}"
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(accentHex))
                setPadding(16, 6, 16, 6)
                background = makeRoundBg("#222233", accentHex, 20f)
            }
            headerRow.addView(titleTv)
            headerRow.addView(stepTv)

            val descTv = TextView(this).apply {
                text = desc
                textSize = 13.5f
                setTextColor(Color.parseColor("#E5E7EB"))
                setLineSpacing(6f, 1f)
                setPadding(0, 12, 0, 20)
            }

            val btnRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val btnSkip = TextView(this).apply {
                text = tr("تخطي", "Skip")
                textSize = 13f
                setTextColor(Color.parseColor("#9CA3AF"))
                setPadding(12, 10, 20, 10)
                setOnClickListener {
                    clearTourOverlay()
                    onComplete()
                }
            }
            val spacer = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
            }
            val btnNext = TextView(this).apply {
                text = if (index == steps.size - 1) tr("إنهاء ✓", "Done ✓") else tr("التالي", "Next")
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(38, 14, 38, 14)
                background = makeGradientBg(accentHex, accent2Hex, btnRadius)
                setOnClickListener {
                    runTourSequence(steps, index + 1, containerScroll, onComplete)
                }
            }

            btnRow.addView(btnSkip)
            btnRow.addView(spacer)
            btnRow.addView(btnNext)

            if (placeBelow) card.addView(arrowTv)
            card.addView(headerRow)
            card.addView(descTv)
            card.addView(btnRow)
            if (!placeBelow) card.addView(arrowTv)

            overlay.addView(card)
            tourOverlay = overlay
            rootWrapper.addView(overlay)

            overlay.animate().alpha(1f).setDuration(240).start()
            card.animate().translationY(0f).setDuration(320)
                .setInterpolator(OvershootInterpolator(1.05f)).start()
        }, 60)
    }

    private fun clearTourOverlay() {
        highlightedView?.elevation = 0f
        highlightedView = null
        tourOverlay?.let { rootWrapper.removeView(it) }
        tourOverlay = null
    }

    // ==================== Theme & Dual-Color Gradient Customizer ====================
    private fun showThemeCustomizerDialog() {
        val palettes = listOf(
            Triple(tr("بنفسجي نيون", "Neon Purple"), "#7C3AED", "#3B82F6"),
            Triple(tr("وردي كلاسيكي", "Classic Rose"), "#FF2D55", "#E11D48"),
            Triple(tr("سماوي ثلجي", "Ice Cyan"), "#06B6D4", "#3B82F6"),
            Triple(tr("أخضر حيوي", "Vivid Green"), "#00C853", "#059669"),
            Triple(tr("ذهبي فاخر", "Luxury Gold"), "#F59E0B", "#D97706"),
            Triple(tr("برتقالي غروب", "Sunset Glow"), "#F97316", "#EC4899")
        )
        val shapes = listOf(
            tr("ناعم (عصري)", "Soft Rounded") to 22f,
            tr("حاد (مربع)", "Sharp Modern") to 6f,
            tr("دائري بالكامل", "Full Pill") to 52f
        )

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 26, 36, 16)
        }

        var chosen1 = accentHex
        var chosen2 = accent2Hex
        var chosenRadius = btnRadius

        val previewBar = TextView(this).apply {
            text = tr("معاينة التدرج المباشرة", "Live Gradient Preview")
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(20, 22, 20, 22)
            background = makeGradientBg(chosen1, chosen2, chosenRadius)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 18 }
        }
        container.addView(previewBar)

        fun updatePreview() {
            previewBar.background = makeGradientBg(safeHex(chosen1, accentHex), safeHex(chosen2, accent2Hex), chosenRadius)
        }

        container.addView(TextView(this).apply {
            text = tr("ادمج لونين يدوياً (Hex):", "Blend two custom colors (Hex):")
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, 10)
        })

        val hexRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 16 }
        }
        val etHex1 = EditText(this).apply {
            hint = "#7C3AED"
            setText(chosen1)
            isSingleLine = true
            gravity = Gravity.CENTER
            setPadding(16, 16, 16, 16)
            background = makeRoundBg("#14141E", borderCol(), 12f)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 10 }
        }
        val etHex2 = EditText(this).apply {
            hint = "#3B82F6"
            setText(chosen2)
            isSingleLine = true
            gravity = Gravity.CENTER
            setPadding(16, 16, 16, 16)
            background = makeRoundBg("#14141E", borderCol(), 12f)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val hexWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val c1 = etHex1.text.toString().trim()
                val c2 = etHex2.text.toString().trim()
                if (isValidHex(c1)) chosen1 = c1
                if (isValidHex(c2)) chosen2 = c2
                updatePreview()
            }
        }
        etHex1.addTextChangedListener(hexWatcher)
        etHex2.addTextChangedListener(hexWatcher)
        hexRow.addView(etHex1)
        hexRow.addView(etHex2)
        container.addView(hexRow)

        container.addView(TextView(this).apply {
            text = tr("أو اختر من الألوان الجاهزة:", "Or pick a preset palette:")
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, 10)
        })

        val colorButtons = mutableListOf<TextView>()
        palettes.forEach { (name, c1, c2) ->
            val tv = TextView(this).apply {
                text = name
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(20, 16, 20, 16)
                background = makeGradientBg(c1, c2, 16f)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 8 }
                alpha = if (c1.equals(chosen1, true) && c2.equals(chosen2, true)) 1f else 0.62f
                setOnClickListener {
                    chosen1 = c1
                    chosen2 = c2
                    etHex1.setText(c1)
                    etHex2.setText(c2)
                    colorButtons.forEach { it.alpha = 0.62f }
                    alpha = 1f
                    updatePreview()
                }
            }
            colorButtons.add(tv)
            container.addView(tv)
        }

        container.addView(TextView(this).apply {
            text = tr("شكل الأزرار:", "Button shape:")
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 16, 0, 10)
        })

        val shapeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val shapeButtons = mutableListOf<TextView>()
        shapes.forEachIndexed { idx, (label, rad) ->
            val b = TextView(this).apply {
                text = label
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(12, 16, 12, 16)
                background = makeRoundBg(if (rad == chosenRadius) accentHex else "#262632", "#404055", rad)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < 2) marginEnd = 8
                }
                setOnClickListener {
                    chosenRadius = rad
                    shapeButtons.forEachIndexed { j, btn ->
                        btn.background = makeRoundBg(if (j == idx) accentHex else "#262632", "#404055", shapes[j].second)
                    }
                    updatePreview()
                }
            }
            shapeButtons.add(b)
            shapeRow.addView(b)
        }
        container.addView(shapeRow)

        AlertDialog.Builder(this)
            .setTitle(tr("مظهر التطبيق والألوان", "Colors & Button Style"))
            .setView(ScrollView(this).apply { addView(container) })
            .setPositiveButton(tr("تطبيق", "Apply")) { _, _ ->
                prefs.edit()
                    .putString("accent_hex", safeHex(chosen1, "#7C3AED"))
                    .putString("accent2_hex", safeHex(chosen2, "#3B82F6"))
                    .putFloat("btn_radius", chosenRadius)
                    .putInt("last_tab", 3)
                    .apply()
                recreate()
            }
            .setNegativeButton(tr("إلغاء", "Cancel"), null)
            .show()
    }

    // ==================== Custom Background Dialog (Color / Photo / Video) ====================
    private fun showBackgroundCustomizerDialog() {
        val options = arrayOf(
            tr("الافتراضي (أسود OLED)", "Default (OLED Black)"),
            tr("لون مخصص (Hex)", "Custom Solid Color (Hex)"),
            tr("اختيار صورة من المعرض", "Pick Photo from Gallery"),
            tr("اختيار فيديو متكرر من المعرض", "Pick Looping Video from Gallery")
        )
        AlertDialog.Builder(this)
            .setTitle(tr("خلفية التطبيق", "App Background"))
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        prefs.edit()
                            .putString("bg_type", "default")
                            .putString("bg_media_uri", "")
                            .putInt("last_tab", 3)
                            .apply()
                        recreate()
                    }
                    1 -> showSolidBgColorDialog()
                    2 -> {
                        val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "image/*"
                            addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        try {
                            startActivityForResult(pick, REQ_PICK_BG_IMAGE)
                        } catch (_: Exception) {
                            Toast.makeText(this, tr("تعذر فتح المعرض", "Could not open gallery"), Toast.LENGTH_SHORT).show()
                        }
                    }
                    3 -> {
                        val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "video/*"
                            addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        try {
                            startActivityForResult(pick, REQ_PICK_BG_VIDEO)
                        } catch (_: Exception) {
                            Toast.makeText(this, tr("تعذر فتح المعرض", "Could not open gallery"), Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            .setNegativeButton(tr("إلغاء", "Cancel"), null)
            .show()
    }

    private fun showSolidBgColorDialog() {
        val presets = listOf("#000000", "#0B1020", "#140D24", "#0C1A17", "#1F1118", "#18181B")
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 26, 36, 16)
        }
        val et = EditText(this).apply {
            hint = "#0B1020"
            setText(bgColorHex)
            isSingleLine = true
            gravity = Gravity.CENTER
            setPadding(18, 18, 18, 18)
            background = makeRoundBg("#14141E", borderCol(), 12f)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 16 }
        }
        container.addView(et)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        presets.forEach { hex ->
            row.addView(View(this).apply {
                background = makeRoundBg(hex, "#4B5563", 12f)
                layoutParams = LinearLayout.LayoutParams(0, 86, 1f).apply { marginEnd = 8 }
                setOnClickListener { et.setText(hex) }
            })
        }
        container.addView(row)

        AlertDialog.Builder(this)
            .setTitle(tr("اختر لون الخلفية", "Pick Background Color"))
            .setView(container)
            .setPositiveButton(tr("تطبيق", "Apply")) { _, _ ->
                val chosen = safeHex(et.text.toString().trim(), "#000000")
                prefs.edit()
                    .putString("bg_type", "color")
                    .putString("bg_color_hex", chosen)
                    .putInt("last_tab", 3)
                    .apply()
                recreate()
            }
            .setNegativeButton(tr("إلغاء", "Cancel"), null)
            .show()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data?.data == null) return
        val uri = data.data ?: return
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {}

        when (requestCode) {
            REQ_PICK_BG_IMAGE -> {
                prefs.edit()
                    .putString("bg_type", "image")
                    .putString("bg_media_uri", uri.toString())
                    .putInt("last_tab", 3)
                    .apply()
                recreate()
            }
            REQ_PICK_BG_VIDEO -> {
                prefs.edit()
                    .putString("bg_type", "video")
                    .putString("bg_media_uri", uri.toString())
                    .putInt("last_tab", 3)
                    .apply()
                recreate()
            }
        }
    }

    private fun showLanguageDialog() {
        val options = arrayOf(
            tr("تلقائي (لغة النظام)", "System Default"),
            "العربية (Arabic)",
            "English (الإنجليزية)"
        )
        val keys = arrayOf("system", "ar", "en")
        val current = keys.indexOf(prefs.getString("app_lang", "system")).coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle(tr("اختيار اللغة", "Choose Language"))
            .setSingleChoiceItems(options, current) { dialog, which ->
                prefs.edit().putString("app_lang", keys[which]).putInt("last_tab", 3).apply()
                dialog.dismiss()
                recreate()
            }
            .setNegativeButton(tr("إلغاء", "Cancel"), null)
            .show()
    }

    // ==================== Supported Platforms Dialog ====================
    private fun showSupportedPlatformsDialog() {
        val platforms = listOf(
            Triple("tiktok", tr("تيك توك — TikTok (بدون علامة مائية)", "TikTok (No Watermark)"), "#00F2EA"),
            Triple("youtube", tr("يوتيوب — YouTube (8K / 4K / MP3)", "YouTube (8K / 4K / MP3)"), "#FF0000"),
            Triple("instagram", tr("إنستغرام — Instagram (ريلز وستوري)", "Instagram (Reels & Stories)"), "#E1306C"),
            Triple("facebook", tr("فيسبوك — Facebook", "Facebook"), "#1877F2"),
            Triple("x", tr("منصة إكس — X (Twitter)", "X (Twitter)"), "#E5E7EB"),
            Triple("pinterest", tr("بنترست — Pinterest", "Pinterest"), "#E60023"),
            Triple("snapchat", tr("سناب شات — Snapchat", "Snapchat"), "#FFFC00"),
            Triple("threads", tr("ثريدز — Threads", "Threads"), "#FFFFFF"),
            Triple("reddit", tr("ريديت — Reddit", "Reddit"), "#FF4500"),
            Triple("twitch", tr("تويتش — Twitch", "Twitch"), "#9146FF"),
            Triple("vimeo", tr("فيميو — Vimeo", "Vimeo"), "#1AB7EA"),
            Triple("soundcloud", tr("ساوند كلاود — SoundCloud", "SoundCloud"), "#FF5500")
        )

        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 18, 24, 18)
        }

        platforms.forEachIndexed { idx, (key, label, col) ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(18, 14, 18, 14)
                background = makeRoundBg("#101018", "#262636", 20f)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 10 }
                alpha = 0f
                translationY = 18f
            }

            val iconView = PlatformLogoView(this, key).apply {
                layoutParams = LinearLayout.LayoutParams(78, 78).apply { marginEnd = 18 }
            }

            iconView.post {
                ValueAnimator.ofFloat(1f, 1.09f).apply {
                    duration = (1200 + (idx % 4) * 200).toLong()
                    repeatCount = ValueAnimator.INFINITE
                    repeatMode = ValueAnimator.REVERSE
                    addUpdateListener { a ->
                        val s = a.animatedValue as Float
                        iconView.scaleX = s
                        iconView.scaleY = s
                    }
                    start()
                }
            }

            val nameTv = TextView(this).apply {
                text = label
                textSize = 13.5f
                setTextColor(Color.WHITE)
                setTypeface(null, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val dot = View(this).apply {
                background = makeRoundBg(col, col, 10f)
                layoutParams = LinearLayout.LayoutParams(14, 14)
            }

            row.addView(iconView)
            row.addView(nameTv)
            row.addView(dot)
            list.addView(row)

            row.animate().alpha(1f).translationY(0f)
                .setStartDelay((idx * 40).toLong())
                .setDuration(260)
                .setInterpolator(OvershootInterpolator(1.0f))
                .start()
        }

        AlertDialog.Builder(this)
            .setTitle(tr("المنصات المدعومة", "Supported Platforms"))
            .setView(ScrollView(this).apply { addView(list) })
            .setPositiveButton(tr("حسناً", "OK"), null)
            .show()
    }

    private class PlatformLogoView(ctx: Context, private val key: String) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        override fun onDraw(c: Canvas) {
            super.onDraw(c)
            val w = width.toFloat()
            val h = height.toFloat()
            val cx = w / 2f
            val cy = h / 2f
            val r = minOf(w, h) * 0.46f

            when (key) {
                "tiktok" -> {
                    p.color = Color.parseColor("#08080C")
                    c.drawCircle(cx, cy, r, p)
                    drawTikTokNote(c, cx - 2.2f, cy - 2f, r * 0.95f, Color.parseColor("#25F4EE"))
                    drawTikTokNote(c, cx + 2.2f, cy + 2f, r * 0.95f, Color.parseColor("#FE2C55"))
                    drawTikTokNote(c, cx, cy, r * 0.95f, Color.WHITE)
                }
                "youtube" -> {
                    p.color = Color.parseColor("#FF0000")
                    val rect = RectF(cx - r, cy - r * 0.72f, cx + r, cy + r * 0.72f)
                    c.drawRoundRect(rect, r * 0.34f, r * 0.34f, p)
                    p.color = Color.WHITE
                    val tri = Path().apply {
                        moveTo(cx - r * 0.22f, cy - r * 0.32f)
                        lineTo(cx + r * 0.36f, cy)
                        lineTo(cx - r * 0.22f, cy + r * 0.32f)
                        close()
                    }
                    c.drawPath(tri, p)
                }
                "instagram" -> {
                    p.shader = LinearGradient(
                        0f, h, w, 0f,
                        intArrayOf(Color.parseColor("#FEDA75"), Color.parseColor("#FA7E1E"), Color.parseColor("#D62976"), Color.parseColor("#962FBF"), Color.parseColor("#4F5BD5")),
                        null, Shader.TileMode.CLAMP
                    )
                    c.drawRoundRect(RectF(cx - r, cy - r, cx + r, cy + r), r * 0.52f, r * 0.52f, p)
                    p.shader = null
                    strokeP.color = Color.WHITE
                    strokeP.strokeWidth = r * 0.14f
                    c.drawRoundRect(RectF(cx - r * 0.56f, cy - r * 0.56f, cx + r * 0.56f, cy + r * 0.56f), r * 0.3f, r * 0.3f, strokeP)
                    c.drawCircle(cx, cy, r * 0.26f, strokeP)
                    p.color = Color.WHITE
                    c.drawCircle(cx + r * 0.34f, cy - r * 0.34f, r * 0.09f, p)
                }
                "facebook" -> {
                    p.color = Color.parseColor("#1877F2")
                    c.drawCircle(cx, cy, r, p)
                    strokeP.color = Color.WHITE
                    strokeP.strokeWidth = r * 0.24f
                    val path = Path().apply {
                        moveTo(cx + r * 0.02f, cy + r * 0.78f)
                        lineTo(cx + r * 0.02f, cy - r * 0.28f)
                        quadTo(cx + r * 0.02f, cy - r * 0.54f, cx + r * 0.36f, cy - r * 0.52f)
                    }
                    c.drawPath(path, strokeP)
                    c.drawLine(cx - r * 0.28f, cy + r * 0.06f, cx + r * 0.32f, cy + r * 0.06f, strokeP)
                }
                "x" -> {
                    p.color = Color.parseColor("#111115")
                    c.drawCircle(cx, cy, r, p)
                    strokeP.color = Color.WHITE
                    strokeP.strokeWidth = r * 0.16f
                    c.drawLine(cx - r * 0.42f, cy - r * 0.42f, cx + r * 0.42f, cy + r * 0.42f, strokeP)
                    c.drawLine(cx + r * 0.42f, cy - r * 0.42f, cx - r * 0.42f, cy + r * 0.42f, strokeP)
                }
                "pinterest" -> {
                    p.color = Color.parseColor("#E60023")
                    c.drawCircle(cx, cy, r, p)
                    strokeP.color = Color.WHITE
                    strokeP.strokeWidth = r * 0.18f
                    c.drawLine(cx - r * 0.12f, cy + r * 0.62f, cx - r * 0.04f, cy - r * 0.38f, strokeP)
                    c.drawArc(RectF(cx - r * 0.34f, cy - r * 0.52f, cx + r * 0.36f, cy + r * 0.16f), -155f, 240f, false, strokeP)
                }
                "snapchat" -> {
                    p.color = Color.parseColor("#FFFC00")
                    c.drawCircle(cx, cy, r, p)
                    p.color = Color.WHITE
                    val ghost = Path().apply {
                        moveTo(cx, cy - r * 0.58f)
                        cubicTo(cx + r * 0.42f, cy - r * 0.58f, cx + r * 0.38f, cy - r * 0.05f, cx + r * 0.55f, cy + r * 0.28f)
                        quadTo(cx + r * 0.32f, cy + r * 0.36f, cx + r * 0.22f, cy + r * 0.52f)
                        quadTo(cx, cy + r * 0.44f, cx - r * 0.22f, cy + r * 0.52f)
                        quadTo(cx - r * 0.32f, cy + r * 0.36f, cx - r * 0.55f, cy + r * 0.28f)
                        cubicTo(cx - r * 0.38f, cy - r * 0.05f, cx - r * 0.42f, cy - r * 0.58f, cx, cy - r * 0.58f)
                        close()
                    }
                    c.drawPath(ghost, p)
                    strokeP.color = Color.BLACK
                    strokeP.strokeWidth = 2.5f
                    c.drawPath(ghost, strokeP)
                }
                "threads" -> {
                    p.color = Color.parseColor("#111116")
                    c.drawCircle(cx, cy, r, p)
                    strokeP.color = Color.WHITE
                    strokeP.strokeWidth = r * 0.13f
                    c.drawArc(RectF(cx - r * 0.52f, cy - r * 0.52f, cx + r * 0.52f, cy + r * 0.52f), 30f, 300f, false, strokeP)
                    c.drawCircle(cx, cy + r * 0.02f, r * 0.22f, strokeP)
                    c.drawLine(cx + r * 0.22f, cy - r * 0.14f, cx + r * 0.22f, cy + r * 0.26f, strokeP)
                }
                "reddit" -> {
                    p.color = Color.parseColor("#FF4500")
                    c.drawCircle(cx, cy, r, p)
                    p.color = Color.WHITE
                    c.drawOval(RectF(cx - r * 0.52f, cy - r * 0.28f, cx + r * 0.52f, cy + r * 0.44f), p)
                    strokeP.color = Color.WHITE
                    strokeP.strokeWidth = r * 0.09f
                    c.drawLine(cx, cy - r * 0.28f, cx + r * 0.14f, cy - r * 0.58f, strokeP)
                    c.drawLine(cx + r * 0.14f, cy - r * 0.58f, cx + r * 0.36f, cy - r * 0.50f, strokeP)
                    c.drawCircle(cx + r * 0.38f, cy - r * 0.48f, r * 0.08f, p)
                    p.color = Color.parseColor("#FF4500")
                    c.drawCircle(cx - r * 0.2f, cy + r * 0.02f, r * 0.09f, p)
                    c.drawCircle(cx + r * 0.2f, cy + r * 0.02f, r * 0.09f, p)
                }
                "twitch" -> {
                    p.color = Color.parseColor("#9146FF")
                    c.drawCircle(cx, cy, r, p)
                    p.color = Color.WHITE
                    c.drawRoundRect(RectF(cx - r * 0.46f, cy - r * 0.48f, cx + r * 0.46f, cy + r * 0.28f), r * 0.14f, r * 0.14f, p)
                    val tail = Path().apply {
                        moveTo(cx - r * 0.26f, cy + r * 0.24f)
                        lineTo(cx - r * 0.26f, cy + r * 0.54f)
                        lineTo(cx + r * 0.04f, cy + r * 0.24f)
                        close()
                    }
                    c.drawPath(tail, p)
                    p.color = Color.parseColor("#9146FF")
                    c.drawRect(cx - r * 0.18f, cy - r * 0.26f, cx - r * 0.05f, cy + r * 0.06f, p)
                    c.drawRect(cx + r * 0.12f, cy - r * 0.26f, cx + r * 0.25f, cy + r * 0.06f, p)
                }
                "vimeo" -> {
                    p.color = Color.parseColor("#1AB7EA")
                    c.drawCircle(cx, cy, r, p)
                    strokeP.color = Color.WHITE
                    strokeP.strokeWidth = r * 0.2f
                    val vPath = Path().apply {
                        moveTo(cx - r * 0.42f, cy - r * 0.28f)
                        lineTo(cx - r * 0.08f, cy + r * 0.40f)
                        quadTo(cx + r * 0.42f, cy - r * 0.04f, cx + r * 0.36f, cy - r * 0.38f)
                    }
                    c.drawPath(vPath, strokeP)
                }
                "soundcloud" -> {
                    p.color = Color.parseColor("#FF5500")
                    c.drawCircle(cx, cy, r, p)
                    strokeP.color = Color.WHITE
                    strokeP.strokeWidth = r * 0.10f
                    c.drawLine(cx - r * 0.48f, cy + r * 0.08f, cx - r * 0.48f, cy + r * 0.30f, strokeP)
                    c.drawLine(cx - r * 0.30f, cy - r * 0.08f, cx - r * 0.30f, cy + r * 0.30f, strokeP)
                    c.drawLine(cx - r * 0.12f, cy - r * 0.28f, cx - r * 0.12f, cy + r * 0.30f, strokeP)
                    p.color = Color.WHITE
                    c.drawCircle(cx + r * 0.20f, cy + r * 0.08f, r * 0.24f, p)
                    c.drawRoundRect(RectF(cx - r * 0.04f, cy + r * 0.08f, cx + r * 0.50f, cy + r * 0.32f), r * 0.12f, r * 0.12f, p)
                }
            }
        }

        private fun drawTikTokNote(c: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
            strokeP.color = color
            strokeP.strokeWidth = r * 0.18f
            val stemX = cx + r * 0.08f
            c.drawLine(stemX, cy - r * 0.46f, stemX, cy + r * 0.24f, strokeP)
            c.drawArc(RectF(stemX, cy - r * 0.62f, stemX + r * 0.52f, cy - r * 0.12f), 180f, -100f, false, strokeP)
            c.drawArc(RectF(cx - r * 0.46f, cy - r * 0.02f, stemX, cy + r * 0.48f), -10f, 250f, false, strokeP)
        }
    }

    // ==================== Gentle In-App Islamic Reminders ====================
    private fun maybeShowIslamicReminder() {
        if (isEn) return
        val cal = Calendar.getInstance()
        val dayKey = "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
        val isFriday = cal.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
        val hour = cal.get(Calendar.HOUR_OF_DAY)

        val (windowKey, title, phrase) = when {
            isFriday -> Triple("fri_$dayKey", "جمعة مباركة", listOf("صلِّ على النبي ﷺ", "لا إله إلا الله", "سبحان الله وبحمده").random())
            hour in 5..8 -> Triple("am_$dayKey", "أذكار الصباح", listOf("أصبحنا وأصبح الملك لله", "سبحان الله وبحمده").random())
            hour in 18..23 -> Triple("pm_$dayKey", "أذكار المساء", listOf("أمسينا وأمسى الملك لله", "لا إله إلا الله").random())
            else -> return
        }

        if (prefs.getString("last_dhikr_key", "") == windowKey) return
        prefs.edit().putString("last_dhikr_key", windowKey).apply()

        val backdrop = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#88000000"))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            )
            alpha = 0f
            isClickable = true
        }

        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(40, 38, 40, 34)
            background = makeRoundBg("#111118", accentHex, 28f)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            ).apply { setMargins(56, 0, 56, 0) }
            translationY = 400f
        }

        sheet.addView(TextView(this).apply {
            text = title
            textSize = 13f
            setTextColor(Color.parseColor("#F5C451"))
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
        })
        sheet.addView(TextView(this).apply {
            text = phrase
            textSize = 22f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, 18, 0, 26)
        })
        val closeBtn = TextView(this).apply {
            text = "حسناً"
            textSize = 13.5f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(48, 14, 48, 14)
            background = makeGradientBg(accentHex, accent2Hex, btnRadius)
            setOnClickListener {
                backdrop.animate().alpha(0f).setDuration(220).withEndAction {
                    rootWrapper.removeView(backdrop)
                }.start()
            }
        }
        sheet.addView(closeBtn)
        backdrop.addView(sheet)
        rootWrapper.addView(backdrop)

        backdrop.animate().alpha(1f).setDuration(260).start()
        sheet.animate().translationY(0f).setDuration(380).setInterpolator(OvershootInterpolator(1.05f)).start()
    }

    // ==================== Preview, Quality Size Detection & Platform ====================
    private fun fetchVideoPreview(url: String) {
        if (!isEngineReady || url == lastPreviewUrl) return
        lastPreviewUrl = url
        runOnUiThread { tvStatus.text = tr("جاري جلب المعاينة والجودات...", "Fetching preview & qualities...") }
        Thread {
            try {
                val info = YoutubeDL.getInstance().getInfo(url)
                val title = info.title ?: tr("فيديو جاهز للتحميل", "Video ready to download")
                val thumbUrl = info.thumbnail ?: ""
                val durSec = info.duration.toLong().coerceAtLeast(0L)

                // Estimate sizes per quality using yt-dlp formats
                val detectedSizes = mutableMapOf<Int, Long>()
                var maxH = 0
                val caps = listOf(1 to 4320, 2 to 2160, 3 to 1440, 4 to 1080, 5 to 720)
                val formats = info.formats ?: emptyList()
                var bestAudioBytes = 0L
                formats.forEach { f ->
                    val h = f.height
                    val sz = if (f.fileSize > 0) f.fileSize else f.fileSizeApproximate
                    if (h > maxH) maxH = h
                    if (h == 0 && sz > bestAudioBytes) bestAudioBytes = sz
                }
                if (bestAudioBytes > 0) detectedSizes[6] = bestAudioBytes
                caps.forEach { (modeIdx, cap) ->
                    var bestSz = 0L
                    formats.forEach { f ->
                        if (f.height in 1..cap) {
                            val sz = if (f.fileSize > 0) f.fileSize else f.fileSizeApproximate
                            if (sz > bestSz) bestSz = sz
                        }
                    }
                    if (bestSz > 0) detectedSizes[modeIdx] = bestSz + bestAudioBytes
                }
                val bestAny = detectedSizes.filterKeys { it in 1..5 }.values.maxOrNull() ?: 0L
                if (bestAny > 0) detectedSizes[0] = bestAny

                var bmp: Bitmap? = null
                if (thumbUrl.startsWith("http")) {
                    try {
                        URL(thumbUrl).openStream().use { bmp = BitmapFactory.decodeStream(it) }
                    } catch (_: Exception) {}
                }

                runOnUiThread {
                    if (extractUrl(etUrl.text.toString().trim()) == url) {
                        currentVideoTitle = title
                        currentVideoDurationSec = durSec
                        currentThumbBitmap = bmp
                        currentMaxHeight = maxH
                        qualitySizesBytes.clear()
                        qualitySizesBytes.putAll(detectedSizes)

                        tvPreviewTitle.text = title
                        if (bmp != null) {
                            ivThumb.setImageBitmap(bmp)
                            ivThumb.visibility = View.VISIBLE
                        } else {
                            ivThumb.visibility = View.GONE
                        }
                        previewBox.visibility = View.VISIBLE
                        tvStatus.text = tr("جاهز للتحميل!", "Ready to download!")
                        refreshModeButtons()
                        updateSizeAndStorageInfo()
                    }
                }
            } catch (_: Exception) {
                runOnUiThread {
                    if (extractUrl(etUrl.text.toString().trim()) == url) {
                        previewBox.visibility = View.GONE
                        tvStatus.text = tr("جاهز! اضغط تحميل", "Ready! Tap Download")
                    }
                }
            }
        }.start()
    }

    private fun detectPlatform(url: String) {
        val name = when {
            url.contains("tiktok", true) -> tr("تيك توك (بدون علامة مائية عند التوفر)", "TikTok (No WM when available)")
            url.contains("youtu", true) -> tr("يوتيوب", "YouTube")
            url.contains("instagram", true) -> tr("إنستغرام (بدون علامة مائية عند التوفر)", "Instagram (No WM when available)")
            url.contains("facebook", true) || url.contains("fb.", true) -> tr("فيسبوك", "Facebook")
            url.contains("pin", true) -> tr("بنترست", "Pinterest")
            url.contains("twitter", true) || url.contains("x.com", true) -> "X (Twitter)"
            url.contains("snapchat", true) -> tr("سناب شات", "Snapchat")
            url.contains("threads", true) -> "Threads"
            url.contains("reddit", true) -> "Reddit"
            url.contains("twitch", true) -> "Twitch"
            url.contains("vimeo", true) -> "Vimeo"
            url.contains("soundcloud", true) -> "SoundCloud"
            else -> tr("منصة مدعومة تلقائياً", "Supported Platform")
        }
        tvPlatform.text = tr("المنصة: $name", "Platform: $name")
    }

    private fun applyGoldShimmer(tv: TextView) {
        tv.post {
            val width = tv.paint.measureText(tv.text.toString()).coerceAtLeast(200f)
            val shader = LinearGradient(
                0f, 0f, width, 0f,
                intArrayOf(
                    Color.parseColor("#C59B27"),
                    Color.parseColor("#FFF8DC"),
                    Color.parseColor("#FFFFFF"),
                    Color.parseColor("#FFD700")
                ),
                floatArrayOf(0f, 0.35f, 0.5f, 1f),
                Shader.TileMode.MIRROR
            )
            tv.paint.shader = shader
            val matrix = Matrix()
            ValueAnimator.ofFloat(0f, width * 2f).apply {
                duration = 2600L
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener { anim ->
                    val dx = anim.animatedValue as Float
                    matrix.setTranslate(dx, 0f)
                    shader.setLocalMatrix(matrix)
                    tv.invalidate()
                }
                start()
            }
        }
    }

    private fun addBounceEffect(view: View) {
        view.setOnTouchListener { v, event ->
            when (event.action) {
                android.view.MotionEvent.ACTION_DOWN ->
                    v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(90).start()
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL ->
                    v.animate().scaleX(1f).scaleY(1f).setDuration(140).setInterpolator(OvershootInterpolator(1.3f)).start()
            }
            false
        }
    }

    // ==================== Notifications & Intents ====================
    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(channelId, tr("التحميلات", "Downloads"), NotificationManager.IMPORTANCE_LOW)
            )
            nm.createNotificationChannel(
                NotificationChannel(updateChannelId, tr("تحديثات التطبيق", "App Updates"), NotificationManager.IMPORTANCE_HIGH)
            )
        }
    }

    private fun showUpdateAvailableNotification(remoteVersion: String, reasonLine: String, apkUrl: String) {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0

            val updateNowIntent = Intent(this, UpdateActionReceiver::class.java).apply {
                action = UpdateActionReceiver.ACTION_UPDATE_NOW
                putExtra(UpdateActionReceiver.EXTRA_UPDATE_URL, apkUrl)
                putExtra(UpdateActionReceiver.EXTRA_UPDATE_VERSION, remoteVersion)
            }
            val piUpdate = PendingIntent.getBroadcast(this, 1001, updateNowIntent, flags)

            val laterIntent = Intent(this, UpdateActionReceiver::class.java).apply {
                action = UpdateActionReceiver.ACTION_UPDATE_LATER
            }
            val piLater = PendingIntent.getBroadcast(this, 1002, laterIntent, flags)

            val openAppIntent = Intent(this, MainActivity::class.java).apply {
                this.flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(UpdateActionReceiver.EXTRA_UPDATE_URL, apkUrl)
                putExtra(UpdateActionReceiver.EXTRA_UPDATE_VERSION, remoteVersion)
            }
            val piContent = PendingIntent.getActivity(this, 1003, openAppIntent, flags)

            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Notification.Builder(this, updateChannelId)
            } else {
                @Suppress("DEPRECATION") Notification.Builder(this)
            }

            val notification = builder
                .setContentTitle(tr("تحديث جديد متاح — Klip v$remoteVersion", "New Update — Klip v$remoteVersion"))
                .setContentText(reasonLine)
                .setStyle(Notification.BigTextStyle().bigText(reasonLine))
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentIntent(piContent)
                .setAutoCancel(true)
                .addAction(0, tr("تحديث الآن", "Update Now"), piUpdate)
                .addAction(0, tr("لاحقاً", "Later"), piLater)
                .build()

            nm.notify(UpdateActionReceiver.UPDATE_NOTIFICATION_ID, notification)
        } catch (_: Exception) {}
    }

    private fun showProgressNotification(text: String, progress: Int, indeterminate: Boolean) {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Notification.Builder(this, channelId)
            } else {
                @Suppress("DEPRECATION") Notification.Builder(this)
            }
            nm.notify(
                1,
                builder.setContentTitle("Klip").setContentText(text)
                    .setSmallIcon(android.R.drawable.stat_sys_download)
                    .setProgress(100, progress, indeterminate)
                    .setOngoing(true).build()
            )
        } catch (_: Exception) {}
    }

    private fun showDoneNotification(title: String, text: String) {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Notification.Builder(this, channelId)
            } else {
                @Suppress("DEPRECATION") Notification.Builder(this)
            }
            nm.notify(
                1,
                builder.setContentTitle(title).setContentText(text)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setAutoCancel(true).build()
            )
        } catch (_: Exception) {}
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun pasteFromClipboard() {
        val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cb.primaryClip
        if (clip != null && clip.itemCount > 0) {
            val clean = extractUrl(clip.getItemAt(0).text?.toString() ?: "")
            etUrl.setText(clean)
            detectPlatform(clean)
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val updateUrl = intent?.getStringExtra(UpdateActionReceiver.EXTRA_UPDATE_URL)
        val updateVer = intent?.getStringExtra(UpdateActionReceiver.EXTRA_UPDATE_VERSION) ?: ""
        if (!updateUrl.isNullOrBlank()) {
            intent.removeExtra(UpdateActionReceiver.EXTRA_UPDATE_URL)
            downloadAndInstallApk(updateUrl, updateVer)
            return
        }

        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val cleanUrl = extractUrl(intent.getStringExtra(Intent.EXTRA_TEXT) ?: return)
            if (cleanUrl.isNotEmpty()) {
                etUrl.setText(cleanUrl)
                detectPlatform(cleanUrl)
            }
        }
    }

    private fun extractUrl(text: String): String {
        return Regex("https?://\\S+").find(text)?.value ?: text
    }

    private fun saveToMediaGallery(sourceFile: File, isAudio: Boolean): Uri? {
        val mime = if (isAudio) "audio/mpeg" else "video/mp4"
        val collection = if (isAudio) MediaStore.Audio.Media.EXTERNAL_CONTENT_URI else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, sourceFile.name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    if (isAudio) "${Environment.DIRECTORY_MUSIC}/Klip" else "${Environment.DIRECTORY_MOVIES}/Klip"
                )
            }
            val uri = contentResolver.insert(collection, values)
            if (uri != null) {
                contentResolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input -> input.copyTo(out) }
                }
            }
            uri
        } else {
            val baseDir = Environment.getExternalStoragePublicDirectory(
                if (isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
            )
            val destDir = File(baseDir, "Klip").apply { mkdirs() }
            val destFile = File(destDir, sourceFile.name)
            FileInputStream(sourceFile).use { inp -> FileOutputStream(destFile).use { out -> inp.copyTo(out) } }
            MediaScannerConnection.scanFile(this, arrayOf(destFile.absolutePath), arrayOf(mime), null)
            Uri.fromFile(destFile)
        }
    }

    // ==================== Downloads Grid (2 Columns + Multi-Select) ====================
    private fun loadDownloadsGrid() {
        downloadsGrid.removeAllViews()
        tabVideo.setTextColor(if (!historyFilterAudio) Color.WHITE else Color.parseColor("#8B949E"))
        tabVideo.background = if (!historyFilterAudio) makeGradientBg(accentHex, accent2Hex, btnRadius) else makeRoundBg(bgCard(), borderCol(), btnRadius)
        tabAudio.setTextColor(if (historyFilterAudio) Color.WHITE else Color.parseColor("#8B949E"))
        tabAudio.background = if (historyFilterAudio) makeGradientBg(accentHex, accent2Hex, btnRadius) else makeRoundBg(bgCard(), borderCol(), btnRadius)

        val collection = if (historyFilterAudio) MediaStore.Audio.Media.EXTERNAL_CONTENT_URI else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME)
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
        val selectionArgs = arrayOf("%Klip%")

        val items = mutableListOf<Pair<Uri, String>>()
        try {
            contentResolver.query(
                collection, projection,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) selection else null,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) selectionArgs else null,
                "${MediaStore.MediaColumns.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    val uri = Uri.withAppendedPath(collection, cursor.getLong(idCol).toString())
                    val name = cursor.getString(nameCol) ?: "file"
                    if (historySearchQuery.isEmpty() || name.lowercase().contains(historySearchQuery)) {
                        items.add(uri to name)
                    }
                }
            }
        } catch (_: Exception) {}

        displayedItems = items
        if (items.isEmpty()) {
            downloadsGrid.addView(TextView(this).apply {
                text = tr("لا توجد ملفات محمّلة في هذا القسم بعد.", "No downloaded files here yet.")
                setTextColor(Color.parseColor("#8B949E"))
                textSize = 14f
                gravity = Gravity.CENTER
                setPadding(0, 120, 0, 0)
            })
            return
        }

        var rowLayout: LinearLayout? = null
        items.forEachIndexed { idx, (contentUri, name) ->
            if (idx % 2 == 0) {
                rowLayout = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, 0, 0, 16)
                }
                downloadsGrid.addView(rowLayout)
            }

            val isSelected = selectedUris.contains(contentUri)
            val cardFrame = FrameLayout(this).apply {
                background = makeRoundBg(bgCard(), if (isSelected) accentHex else borderCol(), 20f)
                clipToOutline = true
                layoutParams = LinearLayout.LayoutParams(0, 380, 1f).apply {
                    if (idx % 2 == 0) marginEnd = 12
                }
            }

            if (historyFilterAudio) {
                cardFrame.addView(TextView(this).apply {
                    text = "MP3"
                    textSize = 24f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(accentHex))
                    gravity = Gravity.CENTER
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
                    )
                })
            } else {
                val thumb = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
                    )
                }
                cardFrame.addView(thumb)
                Thread {
                    try {
                        val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            contentResolver.loadThumbnail(contentUri, Size(360, 360), null)
                        } else null
                        if (bmp != null) runOnUiThread { thumb.setImageBitmap(bmp) }
                    } catch (_: Exception) {}
                }.start()
            }

            cardFrame.setOnClickListener {
                if (isSelectionMode) {
                    if (selectedUris.contains(contentUri)) selectedUris.remove(contentUri) else selectedUris.add(contentUri)
                    updateSelectionBar()
                    loadDownloadsGrid()
                } else {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(contentUri, if (historyFilterAudio) "audio/*" else "video/mp4")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(intent, tr("تشغيل بواسطة", "Play with")))
                }
            }
            cardFrame.setOnLongClickListener {
                isSelectionMode = true
                if (!selectedUris.contains(contentUri)) selectedUris.add(contentUri)
                updateSelectionBar()
                loadDownloadsGrid()
                true
            }

            if (isSelectionMode) {
                cardFrame.addView(TextView(this).apply {
                    text = if (isSelected) "✓" else ""
                    textSize = 14f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    background = makeRoundBg(if (isSelected) accentHex else "#AA000000", "#FFFFFF", 14f)
                    layoutParams = FrameLayout.LayoutParams(54, 54, Gravity.TOP or Gravity.END).apply {
                        setMargins(14, 14, 14, 14)
                    }
                })
            } else {
                cardFrame.addView(TextView(this).apply {
                    text = tr("مشاركة", "Share")
                    textSize = 11f
                    setTextColor(Color.WHITE)
                    setPadding(16, 8, 16, 8)
                    background = makeRoundBg("#AA000000", "#44FFFFFF", 18f)
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP or Gravity.START
                    ).apply { setMargins(12, 12, 12, 12) }
                    setOnClickListener {
                        val s = Intent(Intent.ACTION_SEND).apply {
                            type = if (historyFilterAudio) "audio/*" else "video/mp4"
                            putExtra(Intent.EXTRA_STREAM, contentUri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(s, tr("مشاركة الملف", "Share File")))
                    }
                })
            }

            cardFrame.addView(TextView(this).apply {
                text = name
                textSize = 11.5f
                setTextColor(Color.WHITE)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(16, 12, 16, 12)
                setBackgroundColor(Color.parseColor("#B3000000"))
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM
                )
            })

            rowLayout?.addView(cardFrame)
        }

        if (items.size % 2 == 1) {
            rowLayout?.addView(Space(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
            })
        }
    }

    // ==================== In-App Updater (GitHub Releases + 2-Button Notification) ====================
    private fun checkForAppUpdate(silent: Boolean, autoDownload: Boolean, notifyIfFound: Boolean = false) {
        if (isCheckingUpdate) return
        isCheckingUpdate = true
        if (!silent) Toast.makeText(this, tr("جاري فحص التحديثات...", "Checking for updates..."), Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val conn = (URL(githubLatestReleaseApi).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 10000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "Klip-Android")
                }
                if (conn.responseCode != 200) throw Exception("HTTP ${conn.responseCode}")
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()

                val json = JSONObject(body)
                val remoteVersion = json.optString("tag_name", "").trim().removePrefix("v").removePrefix("V")
                val rawNotes = json.optString("body", "").trim()
                val defaultReason = tr(
                    "حدّث التطبيق الآن عشان تستمر بتحميل الروابط بدون أخطاء وبسرعة أعلى.",
                    "Update now to keep downloading links faster and without errors."
                )
                val reasonLine = rawNotes
                    .lineSequence()
                    .map { it.trim().removePrefix("-").removePrefix("*").removePrefix("•").trim() }
                    .firstOrNull { it.length >= 6 }
                    ?: defaultReason

                val assets = json.optJSONArray("assets")
                var apkUrl = ""
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        if (a.optString("name", "").endsWith(".apk", ignoreCase = true)) {
                            apkUrl = a.optString("browser_download_url", "")
                            break
                        }
                    }
                }

                runOnUiThread {
                    isCheckingUpdate = false
                    if (apkUrl.isNotEmpty() && isNewerVersion(remoteVersion, currentAppVersion)) {
                        when {
                            autoDownload -> {
                                Toast.makeText(this, tr("تحديث جديد v$remoteVersion — جاري التحميل تلقائياً...", "New update v$remoteVersion downloading..."), Toast.LENGTH_LONG).show()
                                downloadAndInstallApk(apkUrl, remoteVersion)
                            }
                            notifyIfFound -> {
                                showUpdateAvailableNotification(remoteVersion, reasonLine, apkUrl)
                            }
                            else -> {
                                val displayNotes = if (rawNotes.isNotBlank()) rawNotes else defaultReason
                                AlertDialog.Builder(this)
                                    .setTitle(tr("تحديث جديد متاح (v$remoteVersion)", "Update Available (v$remoteVersion)"))
                                    .setMessage("${tr("الإصدار الحالي", "Current")}: v$currentAppVersion\n${tr("الجديد", "New")}: v$remoteVersion\n\n$displayNotes")
                                    .setPositiveButton(tr("تحديث الآن", "Update Now")) { _, _ ->
                                        downloadAndInstallApk(apkUrl, remoteVersion)
                                    }
                                    .setNegativeButton(tr("لاحقاً", "Later"), null)
                                    .show()
                            }
                        }
                    } else if (!silent) {
                        Toast.makeText(this, tr("التطبيق محدّث لأحدث إصدار (v$currentAppVersion)", "You're up to date (v$currentAppVersion)"), Toast.LENGTH_LONG).show()
                    }
                }
            } catch (_: Exception) {
                runOnUiThread {
                    isCheckingUpdate = false
                    if (!silent) Toast.makeText(this, tr("تعذر فحص التحديثات، تحقق من الإنترنت", "Update check failed"), Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun isNewerVersion(remote: String, local: String): Boolean {
        val rParts = remote.split(".").map { it.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
        val lParts = local.split(".").map { it.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val rv = rParts.getOrElse(i) { 0 }
            val lv = lParts.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }

    private fun downloadAndInstallApk(apkUrl: String, versionName: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            Toast.makeText(this, tr("فعّل السماح بتثبيت التطبيقات من Klip ثم أعد المحاولة", "Allow app installs for Klip and retry"), Toast.LENGTH_LONG).show()
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            } catch (_: Exception) {}
            return
        }

        showProgressNotification(tr("تحميل تحديث Klip v$versionName...", "Downloading Klip v$versionName..."), 0, true)
        Thread {
            try {
                val updatesDir = File(cacheDir, "updates").apply { mkdirs() }
                val apkFile = File(updatesDir, "klip_update.apk")
                if (apkFile.exists()) apkFile.delete()

                val conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15000
                    readTimeout = 30000
                    setRequestProperty("User-Agent", "Klip-Android")
                }
                val total = conn.contentLength
                var downloaded = 0L
                var lastPct = -1

                conn.inputStream.use { input ->
                    FileOutputStream(apkFile).use { output ->
                        val buf = ByteArray(8192)
                        var read: Int
                        while (input.read(buf).also { read = it } != -1) {
                            output.write(buf, 0, read)
                            downloaded += read
                            if (total > 0) {
                                val pct = ((downloaded * 100) / total).toInt().coerceIn(0, 100)
                                if (pct != lastPct && pct % 5 == 0) {
                                    lastPct = pct
                                    showProgressNotification("Klip v$versionName ($pct%)", pct, false)
                                }
                            }
                        }
                    }
                }
                conn.disconnect()

                showDoneNotification(tr("التحديث جاهز للتثبيت", "Update ready"), "Klip v$versionName")
                runOnUiThread {
                    val contentUri = Uri.parse("content://$packageName.apkprovider/${apkFile.name}")
                    val installIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(contentUri, "application/vnd.android.package-archive")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    try {
                        startActivity(installIntent)
                    } catch (_: Exception) {
                        Toast.makeText(this, tr("تم تحميل التحديث ولكن تعذر فتح المثبّت", "Downloaded, could not open installer"), Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                val (reason, solution) = explainDownloadError(e.message ?: "")
                showDoneNotification(tr("فشل تحميل التحديث", "Update failed"), reason)
                runOnUiThread {
                    AlertDialog.Builder(this)
                        .setTitle(tr("فشل تحميل التحديث", "Update Download Failed"))
                        .setMessage(tr("السبب:\n$reason\n\nالحل المقترح:\n$solution", "Reason:\n$reason\n\nSolution:\n$solution"))
                        .setPositiveButton(tr("حسناً", "OK"), null)
                        .show()
                }
            }
        }.start()
    }

    // ==================== Error Diagnostics ====================
    private fun explainDownloadError(raw: String): Pair<String, String> {
        val msg = raw.lowercase()
        return when {
            msg.contains("unable to resolve host") || msg.contains("no address associated") ||
            msg.contains("network is unreachable") || msg.contains("failed to connect") ||
            msg.contains("connection reset") || msg.contains("sockettimeout") || msg.contains("timed out") ->
                tr("لا يوجد اتصال إنترنت مستقر أو انقطع الاتصال بالخادم.", "No stable internet connection or request timed out.") to
                tr("تأكد من تشغيل Wi-Fi أو البيانات، أو جرّب تغيير الشبكة ثم أعد المحاولة.", "Check Wi-Fi/mobile data or switch networks and retry.")

            msg.contains("private") || msg.contains("login required") || msg.contains("sign in") ||
            msg.contains("cookies") || msg.contains("members-only") ->
                tr("الفيديو خاص أو يتطلب تسجيل دخول للمشاهدة.", "This video is private or requires login.") to
                tr("تأكد أن الفيديو عام (Public) وليس من حساب خاص.", "Make sure the video is publicly accessible.")

            msg.contains("unavailable") || msg.contains("removed") || msg.contains("deleted") ||
            msg.contains("does not exist") || msg.contains("not found") || msg.contains("404") ->
                tr("الفيديو محذوف أو تم تغيير رابطه أو غير متاح.", "Video was removed or the link is invalid.") to
                tr("انسخ الرابط الجديد مباشرة من التطبيق الأصلي وتأكد أنه يعمل.", "Copy the fresh link directly from the app.")

            msg.contains("403") || msg.contains("forbidden") || msg.contains("429") || msg.contains("too many requests") ->
                tr("المنصة رفضت الطلب مؤقتاً أو تم حظر الطلبات المتكررة.", "Platform temporarily blocked or rate-limited the request.") to
                tr("انتظر دقيقة ثم أعد المحاولة، أو حدّث محرك التحميل من الإعدادات.", "Wait a minute and retry, or update Core Engine in Settings.")

            msg.contains("unsupported url") || msg.contains("no suitable extractor") ->
                tr("هذا الرابط غير صحيح أو غير مدعوم حالياً.", "This URL is invalid or not currently supported.") to
                tr("تأكد أنك نسخت رابط فيديو مباشر، ثم حدّث محرك التحميل.", "Use a direct video URL and update Core Engine.")

            msg.contains("requested format") || msg.contains("format is not available") ->
                tr("الجودة المختارة غير متوفرة لهذا الفيديو.", "Selected quality is unavailable for this video.") to
                tr("جرّب تغيير الدقة إلى تلقائي أو 720p أو MP3 ثم أعد المحاولة.", "Switch quality to Auto, 720p, or MP3 and retry.")

            msg.contains("enospc") || msg.contains("no space left") ->
                tr("مساحة التخزين على الهاتف ممتلئة.", "Not enough storage space on device.") to
                tr("احذف بعض الملفات القديمة لتوفير مساحة ثم أعد التحميل.", "Free up some storage space and retry.")

            msg.contains("geo") || msg.contains("not available in your country") ->
                tr("الفيديو محجوب جغرافياً في منطقتك.", "Video is geo-restricted in your region.") to
                tr("هذا القيد من المنصة نفسها.", "This restriction is enforced by the source platform.")

            msg.contains("permission") || msg.contains("eacces") ->
                tr("لا توجد صلاحية لحفظ الملف في ذاكرة الهاتف.", "Storage permission denied.") to
                tr("امنح التطبيق صلاحية التخزين من إعدادات الهاتف.", "Grant storage permission in Android Settings.")

            else ->
                tr("حدث خطأ غير متوقع أثناء التحميل${if (raw.isNotBlank()) " (${raw.take(70)})" else ""}.", "Unexpected error during download.") to
                tr("حدّث محرك التحميل من الإعدادات، وتحقق من الرابط والإنترنت، أو جرّب 720p.", "Update Core Engine, check URL/network, or try 720p.")
        }
    }

    // ==================== UI Helpers ====================
    private fun makeSettingRow(title: String, subtitle: String, onClick: () -> Unit): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(26, 24, 26, 24)
            background = makeRoundBg(bgCard(), borderCol(), 18f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 14 }
            addView(TextView(this@MainActivity).apply {
                text = title
                setTextColor(textPrimary())
                textSize = 14.5f
                setTypeface(null, Typeface.BOLD)
            })
            addView(TextView(this@MainActivity).apply {
                text = subtitle
                setTextColor(Color.parseColor("#8B949E"))
                textSize = 12f
                setPadding(0, 6, 0, 0)
            })
            setOnClickListener { onClick() }
            addBounceEffect(this)
        }
    }

    private fun makeNavTab(title: String): TextView {
        return TextView(this).apply {
            text = title
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
    }

    private fun bgPrimary(): Int = when (bgType) {
        "color" -> Color.parseColor(bgColorHex)
        else -> Color.parseColor(if (isDark) "#000000" else "#F4F6F8")
    }

    private fun cardBgInt(): Int = Color.parseColor(bgCard())

    private fun bgCard(): String = when {
        (bgType == "image" || bgType == "video") && bgMediaUri.isNotBlank() -> "#CC09090C"
        isDark -> "#09090C"
        else -> "#FFFFFF"
    }

    private fun borderCol(): String = if (isDark) "#1D1D28" else "#E2E8F0"
    private fun textPrimary(): Int = if (isDark) Color.WHITE else Color.parseColor("#111827")

    private fun isValidHex(raw: String): Boolean {
        return Regex("^#([0-9A-Fa-f]{6})$").matches(raw)
    }

    private fun safeHex(raw: String?, fallback: String): String {
        val t = raw?.trim() ?: return fallback
        return if (isValidHex(t)) t else fallback
    }

    private fun makeRoundBg(fillHex: String, strokeHex: String, radius: Float): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(fillHex))
            setStroke(2, Color.parseColor(strokeHex))
            cornerRadius = radius
        }
    }

    private fun makeGradientBg(startHex: String, endHex: String, radius: Float): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.parseColor(startHex), Color.parseColor(endHex))
        ).apply { cornerRadius = radius }
    }
}