package com.kemyares.nafis

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    private object Palette {
        const val BG_DARK = "#0A0F18"
        const val BG_AMOLED = "#000000"
        const val SURFACE_DARK = "#121926"
        const val SURFACE_AMOLED = "#0A0D12"
        const val SURFACE_ALT = "#172030"
        const val SURFACE_ELEV = "#1D293B"
        const val BORDER = "#263449"
        const val BORDER_LIGHT = "#33455E"
        const val DIVIDER = "#1E293B"

        const val TEXT_PRIMARY = "#F8FAFC"
        const val TEXT_SECONDARY = "#94A3B8"
        const val TEXT_MUTED = "#64748B"

        const val BLUE = "#2563EB"
        const val BLUE_SOFT_BG = "#10233F"
        const val BLUE_SOFT_BORDER = "#1D4ED8"
        const val BLUE_TEXT = "#38BDF8"

        const val GREEN = "#15803D"
        const val GREEN_SOFT_BG = "#0C2919"
        const val GREEN_TEXT = "#34D399"

        const val TEAL = "#0F766E"
        const val TEAL_SOFT_BG = "#0B2929"
        const val TEAL_SOFT_BORDER = "#0D9488"
        const val TEAL_TEXT = "#2DD4BF"

        const val AMBER = "#D97706"
        const val AMBER_SOFT_BG = "#2C1E0B"
        const val AMBER_SOFT_BORDER = "#B45309"
        const val AMBER_TEXT = "#FBBF24"

        const val RED = "#DC2626"
        const val RED_SOFT_BG = "#2B1115"
        const val RED_SOFT_BORDER = "#991B1B"
        const val RED_TEXT = "#FB7185"

        const val PURPLE_SOFT_BG = "#1F1635"
        const val PURPLE_SOFT_BORDER = "#7C3AED"
        const val PURPLE_TEXT = "#C4B5FD"

        const val PIN_BG = "#162033"
        const val PIN_BORDER = "#D97706"
    }

    private val currentThemeKey: String
        get() = prefs.getString("app_theme", null)
            ?: if (prefs.getBoolean("amoled_mode", false)) "AMOLED" else "MIDNIGHT"

    private val isGlassTheme: Boolean
        get() = currentThemeKey == "GLASS"

    private val currentThemeLabel: String
        get() = when (currentThemeKey) {
            "GLASS" -> "زجاجي Glass"
            "AMOLED" -> "AMOLED"
            "EMERALD" -> "زمردي"
            "OCEAN" -> "محيطي"
            "VIOLET" -> "بنفسجي"
            "AMBER" -> "كهرماني"
            "ROSE" -> "وردي"
            "SLATE" -> "رمادي"
            "CYBER" -> "سايبر"
            else -> "ليلي"
        }

    private val currentCornerStyle: String
        get() = prefs.getString("app_corner_style", "NORMAL") ?: "NORMAL"

    private val currentCornerBonus: Float
        get() = when (currentCornerStyle) {
            "SHARP" -> -4f
            "ROUND" -> 6f
            else -> 0f
        }

    private val currentAccentKey: String
        get() = prefs.getString("app_accent_color", "CYAN") ?: "CYAN"

    private val accentSolidHex: String
        get() = when (currentAccentKey) {
            "GREEN" -> Palette.GREEN
            "VIOLET" -> "#7C3AED"
            "AMBER" -> Palette.AMBER
            "ROSE" -> "#E11D48"
            else -> Palette.BLUE
        }

    private val accentSoftBgHex: String
        get() = when (currentAccentKey) {
            "GREEN" -> Palette.GREEN_SOFT_BG
            "VIOLET" -> Palette.PURPLE_SOFT_BG
            "AMBER" -> Palette.AMBER_SOFT_BG
            "ROSE" -> Palette.RED_SOFT_BG
            else -> Palette.BLUE_SOFT_BG
        }

    private val accentSoftBorderHex: String
        get() = when (currentAccentKey) {
            "GREEN" -> "#15803D"
            "VIOLET" -> Palette.PURPLE_SOFT_BORDER
            "AMBER" -> Palette.AMBER_SOFT_BORDER
            "ROSE" -> "#9F1239"
            else -> Palette.BLUE_SOFT_BORDER
        }

    private val bgHex: String
        get() = when (currentThemeKey) {
            "GLASS" -> "#030508"
            "AMOLED" -> Palette.BG_AMOLED
            "EMERALD" -> "#071412"
            "OCEAN" -> "#06111F"
            "VIOLET" -> "#0D0917"
            "AMBER" -> "#140F06"
            "ROSE" -> "#17090F"
            "SLATE" -> "#10141A"
            "CYBER" -> "#050A14"
            else -> Palette.BG_DARK
        }

    private val surfaceHex: String
        get() = when (currentThemeKey) {
            "GLASS" -> "#18FFFFFF"
            "AMOLED" -> Palette.SURFACE_AMOLED
            "EMERALD" -> "#0F221F"
            "OCEAN" -> "#0D1E33"
            "VIOLET" -> "#19122B"
            "AMBER" -> "#221A0C"
            "ROSE" -> "#26121A"
            "SLATE" -> "#1A2029"
            "CYBER" -> "#0D1829"
            else -> Palette.SURFACE_DARK
        }

    private fun makeAppBackground(): android.graphics.drawable.Drawable {
        return if (isGlassTheme) {
            GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    Color.parseColor("#000000"),
                    Color.parseColor("#050911"),
                    Color.parseColor("#08101E"),
                    Color.parseColor("#020306")
                )
            )
        } else {
            android.graphics.drawable.ColorDrawable(Color.parseColor(bgHex))
        }
    }

    private class ActionChip(
        val root: LinearLayout,
        val label: TextView,
        val defaultText: String,
        val icon: ImageView? = null
    ) {
        fun setLoading(loading: Boolean, loadingText: String = "...") {
            root.isEnabled = !loading
            root.alpha = if (loading) 0.55f else 1f
            label.text = if (loading) loadingText else defaultText
            icon?.visibility = if (loading) View.GONE else View.VISIBLE
        }
    }

    private data class AuditItem(
        val case: RadiationCase,
        val missingLink: Boolean,
        val missingNote: Boolean
    )

    private lateinit var prefs: SharedPreferences
    private lateinit var repo: NafisRepository
    private val uiScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private var allCases: List<RadiationCase> = emptyList()
    private var currentModality = "ALL"
    private var currentSpecialFilter = "NONE"
    private var currentStatus = 2
    private var selectedCal: Calendar = Calendar.getInstance()
    private var searchQuery = ""
    private var isExternalWebMode = false
    private var returnToPacsHubOnWebBack = false
    private var lastPacsSearchId = ""
    private var lastPacsSearchName = ""
    private var currentWebUrl = ""
    private var loadJob: Job? = null
    private val expandedNotes = mutableSetOf<String>()
    private val newlyArrivedOrderIds = mutableSetOf<String>()

    private lateinit var rootLayout: FrameLayout
    private lateinit var liveStatusBadge: TextView
    private lateinit var liveStatusDot: View
    private lateinit var compactToggleBtn: ImageView
    private lateinit var sessionBanner: LinearLayout
    private lateinit var offlineBanner: TextView
    private lateinit var dayLabelText: TextView
    private lateinit var dateDigitsText: TextView
    private lateinit var todayJumpBtn: LinearLayout
    private lateinit var statusSelectorLabel: TextView
    private lateinit var modalitySelectorLabel: TextView
    private lateinit var searchBox: EditText
    private lateinit var clearSearchBtn: ImageView
    private lateinit var statsRow: LinearLayout
    private lateinit var queueBanner: TextView
    private lateinit var progressContainer: LinearLayout
    private lateinit var progressLabel: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var casesContainer: LinearLayout
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var mainPanel: LinearLayout

    private lateinit var webContainer: LinearLayout
    private lateinit var webView: WebView
    private lateinit var webTitleText: TextView
    private lateinit var webPrimaryBtn: LinearLayout
    private lateinit var webPrimaryBtnLabel: TextView
    private lateinit var webExternalBtn: ImageView
    private lateinit var webReloadBtn: ImageView

    private val autoRefreshHandler = Handler(Looper.getMainLooper())
    private val autoRefreshRunnable = object : Runnable {
        override fun run() {
            if (mainPanel.visibility == View.VISIBLE &&
                !prefs.getString("session_cookie", "").isNullOrBlank() &&
                !prefs.getBoolean("session_expired", false)
            ) {
                loadCases(silent = true)
            }
            autoRefreshHandler.postDelayed(this, 60_000L)
        }
    }

    private fun isDexaCase(c: RadiationCase): Boolean =
        c.examName.contains("DEXA", ignoreCase = true) || c.examName.contains("هشاشة")

    private fun isOtherCase(c: RadiationCase): Boolean =
        c.modality != "CT" && c.modality != "MRI" && c.modality != "CR" && !isDexaCase(c)

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("nafis_prefs", Context.MODE_PRIVATE)
        repo = NafisRepository { prefs.getString("session_cookie", "").orEmpty() }

        window.statusBarColor = Color.parseColor(bgHex)
        window.navigationBarColor = Color.parseColor(bgHex)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 100)
            }
        }

        rootLayout = FrameLayout(this).apply {
            background = makeAppBackground()
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(rootLayout) { v, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        mainPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isFocusable = true
            isFocusableInTouchMode = true
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setPadding(dp(12), dp(10), dp(12), dp(4))
        }

        buildTopBar()
        buildSessionBanner()
        buildOfflineBanner()
        buildDateNavigator()
        buildFilterSelectors()
        buildSearchBar()
        buildStatsBar()
        buildQueueBanner()
        buildProgressBar()
        buildCasesList()
        buildWebOverlay()

        rootLayout.addView(mainPanel)
        rootLayout.addView(webContainer)
        setContentView(rootLayout)

        updateLiveStatusHeader()
        updateDateUI()
        updateSelectorLabels()
        updateProgressUI()

        handleShortcutIntent(intent)

        if (intent?.getBooleanExtra("open_login", false) == true ||
            prefs.getString("session_cookie", "").isNullOrBlank()
        ) {
            showLoginWebView()
        } else {
            if (prefs.getBoolean("session_expired", false)) {
                sessionBanner.visibility = View.VISIBLE
            }
            scheduleBackgroundSync()
            loadCases()
        }
    }

    private fun handleShortcutIntent(intent: Intent?) {
        when (intent?.getStringExtra("shortcut_action")) {
            "open_today" -> {
                selectedCal = Calendar.getInstance()
                currentModality = "ALL"
                updateSelectorLabels()
                loadCases()
            }
            "open_pacs_search" -> {
                rootLayout.post { showCustomPacsSearchSheet() }
            }
            "filter_ct" -> {
                currentModality = "CT"
                updateSelectorLabels()
                renderCases()
            }
            "filter_mr" -> {
                currentModality = "MRI"
                updateSelectorLabels()
                renderCases()
            }
            "toggle_shift" -> {
                val cur = prefs.getBoolean("live_shift_enabled", false)
                toggleLiveShift(!cur)
            }
            "open_report" -> {
                mainPanel.postDelayed({ showShiftReportSheet() }, 500)
            }
        }
    }

    private fun buildTopBar() {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val appTitle = TextView(this).apply {
            text = "Nafis Monitor"
            setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.END
            layoutDirection = View.LAYOUT_DIRECTION_LTR
        }

        val liveRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(2) }
        }

        liveStatusDot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(7), dp(7)).apply { marginEnd = dp(5) }
        }

        liveStatusBadge = TextView(this).apply {
            textSize = 10.5f
            setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
        }

        liveRow.addView(liveStatusDot)
        liveRow.addView(liveStatusBadge)
        titleCol.addView(appTitle)
        titleCol.addView(liveRow)

        val isCompact = prefs.getBoolean("compact_mode", false)
        compactToggleBtn = makeIconOnlyButton(
            "compact",
            if (isCompact) Palette.BLUE_TEXT else Palette.TEXT_PRIMARY,
            if (isCompact) Palette.BLUE_SOFT_BG else Palette.SURFACE_ALT,
            if (isCompact) Palette.BLUE_SOFT_BORDER else Palette.BORDER,
            36
        ).apply {
            contentDescription = "عرض مختصر / مفصل"
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(6) }
            setOnClickListener {
                val newVal = !prefs.getBoolean("compact_mode", false)
                prefs.edit().putBoolean("compact_mode", newVal).apply()
                setImageDrawable(makeIcon("compact", if (newVal) Palette.BLUE_TEXT else Palette.TEXT_PRIMARY, 16))
                background = makeRipple(
                    if (newVal) Palette.BLUE_SOFT_BG else Palette.SURFACE_ALT,
                    if (newVal) Palette.BLUE_SOFT_BORDER else Palette.BORDER,
                    9f,
                    1
                )
                Toast.makeText(this@MainActivity, if (newVal) "وضع العرض المختصر" else "وضع العرض المفصّل", Toast.LENGTH_SHORT).show()
                renderCases()
            }
        }

        val refreshIconBtn = makeIconOnlyButton("refresh", Palette.TEXT_PRIMARY, Palette.SURFACE_ALT, Palette.BORDER, 36).apply {
            contentDescription = "تحديث"
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(6) }
            setOnClickListener {
                hideKeyboard()
                repo.clearCache()
                expandedNotes.clear()
                loadCases()
            }
        }

        val pacsHeaderBtn = makeIconOnlyButton("pacs", Palette.TEAL_TEXT, Palette.TEAL_SOFT_BG, Palette.TEAL_SOFT_BORDER, 36).apply {
            contentDescription = "Kem Sonic PACS Hub"
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(6) }
            setOnClickListener {
                hideKeyboard()
                showKemSonicHubSheet()
            }
        }

        val settingsIconBtn = makeIconOnlyButton("gear", Palette.TEXT_PRIMARY, Palette.SURFACE_ALT, Palette.BORDER, 36).apply {
            contentDescription = "الإعدادات"
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(6) }
            setOnClickListener {
                hideKeyboard()
                showSettingsSheet()
            }
        }

        val loginChip = makeChip("دخول", Palette.BLUE, null, "#FFFFFF", "external", 12, 11.5f, 10, 0, 9f).root.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36))
            setOnClickListener {
                hideKeyboard()
                showLoginWebView()
            }
        }

        row.addView(titleCol)
        row.addView(compactToggleBtn)
        row.addView(refreshIconBtn)
        row.addView(pacsHeaderBtn)
        row.addView(settingsIconBtn)
        row.addView(loginChip)
        mainPanel.addView(row)
    }

    private fun buildSessionBanner() {
        sessionBanner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = makeRipple(Palette.RED_SOFT_BG, Palette.RED_SOFT_BORDER, 9f, 1)
            setPadding(dp(12), dp(9), dp(12), dp(9))
            visibility = View.GONE
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
            setOnClickListener {
                hideKeyboard()
                showLoginWebView()
            }
        }
        sessionBanner.addView(ImageView(this).apply {
            setImageDrawable(makeIcon("info", Palette.RED_TEXT, 15))
            layoutParams = LinearLayout.LayoutParams(dp(15), dp(15)).apply { marginEnd = dp(6) }
        })
        sessionBanner.addView(TextView(this).apply {
            text = "انتهت جلسة النفيس — اضغط لإعادة تسجيل الدخول"
            setTextColor(Color.parseColor(Palette.RED_TEXT))
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
        })
        mainPanel.addView(sessionBanner)
    }

    private fun buildOfflineBanner() {
        offlineBanner = TextView(this).apply {
            setTextColor(Color.parseColor(Palette.AMBER_TEXT))
            textSize = 11.5f
            gravity = Gravity.CENTER
            background = roundedBg(Palette.AMBER_SOFT_BG, 8f, Palette.AMBER_SOFT_BORDER, 1)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
        }
        mainPanel.addView(offlineBanner)
    }

    private fun buildDateNavigator() {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(surfaceHex, 10f, Palette.BORDER, 1)
            setPadding(dp(6), dp(5), dp(6), dp(5))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(7) }
        }

        val prevBtn = makeIconOnlyButton("chevron_right", Palette.TEXT_PRIMARY, Palette.SURFACE_ALT, Palette.BORDER, 34).apply {
            setOnClickListener {
                hideKeyboard()
                selectedCal.add(Calendar.DAY_OF_YEAR, -1)
                updateDateUI()
                loadCases()
            }
        }

        val centerBtn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = makeRipple(surfaceHex, null, 8f, 0)
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f).apply {
                marginStart = dp(6)
                marginEnd = dp(6)
            }
            setOnClickListener {
                hideKeyboard()
                openDatePicker()
            }
        }

        centerBtn.addView(ImageView(this).apply {
            setImageDrawable(makeIcon("calendar", Palette.BLUE_TEXT, 14))
            layoutParams = LinearLayout.LayoutParams(dp(14), dp(14)).apply { marginEnd = dp(6) }
        })
        dayLabelText = TextView(this).apply {
            setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) }
        }
        centerBtn.addView(dayLabelText)
        centerBtn.addView(TextView(this).apply {
            text = "•"
            setTextColor(Color.parseColor(Palette.TEXT_MUTED))
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) }
        })
        dateDigitsText = TextView(this).apply {
            setTextColor(Color.parseColor(Palette.BLUE_TEXT))
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            layoutDirection = View.LAYOUT_DIRECTION_LTR
        }
        centerBtn.addView(dateDigitsText)

        todayJumpBtn = makeChip("اليوم", Palette.BLUE_SOFT_BG, Palette.BLUE_SOFT_BORDER, Palette.BLUE_TEXT, null, 12, 11f, 8, 0, 7f).root.apply {
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(30)).apply { marginEnd = dp(6) }
            setOnClickListener {
                hideKeyboard()
                selectedCal = Calendar.getInstance()
                updateDateUI()
                loadCases()
            }
        }

        val nextBtn = makeIconOnlyButton("chevron_left", Palette.TEXT_PRIMARY, Palette.SURFACE_ALT, Palette.BORDER, 34).apply {
            setOnClickListener {
                hideKeyboard()
                selectedCal.add(Calendar.DAY_OF_YEAR, 1)
                updateDateUI()
                loadCases()
            }
        }

        bar.addView(prevBtn)
        bar.addView(centerBtn)
        bar.addView(todayJumpBtn)
        bar.addView(nextBtn)
        mainPanel.addView(bar)
    }

    private fun buildFilterSelectors() {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(7) }
        }

        val statusBox = createDropdownTrigger("الحالة") {
            hideKeyboard()
            showStatusPickerSheet()
        }.also { (box, valueText) ->
            statusSelectorLabel = valueText
            box.layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(6) }
        }.first

        val modalityBox = createDropdownTrigger("الجهاز") {
            hideKeyboard()
            showModalityPickerSheet()
        }.also { (box, valueText) ->
            modalitySelectorLabel = valueText
            box.layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f)
        }.first

        row.addView(statusBox)
        row.addView(modalityBox)
        mainPanel.addView(row)
    }

    private fun createDropdownTrigger(prefix: String, onClick: () -> Unit): Pair<LinearLayout, TextView> {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = makeRipple(Palette.SURFACE_ALT, Palette.BORDER, 9f, 1)
            setPadding(dp(10), 0, dp(10), 0)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
        box.addView(TextView(this).apply {
            text = "$prefix:"
            setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
            textSize = 11.5f
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(5) }
        })
        val valueTv = TextView(this).apply {
            setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        box.addView(valueTv)
        box.addView(ImageView(this).apply {
            setImageDrawable(makeIcon("chevron_down", Palette.TEXT_SECONDARY, 14))
            layoutParams = LinearLayout.LayoutParams(dp(14), dp(14)).apply { marginStart = dp(4) }
        })
        return box to valueTv
    }

    private fun buildSearchBar() {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(surfaceHex, 9f, Palette.BORDER, 1)
            setPadding(dp(10), 0, dp(10), 0)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(38)
            ).apply { bottomMargin = dp(7) }
        }

        wrap.addView(ImageView(this).apply {
            setImageDrawable(makeIcon("search", Palette.TEXT_SECONDARY, 14))
            layoutParams = LinearLayout.LayoutParams(dp(14), dp(14)).apply { marginEnd = dp(8) }
        })

        searchBox = EditText(this).apply {
            hint = "بحث بالاسم أو الكود أو نوع الفحص..."
            setHintTextColor(Color.parseColor(Palette.TEXT_MUTED))
            setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
            background = null
            textSize = 13f
            isSingleLine = true
            setPadding(0, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    searchQuery = s?.toString()?.trim().orEmpty()
                    clearSearchBtn.visibility = if (searchQuery.isNotEmpty()) View.VISIBLE else View.GONE
                    renderCases()
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }

        clearSearchBtn = ImageView(this).apply {
            setImageDrawable(makeIcon("close", Palette.TEXT_SECONDARY, 13))
            setPadding(dp(5), dp(5), dp(5), dp(5))
            visibility = View.GONE
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(dp(24), dp(24))
            setOnClickListener {
                searchBox.setText("")
                hideKeyboard()
                searchBox.clearFocus()
            }
        }

        wrap.addView(searchBox)
        wrap.addView(clearSearchBtn)
        mainPanel.addView(wrap)
    }

    private fun buildStatsBar() {
        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
        }
        statsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        scroll.addView(statsRow)
        mainPanel.addView(scroll)
    }

    private fun buildQueueBanner() {
        queueBanner = TextView(this).apply {
            setTextColor(Color.parseColor(Palette.TEAL_TEXT))
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = roundedBg(Palette.TEAL_SOFT_BG, 8f, Palette.TEAL_SOFT_BORDER, 1)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
        }
        mainPanel.addView(queueBanner)
    }

    private fun updateQueueBanner() {
        if (!prefs.getBoolean("show_queue_countdown", true) || currentStatus != 2) {
            queueBanner.visibility = View.GONE
            return
        }
        val pending = allCases.filter { !it.isContrastAmpoule }
        if (pending.isEmpty()) {
            queueBanner.visibility = View.GONE
            return
        }
        val ct = pending.count { it.modality == "CT" }
        val mri = pending.count { it.modality == "MRI" }
        val cr = pending.count { it.modality == "CR" }
        val dexa = pending.count { isDexaCase(it) }
        val other = pending.count { isOtherCase(it) }

        val lrm = "\u200E"
        val parts = mutableListOf<String>()
        if (ct > 0) parts.add("${lrm}CT: $ct${lrm}")
        if (mri > 0) parts.add("${lrm}MRI: $mri${lrm}")
        if (cr > 0) parts.add("${lrm}CR: $cr${lrm}")
        if (dexa > 0) parts.add("${lrm}DEXA: $dexa${lrm}")
        if (other > 0) parts.add("أخرى: $other")

        queueBanner.textDirection = View.TEXT_DIRECTION_RTL
        queueBanner.text = "المتبقي: ${parts.joinToString("  •  ")}"
        queueBanner.visibility = View.VISIBLE
    }

    private fun buildProgressBar() {
        progressContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
        }
        progressLabel = TextView(this).apply {
            setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
            textSize = 10.5f
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(3) }
        }
        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = ColorStateList.valueOf(Color.parseColor(Palette.GREEN_TEXT))
            progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor(Palette.BORDER))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(4))
        }
        progressContainer.addView(progressLabel)
        progressContainer.addView(progressBar)
        mainPanel.addView(progressContainer)
    }

    private fun updateProgressUI() {
        val dateStr = selectedDateStr()
        val confirmed = prefs.getInt("count_confirmed_$dateStr", -1)
        val pending = prefs.getInt("count_pending_$dateStr", -1)
        if (confirmed >= 0 && pending >= 0 && (confirmed + pending) > 0) {
            val total = confirmed + pending
            val pct = (confirmed * 100) / total
            progressLabel.text = "إنجاز اليوم: تم تأكيد $confirmed من $total ($pct%)"
            progressBar.progress = pct
            progressContainer.visibility = View.VISIBLE
        } else {
            progressContainer.visibility = View.GONE
        }
    }

    private fun updateStatsChips() {
        statsRow.removeAllViews()
        val pinnedMap = getPinnedMap()
        val totalExams = allCases.size
        val totalPatients = allCases.map { it.patientId }.distinct().size
        val ctCount = allCases.count { it.modality == "CT" }
        val mriCount = allCases.count { it.modality == "MRI" }
        val crCount = allCases.count { it.modality == "CR" }
        val dexaCount = allCases.count { isDexaCase(it) }
        val otherCount = allCases.count { isOtherCase(it) }
        val contrastCount = allCases.count { it.isContrast }
        val emergencyCount = allCases.count { it.isEmergency }
        val pinnedCount = allCases.map { it.patientId }.distinct().count { pinnedMap.containsKey(it) }

        fun addChip(
            label: String, count: Int, isActive: Boolean, accentText: String,
            activeBg: String, activeBorder: String, onClick: (() -> Unit)?
        ) {
            val bg = if (isActive) activeBg else surfaceHex
            val stroke = if (isActive) activeBorder else Palette.BORDER
            val chip = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_LTR
                background = if (onClick != null) makeRipple(bg, stroke, 16f, 1) else roundedBg(bg, 16f, stroke, 1)
                setPadding(dp(9), dp(4), dp(9), dp(4))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(5) }
                if (onClick != null) {
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { onClick() }
                }
            }
            chip.addView(TextView(this).apply {
                text = label
                setTextColor(Color.parseColor(if (isActive) accentText else Palette.TEXT_SECONDARY))
                textSize = 11f
                typeface = if (isActive) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(4) }
            })
            chip.addView(TextView(this).apply {
                text = count.toString()
                setTextColor(Color.parseColor(accentText))
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
            })
            statsRow.addView(chip)
        }

        addChip("فحوصات", totalExams, currentModality == "ALL" && currentSpecialFilter == "NONE", Palette.TEXT_PRIMARY, Palette.BLUE_SOFT_BG, Palette.BLUE_SOFT_BORDER) {
            currentModality = "ALL"; currentSpecialFilter = "NONE"; updateSelectorLabels(); renderCases()
        }
        addChip("مرضى", totalPatients, false, Palette.TEXT_SECONDARY, surfaceHex, Palette.BORDER, null)
        addChip("CT", ctCount, currentModality == "CT", Palette.BLUE_TEXT, Palette.BLUE_SOFT_BG, Palette.BLUE_SOFT_BORDER) {
            currentModality = if (currentModality == "CT") "ALL" else "CT"; updateSelectorLabels(); renderCases()
        }
        addChip("MRI", mriCount, currentModality == "MRI", Palette.PURPLE_TEXT, Palette.PURPLE_SOFT_BG, Palette.PURPLE_SOFT_BORDER) {
            currentModality = if (currentModality == "MRI") "ALL" else "MRI"; updateSelectorLabels(); renderCases()
        }
        addChip("CR", crCount, currentModality == "CR", Palette.GREEN_TEXT, Palette.GREEN_SOFT_BG, "#2EA043") {
            currentModality = if (currentModality == "CR") "ALL" else "CR"; updateSelectorLabels(); renderCases()
        }
        if (dexaCount > 0 || currentModality == "DEXA") {
            addChip("DEXA", dexaCount, currentModality == "DEXA", Palette.TEAL_TEXT, Palette.TEAL_SOFT_BG, Palette.TEAL_SOFT_BORDER) {
                currentModality = if (currentModality == "DEXA") "ALL" else "DEXA"; updateSelectorLabels(); renderCases()
            }
        }
        if (otherCount > 0 || currentModality == "OTHER") {
            addChip("أخرى", otherCount, currentModality == "OTHER", Palette.TEXT_SECONDARY, Palette.SURFACE_ELEV, Palette.BORDER_LIGHT) {
                currentModality = if (currentModality == "OTHER") "ALL" else "OTHER"; updateSelectorLabels(); renderCases()
            }
        }
        addChip("صبغة", contrastCount, currentSpecialFilter == "CONTRAST", Palette.AMBER_TEXT, Palette.AMBER_SOFT_BG, Palette.AMBER_SOFT_BORDER) {
            currentSpecialFilter = if (currentSpecialFilter == "CONTRAST") "NONE" else "CONTRAST"; renderCases()
        }
        if (emergencyCount > 0 || currentSpecialFilter == "EMERGENCY") {
            addChip("طوارئ", emergencyCount, currentSpecialFilter == "EMERGENCY", Palette.RED_TEXT, Palette.RED_SOFT_BG, Palette.RED_SOFT_BORDER) {
                currentSpecialFilter = if (currentSpecialFilter == "EMERGENCY") "NONE" else "EMERGENCY"; renderCases()
            }
        }
        if (pinnedCount > 0 || currentSpecialFilter == "PINNED") {
            addChip("مثبتة", pinnedCount, currentSpecialFilter == "PINNED", Palette.AMBER_TEXT, Palette.PIN_BG, Palette.PIN_BORDER) {
                currentSpecialFilter = if (currentSpecialFilter == "PINNED") "NONE" else "PINNED"; renderCases()
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildCasesList() {
        swipeRefresh = SwipeRefreshLayout(this).apply {
            setColorSchemeColors(Color.parseColor(Palette.BLUE), Color.parseColor(Palette.GREEN_TEXT))
            setProgressBackgroundColorSchemeColor(Color.parseColor(Palette.SURFACE_ELEV))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            setOnRefreshListener {
                hideKeyboard()
                repo.clearCache()
                expandedNotes.clear()
                loadCases()
            }
        }
        val scrollView = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_MOVE) {
                    hideKeyboard()
                    searchBox.clearFocus()
                }
                false
            }
        }
        casesContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(2), 0, dp(16))
        }
        scrollView.addView(casesContainer)
        swipeRefresh.addView(scrollView)
        mainPanel.addView(swipeRefresh)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun buildWebOverlay() {
        webContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setBackgroundColor(Color.parseColor(bgHex))
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor(surfaceHex))
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        val primaryChip = makeChip("إغلاق", Palette.GREEN, null, "#FFFFFF", null, 12, 12f, 12, 0, 8f)
        webPrimaryBtn = primaryChip.root.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36))
            setOnClickListener {
                if (isExternalWebMode) {
                    webContainer.visibility = View.GONE
                    mainPanel.visibility = View.VISIBLE
                    if (returnToPacsHubOnWebBack) {
                        returnToPacsHubOnWebBack = false
                        showCustomPacsSearchSheet(lastPacsSearchId, lastPacsSearchName)
                    }
                } else {
                    val cookies = CookieManager.getInstance().getCookie("https://omega.alnafis.com").orEmpty()
                    if (cookies.isNotBlank()) saveCookieAndOpenCases(cookies)
                    else Toast.makeText(this@MainActivity, "سجّل دخول على الموقع الأول", Toast.LENGTH_SHORT).show()
                }
            }
        }
        webPrimaryBtnLabel = primaryChip.label

        webTitleText = TextView(this).apply {
            setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(8); marginEnd = dp(8)
            }
        }
        webReloadBtn = makeIconOnlyButton("refresh", Palette.TEXT_PRIMARY, Palette.SURFACE_ALT, Palette.BORDER, 36).apply {
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(6) }
            setOnClickListener { webView.reload() }
        }
        webExternalBtn = makeIconOnlyButton("external", Palette.BLUE_TEXT, Palette.SURFACE_ALT, Palette.BORDER, 36).apply {
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
            setOnClickListener {
                if (currentWebUrl.isNotBlank()) startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentWebUrl)))
            }
        }
        toolbar.addView(webPrimaryBtn)
        toolbar.addView(webTitleText)
        toolbar.addView(webReloadBtn)
        toolbar.addView(webExternalBtn)

        webView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            setBackgroundColor(Color.parseColor(bgHex))
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
            settings.loadsImagesAutomatically = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    if (!url.isNullOrBlank() && url != "about:blank") currentWebUrl = url
                    if (isExternalWebMode) {
                        if (url != null && url.contains("add_patient_radiation", ignoreCase = true)) {
                            injectNafisMobileStyles(view)
                        }
                        return
                    }
                    val cookies = CookieManager.getInstance().getCookie("https://omega.alnafis.com").orEmpty()
                    if (url != null && !url.contains("login", ignoreCase = true) && cookies.isNotBlank() && url.length > "https://omega.alnafis.com/".length) {
                        saveCookieAndOpenCases(cookies)
                    }
                }
                override fun onReceivedError(view: WebView?, request: android.webkit.WebResourceRequest?, error: android.webkit.WebResourceError?) {
                    if (request?.isForMainFrame == true) {
                        android.util.Log.w("MainActivity", "WebView load error: ${error?.description}")
                        Toast.makeText(this@MainActivity, "تعذّر تحميل الصفحة: ${error?.description ?: "خطأ في الاتصال"}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        webContainer.addView(toolbar)
        webContainer.addView(View(this).apply {
            setBackgroundColor(Color.parseColor(Palette.BORDER))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
        })
        webContainer.addView(webView)
        webContainer.addView(View(this).apply {
            setBackgroundColor(Color.parseColor(Palette.BORDER))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
        })
        val pacsBottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor(surfaceHex))
            setPadding(dp(8), dp(8), dp(8), dp(10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val bToday = makeChip("List اليوم", Palette.SURFACE_ELEV, Palette.BORDER_LIGHT, Palette.TEAL_TEXT, null, 12, 11f, 6, 7, 10f).apply {
            root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5) }
        }
        bToday.root.setOnClickListener {
            openInternalWeb("https://pacs.omegascaneg.com/viewer/#/list?studydate=today", "PACS — اليوم")
        }
        val bSwitch = makeChip("Viewer / List", Palette.SURFACE_ELEV, Palette.BORDER_LIGHT, Palette.BLUE_TEXT, null, 12, 11f, 6, 7, 10f).apply {
            root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f).apply { marginEnd = dp(5) }
        }
        bSwitch.root.setOnClickListener {
            val u = currentWebUrl
            if (u.contains("/viewer/#/viewer")) {
                webView.loadUrl(u.replace("/viewer/#/viewer", "/viewer/#/list"))
            } else if (u.contains("/viewer/#/list")) {
                webView.loadUrl(u.replace("/viewer/#/list", "/viewer/#/viewer"))
            } else {
                openInternalWeb("https://pacs.omegascaneg.com/viewer/#/list?studydate=today", "PACS — اليوم")
            }
        }
        val bShare = makeChip("شير PACS", Palette.GREEN, null, "#FFFFFF", null, 12, 11f, 6, 7, 10f).apply {
            root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5) }
        }
        bShare.root.setOnClickListener {
            val target = if (currentWebUrl.contains("pacs.omegascaneg.com")) currentWebUrl else "https://pacs.omegascaneg.com/viewer/#/list?studydate=today"
            runBackgroundPacsShare(target, "شير PACS")
        }
        val bHub = makeChip("بحث", Palette.BLUE_SOFT_BG, Palette.BLUE_SOFT_BORDER, Palette.BLUE_TEXT, null, 12, 11f, 6, 7, 10f).apply {
            root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f)
        }
        bHub.root.setOnClickListener { showKemSonicHubSheet() }
        pacsBottomBar.addView(bToday.root)
        pacsBottomBar.addView(bSwitch.root)
        pacsBottomBar.addView(bShare.root)
        pacsBottomBar.addView(bHub.root)
        webContainer.addView(pacsBottomBar)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShortcutIntent(intent)
        if (intent?.getBooleanExtra("open_login", false) == true) showLoginWebView()
    }

    override fun onResume() {
        super.onResume()
        updateLiveStatusHeader()
        if (prefs.getBoolean("session_expired", false)) sessionBanner.visibility = View.VISIBLE
        autoRefreshHandler.postDelayed(autoRefreshRunnable, 60_000L)
    }

    override fun onPause() {
        super.onPause()
        autoRefreshHandler.removeCallbacks(autoRefreshRunnable)
    }

    override fun onDestroy() {
        uiScope.cancel()
        super.onDestroy()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private fun dpF(v: Float): Float = v * resources.displayMetrics.density

    private fun roundedBg(fillHex: String, radiusDp: Float = 8f, strokeHex: String? = null, strokeWidthDp: Int = 1): GradientDrawable {
        val resolvedFill = if (isGlassTheme) {
            when (fillHex.uppercase()) {
                Palette.SURFACE_DARK.uppercase(), "#121926" -> "#14FFFFFF"
                Palette.SURFACE_ALT.uppercase(), "#172030" -> "#1AFFFFFF"
                Palette.SURFACE_ELEV.uppercase(), "#1D293B" -> "#24FFFFFF"
                Palette.BLUE.uppercase() -> accentSolidHex
                Palette.BLUE_SOFT_BG.uppercase() -> when (currentAccentKey) {
                    "GREEN" -> "#2E34D399"
                    "VIOLET" -> "#2EC4B5FD"
                    "AMBER" -> "#2EFBBF24"
                    "ROSE" -> "#2EFB7185"
                    else -> "#2E38BDF8"
                }
                Palette.GREEN_SOFT_BG.uppercase() -> "#2A34D399"
                Palette.TEAL_SOFT_BG.uppercase() -> "#2A2DD4BF"
                Palette.AMBER_SOFT_BG.uppercase() -> "#2AFBBF24"
                Palette.RED_SOFT_BG.uppercase() -> "#2AFB7185"
                Palette.PURPLE_SOFT_BG.uppercase() -> "#2AC4B5FD"
                else -> fillHex
            }
        } else {
            when (fillHex.uppercase()) {
                Palette.BLUE.uppercase() -> accentSolidHex
                Palette.BLUE_SOFT_BG.uppercase() -> accentSoftBgHex
                else -> fillHex
            }
        }
        val resolvedStroke = if (isGlassTheme && strokeHex != null) {
            when (strokeHex.uppercase()) {
                Palette.BORDER.uppercase(), Palette.BORDER_LIGHT.uppercase() -> "#2EFFFFFF"
                Palette.BLUE_SOFT_BORDER.uppercase() -> when (currentAccentKey) {
                    "GREEN" -> "#6634D399"
                    "VIOLET" -> "#66C4B5FD"
                    "AMBER" -> "#66FBBF24"
                    "ROSE" -> "#66FB7185"
                    else -> "#6638BDF8"
                }
                else -> strokeHex
            }
        } else if (strokeHex != null && strokeHex.uppercase() == Palette.BLUE_SOFT_BORDER.uppercase()) {
            accentSoftBorderHex
        } else {
            strokeHex
        }
        val baseRadius = if (isGlassTheme && radiusDp >= 8f) radiusDp + 4f else radiusDp
        val resolvedRadius = if (radiusDp > 0f) (baseRadius + currentCornerBonus).coerceAtLeast(2f) else 0f
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(resolvedRadius)
            setColor(Color.parseColor(resolvedFill))
            if (resolvedStroke != null && strokeWidthDp > 0) setStroke(dp(strokeWidthDp).coerceAtLeast(1), Color.parseColor(resolvedStroke))
        }
    }

    private fun makeRipple(fillHex: String, strokeHex: String? = null, radiusDp: Float = 8f, strokeWidthDp: Int = 1): RippleDrawable {
        return RippleDrawable(ColorStateList.valueOf(Color.parseColor("#33FFFFFF")), roundedBg(fillHex, radiusDp, strokeHex, strokeWidthDp), roundedBg("#FFFFFF", radiusDp))
    }

    private fun makeChip(
        text: String, bgHex: String, strokeHex: String? = null, textHex: String = Palette.TEXT_PRIMARY,
        iconKind: String? = null, iconSizeDp: Int = 13, textSizeSp: Float = 11.5f, padHDp: Int = 6, padVDp: Int = 6, radiusDp: Float = 8f
    ): ActionChip {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            background = makeRipple(bgHex, strokeHex, radiusDp, if (strokeHex != null) 1 else 0)
            setPadding(dp(padHDp), dp(padVDp), dp(padHDp), dp(padVDp))
        }
        val iconView = iconKind?.let { kind ->
            ImageView(this).apply {
                setImageDrawable(makeIcon(kind, textHex, iconSizeDp))
                layoutParams = LinearLayout.LayoutParams(dp(iconSizeDp), dp(iconSizeDp)).apply { marginEnd = dp(4) }
            }
        }
        val tv = TextView(this).apply {
            this.text = text
            setTextColor(Color.parseColor(textHex))
            textSize = textSizeSp
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
        }
        if (iconView != null) layout.addView(iconView)
        layout.addView(tv)
        return ActionChip(layout, tv, text, iconView)
    }

    private fun makeIconOnlyButton(iconKind: String, iconHex: String, bgHex: String, strokeHex: String?, sizeDp: Int): ImageView {
        val pad = ((sizeDp - 16) / 2).coerceAtLeast(6)
        return ImageView(this).apply {
            setImageDrawable(makeIcon(iconKind, iconHex, 16))
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(pad), dp(pad), dp(pad), dp(pad))
            isClickable = true
            isFocusable = true
            background = makeRipple(bgHex, strokeHex, 9f, if (strokeHex != null) 1 else 0)
            layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        }
    }

    private fun makeIcon(kind: String, colorHex: String, sizeDp: Int): Drawable {
        val px = dp(sizeDp).coerceAtLeast(16)
        val color = Color.parseColor(colorHex)
        return object : Drawable() {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color; style = Paint.Style.STROKE; strokeWidth = 2.0f
                strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
            }
            private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }
            override fun getIntrinsicWidth(): Int = px
            override fun getIntrinsicHeight(): Int = px
            override fun setAlpha(alpha: Int) { paint.alpha = alpha; fillPaint.alpha = alpha }
            override fun setColorFilter(cf: ColorFilter?) { paint.colorFilter = cf; fillPaint.colorFilter = cf }
            @Suppress("OVERRIDE_DEPRECATION")
            override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
            override fun draw(canvas: Canvas) {
                val b = bounds
                canvas.save()
                canvas.translate(b.left.toFloat(), b.top.toFloat())
                canvas.scale(b.width() / 24f, b.height() / 24f)
                when (kind) {
                    "gear" -> {
                        canvas.drawCircle(12f, 12f, 3.3f, paint); canvas.drawCircle(12f, 12f, 7.2f, paint)
                        for (i in 0 until 8) { canvas.save(); canvas.rotate(i * 45f, 12f, 12f); canvas.drawLine(12f, 2.2f, 12f, 4.8f, paint); canvas.restore() }
                    }
                    "compact" -> {
                        canvas.drawLine(4f, 6f, 20f, 6f, paint); canvas.drawLine(4f, 12f, 20f, 12f, paint); canvas.drawLine(4f, 18f, 20f, 18f, paint)
                    }
                    "pin" -> {
                        canvas.drawLine(8f, 4f, 16f, 4f, paint)
                        val p = Path().apply { moveTo(9f, 4f); lineTo(9f, 11f); lineTo(6f, 14.5f); lineTo(18f, 14.5f); lineTo(15f, 11f); lineTo(15f, 4f) }
                        canvas.drawPath(p, paint); canvas.drawLine(12f, 14.5f, 12f, 21f, paint)
                    }
                    "calendar" -> {
                        canvas.drawRoundRect(RectF(3f, 5f, 21f, 21f), 2.5f, 2.5f, paint); canvas.drawLine(3f, 10f, 21f, 10f, paint)
                        canvas.drawLine(8f, 2.5f, 8f, 6.5f, paint); canvas.drawLine(16f, 2.5f, 16f, 6.5f, paint)
                    }
                    "search" -> { canvas.drawCircle(10.5f, 10.5f, 6.5f, paint); canvas.drawLine(15.5f, 15.5f, 20.5f, 20.5f, paint) }
                    "close" -> { canvas.drawLine(6f, 6f, 18f, 18f, paint); canvas.drawLine(18f, 6f, 6f, 18f, paint) }
                    "chevron_down" -> canvas.drawPath(Path().apply { moveTo(6f, 9f); lineTo(12f, 15f); lineTo(18f, 9f) }, paint)
                    "chevron_right" -> canvas.drawPath(Path().apply { moveTo(9f, 6f); lineTo(15f, 12f); lineTo(9f, 18f) }, paint)
                    "chevron_left" -> canvas.drawPath(Path().apply { moveTo(15f, 6f); lineTo(9f, 12f); lineTo(15f, 18f) }, paint)
                    "link" -> {
                        canvas.drawRoundRect(RectF(2.5f, 8.5f, 11.5f, 15.5f), 3.5f, 3.5f, paint)
                        canvas.drawRoundRect(RectF(12.5f, 8.5f, 21.5f, 15.5f), 3.5f, 3.5f, paint); canvas.drawLine(8.5f, 12f, 15.5f, 12f, paint)
                    }
                    "chat" -> canvas.drawPath(Path().apply { moveTo(4f, 5f); lineTo(20f, 5f); lineTo(20f, 16f); lineTo(10f, 16f); lineTo(5f, 20f); lineTo(5f, 16f); lineTo(4f, 16f); close() }, paint)
                    "note" -> {
                        canvas.drawRoundRect(RectF(4f, 3f, 20f, 21f), 2.2f, 2.2f, paint)
                        canvas.drawLine(8f, 8f, 16f, 8f, paint); canvas.drawLine(8f, 12f, 16f, 12f, paint); canvas.drawLine(8f, 16f, 13f, 16f, paint)
                    }
                    "info" -> { canvas.drawCircle(12f, 12f, 9f, paint); canvas.drawCircle(12f, 7.8f, 1.1f, fillPaint); canvas.drawLine(12f, 11f, 12f, 16.5f, paint) }
                    "qr" -> {
                        canvas.drawRect(3.5f, 3.5f, 10f, 10f, paint); canvas.drawRect(14f, 3.5f, 20.5f, 10f, paint); canvas.drawRect(3.5f, 14f, 10f, 20.5f, paint)
                        canvas.drawRect(14f, 14f, 17f, 17f, fillPaint); canvas.drawRect(18f, 18f, 20.8f, 20.8f, fillPaint)
                    }
                    "edit" -> canvas.drawPath(Path().apply { moveTo(4f, 20f); lineTo(8f, 19f); lineTo(19f, 8f); lineTo(16f, 5f); lineTo(5f, 16f); close() }, paint)
                    "refresh" -> {
                        canvas.drawArc(RectF(4.5f, 4.5f, 19.5f, 19.5f), -60f, 285f, false, paint)
                        canvas.drawPath(Path().apply { moveTo(15.5f, 3.5f); lineTo(18f, 7.5f); lineTo(13.5f, 8.2f) }, paint)
                    }
                    "external" -> {
                        canvas.drawPath(Path().apply { moveTo(11f, 5f); lineTo(5f, 5f); lineTo(5f, 19f); lineTo(19f, 19f); lineTo(19f, 13f) }, paint)
                        canvas.drawLine(11f, 13f, 20f, 4f, paint); canvas.drawLine(15f, 4f, 20f, 4f, paint); canvas.drawLine(20f, 4f, 20f, 9f, paint)
                    }
                    "copy" -> {
                        canvas.drawRoundRect(RectF(8f, 8f, 19f, 19f), 2f, 2f, paint)
                        canvas.drawPath(Path().apply { moveTo(15f, 8f); lineTo(15f, 5f); lineTo(5f, 5f); lineTo(5f, 15f); lineTo(8f, 15f) }, paint)
                    }
                    "check" -> canvas.drawPath(Path().apply { moveTo(5f, 12.5f); lineTo(10f, 17.5f); lineTo(19.5f, 7f) }, paint)
                    "report" -> {
                        canvas.drawRoundRect(RectF(4f, 3f, 20f, 21f), 2f, 2f, paint)
                        canvas.drawLine(8f, 17f, 8f, 13f, paint); canvas.drawLine(12f, 17f, 12f, 9f, paint); canvas.drawLine(16f, 17f, 16f, 11f, paint)
                    }
                    "bell" -> {
                        canvas.drawPath(Path().apply { moveTo(6f, 17f); lineTo(18f, 17f); lineTo(16.5f, 14.5f); lineTo(16.5f, 10f); quadTo(16.5f, 5f, 12f, 5f); quadTo(7.5f, 5f, 7.5f, 10f); lineTo(7.5f, 14.5f); close() }, paint)
                        canvas.drawLine(10.5f, 20f, 13.5f, 20f, paint)
                    }
                    "pacs" -> {
                        canvas.drawRoundRect(RectF(3f, 4f, 21f, 17f), 2f, 2f, paint)
                        canvas.drawLine(9f, 20.5f, 15f, 20.5f, paint); canvas.drawLine(12f, 17f, 12f, 20.5f, paint); canvas.drawCircle(12f, 10.5f, 3.2f, paint)
                    }
                }
                canvas.restore()
            }
        }
    }

    private fun createBottomSheet(title: String, subtitle: String? = null): Pair<BottomSheetDialog, LinearLayout> {
        val dialog = BottomSheetDialog(this)
        val density = resources.displayMetrics.density
        val scroll = androidx.core.widget.NestedScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            isNestedScrollingEnabled = true
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                val r = (if (isGlassTheme) 24f else 18f) * density
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                setColor(Color.parseColor(if (isGlassTheme) "#E8070C16" else surfaceHex))
                if (isGlassTheme) {
                    setStroke(dp(1).coerceAtLeast(1), Color.parseColor("#38FFFFFF"))
                }
            }
            setPadding(dp(16), dp(10), dp(16), dp(18))
        }
        container.addView(View(this).apply {
            background = roundedBg("#3B4452", 3f)
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(4)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(10) }
        })
        container.addView(TextView(this).apply {
            text = title
            setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
            textSize = 15.5f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = if (subtitle.isNullOrBlank()) dp(10) else dp(3)
            }
        })
        if (!subtitle.isNullOrBlank()) {
            container.addView(TextView(this).apply {
                text = subtitle
                setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
                textSize = 12f
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
            })
        }
        scroll.addView(container)
        dialog.setContentView(scroll)
        dialog.setOnShowListener {
            dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.let { sheetView ->
                sheetView.setBackgroundColor(Color.TRANSPARENT)
                val behavior = com.google.android.material.bottomsheet.BottomSheetBehavior.from(sheetView)
                behavior.skipCollapsed = true
                behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
            }
        }
        return dialog to container
    }

    private fun makeSheetOptionRow(
        title: String, subtitle: String? = null, selected: Boolean = false,
        iconKind: String? = null, iconColor: String = Palette.TEXT_SECONDARY,
        trailingText: String? = null, trailingBg: String = Palette.SURFACE_ELEV, trailingColor: String = Palette.TEXT_SECONDARY,
        onClick: () -> Unit
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            background = makeRipple(if (selected) Palette.BLUE_SOFT_BG else Palette.SURFACE_ALT, if (selected) Palette.BLUE_SOFT_BORDER else Palette.BORDER, 14f, 1)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
            setOnClickListener { onClick() }
        }
        if (iconKind != null) {
            val resolvedIconColor = if (selected) Palette.BLUE_TEXT else iconColor
            val parsedIconColor = try { Color.parseColor(resolvedIconColor) } catch (_: Exception) { Color.parseColor(Palette.TEXT_SECONDARY) }
            val badgeBg = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                cornerRadius = dp(11).toFloat()
                setColor(Color.argb(34, Color.red(parsedIconColor), Color.green(parsedIconColor), Color.blue(parsedIconColor)))
            }
            val iconWrap = LinearLayout(this).apply {
                gravity = Gravity.CENTER
                background = badgeBg
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(12) }
                addView(ImageView(this@MainActivity).apply {
                    setImageDrawable(makeIcon(iconKind, resolvedIconColor, 18))
                    layoutParams = LinearLayout.LayoutParams(dp(18), dp(18))
                })
            }
            row.addView(iconWrap)
        }
        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        textCol.addView(TextView(this).apply {
            text = title
            setTextColor(Color.parseColor(if (selected) Palette.BLUE_TEXT else Palette.TEXT_PRIMARY))
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
        })
        if (!subtitle.isNullOrBlank()) {
            textCol.addView(TextView(this).apply {
                text = subtitle
                setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
                textSize = 11.5f
                setPadding(0, dp(2), 0, 0)
            })
        }
        row.addView(textCol)
        if (!trailingText.isNullOrBlank()) {
            row.addView(TextView(this).apply {
                text = trailingText
                setTextColor(Color.parseColor(trailingColor))
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                background = roundedBg(trailingBg, 14f)
                setPadding(dp(10), dp(4), dp(10), dp(4))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8) }
            })
        } else if (selected) {
            row.addView(ImageView(this).apply {
                setImageDrawable(makeIcon("check", Palette.BLUE_TEXT, 16))
                layoutParams = LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginStart = dp(8) }
            })
        }
        return row
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow((currentFocus ?: mainPanel).windowToken, 0)
    }

    private fun copyToClipboard(label: String, text: String) {
        (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(label, text))
    }

    private fun sendViaWhatsApp(msg: String) {
        val waIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, msg)
            setPackage("com.whatsapp")
        }
        try {
            startActivity(waIntent)
        } catch (_: Exception) {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, msg) }, "مشاركة"))
        }
    }

    private fun updateLiveStatusHeader() {
        val liveShift = prefs.getBoolean("live_shift_enabled", false)
        val notifOn = prefs.getBoolean("notifications_enabled", true)
        val mod = prefs.getString("notify_modality", "ALL") ?: "ALL"
        when {
            liveShift -> {
                liveStatusDot.background = roundedBg(Palette.GREEN_TEXT, 5f)
                liveStatusBadge.text = "شيفت مباشر كل دقيقة • $mod"
                liveStatusBadge.setTextColor(Color.parseColor(Palette.GREEN_TEXT))
            }
            notifOn -> {
                liveStatusDot.background = roundedBg(Palette.BLUE_TEXT, 5f)
                liveStatusBadge.text = "متابعة خلفية كل 15 د • $mod"
                liveStatusBadge.setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
            }
            else -> {
                liveStatusDot.background = roundedBg(Palette.TEXT_MUTED, 5f)
                liveStatusBadge.text = "التنبيهات مكتومة"
                liveStatusBadge.setTextColor(Color.parseColor(Palette.TEXT_MUTED))
            }
        }
    }

    private fun markSessionExpired() {
        prefs.edit().putBoolean("session_expired", true).apply()
        sessionBanner.visibility = View.VISIBLE
        Toast.makeText(this, "انتهت جلسة النفيس — اضغط لإعادة الدخول", Toast.LENGTH_LONG).show()
    }

    private fun clearSessionExpired() {
        if (prefs.getBoolean("session_expired", false)) prefs.edit().putBoolean("session_expired", false).apply()
        sessionBanner.visibility = View.GONE
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NotificationHelper.SESSION_NOTIF_ID)
    }

    private fun selectedDateStr(): String = SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH).format(selectedCal.time)

    private fun updateDateUI() {
        val selectedStr = selectedDateStr()
        val todayCal = Calendar.getInstance()
        val todayStr = SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH).format(todayCal.time)
        todayCal.add(Calendar.DAY_OF_YEAR, -1)
        val yesterdayStr = SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH).format(todayCal.time)
        dayLabelText.text = when (selectedStr) {
            todayStr -> "اليوم"
            yesterdayStr -> "أمس"
            else -> SimpleDateFormat("EEEE", Locale("ar")).format(selectedCal.time)
        }
        dateDigitsText.text = selectedStr
        todayJumpBtn.visibility = if (selectedStr == todayStr) View.GONE else View.VISIBLE
        updateProgressUI()
    }

    private fun updateSelectorLabels() {
        statusSelectorLabel.text = when (currentStatus) { 2 -> "غير مؤكدة"; 1 -> "مؤكدة"; else -> "الكل" }
        modalitySelectorLabel.text = when (currentModality) {
            "CT" -> "CT"
            "MRI" -> "MRI"
            "CR" -> "CR"
            "DEXA" -> "DEXA (هشاشة)"
            "OTHER" -> "أخرى"
            else -> "كل الأجهزة"
        }
    }

    private fun openDatePicker() {
        DatePickerDialog(this, { _, y, m, d ->
            selectedCal.set(y, m, d); updateDateUI(); loadCases()
        }, selectedCal.get(Calendar.YEAR), selectedCal.get(Calendar.MONTH), selectedCal.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun showStatusPickerSheet() {
        val (dialog, container) = createBottomSheet("تصفية حسب حالة الفحص")
        listOf(
            Triple(2, "جديدة (غير مؤكدة)", "الطلبات التي لم يتم تأكيدها بعد"),
            Triple(1, "مؤكدة", "الحالات التي تم تنفيذها وتأكيدها"),
            Triple(0, "الكل", "عرض المؤكدة وغير المؤكدة معًا")
        ).forEach { (code, title, desc) ->
            container.addView(makeSheetOptionRow(title, desc, currentStatus == code) {
                dialog.dismiss()
                if (currentStatus != code) { currentStatus = code; updateSelectorLabels(); loadCases() }
            })
        }
        dialog.show()
    }

    private fun showModalityPickerSheet() {
        val (dialog, container) = createBottomSheet("تصفية حسب الجهاز")
        val dexaCount = allCases.count { isDexaCase(it) }
        val otherCount = allCases.count { isOtherCase(it) }
        listOf(
            Triple("ALL", "كل الأجهزة", allCases.size),
            Triple("CT", "CT — الأشعة المقطعية", allCases.count { it.modality == "CT" }),
            Triple("MRI", "MRI — الرنين المغناطيسي", allCases.count { it.modality == "MRI" }),
            Triple("CR", "CR — الأشعة العادية", allCases.count { it.modality == "CR" }),
            Triple("DEXA", "DEXA — هشاشة العظام", dexaCount),
            Triple("OTHER", "أخرى — فحوصات متنوعة", otherCount)
        ).forEach { (key, title, count) ->
            container.addView(makeSheetOptionRow(
                title = title, selected = currentModality == key, trailingText = "$count فحص",
                trailingBg = if (currentModality == key) Palette.BLUE else Palette.SURFACE_ELEV,
                trailingColor = if (currentModality == key) "#FFFFFF" else Palette.TEXT_SECONDARY
            ) {
                dialog.dismiss(); currentModality = key; updateSelectorLabels(); renderCases()
            })
        }
        dialog.show()
    }

    private fun showSettingsSheet() {
        val liveShift = prefs.getBoolean("live_shift_enabled", false)
        val notifEnabled = prefs.getBoolean("notifications_enabled", true)
        val notifyModality = prefs.getString("notify_modality", "ALL") ?: "ALL"
        val internalPacs = prefs.getBoolean("internal_pacs", true)
        val amoledMode = prefs.getBoolean("amoled_mode", false)
        val waTemplate = prefs.getString("wa_template", "MEDICAL") ?: "MEDICAL"

        val (dialog, container) = createBottomSheet("إعدادات التطبيق والشيفت")

        container.addView(makeSheetOptionRow(
            "حاسبة البونص والسجل الشهري", "حساب بونص اليوم، قواعد الأجهزة، الحالات الخاصة، وسجل الشهر", iconKind = "report",
            iconColor = Palette.GREEN_TEXT, trailingText = "فتح", trailingBg = Palette.GREEN_SOFT_BG, trailingColor = Palette.GREEN_TEXT
        ) {
            dialog.dismiss()
            BonusManager.showBonusSheet(
                ctx = this, prefs = prefs, cases = allCases, dateStr = selectedDateStr(),
                onSendWhatsApp = { msg -> sendViaWhatsApp(msg) },
                onCopy = { txt -> copyToClipboard("BonusReport", txt) }
            )
        })

        container.addView(makeSheetOptionRow(
            "أدوات القائمة والترتيب", "العدّاد الزمني، شريط المتبقي، ترتيب الحالات، وتثبيت الدبابيس", iconKind = "compact",
            iconColor = Palette.TEAL_TEXT, trailingText = "ضبط", trailingBg = Palette.TEAL_SOFT_BG, trailingColor = Palette.TEAL_TEXT
        ) {
            dialog.dismiss()
            showListPreferencesSheet()
        })

        container.addView(makeSheetOptionRow(
            "فاحص نواقص اللينكات والشكوى", "مراجعة الحالات المؤكدة لاكتشاف أي لينك PACS أو شكوى ناقصة", iconKind = "info",
            iconColor = Palette.RED_TEXT, trailingText = "فحص", trailingBg = Palette.RED_SOFT_BG, trailingColor = Palette.RED_TEXT
        ) { dialog.dismiss(); showMissingAuditSheet() })

        container.addView(makeSheetOptionRow(
            "حالة السيرفرات (Server Status)", "اختبار سرعة استجابة النفيس والـ PACS", iconKind = "refresh",
            iconColor = Palette.BLUE_TEXT, trailingText = "فحص"
        ) { dialog.dismiss(); ProTools.showServerStatusSheet(this, uiScope) })

        val curVer = try { packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0" } catch (_: Exception) { "1.0" }
        container.addView(makeSheetOptionRow(
            "فحص تحديثات التطبيق", "الإصدار الحالي: v$curVer • يفحص GitHub Releases", iconKind = "refresh",
            iconColor = Palette.GREEN_TEXT, trailingText = "تحديث"
        ) {
            dialog.dismiss()
            uiScope.launch {
                val release = UpdateChecker.fetchLatestRelease()
                if (release == null) {
                    Toast.makeText(this@MainActivity, "تعذّر الوصول إلى GitHub Releases أو لا توجد إصدارات بعد", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                if (UpdateChecker.isNewerVersion(curVer, release.versionTag)) {
                    UpdateChecker.showUpdateDialog(this@MainActivity, release)
                } else {
                    Toast.makeText(this@MainActivity, "أنت على أحدث إصدار (v$curVer)", Toast.LENGTH_SHORT).show()
                }
            }
        })

        container.addView(makeSheetOptionRow(
            "رسوم بيانية — الأجهزة وأيام الذروة", "نسبة كل جهاز وأكتر أيام الأسبوع زحمة", iconKind = "report",
            iconColor = Palette.PURPLE_TEXT, trailingText = "عرض"
        ) { dialog.dismiss(); ProTools.showAnalyticsChartsSheet(this, prefs, allCases, repo) })

        container.addView(makeSheetOptionRow(
            "تخصيص أزرار الكارت", "إخفاء أو إظهار (شير / واتساب / QR / شكوى / تفاصيل / نفيس)", iconKind = "edit",
            iconColor = Palette.AMBER_TEXT, trailingText = "تعديل"
        ) { dialog.dismiss(); showCustomizeCardButtonsSheet() })

        container.addView(makeSheetOptionRow(
            "وضع الشيفت المباشر", "فحص الحالات الجديدة كل دقيقة", iconKind = "refresh",
            iconColor = if (liveShift) Palette.GREEN_TEXT else Palette.TEXT_SECONDARY,
            trailingText = if (liveShift) "شغال" else "متوقف",
            trailingBg = if (liveShift) Palette.GREEN_SOFT_BG else Palette.SURFACE_ELEV,
            trailingColor = if (liveShift) Palette.GREEN_TEXT else Palette.TEXT_SECONDARY
        ) { toggleLiveShift(!liveShift); dialog.dismiss() })

        val schedEnabled = prefs.getBoolean("shift_schedule_enabled", false)
        val sStart = prefs.getInt("shift_start_hour", 8)
        val sEnd = prefs.getInt("shift_end_hour", 20)
        container.addView(makeSheetOptionRow(
            "جدولة مواعيد الشيفت", "عدم إزعاج تلقائي خارج مواعيد شيفتك", iconKind = "calendar",
            iconColor = if (schedEnabled) Palette.TEAL_TEXT else Palette.TEXT_SECONDARY,
            trailingText = if (schedEnabled) "$sStart:00 - $sEnd:00" else "متوقف",
            trailingBg = if (schedEnabled) Palette.TEAL_SOFT_BG else Palette.SURFACE_ELEV,
            trailingColor = if (schedEnabled) Palette.TEAL_TEXT else Palette.TEXT_SECONDARY
        ) {
            dialog.dismiss()
            showShiftScheduleSheet()
        })

        container.addView(makeSheetOptionRow(
            "التنبيهات في الخلفية", "إيقاف أو تشغيل إشعارات الحالات الجديدة", iconKind = "bell",
            iconColor = if (notifEnabled) Palette.BLUE_TEXT else Palette.TEXT_MUTED,
            trailingText = if (notifEnabled) "مفعّلة" else "مكتومة",
            trailingBg = if (notifEnabled) Palette.BLUE_SOFT_BG else Palette.SURFACE_ELEV,
            trailingColor = if (notifEnabled) Palette.BLUE_TEXT else Palette.TEXT_MUTED
        ) {
            val newVal = !notifEnabled
            prefs.edit().putBoolean("notifications_enabled", newVal).apply()
            updateLiveStatusHeader()
            Toast.makeText(this, if (newVal) "تم تفعيل التنبيهات" else "تم كتم التنبيهات", Toast.LENGTH_SHORT).show()
            dialog.dismiss()
        })

        val modRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        }
        listOf("ALL" to "الكل", "CT" to "CT", "MRI" to "MRI", "CR" to "CR").forEachIndexed { idx, (key, lbl) ->
            val active = notifyModality == key
            modRow.addView(makeChip(lbl, if (active) Palette.BLUE else Palette.SURFACE_ALT, if (active) Palette.BLUE else Palette.BORDER, if (active) "#FFFFFF" else Palette.TEXT_SECONDARY, null, 12, 11.5f, 4, 7, 8f).root.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (idx < 3) marginEnd = dp(5) }
                setOnClickListener {
                    prefs.edit().putString("notify_modality", key).apply()
                    updateLiveStatusHeader()
                    Toast.makeText(this@MainActivity, "تنبيهات: $lbl", Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                }
            })
        }
        container.addView(modRow)

        container.addView(makeSheetOptionRow(
            "تسليم واستلام الشيفت (Handover)", "إرسال الحالات المثبتة بأسبابها واتساب لزميلك", iconKind = "pin",
            iconColor = Palette.AMBER_TEXT, trailingText = "إرسال", trailingBg = Palette.AMBER_SOFT_BG, trailingColor = Palette.AMBER_TEXT
        ) { dialog.dismiss(); sendShiftHandover() })

        container.addView(makeSheetOptionRow(
            "تقرير الشيفت", "إجمالي الفحوصات والمرضى وتفصيل كل جهاز", iconKind = "report",
            iconColor = Palette.TEAL_TEXT, trailingText = "عرض", trailingBg = Palette.TEAL_SOFT_BG, trailingColor = Palette.TEAL_TEXT
        ) { dialog.dismiss(); showShiftReportSheet() })

        container.addView(makeSheetOptionRow(
            "قوالب وتخصيص واتساب", "طبي كامل / للمريض / مختصر / مخصص + التذييل", iconKind = "chat",
            iconColor = Palette.TEAL_TEXT,
            trailingText = when (waTemplate) { "PATIENT" -> "للمريض"; "SHORT" -> "مختصر"; "CUSTOM" -> "مخصص"; else -> "طبي كامل" }
        ) { dialog.dismiss(); showWhatsAppTemplateSheet() })

        container.addView(makeSheetOptionRow(
            "طريقة فتح PACS", "في المتصفح (Chrome) أو داخل التطبيق", iconKind = "pacs",
            iconColor = Palette.BLUE_TEXT, trailingText = if (internalPacs) "داخلي" else "Chrome"
        ) {
            prefs.edit().putBoolean("internal_pacs", !internalPacs).apply()
            dialog.dismiss()
        })

        container.addView(makeSheetOptionRow(
            "واجهة Kem Sonic الكاملة (PACS Hub)", "بحث بالاسم/الكود، شير رابط الفحص، فحوصات اليوم والأجهزة", iconKind = "pacs",
            iconColor = Palette.TEAL_TEXT, trailingText = "فتح",
            trailingBg = Palette.TEAL_SOFT_BG, trailingColor = Palette.TEAL_TEXT
        ) {
            dialog.dismiss()
            showKemSonicHubSheet()
        })

        container.addView(makeSheetOptionRow(
            "ثيم ومظهر التطبيق", "اختر من بين 10 ثيمات + شكل حواف الكروت", iconKind = "gear",
            iconColor = Palette.PURPLE_TEXT,
            trailingText = currentThemeLabel,
            trailingBg = Palette.PURPLE_SOFT_BG,
            trailingColor = Palette.PURPLE_TEXT
        ) {
            dialog.dismiss()
            showThemePickerSheet()
        })

        val curWidgetStyle = prefs.getString("widget_style", "GLASS") ?: "GLASS"
        val curWidgetLabel = when (curWidgetStyle) {
            "AMOLED" -> "AMOLED"
            "EMERALD" -> "زمردي"
            "OCEAN" -> "محيطي"
            "VIOLET" -> "بنفسجي"
            "SOLID" -> "داكن"
            else -> "Glass"
        }
        container.addView(makeSheetOptionRow(
            "شكل ولون الويدجت (Glass / ألوان)", "تحكم في شفافية ولون الويدجت على الشاشة الرئيسية", iconKind = "pacs",
            iconColor = Palette.TEAL_TEXT,
            trailingText = curWidgetLabel,
            trailingBg = Palette.TEAL_SOFT_BG,
            trailingColor = Palette.TEAL_TEXT
        ) {
            dialog.dismiss()
            showWidgetStyleSheet()
        })

        val gemKeysCount = GeminiAnalyzer.parseKeys(prefs.getString("gemini_api_key", "").orEmpty()).size
        val hasBackupKey = prefs.getString("ai_backup_key", "").orEmpty().isNotBlank()
        val aiBadge = when {
            gemKeysCount > 0 && hasBackupKey -> "$gemKeysCount+1"
            gemKeysCount > 0 -> "$gemKeysCount مفتاح"
            hasBackupKey -> "احتياطي"
            else -> "إضافة"
        }
        container.addView(makeSheetOptionRow(
            "مفاتيح الذكاء الاصطناعي (AI Keys)",
            "مفاتيح Gemini المتعددة + OpenRouter / Groq / OpenAI + اختبار الاتصال",
            iconKind = "gear",
            iconColor = Palette.PURPLE_TEXT,
            trailingText = aiBadge,
            trailingBg = Palette.PURPLE_SOFT_BG,
            trailingColor = Palette.PURPLE_TEXT
        ) {
            dialog.dismiss()
            showAiKeysSettingsSheet()
        })

        container.addView(makeSheetOptionRow(
            "نسخ احتياطي واستعادة (Backup)", "حفظ أو استرجاع الدبابيس والإعدادات والقوالب والبونص", iconKind = "copy",
            iconColor = Palette.BLUE_TEXT, trailingText = "فتح"
        ) { dialog.dismiss(); showBackupRestoreSheet() })

        dialog.show()
    }

    private fun showAiKeysSettingsSheet(onSaved: (() -> Unit)? = null) {
        val page = android.app.Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar).apply {
            window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.parseColor(bgHex)))
            window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor(bgHex))
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        // Top Header Bar
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor(surfaceHex))
            setPadding(dp(12), dp(14), dp(12), dp(12))
        }
        val backChip = makeChip("رجوع", Palette.SURFACE_ELEV, Palette.BORDER, Palette.TEXT_PRIMARY, null, 12, 12f, 10, 6, 8f)
        val titleTv = TextView(this).apply {
            text = "مفاتيح الذكاء الاصطناعي 🔑"
            setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
            textSize = 15.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(8); marginEnd = dp(8)
            }
        }
        val topSaveChip = makeChip("حفظ", "#10B981", null, "#FFFFFF", null, 12, 12f, 12, 6, 8f)
        topBar.addView(backChip.root)
        topBar.addView(titleTv)
        topBar.addView(topSaveChip.root)
        root.addView(topBar)
        root.addView(View(this).apply {
            setBackgroundColor(Color.parseColor(Palette.BORDER))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
        })

        val scroll = android.widget.ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            isFillViewport = true
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(24))
        }
        scroll.addView(body)
        root.addView(scroll)

        body.addView(TextView(this).apply {
            text = "أضف كل مفتاح في خانة مستقلة. عند ضغط أو انتهاء حصة أي مفتاح، ينتقل التطبيق تلقائياً للمفتاح التالي."
            setTextColor(Color.parseColor(Palette.TEXT_MUTED))
            textSize = 12f
            setPadding(0, 0, 0, dp(12))
        })

        var conciseMode = prefs.getBoolean("ai_concise_mode", false)
        val conciseCard = makeSheetOptionRow(
            "إجابات مختصرة (توفير الرصيد)",
            "عند التفعيل: إجابة قصيرة وسريعة توفر نحو 65% من الرصيد. عند الإغلاق: شرح مفصّل كامل.",
            iconKind = "gear",
            iconColor = Palette.TEAL_TEXT,
            trailingText = if (conciseMode) "مفعّل" else "مغلق",
            trailingBg = if (conciseMode) Palette.TEAL_SOFT_BG else Palette.SURFACE_ELEV,
            trailingColor = if (conciseMode) Palette.TEAL_TEXT else Palette.TEXT_SECONDARY
        ) {}
        body.addView(conciseCard.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(14)
            }
            setOnClickListener {
                conciseMode = !conciseMode
                prefs.edit().putBoolean("ai_concise_mode", conciseMode).apply()
                Toast.makeText(
                    this@MainActivity,
                    if (conciseMode) "تم تفعيل الإجابات المختصرة (توفير الرصيد)" else "تم الرجوع للشرح المفصّل الكامل",
                    Toast.LENGTH_SHORT
                ).show()
                page.dismiss()
                showAiKeysSettingsSheet(onSaved)
            }
        })

        val geminiInputs = mutableListOf<String>()
        geminiInputs.addAll(GeminiAnalyzer.parseKeys(prefs.getString("gemini_api_key", "").orEmpty()))
        if (geminiInputs.isEmpty()) geminiInputs.add("")

        val oldProv = prefs.getString("ai_backup_provider", "OPENROUTER").orEmpty().ifBlank { "OPENROUTER" }
        val oldKey = prefs.getString("ai_backup_key", "").orEmpty()
        fun loadProvKeys(prov: String, prefKey: String): MutableList<String> {
            val saved = GeminiAnalyzer.parseKeys(prefs.getString(prefKey, "").orEmpty()).toMutableList()
            if (saved.isEmpty() && oldProv == prov && oldKey.isNotBlank()) {
                saved.addAll(GeminiAnalyzer.parseKeys(oldKey))
            }
            if (saved.isEmpty()) saved.add("")
            return saved
        }
        val backupMaps = mutableMapOf(
            "OPENROUTER" to loadProvKeys("OPENROUTER", "ai_openrouter_keys"),
            "GROQ" to loadProvKeys("GROQ", "ai_groq_keys"),
            "OPENAI" to loadProvKeys("OPENAI", "ai_openai_keys")
        )

        var selectedProvider = oldProv

        val geminiEditRefs = mutableListOf<EditText>()
        val backupEditRefs = mutableListOf<EditText>()

        fun syncCurrentValues() {
            geminiInputs.clear()
            geminiEditRefs.forEach { geminiInputs.add(it.text.toString().trim()) }
            val curList = backupMaps[selectedProvider] ?: mutableListOf()
            curList.clear()
            backupEditRefs.forEach { curList.add(it.text.toString().trim()) }
            backupMaps[selectedProvider] = curList
        }

        // Section 1: Gemini Keys
        body.addView(TextView(this).apply {
            text = "مفاتيح Gemini API"
            setTextColor(Color.parseColor("#34D399"))
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(8))
        })
        val geminiListContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(geminiListContainer)

        val addGeminiBtn = makeChip("+ إضافة مفتاح Gemini جديد", Palette.SURFACE_ELEV, Palette.BORDER_LIGHT, "#34D399", null, 12, 12f, 10, 9, 10f).apply {
            root.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4); bottomMargin = dp(18)
            }
        }
        body.addView(addGeminiBtn.root)

        // Section 2: Backup AI Provider
        body.addView(TextView(this).apply {
            text = "مزوّد AI احتياطي (يعمل تلقائياً عند فشل Gemini)"
            setTextColor(Color.parseColor("#C4B5FD"))
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(8))
        })

        val provRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }
        val provChips = mutableMapOf<String, ActionChip>()
        fun refreshProvChips() {
            provChips.forEach { (id, chip) ->
                val active = id == selectedProvider
                chip.root.background = roundedBg(if (active) "#7C3AED" else Palette.SURFACE_ELEV, 8f, if (active) null else Palette.BORDER_LIGHT, 1)
                chip.label.setTextColor(Color.parseColor(if (active) "#FFFFFF" else Palette.TEXT_SECONDARY))
            }
        }
        var onProviderChanged: (() -> Unit)? = null
        listOf("OPENROUTER" to "OpenRouter", "GROQ" to "Groq", "OPENAI" to "OpenAI").forEachIndexed { i, (id, label) ->
            val ch = makeChip(label, Palette.SURFACE_ELEV, Palette.BORDER_LIGHT, Palette.TEXT_SECONDARY, null, 11, 11.5f, 8, 7, 8f)
            provChips[id] = ch
            provRow.addView(ch.root.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (i < 2) marginEnd = dp(6)
                }
                setOnClickListener {
                    syncCurrentValues()
                    selectedProvider = id
                    refreshProvChips()
                    onProviderChanged?.invoke()
                }
            })
        }
        refreshProvChips()
        body.addView(provRow)

        val backupListContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(backupListContainer)

        val addBackupBtn = makeChip("+ إضافة مفتاح احتياطي جديد", Palette.SURFACE_ELEV, Palette.BORDER_LIGHT, "#C4B5FD", null, 12, 12f, 10, 9, 10f).apply {
            root.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4); bottomMargin = dp(16)
            }
        }
        body.addView(addBackupBtn.root)

        val globalResultTv = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
            visibility = View.GONE
            background = roundedBg(Palette.SURFACE_ALT, 10f, Palette.BORDER, 1)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        }
        body.addView(globalResultTv)

        fun buildKeyCard(
            badgeText: String,
            badgeColor: String,
            initialVal: String,
            hintText: String,
            isGemini: Boolean,
            index: Int,
            editRefs: MutableList<EditText>,
            rerender: () -> Unit
        ): LinearLayout {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBg(Palette.SURFACE_ALT, 12f, Palette.BORDER_LIGHT, 1)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(10)
                }
            }
            val header = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(6)
                }
            }
            val badge = TextView(this).apply {
                text = badgeText
                setTextColor(Color.parseColor(badgeColor))
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val testOneChip = makeChip("اختبار", Palette.SURFACE_ELEV, Palette.BORDER_LIGHT, Palette.TEXT_PRIMARY, null, 11, 11f, 10, 4, 7f)
            val delChip = makeChip("حذف", "#3B1820", "#7F1D1D", Palette.RED_TEXT, null, 11, 11f, 10, 4, 7f)
            header.addView(badge)
            header.addView(testOneChip.root.apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(6)
                }
            })
            header.addView(delChip.root)
            card.addView(header)

            val et = EditText(this).apply {
                setText(initialVal)
                hint = hintText
                setSingleLine(true)
                setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
                setHintTextColor(Color.parseColor(Palette.TEXT_MUTED))
                textSize = 12.5f
                setPadding(dp(10), dp(9), dp(10), dp(9))
                background = roundedBg(bgHex, 8f, Palette.BORDER, 1)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            editRefs.add(et)
            card.addView(et)

            val statusLine = TextView(this).apply {
                textSize = 11.5f
                visibility = View.GONE
                setPadding(0, dp(6), 0, 0)
            }
            card.addView(statusLine)

            testOneChip.root.setOnClickListener {
                val k = et.text.toString().trim()
                statusLine.visibility = View.VISIBLE
                statusLine.text = "جارِ الاختبار..."
                statusLine.setTextColor(Color.parseColor("#C4B5FD"))
                uiScope.launch {
                    val (ok, msg) = if (isGemini) {
                        GeminiAnalyzer.testApiKeys(k, selectedProvider, "")
                    } else {
                        GeminiAnalyzer.testApiKeys("", selectedProvider, k)
                    }
                    statusLine.text = msg
                    statusLine.setTextColor(Color.parseColor(if (ok) "#34D399" else Palette.RED_TEXT))
                }
            }
            delChip.root.setOnClickListener {
                syncCurrentValues()
                if (isGemini) {
                    if (geminiInputs.size > 1) geminiInputs.removeAt(index) else geminiInputs[0] = ""
                } else {
                    val cur = backupMaps.getOrPut(selectedProvider) { mutableListOf("") }
                    if (cur.size > 1) cur.removeAt(index) else cur[0] = ""
                }
                rerender()
            }
            return card
        }

        fun renderBackupKeys() {
            backupListContainer.removeAllViews()
            backupEditRefs.clear()
            val cur = backupMaps.getOrPut(selectedProvider) { mutableListOf("") }
            if (cur.isEmpty()) cur.add("")
            cur.forEachIndexed { idx, value ->
                backupListContainer.addView(
                    buildKeyCard(
                        badgeText = "$selectedProvider #${idx + 1}",
                        badgeColor = "#C4B5FD",
                        initialVal = value,
                        hintText = "sk-or-... أو gsk_... أو sk-...",
                        isGemini = false,
                        index = idx,
                        editRefs = backupEditRefs,
                        rerender = { renderBackupKeys() }
                    )
                )
            }
        }

        fun renderGeminiKeys() {
            geminiListContainer.removeAllViews()
            geminiEditRefs.clear()
            geminiInputs.forEachIndexed { idx, value ->
                geminiListContainer.addView(
                    buildKeyCard(
                        badgeText = "Gemini #${idx + 1}",
                        badgeColor = "#34D399",
                        initialVal = value,
                        hintText = "AIzaSy...",
                        isGemini = true,
                        index = idx,
                        editRefs = geminiEditRefs,
                        rerender = { renderGeminiKeys() }
                    )
                )
            }
        }

        renderGeminiKeys()
        renderBackupKeys()
        onProviderChanged = { renderBackupKeys() }

        addGeminiBtn.root.setOnClickListener {
            syncCurrentValues()
            geminiInputs.add("")
            renderGeminiKeys()
        }
        addBackupBtn.root.setOnClickListener {
            syncCurrentValues()
            backupMaps.getOrPut(selectedProvider) { mutableListOf() }.add("")
            renderBackupKeys()
        }

        // Bottom Bar
        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor(surfaceHex))
            setPadding(dp(12), dp(10), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val testAllChip = makeChip("اختبار الكل", "#7C3AED", null, "#FFFFFF", null, 12, 13f, 10, 10, 10f).apply {
            root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }
        }
        val saveAllChip = makeChip(if (onSaved != null) "حفظ وتحليل" else "حفظ الكل", "#10B981", null, "#FFFFFF", null, 12, 13f, 10, 10, 10f).apply {
            root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f)
        }
        bottomBar.addView(testAllChip.root)
        bottomBar.addView(saveAllChip.root)
        root.addView(View(this).apply {
            setBackgroundColor(Color.parseColor(Palette.BORDER))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
        })
        root.addView(bottomBar)

        fun doSave() {
            syncCurrentValues()
            val gk = geminiInputs.filter { it.isNotBlank() }.joinToString("\n")
            val orK = backupMaps["OPENROUTER"].orEmpty().filter { it.isNotBlank() }.joinToString("\n")
            val gqK = backupMaps["GROQ"].orEmpty().filter { it.isNotBlank() }.joinToString("\n")
            val oaK = backupMaps["OPENAI"].orEmpty().filter { it.isNotBlank() }.joinToString("\n")
            val activeBk = backupMaps[selectedProvider].orEmpty().filter { it.isNotBlank() }.joinToString("\n")
            prefs.edit()
                .putString("gemini_api_key", gk)
                .putString("ai_openrouter_keys", orK)
                .putString("ai_groq_keys", gqK)
                .putString("ai_openai_keys", oaK)
                .putString("ai_backup_provider", selectedProvider)
                .putString("ai_backup_key", activeBk)
                .apply()
            Toast.makeText(this, "تم حفظ مفاتيح AI بنجاح", Toast.LENGTH_SHORT).show()
            page.dismiss()
            if (gk.isNotEmpty() || orK.isNotEmpty() || gqK.isNotEmpty() || oaK.isNotEmpty()) onSaved?.invoke()
        }

        backChip.root.setOnClickListener { page.dismiss() }
        topSaveChip.root.setOnClickListener { doSave() }
        saveAllChip.root.setOnClickListener { doSave() }
        testAllChip.root.setOnClickListener {
            syncCurrentValues()
            val gk = geminiInputs.filter { it.isNotBlank() }.joinToString("\n")
            val bk = backupMaps[selectedProvider].orEmpty().filter { it.isNotBlank() }.joinToString("\n")
            globalResultTv.visibility = View.VISIBLE
            globalResultTv.text = "جارِ اختبار جميع المفاتيح..."
            globalResultTv.setTextColor(Color.parseColor("#C4B5FD"))
            uiScope.launch {
                val (ok, msg) = GeminiAnalyzer.testApiKeys(gk, selectedProvider, bk)
                globalResultTv.text = msg
                globalResultTv.setTextColor(Color.parseColor(if (ok) "#34D399" else Palette.RED_TEXT))
                scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
            }
        }

        page.setContentView(root)
        page.show()
    }

    private fun showThemePickerSheet() {
        val (dialog, container) = createBottomSheet("ثيم ومظهر التطبيق", "10 ثيمات + شكل الحواف — يتطبق فوراً ويُحفظ تلقائياً")

        container.addView(TextView(this).apply {
            text = "شكل حواف الكروت والأزرار"
            setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(2), 0, dp(6))
        })
        val cornerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        listOf("SHARP" to "حاد", "NORMAL" to "ناعم", "ROUND" to "دائري").forEachIndexed { idx, (ckey, clabel) ->
            val active = currentCornerStyle == ckey
            val chip = makeChip(
                clabel,
                if (active) Palette.BLUE else Palette.SURFACE_ELEV,
                if (active) Palette.BLUE_SOFT_BORDER else Palette.BORDER,
                if (active) "#FFFFFF" else Palette.TEXT_SECONDARY,
                null, 12, 11.5f, 8, 8, 12f
            ).apply {
                root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < 2) marginEnd = dp(6)
                }
            }
            chip.root.setOnClickListener {
                prefs.edit().putString("app_corner_style", ckey).apply()
                dialog.dismiss()
                recreate()
            }
            cornerRow.addView(chip.root)
        }
        container.addView(cornerRow)

        container.addView(TextView(this).apply {
            text = "لون التمييز المخصص (Accent Color)"
            setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(2), 0, dp(6))
        })
        val curAccent = prefs.getString("app_accent_color", "CYAN") ?: "CYAN"
        val accentRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        listOf(
            "CYAN" to "سماوي",
            "GREEN" to "أخضر",
            "VIOLET" to "بنفسجي",
            "AMBER" to "كهرماني",
            "ROSE" to "وردي"
        ).forEachIndexed { idx, (akey, alabel) ->
            val active = curAccent == akey
            val aColor = when (akey) {
                "GREEN" -> Palette.GREEN_TEXT
                "VIOLET" -> Palette.PURPLE_TEXT
                "AMBER" -> Palette.AMBER_TEXT
                "ROSE" -> Palette.RED_TEXT
                else -> Palette.BLUE_TEXT
            }
            val chip = makeChip(
                alabel,
                if (active) aColor else Palette.SURFACE_ELEV,
                if (active) aColor else Palette.BORDER,
                if (active) "#0A0F18" else aColor,
                null, 11, 10.5f, 4, 7, 11f
            ).apply {
                root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < 4) marginEnd = dp(4)
                }
            }
            chip.root.setOnClickListener {
                prefs.edit().putString("app_accent_color", akey).apply()
                Toast.makeText(this, "تم حفظ لون التمييز: $alabel", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                recreate()
            }
            accentRow.addView(chip.root)
        }
        container.addView(accentRow)

        val themes = listOf(
            Triple("GLASS", "الزجاجي الأسود (Liquid Glass)", "تأثير شفافية وإطارات لامعة مستوحى من Apple و Oppo"),
            Triple("MIDNIGHT", "الليلي الكحلي (Midnight Slate)", "ثيم طبي هادئ وعصري #0A0F18"),
            Triple("AMOLED", "أسود صافي (AMOLED Black)", "خلفية #000000 مريحة لغرف التحكم المظلمة"),
            Triple("EMERALD", "الزمردي الداكن (Emerald Night)", "أخضر داكن مريح للعين #071412"),
            Triple("OCEAN", "المحيطي العميق (Deep Ocean)", "أزرق عميق عالي التباين #06111F"),
            Triple("VIOLET", "البنفسجي الملكي (Royal Violet)", "بنفسجي ليلي فخم #0D0917"),
            Triple("AMBER", "الكهرماني الدافئ (Warm Amber)", "مريح للقراءة الليلية #140F06"),
            Triple("ROSE", "الوردي الداكن (Midnight Rose)", "درجة نبيتي هادئة وأنيقة #17090F"),
            Triple("SLATE", "الرمادي المعدني (Graphite Slate)", "رمادي احترافي متوازن #10141A"),
            Triple("CYBER", "السايبر الأزرق (Cyber Dark)", "أزرق نيون داكن عصري #050A14")
        )
        themes.forEach { (key, title, desc) ->
            val selected = currentThemeKey == key
            container.addView(makeSheetOptionRow(
                title = title,
                subtitle = desc,
                selected = selected,
                iconKind = "gear",
                iconColor = when (key) {
                    "GLASS" -> Palette.TEAL_TEXT
                    "EMERALD" -> Palette.GREEN_TEXT
                    "OCEAN" -> Palette.BLUE_TEXT
                    "VIOLET" -> Palette.PURPLE_TEXT
                    "AMBER" -> Palette.AMBER_TEXT
                    "ROSE" -> Palette.RED_TEXT
                    "SLATE" -> Palette.TEXT_SECONDARY
                    "CYBER" -> Palette.BLUE_TEXT
                    "AMOLED" -> Palette.TEXT_PRIMARY
                    else -> Palette.BLUE_TEXT
                }
            ) {
                prefs.edit()
                    .putString("app_theme", key)
                    .putBoolean("amoled_mode", key == "AMOLED")
                    .apply()
                dialog.dismiss()
                recreate()
            })
        }
        dialog.show()
    }

    private fun showWidgetStyleSheet() {
        val cur = prefs.getString("widget_style", "GLASS") ?: "GLASS"
        val curFont = prefs.getString("widget_font_size", "NORMAL") ?: "NORMAL"
        val (dialog, container) = createBottomSheet("شكل ولون الويدجت", "يتطبق فوراً على كل الويدجتات على الشاشة الرئيسية")

        container.addView(TextView(this).apply {
            text = "حجم الخط في الويدجت"
            setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(2), 0, dp(6))
        })
        val fontRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        listOf("SMALL" to "صغير", "NORMAL" to "متوسط", "LARGE" to "كبير").forEachIndexed { idx, (fkey, flabel) ->
            val active = curFont == fkey
            val chip = makeChip(
                flabel,
                if (active) Palette.BLUE else Palette.SURFACE_ELEV,
                if (active) Palette.BLUE_SOFT_BORDER else Palette.BORDER,
                if (active) "#FFFFFF" else Palette.TEXT_SECONDARY,
                null, 12, 11.5f, 8, 8, 12f
            ).apply {
                root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < 2) marginEnd = dp(6)
                }
            }
            chip.root.setOnClickListener {
                prefs.edit().putString("widget_font_size", fkey).apply()
                NafisWidgetProvider.refreshAll(this)
                Toast.makeText(this, "تم تحديث حجم خط الويدجت", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
            fontRow.addView(chip.root)
        }
        container.addView(fontRow)
        val styles = listOf(
            Triple("GLASS", "زجاجي شفاف (Liquid Glass)", "خلفية شفافة أنيقة مع إطار مضيء"),
            Triple("AMOLED", "أسود صافي (AMOLED Glass)", "أسود عميق مريح للبطارية والعين"),
            Triple("EMERALD", "زمردي زجاجي (Emerald Glass)", "أخضر داكن شفاف بإطار زمردي"),
            Triple("OCEAN", "محيطي زجاجي (Ocean Glass)", "أزرق عميق شفاف بإطار سماوي"),
            Triple("VIOLET", "بنفسجي زجاجي (Violet Glass)", "بنفسجي ليلي شفاف بإطار مضيء"),
            Triple("SOLID", "داكن كلاسيكي (Midnight Solid)", "خلفية معتمة هادئة")
        )
        styles.forEach { (key, title, desc) ->
            container.addView(makeSheetOptionRow(
                title = title,
                subtitle = desc,
                selected = cur == key,
                iconKind = "pacs",
                iconColor = when (key) {
                    "EMERALD" -> Palette.GREEN_TEXT
                    "OCEAN" -> Palette.BLUE_TEXT
                    "VIOLET" -> Palette.PURPLE_TEXT
                    "AMOLED" -> Palette.TEXT_PRIMARY
                    "SOLID" -> Palette.TEXT_SECONDARY
                    else -> Palette.TEAL_TEXT
                }
            ) {
                prefs.edit().putString("widget_style", key).apply()
                NafisWidgetProvider.refreshAll(this)
                Toast.makeText(this, "تم تحديث شكل الويدجت", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            })
        }
        dialog.show()
    }

    private fun showShiftScheduleSheet() {
        val enabled = prefs.getBoolean("shift_schedule_enabled", false)
        var startH = prefs.getInt("shift_start_hour", 8)
        var endH = prefs.getInt("shift_end_hour", 20)
        val (dialog, container) = createBottomSheet("جدولة مواعيد الشيفت", "حدد بداية ونهاية شيفتك بنفسك — تتوقف التنبيهات خارجها")

        container.addView(makeSheetOptionRow(
            "تفعيل الجدولة (عدم الإزعاج)",
            if (enabled) "مفعّلة الآن ($startH:00 → $endH:00)" else "متوقفة (التنبيهات شغالة طول اليوم)",
            selected = enabled,
            iconKind = "bell",
            iconColor = if (enabled) Palette.GREEN_TEXT else Palette.TEXT_SECONDARY,
            trailingText = if (enabled) "مفعّل" else "متوقف"
        ) {
            prefs.edit().putBoolean("shift_schedule_enabled", !enabled).apply()
            dialog.dismiss()
            showShiftScheduleSheet()
        })

        container.addView(makeSheetOptionRow(
            "وقت بداية الشيفت (مخصص)",
            "اضغط لاختيار ساعة البداية بدقة",
            iconKind = "calendar",
            iconColor = Palette.BLUE_TEXT,
            trailingText = String.format(Locale.ENGLISH, "%02d:00", startH),
            trailingBg = Palette.BLUE_SOFT_BG,
            trailingColor = Palette.BLUE_TEXT
        ) {
            android.app.TimePickerDialog(this, { _, hourOfDay, _ ->
                startH = hourOfDay
                prefs.edit()
                    .putBoolean("shift_schedule_enabled", true)
                    .putInt("shift_start_hour", hourOfDay)
                    .apply()
                Toast.makeText(this, "تم تحديد بداية الشيفت: $hourOfDay:00", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                showShiftScheduleSheet()
            }, startH, 0, false).show()
        })

        container.addView(makeSheetOptionRow(
            "وقت نهاية الشيفت (مخصص)",
            "اضغط لاختيار ساعة النهاية بدقة",
            iconKind = "calendar",
            iconColor = Palette.AMBER_TEXT,
            trailingText = String.format(Locale.ENGLISH, "%02d:00", endH),
            trailingBg = Palette.AMBER_SOFT_BG,
            trailingColor = Palette.AMBER_TEXT
        ) {
            android.app.TimePickerDialog(this, { _, hourOfDay, _ ->
                endH = hourOfDay
                prefs.edit()
                    .putBoolean("shift_schedule_enabled", true)
                    .putInt("shift_end_hour", hourOfDay)
                    .apply()
                Toast.makeText(this, "تم تحديد نهاية الشيفت: $hourOfDay:00", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                showShiftScheduleSheet()
            }, endH, 0, false).show()
        })

        val curDelayMin = prefs.getInt("delay_warn_red_min", 45)
        container.addView(TextView(this).apply {
            text = "وقت تنبيه الحالات المتأخرة (أحمر)"
            setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(8), 0, dp(6))
        })
        val delayRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        listOf(20, 30, 45, 60).forEachIndexed { idx, mins ->
            val active = curDelayMin == mins
            val chip = makeChip(
                "$mins د",
                if (active) Palette.RED else Palette.SURFACE_ELEV,
                if (active) Palette.RED_SOFT_BORDER else Palette.BORDER,
                if (active) "#FFFFFF" else Palette.TEXT_SECONDARY,
                null, 12, 11f, 6, 7, 10f
            ).apply {
                root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < 3) marginEnd = dp(5)
                }
            }
            chip.root.setOnClickListener {
                val amber = (mins - 15).coerceAtLeast(10)
                prefs.edit()
                    .putInt("delay_warn_red_min", mins)
                    .putInt("delay_warn_amber_min", amber)
                    .apply()
                Toast.makeText(this, "تم ضبط تنبيه التأخير على $mins دقيقة", Toast.LENGTH_SHORT).show()
                renderCases()
                dialog.dismiss()
                showShiftScheduleSheet()
            }
            delayRow.addView(chip.root)
        }
        container.addView(delayRow)

        container.addView(TextView(this).apply {
            text = "قوالب سريعة"
            setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(8), 0, dp(4))
        })

        val presets = listOf(
            Triple(8, 16, "شيفت صباحي (8 ص – 4 م)"),
            Triple(8, 20, "شيفت طويل (8 ص – 8 م)"),
            Triple(16, 0, "شيفت مسائي (4 م – 12 ص)"),
            Triple(20, 8, "شيفت ليلي (8 م – 8 ص)")
        )
        presets.forEach { (st, en, label) ->
            val sel = startH == st && endH == en
            container.addView(makeSheetOptionRow(
                title = label,
                selected = sel,
                iconKind = "calendar",
                iconColor = if (sel) Palette.TEAL_TEXT else Palette.TEXT_SECONDARY
            ) {
                startH = st; endH = en
                prefs.edit()
                    .putBoolean("shift_schedule_enabled", true)
                    .putInt("shift_start_hour", st)
                    .putInt("shift_end_hour", en)
                    .apply()
                Toast.makeText(this, "تم حفظ الموعد: $label", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            })
        }
        dialog.show()
    }

    private fun showListPreferencesSheet() {
        val (dialog, container) = createBottomSheet("أدوات القائمة والترتيب", "فعّل أو أوقف كل ميزة على مزاجك بدون ما تأثر على شكل التطبيق")

        val showTimer = prefs.getBoolean("show_wait_timer", true)
        val showQueue = prefs.getBoolean("show_queue_countdown", true)
        val pinsOnTop = prefs.getBoolean("pins_always_on_top", true)
        val sortMode = prefs.getString("case_sort_mode", "NAFIS") ?: "NAFIS"

        container.addView(makeSheetOptionRow(
            "العدّاد الزمني للحالات غير المؤكدة",
            "يوضح كل حالة نزلت بقالها كام دقيقة (مثال: منذ 12 د)",
            selected = showTimer,
            trailingText = if (showTimer) "مفعّل" else "مغلق",
            trailingBg = if (showTimer) Palette.GREEN_SOFT_BG else Palette.SURFACE_ELEV,
            trailingColor = if (showTimer) Palette.GREEN_TEXT else Palette.TEXT_MUTED
        ) {
            prefs.edit().putBoolean("show_wait_timer", !showTimer).apply()
            dialog.dismiss()
            renderCases()
            showListPreferencesSheet()
        })

        container.addView(makeSheetOptionRow(
            "شريط المتبقي حسب الجهاز (Queue)",
            "شريط رفيع فوق القائمة: المتبقي CT: 3 • MRI: 2 • CR: 1",
            selected = showQueue,
            trailingText = if (showQueue) "مفعّل" else "مغلق",
            trailingBg = if (showQueue) Palette.GREEN_SOFT_BG else Palette.SURFACE_ELEV,
            trailingColor = if (showQueue) Palette.GREEN_TEXT else Palette.TEXT_MUTED
        ) {
            prefs.edit().putBoolean("show_queue_countdown", !showQueue).apply()
            dialog.dismiss()
            updateQueueBanner()
            showListPreferencesSheet()
        })

        container.addView(makeSheetOptionRow(
            "تثبيت الدبابيس فوق دايمًا",
            "عرض الحالات المثبتة بدبوس في أعلى القائمة",
            selected = pinsOnTop,
            iconKind = "pin",
            iconColor = Palette.AMBER_TEXT,
            trailingText = if (pinsOnTop) "مفعّل" else "مغلق",
            trailingBg = if (pinsOnTop) Palette.AMBER_SOFT_BG else Palette.SURFACE_ELEV,
            trailingColor = if (pinsOnTop) Palette.AMBER_TEXT else Palette.TEXT_MUTED
        ) {
            prefs.edit().putBoolean("pins_always_on_top", !pinsOnTop).apply()
            dialog.dismiss()
            renderCases()
            showListPreferencesSheet()
        })

        container.addView(TextView(this).apply {
            text = "ترتيب عرض الحالات:"
            setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(8), 0, dp(6))
        })

        listOf(
            Triple("NAFIS", "ترتيب النفيس الأصلي", "بنفس الترتيب القادم من السيرفر"),
            Triple("NEWEST", "الأحدث أولاً", "الحالات التي نزلت مؤخرًا في الأعلى"),
            Triple("OLDEST", "الأقدم أولاً", "الحالات التي تنتظر أطول وقت في الأعلى"),
            Triple("PRIORITY", "الطوارئ والصبغة فوق دايمًا", "أولوية للطوارئ ثم الصبغة ثم الباقي")
        ).forEach { (key, title, desc) ->
            container.addView(makeSheetOptionRow(title, desc, selected = sortMode == key) {
                prefs.edit().putString("case_sort_mode", key).apply()
                dialog.dismiss()
                renderCases()
                showListPreferencesSheet()
            })
        }

        dialog.show()
    }

    private fun getFirstSeenMap(dateStr: String): MutableMap<String, Long> {
        val raw = prefs.getString("first_seen_ts_$dateStr", "{}").orEmpty()
        val map = mutableMapOf<String, Long>()
        try {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.optLong(k, 0L)
            }
        } catch (e: Exception) {
            android.util.Log.w("MainActivity", "Failed to parse first_seen_ts_$dateStr", e)
        }
        return map
    }

    private fun recordFirstSeenTimestamps(dateStr: String, cases: List<RadiationCase>) {
        if (cases.isEmpty()) return
        val map = getFirstSeenMap(dateStr)
        val now = System.currentTimeMillis()
        var changed = false
        for (c in cases) {
            if (!map.containsKey(c.orderId)) {
                map[c.orderId] = now
                changed = true
            }
        }
        if (changed) {
            val obj = JSONObject()
            for ((k, v) in map) obj.put(k, v)
            prefs.edit().putString("first_seen_ts_$dateStr", obj.toString()).apply()
        }
    }

    private fun formatWaitLabel(firstSeenMs: Long): String {
        if (firstSeenMs <= 0L) return ""
        val diffMin = ((System.currentTimeMillis() - firstSeenMs) / 60_000L).coerceAtLeast(0L)
        return when {
            diffMin < 1 -> "الآن"
            diffMin < 60 -> "منذ $diffMin د"
            else -> {
                val hrs = diffMin / 60
                val mins = diffMin % 60
                if (mins == 0L) "منذ $hrs س" else "منذ $hrs س $mins د"
            }
        }
    }

    private fun showCustomizeCardButtonsSheet() {
        val (dialog, container) = createBottomSheet("تخصيص أزرار الكارت", "اختر الأزرار التي تريد ظهورها داخل كل فحص")
        val items = listOf(
            "btn_show_share" to "زرار شير (PACS Link)",
            "btn_show_wa" to "زرار واتساب",
            "btn_show_qr" to "زرار QR",
            "btn_show_note" to "زرار شكوى",
            "btn_show_details" to "زرار تفاصيل",
            "btn_show_edit" to "زرار نفيس"
        )
        for ((key, title) in items) {
            val enabled = prefs.getBoolean(key, true)
            container.addView(makeSheetOptionRow(
                title = title, selected = enabled,
                trailingText = if (enabled) "ظاهر" else "مخفي",
                trailingBg = if (enabled) Palette.GREEN_SOFT_BG else Palette.SURFACE_ELEV,
                trailingColor = if (enabled) Palette.GREEN_TEXT else Palette.TEXT_MUTED
            ) {
                prefs.edit().putBoolean(key, !enabled).apply()
                dialog.dismiss()
                renderCases()
                showCustomizeCardButtonsSheet()
            })
        }
        dialog.show()
    }

    private fun showMissingAuditSheet() {
        val dateStr = selectedDateStr()
        val (dialog, container) = createBottomSheet("فاحص النواقص — $dateStr", "مراجعة الحالات المؤكدة (لينك PACS والشكوى)")

        val statusTv = TextView(this).apply {
            text = "جاري تحميل الحالات المؤكدة..."
            setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
            textSize = 12.5f
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) }
        }
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            progressTintList = ColorStateList.valueOf(Color.parseColor(Palette.BLUE))
            progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor(Palette.BORDER))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6)).apply { bottomMargin = dp(10) }
        }

        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        }

        val resultsBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        container.addView(statusTv)
        container.addView(bar)
        container.addView(filterRow)
        container.addView(resultsBox)

        var activeFilter = "ALL"
        val auditItems = mutableListOf<AuditItem>()

        fun renderAuditResults() {
            resultsBox.removeAllViews()
            filterRow.removeAllViews()

            val missingLinksCount = auditItems.count { it.missingLink }
            val missingNotesCount = auditItems.count { it.missingNote }

            fun addTab(key: String, label: String, count: Int) {
                val selected = activeFilter == key
                filterRow.addView(
                    makeChip(
                        text = "$label ($count)",
                        bgHex = if (selected) Palette.BLUE_SOFT_BG else Palette.SURFACE_ALT,
                        strokeHex = if (selected) Palette.BLUE_SOFT_BORDER else Palette.BORDER,
                        textHex = if (selected) Palette.BLUE_TEXT else Palette.TEXT_SECONDARY,
                        textSizeSp = 11f, padHDp = 6, padVDp = 6, radiusDp = 8f
                    ).root.apply {
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) }
                        setOnClickListener { activeFilter = key; renderAuditResults() }
                    }
                )
            }
            addTab("ALL", "الكل", auditItems.size)
            addTab("LINK", "ناقص لينك", missingLinksCount)
            addTab("NOTE", "ناقص شكوى", missingNotesCount)

            val shown = auditItems.filter {
                when (activeFilter) { "LINK" -> it.missingLink; "NOTE" -> it.missingNote; else -> true }
            }

            if (shown.isEmpty()) {
                resultsBox.addView(TextView(this).apply {
                    text = if (auditItems.isEmpty()) "✅ ممتاز! كل الحالات المؤكدة مكتملة (لينك + شكوى)" else "لا توجد نواقص في هذا القسم"
                    setTextColor(Color.parseColor(Palette.GREEN_TEXT)); textSize = 13f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
                    background = roundedBg(Palette.GREEN_SOFT_BG, 10f, Palette.GREEN, 1); setPadding(dp(12), dp(16), dp(12), dp(16))
                })
                return
            }

            for (item in shown) {
                val c = item.case
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    background = roundedBg(Palette.SURFACE_ALT, 9f, Palette.BORDER, 1); setPadding(dp(10), dp(8), dp(10), dp(8))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) }
                }
                val col = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
                }
                col.addView(TextView(this).apply { text = "${c.patientName} (${c.patientId})"; setTextColor(Color.parseColor(Palette.TEXT_PRIMARY)); textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD })
                col.addView(TextView(this).apply { text = "[${if (isDexaCase(c)) "DEXA" else c.modality}] ${c.examName}"; setTextColor(Color.parseColor(Palette.TEXT_SECONDARY)); textSize = 11.5f })

                val tagsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) } }
                if (item.missingLink) {
                    tagsRow.addView(TextView(this).apply {
                        text = "ناقص لينك"; setTextColor(Color.parseColor(Palette.RED_TEXT)); textSize = 10f; typeface = Typeface.DEFAULT_BOLD
                        background = roundedBg(Palette.RED_SOFT_BG, 5f); setPadding(dp(6), dp(2), dp(6), dp(2))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(4) }
                    })
                }
                if (item.missingNote) {
                    tagsRow.addView(TextView(this).apply {
                        text = "ناقص شكوى"; setTextColor(Color.parseColor(Palette.AMBER_TEXT)); textSize = 10f; typeface = Typeface.DEFAULT_BOLD
                        background = roundedBg(Palette.AMBER_SOFT_BG, 5f); setPadding(dp(6), dp(2), dp(6), dp(2))
                    })
                }
                col.addView(tagsRow)

                val openBtn = makeChip("تعديل", Palette.BLUE_SOFT_BG, Palette.BLUE_SOFT_BORDER, Palette.BLUE_TEXT, "edit", 11, 11f, 8, 6, 7f).root.apply {
                    setOnClickListener {
                        dialog.dismiss()
                        val url = if (c.editUrl.startsWith("http")) c.editUrl else "https://omega.alnafis.com${c.editUrl}"
                        openInternalWeb(url, "النفيس — ${c.patientId}")
                    }
                }
                row.addView(col); row.addView(openBtn)
                resultsBox.addView(row)
            }
        }

        val auditJob = uiScope.launch {
            try {
                val confirmedCases = if (currentStatus == 1 && allCases.isNotEmpty()) allCases else repo.fetchCases(status = 1, dateStr = dateStr)
                val filtered = confirmedCases.filter { !it.isContrastAmpoule }
                if (filtered.isEmpty()) { bar.visibility = View.GONE; statusTv.text = "لا توجد حالات مؤكدة في هذا التاريخ لفحصها."; return@launch }

                bar.isIndeterminate = false; bar.max = filtered.size; bar.progress = 0
                for ((idx, c) in filtered.withIndex()) {
                    statusTv.text = "جاري الفحص: ${idx + 1} من ${filtered.size} (${c.patientName})"
                    val d = try { repo.fetchCaseDetails(c.orderId, c.editUrl) } catch (_: SessionExpiredException) { dialog.dismiss(); markSessionExpired(); return@launch } catch (_: Exception) { CaseDetails() }
                    val missingLink = d.shareLink.isNullOrBlank()
                    val missingNote = d.visitNote.isNullOrBlank()
                    if (missingLink || missingNote) auditItems.add(AuditItem(c, missingLink, missingNote))
                    bar.progress = idx + 1
                }
                bar.visibility = View.GONE
                statusTv.text = "تم فحص ${filtered.size} حالة مؤكدة — النواقص: ${auditItems.size}"
                filterRow.visibility = View.VISIBLE
                renderAuditResults()
            } catch (_: SessionExpiredException) { dialog.dismiss(); markSessionExpired() }
            catch (e: Exception) { if (e !is CancellationException) { bar.visibility = View.GONE; statusTv.text = "حدث خطأ: ${e.message}" } }
        }
        dialog.setOnDismissListener { auditJob.cancel() }
        dialog.show()
    }

    private fun sendShiftHandover() {
        val pinnedMap = getPinnedMap()
        if (pinnedMap.isEmpty()) { Toast.makeText(this, "لا توجد حالات مثبتة لتسليمها في الشيفت", Toast.LENGTH_SHORT).show(); return }
        val rlm = "\u200F"
        val byId = allCases.groupBy { it.patientId }
        val msg = buildString {
            appendLine("${rlm}📌 *تسليم شيفت الأشعة* — ${selectedDateStr()}")
            appendLine("${rlm}عدد حالات المتابعة: *${pinnedMap.size}*")
            appendLine("────────────────")
            var idx = 1
            for ((pid, reason) in pinnedMap) {
                val cases = byId[pid]
                val name = cases?.firstOrNull()?.patientName ?: "مريض كود $pid"
                val exams = cases?.joinToString(" + ") { it.examName }.orEmpty()
                appendLine("${rlm}$idx) *$name* (كود: $pid)")
                if (exams.isNotBlank()) appendLine("${rlm}الفحص: $exams")
                appendLine("${rlm}المتابعة: $reason")
                appendLine(); idx++
            }
        }.trim()
        sendViaWhatsApp(msg)
    }

    private fun showWhatsAppTemplateSheet() {
        val current = prefs.getString("wa_template", "MEDICAL") ?: "MEDICAL"
        val useBold = prefs.getBoolean("wa_bold", true)
        val footer = prefs.getString("wa_footer", "").orEmpty()
        val (dialog, container) = createBottomSheet("تخصيص رسائل واتساب", "اختر القالب الافتراضي (أو اضغط مطوّل على زر واتساب لاختيار قالب فوري)")

        container.addView(makeSheetOptionRow("قالب طبي كامل (للدكتور)", "الاسم + الكود + السن + الطبيب المحول + الفحص + الشكوى + الرابط", current == "MEDICAL") {
            prefs.edit().putString("wa_template", "MEDICAL").apply(); dialog.dismiss()
        })
        container.addView(makeSheetOptionRow("قالب للمريض (ودود ومنسق)", "تحية لطيفة + الفحص + رابط الأشعة + تذييل المركز", current == "PATIENT") {
            prefs.edit().putString("wa_template", "PATIENT").apply(); dialog.dismiss()
        })
        container.addView(makeSheetOptionRow("قالب سريع ومختصر", "الاسم + الفحص + الرابط فقط", current == "SHORT") {
            prefs.edit().putString("wa_template", "SHORT").apply(); dialog.dismiss()
        })
        container.addView(makeSheetOptionRow("قالب مخصص (بأزرار إدراج + معاينة حية)", "صمّم صيغتك بنفسك بسهولة", current == "CUSTOM", iconKind = "edit", iconColor = Palette.BLUE_TEXT) {
            dialog.dismiss(); showCustomTemplateEditor()
        })
        container.addView(makeSheetOptionRow("تنسيق واتساب العريض (*Bold*)", "تمييز العناوين والاسم بالخط العريض داخل واتساب", iconKind = "info", iconColor = Palette.TEAL_TEXT,
            trailingText = if (useBold) "مفعّل" else "متوقف", trailingBg = if (useBold) Palette.TEAL_SOFT_BG else Palette.SURFACE_ELEV, trailingColor = if (useBold) Palette.TEAL_TEXT else Palette.TEXT_SECONDARY
        ) { prefs.edit().putBoolean("wa_bold", !useBold).apply(); dialog.dismiss(); showWhatsAppTemplateSheet() })
        container.addView(makeSheetOptionRow("تذييل ثابت أسفل الرسالة", if (footer.isBlank()) "مثال: مع تمنياتنا بالشفاء العاجل — أوميجا سكان" else footer,
            iconKind = "note", iconColor = Palette.AMBER_TEXT, trailingText = if (footer.isBlank()) "إضافة" else "تعديل"
        ) {
            dialog.dismiss()
            val input = EditText(this).apply { setText(footer); setTextColor(Color.parseColor(Palette.TEXT_PRIMARY)); background = roundedBg(Palette.SURFACE_ALT, 8f, Palette.BORDER, 1); setPadding(dp(10), dp(10), dp(10), dp(10)) }
            val wrap = LinearLayout(this).apply { setPadding(dp(16), dp(10), dp(16), dp(6)); addView(input) }
            AlertDialog.Builder(this).setTitle("تذييل رسائل واتساب").setView(wrap)
                .setPositiveButton("حفظ") { _, _ -> prefs.edit().putString("wa_footer", input.text.toString().trim()).apply() }
                .setNeutralButton("مسح") { _, _ -> prefs.edit().putString("wa_footer", "").apply() }
                .setNegativeButton("إلغاء", null).show()
        })
        dialog.show()
    }

    private fun showCustomTemplateEditor() {
        val (dialog, container) = createBottomSheet("محرر القالب المخصص", "اضغط على أي متغير لإدراجه فورًا")
        val defaultCustom = prefs.getString("wa_custom_template", "المريض: *{name}*\nالكود: {id}\nالفحص: {exam}\n{note}\nرابط الأشعة:\n{link}").orEmpty()
        val input = EditText(this).apply {
            setText(defaultCustom); setTextColor(Color.parseColor(Palette.TEXT_PRIMARY)); textSize = 13f; minLines = 4
            gravity = Gravity.TOP or Gravity.START; background = roundedBg(Palette.SURFACE_ALT, 9f, Palette.BORDER, 1); setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        }
        val previewTv = TextView(this).apply {
            setTextColor(Color.parseColor(Palette.TEXT_SECONDARY)); textSize = 12f
            background = roundedBg(Palette.BG_DARK, 8f, Palette.BORDER, 1); setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
        }
        fun updatePreview(raw: String) {
            previewTv.text = "معاينة:\n" + raw.replace("{name}", "أحمد محمد علي").replace("{id}", "22968").replace("{exam}", "رنين على المخ")
                .replace("{note}", "الشكوى: صداع مستمر").replace("{age}", "45 سنة").replace("{doctor}", "د. السيد جمال").replace("{link}", "https://pacs.omegascaneg.com/...")
        }
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { updatePreview(s?.toString().orEmpty()) }
            override fun afterTextChanged(s: Editable?) {}
        })
        val varsScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) } }
        val varsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("{name}" to "الاسم", "{id}" to "الكود", "{exam}" to "الفحص", "{note}" to "الشكوى", "{age}" to "السن", "{doctor}" to "الطبيب", "{link}" to "الرابط").forEach { (token, label) ->
            varsRow.addView(makeChip("+ $label", Palette.BLUE_SOFT_BG, Palette.BLUE_SOFT_BORDER, Palette.BLUE_TEXT, null, 11, 11f, 8, 5, 12f).root.apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(5) }
                setOnClickListener { val pos = input.selectionStart.coerceAtLeast(0); input.text.insert(pos, token) }
            })
        }
        varsScroll.addView(varsRow); container.addView(varsScroll); container.addView(input); container.addView(previewTv)
        updatePreview(defaultCustom)

        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnRow.addView(makeChip("حفظ القالب", Palette.GREEN, null, "#FFFFFF", "check", 13, 12f, 6, 10, 9f).root.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f).apply { marginEnd = dp(6) }
            setOnClickListener { prefs.edit().putString("wa_template", "CUSTOM").putString("wa_custom_template", input.text.toString()).apply(); dialog.dismiss() }
        })
        btnRow.addView(makeChip("إلغاء", Palette.SURFACE_ALT, Palette.BORDER, Palette.TEXT_SECONDARY, null, 13, 12f, 6, 10, 9f).root.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f)
            setOnClickListener { dialog.dismiss() }
        })
        container.addView(btnRow); dialog.show()
    }

    private fun formatWhatsAppMessage(c: RadiationCase, details: CaseDetails, link: String, overrideTemplate: String? = null): String {
        val rlm = "\u200F"
        val tpl = overrideTemplate ?: (prefs.getString("wa_template", "MEDICAL") ?: "MEDICAL")
        val useBold = prefs.getBoolean("wa_bold", true)
        val footer = prefs.getString("wa_footer", "").orEmpty()
        fun b(s: String) = if (useBold) "*$s*" else s

        val body = when (tpl) {
            "SHORT" -> "${rlm}المريض: ${b(c.patientName)}\n${rlm}الفحص: ${c.examName}\n${rlm}رابط الأشعة:\n$link"
            "PATIENT" -> "${rlm}السلام عليكم أ/ ${b(c.patientName)}\n${rlm}مرفق رابط فحص: ${b(c.examName)}\n${rlm}رابط الأشعة:\n$link"
            "CUSTOM" -> {
                val raw = prefs.getString("wa_custom_template", "المريض: *{name}*\nالكود: {id}\nالفحص: {exam}\n{note}\n{link}").orEmpty()
                val noteStr = if (!details.visitNote.isNullOrBlank()) "الشكوى: ${details.visitNote}" else ""
                raw.replace("{name}", c.patientName).replace("{id}", c.patientId).replace("{exam}", c.examName)
                    .replace("{note}", noteStr).replace("{age}", details.age.orEmpty()).replace("{doctor}", details.referringDoctor.orEmpty())
                    .replace("{link}", link).replace(Regex("\n{3,}"), "\n\n").trim()
            }
            else -> buildString {
                appendLine("${rlm}👤 المريض: ${b(c.patientName)}")
                append("${rlm}🆔 الكود: ${b(c.patientId)}")
                if (!details.age.isNullOrBlank()) append("  |  السن: ${details.age}")
                appendLine()
                if (!details.referringDoctor.isNullOrBlank()) appendLine("${rlm}🩺 الطبيب المحول: ${details.referringDoctor}")
                appendLine("${rlm}🩻 الفحص: ${b(c.examName)}")
                if (!details.visitNote.isNullOrBlank()) appendLine("${rlm}📝 الشكوى: ${details.visitNote}")
                append("${rlm}🔗 رابط الأشعة:\n$link")
            }
        }
        return if (footer.isNotBlank()) "$body\n────────────────\n${rlm}$footer" else body
    }

    private fun showBackupRestoreSheet() {
        val (dialog, container) = createBottomSheet("النسخ الاحتياطي والاستعادة", "حفظ الدبابيس والإعدادات والقوالب والبونص ككود JSON")
        container.addView(makeSheetOptionRow("نسخ النسخة الاحتياطية (تصدير)", "ينسخ كل إعداداتك ودبابيسك وسجل البونص للحافظة", iconKind = "copy", iconColor = Palette.GREEN_TEXT) {
            val obj = JSONObject().apply {
                put("pinned_patients_json", prefs.getString("pinned_patients_json", "{}"))
                put("notify_modality", prefs.getString("notify_modality", "ALL"))
                put("notifications_enabled", prefs.getBoolean("notifications_enabled", true))
                put("internal_pacs", prefs.getBoolean("internal_pacs", false))
                put("amoled_mode", prefs.getBoolean("amoled_mode", false))
                put("compact_mode", prefs.getBoolean("compact_mode", false))
                put("show_wait_timer", prefs.getBoolean("show_wait_timer", true))
                put("show_queue_countdown", prefs.getBoolean("show_queue_countdown", true))
                put("pins_always_on_top", prefs.getBoolean("pins_always_on_top", true))
                put("case_sort_mode", prefs.getString("case_sort_mode", "NAFIS"))
                put("wa_template", prefs.getString("wa_template", "MEDICAL"))
                put("wa_custom_template", prefs.getString("wa_custom_template", ""))
                put("wa_bold", prefs.getBoolean("wa_bold", true))
                put("wa_footer", prefs.getString("wa_footer", ""))
                put("rep_bold", prefs.getBoolean("rep_bold", true))
                put("rep_hide_zeros", prefs.getBoolean("rep_hide_zeros", true))
                put("rep_contrast_detail", prefs.getBoolean("rep_contrast_detail", true))
                put("rep_exam_breakdown", prefs.getBoolean("rep_exam_breakdown", true))
                put("rep_ampoules", prefs.getBoolean("rep_ampoules", true))
                put("rep_signature", prefs.getString("rep_signature", ""))
                for (k in listOf("btn_show_share", "btn_show_wa", "btn_show_qr", "btn_show_note", "btn_show_details", "btn_show_edit")) {
                    put(k, prefs.getBoolean(k, true))
                }
            }
            BonusManager.exportToJson(prefs, obj)
            copyToClipboard("NafisBackup", obj.toString())
            Toast.makeText(this, "تم نسخ النسخة الاحتياطية للحافظة", Toast.LENGTH_SHORT).show()
            dialog.dismiss()
        })
        container.addView(makeSheetOptionRow("مزامنة بـ QR (لهاتف آخر)", "اعرض رمز QR للإعدادات والدبابيس لمسحه من تليفون ثانٍ", iconKind = "info", iconColor = Palette.PURPLE_TEXT) {
            val obj = JSONObject().apply {
                put("notify_modality", prefs.getString("notify_modality", "ALL"))
                put("notifications_enabled", prefs.getBoolean("notifications_enabled", true))
                put("internal_pacs", prefs.getBoolean("internal_pacs", true))
                put("app_theme", prefs.getString("app_theme", "MIDNIGHT"))
                put("app_corner_style", prefs.getString("app_corner_style", "NORMAL"))
                put("app_accent_color", prefs.getString("app_accent_color", "CYAN"))
                put("widget_style", prefs.getString("widget_style", "GLASS"))
                put("widget_font_size", prefs.getString("widget_font_size", "NORMAL"))
                put("compact_mode", prefs.getBoolean("compact_mode", false))
                put("shift_schedule_enabled", prefs.getBoolean("shift_schedule_enabled", false))
                put("shift_start_hour", prefs.getInt("shift_start_hour", 8))
                put("shift_end_hour", prefs.getInt("shift_end_hour", 20))
                put("wa_template", prefs.getString("wa_template", "MEDICAL"))
            }
            dialog.dismiss()
            showSimpleQrDialog("مزامنة إعدادات Nafis Monitor", obj.toString())
        })
        container.addView(makeSheetOptionRow("استعادة من كود (استيراد)", "الصق كود النسخة الاحتياطية هنا", iconKind = "refresh", iconColor = Palette.BLUE_TEXT) {
            dialog.dismiss()
            val input = EditText(this).apply { hint = "الصق كود الـ JSON هنا..."; setTextColor(Color.parseColor(Palette.TEXT_PRIMARY)); background = roundedBg(Palette.SURFACE_ALT, 8f, Palette.BORDER, 1); setPadding(dp(10), dp(10), dp(10), dp(10)) }
            val wrap = LinearLayout(this).apply { setPadding(dp(16), dp(10), dp(16), dp(6)); addView(input) }
            AlertDialog.Builder(this).setTitle("استعادة النسخة الاحتياطية").setView(wrap).setPositiveButton("استعادة") { _, _ ->
                try {
                    val obj = JSONObject(input.text.toString().trim())
                    prefs.edit()
                        .putString("pinned_patients_json", obj.optString("pinned_patients_json", "{}"))
                        .putString("notify_modality", obj.optString("notify_modality", "ALL"))
                        .putBoolean("notifications_enabled", obj.optBoolean("notifications_enabled", true))
                        .putBoolean("internal_pacs", obj.optBoolean("internal_pacs", false))
                        .putBoolean("amoled_mode", obj.optBoolean("amoled_mode", false))
                        .putBoolean("compact_mode", obj.optBoolean("compact_mode", false))
                        .putBoolean("show_wait_timer", obj.optBoolean("show_wait_timer", true))
                        .putBoolean("show_queue_countdown", obj.optBoolean("show_queue_countdown", true))
                        .putBoolean("pins_always_on_top", obj.optBoolean("pins_always_on_top", true))
                        .putString("case_sort_mode", obj.optString("case_sort_mode", "NAFIS"))
                        .putString("wa_template", obj.optString("wa_template", "MEDICAL"))
                        .putString("wa_custom_template", obj.optString("wa_custom_template", ""))
                        .putBoolean("wa_bold", obj.optBoolean("wa_bold", true))
                        .putString("wa_footer", obj.optString("wa_footer", ""))
                        .putBoolean("rep_bold", obj.optBoolean("rep_bold", true))
                        .putBoolean("rep_hide_zeros", obj.optBoolean("rep_hide_zeros", true))
                        .putBoolean("rep_contrast_detail", obj.optBoolean("rep_contrast_detail", true))
                        .putBoolean("rep_exam_breakdown", obj.optBoolean("rep_exam_breakdown", true))
                        .putBoolean("rep_ampoules", obj.optBoolean("rep_ampoules", true))
                        .putString("rep_signature", obj.optString("rep_signature", ""))
                        .apply()
                    for (k in listOf("btn_show_share", "btn_show_wa", "btn_show_qr", "btn_show_note", "btn_show_details", "btn_show_edit")) {
                        prefs.edit().putBoolean(k, obj.optBoolean(k, true)).apply()
                    }
                    BonusManager.importFromJson(prefs, obj)
                    Toast.makeText(this, "تمت الاستعادة بنجاح", Toast.LENGTH_SHORT).show()
                    recreate()
                } catch (_: Exception) { Toast.makeText(this, "كود النسخة الاحتياطية غير صالح", Toast.LENGTH_SHORT).show() }
            }.setNegativeButton("إلغاء", null).show()
        })
        dialog.show()
    }

    private fun toggleLiveShift(enable: Boolean) {
        prefs.edit().putBoolean("live_shift_enabled", enable).apply()
        val intent = Intent(this, ShiftMonitorService::class.java)
        if (enable) ContextCompat.startForegroundService(this, intent) else stopService(intent)
        updateLiveStatusHeader()
    }

    private fun saveOfflineCache(dateStr: String, status: Int, cases: List<RadiationCase>) {
        val arr = JSONArray()
        for (c in cases) arr.put(JSONObject().apply { put("orderId", c.orderId); put("patientId", c.patientId); put("patientName", c.patientName); put("examName", c.examName); put("editUrl", c.editUrl) })
        val timeStr = SimpleDateFormat("hh:mm a", Locale.ENGLISH).format(Date())
        prefs.edit().putString("cache_${dateStr}_$status", arr.toString()).putString("cache_time_${dateStr}_$status", timeStr).apply()
    }

    private fun loadOfflineCache(dateStr: String, status: Int): Pair<List<RadiationCase>, String>? {
        val raw = prefs.getString("cache_${dateStr}_$status", null) ?: return null
        val time = prefs.getString("cache_time_${dateStr}_$status", "").orEmpty()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<RadiationCase>()
            for (i in 0 until arr.length()) { val o = arr.getJSONObject(i); list.add(RadiationCase(o.getString("orderId"), o.getString("patientId"), o.getString("patientName"), o.getString("examName"), o.getString("editUrl"))) }
            list to time
        } catch (_: Exception) { null }
    }

    private fun getPinnedMap(): MutableMap<String, String> {
        val raw = prefs.getString("pinned_patients_json", "{}").orEmpty()
        val result = mutableMapOf<String, String>()
        try { val obj = JSONObject(raw); val keys = obj.keys(); while (keys.hasNext()) { val k = keys.next(); result[k] = obj.optString(k, "") } } catch (e: Exception) { android.util.Log.w("MainActivity", "Failed to parse pinned_patients_json", e) }
        return result
    }

    private fun savePinnedMap(map: Map<String, String>) {
        val obj = JSONObject(); for ((k, v) in map) obj.put(k, v)
        prefs.edit().putString("pinned_patients_json", obj.toString()).apply()
    }

    private fun showPinSheet(patientId: String, patientName: String) {
        val pinned = getPinnedMap(); val currentReason = pinned[patientId]
        val (dialog, container) = createBottomSheet("متابعة المريض", "$patientName • كود $patientId")
        listOf("منتظر وظائف كلى", "صايم", "جاري التحضير", "فيلم مؤجل", "انتظار دكتور / موافقة").forEach { reason ->
            container.addView(makeSheetOptionRow(reason, selected = currentReason == reason, iconKind = "pin", iconColor = Palette.AMBER_TEXT) { pinned[patientId] = reason; savePinnedMap(pinned); dialog.dismiss(); renderCases() })
        }
        container.addView(makeSheetOptionRow("سبب آخر (كتابة يدوية)", iconKind = "edit", iconColor = Palette.BLUE_TEXT) {
            dialog.dismiss()
            val input = EditText(this).apply { setText(currentReason.orEmpty()); setTextColor(Color.parseColor(Palette.TEXT_PRIMARY)); background = roundedBg(Palette.SURFACE_ALT, 8f, Palette.BORDER, 1); setPadding(dp(12), dp(10), dp(12), dp(10)) }
            val wrap = LinearLayout(this).apply { setPadding(dp(18), dp(10), dp(18), dp(6)); addView(input) }
            AlertDialog.Builder(this).setTitle("سبب المتابعة").setView(wrap).setPositiveButton("حفظ") { _, _ -> pinned[patientId] = input.text.toString().trim().ifBlank { "متابعة" }; savePinnedMap(pinned); renderCases() }.setNegativeButton("إلغاء", null).show()
        })
        if (currentReason != null) {
            container.addView(makeSheetOptionRow("إزالة التثبيت", iconKind = "close", iconColor = Palette.RED_TEXT, trailingText = "إلغاء", trailingBg = Palette.RED_SOFT_BG, trailingColor = Palette.RED_TEXT) { pinned.remove(patientId); savePinnedMap(pinned); dialog.dismiss(); renderCases() })
        }
        dialog.show()
    }

    private fun showDetailsSheet(c: RadiationCase, details: CaseDetails) {
        val (dialog, container) = createBottomSheet("تفاصيل الفحص", "${c.patientName} • كود ${c.patientId}")
        val infoRows = listOfNotNull(
            details.age?.takeIf { it.isNotBlank() }?.let { "السن" to it },
            details.referringDoctor?.takeIf { it.isNotBlank() }?.let { "الطبيب المحول" to it },
            details.requestTime?.takeIf { it.isNotBlank() }?.let { "وقت الطلب" to it }
        )
        val copyLines = mutableListOf("المريض: ${c.patientName}", "كود المريض: ${c.patientId}", "الفحص: ${c.examName}")
        if (infoRows.isNotEmpty()) {
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = roundedBg(Palette.SURFACE_ALT, 10f, Palette.BORDER, 1); setPadding(dp(12), dp(4), dp(12), dp(4)); layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) } }
            infoRows.forEachIndexed { idx, (label, value) ->
                copyLines.add("$label: $value")
                val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, dp(8)) }
                r.addView(TextView(this).apply { text = label; setTextColor(Color.parseColor(Palette.TEXT_SECONDARY)); textSize = 12f; layoutParams = LinearLayout.LayoutParams(dp(92), ViewGroup.LayoutParams.WRAP_CONTENT) })
                r.addView(TextView(this).apply { text = value; setTextColor(Color.parseColor(Palette.TEXT_PRIMARY)); textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD; layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) })
                box.addView(r)
                if (idx < infoRows.lastIndex) box.addView(View(this).apply { setBackgroundColor(Color.parseColor(Palette.DIVIDER)); layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1) })
            }
            container.addView(box)
        }
        if (details.consumables.isNotEmpty()) {
            copyLines.add("المستهلكات:")
            val consBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = roundedBg(Palette.SURFACE_ALT, 10f, Palette.BORDER, 1); setPadding(dp(12), dp(8), dp(12), dp(8)); layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) } }
            details.consumables.forEach { item -> copyLines.add("• $item"); consBox.addView(TextView(this).apply { text = "• $item"; setTextColor(Color.parseColor(Palette.TEXT_PRIMARY)); textSize = 12f; setPadding(0, dp(3), 0, dp(3)) }) }
            container.addView(consBox)
        }
        if (details.attachments.isNotEmpty()) {
            val attBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBg(Palette.SURFACE_ALT, 10f, Palette.BORDER, 1)
                setPadding(dp(12), dp(8), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
            }
            attBox.addView(TextView(this).apply {
                text = "المرفقات (${details.attachments.size})"
                setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 0, 0, dp(8))
            })
            val hScroll = android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
            val strip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            details.attachments.forEachIndexed { idx, attUrl ->
                val isPdf = attUrl.lowercase(Locale.ENGLISH).substringBefore("?").endsWith(".pdf")
                val card = FrameLayout(this).apply {
                    background = roundedBg(Palette.SURFACE_ELEV, 8f, Palette.BORDER, 1)
                    layoutParams = LinearLayout.LayoutParams(dp(84), dp(84)).apply { marginEnd = dp(8) }
                }
                val imgView = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                }
                val labelTv = TextView(this).apply {
                    text = if (isPdf) "PDF ${idx + 1}" else "تحميل..."
                    setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
                    textSize = 11f
                    gravity = Gravity.CENTER
                    layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                }
                card.addView(imgView)
                card.addView(labelTv)
                var loadedBytes: ByteArray? = null
                if (!isPdf) {
                    uiScope.launch {
                        val bytes = repo.fetchAttachmentBytes(attUrl)
                        if (bytes != null && bytes.isNotEmpty()) {
                            val bmp = kotlinx.coroutines.withContext(Dispatchers.Default) {
                                try { android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) } catch (_: Exception) { null }
                            }
                            if (bmp != null) {
                                loadedBytes = bytes
                                imgView.setImageBitmap(bmp)
                                labelTv.visibility = View.GONE
                            } else {
                                labelTv.text = "ملف ${idx + 1}"
                            }
                        } else {
                            labelTv.text = "ملف ${idx + 1}"
                        }
                    }
                }
                card.setOnClickListener {
                    showAttachmentPreviewDialog(attUrl, loadedBytes, idx + 1)
                }
                strip.addView(card)
            }
            hScroll.addView(strip)
            attBox.addView(hScroll)
            container.addView(attBox)
        }
        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnRow.addView(makeChip("نسخ التفاصيل", Palette.BLUE, null, "#FFFFFF", "copy", 12, 12f, 6, 9, 9f).root.apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f).apply { marginEnd = dp(6) }; setOnClickListener { copyToClipboard("CaseDetails", copyLines.joinToString("\n")); Toast.makeText(this@MainActivity, "تم نسخ التفاصيل", Toast.LENGTH_SHORT).show() } })
        btnRow.addView(makeChip("تحديث", Palette.SURFACE_ALT, Palette.BORDER, Palette.TEXT_PRIMARY, "refresh", 12, 12f, 6, 9, 9f).root.apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f).apply { marginEnd = dp(6) }; setOnClickListener { dialog.dismiss(); uiScope.launch { try { showDetailsSheet(c, repo.fetchCaseDetails(c.orderId, c.editUrl, forceRefresh = true)) } catch (_: SessionExpiredException) { markSessionExpired() } } } })
        btnRow.addView(makeChip("إغلاق", Palette.SURFACE_ELEV, Palette.BORDER, Palette.TEXT_SECONDARY, null, 12, 12f, 6, 9, 9f).root.apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f); setOnClickListener { dialog.dismiss() } })
        container.addView(btnRow); dialog.show()
    }

    private fun showAttachmentPreviewDialog(url: String, preloadedBytes: ByteArray?, index: Int) {
        val dlg = android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0F17"))
            fitsSystemWindows = true
            setPadding(dp(12), dp(40), dp(12), dp(18))
        }
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }
        var currentBytes: ByteArray? = preloadedBytes

        topBar.addView(TextView(this).apply {
            text = "مرفق #$index"
            setTextColor(Color.WHITE)
            textSize = 15.5f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        topBar.addView(makeChip("إغلاق", Palette.SURFACE_ELEV, Palette.BORDER, Palette.TEXT_PRIMARY, null, 12, 12f, 12, 7, 10f).root.apply {
            setOnClickListener { dlg.dismiss() }
        })
        root.addView(topBar)

        val imgView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        // Smooth focal-point pinch-to-zoom, active-pointer pan, and animated double-tap zoom
        var currentScale = 1f
        var translateX = 0f
        var translateY = 0f
        var lastTouchX = 0f
        var lastTouchY = 0f
        var activePointerId = android.view.MotionEvent.INVALID_POINTER_ID
        var isDragging = false
        var zoomAnimator: android.animation.ValueAnimator? = null

        fun applyTransform(clamp: Boolean = true) {
            if (clamp) {
                val effScale = currentScale.coerceAtLeast(1f)
                val maxTx = (imgView.width * (effScale - 1f)) / 2f
                val maxTy = (imgView.height * (effScale - 1f)) / 2f
                translateX = translateX.coerceIn(-maxTx, maxTx)
                translateY = translateY.coerceIn(-maxTy, maxTy)
            }
            imgView.scaleX = currentScale
            imgView.scaleY = currentScale
            imgView.translationX = translateX
            imgView.translationY = translateY
        }

        fun animateZoomTo(targetScale: Float, targetTx: Float, targetTy: Float, durationMs: Long = 220L) {
            zoomAnimator?.cancel()
            val startScale = currentScale
            val startTx = translateX
            val startTy = translateY
            zoomAnimator = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                duration = durationMs
                interpolator = android.view.animation.DecelerateInterpolator()
                addUpdateListener { anim ->
                    val f = anim.animatedValue as Float
                    currentScale = startScale + (targetScale - startScale) * f
                    translateX = startTx + (targetTx - startTx) * f
                    translateY = startTy + (targetTy - startTy) * f
                    applyTransform(clamp = false)
                }
                start()
            }
        }

        val scaleDetector = android.view.ScaleGestureDetector(
            this,
            object : android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScaleBegin(detector: android.view.ScaleGestureDetector): Boolean {
                    zoomAnimator?.cancel()
                    return true
                }

                override fun onScale(detector: android.view.ScaleGestureDetector): Boolean {
                    val prevScale = currentScale
                    val nextScale = (prevScale * detector.scaleFactor).coerceIn(0.85f, 6f)
                    val scaleRatio = nextScale / prevScale
                    // Keep the focal point between the user's fingers anchored
                    val dx = detector.focusX - imgView.width / 2f
                    val dy = detector.focusY - imgView.height / 2f
                    translateX = (translateX - dx) * scaleRatio + dx
                    translateY = (translateY - dy) * scaleRatio + dy
                    currentScale = nextScale
                    applyTransform(clamp = currentScale >= 1f)
                    return true
                }

                override fun onScaleEnd(detector: android.view.ScaleGestureDetector) {
                    if (currentScale < 1f) {
                        animateZoomTo(1f, 0f, 0f, 200L)
                    } else if (currentScale > 5f) {
                        val ratio = 5f / currentScale
                        animateZoomTo(5f, translateX * ratio, translateY * ratio, 180L)
                    }
                }
            }
        ).apply {
            isQuickScaleEnabled = false
        }

        val gestureDetector = android.view.GestureDetector(
            this,
            object : android.view.GestureDetector.SimpleOnGestureListener() {
                override fun onDoubleTap(e: android.view.MotionEvent): Boolean {
                    if (currentScale > 1.2f) {
                        animateZoomTo(1f, 0f, 0f)
                    } else {
                        val targetScale = 2.75f
                        val dx = e.x - imgView.width / 2f
                        val dy = e.y - imgView.height / 2f
                        val maxTx = (imgView.width * (targetScale - 1f)) / 2f
                        val maxTy = (imgView.height * (targetScale - 1f)) / 2f
                        val targetTx = (-dx * (targetScale - 1f)).coerceIn(-maxTx, maxTx)
                        val targetTy = (-dy * (targetScale - 1f)).coerceIn(-maxTy, maxTy)
                        animateZoomTo(targetScale, targetTx, targetTy)
                    }
                    return true
                }
            }
        )

        imgView.setOnTouchListener { _, event ->
            scaleDetector.onTouchEvent(event)
            gestureDetector.onTouchEvent(event)
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    zoomAnimator?.cancel()
                    activePointerId = event.getPointerId(0)
                    lastTouchX = event.x
                    lastTouchY = event.y
                    isDragging = true
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    if (isDragging && !scaleDetector.isInProgress && currentScale > 1f) {
                        val idx = event.findPointerIndex(activePointerId)
                        if (idx >= 0) {
                            val x = event.getX(idx)
                            val y = event.getY(idx)
                            translateX += x - lastTouchX
                            translateY += y - lastTouchY
                            applyTransform(clamp = true)
                            lastTouchX = x
                            lastTouchY = y
                        }
                    }
                }
                android.view.MotionEvent.ACTION_POINTER_UP -> {
                    val pointerIndex = event.actionIndex
                    val pointerId = event.getPointerId(pointerIndex)
                    if (pointerId == activePointerId) {
                        val newIndex = if (pointerIndex == 0) 1 else 0
                        activePointerId = event.getPointerId(newIndex)
                        lastTouchX = event.getX(newIndex)
                        lastTouchY = event.getY(newIndex)
                    }
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    activePointerId = android.view.MotionEvent.INVALID_POINTER_ID
                    isDragging = false
                    if (currentScale < 1f) {
                        animateZoomTo(1f, 0f, 0f, 200L)
                    }
                }
            }
            true
        }

        val infoTv = TextView(this).apply {
            text = "جارِ تحميل المرفق..."
            setTextColor(Color.parseColor("#CBD5E1"))
            textSize = 13f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) }
        }
        root.addView(imgView)
        root.addView(infoTv)

        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(Palette.SURFACE_ALT, 14f, Palette.BORDER, 1)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(10)
            }
        }
        bottomBar.addView(makeChip("مشاركة", "#25D366", null, "#FFFFFF", null, 11, 12f, 6, 10, 10f).root.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
            setOnClickListener {
                uiScope.launch {
                    val bytes = currentBytes ?: repo.fetchAttachmentBytes(url)
                    if (bytes == null || bytes.isEmpty()) {
                        Toast.makeText(this@MainActivity, "تعذر تحميل الملف للمشاركة", Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    currentBytes = bytes
                    shareAttachmentViaChooser(url, bytes, index)
                }
            }
        })
        bottomBar.addView(makeChip("Lens", "#7C3AED", null, "#FFFFFF", null, 11, 12f, 6, 10, 10f).root.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
            setOnClickListener {
                uiScope.launch {
                    val bytes = currentBytes ?: repo.fetchAttachmentBytes(url)
                    if (bytes == null || bytes.isEmpty()) {
                        Toast.makeText(this@MainActivity, "تعذر تحميل الصورة لفتح Lens", Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    currentBytes = bytes
                    openAttachmentInLensOrTranslate(url, bytes, index)
                }
            }
        })
        bottomBar.addView(makeChip("حفظ", "#10B981", null, "#FFFFFF", null, 11, 12f, 6, 10, 10f).root.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
            setOnClickListener {
                uiScope.launch {
                    val bytes = currentBytes ?: repo.fetchAttachmentBytes(url)
                    if (bytes == null || bytes.isEmpty()) {
                        Toast.makeText(this@MainActivity, "تعذر تحميل الملف للحفظ", Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    currentBytes = bytes
                    val savedPath = kotlinx.coroutines.withContext(Dispatchers.IO) {
                        saveAttachmentToDevice(url, bytes, index)
                    }
                    if (savedPath != null) {
                        Toast.makeText(this@MainActivity, "تم حفظ الملف في: $savedPath", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(this@MainActivity, "فشل حفظ الملف على الجهاز", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        })
        bottomBar.addView(makeChip("متصفح", Palette.BLUE, null, "#FFFFFF", null, 11, 12f, 6, 10, 10f).root.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) {
                    Toast.makeText(this@MainActivity, "تعذر فتح الرابط", Toast.LENGTH_SHORT).show()
                }
            }
        })
        root.addView(bottomBar)
        dlg.setContentView(root)
        dlg.show()

        uiScope.launch {
            val bytes = preloadedBytes ?: repo.fetchAttachmentBytes(url)
            currentBytes = bytes
            val bmp = if (bytes != null && bytes.isNotEmpty()) {
                kotlinx.coroutines.withContext(Dispatchers.Default) {
                    try { android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) } catch (_: Exception) { null }
                }
            } else null
            if (bmp != null) {
                imgView.setImageBitmap(bmp)
                infoTv.visibility = View.GONE
            } else {
                infoTv.text = "هذا المرفق ليس صورة أو تعذر عرضه داخل التطبيق.\nاستخدم زر (حفظ) أو (متصفح)."
            }
        }
    }

    private fun openAttachmentInLensOrTranslate(url: String, bytes: ByteArray, index: Int) {
        val (sheet, box) = createBottomSheet(
            "قراءة وترجمة المرفق #$index",
            "استخراج النص وترجمته داخل التطبيق"
        )

        val statusTv = TextView(this).apply {
            text = "جارِ قراءة النص من الصورة..."
            setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
            textSize = 12.5f
            setPadding(0, dp(4), 0, dp(8))
        }
        box.addView(statusTv)

        var showArabicTab = true
        val tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        }
        val arTabChip = makeChip("الترجمة العربية", "#10B981", null, "#FFFFFF", null, 12, 12f, 8, 8, 9f)
        val rawTabChip = makeChip("النص الأصلي", Palette.SURFACE_ALT, Palette.BORDER, Palette.TEXT_SECONDARY, null, 12, 12f, 8, 8, 9f)
        tabRow.addView(arTabChip.root.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
        })
        tabRow.addView(rawTabChip.root.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        box.addView(tabRow)

        val scroll = android.widget.ScrollView(this).apply {
            isNestedScrollingEnabled = true
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_ALWAYS
            val h = (resources.displayMetrics.heightPixels * 0.55f).toInt().coerceAtLeast(dp(360))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h)
            setOnTouchListener { v, event ->
                if (event.action == android.view.MotionEvent.ACTION_DOWN || event.action == android.view.MotionEvent.ACTION_MOVE) {
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                }
                false
            }
        }
        val contentCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val translatedTv = TextView(this).apply {
            text = "جارِ الترجمة..."
            setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
            textSize = 13.5f
            setLineSpacing(dpF(4f), 1f)
            setTextIsSelectable(true)
            background = roundedBg(Palette.SURFACE_ALT, 10f, Palette.BORDER, 1)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val extractedTv = TextView(this).apply {
            text = "جارِ قراءة النص..."
            setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
            textSize = 12.5f
            setLineSpacing(dpF(3f), 1f)
            setTextIsSelectable(true)
            background = roundedBg(Palette.SURFACE_ALT, 10f, Palette.BORDER, 1)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        contentCol.addView(translatedTv)
        contentCol.addView(extractedTv)

        fun updateTabUi() {
            if (showArabicTab) {
                translatedTv.visibility = View.VISIBLE
                extractedTv.visibility = View.GONE
                arTabChip.root.background = roundedBg("#10B981", 9f, null, 0)
                arTabChip.label.setTextColor(Color.WHITE)
                rawTabChip.root.background = roundedBg(Palette.SURFACE_ALT, 9f, Palette.BORDER, 1)
                rawTabChip.label.setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
            } else {
                translatedTv.visibility = View.GONE
                extractedTv.visibility = View.VISIBLE
                rawTabChip.root.background = roundedBg(Palette.BLUE, 9f, null, 0)
                rawTabChip.label.setTextColor(Color.WHITE)
                arTabChip.root.background = roundedBg(Palette.SURFACE_ALT, 9f, Palette.BORDER, 1)
                arTabChip.label.setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
            }
            scroll.scrollTo(0, 0)
        }

        arTabChip.root.setOnClickListener {
            showArabicTab = true
            updateTabUi()
        }
        rawTabChip.root.setOnClickListener {
            showArabicTab = false
            updateTabUi()
        }

        scroll.addView(contentCol)
        box.addView(scroll)

        var rawText = ""
        var arabicText = ""

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(10)
            }
        }
        btnRow.addView(makeChip("نسخ النص", Palette.BLUE, null, "#FFFFFF", "copy", 11, 11.5f, 6, 9, 9f).root.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
            setOnClickListener {
                if (rawText.isNotBlank()) {
                    copyToClipboard("ExtractedText", rawText)
                    Toast.makeText(this@MainActivity, "تم نسخ النص الأصلي", Toast.LENGTH_SHORT).show()
                }
            }
        })
        btnRow.addView(makeChip("نسخ الترجمة", "#10B981", null, "#FFFFFF", "copy", 11, 11.5f, 6, 9, 9f).root.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
            setOnClickListener {
                if (arabicText.isNotBlank()) {
                    copyToClipboard("TranslatedText", arabicText)
                    Toast.makeText(this@MainActivity, "تم نسخ الترجمة العربية", Toast.LENGTH_SHORT).show()
                }
            }
        })
        btnRow.addView(makeChip("إغلاق", Palette.SURFACE_ELEV, Palette.BORDER, Palette.TEXT_SECONDARY, null, 11, 11.5f, 6, 9, 9f).root.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.7f)
            setOnClickListener { sheet.dismiss() }
        })
        val lensRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            }
        }
        lensRow.addView(makeChip("Google Lens", "#4F46E5", null, "#FFFFFF", "external", 12, 12f, 6, 9, 9f).root.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
            setOnClickListener {
                try {
                    val dir = java.io.File(cacheDir, "shared_images").apply { mkdirs() }
                    val file = java.io.File(dir, "nafis_lens_$index.jpg")
                    file.writeBytes(bytes)
                    val uri = androidx.core.content.FileProvider.getUriForFile(
                        this@MainActivity,
                        "$packageName.fileprovider",
                        file
                    )
                    val lensIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/jpeg"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        setPackage("com.google.ar.lens")
                    }
                    try {
                        startActivity(lensIntent)
                    } catch (_: Exception) {
                        val googleIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "image/jpeg"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            setPackage("com.google.android.googlequicksearchbox")
                        }
                        try {
                            startActivity(googleIntent)
                        } catch (_: Exception) {
                            val chooser = Intent.createChooser(
                                Intent(Intent.ACTION_SEND).apply {
                                    type = "image/jpeg"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                },
                                "فتح الصورة في Google Lens"
                            )
                            startActivity(chooser)
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.w("MainActivity", "Failed to open attachment in Google Lens", e)
                    Toast.makeText(this@MainActivity, "تعذر فتح الصورة في Google Lens", Toast.LENGTH_SHORT).show()
                }
            }
        })

        fun formatGeminiText(raw: String): CharSequence {
            val sb = android.text.SpannableStringBuilder()
            val lines = raw.lines()
            val headingPrefixes = listOf("📝", "🔬", "🧠", "🩺", "📋", "⚠️", "💡", "1)", "2)", "3)", "4)", "5)", "6)")
            lines.forEachIndexed { idx, line ->
                val start = sb.length
                val trimmed = line.trim()
                sb.append(line)
                val end = sb.length
                when {
                    headingPrefixes.any { trimmed.startsWith(it) } -> {
                        sb.setSpan(
                            android.text.style.ForegroundColorSpan(Color.parseColor("#34D399")),
                            start, end, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                        )
                        sb.setSpan(
                            android.text.style.StyleSpan(Typeface.BOLD),
                            start, end, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                        )
                        sb.setSpan(
                            android.text.style.RelativeSizeSpan(1.06f),
                            start, end, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                        )
                    }
                    trimmed.startsWith("س:") -> {
                        sb.setSpan(
                            android.text.style.ForegroundColorSpan(Color.parseColor("#38BDF8")),
                            start, end, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                        )
                        sb.setSpan(
                            android.text.style.StyleSpan(Typeface.BOLD),
                            start, end, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                        )
                    }
                    trimmed.startsWith("ج:") -> {
                        val labelEnd = (start + line.indexOf("ج:") + 2).coerceAtMost(end)
                        sb.setSpan(
                            android.text.style.ForegroundColorSpan(Color.parseColor("#C4B5FD")),
                            start, labelEnd, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                        )
                        sb.setSpan(
                            android.text.style.StyleSpan(Typeface.BOLD),
                            start, labelEnd, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                        )
                    }
                    trimmed.startsWith("────") -> {
                        sb.setSpan(
                            android.text.style.ForegroundColorSpan(Color.parseColor("#475569")),
                            start, end, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                        )
                    }
                }
                if (idx < lines.lastIndex) sb.append('\n')
            }
            return sb
        }

        fun executeWithAgent(
            label: String,
            gemKeysToUse: String,
            provToUse: String,
            bkKeysToUse: String
        ) {
            statusTv.text = "جارِ تحليل الريكوست بواسطة ($label)..."
            statusTv.setTextColor(Color.parseColor("#C4B5FD"))
            showArabicTab = true
            updateTabUi()
            translatedTv.text = "جارِ التحليل الطبي بواسطة $label..."
            uiScope.launch {
                try {
                    val concise = prefs.getBoolean("ai_concise_mode", false)
                    val analysis = GeminiAnalyzer.analyzeAttachment(
                        gemKeysToUse,
                        bytes,
                        rawText,
                        provToUse,
                        bkKeysToUse,
                        concise
                    )
                    arabicText = analysis
                    translatedTv.text = formatGeminiText(analysis)
                    statusTv.text = "تم التحليل بواسطة $label بنجاح ✨"
                    statusTv.setTextColor(Color.parseColor("#34D399"))
                    scroll.scrollTo(0, 0)
                } catch (e: Exception) {
                    android.util.Log.w("MainActivity", "AI analysis failed ($label)", e)
                    translatedTv.text = "تعذر التحليل ($label): ${e.message ?: "خطأ غير معروف"}"
                    statusTv.text = "فشل التحليل عبر $label"
                    statusTv.setTextColor(Color.parseColor(Palette.RED_TEXT))
                }
            }
        }

        fun runGeminiAnalysis(apiKey: String) {
            val allGemKeys = GeminiAnalyzer.parseKeys(apiKey.ifBlank { prefs.getString("gemini_api_key", "").orEmpty() })
            val orKeys = prefs.getString("ai_openrouter_keys", "").orEmpty().trim()
            val gqKeys = prefs.getString("ai_groq_keys", "").orEmpty().trim()
            val oaKeys = prefs.getString("ai_openai_keys", "").orEmpty().trim()
            val fallbackProv = prefs.getString("ai_backup_provider", "OPENROUTER").orEmpty()
            val fallbackKey = prefs.getString("ai_backup_key", "").orEmpty().trim()

            val options = mutableListOf<Triple<String, String, () -> Unit>>()
            options.add(Triple("تلقائي (Gemini ← الاحتياطي)", "يبدّل تلقائياً بين المفاتيح المتاحة") {
                executeWithAgent("تلقائي", allGemKeys.joinToString("\n"), fallbackProv, fallbackKey)
            })
            allGemKeys.forEachIndexed { idx, singleKey ->
                val preview = singleKey.take(10) + "..."
                options.add(Triple("Gemini #${idx + 1}", preview) {
                    executeWithAgent("Gemini #${idx + 1}", singleKey, "OPENROUTER", "")
                })
            }
            if (orKeys.isNotBlank()) {
                options.add(Triple("OpenRouter", "موديلات مجانية مع تبديل تلقائي") {
                    executeWithAgent("OpenRouter", "", "OPENROUTER", orKeys)
                })
            }
            if (gqKeys.isNotBlank()) {
                options.add(Triple("Groq", "سريع — llama-3.2-vision") {
                    executeWithAgent("Groq", "", "GROQ", gqKeys)
                })
            }
            if (oaKeys.isNotBlank()) {
                options.add(Triple("OpenAI", "gpt-4o-mini") {
                    executeWithAgent("OpenAI", "", "OPENAI", oaKeys)
                })
            }

            if (options.size <= 2) {
                options.first().third.invoke()
                return
            }

            val (pickSheet, pickBox) = createBottomSheet(
                "اختر Agent / مفتاح التحليل ✨",
                "اختر المزوّد أو المفتاح الذي تريد استخدامه لتحليل هذه الصورة"
            )
            options.forEach { (title, sub, action) ->
                pickBox.addView(makeSheetOptionRow(title, sub, iconKind = "chat", iconColor = Palette.PURPLE_TEXT) {
                    pickSheet.dismiss()
                    action()
                })
            }
            pickBox.addView(makeSheetOptionRow("إدارة المفاتيح 🔑", "إضافة أو تعديل أو اختبار مفاتيح AI", iconKind = "gear", iconColor = Palette.TEAL_TEXT) {
                pickSheet.dismiss()
                showAiKeysSettingsSheet()
            })
            pickSheet.show()
        }

        fun showAiKeysSheet(autoRunAfterSave: Boolean = false) {
            val (kSheet, kBox) = createBottomSheet(
                "إعدادات مفاتيح AI 🔑",
                "يمكنك إضافة أكثر من مفتاح Gemini (كل مفتاح في سطر) + مزوّد AI احتياطي"
            )
            val gemLabel = TextView(this@MainActivity).apply {
                text = "مفاتيح Gemini API (كل مفتاح في سطر)"
                setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, dp(2), 0, dp(4))
            }
            val gemInput = EditText(this@MainActivity).apply {
                setText(prefs.getString("gemini_api_key", "").orEmpty())
                hint = "AIzaSy...\nAIzaSy..."
                setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
                setHintTextColor(Color.parseColor(Palette.TEXT_MUTED))
                textSize = 12.5f
                minLines = 2
                maxLines = 5
                gravity = Gravity.TOP or Gravity.START
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = roundedBg(Palette.SURFACE_ALT, 10f, Palette.BORDER_LIGHT, 1)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(12)
                }
            }
            kBox.addView(gemLabel)
            kBox.addView(gemInput)

            var selectedProvider = prefs.getString("ai_backup_provider", "OPENROUTER").orEmpty().ifBlank { "OPENROUTER" }
            val provLabel = TextView(this@MainActivity).apply {
                text = "مزوّد AI احتياطي (يعمل تلقائياً عند فشل Gemini)"
                setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 0, 0, dp(6))
            }
            kBox.addView(provLabel)

            val provRow = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                }
            }
            val provChips = mutableMapOf<String, ActionChip>()
            fun refreshProvChips() {
                provChips.forEach { (id, chip) ->
                    val active = id == selectedProvider
                    chip.root.background = roundedBg(if (active) "#7C3AED" else Palette.SURFACE_ELEV, 8f, if (active) null else Palette.BORDER_LIGHT, 1)
                    chip.label.setTextColor(Color.parseColor(if (active) "#FFFFFF" else Palette.TEXT_SECONDARY))
                }
            }
            listOf("OPENROUTER" to "OpenRouter", "GROQ" to "Groq", "OPENAI" to "OpenAI").forEachIndexed { i, (id, label) ->
                val ch = makeChip(label, Palette.SURFACE_ELEV, Palette.BORDER_LIGHT, Palette.TEXT_SECONDARY, null, 11, 11.5f, 8, 7, 8f)
                provChips[id] = ch
                provRow.addView(ch.root.apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (i < 2) marginEnd = dp(6)
                    }
                    setOnClickListener {
                        selectedProvider = id
                        refreshProvChips()
                    }
                })
            }
            refreshProvChips()
            kBox.addView(provRow)

            val bkInput = EditText(this@MainActivity).apply {
                setText(prefs.getString("ai_backup_key", "").orEmpty())
                hint = "sk-or-... أو gsk_... أو sk-..."
                setSingleLine(true)
                setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
                setHintTextColor(Color.parseColor(Palette.TEXT_MUTED))
                textSize = 12.5f
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = roundedBg(Palette.SURFACE_ALT, 10f, Palette.BORDER_LIGHT, 1)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(10)
                }
            }
            kBox.addView(bkInput)

            val testResultTv = TextView(this@MainActivity).apply {
                textSize = 12f
                setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
                visibility = View.GONE
                setPadding(0, 0, 0, dp(8))
            }
            kBox.addView(testResultTv)

            val kBtnRow = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            val saveBtn = makeChip(if (autoRunAfterSave) "حفظ وتحليل" else "حفظ", "#10B981", null, "#FFFFFF", null, 12, 12.5f, 8, 9, 9f).apply {
                root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f).apply { marginEnd = dp(6) }
            }
            val testBtn = makeChip("اختبار الكل", "#7C3AED", null, "#FFFFFF", null, 12, 12f, 8, 9, 9f).apply {
                root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
            }
            val closeBtn = makeChip("إلغاء", Palette.SURFACE_ELEV, Palette.BORDER, Palette.TEXT_SECONDARY, null, 12, 12f, 8, 9, 9f).apply {
                root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.7f)
            }
            kBtnRow.addView(saveBtn.root)
            kBtnRow.addView(testBtn.root)
            kBtnRow.addView(closeBtn.root)
            kBox.addView(kBtnRow)

            closeBtn.root.setOnClickListener { kSheet.dismiss() }
            saveBtn.root.setOnClickListener {
                val gk = gemInput.text.toString().trim()
                val bk = bkInput.text.toString().trim()
                prefs.edit()
                    .putString("gemini_api_key", gk)
                    .putString("ai_backup_provider", selectedProvider)
                    .putString("ai_backup_key", bk)
                    .apply()
                Toast.makeText(this@MainActivity, "تم حفظ مفاتيح AI بنجاح", Toast.LENGTH_SHORT).show()
                kSheet.dismiss()
                if (autoRunAfterSave && (gk.isNotEmpty() || bk.isNotEmpty())) {
                    runGeminiAnalysis(gk)
                }
            }
            testBtn.root.setOnClickListener {
                val gk = gemInput.text.toString().trim()
                val bk = bkInput.text.toString().trim()
                testResultTv.visibility = View.VISIBLE
                testResultTv.text = "جارِ اختبار المفاتيح..."
                testResultTv.setTextColor(Color.parseColor("#C4B5FD"))
                uiScope.launch {
                    val (ok, msg) = GeminiAnalyzer.testApiKeys(gk, selectedProvider, bk)
                    testResultTv.text = msg
                    testResultTv.setTextColor(Color.parseColor(if (ok) "#34D399" else Palette.RED_TEXT))
                }
            }
            kSheet.show()
        }

        val geminiChip = makeChip("تحليل بـ Gemini ✨", "#7C3AED", null, "#FFFFFF", null, 12, 12f, 6, 9, 9f)
        lensRow.addView(geminiChip.root.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f)
            setOnClickListener {
                val savedKey = prefs.getString("gemini_api_key", "").orEmpty().trim()
                val backupKey = prefs.getString("ai_backup_key", "").orEmpty().trim()
                if (savedKey.isNotEmpty() || backupKey.isNotEmpty()) {
                    runGeminiAnalysis(savedKey)
                } else {
                    showAiKeysSettingsSheet(onSaved = { runGeminiAnalysis(prefs.getString("gemini_api_key", "").orEmpty()) })
                }
            }
            setOnLongClickListener {
                showAiKeysSettingsSheet(onSaved = null)
                true
            }
        })
        val shareImgChip = makeChip("إرسال صورة", "#0EA5E9", null, "#FFFFFF", "share", 11, 11.5f, 6, 9, 9f)
        lensRow.addView(shareImgChip.root.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.95f).apply { marginStart = dp(6) }
            setOnClickListener {
                try {
                    val dir = java.io.File(cacheDir, "shared_images").apply { mkdirs() }
                    val file = java.io.File(dir, "nafis_attachment_$index.jpg")
                    file.writeBytes(bytes)
                    val uri = androidx.core.content.FileProvider.getUriForFile(
                        this@MainActivity,
                        "$packageName.fileprovider",
                        file
                    )
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/jpeg"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(sendIntent, "إرسال صورة المرفق #$index"))
                } catch (e: Exception) {
                    android.util.Log.w("MainActivity", "Failed to share attachment image", e)
                    Toast.makeText(this@MainActivity, "تعذر مشاركة الصورة", Toast.LENGTH_SHORT).show()
                }
            }
        })
        box.addView(lensRow)

        val askRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            }
        }
        val askChip = makeChip("اسأل Gemini عن الفحص 💬", "#0D9488", null, "#FFFFFF", "chat", 12, 12f, 8, 9, 9f)
        askRow.addView(askChip.root.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                val savedKey = prefs.getString("gemini_api_key", "").orEmpty().trim()
                if (savedKey.isEmpty()) {
                    Toast.makeText(this@MainActivity, "أضف مفتاح Gemini أولاً عبر زر (تحليل بـ Gemini ✨)", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val (qSheet, qBox) = createBottomSheet(
                    "اسأل Gemini عن الفحص 💬",
                    "اختر سؤالاً سريعاً أو اكتب سؤالك عن الأمراض، الهيستوري، أو البروتوكول"
                )

                val qInput = EditText(this@MainActivity).apply {
                    hint = "مثلاً: اشرح الأمراض والهيستوري بالتفصيل..."
                    setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
                    setHintTextColor(Color.parseColor(Palette.TEXT_MUTED))
                    textSize = 14f
                    minLines = 3
                    maxLines = 5
                    gravity = Gravity.TOP or Gravity.START
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    background = roundedBg(Palette.SURFACE_ALT, 10f, Palette.BORDER_LIGHT, 1)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(10)
                    }
                }

                val quickScroll = android.widget.HorizontalScrollView(this@MainActivity).apply {
                    isHorizontalScrollBarEnabled = false
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(12)
                    }
                }
                val quickRow = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                }
                listOf(
                    "اشرح الأمراض والهيستوري" to "اشرح لي الأمراض والتاريخ المرضي (الهيستوري) المكتوب في الريكوست بالتفصيل وبأسلوب مبسط.",
                    "هل يحتاج صبغة؟" to "هل هذا الفحص يحتاج صبغة أم لا؟ وما الاحتياطات أو التحاليل المطلوبة قبلها؟",
                    "أهم الـ sequences" to "ما هي أهم الـ sequences والبروتوكول الموصى به لتصوير هذه الحالة؟"
                ).forEach { (label, fullQ) ->
                    val chip = makeChip(label, Palette.SURFACE_ELEV, Palette.BORDER_LIGHT, Palette.TEAL_TEXT, null, 11, 11.5f, 10, 6, 16f)
                    quickRow.addView(chip.root.apply {
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            marginEnd = dp(6)
                        }
                        setOnClickListener {
                            qInput.setText(fullQ)
                            qInput.setSelection(fullQ.length)
                        }
                    })
                }
                quickScroll.addView(quickRow)
                qBox.addView(quickScroll)
                qBox.addView(qInput)

                val qBtnRow = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                }
                val sendBtn = makeChip("إرسال السؤال", "#0D9488", null, "#FFFFFF", "chat", 12, 13f, 8, 10, 10f).apply {
                    root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f).apply { marginEnd = dp(6) }
                }
                val cancelBtn = makeChip("إلغاء", Palette.SURFACE_ELEV, Palette.BORDER, Palette.TEXT_SECONDARY, null, 12, 12.5f, 8, 10, 10f).apply {
                    root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f)
                }
                qBtnRow.addView(sendBtn.root)
                qBtnRow.addView(cancelBtn.root)
                qBox.addView(qBtnRow)

                cancelBtn.root.setOnClickListener { qSheet.dismiss() }
                sendBtn.root.setOnClickListener {
                    val q = qInput.text.toString().trim()
                    if (q.isEmpty()) {
                        Toast.makeText(this@MainActivity, "اكتب سؤالك أولاً", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    qSheet.dismiss()
                    statusTv.text = "جارِ الإجابة بواسطة Gemini..."
                    statusTv.setTextColor(Color.parseColor("#5EEAD4"))
                    showArabicTab = true
                    updateTabUi()
                    uiScope.launch {
                        try {
                            val prev = arabicText
                            val backupProvider = prefs.getString("ai_backup_provider", "OPENROUTER").orEmpty()
                            val backupKey = prefs.getString("ai_backup_key", "").orEmpty().trim()
                            val answer = GeminiAnalyzer.askQuestion(savedKey, bytes, prev, q, backupProvider, backupKey)
                            val combined = if (prev.isNotBlank()) {
                                "$prev\n\n────────────\nس: $q\nج: $answer"
                            } else {
                                "س: $q\nج: $answer"
                            }
                            arabicText = combined
                            translatedTv.text = formatGeminiText(combined)
                            statusTv.text = "تمت الإجابة بواسطة Gemini ✨"
                            statusTv.setTextColor(Color.parseColor("#34D399"))
                            scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
                        } catch (e: Exception) {
                            android.util.Log.w("MainActivity", "Gemini Q&A failed", e)
                            statusTv.text = "تعذر الرد: ${e.message ?: "خطأ غير معروف"}"
                            statusTv.setTextColor(Color.parseColor(Palette.RED_TEXT))
                        }
                    }
                }
                qSheet.show()
            }
        })
        box.addView(askRow)
        box.addView(btnRow)
        sheet.behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
        sheet.behavior.skipCollapsed = true
        sheet.behavior.isDraggable = false
        sheet.show()

        uiScope.launch {
            try {
                val bmp = kotlinx.coroutines.withContext(Dispatchers.Default) {
                    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }
                if (bmp == null) {
                    statusTv.text = "تعذر قراءة الصورة (ربما ملف PDF)."
                    extractedTv.text = "لا يوجد نص مستخرج."
                    translatedTv.text = "—"
                    return@launch
                }

                rawText = InAppOcrTranslator.extractText(bmp)
                if (rawText.isBlank()) {
                    statusTv.text = "لم يتم العثور على نص واضح في الصورة."
                    extractedTv.text = "—"
                    translatedTv.text = "—"
                    return@launch
                }

                extractedTv.text = rawText
                statusTv.text = "تم استخراج النص • جارِ الترجمة للعربية..."

                arabicText = try {
                    InAppOcrTranslator.translateToArabic(rawText)
                } catch (_: Exception) {
                    ""
                }

                if (arabicText.isNotBlank()) {
                    translatedTv.text = arabicText
                    statusTv.text = "تم الاستخراج والترجمة بنجاح ✅"
                } else {
                    translatedTv.text = "تعذرت الترجمة حالياً — تأكد من الاتصال بالإنترنت."
                    statusTv.text = "تم استخراج النص بنجاح (تعذرت الترجمة)."
                }
            } catch (_: Exception) {
                statusTv.text = "حدث خطأ أثناء قراءة النص من الصورة."
                extractedTv.text = "—"
                translatedTv.text = "—"
            }
        }
    }

    private fun shareAttachmentViaChooser(url: String, bytes: ByteArray, index: Int) {
        try {
            val cleanPath = url.substringBefore("?").lowercase(Locale.ENGLISH)
            val ext = when {
                cleanPath.endsWith(".pdf") -> "pdf"
                cleanPath.endsWith(".png") -> "png"
                cleanPath.endsWith(".webp") -> "webp"
                cleanPath.endsWith(".gif") -> "gif"
                else -> "jpg"
            }
            val mime = when (ext) {
                "pdf" -> "application/pdf"
                "png" -> "image/png"
                "webp" -> "image/webp"
                "gif" -> "image/gif"
                else -> "image/jpeg"
            }
            val dir = java.io.File(cacheDir, "exports").apply { mkdirs() }
            val file = java.io.File(dir, "nafis_att_${System.currentTimeMillis()}_$index.$ext")
            file.writeBytes(bytes)
            val uri = androidx.core.content.FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)

            fun buildShareIntent(): Intent {
                return Intent(Intent.ACTION_SEND).apply {
                    type = mime
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = android.content.ClipData.newRawUri("attachment", uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }

            val (sheet, box) = createBottomSheet("مشاركة المرفق #$index", "اختر مكان المشاركة")
            box.addView(makeSheetOptionRow("مشاركة عبر واتساب", iconKind = "chat", iconColor = "#25D366") {
                sheet.dismiss()
                try {
                    startActivity(buildShareIntent().apply { setPackage("com.whatsapp") })
                } catch (_: Exception) {
                    startActivity(Intent.createChooser(buildShareIntent(), "مشاركة المرفق"))
                }
            })
            box.addView(makeSheetOptionRow("مشاركة عبر تطبيق آخر", iconKind = "share", iconColor = Palette.BLUE_TEXT) {
                sheet.dismiss()
                startActivity(Intent.createChooser(buildShareIntent(), "مشاركة المرفق"))
            })
            sheet.show()
        } catch (_: Exception) {
            Toast.makeText(this, "تعذر تجهيز الملف للمشاركة", Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveAttachmentToDevice(url: String, bytes: ByteArray, index: Int): String? {
        return try {
            val cleanPath = url.substringBefore("?").lowercase(Locale.ENGLISH)
            val ext = when {
                cleanPath.endsWith(".pdf") -> "pdf"
                cleanPath.endsWith(".png") -> "png"
                cleanPath.endsWith(".webp") -> "webp"
                cleanPath.endsWith(".gif") -> "gif"
                else -> "jpg"
            }
            val mime = when (ext) {
                "pdf" -> "application/pdf"
                "png" -> "image/png"
                "webp" -> "image/webp"
                "gif" -> "image/gif"
                else -> "image/jpeg"
            }
            val fileName = "nafis_att_${System.currentTimeMillis()}_$index.$ext"
            val isImage = ext != "pdf"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(
                        android.provider.MediaStore.MediaColumns.RELATIVE_PATH,
                        if (isImage) "${android.os.Environment.DIRECTORY_PICTURES}/NafisMonitor"
                        else "${android.os.Environment.DIRECTORY_DOWNLOADS}/NafisMonitor"
                    )
                }
                val collection = if (isImage) {
                    android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                } else {
                    android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI
                }
                val uri = contentResolver.insert(collection, values) ?: return null
                contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return null
                if (isImage) "Pictures/NafisMonitor/$fileName" else "Downloads/NafisMonitor/$fileName"
            } else {
                val dir = getExternalFilesDir(
                    if (isImage) android.os.Environment.DIRECTORY_PICTURES
                    else android.os.Environment.DIRECTORY_DOWNLOADS
                ) ?: return null
                val out = java.io.File(dir, fileName)
                out.writeBytes(bytes)
                out.absolutePath
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun showShiftReportSheet() {
        val statusLabel = when (currentStatus) { 2 -> "غير مؤكدة"; 1 -> "مؤكدة"; else -> "الكل" }
        val (dialog, container) = createBottomSheet("تقرير الشيفت", "${selectedDateStr()} • $statusLabel")

        var useBold = prefs.getBoolean("rep_bold", true)
        var hideZeros = prefs.getBoolean("rep_hide_zeros", true)
        var showContrastBreakdown = prefs.getBoolean("rep_contrast_detail", true)
        var showExamBreakdown = prefs.getBoolean("rep_exam_breakdown", true)
        var showAmpoules = prefs.getBoolean("rep_ampoules", true)
        var techSignature = prefs.getString("rep_signature", "").orEmpty()

        val previewTv = TextView(this).apply {
            setTextColor(Color.parseColor(Palette.TEXT_PRIMARY)); textSize = 12.5f; setLineSpacing(dpF(2f), 1f)
            background = roundedBg(Palette.SURFACE_ALT, 10f, Palette.BORDER, 1); setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
        }

        fun buildReportText(): String {
            val totalExams = allCases.size
            val uniquePatients = allCases.map { it.patientId }.distinct().size
            val ampoules = allCases.filter { it.isContrastAmpoule }
            val ctAmpoules = ampoules.count { it.modality == "CT" }
            val mriAmpoules = ampoules.count { it.modality == "MRI" }
            val crAmpoules = ampoules.count { it.modality == "CR" }
            val otherAmpoules = ampoules.size - ctAmpoules - mriAmpoules - crAmpoules

            val mriAll = allCases.filter { it.modality == "MRI" }
            val mriScans = mriAll.filter { !it.isContrastAmpoule }
            val mriContrastPts = mriAll.filter { it.isContrast }.map { it.patientId }.toSet()
            val mriContrast = mriScans.count { it.isContrast || mriContrastPts.contains(it.patientId) }
            val mriPlain = mriScans.size - mriContrast

            val ctAll = allCases.filter { it.modality == "CT" }
            val ctScans = ctAll.filter { !it.isContrastAmpoule }
            val ctContrastPts = ctAll.filter { it.isContrast }.map { it.patientId }.toSet()
            val ctContrast = ctScans.count { it.isContrast || ctContrastPts.contains(it.patientId) }
            val ctPlain = ctScans.size - ctContrast

            val crAll = allCases.filter { it.modality == "CR" }
            val crScans = crAll.filter { !it.isContrastAmpoule }

            val dexaAll = allCases.filter { isDexaCase(it) }
            val dexaScans = dexaAll.filter { !it.isContrastAmpoule }

            val otherAll = allCases.filter { isOtherCase(it) }
            val otherScans = otherAll.filter { !it.isContrastAmpoule }

            val rlm = "\u200F"
            fun b(s: String) = if (useBold) "*$s*" else s
            fun StringBuilder.appendExamBreakdown(scans: List<RadiationCase>) {
                if (!showExamBreakdown || scans.isEmpty()) return
                val grouped = scans.groupingBy { it.examName.trim() }.eachCount().entries.sortedByDescending { it.value }
                for ((exam, count) in grouped) appendLine("${rlm}• $exam: ${b(count.toString())}")
                appendLine()
            }

            return buildString {
                appendLine("${rlm}📊 ${b("تقرير حالات الأشعة")} — ${selectedDateStr()}")
                appendLine("${rlm}الحالة: ${b(statusLabel)}")
                appendLine("────────────────")
                appendLine("${rlm}إجمالي الفحوصات: ${b(totalExams.toString())}")
                appendLine("${rlm}إجمالي المرضى: ${b(uniquePatients.toString())}")
                appendLine("────────────────")
                if (!hideZeros || mriAll.isNotEmpty()) {
                    val ampPart = if (mriAmpoules > 0) " [فحوصات: ${mriScans.size} + أمبولات: $mriAmpoules]" else ""
                    val detail = if (showContrastBreakdown) " (صبغة: $mriContrast | بدون: $mriPlain)" else ""
                    appendLine("${rlm}🧲 ${b("إجمالي الرنين (MRI): ${mriAll.size}")}$ampPart$detail")
                    appendExamBreakdown(mriScans)
                }
                if (!hideZeros || ctAll.isNotEmpty()) {
                    val ampPart = if (ctAmpoules > 0) " [فحوصات: ${ctScans.size} + أمبولات: $ctAmpoules]" else ""
                    val detail = if (showContrastBreakdown) " (صبغة: $ctContrast | بدون: $ctPlain)" else ""
                    appendLine("${rlm}🩻 ${b("إجمالي المقطعية (CT): ${ctAll.size}")}$ampPart$detail")
                    appendExamBreakdown(ctScans)
                }
                if (!hideZeros || crAll.isNotEmpty()) {
                    val ampPart = if (crAmpoules > 0) " [فحوصات: ${crScans.size} + أمبولات: $crAmpoules]" else ""
                    appendLine("${rlm}🦴 ${b("إجمالي العادية (CR): ${crAll.size}")}$ampPart")
                    appendExamBreakdown(crScans)
                }
                if (!hideZeros || dexaAll.isNotEmpty()) {
                    appendLine("${rlm}🦴 ${b("هشاشة العظام (DEXA): ${dexaAll.size}")}")
                    appendExamBreakdown(dexaScans)
                }
                if (otherAll.isNotEmpty()) {
                    appendLine("${rlm}• ${b("فحوصات أخرى: ${otherAll.size}")}")
                    appendExamBreakdown(otherScans)
                }
                if (showAmpoules && (!hideZeros || ampoules.isNotEmpty())) {
                    val parts = mutableListOf<String>()
                    if (!hideZeros || mriAmpoules > 0) parts.add("رنين: $mriAmpoules")
                    if (!hideZeros || ctAmpoules > 0) parts.add("مقطعية: $ctAmpoules")
                    if (crAmpoules > 0) parts.add("عادية: $crAmpoules")
                    if (otherAmpoules > 0) parts.add("أخرى: $otherAmpoules")
                    val sub = if (parts.isNotEmpty()) " (${parts.joinToString(" | ")})" else ""
                    appendLine("────────────────")
                    appendLine("${rlm}💉 أمبولات الصبغة: ${b(ampoules.size.toString())}$sub")
                }
                if (techSignature.isNotBlank()) { appendLine("────────────────"); append("${rlm}$techSignature") }
            }.trim()
        }

        val togglesScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) } }
        val togglesRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        togglesScroll.addView(togglesRow)

        fun refreshTogglesAndPreview() {
            togglesRow.removeAllViews()
            fun addToggle(label: String, active: Boolean, onTap: () -> Unit) {
                togglesRow.addView(makeChip(if (active) "✓ $label" else label, if (active) Palette.BLUE_SOFT_BG else Palette.SURFACE_ALT, if (active) Palette.BLUE_SOFT_BORDER else Palette.BORDER, if (active) Palette.BLUE_TEXT else Palette.TEXT_SECONDARY, null, 11, 11f, 9, 6, 14f).root.apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(5) }
                    setOnClickListener { onTap(); refreshTogglesAndPreview() }
                })
            }
            addToggle("تفصيل الفحوصات", showExamBreakdown) { showExamBreakdown = !showExamBreakdown; prefs.edit().putBoolean("rep_exam_breakdown", showExamBreakdown).apply() }
            addToggle("عريض *Bold*", useBold) { useBold = !useBold; prefs.edit().putBoolean("rep_bold", useBold).apply() }
            addToggle("إخفاء الأصفار", hideZeros) { hideZeros = !hideZeros; prefs.edit().putBoolean("rep_hide_zeros", hideZeros).apply() }
            addToggle("تفصيل الصبغة", showContrastBreakdown) { showContrastBreakdown = !showContrastBreakdown; prefs.edit().putBoolean("rep_contrast_detail", showContrastBreakdown).apply() }
            addToggle("الأمبولات", showAmpoules) { showAmpoules = !showAmpoules; prefs.edit().putBoolean("rep_ampoules", showAmpoules).apply() }
            addToggle(if (techSignature.isBlank()) "+ توقيع" else "تعديل التوقيع", techSignature.isNotBlank()) {
                val input = EditText(this).apply { setText(techSignature); setTextColor(Color.parseColor(Palette.TEXT_PRIMARY)); background = roundedBg(Palette.SURFACE_ALT, 8f, Palette.BORDER, 1); setPadding(dp(12), dp(10), dp(12), dp(10)) }
                val wrap = LinearLayout(this).apply { setPadding(dp(16), dp(10), dp(16), dp(6)); addView(input) }
                AlertDialog.Builder(this).setTitle("توقيع التقرير").setView(wrap)
                    .setPositiveButton("حفظ") { _, _ -> techSignature = input.text.toString().trim(); prefs.edit().putString("rep_signature", techSignature).apply(); refreshTogglesAndPreview() }
                    .setNeutralButton("مسح") { _, _ -> techSignature = ""; prefs.edit().putString("rep_signature", "").apply(); refreshTogglesAndPreview() }
                    .setNegativeButton("إلغاء", null).show()
            }
            previewTv.text = buildReportText()
        }

        container.addView(togglesScroll); container.addView(previewTv); refreshTogglesAndPreview()

        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnRow.addView(makeChip("واتساب", Palette.TEAL, null, "#FFFFFF", "chat", 12, 11.5f, 5, 10, 9f).root.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f).apply { marginEnd = dp(5) }
            setOnClickListener { dialog.dismiss(); sendViaWhatsApp(buildReportText()) }
        })
        btnRow.addView(makeChip("صورة", Palette.BLUE, null, "#FFFFFF", "report", 12, 11.5f, 5, 10, 9f).root.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f).apply { marginEnd = dp(5) }
            setOnClickListener { ProTools.shareReportAsImage(this@MainActivity, "تقرير حالات الأشعة", "${selectedDateStr()} • $statusLabel", buildReportText()) }
        })
        btnRow.addView(makeChip("Excel", Palette.GREEN, null, "#FFFFFF", "copy", 12, 11f, 4, 10, 9f).root.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f).apply { marginEnd = dp(5) }
            setOnClickListener { ProTools.shareReportAsCsv(this@MainActivity, selectedDateStr(), allCases) }
        })
        btnRow.addView(makeChip("PDF", Palette.RED, null, "#FFFFFF", "report", 12, 11f, 4, 10, 9f).root.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.85f).apply { marginEnd = dp(5) }
            setOnClickListener { ProTools.shareReportAsPdf(this@MainActivity, "تقرير حالات الأشعة", "${selectedDateStr()} • $statusLabel", buildReportText()) }
        })
        btnRow.addView(makeChip("نسخ", Palette.SURFACE_ALT, Palette.BORDER, Palette.TEXT_PRIMARY, "copy", 12, 11.5f, 5, 10, 9f).root.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f).apply { marginEnd = dp(5) }
            setOnClickListener { copyToClipboard("ShiftReport", buildReportText()); Toast.makeText(this@MainActivity, "تم نسخ التقرير", Toast.LENGTH_SHORT).show() }
        })
        btnRow.addView(makeChip("إغلاق", Palette.SURFACE_ELEV, Palette.BORDER, Palette.TEXT_SECONDARY, null, 12, 11.5f, 5, 10, 9f).root.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.75f)
            setOnClickListener { dialog.dismiss() }
        })
        container.addView(btnRow); dialog.show()
    }

    private fun showQrDialog(c: RadiationCase, link: String) {
        try {
            val size = 650
            val matrix = QRCodeWriter().encode(link, BarcodeFormat.QR_CODE, size, size)
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
            for (x in 0 until size) for (y in 0 until size) bmp.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
            val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_RTL; gravity = Gravity.CENTER_HORIZONTAL; background = roundedBg(surfaceHex, 16f, Palette.BORDER, 1); setPadding(dp(18), dp(18), dp(18), dp(14)) }
            root.addView(TextView(this).apply { text = c.patientName; setTextColor(Color.parseColor(Palette.TEXT_PRIMARY)); textSize = 15f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER })
            root.addView(FrameLayout(this).apply {
                background = roundedBg("#FFFFFF", 12f); setPadding(dp(10), dp(10), dp(10), dp(10))
                addView(ImageView(this@MainActivity).apply { setImageBitmap(bmp); layoutParams = FrameLayout.LayoutParams(dp(230), dp(230)) })
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10); bottomMargin = dp(12) }
            })
            val dialog = AlertDialog.Builder(this).setView(root).create()
            dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
            val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            btnRow.addView(makeChip("نسخ الرابط", Palette.GREEN, null, "#FFFFFF", "copy", 13, 12f, 6, 9, 8f).root.apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.1f).apply { marginEnd = dp(6) }; setOnClickListener { copyToClipboard("ShareLink", link); Toast.makeText(this@MainActivity, "تم نسخ الرابط", Toast.LENGTH_SHORT).show() } })
            btnRow.addView(makeChip("إغلاق", Palette.SURFACE_ALT, Palette.BORDER, Palette.TEXT_PRIMARY, null, 13, 12f, 6, 9, 8f).root.apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f); setOnClickListener { dialog.dismiss() } })
            root.addView(btnRow); dialog.show()
        } catch (e: Exception) { Toast.makeText(this, "خطأ في QR: ${e.message}", Toast.LENGTH_SHORT).show() }
    }

    private fun saveCookieAndOpenCases(cookies: String) {
        CookieManager.getInstance().flush()
        prefs.edit().putString("session_cookie", cookies).putBoolean("session_expired", false).apply()
        clearSessionExpired(); webContainer.visibility = View.GONE; mainPanel.visibility = View.VISIBLE
        scheduleBackgroundSync(); loadCases()
    }

    private fun showLoginWebView() {
        isExternalWebMode = false; currentWebUrl = "https://omega.alnafis.com"
        webPrimaryBtnLabel.text = "تم الدخول"; webPrimaryBtn.background = makeRipple(Palette.GREEN, null, 8f, 0)
        webTitleText.text = "تسجيل دخول النفيس"; webExternalBtn.visibility = View.GONE
        mainPanel.visibility = View.GONE; webContainer.visibility = View.VISIBLE; webView.loadUrl(currentWebUrl)
    }

    private fun openInternalWeb(url: String, title: String) {
        isExternalWebMode = true; currentWebUrl = url
        webPrimaryBtnLabel.text = "عودة"; webPrimaryBtn.background = makeRipple(Palette.SURFACE_ELEV, Palette.BORDER, 8f, 1)
        webTitleText.text = title; webExternalBtn.visibility = View.VISIBLE
        mainPanel.visibility = View.GONE; webContainer.visibility = View.VISIBLE
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.setAcceptThirdPartyCookies(webView, true)
        if (url.contains("omega.alnafis.com", ignoreCase = true)) {
            val savedCookie = prefs.getString("session_cookie", "").orEmpty()
            if (savedCookie.isNotBlank()) {
                savedCookie.split(";").map { it.trim() }.filter { it.contains("=") }.forEach { part ->
                    cm.setCookie("https://omega.alnafis.com", part)
                }
                cm.flush()
            }
        }
        webView.stopLoading()
        webView.loadUrl(url)
    }

    private fun injectNafisMobileStyles(view: WebView?) {
        val js = """
            (function() {
              try {
                if (!document.querySelector('meta[name="viewport"]')) {
                  var m = document.createElement('meta');
                  m.name = 'viewport';
                  m.content = 'width=device-width, initial-scale=1.0, maximum-scale=2.0';
                  (document.head || document.documentElement).appendChild(m);
                }
                if (document.getElementById('nafis-mobile-fix')) return;
                var style = document.createElement('style');
                style.id = 'nafis-mobile-fix';
                style.textContent = `
                  html, body {
                    background: #0F172A !important;
                    color: #F1F5F9 !important;
                    font-family: system-ui, -apple-system, sans-serif !important;
                    font-size: 14px !important;
                    line-height: 1.5 !important;
                    direction: rtl !important;
                    padding: 12px !important;
                    margin: 0 !important;
                    box-sizing: border-box !important;
                  }
                  * { box-sizing: border-box !important; color: #F1F5F9; }
                  a { color: #60A5FA !important; }
                  h1, h2, h3, h4, h5, h6, label, p, span, div, td, th {
                    color: #E2E8F0 !important;
                  }
                  i.material-icons, .material-icons { display: none !important; }
                  hr { border: none !important; border-top: 1px solid #334155 !important; margin: 10px 0 !important; }
                  textarea, input[type="text"], input[type="number"], input[type="url"], input[type="search"], select {
                    background: #1E293B !important;
                    color: #F8FAFC !important;
                    border: 1px solid #475569 !important;
                    border-radius: 10px !important;
                    padding: 10px 12px !important;
                    font-size: 15px !important;
                    min-height: 44px !important;
                    width: 100% !important;
                    max-width: 100% !important;
                    margin: 6px 0 !important;
                    outline: none !important;
                  }
                  textarea { min-height: 90px !important; resize: vertical !important; }
                  textarea::placeholder, input::placeholder { color: #94A3B8 !important; }
                  button, input[type="submit"], input[type="button"], .btn {
                    background: #2563EB !important;
                    color: #FFFFFF !important;
                    border: none !important;
                    border-radius: 10px !important;
                    padding: 10px 16px !important;
                    font-size: 14px !important;
                    font-weight: 600 !important;
                    min-height: 42px !important;
                    margin: 6px 4px !important;
                    cursor: pointer !important;
                  }
                  table {
                    display: block !important;
                    width: 100% !important;
                    overflow-x: auto !important;
                    border-collapse: collapse !important;
                    margin: 10px 0 !important;
                  }
                  th, td {
                    border: 1px solid #334155 !important;
                    padding: 6px 8px !important;
                    vertical-align: middle !important;
                    white-space: nowrap !important;
                  }
                  table input, table select {
                    width: auto !important;
                    min-width: 72px !important;
                    min-height: 36px !important;
                    padding: 6px 8px !important;
                    font-size: 13px !important;
                    margin: 0 !important;
                  }
                  table button, table .btn {
                    padding: 6px 10px !important;
                    min-height: 34px !important;
                    font-size: 12px !important;
                    background: #DC2626 !important;
                  }
                `;
                (document.head || document.documentElement).appendChild(style);
              } catch (e) {}
            })();
        """.trimIndent()
        view?.evaluateJavascript(js, null)
    }

    private fun openPacsUrl(url: String, title: String) {
        if (prefs.getBoolean("internal_pacs", true)) openInternalWeb(url, title) else startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    private fun scheduleBackgroundSync() {
        val workRequest = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("nafis_sync_work", ExistingPeriodicWorkPolicy.KEEP, workRequest)
    }

    private fun loadCases(silent: Boolean = false) {
        loadJob?.cancel()
        if (!silent) swipeRefresh.isRefreshing = true
        loadJob = uiScope.launch {
            val dateStr = selectedDateStr()
            try {
                allCases = repo.fetchCases(status = currentStatus, dateStr = dateStr)
                clearSessionExpired(); offlineBanner.visibility = View.GONE
                saveOfflineCache(dateStr, currentStatus, allCases)
                recordFirstSeenTimestamps(dateStr, allCases)

                val seenKey = "ui_seen_${dateStr}_$currentStatus"
                val prevSeen = prefs.getStringSet(seenKey, null)
                val currentIds = allCases.map { it.orderId }.toSet()
                newlyArrivedOrderIds.clear()
                if (prevSeen != null) newlyArrivedOrderIds.addAll(currentIds.filter { !prevSeen.contains(it) })
                if (currentIds.isNotEmpty()) prefs.edit().putStringSet(seenKey, (prevSeen ?: emptySet()) + currentIds).apply()

                if (currentStatus == 1) {
                    prefs.edit().putInt("count_confirmed_$dateStr", allCases.size).apply()
                    if (dateStr == repo.todayDateStr()) BonusManager.checkTargetAlerts(this@MainActivity, prefs, allCases, dateStr)
                } else if (currentStatus == 2) {
                    prefs.edit().putInt("count_pending_$dateStr", allCases.size).apply()
                }
                updateProgressUI()

                val ct = allCases.count { it.modality == "CT" }
                val mri = allCases.count { it.modality == "MRI" }
                val cr = allCases.count { it.modality == "CR" }
                val timeNow = SimpleDateFormat("hh:mm a", Locale.ENGLISH).format(Date())
                prefs.edit().putString("widget_summary", "فحوصات: ${allCases.size} | CT: $ct | MRI: $mri | CR: $cr")
                    .putString("widget_updated", "آخر تحديث: $timeNow ($dateStr)").apply()
                NafisWidgetProvider.refreshAll(this@MainActivity)

                if (currentStatus == 2 && dateStr == repo.todayDateStr()) {
                    val seenIds = allCases.map { it.orderId }.toSet()
                    if (!prefs.getBoolean("initialized", false) && seenIds.isNotEmpty()) {
                        prefs.edit().putStringSet("seen_order_ids", seenIds).putBoolean("initialized", true).apply()
                    }
                }
                renderCases()
            } catch (_: SessionExpiredException) {
                if (!silent) markSessionExpired() else { prefs.edit().putBoolean("session_expired", true).apply(); sessionBanner.visibility = View.VISIBLE }
            } catch (e: Exception) {
                if (e is CancellationException) return@launch
                val cached = loadOfflineCache(dateStr, currentStatus)
                if (cached != null) { allCases = cached.first; offlineBanner.text = "وضع أوفلاين — آخر تحديث: ${cached.second}"; offlineBanner.visibility = View.VISIBLE; renderCases() }
                else if (!silent) Toast.makeText(this@MainActivity, "خطأ في التحديث: ${e.message}", Toast.LENGTH_LONG).show()
            } finally { swipeRefresh.isRefreshing = false }
        }
    }

    private fun makeBadgeStrip(c: RadiationCase, firstSeenMs: Long?): LinearLayout {
        val strip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val isDexa = isDexaCase(c)
        val badgeLabel = if (isDexa) "DEXA" else c.modality
        val (modBg, modText) = when {
            isDexa -> Palette.TEAL_SOFT_BG to Palette.TEAL_TEXT
            c.modality == "CT" -> Palette.BLUE_SOFT_BG to Palette.BLUE_TEXT
            c.modality == "MRI" -> Palette.PURPLE_SOFT_BG to Palette.PURPLE_TEXT
            c.modality == "CR" -> Palette.GREEN_SOFT_BG to Palette.GREEN_TEXT
            else -> Palette.SURFACE_ELEV to Palette.TEXT_SECONDARY
        }
        fun addBadge(txt: String, bgHex: String, txtHex: String, ltr: Boolean = false) {
            strip.addView(TextView(this).apply {
                text = txt; setTextColor(Color.parseColor(txtHex)); textSize = 10f; typeface = Typeface.DEFAULT_BOLD
                if (ltr) layoutDirection = View.LAYOUT_DIRECTION_LTR
                background = roundedBg(bgHex, 6f); setPadding(dp(6), dp(2), dp(6), dp(2))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(5) }
            })
        }
        if (newlyArrivedOrderIds.contains(c.orderId)) addBadge("جديد", Palette.GREEN, "#FFFFFF")
        addBadge(badgeLabel, modBg, modText, ltr = true)
        if (c.isContrast) addBadge("صبغة", Palette.AMBER_SOFT_BG, Palette.AMBER_TEXT)
        if (c.is3D) addBadge("3D", Palette.PURPLE_SOFT_BG, Palette.PURPLE_TEXT, ltr = true)
        if (c.isEmergency) addBadge("طوارئ", Palette.RED_SOFT_BG, Palette.RED_TEXT)

        if (currentStatus == 2 && prefs.getBoolean("show_wait_timer", true) && firstSeenMs != null && firstSeenMs > 0L) {
            val waitText = formatWaitLabel(firstSeenMs)
            if (waitText.isNotBlank()) addBadge(waitText, Palette.SURFACE_ELEV, Palette.TEXT_SECONDARY)
        }
        return strip
    }

    private fun renderCases() {
        casesContainer.removeAllViews()
        updateStatsChips()
        updateQueueBanner()

        val pinnedMap = getPinnedMap()
        val isCompact = prefs.getBoolean("compact_mode", false)
        val pinsOnTop = prefs.getBoolean("pins_always_on_top", true)
        val sortMode = prefs.getString("case_sort_mode", "NAFIS") ?: "NAFIS"
        val firstSeenMap = getFirstSeenMap(selectedDateStr())

        val filtered = allCases.filter { c ->
            val modMatch = when (currentModality) {
                "ALL" -> true
                "DEXA" -> isDexaCase(c)
                "OTHER" -> isOtherCase(c)
                else -> c.modality == currentModality
            }
            val specialMatch = when (currentSpecialFilter) {
                "CONTRAST" -> c.isContrast; "EMERGENCY" -> c.isEmergency; "PINNED" -> pinnedMap.containsKey(c.patientId); else -> true
            }
            val searchMatch = searchQuery.isBlank() || c.patientName.contains(searchQuery, ignoreCase = true) || c.patientId.contains(searchQuery, ignoreCase = true) || c.examName.contains(searchQuery, ignoreCase = true)
            modMatch && specialMatch && searchMatch
        }

        if (filtered.isEmpty()) {
            val emptyCard = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = roundedBg(surfaceHex, 12f, Palette.BORDER, 1); setPadding(dp(20), dp(32), dp(20), dp(28)) }
            emptyCard.addView(TextView(this).apply { text = "لا توجد حالات مطابقة"; setTextColor(Color.parseColor(Palette.TEXT_PRIMARY)); textSize = 14f; typeface = Typeface.DEFAULT_BOLD })
            if (searchQuery.isNotEmpty() || currentModality != "ALL" || currentSpecialFilter != "NONE") {
                emptyCard.addView(makeChip("مسح التصفية", Palette.BLUE_SOFT_BG, Palette.BLUE_SOFT_BORDER, Palette.BLUE_TEXT, "close", 12, 12f, 14, 8, 8f).root.apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) }
                    setOnClickListener { currentModality = "ALL"; currentSpecialFilter = "NONE"; searchBox.setText(""); updateSelectorLabels(); renderCases() }
                })
            }
            casesContainer.addView(emptyCard); return
        }

        val allModalitiesByPatient = allCases.filter { !it.isContrastAmpoule && it.modality != "OTHER" }.groupBy { it.patientId }.mapValues { it.value.map { c -> c.modality }.distinct() }
        val baseGroups = filtered.groupBy { it.patientId }.entries.toList()

        val sortedGroups = when (sortMode) {
            "NEWEST" -> baseGroups.sortedByDescending { entry -> entry.value.maxOfOrNull { firstSeenMap[it.orderId] ?: 0L } ?: 0L }
            "OLDEST" -> baseGroups.sortedBy { entry -> entry.value.minOfOrNull { firstSeenMap[it.orderId] ?: Long.MAX_VALUE } ?: Long.MAX_VALUE }
            "PRIORITY" -> baseGroups.sortedByDescending { entry ->
                val e = if (entry.value.any { it.isEmergency }) 2 else 0
                val c = if (entry.value.any { it.isContrast }) 1 else 0
                e + c
            }
            else -> baseGroups
        }

        val groupedEntries = if (pinsOnTop) sortedGroups.sortedByDescending { pinnedMap.containsKey(it.key) } else sortedGroups

        for ((patientId, patientCases) in groupedEntries) {
            val first = patientCases.first(); val pinReason = pinnedMap[patientId]; val isPinned = pinReason != null
            val hasContrast = patientCases.any { it.isContrast }; val hasEmergency = patientCases.any { it.isEmergency }
            val hasNewCase = patientCases.any { newlyArrivedOrderIds.contains(it.orderId) }
            val maxWaitMin = if (currentStatus == 2) {
                val nowMs = System.currentTimeMillis()
                patientCases.mapNotNull { firstSeenMap[it.orderId] }
                    .minOrNull()
                    ?.let { ((nowMs - it) / 60_000L).coerceAtLeast(0L) } ?: 0L
            } else 0L
            val warnRedMin = prefs.getInt("delay_warn_red_min", 45).toLong()
            val warnAmberMin = prefs.getInt("delay_warn_amber_min", 30).toLong().coerceAtMost((warnRedMin - 1L).coerceAtLeast(1L))
            val isDelayedRed = maxWaitMin >= warnRedMin
            val isDelayedAmber = maxWaitMin in warnAmberMin until warnRedMin
            val distinctModalities = allModalitiesByPatient[patientId].orEmpty()

            val cardBg = when { hasEmergency || isDelayedRed -> Palette.RED_SOFT_BG; hasContrast || isDelayedAmber -> Palette.AMBER_SOFT_BG; isPinned -> Palette.PIN_BG; else -> surfaceHex }
            val cardBorder = when { hasEmergency || isDelayedRed -> Palette.RED_SOFT_BORDER; hasNewCase -> Palette.GREEN; hasContrast || isDelayedAmber -> Palette.AMBER_SOFT_BORDER; isPinned -> Palette.PIN_BORDER; else -> Palette.BORDER }
            val accentStripe = when { hasEmergency || isDelayedRed -> Palette.RED; hasNewCase -> Palette.GREEN_TEXT; hasContrast || isDelayedAmber -> Palette.AMBER; isPinned -> Palette.PIN_BORDER; else -> Palette.BLUE }

            val cardOuter = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; background = roundedBg(cardBg, 11f, cardBorder, 1); clipToOutline = true; layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = if (isCompact) dp(6) else dp(10) } }
            cardOuter.addView(View(this).apply { setBackgroundColor(Color.parseColor(accentStripe)); layoutParams = LinearLayout.LayoutParams(dp(4), ViewGroup.LayoutParams.MATCH_PARENT) })
            val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(11), if (isCompact) dp(8) else dp(10), dp(11), if (isCompact) dp(8) else dp(10)); layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) }
            cardOuter.addView(card)

            val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val nameCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) } }
            nameCol.addView(TextView(this).apply { text = first.patientName; setTextColor(Color.parseColor(Palette.TEXT_PRIMARY)); textSize = if (isCompact) 13.5f else 14.5f; typeface = Typeface.DEFAULT_BOLD; maxLines = if (isCompact) 1 else 2; ellipsize = TextUtils.TruncateAt.END })

            val metaRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(3) } }
            metaRow.addView(TextView(this).apply { text = "كود $patientId"; setTextColor(Color.parseColor(Palette.BLUE_TEXT)); textSize = 10.5f; typeface = Typeface.DEFAULT_BOLD; background = roundedBg(Palette.BLUE_SOFT_BG, 6f); setPadding(dp(6), dp(2), dp(6), dp(2)); layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(5) } })
            if (hasNewCase) metaRow.addView(TextView(this).apply { text = "جديد"; setTextColor(Color.WHITE); textSize = 10f; typeface = Typeface.DEFAULT_BOLD; background = roundedBg(Palette.GREEN, 6f); setPadding(dp(6), dp(2), dp(6), dp(2)); layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(5) } })
            if (distinctModalities.size > 1) metaRow.addView(TextView(this).apply { text = distinctModalities.joinToString(" + "); setTextColor(Color.parseColor(Palette.PURPLE_TEXT)); textSize = 10f; typeface = Typeface.DEFAULT_BOLD; layoutDirection = View.LAYOUT_DIRECTION_LTR; background = roundedBg(Palette.PURPLE_SOFT_BG, 6f, Palette.PURPLE_SOFT_BORDER, 1); setPadding(dp(6), dp(1), dp(6), dp(1)); layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(5) } })
            else if (patientCases.size > 1 && !isCompact) metaRow.addView(TextView(this).apply { text = "${patientCases.size} فحوصات"; setTextColor(Color.parseColor(Palette.TEXT_SECONDARY)); textSize = 10.5f; background = roundedBg(Palette.SURFACE_ELEV, 6f); setPadding(dp(6), dp(2), dp(6), dp(2)) })
            nameCol.addView(metaRow)

            val pinBtn = makeIconOnlyButton("pin", if (isPinned) Palette.AMBER_TEXT else Palette.TEXT_SECONDARY, if (isPinned) Palette.AMBER_SOFT_BG else Palette.SURFACE_ALT, if (isPinned) Palette.AMBER_SOFT_BORDER else Palette.BORDER, 32).apply { layoutParams = LinearLayout.LayoutParams(dp(32), dp(32)).apply { marginEnd = dp(5) }; setOnClickListener { hideKeyboard(); showPinSheet(patientId, first.patientName) } }
            val pacsChip = makeChip("PACS", Palette.BLUE, null, "#FFFFFF", "pacs", 12, 11f, 9, 0, 8f).root.apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32))
                setOnClickListener {
                    hideKeyboard()
                    copyToClipboard("PatientID", patientId)
                    openPacsUrl(
                        "https://pacs.omegascaneg.com/viewer/#/viewer?patientid=${Uri.encode(patientId)}",
                        "PACS — $patientId"
                    )
                }
                setOnLongClickListener {
                    hideKeyboard()
                    val (pSheet, pBox) = createBottomSheet("خيارات البحث في PACS", "${first.patientName} • كود $patientId")
                    val pacsDate = SimpleDateFormat("yyyy/MM/dd", Locale.ENGLISH).format(selectedCal.time)
                    val todayStr = SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH).format(Calendar.getInstance().time)
                    val isToday = selectedDateStr() == todayStr

                    val engFull = transliterateArabicNameToEnglish(first.patientName)
                    val engWords = engFull.split(" ").filter { it.isNotBlank() }
                    val engShort = engWords.take(2).joinToString(" ").ifBlank { engFull }
                    val engWildcardFull = if (engWords.isNotEmpty()) engWords.joinToString("*", prefix = "*", postfix = "*") else engFull
                    val engWildcardShort = if (engWords.isNotEmpty()) engWords.take(2).joinToString("*", prefix = "*", postfix = "*") else engShort

                    pBox.addView(makeSheetOptionRow(
                        "بحث مخصص ومشاركة الكود (Kem Sonic)",
                        "اكتب الاسم أو الكود، اختر الجهاز والتاريخ، أو شارك الكود",
                        iconKind = "pacs",
                        iconColor = Palette.AMBER_TEXT,
                        trailingText = "فتح",
                        trailingBg = Palette.AMBER_SOFT_BG,
                        trailingColor = Palette.AMBER_TEXT
                    ) {
                        pSheet.dismiss()
                        showCustomPacsSearchSheet(patientId, first.patientName, first)
                    })

                    pBox.addView(makeSheetOptionRow(
                        "بحث بالاسم بالإنجليزي (Kem Sonic)",
                        "الاسم المترجم: $engFull",
                        iconKind = "search",
                        iconColor = Palette.BLUE_TEXT
                    ) {
                        pSheet.dismiss()
                        copyToClipboard("PatientNameEn", engFull)
                        openPacsUrl(
                            "https://pacs.omegascaneg.com/viewer/#/list?patientname=${Uri.encode(engWildcardFull)}",
                            "PACS — $engFull"
                        )
                    })

                    if (engWords.size > 2) {
                        pBox.addView(makeSheetOptionRow(
                            "بحث بأول اسمين فقط (أوسع)",
                            "بحث سريع: $engShort",
                            iconKind = "search",
                            iconColor = Palette.TEAL_TEXT
                        ) {
                            pSheet.dismiss()
                            copyToClipboard("PatientNameEn", engShort)
                            openPacsUrl(
                                "https://pacs.omegascaneg.com/viewer/#/list?patientname=${Uri.encode(engWildcardShort)}",
                                "PACS — $engShort"
                            )
                        })
                    }

                    pBox.addView(makeSheetOptionRow(
                        "بحث بالاسم العربي الأصلي",
                        first.patientName,
                        iconKind = "search",
                        iconColor = Palette.TEXT_SECONDARY
                    ) {
                        pSheet.dismiss()
                        copyToClipboard("PatientName", first.patientName)
                        openPacsUrl(
                            "https://pacs.omegascaneg.com/viewer/#/list?patientname=**${Uri.encode(first.patientName)}",
                            "PACS — ${first.patientName}"
                        )
                    })

                    val dateParam = if (isToday) "today" else "$pacsDate-$pacsDate"
                    val caseSonicMod = when (first.modality.uppercase(Locale.ENGLISH)) {
                        "MRI", "MR" -> "mr"
                        "CT" -> "ct"
                        "CR" -> "cr"
                        "DX" -> "dx"
                        else -> ""
                    }

                    pBox.addView(makeSheetOptionRow(
                        if (isToday) "عرض حالات اليوم (today)" else "عرض حالات يوم (${selectedDateStr()})",
                        "فتح قائمة الفحوصات لهذا التاريخ على SonicDICOM",
                        iconKind = "calendar",
                        iconColor = Palette.TEAL_TEXT
                    ) {
                        pSheet.dismiss()
                        openPacsUrl(
                            "https://pacs.omegascaneg.com/viewer/#/list?studydate=$dateParam",
                            "PACS — ${selectedDateStr()}"
                        )
                    })

                    val modRow = LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = dp(8) }
                    }
                    listOf("CT" to "ct", "MR" to "mr", "CR" to "cr", "DX" to "dx").forEachIndexed { idx, (label, mod) ->
                        val chip = makeChip(
                            if (isToday) "$label اليوم" else label,
                            Palette.SURFACE_ELEV,
                            Palette.BORDER_LIGHT,
                            Palette.BLUE_TEXT,
                            null, 12, 11f, 6, 8, 12f
                        ).apply {
                            root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                                if (idx < 3) marginEnd = dp(6)
                            }
                        }
                        chip.root.setOnClickListener {
                            pSheet.dismiss()
                            openPacsUrl(
                                "https://pacs.omegascaneg.com/viewer/#/list?studydate=$dateParam&modality=$mod",
                                "PACS $label — ${selectedDateStr()}"
                            )
                        }
                        modRow.addView(chip.root)
                    }
                    pBox.addView(modRow)

                    if (caseSonicMod.isNotEmpty()) {
                        pBox.addView(makeSheetOptionRow(
                            "فحوصات ${caseSonicMod.uppercase(Locale.ENGLISH)} لهذا المريض فقط",
                            "مقارنة فحوصات ${first.patientName} على نفس الجهاز",
                            iconKind = "pacs",
                            iconColor = Palette.GREEN_TEXT
                        ) {
                            pSheet.dismiss()
                            openPacsUrl(
                                "https://pacs.omegascaneg.com/viewer/#/list?patientid=${Uri.encode(patientId)}&modality=$caseSonicMod",
                                "PACS ${caseSonicMod.uppercase(Locale.ENGLISH)} — $patientId"
                            )
                        })
                    }

                    pBox.addView(makeSheetOptionRow(
                        "بحث بالكود في القائمة (List / مقارنة)",
                        "يعرض كل فحوصات المريض القديمة والجديدة",
                        iconKind = "pacs",
                        iconColor = Palette.PURPLE_TEXT
                    ) {
                        pSheet.dismiss()
                        openPacsUrl(
                            "https://pacs.omegascaneg.com/viewer/#/list?patientid=${Uri.encode(patientId)}",
                            "PACS List — $patientId"
                        )
                    })

                    pBox.addView(makeSheetOptionRow(
                        "نسخ رابط الـ PACS بالكود",
                        "ينسخ رابط العارض للحافظة بدون فتح الصفحة",
                        iconKind = "copy",
                        iconColor = Palette.TEXT_SECONDARY
                    ) {
                        pSheet.dismiss()
                        copyToClipboard("PACSUrl", "https://pacs.omegascaneg.com/viewer/#/viewer?patientid=${Uri.encode(patientId)}")
                        Toast.makeText(this@MainActivity, "تم نسخ رابط الـ PACS فقط", Toast.LENGTH_SHORT).show()
                    })

                    pSheet.show()
                    true
                }
            }
            header.addView(nameCol); header.addView(pinBtn); header.addView(pacsChip); card.addView(header)

            if (isCompact) {
                val compactExams = patientCases.map { it.examName.trim() }.filter { it.isNotBlank() }.distinct().joinToString(" • ")
                if (compactExams.isNotEmpty()) {
                    card.addView(TextView(this).apply {
                        text = compactExams
                        setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
                        textSize = 11.5f
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                        setPadding(0, dp(4), 0, 0)
                    })
                }
                casesContainer.addView(cardOuter)
                continue
            }

            if (isPinned) {
                card.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = makeRipple(Palette.AMBER_SOFT_BG, Palette.AMBER_SOFT_BORDER, 7f, 1); setPadding(dp(8), dp(4), dp(8), dp(4)); isClickable = true; isFocusable = true
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(7) }
                    setOnClickListener { showPinSheet(patientId, first.patientName) }
                    addView(TextView(this@MainActivity).apply { text = "متابعة: $pinReason"; setTextColor(Color.parseColor(Palette.AMBER_TEXT)); textSize = 11.5f; typeface = Typeface.DEFAULT_BOLD })
                })
            }

            if (patientCases.size > 1) {
                val sendAllChip = makeChip("إرسال كل الفحوصات (${patientCases.size}) عبر واتساب", Palette.TEAL_SOFT_BG, Palette.TEAL_SOFT_BORDER, Palette.TEAL_TEXT, "chat", 12, 11f, 8, 6, 8f)
                sendAllChip.root.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(7) }
                sendAllChip.root.setOnClickListener {
                    hideKeyboard(); sendAllChip.setLoading(true, "جاري التجهيز...")
                    uiScope.launch {
                        try {
                            val blocks = mutableListOf<String>(); var anyLink = false; var expired = false
                            for ((idx, c) in patientCases.withIndex()) {
                                val d = try { repo.fetchCaseDetails(c.orderId, c.editUrl) } catch (_: SessionExpiredException) { expired = true; break } catch (_: Exception) { CaseDetails() }
                                if (!d.shareLink.isNullOrBlank()) anyLink = true
                                blocks.add(buildString { appendLine("\u200F${idx + 1}) *${c.examName}*"); if (!d.visitNote.isNullOrBlank()) appendLine("\u200Fالشكوى: ${d.visitNote}"); append("\u200Fالرابط: ${d.shareLink ?: "لا يوجد لينك شير بعد"}") })
                            }
                            if (expired) markSessionExpired() else if (!anyLink) Toast.makeText(this@MainActivity, "لا توجد روابط شير لهذا المريض", Toast.LENGTH_SHORT).show()
                            else sendViaWhatsApp("\u200F👤 المريض: *${first.patientName}*\n\u200F🆔 الكود: *$patientId*\n────────────────\n${blocks.joinToString("\n\n")}")
                        } finally { sendAllChip.setLoading(false) }
                    }
                }
                card.addView(sendAllChip.root)
            }

            for (c in patientCases) {
                card.addView(View(this).apply { setBackgroundColor(Color.parseColor(Palette.DIVIDER)); layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply { topMargin = dp(9); bottomMargin = dp(8) } })
                card.addView(makeBadgeStrip(c, firstSeenMap[c.orderId]))
                card.addView(TextView(this).apply { text = c.examName; setTextColor(Color.parseColor(when { c.isEmergency -> Palette.RED_TEXT; c.isContrast -> Palette.AMBER_TEXT; else -> Palette.TEXT_PRIMARY })); textSize = 13f; setPadding(0, dp(4), 0, dp(7)) })

                val noteContainer = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = roundedBg(Palette.AMBER_SOFT_BG, 8f, Palette.AMBER_SOFT_BORDER, 1); setPadding(dp(10), dp(7), dp(8), dp(7)); visibility = View.GONE; layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(7) } }
                val noteBodyTv = TextView(this).apply { setTextColor(Color.parseColor(Palette.TEXT_PRIMARY)); textSize = 12f; layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) }
                noteContainer.addView(noteBodyTv); noteContainer.addView(makeIconOnlyButton("copy", Palette.AMBER_TEXT, Palette.AMBER_SOFT_BG, null, 28).apply { setOnClickListener { copyToClipboard("VisitNote", noteBodyTv.text.toString()); Toast.makeText(this@MainActivity, "تم نسخ الشكوى", Toast.LENGTH_SHORT).show() } })
                card.addView(noteContainer)

                val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(5) } }
                val shareChip = makeChip("شير", Palette.GREEN, null, "#FFFFFF", "link", 12, 11f, 4, 6, 7f).apply { root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5) } }
                shareChip.root.setOnClickListener { hideKeyboard(); shareChip.setLoading(true); uiScope.launch { try { val link = repo.fetchCaseDetails(c.orderId, c.editUrl).shareLink; if (!link.isNullOrBlank()) { copyToClipboard("ShareLink", link); openPacsUrl(link, "عارض الأشعة") } else Toast.makeText(this@MainActivity, "مفيش لينك شير للحالة دي", Toast.LENGTH_SHORT).show() } catch (_: SessionExpiredException) { markSessionExpired() } finally { shareChip.setLoading(false) } } }
                shareChip.root.setOnLongClickListener { hideKeyboard(); shareChip.setLoading(true); uiScope.launch { try { val link = repo.fetchCaseDetails(c.orderId, c.editUrl).shareLink; if (!link.isNullOrBlank()) { copyToClipboard("ShareLink", link); Toast.makeText(this@MainActivity, "تم نسخ لينك الشير فقط", Toast.LENGTH_SHORT).show() } } finally { shareChip.setLoading(false) } }; true }

                val waChip = makeChip("واتساب", Palette.TEAL, null, "#FFFFFF", "chat", 12, 11f, 4, 6, 7f).apply { root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f).apply { marginEnd = dp(5) } }
                waChip.root.setOnClickListener { hideKeyboard(); waChip.setLoading(true); uiScope.launch { try { val d = repo.fetchCaseDetails(c.orderId, c.editUrl); val link = d.shareLink; if (!link.isNullOrBlank()) sendViaWhatsApp(formatWhatsAppMessage(c, d, link)) else Toast.makeText(this@MainActivity, "مفيش لينك شير للحالة دي", Toast.LENGTH_SHORT).show() } catch (_: SessionExpiredException) { markSessionExpired() } finally { waChip.setLoading(false) } } }
                waChip.root.setOnLongClickListener {
                    hideKeyboard()
                    val (dSheet, dBox) = createBottomSheet("إرسال سريع بقالب مختلف", c.patientName)
                    listOf("MEDICAL" to "قالب طبي كامل (للدكتور)", "PATIENT" to "قالب للمريض (ودود)", "SHORT" to "قالب سريع ومختصر", "CUSTOM" to "القالب المخصص").forEach { (key, label) ->
                        dBox.addView(makeSheetOptionRow(label, iconKind = "chat", iconColor = Palette.TEAL_TEXT) { dSheet.dismiss(); waChip.setLoading(true); uiScope.launch { try { val d = repo.fetchCaseDetails(c.orderId, c.editUrl); val link = d.shareLink; if (!link.isNullOrBlank()) sendViaWhatsApp(formatWhatsAppMessage(c, d, link, key)) } finally { waChip.setLoading(false) } } })
                    }
                    dSheet.show(); true
                }

                val qrChip = makeChip("QR", Palette.SURFACE_ELEV, Palette.BORDER_LIGHT, Palette.TEXT_PRIMARY, "qr", 12, 11f, 4, 6, 7f).apply { root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.85f) }
                qrChip.root.setOnClickListener { hideKeyboard(); qrChip.setLoading(true); uiScope.launch { try { val link = repo.fetchCaseDetails(c.orderId, c.editUrl).shareLink; if (!link.isNullOrBlank()) showQrDialog(c, link) else Toast.makeText(this@MainActivity, "مفيش لينك شير للحالة دي", Toast.LENGTH_SHORT).show() } finally { qrChip.setLoading(false) } } }

                if (prefs.getBoolean("btn_show_share", true)) row1.addView(shareChip.root)
                if (prefs.getBoolean("btn_show_wa", true)) row1.addView(waChip.root)
                if (prefs.getBoolean("btn_show_qr", true)) row1.addView(qrChip.root)
                if (row1.childCount > 0) card.addView(row1)

                val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                val noteChip = makeChip("شكوى", Palette.AMBER_SOFT_BG, Palette.AMBER_SOFT_BORDER, Palette.AMBER_TEXT, "note", 12, 11f, 4, 6, 7f).apply { root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5) } }
                if (expandedNotes.contains(c.orderId)) uiScope.launch { try { val note = repo.fetchCaseDetails(c.orderId, c.editUrl).visitNote; if (!note.isNullOrBlank()) { noteBodyTv.text = "الشكوى: $note"; noteContainer.visibility = View.VISIBLE; noteChip.label.text = "إخفاء الشكوى" } } catch (e: Exception) { android.util.Log.w("MainActivity", "Failed to load expanded note for ${c.orderId}", e) } }
                noteChip.root.setOnClickListener {
                    hideKeyboard()
                    if (noteContainer.visibility == View.VISIBLE) { noteContainer.visibility = View.GONE; expandedNotes.remove(c.orderId); noteChip.label.text = "شكوى"; return@setOnClickListener }
                    noteChip.setLoading(true)
                    uiScope.launch { try { val note = repo.fetchCaseDetails(c.orderId, c.editUrl).visitNote; noteChip.setLoading(false); if (!note.isNullOrBlank()) { noteBodyTv.text = "الشكوى: $note"; noteContainer.visibility = View.VISIBLE; expandedNotes.add(c.orderId); noteChip.label.text = "إخفاء الشكوى" } else Toast.makeText(this@MainActivity, "لا توجد شكوى مسجلة لهذه الحالة", Toast.LENGTH_SHORT).show() } catch (_: SessionExpiredException) { noteChip.setLoading(false); markSessionExpired() } }
                }

                val detailsChip = makeChip("تفاصيل", Palette.BLUE_SOFT_BG, Palette.BLUE_SOFT_BORDER, Palette.BLUE_TEXT, "info", 12, 11f, 4, 6, 7f).apply { root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.05f).apply { marginEnd = dp(5) } }
                detailsChip.root.setOnClickListener { hideKeyboard(); detailsChip.setLoading(true); uiScope.launch { try { showDetailsSheet(c, repo.fetchCaseDetails(c.orderId, c.editUrl)) } catch (_: SessionExpiredException) { markSessionExpired() } finally { detailsChip.setLoading(false) } } }

                val editChip = makeChip("نفيس", Palette.SURFACE_ALT, Palette.BORDER_LIGHT, Palette.TEXT_SECONDARY, "edit", 12, 11f, 4, 6, 7f).apply { root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f) }
                editChip.root.setOnClickListener { hideKeyboard(); showNafisQuickEditSheet(c) }

                if (prefs.getBoolean("btn_show_note", true)) row2.addView(noteChip.root)
                if (prefs.getBoolean("btn_show_details", true)) row2.addView(detailsChip.root)
                if (prefs.getBoolean("btn_show_edit", true)) row2.addView(editChip.root)
                if (row2.childCount > 0) card.addView(row2)
            }
            casesContainer.addView(cardOuter)
        }
    }

    private fun showNafisQuickEditSheet(c: RadiationCase) {
        val fullUrl = if (c.editUrl.startsWith("http")) c.editUrl else "https://omega.alnafis.com${c.editUrl}"
        val (sheet, box) = createBottomSheet("تعديل النفيس — ${c.patientId}", "${c.patientName}\n${c.examName}")

        val statusTv = TextView(this).apply {
            text = "جاري تحميل البيانات الحالية..."
            setTextColor(Color.parseColor(Palette.TEXT_MUTED))
            textSize = 12f
            setPadding(0, 0, 0, dp(8))
        }
        box.addView(statusTv)

        val noteLabel = TextView(this).apply {
            text = "الشكوى / ملاحظة الزيارة (Notes)"
            setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(4), 0, dp(4))
        }
        box.addView(noteLabel)

        val noteInput = EditText(this).apply {
            hint = "اكتب الشكوى هنا..."
            setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
            setHintTextColor(Color.parseColor(Palette.TEXT_MUTED))
            textSize = 14f
            minLines = 3
            maxLines = 6
            gravity = Gravity.TOP or Gravity.START
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = roundedBg(Palette.SURFACE_ALT, 10f, Palette.BORDER_LIGHT, 1)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        }
        box.addView(noteInput)

        val linkHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(4)
            }
        }
        val linkLabel = TextView(this).apply {
            text = "رابط الفحص (PACS URL)"
            setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val pasteChip = makeChip("لصق", Palette.SURFACE_ELEV, Palette.BORDER_LIGHT, Palette.BLUE_TEXT, null, 11, 11f, 8, 4, 7f)
        linkHeader.addView(linkLabel)
        linkHeader.addView(pasteChip.root)
        box.addView(linkHeader)

        val linkInput = EditText(this).apply {
            hint = "https://..."
            setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
            setHintTextColor(Color.parseColor(Palette.TEXT_MUTED))
            textSize = 13f
            maxLines = 3
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = roundedBg(Palette.SURFACE_ALT, 10f, Palette.BORDER_LIGHT, 1)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(14)
            }
        }
        box.addView(linkInput)

        pasteChip.root.setOnClickListener {
            val cb = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clipText = cb?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()?.trim().orEmpty()
            if (clipText.isNotBlank()) {
                linkInput.setText(clipText)
                Toast.makeText(this, "تم اللصق", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "الحافظة فارغة", Toast.LENGTH_SHORT).show()
            }
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        }
        val saveChip = makeChip("حفظ في النفيس", Palette.GREEN, null, "#FFFFFF", "save", 13, 13f, 8, 10, 10f).apply {
            root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f).apply { marginEnd = dp(6) }
        }
        val openFullChip = makeChip("فتح الصفحة الكاملة", Palette.SURFACE_ELEV, Palette.BORDER_LIGHT, Palette.TEXT_PRIMARY, "external", 12, 12f, 8, 10, 10f).apply {
            root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        btnRow.addView(saveChip.root)
        btnRow.addView(openFullChip.root)
        box.addView(btnRow)

        openFullChip.root.setOnClickListener {
            sheet.dismiss()
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://omega.alnafis.com/")))
        }

        saveChip.root.setOnClickListener {
            val newNote = noteInput.text.toString().trim()
            val newLink = linkInput.text.toString().trim()
            saveChip.setLoading(true, "جاري الحفظ...")
            statusTv.text = "جاري حفظ التعديلات في النفيس..."
            statusTv.setTextColor(Color.parseColor(Palette.BLUE_TEXT))

            uiScope.launch {
                try {
                    val (ok, info) = repo.saveCaseInfo(c.orderId, c.editUrl, newNote, newLink)
                    saveChip.setLoading(false, "حفظ في النفيس")
                    if (ok) {
                        Toast.makeText(this@MainActivity, "تم حفظ التعديلات في النفيس", Toast.LENGTH_SHORT).show()
                        sheet.dismiss()
                    } else {
                        statusTv.text = "تعذّر الحفظ ($info) — جرّب فتح الصفحة الكاملة"
                        statusTv.setTextColor(Color.parseColor(Palette.RED_TEXT))
                    }
                } catch (_: SessionExpiredException) {
                    saveChip.setLoading(false, "حفظ في النفيس")
                    statusTv.text = "انتهت جلسة النفيس — سجّل الدخول أولاً"
                    statusTv.setTextColor(Color.parseColor(Palette.RED_TEXT))
                    markSessionExpired()
                } catch (e: Exception) {
                    android.util.Log.w("MainActivity", "Failed to save case info for ${c.orderId}", e)
                    saveChip.setLoading(false, "حفظ في النفيس")
                    statusTv.text = "خطأ في الاتصال: ${e.message ?: "غير معروف"}"
                    statusTv.setTextColor(Color.parseColor(Palette.RED_TEXT))
                }
            }
        }

        sheet.setOnDismissListener {
            hideKeyboard()
        }
        sheet.show()

        uiScope.launch {
            try {
                val d = repo.fetchCaseDetails(c.orderId, c.editUrl, forceRefresh = true)
                if (!d.visitNote.isNullOrBlank()) noteInput.setText(d.visitNote)
                if (!d.shareLink.isNullOrBlank()) linkInput.setText(d.shareLink)
                statusTv.text = "عدّل البيانات ثم اضغط حفظ في النفيس"
                statusTv.setTextColor(Color.parseColor(Palette.TEAL_TEXT))
            } catch (_: SessionExpiredException) {
                statusTv.text = "انتهت جلسة النفيس — سجّل الدخول أولاً"
                statusTv.setTextColor(Color.parseColor(Palette.RED_TEXT))
                markSessionExpired()
            } catch (e: Exception) {
                android.util.Log.w("MainActivity", "Failed to load details for quick edit ${c.orderId}", e)
                statusTv.text = "تعذّر تحميل البيانات الحالية — يمكنك الكتابة مباشرة"
                statusTv.setTextColor(Color.parseColor(Palette.AMBER_TEXT))
            }
        }
    }

    private var activeHubDialog: android.app.Dialog? = null
    private var refreshHubHistoryAction: (() -> Unit)? = null

    private fun showKemSonicHubSheet() {
        activeHubDialog?.dismiss()
        val sheet = android.app.Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar).apply {
            window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            window?.statusBarColor = Color.parseColor(bgHex)
            window?.navigationBarColor = Color.parseColor(bgHex)
        }
        activeHubDialog = sheet
        sheet.setOnDismissListener {
            if (activeHubDialog === sheet) {
                activeHubDialog = null
                refreshHubHistoryAction = null
            }
        }
        val pageRoot = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = makeAppBackground()
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(surfaceHex, 0f, Palette.BORDER, 1)
            setPadding(dp(14), dp(28), dp(14), dp(14))
        }
        val backChip = makeChip("رجوع", Palette.SURFACE_ELEV, Palette.BORDER_LIGHT, Palette.TEXT_PRIMARY, null, 12, 12f, 12, 7, 12f)
        backChip.root.setOnClickListener { sheet.dismiss() }
        header.addView(backChip.root)
        header.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) }
            addView(TextView(this@MainActivity).apply {
                text = "Kem Sonic — قائمة PACS"
                setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
                textSize = 16f
                typeface = Typeface.DEFAULT_BOLD
            })
            addView(TextView(this@MainActivity).apply {
                text = "بحث سريع • فحوصات اليوم والأجهزة • شير بالخلفية"
                setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
                textSize = 11.5f
            })
        })
        pageRoot.addView(header)

        val scroll = android.widget.ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(24))
        }
        scroll.addView(box)
        pageRoot.addView(scroll)
        sheet.setContentView(pageRoot)

        val todayParam = "today"
        val yestCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        val fmtPacs = SimpleDateFormat("yyyy/MM/dd", Locale.ENGLISH)
        val yestParam = "${fmtPacs.format(yestCal.time)}-${fmtPacs.format(yestCal.time)}"

        box.addView(makeSheetOptionRow(
            "بحث مخصص بالكود أو الاسم (عربي → إنجليزي)",
            "اكتب الاسم أو الكود مع فلتر الجهاز والتاريخ ومشاركة الكود",
            iconKind = "search",
            iconColor = Palette.BLUE_TEXT,
            trailingText = "فتح",
            trailingBg = Palette.BLUE_SOFT_BG,
            trailingColor = Palette.BLUE_TEXT
        ) {
            showCustomPacsSearchSheet()
        })

        box.addView(makeSheetOptionRow(
            "فحوصات اليوم (Today)",
            "فتح قائمة جميع فحوصات اليوم على SonicDICOM",
            iconKind = "calendar",
            iconColor = Palette.TEAL_TEXT
        ) {
            sheet.dismiss()
            openPacsUrl("https://pacs.omegascaneg.com/viewer/#/list?studydate=$todayParam", "PACS — اليوم")
        })

        val quickModRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        listOf("CT اليوم" to "ct", "MR اليوم" to "mr", "CR اليوم" to "cr", "DX اليوم" to "dx").forEachIndexed { idx, (label, mod) ->
            val chip = makeChip(
                label, Palette.SURFACE_ELEV, Palette.BORDER_LIGHT, Palette.BLUE_TEXT,
                null, 12, 11f, 4, 9, 12f
            ).apply {
                root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < 3) marginEnd = dp(5)
                }
            }
            chip.root.setOnClickListener {
                sheet.dismiss()
                openPacsUrl(
                    "https://pacs.omegascaneg.com/viewer/#/list?studydate=$todayParam&modality=$mod",
                    "PACS — $label"
                )
            }
            quickModRow.addView(chip.root)
        }
        box.addView(quickModRow)

        box.addView(makeSheetOptionRow(
            "فحوصات أمس (Yesterday)",
            "فتح قائمة فحوصات أمس مباشرة على SonicDICOM",
            iconKind = "calendar",
            iconColor = Palette.AMBER_TEXT
        ) {
            sheet.dismiss()
            openPacsUrl("https://pacs.omegascaneg.com/viewer/#/list?studydate=$yestParam", "PACS — أمس")
        })

        box.addView(makeSheetOptionRow(
            "اختبار سرعة سيرفرات النفيس و PACS",
            "فحص حالة الاتصال وزمن الاستجابة",
            iconKind = "refresh",
            iconColor = Palette.GREEN_TEXT
        ) {
            ProTools.showServerStatusSheet(this, uiScope)
        })

        val internalPacs = prefs.getBoolean("internal_pacs", true)
        box.addView(makeSheetOptionRow(
            "طريقة فتح PACS",
            "اختر الفتح داخل التطبيق أو عبر متصفح Chrome",
            iconKind = "pacs",
            iconColor = Palette.PURPLE_TEXT,
            trailingText = if (internalPacs) "داخلي" else "Chrome"
        ) {
            prefs.edit().putBoolean("internal_pacs", !internalPacs).apply()
            sheet.dismiss()
            showKemSonicHubSheet()
        })

        // --- سجل روابط الشير (Kem Sonic History) ---
        val historyContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        box.addView(historyContainer)

        fun renderHistory() {
            historyContainer.removeAllViews()
            val historyList = PacsManager.getShareHistory(prefs)
            val histHeader = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(12); bottomMargin = dp(8) }
            }
            histHeader.addView(TextView(this).apply {
                text = "سجل روابط الشير (${historyList.size})"
                setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            if (historyList.isNotEmpty()) {
                val clearBtn = makeChip("مسح الكل", Palette.RED_SOFT_BG, Palette.RED_SOFT_BORDER, Palette.RED_TEXT, null, 11, 10.5f, 8, 4, 10f)
                clearBtn.root.setOnClickListener {
                    prefs.edit().remove("pacs_share_history_json").apply()
                    renderHistory()
                }
                histHeader.addView(clearBtn.root)
            }
            historyContainer.addView(histHeader)

            if (historyList.isEmpty()) {
                historyContainer.addView(TextView(this).apply {
                    text = "لا توجد روابط شير محفوظة بعد — استخدم «شير PACS بالخلفية» لحفظها هنا تلقائياً"
                    setTextColor(Color.parseColor(Palette.TEXT_MUTED))
                    textSize = 12f
                    background = roundedBg(Palette.SURFACE_ALT, 12f, Palette.BORDER, 1)
                    setPadding(dp(12), dp(12), dp(12), dp(12))
                })
            } else {
                historyList.forEachIndexed { idx, (itemTitle, itemUrl, itemTime) ->
                    val card = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        background = roundedBg(Palette.SURFACE_ALT, 14f, Palette.BORDER, 1)
                        setPadding(dp(12), dp(10), dp(12), dp(10))
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = dp(8) }
                    }
                    card.addView(TextView(this).apply {
                        text = itemTitle.ifBlank { "رابط PACS" }
                        setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
                        textSize = 13f
                        typeface = Typeface.DEFAULT_BOLD
                    })
                    card.addView(TextView(this).apply {
                        text = if (itemTime.isNotBlank()) "وقت الشير: $itemTime • $itemUrl" else itemUrl
                        setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
                        textSize = 10.5f
                        maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
                        setPadding(0, dp(2), 0, dp(8))
                    })
                    val btnRow = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    }
                    val bOpen = makeChip("فتح", Palette.BLUE_SOFT_BG, Palette.BLUE_SOFT_BORDER, Palette.BLUE_TEXT, null, 11, 10.5f, 4, 6, 10f).apply {
                        root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) }
                    }
                    bOpen.root.setOnClickListener { sheet.dismiss(); openPacsUrl(itemUrl, itemTitle) }

                    val bCopy = makeChip("نسخ", Palette.SURFACE_ELEV, Palette.BORDER_LIGHT, Palette.TEXT_PRIMARY, null, 11, 10.5f, 4, 6, 10f).apply {
                        root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) }
                    }
                    bCopy.root.setOnClickListener {
                        copyToClipboard("PACSShareLink", itemUrl)
                        Toast.makeText(this@MainActivity, "تم نسخ الرابط", Toast.LENGTH_SHORT).show()
                    }

                    val bWa = makeChip("واتساب", Palette.TEAL_SOFT_BG, Palette.TEAL_SOFT_BORDER, Palette.TEAL_TEXT, null, 11, 10.5f, 4, 6, 10f).apply {
                        root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.1f).apply { marginEnd = dp(4) }
                    }
                    bWa.root.setOnClickListener { sendViaWhatsApp("$itemTitle\n$itemUrl") }

                    val bQr = makeChip("QR", Palette.PURPLE_SOFT_BG, Palette.PURPLE_SOFT_BORDER, Palette.PURPLE_TEXT, null, 11, 10.5f, 4, 6, 10f).apply {
                        root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.85f).apply { marginEnd = dp(4) }
                    }
                    bQr.root.setOnClickListener { showSimpleQrDialog(itemTitle.ifBlank { "رابط PACS" }, itemUrl) }

                    val bDel = makeChip("حذف", Palette.RED_SOFT_BG, Palette.RED_SOFT_BORDER, Palette.RED_TEXT, null, 11, 10.5f, 4, 6, 10f).apply {
                        root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.85f)
                    }
                    bDel.root.setOnClickListener {
                        PacsManager.removeShareHistoryAt(prefs, idx)
                        renderHistory()
                    }

                    btnRow.addView(bOpen.root)
                    btnRow.addView(bCopy.root)
                    btnRow.addView(bWa.root)
                    btnRow.addView(bQr.root)
                    btnRow.addView(bDel.root)
                    card.addView(btnRow)
                    historyContainer.addView(card)
                }
            }
        }

        refreshHubHistoryAction = { runOnUiThread { renderHistory() } }
        renderHistory()
        sheet.show()
    }

    private fun showSimpleQrDialog(title: String, link: String) {
        try {
            val size = dp(240)
            val matrix = QRCodeWriter().encode(link, BarcodeFormat.QR_CODE, size, size)
            val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.RGB_565)
            for (x in 0 until size) {
                for (y in 0 until size) {
                    bmp.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
                }
            }
            val wrap = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(20), dp(16), dp(20), dp(16))
                addView(ImageView(this@MainActivity).apply {
                    setImageBitmap(bmp)
                    layoutParams = LinearLayout.LayoutParams(size, size)
                })
                addView(TextView(this@MainActivity).apply {
                    text = title
                    setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
                    textSize = 13f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setPadding(0, dp(10), 0, 0)
                })
            }
            android.app.AlertDialog.Builder(this)
                .setView(wrap)
                .setPositiveButton("إغلاق", null)
                .show()
        } catch (_: Exception) {
            Toast.makeText(this, "تعذر إنشاء رمز QR", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showCustomPacsSearchSheet(
        defaultPatientId: String = "",
        defaultPatientName: String = "",
        caseObj: RadiationCase? = null
    ) {
        val sheet = android.app.Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar).apply {
            window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            window?.statusBarColor = Color.parseColor(bgHex)
            window?.navigationBarColor = Color.parseColor(bgHex)
        }
        val pageRoot = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = makeAppBackground()
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(surfaceHex, 0f, Palette.BORDER, 1)
            setPadding(dp(14), dp(28), dp(14), dp(14))
        }
        val backChip = makeChip("رجوع", Palette.SURFACE_ELEV, Palette.BORDER_LIGHT, Palette.TEXT_PRIMARY, null, 12, 12f, 12, 7, 12f)
        backChip.root.setOnClickListener { sheet.dismiss() }
        header.addView(backChip.root)
        header.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) }
            addView(TextView(this@MainActivity).apply {
                text = "بحث PACS المخصص (Kem Sonic)"
                setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
                textSize = 15.5f
                typeface = Typeface.DEFAULT_BOLD
            })
            addView(TextView(this@MainActivity).apply {
                text = "اكتب الاسم (عربي أو إنجليزي) أو الكود مع اختيار الجهاز والتاريخ"
                setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
                textSize = 11f
            })
        })
        pageRoot.addView(header)

        val scroll = android.widget.ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(28))
        }
        scroll.addView(box)
        pageRoot.addView(scroll)
        sheet.setContentView(pageRoot)

        var selectedMod = ""
        var selectedDate = ""

        val etId = EditText(this).apply {
            setText(defaultPatientId)
            hint = "كود المريض (Patient ID)"
            setHintTextColor(Color.parseColor(Palette.TEXT_MUTED))
            setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
            textSize = 13.5f
            background = roundedBg(Palette.SURFACE_ALT, 12f, Palette.BORDER, 1)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        box.addView(etId)

        val etName = EditText(this).apply {
            setText(defaultPatientName)
            hint = "اسم المريض (عربي يُترجم تلقائياً أو إنجليزي)"
            setHintTextColor(Color.parseColor(Palette.TEXT_MUTED))
            setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
            textSize = 13.5f
            background = roundedBg(Palette.SURFACE_ALT, 12f, Palette.BORDER, 1)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        box.addView(etName)

        val modRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        val modChips = mutableListOf<Pair<String, ActionChip>>()
        listOf("" to "الكل", "ct" to "CT", "mr" to "MR", "cr" to "CR", "dx" to "DX").forEachIndexed { idx, (key, label) ->
            val chip = makeChip(
                label,
                if (key == selectedMod) Palette.BLUE else Palette.SURFACE_ELEV,
                if (key == selectedMod) Palette.BLUE_SOFT_BORDER else Palette.BORDER,
                if (key == selectedMod) "#FFFFFF" else Palette.TEXT_SECONDARY,
                null, 12, 11f, 4, 7, 10f
            ).apply {
                root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < 4) marginEnd = dp(4)
                }
            }
            chip.root.setOnClickListener {
                selectedMod = key
                modChips.forEach { (k, c) ->
                    val active = k == selectedMod
                    c.root.background = makeRipple(
                        if (active) Palette.BLUE else Palette.SURFACE_ELEV,
                        if (active) Palette.BLUE_SOFT_BORDER else Palette.BORDER,
                        10f, 1
                    )
                    c.label.setTextColor(Color.parseColor(if (active) "#FFFFFF" else Palette.TEXT_SECONDARY))
                }
            }
            modChips.add(key to chip)
            modRow.addView(chip.root)
        }
        box.addView(modRow)

        val todayCal = Calendar.getInstance()
        val yestCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        val fmtPacs = SimpleDateFormat("yyyy/MM/dd", Locale.ENGLISH)
        val yestParam = "${fmtPacs.format(yestCal.time)}-${fmtPacs.format(yestCal.time)}"
        val selPacsDate = fmtPacs.format(selectedCal.time)
        val selParam = "$selPacsDate-$selPacsDate"

        val dateRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        val dateChips = mutableListOf<Pair<String, ActionChip>>()
        listOf("" to "الكل", "today" to "اليوم", yestParam to "أمس", selParam to "تاريخ الحالة").forEachIndexed { idx, (key, label) ->
            val chip = makeChip(
                label,
                if (key == selectedDate) Palette.TEAL else Palette.SURFACE_ELEV,
                if (key == selectedDate) Palette.TEAL_SOFT_BORDER else Palette.BORDER,
                if (key == selectedDate) "#FFFFFF" else Palette.TEXT_SECONDARY,
                null, 12, 10.5f, 4, 7, 10f
            ).apply {
                root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < 3) marginEnd = dp(4)
                }
            }
            chip.root.setOnClickListener {
                selectedDate = key
                dateChips.forEach { (k, c) ->
                    val active = k == selectedDate
                    c.root.background = makeRipple(
                        if (active) Palette.TEAL else Palette.SURFACE_ELEV,
                        if (active) Palette.TEAL_SOFT_BORDER else Palette.BORDER,
                        10f, 1
                    )
                    c.label.setTextColor(Color.parseColor(if (active) "#FFFFFF" else Palette.TEXT_SECONDARY))
                }
            }
            dateChips.add(key to chip)
            dateRow.addView(chip.root)
        }
        box.addView(dateRow)

        fun buildSearchUrl(): Pair<String, String> {
            val idVal = etId.text.toString().trim()
            val nameRaw = etName.text.toString().trim()
            val nameEn = transliterateArabicNameToEnglish(nameRaw)
            val params = mutableListOf<String>()
            if (idVal.isNotEmpty()) params.add("patientid=${Uri.encode(idVal)}")
            if (nameEn.isNotEmpty()) {
                val words = nameEn.split(" ").filter { it.isNotBlank() }
                val pattern = if (words.isNotEmpty()) words.joinToString("*", prefix = "*", postfix = "*") else nameEn
                params.add("patientname=${Uri.encode(pattern)}")
            }
            if (selectedDate.isNotEmpty()) params.add("studydate=$selectedDate")
            if (selectedMod.isNotEmpty()) params.add("modality=$selectedMod")
            val query = if (params.isEmpty()) "studydate=today" else params.joinToString("&")
            val title = if (idVal.isNotEmpty()) "PACS — $idVal" else if (nameEn.isNotEmpty()) "PACS — $nameEn" else "PACS List"
            return "https://pacs.omegascaneg.com/viewer/#/list?$query" to title
        }

        box.addView(makeSheetOptionRow(
            "بحث في قائمة PACS (List)",
            "ينفذ البحث بالكود / الاسم المترجم + الجهاز + التاريخ",
            iconKind = "search",
            iconColor = Palette.BLUE_TEXT,
            trailingText = "بحث",
            trailingBg = Palette.BLUE,
            trailingColor = "#FFFFFF"
        ) {
            val (url, title) = buildSearchUrl()
            lastPacsSearchId = etId.text.toString().trim()
            lastPacsSearchName = etName.text.toString().trim()
            sheet.dismiss()
            activeHubDialog?.dismiss()
            returnToPacsHubOnWebBack = true
            openPacsUrl(url, title)
        })

        box.addView(makeSheetOptionRow(
            "فتح العارض مباشرة بالكود (Viewer)",
            "يفتح آخر فحوصات المريض فوراً",
            iconKind = "pacs",
            iconColor = Palette.GREEN_TEXT
        ) {
            val idVal = etId.text.toString().trim()
            if (idVal.isEmpty()) {
                Toast.makeText(this, "اكتب كود المريض أولاً", Toast.LENGTH_SHORT).show()
            } else {
                lastPacsSearchId = idVal
                lastPacsSearchName = etName.text.toString().trim()
                sheet.dismiss()
                activeHubDialog?.dismiss()
                returnToPacsHubOnWebBack = true
                openPacsUrl(
                    "https://pacs.omegascaneg.com/viewer/#/viewer?patientid=${Uri.encode(idVal)}",
                    "PACS — $idVal"
                )
            }
        })

        box.addView(makeSheetOptionRow(
            "شير من PACS بالخلفية (مثل Kem Sonic)",
            "ينشئ رابط الـ Viewer Share في الخلفية وينسخه ويشاركه تلقائياً",
            iconKind = "link",
            iconColor = Palette.GREEN_TEXT,
            trailingText = "خلفية",
            trailingBg = Palette.GREEN_SOFT_BG,
            trailingColor = Palette.GREEN_TEXT
        ) {
            val idVal = etId.text.toString().trim()
            val nameVal = etName.text.toString().trim().ifBlank { caseObj?.patientName.orEmpty() }
            val (searchUrl, searchTitle) = buildSearchUrl()
            val targetUrl = if (idVal.isNotEmpty()) {
                "https://pacs.omegascaneg.com/viewer/#/list?patientid=${Uri.encode(idVal)}"
            } else {
                searchUrl
            }
            val title = when {
                nameVal.isNotEmpty() && idVal.isNotEmpty() -> "$nameVal • ID: $idVal"
                nameVal.isNotEmpty() -> nameVal
                idVal.isNotEmpty() -> "شير PACS — $idVal"
                else -> "شير $searchTitle"
            }
            runBackgroundPacsShare(targetUrl, title)
        })

        box.addView(makeSheetOptionRow(
            "شير رابط الفحص (Share Link)",
            if (caseObj != null) "يجلب رابط الشير الفعلي للفحص وينسخه ويشاركه" else "يشارك رابط قائمة البحث الحالية في PACS",
            iconKind = "link",
            iconColor = Palette.AMBER_TEXT,
            trailingText = "شير",
            trailingBg = Palette.AMBER_SOFT_BG,
            trailingColor = Palette.AMBER_TEXT
        ) {
            val (fallbackUrl, _) = buildSearchUrl()
            sheet.dismiss()
            if (caseObj != null) {
                uiScope.launch {
                    try {
                        val link = repo.fetchCaseDetails(caseObj.orderId, caseObj.editUrl).shareLink
                        val finalUrl = if (!link.isNullOrBlank()) link else fallbackUrl
                        copyToClipboard("ShareLink", finalUrl)
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "${caseObj.patientName}\n$finalUrl")
                        }
                        startActivity(Intent.createChooser(shareIntent, "مشاركة رابط الفحص"))
                    } catch (_: SessionExpiredException) {
                        markSessionExpired()
                    } catch (_: Exception) {
                        Toast.makeText(this@MainActivity, "تعذر جلب رابط الشير حالياً", Toast.LENGTH_SHORT).show()
                    }
                }
            } else {
                copyToClipboard("PACSUrl", fallbackUrl)
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, fallbackUrl)
                }
                startActivity(Intent.createChooser(shareIntent, "مشاركة رابط الفحص"))
            }
        })

        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val shareCodeChip = makeChip("مشاركة الكود", Palette.TEAL, null, "#FFFFFF", "link", 12, 11.5f, 8, 9, 12f).apply {
            root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
        }
        shareCodeChip.root.setOnClickListener {
            val idVal = etId.text.toString().trim()
            val nameRaw = etName.text.toString().trim()
            val nameEn = transliterateArabicNameToEnglish(nameRaw)
            val msg = buildString {
                if (nameRaw.isNotEmpty()) appendLine("المريض: $nameRaw")
                if (nameEn.isNotEmpty() && nameEn != nameRaw) appendLine("Name: $nameEn")
                if (idVal.isNotEmpty()) {
                    appendLine("كود المريض: $idVal")
                    append("رابط PACS: https://pacs.omegascaneg.com/viewer/#/viewer?patientid=${Uri.encode(idVal)}")
                }
            }.trim()
            if (msg.isNotEmpty()) {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, msg)
                }
                startActivity(Intent.createChooser(shareIntent, "مشاركة كود المريض"))
            }
        }
        val copyCodeChip = makeChip("نسخ الكود", Palette.SURFACE_ELEV, Palette.BORDER_LIGHT, Palette.TEXT_PRIMARY, "copy", 12, 11.5f, 8, 9, 12f).apply {
            root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        copyCodeChip.root.setOnClickListener {
            val idVal = etId.text.toString().trim()
            if (idVal.isNotEmpty()) {
                copyToClipboard("PatientID", idVal)
                Toast.makeText(this, "تم نسخ الكود: $idVal", Toast.LENGTH_SHORT).show()
            } else {
                val nameEn = transliterateArabicNameToEnglish(etName.text.toString().trim())
                if (nameEn.isNotEmpty()) {
                    copyToClipboard("PatientNameEn", nameEn)
                    Toast.makeText(this, "تم نسخ الاسم: $nameEn", Toast.LENGTH_SHORT).show()
                }
            }
        }
        actionRow.addView(shareCodeChip.root)
        actionRow.addView(copyCodeChip.root)
        box.addView(actionRow)

        sheet.show()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun runBackgroundPacsShare(targetUrl: String, title: String) {
        val done = java.util.concurrent.atomic.AtomicBoolean(false)
        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

        val statusDialog = android.app.Dialog(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar).apply {
            setCancelable(true)
            window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            window?.setGravity(Gravity.BOTTOM)
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }

        val bannerRoot = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = roundedBg("#F0101826", 18f, Palette.BLUE_SOFT_BORDER, 1)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(10), dp(10), dp(10), dp(14)) }
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val statusTv = TextView(this).apply {
            text = "⏳ جاري فتح قائمة PACS... (0ث)"
            setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val toggleBtn = makeChip("عرض", Palette.BLUE_SOFT_BG, Palette.BLUE_SOFT_BORDER, Palette.BLUE_TEXT, null, 11, 10.5f, 7, 5, 10f).apply {
            root.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(5) }
        }
        val fullBtn = makeChip("فتح كامل", Palette.TEAL_SOFT_BG, Palette.TEAL_SOFT_BORDER, Palette.TEAL_TEXT, null, 11, 10.5f, 7, 5, 10f).apply {
            root.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(5) }
        }
        val closeBtn = makeChip("إيقاف", Palette.RED_SOFT_BG, Palette.RED_SOFT_BORDER, Palette.RED_TEXT, null, 11, 10.5f, 7, 5, 10f)
        topRow.addView(statusTv)
        topRow.addView(toggleBtn.root)
        topRow.addView(fullBtn.root)
        topRow.addView(closeBtn.root)
        bannerRoot.addView(topRow)

        val progressBar = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 15
            progressTintList = ColorStateList.valueOf(Color.parseColor(Palette.BLUE_TEXT))
            progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor(Palette.BORDER))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(4)).apply { topMargin = dp(8) }
        }
        bannerRoot.addView(progressBar)

        val hiddenWeb = WebView(this).apply {
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(320)).apply { topMargin = dp(8) }
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        }
        bannerRoot.addView(hiddenWeb)

        val wrapper = FrameLayout(this).apply {
            setPadding(dp(10), dp(10), dp(10), dp(14))
            addView(bannerRoot)
        }
        statusDialog.setContentView(wrapper)

        var bgVisible = false
        var lastStepMsg = "⏳ جاري فتح قائمة PACS..."
        val startMs = System.currentTimeMillis()
        val tickRunnable = object : Runnable {
            override fun run() {
                if (done.get()) return
                val sec = ((System.currentTimeMillis() - startMs) / 1000L).coerceAtLeast(0L)
                statusTv.text = "$lastStepMsg (${sec}ث)"
                mainHandler.postDelayed(this, 1000L)
            }
        }
        mainHandler.postDelayed(tickRunnable, 1000L)

        toggleBtn.root.setOnClickListener {
            bgVisible = !bgVisible
            hiddenWeb.visibility = if (bgVisible) View.VISIBLE else View.GONE
            toggleBtn.label.text = if (bgVisible) "إخفاء" else "عرض"
        }

        fun updateStep(msg: String, prog: Int) {
            runOnUiThread {
                lastStepMsg = msg
                val sec = ((System.currentTimeMillis() - startMs) / 1000L).coerceAtLeast(0L)
                statusTv.text = "$msg (${sec}ث)"
                progressBar.progress = prog
            }
        }

        fun cleanup() {
            mainHandler.removeCallbacks(tickRunnable)
            runOnUiThread {
                try {
                    if (statusDialog.isShowing) statusDialog.dismiss()
                    hiddenWeb.stopLoading()
                    hiddenWeb.destroy()
                } catch (e: Exception) {
                    android.util.Log.w("MainActivity", "Failed to clean up hidden WebView", e)
                }
            }
        }

        fullBtn.root.setOnClickListener {
            if (done.compareAndSet(false, true)) {
                cleanup()
                startActivity(Intent(this, ShareWebViewActivity::class.java).apply {
                    putExtra("url", targetUrl)
                    putExtra("title", title)
                    putExtra("auto_share", true)
                })
            }
        }

        closeBtn.root.setOnClickListener {
            if (done.compareAndSet(false, true)) {
                cleanup()
                Toast.makeText(this, "تم إلغاء الشير بالخلفية", Toast.LENGTH_SHORT).show()
            }
        }

        statusDialog.setOnCancelListener {
            if (done.compareAndSet(false, true)) {
                cleanup()
            }
        }

        val timeoutRunnable = Runnable {
            if (done.compareAndSet(false, true)) {
                updateStep("⚠️ استغرق وقتاً أطول — اضغط «عرض الخلفية» للمتابعة", 100)
                Toast.makeText(this, "يمكنك فتح «شير من PACS» يدوياً لو يحتاج تسجيل دخول", Toast.LENGTH_LONG).show()
                cleanup()
            }
        }
        mainHandler.postDelayed(timeoutRunnable, 60_000L)

        var detectedPatientName = ""
        hiddenWeb.addJavascriptInterface(object {
            @android.webkit.JavascriptInterface
            fun onStep(msg: String, prog: Int) {
                if (!done.get()) updateStep(msg, prog)
            }

            @android.webkit.JavascriptInterface
            fun onPatientName(name: String) {
                val cleaned = name.trim()
                if (cleaned.length >= 2 && detectedPatientName.isEmpty()) {
                    detectedPatientName = cleaned
                }
            }

            @android.webkit.JavascriptInterface
            fun onShareUrl(url: String) {
                if (url.isBlank() || !done.compareAndSet(false, true)) return
                mainHandler.removeCallbacks(timeoutRunnable)
                val finalTitle = if (detectedPatientName.isNotEmpty() && !title.contains(detectedPatientName, ignoreCase = true)) {
                    "$detectedPatientName • $title"
                } else {
                    title
                }
                runOnUiThread {
                    cleanup()
                    prefs.edit().putString("last_pacs_share_link", url).apply()
                    PacsManager.saveShareHistory(prefs, finalTitle, url)
                    refreshHubHistoryAction?.invoke()
                    copyToClipboard("PACSShareLink", url)
                    Toast.makeText(this@MainActivity, "✅ تم استخراج رابط الشير ونسخه", Toast.LENGTH_SHORT).show()
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "$finalTitle\n$url")
                    }
                    startActivity(Intent.createChooser(shareIntent, "مشاركة رابط الفحص"))
                }
            }
        }, "BgShareBridge")

        val bgJs = """
            (function(){
              if(window.__bgShareRunning) return;
              window.__bgShareRunning = true;
              const PACS_HOST = 'pacs.omegascaneg.com';
              const sleep = (ms) => new Promise(r => setTimeout(r, ms));
              function step(m,p){ try{ BgShareBridge.onStep(m,p); }catch(e){} }
              function isVisible(el){
                if(!el) return false;
                const r = el.getBoundingClientRect();
                const s = window.getComputedStyle(el);
                return r.width > 0 && r.height > 0 && s.visibility !== 'hidden' && s.display !== 'none';
              }
              function realClick(el){
                if(!el) return;
                ['mousedown','mouseup','click'].forEach(t => {
                  el.dispatchEvent(new MouseEvent(t, { bubbles: true, cancelable: true, view: window }));
                });
              }
              function isValidViewerUrl(url){
                if(!url || url.length < 25) return false;
                const lower = url.toLowerCase();
                const hostOk = lower.includes(PACS_HOST) || lower.includes(window.location.host.toLowerCase());
                return hostOk && lower.includes('viewer') && !lower.includes('#/list');
              }
              function findViewerUrl(){
                const regex = new RegExp('https?://[^\\s<>]+', 'g');
                const rows = Array.from(document.querySelectorAll('tr, div, li')).filter(el => isVisible(el) && el.innerText && el.innerText.includes('Viewer'));
                for(const row of rows){
                  const txt = row.innerText;
                  if(!txt.includes('List\n') && !txt.includes('Report')){
                    const matches = txt.match(regex) || [];
                    const v = matches.find(u => isValidViewerUrl(u));
                    if(v) return v.trim();
                  }
                }
                const inputs = Array.from(document.querySelectorAll('input, textarea')).filter(i => isVisible(i) && i.value && i.value.startsWith('http')).sort((a,b) => a.getBoundingClientRect().top - b.getBoundingClientRect().top);
                const vIn = inputs.find(i => isValidViewerUrl(i.value));
                if(vIn) return vIn.value.trim();
                if(inputs.length >= 2 && inputs[1].value.includes(PACS_HOST)) return inputs[1].value.trim();
                return null;
              }
              function findShareButton(){
                const all = Array.from(document.querySelectorAll('button, a, div, span, i, li'));
                let btn = all.find(el => isVisible(el) && el.innerText && el.innerText.trim() === 'Share' && el.children.length === 0);
                if(btn) return btn;
                btn = all.find(el => {
                  if(!isVisible(el)) return false;
                  const r = el.getBoundingClientRect();
                  if(r.top > 350 || r.width > 120 || r.height > 120) return false;
                  const attrs = [
                    el.getAttribute('title'), el.getAttribute('aria-label'), el.getAttribute('data-original-title'),
                    el.getAttribute('ng-click'), el.getAttribute('uib-tooltip'), el.getAttribute('tooltip'),
                    typeof el.className === 'string' ? el.className : '', el.id
                  ].join(' ').toLowerCase();
                  return attrs.includes('share') && !attrs.includes('unshare');
                });
                if(btn) return btn.closest('button, a, li') || btn;
                const icons = Array.from(document.querySelectorAll('button, a, i, span, svg')).filter(el => {
                  if(!isVisible(el)) return false;
                  const r = el.getBoundingClientRect();
                  return r.top > 40 && r.top < 260 && r.width >= 16 && r.width <= 60 && r.height >= 16 && r.height <= 60 && (el.innerText || '').trim() === '';
                });
                const unique = [];
                for(const el of icons){
                  const r = el.getBoundingClientRect();
                  if(!unique.some(u => Math.abs(u.r.left - r.left) < 12 && Math.abs(u.r.top - r.top) < 12)) unique.push({ el, r });
                }
                unique.sort((a,b) => Math.abs(a.r.top - b.r.top) > 15 ? a.r.top - b.r.top : a.r.left - b.r.left);
                if(unique.length >= 7){
                  const target = unique[6].el;
                  return target.closest('button, a, li') || target;
                }
                return null;
              }
              function selectFirstStudyRow(){
                const trs = Array.from(document.querySelectorAll('tbody tr, table tr')).filter(tr => {
                  if(!isVisible(tr)) return false;
                  const tds = tr.querySelectorAll('td');
                  return tds.length >= 3 && (tr.innerText || '').trim().length > 5;
                });
                if(trs.length > 0){
                  const firstRow = trs[0];
                  const tds = firstRow.querySelectorAll('td');
                  for(const td of tds){
                    const txt = (td.innerText || '').trim();
                    if(txt.length >= 4 && !/^\d+$/.test(txt) && !/^\d{4}\/\d{2}\/\d{2}/.test(txt) && !/^(CT|MR|CR|DX|US|MG|OT)$/i.test(txt)){
                      try{ BgShareBridge.onPatientName(txt); }catch(e){}
                      break;
                    }
                  }
                  const cb = firstRow.querySelector('input[type=checkbox]');
                  if(cb && !cb.checked) realClick(cb);
                  const firstTd = firstRow.querySelector('td');
                  realClick(firstTd || firstRow);
                  realClick(firstRow);
                  return true;
                }
                return false;
              }
              async function run(){
                try {
                  step('⏳ جارٍ تحميل الفحوصات وتحديد أول فحص تلقائياً...', 20);
                  for(let i = 0; i < 35; i++){
                    const passInput = document.querySelector('input[type=password]');
                    if(passInput && isVisible(passInput)){
                      step('🔐 يرجى تسجيل الدخول — اضغط «عرض الخلفية»', 25);
                      return;
                    }
                    const bodyText = document.body ? document.body.innerText : '';
                    if(bodyText.includes('Share Study/Patient') || bodyText.includes('Information of Share')) break;
                    if(selectFirstStudyRow()){ await sleep(500); break; }
                    await sleep(400);
                  }
                  const bodyNow = document.body ? document.body.innerText : '';
                  if(!bodyNow.includes('Share Study/Patient') && !bodyNow.includes('Information of Share')){
                    step('🖱️ جارٍ الضغط على أيقونة Share...', 40);
                    let shareBtn = null;
                    for(let i = 0; i < 15; i++){
                      shareBtn = findShareButton();
                      if(shareBtn) break;
                      await sleep(300);
                    }
                    if(!shareBtn){
                      step('⚠️ لم يُعثر على زر Share — اضغط «عرض الخلفية»', 45);
                      return;
                    }
                    realClick(shareBtn);
                    for(let i = 0; i < 25; i++){
                      await sleep(250);
                      if(document.body.innerText.includes('Share Study/Patient')) break;
                    }
                  }
                  if(document.body.innerText.includes('Share Study/Patient')){
                    step('⚙️ جارٍ تحديد Guest و 90 days...', 60);
                    const guest = Array.from(document.querySelectorAll('label, span, div')).find(el => isVisible(el) && el.innerText && el.innerText.trim() === 'Guest');
                    if(guest){
                      realClick(guest);
                      const radio = guest.querySelector('input[type=radio]') || guest.previousElementSibling;
                      if(radio) realClick(radio);
                    }
                    await sleep(200);
                    const days = Array.from(document.querySelectorAll('button, span, div, label')).find(el => isVisible(el) && el.innerText && el.innerText.trim() === '90 days');
                    if(days) realClick(days);
                    await sleep(200);
                    const confirms = Array.from(document.querySelectorAll('button')).filter(el => isVisible(el) && el.innerText && el.innerText.trim() === 'Share').sort((a,b) => b.getBoundingClientRect().top - a.getBoundingClientRect().top);
                    if(confirms.length > 0){
                      step('🔗 جارٍ إنشاء رابط المشاركة...', 75);
                      realClick(confirms[0]);
                    }
                  }
                  let found = null;
                  for(let attempt = 0; attempt < 60; attempt++){
                    await sleep(250);
                    if(!document.body.innerText.includes('Information of Share')) continue;
                    found = findViewerUrl();
                    if(found) break;
                    if(attempt % 6 === 0) step('⏳ جارٍ استخراج رابط الـ Viewer...', Math.min(95, 75 + Math.floor(attempt / 3)));
                  }
                  if(found){
                    step('✅ تم استخراج رابط الشير بنجاح!', 100);
                    try{ BgShareBridge.onShareUrl(found); }catch(e){}
                  } else {
                    step('⚠️ لم يُعثر على رابط Viewer — اضغط «عرض الخلفية»', 90);
                  }
                } catch(e){
                  step('⚠️ حدث خطأ — اضغط «عرض الخلفية» للمتابعة', 90);
                } finally {
                  window.__bgShareRunning = false;
                }
              }
              run();
            })();
        """.trimIndent()

        hiddenWeb.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                if (!done.get()) {
                    updateStep("📄 تم تحميل الصفحة — جارٍ تشغيل الأتمتة...", 30)
                    view?.evaluateJavascript(bgJs, null)
                }
            }
        }
        statusDialog.show()
        hiddenWeb.loadUrl(targetUrl)
    }

    private fun transliterateArabicNameToEnglish(input: String): String {
        val cleaned = input
            .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.isEmpty()) return ""

        val commonNames = mapOf(
            "محمد" to "Mohamed",
            "أحمد" to "Ahmed",
            "احمد" to "Ahmed",
            "محمود" to "Mahmoud",
            "إبراهيم" to "Ibrahim",
            "ابراهيم" to "Ibrahim",
            "علي" to "Ali",
            "على" to "Ali",
            "حسن" to "Hassan",
            "حسين" to "Hussein",
            "يوسف" to "Youssef",
            "عمر" to "Omar",
            "خالد" to "Khaled",
            "مصطفى" to "Mostafa",
            "مصطفي" to "Mostafa",
            "طارق" to "Tarek",
            "وليد" to "Walid",
            "كريم" to "Karim",
            "رامي" to "Ramy",
            "تامر" to "Tamer",
            "سعيد" to "Said",
            "سيد" to "Sayed",
            "السيد" to "Elsayed",
            "جمال" to "Gamal",
            "كمال" to "Kamal",
            "صلاح" to "Salah",
            "سمير" to "Samir",
            "نبيل" to "Nabil",
            "عادل" to "Adel",
            "أيمن" to "Ayman",
            "ايمن" to "Ayman",
            "هشام" to "Hesham",
            "شريف" to "Sherif",
            "عمرو" to "Amr",
            "سامح" to "Sameh",
            "ماجد" to "Maged",
            "مجدي" to "Magdy",
            "مجدى" to "Magdy",
            "أشرف" to "Ashraf",
            "اشرف" to "Ashraf",
            "ياسر" to "Yasser",
            "إيهاب" to "Ehab",
            "ايهاب" to "Ehab",
            "عصام" to "Essam",
            "عبدالله" to "Abdallah",
            "عبدالرحمن" to "Abdelrahman",
            "عبدالعزيز" to "Abdelaziz",
            "عبدالحميد" to "Abdelhamid",
            "عبدالفتاح" to "Abdelfattah",
            "عبدالسلام" to "Abdelsalam",
            "عبدالكريم" to "Abdelkarim",
            "عبدالناصر" to "Abdelnasser",
            "عبدالمنعم" to "Abdelmoneim",
            "فاطمة" to "Fatma",
            "فاطمه" to "Fatma",
            "عائشة" to "Aisha",
            "عائشه" to "Aisha",
            "مريم" to "Mariam",
            "سارة" to "Sara",
            "ساره" to "Sara",
            "نور" to "Nour",
            "منى" to "Mona",
            "مني" to "Mona",
            "هبة" to "Heba",
            "هبه" to "Heba",
            "دينا" to "Dina",
            "رنا" to "Rana",
            "نهى" to "Noha",
            "أمل" to "Amal",
            "امل" to "Amal",
            "أميرة" to "Amira",
            "اميرة" to "Amira",
            "هدى" to "Hoda",
            "ايمان" to "Eman",
            "إيمان" to "Eman",
            "زينب" to "Zeinab",
            "سلمى" to "Salma",
            "ياسمين" to "Yasmin",
            "شيماء" to "Shaimaa",
            "عبير" to "Abeer",
            "حنان" to "Hanan",
            "رانيا" to "Rania",
            "سحر" to "Sahar",
            "هند" to "Hend",
            "ندى" to "Nada"
        )

        val charMap = mapOf(
            'ا' to "a", 'أ' to "a", 'إ' to "e", 'آ' to "a", 'ى' to "a",
            'ب' to "b", 'ت' to "t", 'ث' to "th", 'ج' to "g", 'ح' to "h",
            'خ' to "kh", 'د' to "d", 'ذ' to "z", 'ر' to "r", 'ز' to "z",
            'س' to "s", 'ش' to "sh", 'ص' to "s", 'ض' to "d", 'ط' to "t",
            'ظ' to "z", 'ع' to "a", 'غ' to "gh", 'ف' to "f", 'ق' to "k",
            'ك' to "k", 'ل' to "l", 'م' to "m", 'ن' to "n", 'ه' to "h",
            'ة' to "a", 'و' to "o", 'ؤ' to "o", 'ي' to "y", 'ئ' to "e",
            'ء' to ""
        )

        val tokens = cleaned.split(" ")
        val merged = mutableListOf<String>()
        var i = 0
        while (i < tokens.size) {
            val t = tokens[i]
            if (t == "عبد" && i + 1 < tokens.size) {
                merged.add("عبد${tokens[i + 1]}")
                i += 2
            } else {
                merged.add(t)
                i += 1
            }
        }

        return merged.joinToString(" ") { word ->
            commonNames[word] ?: buildString {
                for (ch in word) {
                    append(charMap[ch] ?: ch.toString())
                }
            }.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ENGLISH) else it.toString() }
        }.replace(Regex("\\s+"), " ").trim()
    }
}
