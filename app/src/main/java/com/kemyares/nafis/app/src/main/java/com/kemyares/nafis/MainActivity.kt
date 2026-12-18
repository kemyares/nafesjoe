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
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    // --- لوحة ألوان هادئة واحترافية للوضع الداكن ---
    private object Palette {
        const val BG = "#0D1117"
        const val SURFACE = "#161B22"
        const val SURFACE_ALT = "#1C222B"
        const val SURFACE_ELEV = "#212832"
        const val BORDER = "#2B333E"
        const val BORDER_LIGHT = "#3A4452"
        const val DIVIDER = "#232A34"

        const val TEXT_PRIMARY = "#F0F6FC"
        const val TEXT_SECONDARY = "#8B949E"
        const val TEXT_MUTED = "#6E7681"

        const val BLUE = "#1F6FEB"
        const val BLUE_SOFT_BG = "#162436"
        const val BLUE_SOFT_BORDER = "#2F5B91"
        const val BLUE_TEXT = "#79C0FF"

        const val GREEN = "#1F6F43"
        const val GREEN_TEXT = "#56D364"

        const val TEAL = "#0E6251"
        const val TEAL_SOFT_BG = "#102826"
        const val TEAL_SOFT_BORDER = "#1F6E65"
        const val TEAL_TEXT = "#4FD1C5"

        const val AMBER = "#D29922"
        const val AMBER_SOFT_BG = "#2A2111"
        const val AMBER_SOFT_BORDER = "#7A560F"
        const val AMBER_TEXT = "#F2CC60"

        const val RED = "#DA3633"
        const val RED_SOFT_BG = "#271416"
        const val RED_SOFT_BORDER = "#7A282B"
        const val RED_TEXT = "#FF9492"

        const val PURPLE_SOFT_BG = "#221A33"
        const val PURPLE_TEXT = "#C9A7FF"

        const val PIN_BG = "#151D2B"
        const val PIN_BORDER = "#B08800"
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

    private lateinit var prefs: SharedPreferences
    private lateinit var repo: NafisRepository
    private val uiScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private var allCases: List<RadiationCase> = emptyList()
    private var currentModality = "ALL"
    private var currentStatus = 2
    private var selectedCal: Calendar = Calendar.getInstance()
    private var searchQuery = ""
    private var isExternalWebMode = false
    private var currentWebUrl = ""
    private var loadJob: Job? = null
    private val expandedNotes = mutableSetOf<String>()

    private lateinit var liveStatusBadge: TextView
    private lateinit var liveStatusDot: View
    private lateinit var sessionBanner: LinearLayout
    private lateinit var dayLabelText: TextView
    private lateinit var dateDigitsText: TextView
    private lateinit var todayJumpBtn: LinearLayout
    private lateinit var statusSelectorLabel: TextView
    private lateinit var modalitySelectorLabel: TextView
    private lateinit var searchBox: EditText
    private lateinit var clearSearchBtn: ImageView
    private lateinit var statsRow: LinearLayout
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

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("nafis_prefs", Context.MODE_PRIVATE)
        repo = NafisRepository { prefs.getString("session_cookie", "").orEmpty() }

        window.statusBarColor = Color.parseColor(Palette.BG)
        window.navigationBarColor = Color.parseColor(Palette.BG)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    100
                )
            }
        }

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor(Palette.BG))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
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
        buildDateNavigator()
        buildFilterSelectors()
        buildSearchBar()
        buildStatsBar()
        buildCasesList()
        buildWebOverlay()

        root.addView(mainPanel)
        root.addView(webContainer)
        setContentView(root)

        updateLiveStatusHeader()
        updateDateUI()
        updateSelectorLabels()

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

    // --- 1. الشريط العلوي ---
    private fun buildTopBar() {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val appTitle = TextView(this).apply {
            text = "Nafis Monitor"
            setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
            textSize = 17.5f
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
            textSize = 11f
            setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
        }

        liveRow.addView(liveStatusDot)
        liveRow.addView(liveStatusBadge)

        titleCol.addView(appTitle)
        titleCol.addView(liveRow)

        val refreshIconBtn = makeIconOnlyButton("refresh", Palette.TEXT_PRIMARY, Palette.SURFACE_ALT, Palette.BORDER, 38).apply {
            contentDescription = "تحديث"
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)).apply { marginEnd = dp(7) }
            setOnClickListener {
                hideKeyboard()
                repo.clearCache()
                expandedNotes.clear()
                loadCases()
            }
        }

        val settingsIconBtn = makeIconOnlyButton("gear", Palette.TEXT_PRIMARY, Palette.SURFACE_ALT, Palette.BORDER, 38).apply {
            contentDescription = "الإعدادات"
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)).apply { marginEnd = dp(7) }
            setOnClickListener {
                hideKeyboard()
                showSettingsSheet()
            }
        }

        val loginChip = makeChip(
            text = "دخول",
            bgHex = Palette.BLUE,
            strokeHex = null,
            textHex = "#FFFFFF",
            iconKind = "external",
            iconSizeDp = 13,
            textSizeSp = 12f,
            padHDp = 12,
            padVDp = 0,
            radiusDp = 9f
        ).root.apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                dp(38)
            )
            setOnClickListener {
                hideKeyboard()
                showLoginWebView()
            }
        }

        row.addView(titleCol)
        row.addView(refreshIconBtn)
        row.addView(settingsIconBtn)
        row.addView(loginChip)
        mainPanel.addView(row)
    }

    // --- شريط تحذير انتهاء الجلسة ---
    private fun buildSessionBanner() {
        sessionBanner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = makeRipple(Palette.RED_SOFT_BG, Palette.RED_SOFT_BORDER, 9f, 1)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            visibility = View.GONE
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            setOnClickListener {
                hideKeyboard()
                showLoginWebView()
            }
        }

        val icon = ImageView(this).apply {
            setImageDrawable(makeIcon("info", Palette.RED_TEXT, 16))
            layoutParams = LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(6) }
        }

        val text = TextView(this).apply {
            text = "انتهت جلسة النفيس — اضغط لإعادة تسجيل الدخول"
            setTextColor(Color.parseColor(Palette.RED_TEXT))
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
        }

        sessionBanner.addView(icon)
        sessionBanner.addView(text)
        mainPanel.addView(sessionBanner)
    }

    // --- 2. شريط التاريخ الاحترافي ---
    private fun buildDateNavigator() {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(Palette.SURFACE, 10f, Palette.BORDER, 1)
            setPadding(dp(6), dp(5), dp(6), dp(5))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }

        // RTL: اليمين (chevron_right) لليوم السابق
        val prevBtn = makeIconOnlyButton("chevron_right", Palette.TEXT_PRIMARY, Palette.SURFACE_ALT, Palette.BORDER, 36).apply {
            contentDescription = "اليوم السابق"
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
            background = makeRipple(Palette.SURFACE, null, 8f, 0)
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply {
                marginStart = dp(6)
                marginEnd = dp(6)
            }
            setOnClickListener {
                hideKeyboard()
                openDatePicker()
            }
        }

        val calIcon = ImageView(this).apply {
            setImageDrawable(makeIcon("calendar", Palette.BLUE_TEXT, 15))
            layoutParams = LinearLayout.LayoutParams(dp(15), dp(15)).apply { marginEnd = dp(7) }
        }

        dayLabelText = TextView(this).apply {
            setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(6) }
        }

        val sepDot = TextView(this).apply {
            text = "•"
            setTextColor(Color.parseColor(Palette.TEXT_MUTED))
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(6) }
        }

        dateDigitsText = TextView(this).apply {
            setTextColor(Color.parseColor(Palette.BLUE_TEXT))
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            layoutDirection = View.LAYOUT_DIRECTION_LTR
        }

        centerBtn.addView(calIcon)
        centerBtn.addView(dayLabelText)
        centerBtn.addView(sepDot)
        centerBtn.addView(dateDigitsText)

        todayJumpBtn = makeChip(
            text = "اليوم",
            bgHex = Palette.BLUE_SOFT_BG,
            strokeHex = Palette.BLUE_SOFT_BORDER,
            textHex = Palette.BLUE_TEXT,
            textSizeSp = 11.5f,
            padHDp = 9,
            padVDp = 0,
            radiusDp = 7f
        ).root.apply {
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                dp(32)
            ).apply { marginEnd = dp(6) }
            setOnClickListener {
                hideKeyboard()
                selectedCal = Calendar.getInstance()
                updateDateUI()
                loadCases()
            }
        }

        // RTL: اليسار (chevron_left) لليوم التالي
        val nextBtn = makeIconOnlyButton("chevron_left", Palette.TEXT_PRIMARY, Palette.SURFACE_ALT, Palette.BORDER, 36).apply {
            contentDescription = "اليوم التالي"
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

    // --- 3. قوائم الحالة والفئة (BottomSheet Menus أنيقة بدل Spinner) ---
    private fun buildFilterSelectors() {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }

        val statusBox = createDropdownTrigger("الحالة") {
            hideKeyboard()
            showStatusPickerSheet()
        }.also { (box, valueText) ->
            statusSelectorLabel = valueText
            box.layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(6) }
        }.first

        val modalityBox = createDropdownTrigger("الجهاز") {
            hideKeyboard()
            showModalityPickerSheet()
        }.also { (box, valueText) ->
            modalitySelectorLabel = valueText
            box.layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f)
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
            setPadding(dp(11), 0, dp(11), 0)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }

        val prefixTv = TextView(this).apply {
            text = "$prefix:"
            setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
            textSize = 11.5f
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(5) }
        }

        val valueTv = TextView(this).apply {
            setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val chevron = ImageView(this).apply {
            setImageDrawable(makeIcon("chevron_down", Palette.TEXT_SECONDARY, 14))
            layoutParams = LinearLayout.LayoutParams(dp(14), dp(14)).apply { marginStart = dp(4) }
        }

        box.addView(prefixTv)
        box.addView(valueTv)
        box.addView(chevron)
        return box to valueTv
    }

    // --- 4. شريط البحث مع أيقونة بحث وزرار مسح ---
    private fun buildSearchBar() {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(Palette.SURFACE, 9f, Palette.BORDER, 1)
            setPadding(dp(10), 0, dp(10), 0)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(40)
            ).apply { bottomMargin = dp(8) }
        }

        val searchIcon = ImageView(this).apply {
            setImageDrawable(makeIcon("search", Palette.TEXT_SECONDARY, 15))
            layoutParams = LinearLayout.LayoutParams(dp(15), dp(15)).apply { marginEnd = dp(8) }
        }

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
            setImageDrawable(makeIcon("close", Palette.TEXT_SECONDARY, 14))
            setPadding(dp(6), dp(6), dp(6), dp(6))
            visibility = View.GONE
            isClickable = true
            isFocusable = true
            background = makeRipple(Palette.SURFACE, null, 12f, 0)
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(26))
            setOnClickListener {
                searchBox.setText("")
                hideKeyboard()
                searchBox.clearFocus()
            }
        }

        wrap.addView(searchIcon)
        wrap.addView(searchBox)
        wrap.addView(clearSearchBtn)
        mainPanel.addView(wrap)
    }

    // --- 5. شريط الإحصائيات التفاعلي (Chips مرتبة بدون مشاكل BiDi) ---
    private fun buildStatsBar() {
        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }

        statsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        scroll.addView(statsRow)
        mainPanel.addView(scroll)
    }

    private fun updateStatsChips() {
        statsRow.removeAllViews()

        val totalExams = allCases.size
        val totalPatients = allCases.map { it.patientId }.distinct().size
        val ctCount = allCases.count { it.modality == "CT" }
        val mriCount = allCases.count { it.modality == "MRI" }
        val crCount = allCases.count { it.modality == "CR" }

        fun addChip(label: String, count: Int, filterKey: String?, accentText: String, activeBg: String, activeBorder: String) {
            val isActive = filterKey != null && currentModality == filterKey
            val bg = if (isActive) activeBg else Palette.SURFACE
            val stroke = if (isActive) activeBorder else Palette.BORDER

            val chip = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_LTR
                background = if (filterKey != null) makeRipple(bg, stroke, 16f, 1) else roundedBg(bg, 16f, stroke, 1)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(6) }
                if (filterKey != null) {
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        currentModality = filterKey
                        updateSelectorLabels()
                        renderCases()
                    }
                }
            }

            val labelTv = TextView(this).apply {
                text = label
                setTextColor(Color.parseColor(if (isActive) accentText else Palette.TEXT_SECONDARY))
                textSize = 11.5f
                typeface = if (isActive) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = dp(5) }
            }

            val countTv = TextView(this).apply {
                text = count.toString()
                setTextColor(Color.parseColor(accentText))
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
            }

            chip.addView(labelTv)
            chip.addView(countTv)
            statsRow.addView(chip)
        }

        addChip("فحوصات", totalExams, "ALL", Palette.TEXT_PRIMARY, Palette.BLUE_SOFT_BG, Palette.BLUE_SOFT_BORDER)
        addChip("مرضى", totalPatients, null, Palette.TEXT_SECONDARY, Palette.SURFACE, Palette.BORDER)
        addChip("CT", ctCount, "CT", Palette.BLUE_TEXT, Palette.BLUE_SOFT_BG, Palette.BLUE_SOFT_BORDER)
        addChip("MRI", mriCount, "MRI", Palette.PURPLE_TEXT, Palette.PURPLE_SOFT_BG, "#6E40C9")
        addChip("CR", crCount, "CR", Palette.GREEN_TEXT, "#12291C", "#2EA043")
    }

    // --- 6. قائمة الحالات ---
    @SuppressLint("ClickableViewAccessibility")
    private fun buildCasesList() {
        swipeRefresh = SwipeRefreshLayout(this).apply {
            setColorSchemeColors(
                Color.parseColor(Palette.BLUE),
                Color.parseColor(Palette.GREEN_TEXT)
            )
            setProgressBackgroundColorSchemeColor(Color.parseColor(Palette.SURFACE_ELEV))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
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

    // --- شاشة WebView الاحترافية ---
    @SuppressLint("SetJavaScriptEnabled")
    private fun buildWebOverlay() {
        webContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setBackgroundColor(Color.parseColor(Palette.BG))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor(Palette.SURFACE))
            setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val primaryChip = makeChip(
            text = "إغلاق",
            bgHex = Palette.GREEN,
            strokeHex = null,
            textHex = "#FFFFFF",
            textSizeSp = 12f,
            padHDp = 12,
            padVDp = 0,
            radiusDp = 8f
        )
        webPrimaryBtn = primaryChip.root.apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                dp(36)
            )
            setOnClickListener {
                if (isExternalWebMode) {
                    webContainer.visibility = View.GONE
                    mainPanel.visibility = View.VISIBLE
                } else {
                    val cookies = CookieManager.getInstance().getCookie("https://omega.alnafis.com").orEmpty()
                    if (cookies.isNotBlank()) {
                        saveCookieAndOpenCases(cookies)
                    } else {
                        Toast.makeText(this@MainActivity, "سجّل دخول على الموقع الأول", Toast.LENGTH_SHORT).show()
                    }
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
                marginStart = dp(8)
                marginEnd = dp(8)
            }
        }

        webReloadBtn = makeIconOnlyButton("refresh", Palette.TEXT_PRIMARY, Palette.SURFACE_ALT, Palette.BORDER, 36).apply {
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(6) }
            setOnClickListener { webView.reload() }
        }

        webExternalBtn = makeIconOnlyButton("external", Palette.BLUE_TEXT, Palette.SURFACE_ALT, Palette.BORDER, 36).apply {
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
            setOnClickListener {
                if (currentWebUrl.isNotBlank()) {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentWebUrl)))
                }
            }
        }

        toolbar.addView(webPrimaryBtn)
        toolbar.addView(webTitleText)
        toolbar.addView(webReloadBtn)
        toolbar.addView(webExternalBtn)

        val topHairline = View(this).apply {
            setBackgroundColor(Color.parseColor(Palette.BORDER))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
        }

        webView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    if (!url.isNullOrBlank() && url != "about:blank") {
                        currentWebUrl = url
                    }
                    if (isExternalWebMode) return
                    val cookies = CookieManager.getInstance().getCookie("https://omega.alnafis.com").orEmpty()
                    val loggedIn = url != null &&
                            !url.contains("login", ignoreCase = true) &&
                            cookies.isNotBlank() &&
                            url.length > "https://omega.alnafis.com/".length

                    if (loggedIn) {
                        saveCookieAndOpenCases(cookies)
                    }
                }
            }
        }

        webContainer.addView(toolbar)
        webContainer.addView(topHairline)
        webContainer.addView(webView)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent?.getBooleanExtra("open_login", false) == true) {
            showLoginWebView()
        }
    }

    override fun onResume() {
        super.onResume()
        updateLiveStatusHeader()
        if (prefs.getBoolean("session_expired", false)) {
            sessionBanner.visibility = View.VISIBLE
        }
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

    // --- دوال المساعدة للتصميم والأيقونات ---
    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private fun dpF(v: Float): Float = v * resources.displayMetrics.density

    private fun roundedBg(
        fillHex: String,
        radiusDp: Float = 8f,
        strokeHex: String? = null,
        strokeWidthDp: Int = 1
    ): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(radiusDp)
            setColor(Color.parseColor(fillHex))
            if (strokeHex != null && strokeWidthDp > 0) {
                setStroke(dp(strokeWidthDp).coerceAtLeast(1), Color.parseColor(strokeHex))
            }
        }
    }

    private fun makeRipple(
        fillHex: String,
        strokeHex: String? = null,
        radiusDp: Float = 8f,
        strokeWidthDp: Int = 1
    ): RippleDrawable {
        val content = roundedBg(fillHex, radiusDp, strokeHex, strokeWidthDp)
        val mask = roundedBg("#FFFFFF", radiusDp)
        return RippleDrawable(ColorStateList.valueOf(Color.parseColor("#33FFFFFF")), content, mask)
    }

    private fun makeChip(
        text: String,
        bgHex: String,
        strokeHex: String? = null,
        textHex: String = Palette.TEXT_PRIMARY,
        iconKind: String? = null,
        iconSizeDp: Int = 13,
        textSizeSp: Float = 11.5f,
        padHDp: Int = 6,
        padVDp: Int = 6,
        radiusDp: Float = 8f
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
                layoutParams = LinearLayout.LayoutParams(dp(iconSizeDp), dp(iconSizeDp)).apply {
                    marginEnd = dp(4)
                }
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

    private fun makeIconOnlyButton(
        iconKind: String,
        iconHex: String,
        bgHex: String,
        strokeHex: String?,
        sizeDp: Int
    ): ImageView {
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
                this.color = color
                style = Paint.Style.STROKE
                strokeWidth = px * 0.11f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.FILL
            }

            override fun getIntrinsicWidth(): Int = px
            override fun getIntrinsicHeight(): Int = px
            override fun setAlpha(alpha: Int) {
                paint.alpha = alpha
                fillPaint.alpha = alpha
            }
            override fun setColorFilter(cf: ColorFilter?) {
                paint.colorFilter = cf
                fillPaint.colorFilter = cf
            }
            @Suppress("OVERRIDE_DEPRECATION")
            override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

            override fun draw(canvas: Canvas) {
                val b = bounds
                val sx = b.width() / 24f
                val sy = b.height() / 24f
                canvas.save()
                canvas.translate(b.left.toFloat(), b.top.toFloat())
                canvas.scale(sx, sy)
                paint.strokeWidth = 2.0f

                when (kind) {
                    "gear" -> {
                        canvas.drawCircle(12f, 12f, 3.3f, paint)
                        canvas.drawCircle(12f, 12f, 7.2f, paint)
                        for (i in 0 until 8) {
                            canvas.save()
                            canvas.rotate(i * 45f, 12f, 12f)
                            canvas.drawLine(12f, 2.2f, 12f, 4.8f, paint)
                            canvas.restore()
                        }
                    }
                    "pin" -> {
                        canvas.drawLine(8f, 4f, 16f, 4f, paint)
                        val p = Path().apply {
                            moveTo(9f, 4f)
                            lineTo(9f, 11f)
                            lineTo(6f, 14.5f)
                            lineTo(18f, 14.5f)
                            lineTo(15f, 11f)
                            lineTo(15f, 4f)
                        }
                        canvas.drawPath(p, paint)
                        canvas.drawLine(12f, 14.5f, 12f, 21f, paint)
                    }
                    "calendar" -> {
                        canvas.drawRoundRect(RectF(3f, 5f, 21f, 21f), 2.5f, 2.5f, paint)
                        canvas.drawLine(3f, 10f, 21f, 10f, paint)
                        canvas.drawLine(8f, 2.5f, 8f, 6.5f, paint)
                        canvas.drawLine(16f, 2.5f, 16f, 6.5f, paint)
                    }
                    "search" -> {
                        canvas.drawCircle(10.5f, 10.5f, 6.5f, paint)
                        canvas.drawLine(15.5f, 15.5f, 20.5f, 20.5f, paint)
                    }
                    "close" -> {
                        canvas.drawLine(6f, 6f, 18f, 18f, paint)
                        canvas.drawLine(18f, 6f, 6f, 18f, paint)
                    }
                    "chevron_down" -> {
                        val p = Path().apply {
                            moveTo(6f, 9f)
                            lineTo(12f, 15f)
                            lineTo(18f, 9f)
                        }
                        canvas.drawPath(p, paint)
                    }
                    "chevron_right" -> {
                        val p = Path().apply {
                            moveTo(9f, 6f)
                            lineTo(15f, 12f)
                            lineTo(9f, 18f)
                        }
                        canvas.drawPath(p, paint)
                    }
                    "chevron_left" -> {
                        val p = Path().apply {
                            moveTo(15f, 6f)
                            lineTo(9f, 12f)
                            lineTo(15f, 18f)
                        }
                        canvas.drawPath(p, paint)
                    }
                    "link" -> {
                        canvas.drawRoundRect(RectF(2.5f, 8.5f, 11.5f, 15.5f), 3.5f, 3.5f, paint)
                        canvas.drawRoundRect(RectF(12.5f, 8.5f, 21.5f, 15.5f), 3.5f, 3.5f, paint)
                        canvas.drawLine(8.5f, 12f, 15.5f, 12f, paint)
                    }
                    "chat" -> {
                        val p = Path().apply {
                            moveTo(4f, 5f)
                            lineTo(20f, 5f)
                            lineTo(20f, 16f)
                            lineTo(10f, 16f)
                            lineTo(5f, 20f)
                            lineTo(5f, 16f)
                            lineTo(4f, 16f)
                            close()
                        }
                        canvas.drawPath(p, paint)
                    }
                    "note" -> {
                        canvas.drawRoundRect(RectF(4f, 3f, 20f, 21f), 2.2f, 2.2f, paint)
                        canvas.drawLine(8f, 8f, 16f, 8f, paint)
                        canvas.drawLine(8f, 12f, 16f, 12f, paint)
                        canvas.drawLine(8f, 16f, 13f, 16f, paint)
                    }
                    "info" -> {
                        canvas.drawCircle(12f, 12f, 9f, paint)
                        canvas.drawCircle(12f, 7.8f, 1.1f, fillPaint)
                        canvas.drawLine(12f, 11f, 12f, 16.5f, paint)
                    }
                    "qr" -> {
                        canvas.drawRect(3.5f, 3.5f, 10f, 10f, paint)
                        canvas.drawRect(14f, 3.5f, 20.5f, 10f, paint)
                        canvas.drawRect(3.5f, 14f, 10f, 20.5f, paint)
                        canvas.drawRect(14f, 14f, 17f, 17f, fillPaint)
                        canvas.drawRect(18f, 18f, 20.8f, 20.8f, fillPaint)
                        canvas.drawRect(5.8f, 5.8f, 7.7f, 7.7f, fillPaint)
                        canvas.drawRect(16.3f, 5.8f, 18.2f, 7.7f, fillPaint)
                        canvas.drawRect(5.8f, 16.3f, 7.7f, 18.2f, fillPaint)
                    }
                    "edit" -> {
                        val p = Path().apply {
                            moveTo(4f, 20f)
                            lineTo(8f, 19f)
                            lineTo(19f, 8f)
                            lineTo(16f, 5f)
                            lineTo(5f, 16f)
                            close()
                        }
                        canvas.drawPath(p, paint)
                    }
                    "refresh" -> {
                        canvas.drawArc(RectF(4.5f, 4.5f, 19.5f, 19.5f), -60f, 285f, false, paint)
                        val p = Path().apply {
                            moveTo(15.5f, 3.5f)
                            lineTo(18f, 7.5f)
                            lineTo(13.5f, 8.2f)
                        }
                        canvas.drawPath(p, paint)
                    }
                    "external" -> {
                        val p = Path().apply {
                            moveTo(11f, 5f)
                            lineTo(5f, 5f)
                            lineTo(5f, 19f)
                            lineTo(19f, 19f)
                            lineTo(19f, 13f)
                        }
                        canvas.drawPath(p, paint)
                        canvas.drawLine(11f, 13f, 20f, 4f, paint)
                        canvas.drawLine(15f, 4f, 20f, 4f, paint)
                        canvas.drawLine(20f, 4f, 20f, 9f, paint)
                    }
                    "copy" -> {
                        canvas.drawRoundRect(RectF(8f, 8f, 19f, 19f), 2f, 2f, paint)
                        val p = Path().apply {
                            moveTo(15f, 8f)
                            lineTo(15f, 5f)
                            lineTo(5f, 5f)
                            lineTo(5f, 15f)
                            lineTo(8f, 15f)
                        }
                        canvas.drawPath(p, paint)
                    }
                    "check" -> {
                        val p = Path().apply {
                            moveTo(5f, 12.5f)
                            lineTo(10f, 17.5f)
                            lineTo(19.5f, 7f)
                        }
                        canvas.drawPath(p, paint)
                    }
                    "report" -> {
                        canvas.drawRoundRect(RectF(4f, 3f, 20f, 21f), 2f, 2f, paint)
                        canvas.drawLine(8f, 17f, 8f, 13f, paint)
                        canvas.drawLine(12f, 17f, 12f, 9f, paint)
                        canvas.drawLine(16f, 17f, 16f, 11f, paint)
                    }
                    "bell" -> {
                        val p = Path().apply {
                            moveTo(6f, 17f)
                            lineTo(18f, 17f)
                            lineTo(16.5f, 14.5f)
                            lineTo(16.5f, 10f)
                            quadTo(16.5f, 5f, 12f, 5f)
                            quadTo(7.5f, 5f, 7.5f, 10f)
                            lineTo(7.5f, 14.5f)
                            close()
                        }
                        canvas.drawPath(p, paint)
                        canvas.drawLine(10.5f, 20f, 13.5f, 20f, paint)
                    }
                    "pacs" -> {
                        canvas.drawRoundRect(RectF(3f, 4f, 21f, 17f), 2f, 2f, paint)
                        canvas.drawLine(9f, 20.5f, 15f, 20.5f, paint)
                        canvas.drawLine(12f, 17f, 12f, 20.5f, paint)
                        canvas.drawCircle(12f, 10.5f, 3.2f, paint)
                    }
                }
                canvas.restore()
            }
        }
    }

    private fun createBottomSheet(title: String, subtitle: String? = null): Pair<BottomSheetDialog, LinearLayout> {
        val dialog = BottomSheetDialog(this)
        val density = resources.displayMetrics.density

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                val r = 18f * density
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                setColor(Color.parseColor(Palette.SURFACE))
            }
            setPadding(dp(16), dp(10), dp(16), dp(18))
        }

        val handle = View(this).apply {
            background = roundedBg("#3B4452", 3f)
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(12)
            }
        }
        container.addView(handle)

        val titleTv = TextView(this).apply {
            text = title
            setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = if (subtitle.isNullOrBlank()) dp(12) else dp(3) }
        }
        container.addView(titleTv)

        if (!subtitle.isNullOrBlank()) {
            val subTv = TextView(this).apply {
                text = subtitle
                setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
                textSize = 12f
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(12) }
            }
            container.addView(subTv)
        }

        dialog.setContentView(container)
        dialog.setOnShowListener {
            val sheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            sheet?.setBackgroundColor(Color.TRANSPARENT)
        }
        return dialog to container
    }

    private fun makeSheetOptionRow(
        title: String,
        subtitle: String? = null,
        selected: Boolean = false,
        iconKind: String? = null,
        iconColor: String = Palette.TEXT_SECONDARY,
        trailingText: String? = null,
        trailingBg: String = Palette.SURFACE_ELEV,
        trailingColor: String = Palette.TEXT_SECONDARY,
        onClick: () -> Unit
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            background = makeRipple(
                if (selected) Palette.BLUE_SOFT_BG else Palette.SURFACE_ALT,
                if (selected) Palette.BLUE_SOFT_BORDER else Palette.BORDER,
                10f,
                1
            )
            setPadding(dp(12), dp(11), dp(12), dp(11))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(7) }
            setOnClickListener { onClick() }
        }

        if (iconKind != null) {
            val iv = ImageView(this).apply {
                setImageDrawable(makeIcon(iconKind, if (selected) Palette.BLUE_TEXT else iconColor, 18))
                layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(10) }
            }
            row.addView(iv)
        }

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val titleTv = TextView(this).apply {
            text = title
            setTextColor(Color.parseColor(if (selected) Palette.BLUE_TEXT else Palette.TEXT_PRIMARY))
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
        }
        textCol.addView(titleTv)

        if (!subtitle.isNullOrBlank()) {
            val subTv = TextView(this).apply {
                text = subtitle
                setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
                textSize = 11.5f
                setPadding(0, dp(2), 0, 0)
            }
            textCol.addView(subTv)
        }
        row.addView(textCol)

        if (!trailingText.isNullOrBlank()) {
            val pill = TextView(this).apply {
                text = trailingText
                setTextColor(Color.parseColor(trailingColor))
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                background = roundedBg(trailingBg, 12f)
                setPadding(dp(9), dp(3), dp(9), dp(3))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(8) }
            }
            row.addView(pill)
        } else if (selected) {
            val checkIv = ImageView(this).apply {
                setImageDrawable(makeIcon("check", Palette.BLUE_TEXT, 17))
                layoutParams = LinearLayout.LayoutParams(dp(17), dp(17)).apply { marginStart = dp(8) }
            }
            row.addView(checkIv)
        }

        return row
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        val view = currentFocus ?: mainPanel
        imm.hideSoftInputFromWindow(view.windowToken, 0)
    }

    private fun copyToClipboard(label: String, text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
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
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, msg)
            }
            startActivity(Intent.createChooser(fallback, "مشاركة"))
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
        if (prefs.getBoolean("session_expired", false)) {
            prefs.edit().putBoolean("session_expired", false).apply()
        }
        sessionBanner.visibility = View.GONE
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(NotificationHelper.SESSION_NOTIF_ID)
    }

    private fun selectedDateStr(): String {
        return SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH).format(selectedCal.time)
    }

    private fun updateDateUI() {
        val selectedStr = selectedDateStr()
        val todayCal = Calendar.getInstance()
        val todayStr = SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH).format(todayCal.time)
        todayCal.add(Calendar.DAY_OF_YEAR, -1)
        val yesterdayStr = SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH).format(todayCal.time)

        val dayName = when (selectedStr) {
            todayStr -> "اليوم"
            yesterdayStr -> "أمس"
            else -> SimpleDateFormat("EEEE", Locale("ar")).format(selectedCal.time)
        }
        dayLabelText.text = dayName
        dateDigitsText.text = selectedStr
        todayJumpBtn.visibility = if (selectedStr == todayStr) View.GONE else View.VISIBLE
    }

    private fun updateSelectorLabels() {
        statusSelectorLabel.text = when (currentStatus) {
            2 -> "غير مؤكدة"
            1 -> "مؤكدة"
            else -> "الكل"
        }
        modalitySelectorLabel.text = when (currentModality) {
            "CT" -> "CT"
            "MRI" -> "MRI"
            "CR" -> "CR"
            else -> "كل الأجهزة"
        }
    }

    private fun openDatePicker() {
        DatePickerDialog(
            this,
            { _, year, month, day ->
                selectedCal.set(year, month, day)
                updateDateUI()
                loadCases()
            },
            selectedCal.get(Calendar.YEAR),
            selectedCal.get(Calendar.MONTH),
            selectedCal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    // --- قوائم الاختيار الاحترافية (Bottom Sheets) ---
    private fun showStatusPickerSheet() {
        val (dialog, container) = createBottomSheet("تصفية حسب حالة الفحص")
        val options = listOf(
            Triple(2, "جديدة (غير مؤكدة)", "الطلبات التي لم يتم تأكيدها بعد"),
            Triple(1, "مؤكدة", "الحالات التي تم تنفيذها وتأكيدها"),
            Triple(0, "الكل", "عرض المؤكدة وغير المؤكدة معًا")
        )
        for ((code, title, desc) in options) {
            container.addView(
                makeSheetOptionRow(title = title, subtitle = desc, selected = currentStatus == code) {
                    dialog.dismiss()
                    if (currentStatus != code) {
                        currentStatus = code
                        updateSelectorLabels()
                        loadCases()
                    }
                }
            )
        }
        dialog.show()
    }

    private fun showModalityPickerSheet() {
        val (dialog, container) = createBottomSheet("تصفية حسب الجهاز")
        val options = listOf(
            Triple("ALL", "كل الأجهزة", allCases.size),
            Triple("CT", "CT — الأشعة المقطعية", allCases.count { it.modality == "CT" }),
            Triple("MRI", "MRI — الرنين المغناطيسي", allCases.count { it.modality == "MRI" }),
            Triple("CR", "CR — الأشعة العادية", allCases.count { it.modality == "CR" })
        )
        for ((key, title, count) in options) {
            container.addView(
                makeSheetOptionRow(
                    title = title,
                    selected = currentModality == key,
                    trailingText = "$count فحص",
                    trailingBg = if (currentModality == key) Palette.BLUE else Palette.SURFACE_ELEV,
                    trailingColor = if (currentModality == key) "#FFFFFF" else Palette.TEXT_SECONDARY
                ) {
                    dialog.dismiss()
                    currentModality = key
                    updateSelectorLabels()
                    renderCases()
                }
            )
        }
        dialog.show()
    }

    private fun showSettingsSheet() {
        val liveShift = prefs.getBoolean("live_shift_enabled", false)
        val notifEnabled = prefs.getBoolean("notifications_enabled", true)
        val notifyModality = prefs.getString("notify_modality", "ALL") ?: "ALL"
        val internalPacs = prefs.getBoolean("internal_pacs", false)

        val (dialog, container) = createBottomSheet("إعدادات التطبيق والشيفت")

        container.addView(
            makeSheetOptionRow(
                title = "وضع الشيفت المباشر",
                subtitle = "فحص الحالات الجديدة في الخلفية كل دقيقة",
                iconKind = "refresh",
                iconColor = if (liveShift) Palette.GREEN_TEXT else Palette.TEXT_SECONDARY,
                trailingText = if (liveShift) "شغال" else "متوقف",
                trailingBg = if (liveShift) "#12291C" else Palette.SURFACE_ELEV,
                trailingColor = if (liveShift) Palette.GREEN_TEXT else Palette.TEXT_SECONDARY
            ) {
                toggleLiveShift(!liveShift)
                dialog.dismiss()
            }
        )

        container.addView(
            makeSheetOptionRow(
                title = "التنبيهات في الخلفية",
                subtitle = "إيقاف أو تشغيل جميع إشعارات الحالات الجديدة",
                iconKind = "bell",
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
            }
        )

        // اختيار نوع التنبيهات بصف أزرار سريع
        val modHeader = TextView(this).apply {
            text = "الأجهزة المفعّل لها التنبيه:"
            setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
            textSize = 12f
            setPadding(dp(2), dp(6), dp(2), dp(6))
        }
        container.addView(modHeader)

        val modRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        listOf("ALL" to "الكل", "CT" to "CT", "MRI" to "MRI", "CR" to "CR").forEachIndexed { idx, (key, lbl) ->
            val active = notifyModality == key
            val chip = makeChip(
                text = lbl,
                bgHex = if (active) Palette.BLUE else Palette.SURFACE_ALT,
                strokeHex = if (active) Palette.BLUE else Palette.BORDER,
                textHex = if (active) "#FFFFFF" else Palette.TEXT_SECONDARY,
                textSizeSp = 12f,
                padHDp = 4,
                padVDp = 8,
                radiusDp = 8f
            ).root.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < 3) marginEnd = dp(6)
                }
                setOnClickListener {
                    prefs.edit().putString("notify_modality", key).apply()
                    updateLiveStatusHeader()
                    Toast.makeText(this@MainActivity, "تنبيهات: $lbl", Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                }
            }
            modRow.addView(chip)
        }
        container.addView(modRow)

        container.addView(
            makeSheetOptionRow(
                title = "طريقة فتح PACS",
                subtitle = "اختيار فتح العارض خارجيًا أو داخل التطبيق",
                iconKind = "pacs",
                iconColor = Palette.BLUE_TEXT,
                trailingText = if (internalPacs) "داخل التطبيق" else "Chrome",
                trailingBg = Palette.SURFACE_ELEV,
                trailingColor = Palette.TEXT_PRIMARY
            ) {
                val newVal = !internalPacs
                prefs.edit().putBoolean("internal_pacs", newVal).apply()
                Toast.makeText(
                    this,
                    if (newVal) "سيتم فتح PACS داخل التطبيق" else "سيتم فتح PACS في المتصفح",
                    Toast.LENGTH_SHORT
                ).show()
                dialog.dismiss()
            }
        )

        container.addView(
            makeSheetOptionRow(
                title = "تقرير الشيفت",
                subtitle = "إحصائية مفصلة بالصبغة والأمبولات (نسخ / واتساب)",
                iconKind = "report",
                iconColor = Palette.TEAL_TEXT,
                trailingText = "عرض",
                trailingBg = Palette.TEAL_SOFT_BG,
                trailingColor = Palette.TEAL_TEXT
            ) {
                dialog.dismiss()
                showShiftReportSheet()
            }
        )

        dialog.show()
    }

    private fun toggleLiveShift(enable: Boolean) {
        prefs.edit().putBoolean("live_shift_enabled", enable).apply()
        val intent = Intent(this, ShiftMonitorService::class.java)
        if (enable) {
            ContextCompat.startForegroundService(this, intent)
            Toast.makeText(this, "تم تشغيل وضع الشيفت المباشر (فحص كل دقيقة)", Toast.LENGTH_SHORT).show()
        } else {
            stopService(intent)
            Toast.makeText(this, "تم إيقاف وضع الشيفت المباشر", Toast.LENGTH_SHORT).show()
        }
        updateLiveStatusHeader()
    }

    // --- إدارة الدبوس / قائمة المتابعة المحلية ---
    private fun getPinnedMap(): MutableMap<String, String> {
        val raw = prefs.getString("pinned_patients_json", "{}").orEmpty()
        val result = mutableMapOf<String, String>()
        try {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                result[k] = obj.optString(k, "")
            }
        } catch (_: Exception) {
        }
        return result
    }

    private fun savePinnedMap(map: Map<String, String>) {
        val obj = JSONObject()
        for ((k, v) in map) obj.put(k, v)
        prefs.edit().putString("pinned_patients_json", obj.toString()).apply()
    }

    private fun showPinSheet(patientId: String, patientName: String) {
        val pinned = getPinnedMap()
        val currentReason = pinned[patientId]
        val (dialog, container) = createBottomSheet("متابعة المريض", "$patientName • كود $patientId")

        val presets = listOf(
            "منتظر وظائف كلى",
            "صايم",
            "جاري التحضير",
            "فيلم مؤجل",
            "انتظار دكتور / موافقة"
        )

        for (reason in presets) {
            container.addView(
                makeSheetOptionRow(
                    title = reason,
                    selected = currentReason == reason,
                    iconKind = "pin",
                    iconColor = Palette.AMBER_TEXT
                ) {
                    pinned[patientId] = reason
                    savePinnedMap(pinned)
                    Toast.makeText(this, "تم التثبيت: $reason", Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                    renderCases()
                }
            )
        }

        container.addView(
            makeSheetOptionRow(
                title = "سبب آخر (كتابة يدوية)",
                iconKind = "edit",
                iconColor = Palette.BLUE_TEXT
            ) {
                dialog.dismiss()
                val input = EditText(this).apply {
                    hint = "اكتب سبب المتابعة..."
                    setHintTextColor(Color.parseColor(Palette.TEXT_MUTED))
                    setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
                    setText(currentReason.orEmpty())
                    background = roundedBg(Palette.SURFACE_ALT, 8f, Palette.BORDER, 1)
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                }
                val wrap = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(18), dp(10), dp(18), dp(6))
                    addView(input)
                }
                val ad = AlertDialog.Builder(this)
                    .setTitle("سبب المتابعة")
                    .setView(wrap)
                    .setPositiveButton("حفظ") { _, _ ->
                        val reason = input.text.toString().trim().ifBlank { "متابعة" }
                        pinned[patientId] = reason
                        savePinnedMap(pinned)
                        renderCases()
                    }
                    .setNegativeButton("إلغاء", null)
                    .create()
                ad.window?.setBackgroundDrawable(roundedBg(Palette.SURFACE, 14f, Palette.BORDER, 1))
                ad.show()
            }
        )

        if (currentReason != null) {
            container.addView(
                makeSheetOptionRow(
                    title = "إزالة التثبيت",
                    iconKind = "close",
                    iconColor = Palette.RED_TEXT,
                    trailingText = "إلغاء",
                    trailingBg = Palette.RED_SOFT_BG,
                    trailingColor = Palette.RED_TEXT
                ) {
                    pinned.remove(patientId)
                    savePinnedMap(pinned)
                    Toast.makeText(this, "تمت إزالة التثبيت", Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                    renderCases()
                }
            )
        }

        dialog.show()
    }

    // --- نافذة باقي التفاصيل (بدون الشكوى لأن لها زرار مستقل) ---
    private fun showDetailsSheet(c: RadiationCase, details: CaseDetails) {
        val (dialog, container) = createBottomSheet("تفاصيل الفحص", "${c.patientName} • كود ${c.patientId}")

        val examCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(Palette.SURFACE_ALT, 10f, Palette.BORDER, 1)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        examCard.addView(makeBadgeStrip(c))
        examCard.addView(TextView(this).apply {
            text = c.examName
            setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(5), 0, 0)
        })
        container.addView(examCard)

        val infoRows = listOfNotNull(
            details.age?.takeIf { it.isNotBlank() }?.let { "السن" to it },
            details.referringDoctor?.takeIf { it.isNotBlank() }?.let { "الطبيب المحول" to it },
            details.requestTime?.takeIf { it.isNotBlank() }?.let { "وقت الطلب" to it }
        )

        val copyLines = mutableListOf(
            "المريض: ${c.patientName}",
            "كود المريض: ${c.patientId}",
            "الفحص: ${c.examName}"
        )

        if (infoRows.isNotEmpty()) {
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBg(Palette.SURFACE_ALT, 10f, Palette.BORDER, 1)
                setPadding(dp(12), dp(4), dp(12), dp(4))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
            }

            infoRows.forEachIndexed { idx, (label, value) ->
                copyLines.add("$label: $value")
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(9), 0, dp(9))
                }
                row.addView(TextView(this).apply {
                    text = label
                    setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
                    textSize = 12.5f
                    layoutParams = LinearLayout.LayoutParams(dp(96), ViewGroup.LayoutParams.WRAP_CONTENT)
                })
                row.addView(TextView(this).apply {
                    text = value
                    setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
                    textSize = 13f
                    typeface = Typeface.DEFAULT_BOLD
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                box.addView(row)
                if (idx < infoRows.lastIndex) {
                    box.addView(View(this).apply {
                        setBackgroundColor(Color.parseColor(Palette.DIVIDER))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
                    })
                }
            }
            container.addView(box)
        }

        if (details.consumables.isNotEmpty()) {
            container.addView(TextView(this).apply {
                text = "المستهلكات المسجلة (المخزن)"
                setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(2), 0, dp(2), dp(6))
            })

            copyLines.add("المستهلكات:")
            val consBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBg(Palette.SURFACE_ALT, 10f, Palette.BORDER, 1)
                setPadding(dp(12), dp(8), dp(12), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(12) }
            }
            details.consumables.forEachIndexed { idx, item ->
                copyLines.add("• $item")
                consBox.addView(TextView(this).apply {
                    text = "• $item"
                    setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
                    textSize = 12.5f
                    setPadding(0, dp(3), 0, if (idx < details.consumables.lastIndex) dp(5) else dp(3))
                })
            }
            container.addView(consBox)
        }

        if (infoRows.isEmpty() && details.consumables.isEmpty()) {
            container.addView(TextView(this).apply {
                text = "لا توجد بيانات إضافية أو مستهلكات مسجلة لهذه الحالة."
                setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
                textSize = 13f
                gravity = Gravity.CENTER
                background = roundedBg(Palette.SURFACE_ALT, 10f, Palette.BORDER, 1)
                setPadding(dp(12), dp(18), dp(12), dp(18))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(12) }
            })
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val copyChip = makeChip(
            text = "نسخ التفاصيل",
            bgHex = Palette.BLUE,
            strokeHex = null,
            textHex = "#FFFFFF",
            iconKind = "copy",
            iconSizeDp = 13,
            textSizeSp = 12f,
            padHDp = 6,
            padVDp = 10,
            radiusDp = 9f
        ).root.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f).apply { marginEnd = dp(6) }
            setOnClickListener {
                copyToClipboard("CaseDetails", copyLines.joinToString("\n"))
                Toast.makeText(this@MainActivity, "تم نسخ التفاصيل", Toast.LENGTH_SHORT).show()
            }
        }

        val refreshChip = makeChip(
            text = "تحديث",
            bgHex = Palette.SURFACE_ALT,
            strokeHex = Palette.BORDER,
            textHex = Palette.TEXT_PRIMARY,
            iconKind = "refresh",
            iconSizeDp = 13,
            textSizeSp = 12f,
            padHDp = 6,
            padVDp = 10,
            radiusDp = 9f
        ).root.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
            setOnClickListener {
                dialog.dismiss()
                uiScope.launch {
                    try {
                        val fresh = repo.fetchCaseDetails(c.orderId, c.editUrl, forceRefresh = true)
                        showDetailsSheet(c, fresh)
                    } catch (_: SessionExpiredException) {
                        markSessionExpired()
                    } catch (e: Exception) {
                        Toast.makeText(this@MainActivity, "خطأ: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        val closeChip = makeChip(
            text = "إغلاق",
            bgHex = Palette.SURFACE_ELEV,
            strokeHex = Palette.BORDER,
            textHex = Palette.TEXT_SECONDARY,
            textSizeSp = 12f,
            padHDp = 6,
            padVDp = 10,
            radiusDp = 9f
        ).root.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f)
            setOnClickListener { dialog.dismiss() }
        }

        btnRow.addView(copyChip)
        btnRow.addView(refreshChip)
        btnRow.addView(closeChip)
        container.addView(btnRow)

        dialog.show()
    }

    // --- تقرير الشيفت المطوّر (كروت واضحة + نص RTL نظيف للواتساب) ---
    private fun showShiftReportSheet() {
        val totalExams = allCases.size
        val uniquePatients = allCases.map { it.patientId }.distinct().size

        val ampoules = allCases.filter { it.isContrastAmpoule }
        val ctAmpoules = ampoules.count { it.modality == "CT" }
        val mriAmpoules = ampoules.count { it.modality == "MRI" }
        val otherAmpoules = ampoules.size - ctAmpoules - mriAmpoules

        val ctAll = allCases.filter { it.modality == "CT" }
        val ctScans = ctAll.filter { !it.isContrastAmpoule }
        val ctContrastPatients = ctAll.filter { it.isContrast }.map { it.patientId }.toSet()
        val ctContrast = ctScans.count { it.isContrast || ctContrastPatients.contains(it.patientId) }
        val ctPlain = ctScans.size - ctContrast

        val mriAll = allCases.filter { it.modality == "MRI" }
        val mriScans = mriAll.filter { !it.isContrastAmpoule }
        val mriContrastPatients = mriAll.filter { it.isContrast }.map { it.patientId }.toSet()
        val mriContrast = mriScans.count { it.isContrast || mriContrastPatients.contains(it.patientId) }
        val mriPlain = mriScans.size - mriContrast

        val crCount = allCases.count { it.modality == "CR" && !it.isContrastAmpoule }
        val otherCount = allCases.count { it.modality == "OTHER" && !it.isContrastAmpoule }
        val statusLabel = when (currentStatus) {
            2 -> "غير مؤكدة"
            1 -> "مؤكدة"
            else -> "الكل"
        }

        // نص عربي صافي بعلامة RTL عشان ما يترحّلش في واتساب
        val reportText = buildString {
            val rlm = "\u200F"
            appendLine("${rlm}تقرير حالات الأشعة — ${selectedDateStr()}")
            appendLine("${rlm}الحالة: $statusLabel")
            appendLine("────────────────")
            appendLine("${rlm}إجمالي الفحوصات: $totalExams")
            appendLine("${rlm}عدد المرضى: $uniquePatients")
            appendLine("────────────────")
            appendLine("${rlm}الأشعة المقطعية: ${ctScans.size} (بصبغة: $ctContrast | بدون: $ctPlain)")
            if (ctAmpoules > 0) appendLine("${rlm}إجمالي المقطعية بالأمبولات: ${ctAll.size}")
            appendLine("${rlm}الرنين المغناطيسي: ${mriScans.size} (بصبغة: $mriContrast | بدون: $mriPlain)")
            if (mriAmpoules > 0) appendLine("${rlm}إجمالي الرنين بالأمبولات: ${mriAll.size}")
            appendLine("${rlm}الأشعة العادية: $crCount")
            if (otherCount > 0) appendLine("${rlm}أخرى: $otherCount")
            append("${rlm}أمبولات صبغة منفصلة: ${ampoules.size} (رنين: $mriAmpoules | مقطعية: $ctAmpoules")
            if (otherAmpoules > 0) append(" | أخرى: $otherAmpoules")
            append(")")
        }.trim()

        val (dialog, container) = createBottomSheet("تقرير الشيفت", "${selectedDateStr()} • الحالة: $statusLabel")

        // صف إجمالي سريع
        val topGrid = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        fun addKpi(label: String, value: String, colorHex: String, isLast: Boolean = false) {
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = roundedBg(Palette.SURFACE_ALT, 10f, Palette.BORDER, 1)
                setPadding(dp(8), dp(10), dp(8), dp(10))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (!isLast) marginEnd = dp(6)
                }
            }
            box.addView(TextView(this).apply {
                text = value
                setTextColor(Color.parseColor(colorHex))
                textSize = 20f
                typeface = Typeface.DEFAULT_BOLD
            })
            box.addView(TextView(this).apply {
                text = label
                setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
                textSize = 11f
            })
            topGrid.addView(box)
        }
        addKpi("إجمالي الفحوصات", "$totalExams", Palette.TEXT_PRIMARY)
        addKpi("عدد المرضى", "$uniquePatients", Palette.BLUE_TEXT)
        addKpi("أمبولات صبغة", "${ampoules.size}", Palette.AMBER_TEXT, isLast = true)
        container.addView(topGrid)

        // تفاصيل الأجهزة
        val detailsBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(Palette.SURFACE_ALT, 10f, Palette.BORDER, 1)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        fun addReportRow(title: String, value: String, colorHex: String, showDivider: Boolean = true) {
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, dp(8))
            }
            r.addView(TextView(this).apply {
                text = title
                setTextColor(Color.parseColor(colorHex))
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            r.addView(TextView(this).apply {
                text = value
                setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
                textSize = 12.5f
            })
            detailsBox.addView(r)
            if (showDivider) {
                detailsBox.addView(View(this).apply {
                    setBackgroundColor(Color.parseColor(Palette.DIVIDER))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
                })
            }
        }
        addReportRow("الأشعة المقطعية", "${ctScans.size}  (صبغة $ctContrast • بدون $ctPlain)", Palette.BLUE_TEXT)
        val mriSummary = "${mriScans.size}  (صبغة $mriContrast • بدون $mriPlain)" + if (mriAmpoules > 0) " [+$mriAmpoules أمبول]" else ""
        addReportRow("الرنين المغناطيسي", mriSummary, Palette.PURPLE_TEXT)
        addReportRow("الأشعة العادية", "$crCount فحص", Palette.GREEN_TEXT, showDivider = otherCount > 0)
        if (otherCount > 0) addReportRow("فحوصات أخرى", "$otherCount فحص", Palette.TEXT_SECONDARY, showDivider = false)
        container.addView(detailsBox)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        btnRow.addView(
            makeChip("إرسال واتساب", Palette.TEAL, null, "#FFFFFF", "chat", 13, 12f, 6, 10, 9f).root.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f).apply { marginEnd = dp(6) }
                setOnClickListener {
                    dialog.dismiss()
                    sendViaWhatsApp(reportText)
                }
            }
        )
        btnRow.addView(
            makeChip("نسخ", Palette.SURFACE_ALT, Palette.BORDER, Palette.TEXT_PRIMARY, "copy", 13, 12f, 6, 10, 9f).root.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f).apply { marginEnd = dp(6) }
                setOnClickListener {
                    copyToClipboard("ShiftReport", reportText)
                    Toast.makeText(this@MainActivity, "تم نسخ تقرير الشيفت", Toast.LENGTH_SHORT).show()
                }
            }
        )
        btnRow.addView(
            makeChip("إغلاق", Palette.SURFACE_ELEV, Palette.BORDER, Palette.TEXT_SECONDARY, null, 13, 12f, 6, 10, 9f).root.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f)
                setOnClickListener { dialog.dismiss() }
            }
        )
        container.addView(btnRow)

        dialog.show()
    }

    // --- نافذة QR الاحترافية ---
    private fun showQrDialog(c: RadiationCase, link: String) {
        try {
            val size = 650
            val matrix = QRCodeWriter().encode(link, BarcodeFormat.QR_CODE, size, size)
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
            for (x in 0 until size) {
                for (y in 0 until size) {
                    bmp.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
                }
            }

            val root = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                gravity = Gravity.CENTER_HORIZONTAL
                background = roundedBg(Palette.SURFACE, 16f, Palette.BORDER, 1)
                setPadding(dp(18), dp(18), dp(18), dp(14))
            }

            root.addView(TextView(this).apply {
                text = c.patientName
                setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            })
            root.addView(TextView(this).apply {
                text = "كود ${c.patientId} • ${c.examName}"
                setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
                textSize = 12f
                gravity = Gravity.CENTER
                setPadding(0, dp(3), 0, dp(12))
            })

            val qrFrame = FrameLayout(this).apply {
                background = roundedBg("#FFFFFF", 12f)
                setPadding(dp(10), dp(10), dp(10), dp(10))
                addView(ImageView(this@MainActivity).apply {
                    setImageBitmap(bmp)
                    layoutParams = FrameLayout.LayoutParams(dp(230), dp(230))
                })
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(14) }
            }
            root.addView(qrFrame)

            val dialog = AlertDialog.Builder(this).setView(root).create()
            dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

            val btnRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            btnRow.addView(
                makeChip("نسخ الرابط", Palette.GREEN, null, "#FFFFFF", "copy", 13, 12f, 6, 9, 8f).root.apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.1f).apply { marginEnd = dp(6) }
                    setOnClickListener {
                        copyToClipboard("ShareLink", link)
                        Toast.makeText(this@MainActivity, "تم نسخ رابط الأشعة", Toast.LENGTH_SHORT).show()
                    }
                }
            )
            btnRow.addView(
                makeChip("إغلاق", Palette.SURFACE_ALT, Palette.BORDER, Palette.TEXT_PRIMARY, null, 13, 12f, 6, 9, 8f).root.apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f)
                    setOnClickListener { dialog.dismiss() }
                }
            )
            root.addView(btnRow)
            dialog.show()
        } catch (e: Exception) {
            Toast.makeText(this, "خطأ في إنشاء QR: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    // --- WebView / الجلسة / المزامنة ---
    private fun saveCookieAndOpenCases(cookies: String) {
        CookieManager.getInstance().flush()
        prefs.edit()
            .putString("session_cookie", cookies)
            .putBoolean("session_expired", false)
            .apply()
        clearSessionExpired()
        webContainer.visibility = View.GONE
        mainPanel.visibility = View.VISIBLE
        scheduleBackgroundSync()
        loadCases()
    }

    private fun showLoginWebView() {
        isExternalWebMode = false
        currentWebUrl = "https://omega.alnafis.com"
        webPrimaryBtnLabel.text = "تم الدخول"
        webPrimaryBtn.background = makeRipple(Palette.GREEN, null, 8f, 0)
        webTitleText.text = "تسجيل دخول النفيس"
        webExternalBtn.visibility = View.GONE
        mainPanel.visibility = View.GONE
        webContainer.visibility = View.VISIBLE
        webView.loadUrl(currentWebUrl)
    }

    private fun openInternalWeb(url: String, title: String) {
        isExternalWebMode = true
        currentWebUrl = url
        webPrimaryBtnLabel.text = "عودة"
        webPrimaryBtn.background = makeRipple(Palette.SURFACE_ELEV, Palette.BORDER, 8f, 1)
        webTitleText.text = title
        webExternalBtn.visibility = View.VISIBLE
        mainPanel.visibility = View.GONE
        webContainer.visibility = View.VISIBLE
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
        webView.loadUrl("about:blank")
        webView.post { webView.loadUrl(url) }
    }

    private fun openPacsUrl(url: String, title: String) {
        val internalPacs = prefs.getBoolean("internal_pacs", false)
        if (internalPacs) {
            openInternalWeb(url, title)
        } else {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    private fun scheduleBackgroundSync() {
        val workRequest = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()

        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "nafis_sync_work",
            ExistingPeriodicWorkPolicy.KEEP,
            workRequest
        )
    }

    private fun loadCases(silent: Boolean = false) {
        loadJob?.cancel()
        if (!silent) swipeRefresh.isRefreshing = true
        loadJob = uiScope.launch {
            try {
                val dateStr = selectedDateStr()
                allCases = repo.fetchCases(status = currentStatus, dateStr = dateStr)
                clearSessionExpired()
                if (currentStatus == 2 && dateStr == repo.todayDateStr()) {
                    val seenIds = allCases.map { it.orderId }.toSet()
                    if (!prefs.getBoolean("initialized", false) && seenIds.isNotEmpty()) {
                        prefs.edit()
                            .putStringSet("seen_order_ids", seenIds)
                            .putBoolean("initialized", true)
                            .apply()
                    }
                }
                renderCases()
            } catch (_: SessionExpiredException) {
                if (!silent) markSessionExpired()
                else {
                    prefs.edit().putBoolean("session_expired", true).apply()
                    sessionBanner.visibility = View.VISIBLE
                }
            } catch (e: Exception) {
                if (!silent && e !is CancellationException) {
                    Toast.makeText(this@MainActivity, "خطأ في التحديث: ${e.message}", Toast.LENGTH_LONG).show()
                }
            } finally {
                swipeRefresh.isRefreshing = false
            }
        }
    }

    // --- شارة الجهاز والتاجات (خارج النص العربي لتفادي عكس الحروف) ---
    private fun makeBadgeStrip(c: RadiationCase): LinearLayout {
        val strip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val (modBg, modText) = when (c.modality) {
            "CT" -> Palette.BLUE_SOFT_BG to Palette.BLUE_TEXT
            "MRI" -> Palette.PURPLE_SOFT_BG to Palette.PURPLE_TEXT
            "CR" -> "#12291C" to Palette.GREEN_TEXT
            else -> Palette.SURFACE_ELEV to Palette.TEXT_SECONDARY
        }

        fun addBadge(txt: String, bgHex: String, txtHex: String, ltr: Boolean = false) {
            strip.addView(TextView(this).apply {
                text = txt
                setTextColor(Color.parseColor(txtHex))
                textSize = 10.5f
                typeface = Typeface.DEFAULT_BOLD
                if (ltr) layoutDirection = View.LAYOUT_DIRECTION_LTR
                background = roundedBg(bgHex, 6f)
                setPadding(dp(7), dp(2), dp(7), dp(2))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(5) }
            })
        }

        addBadge(c.modality, modBg, modText, ltr = true)
        if (c.isContrast) addBadge("صبغة", Palette.AMBER_SOFT_BG, Palette.AMBER_TEXT)
        if (c.is3D) addBadge("3D", Palette.PURPLE_SOFT_BG, Palette.PURPLE_TEXT, ltr = true)
        if (c.isEmergency) addBadge("طوارئ", Palette.RED_SOFT_BG, Palette.RED_TEXT)

        return strip
    }

    // --- رسم بطاقات الحالات ---
    private fun renderCases() {
        casesContainer.removeAllViews()
        updateStatsChips()

        val pinnedMap = getPinnedMap()

        val filtered = allCases.filter { c ->
            val modMatch = (currentModality == "ALL" || c.modality == currentModality)
            val searchMatch = searchQuery.isBlank() ||
                    c.patientName.contains(searchQuery, ignoreCase = true) ||
                    c.patientId.contains(searchQuery, ignoreCase = true) ||
                    c.examName.contains(searchQuery, ignoreCase = true)
            modMatch && searchMatch
        }

        if (filtered.isEmpty()) {
            val emptyCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = roundedBg(Palette.SURFACE, 12f, Palette.BORDER, 1)
                setPadding(dp(20), dp(36), dp(20), dp(32))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(8) }
            }
            emptyCard.addView(ImageView(this).apply {
                setImageDrawable(makeIcon("search", Palette.TEXT_MUTED, 30))
                layoutParams = LinearLayout.LayoutParams(dp(30), dp(30)).apply { bottomMargin = dp(10) }
            })
            emptyCard.addView(TextView(this).apply {
                text = "لا توجد حالات مطابقة للبحث أو التصفية"
                setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            })
            emptyCard.addView(TextView(this).apply {
                text = "جرّب تغيير التاريخ أو الحالة أو اسحب للأسفل للتحديث"
                setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
                textSize = 12f
                gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, dp(14))
            })
            if (searchQuery.isNotEmpty() || currentModality != "ALL") {
                emptyCard.addView(
                    makeChip("مسح التصفية", Palette.BLUE_SOFT_BG, Palette.BLUE_SOFT_BORDER, Palette.BLUE_TEXT, "close", 12, 12f, 14, 8, 8f).root.apply {
                        setOnClickListener {
                            currentModality = "ALL"
                            searchBox.setText("")
                            updateSelectorLabels()
                            renderCases()
                        }
                    }
                )
            }
            casesContainer.addView(emptyCard)
            return
        }

        val groupedEntries = filtered.groupBy { it.patientId }
            .entries
            .sortedByDescending { pinnedMap.containsKey(it.key) }

        for ((patientId, patientCases) in groupedEntries) {
            val first = patientCases.first()
            val pinReason = pinnedMap[patientId]
            val isPinned = pinReason != null
            val hasContrast = patientCases.any { it.isContrast }
            val hasEmergency = patientCases.any { it.isEmergency }

            val cardBg = when {
                hasEmergency -> Palette.RED_SOFT_BG
                hasContrast -> Palette.AMBER_SOFT_BG
                isPinned -> Palette.PIN_BG
                else -> Palette.SURFACE
            }
            val cardBorder = when {
                hasEmergency -> Palette.RED_SOFT_BORDER
                hasContrast -> Palette.AMBER_SOFT_BORDER
                isPinned -> Palette.PIN_BORDER
                else -> Palette.BORDER
            }
            val accentStripe = when {
                hasEmergency -> Palette.RED
                hasContrast -> Palette.AMBER
                isPinned -> Palette.PIN_BORDER
                else -> Palette.BLUE
            }

            // حاوية الكارت مع شريط جانبي ملوّن
            val cardOuter = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                background = roundedBg(cardBg, 12f, cardBorder, 1)
                clipToOutline = true
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
            }

            val stripe = View(this).apply {
                setBackgroundColor(Color.parseColor(accentStripe))
                layoutParams = LinearLayout.LayoutParams(dp(4), ViewGroup.LayoutParams.MATCH_PARENT)
            }
            cardOuter.addView(stripe)

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(11), dp(12), dp(11))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            cardOuter.addView(card)

            // --- رأس الكارت ---
            val header = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val nameCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(8)
                }
            }

            nameCol.addView(TextView(this).apply {
                text = first.patientName
                setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
                textSize = 14.5f
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            })

            val metaRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(4) }
            }

            metaRow.addView(TextView(this).apply {
                text = "كود $patientId"
                setTextColor(Color.parseColor(Palette.BLUE_TEXT))
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                background = roundedBg(Palette.BLUE_SOFT_BG, 6f)
                setPadding(dp(7), dp(2), dp(7), dp(2))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(5) }
            })

            if (patientCases.size > 1) {
                metaRow.addView(TextView(this).apply {
                    text = "${patientCases.size} فحوصات"
                    setTextColor(Color.parseColor(Palette.TEXT_SECONDARY))
                    textSize = 10.5f
                    background = roundedBg(Palette.SURFACE_ELEV, 6f)
                    setPadding(dp(7), dp(2), dp(7), dp(2))
                })
            }
            nameCol.addView(metaRow)

            val pinBtn = makeIconOnlyButton(
                "pin",
                if (isPinned) Palette.AMBER_TEXT else Palette.TEXT_SECONDARY,
                if (isPinned) Palette.AMBER_SOFT_BG else Palette.SURFACE_ALT,
                if (isPinned) Palette.AMBER_SOFT_BORDER else Palette.BORDER,
                34
            ).apply {
                contentDescription = "تثبيت للمتابعة"
                layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(6) }
                setOnClickListener {
                    hideKeyboard()
                    showPinSheet(patientId, first.patientName)
                }
            }

            val pacsChip = makeChip(
                text = "PACS",
                bgHex = Palette.BLUE,
                strokeHex = null,
                textHex = "#FFFFFF",
                iconKind = "pacs",
                iconSizeDp = 13,
                textSizeSp = 11.5f,
                padHDp = 10,
                padVDp = 0,
                radiusDp = 8f
            ).root.apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    dp(34)
                )
                setOnClickListener {
                    hideKeyboard()
                    copyToClipboard("PatientID", patientId)
                    val viewerUrl = "https://pacs.omegascaneg.com/viewer/#/viewer?patientid=${Uri.encode(patientId)}"
                    openPacsUrl(viewerUrl, "PACS — $patientId")
                }
                setOnLongClickListener {
                    val viewerUrl = "https://pacs.omegascaneg.com/viewer/#/viewer?patientid=${Uri.encode(patientId)}"
                    copyToClipboard("PACSUrl", viewerUrl)
                    Toast.makeText(this@MainActivity, "تم نسخ رابط الـ PACS فقط", Toast.LENGTH_SHORT).show()
                    true
                }
            }

            header.addView(nameCol)
            header.addView(pinBtn)
            header.addView(pacsChip)
            card.addView(header)

            if (isPinned) {
                val pinBanner = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = makeRipple(Palette.AMBER_SOFT_BG, Palette.AMBER_SOFT_BORDER, 7f, 1)
                    setPadding(dp(8), dp(5), dp(8), dp(5))
                    isClickable = true
                    isFocusable = true
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(8) }
                    setOnClickListener { showPinSheet(patientId, first.patientName) }
                }
                pinBanner.addView(ImageView(this).apply {
                    setImageDrawable(makeIcon("pin", Palette.AMBER_TEXT, 12))
                    layoutParams = LinearLayout.LayoutParams(dp(12), dp(12)).apply { marginEnd = dp(5) }
                })
                pinBanner.addView(TextView(this).apply {
                    text = "متابعة: $pinReason"
                    setTextColor(Color.parseColor(Palette.AMBER_TEXT))
                    textSize = 11.5f
                    typeface = Typeface.DEFAULT_BOLD
                })
                card.addView(pinBanner)
            }

            // زرار واتساب مجمّع للمريض متعدد الفحوصات
            if (patientCases.size > 1) {
                val sendAllChip = makeChip(
                    text = "إرسال كل الفحوصات (${patientCases.size}) عبر واتساب",
                    bgHex = Palette.TEAL_SOFT_BG,
                    strokeHex = Palette.TEAL_SOFT_BORDER,
                    textHex = Palette.TEAL_TEXT,
                    iconKind = "chat",
                    iconSizeDp = 13,
                    textSizeSp = 11.5f,
                    padHDp = 8,
                    padVDp = 7,
                    radiusDp = 8f
                )
                sendAllChip.root.layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(8) }
                sendAllChip.root.setOnClickListener {
                    hideKeyboard()
                    sendAllChip.setLoading(true, "جاري تجهيز الرسالة...")
                    uiScope.launch {
                        try {
                            val examBlocks = mutableListOf<String>()
                            var anyLink = false
                            var expired = false

                            for ((idx, c) in patientCases.withIndex()) {
                                val details = try {
                                    repo.fetchCaseDetails(c.orderId, c.editUrl)
                                } catch (_: SessionExpiredException) {
                                    expired = true
                                    break
                                } catch (_: Exception) {
                                    CaseDetails()
                                }
                                if (!details.shareLink.isNullOrBlank()) anyLink = true
                                val block = buildString {
                                    appendLine("\u200F${idx + 1}) ${c.examName}")
                                    if (!details.visitNote.isNullOrBlank()) {
                                        appendLine("\u200Fالشكوى: ${details.visitNote}")
                                    }
                                    append("\u200Fالرابط: ${details.shareLink ?: "لا يوجد لينك شير بعد"}")
                                }
                                examBlocks.add(block)
                            }

                            if (expired) {
                                markSessionExpired()
                            } else if (!anyLink) {
                                Toast.makeText(this@MainActivity, "لا توجد روابط شير مضافة لهذا المريض بعد", Toast.LENGTH_SHORT).show()
                            } else {
                                val msg = buildString {
                                    appendLine("\u200Fالمريض: ${first.patientName}")
                                    appendLine("\u200Fكود المريض: $patientId")
                                    appendLine("\u200Fعدد الفحوصات: ${patientCases.size}")
                                    appendLine("────────────────")
                                    append(examBlocks.joinToString("\n\n"))
                                }
                                sendViaWhatsApp(msg)
                            }
                        } finally {
                            sendAllChip.setLoading(false)
                        }
                    }
                }
                card.addView(sendAllChip.root)
            }

            // --- عرض فحوصات المريض ---
            for (c in patientCases) {
                card.addView(View(this).apply {
                    setBackgroundColor(Color.parseColor(Palette.DIVIDER))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply {
                        topMargin = dp(10)
                        bottomMargin = dp(9)
                    }
                })

                card.addView(makeBadgeStrip(c))

                card.addView(TextView(this).apply {
                    text = c.examName
                    setTextColor(
                        Color.parseColor(
                            when {
                                c.isEmergency -> Palette.RED_TEXT
                                c.isContrast -> Palette.AMBER_TEXT
                                else -> Palette.TEXT_PRIMARY
                            }
                        )
                    )
                    textSize = 13.5f
                    setPadding(0, dp(5), 0, dp(8))
                })

                // --- صندوق الشكوى المنسدل (يظهر فقط عند الضغط على زرار "شكوى") ---
                val noteContainer = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = roundedBg(Palette.AMBER_SOFT_BG, 8f, Palette.AMBER_SOFT_BORDER, 1)
                    setPadding(dp(10), dp(8), dp(8), dp(8))
                    visibility = View.GONE
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(8) }
                }

                val noteTextCol = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                noteTextCol.addView(TextView(this).apply {
                    text = "الشكوى (ملاحظة الزيارة)"
                    setTextColor(Color.parseColor(Palette.AMBER_TEXT))
                    textSize = 10.5f
                    typeface = Typeface.DEFAULT_BOLD
                })
                val noteBodyTv = TextView(this).apply {
                    setTextColor(Color.parseColor(Palette.TEXT_PRIMARY))
                    textSize = 12.5f
                    setPadding(0, dp(2), 0, 0)
                }
                noteTextCol.addView(noteBodyTv)

                val copyNoteBtn = makeIconOnlyButton("copy", Palette.AMBER_TEXT, Palette.AMBER_SOFT_BG, null, 30).apply {
                    contentDescription = "نسخ الشكوى"
                    setOnClickListener {
                        val txt = noteBodyTv.text.toString()
                        if (txt.isNotBlank()) {
                            copyToClipboard("VisitNote", txt)
                            Toast.makeText(this@MainActivity, "تم نسخ الشكوى", Toast.LENGTH_SHORT).show()
                        }
                    }
                }

                noteContainer.addView(noteTextCol)
                noteContainer.addView(copyNoteBtn)
                card.addView(noteContainer)

                // --- صف 1: أزرار المشاركة الأساسية (شير / واتساب / QR) ---
                val rowPrimary = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(5) }
                }

                val shareChip = makeChip("شير", Palette.GREEN, null, "#FFFFFF", "link", 12, 11.5f, 4, 7, 7f)
                shareChip.root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5) }
                shareChip.root.setOnClickListener {
                    hideKeyboard()
                    shareChip.setLoading(true)
                    uiScope.launch {
                        try {
                            val link = repo.fetchCaseDetails(c.orderId, c.editUrl).shareLink
                            if (!link.isNullOrBlank()) {
                                copyToClipboard("ShareLink", link)
                                Toast.makeText(this@MainActivity, "تم نسخ وفتح لينك الشير", Toast.LENGTH_SHORT).show()
                                openPacsUrl(link, "عارض الأشعة")
                            } else {
                                Toast.makeText(this@MainActivity, "مفيش لينك شير للحالة دي", Toast.LENGTH_SHORT).show()
                            }
                        } catch (_: SessionExpiredException) {
                            markSessionExpired()
                        } catch (e: Exception) {
                            Toast.makeText(this@MainActivity, "خطأ: ${e.message}", Toast.LENGTH_SHORT).show()
                        } finally {
                            shareChip.setLoading(false)
                        }
                    }
                }
                shareChip.root.setOnLongClickListener {
                    hideKeyboard()
                    shareChip.setLoading(true)
                    uiScope.launch {
                        try {
                            val link = repo.fetchCaseDetails(c.orderId, c.editUrl).shareLink
                            if (!link.isNullOrBlank()) {
                                copyToClipboard("ShareLink", link)
                                Toast.makeText(this@MainActivity, "تم نسخ لينك الشير فقط", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(this@MainActivity, "مفيش لينك شير للحالة دي", Toast.LENGTH_SHORT).show()
                            }
                        } catch (_: SessionExpiredException) {
                            markSessionExpired()
                        } catch (e: Exception) {
                            Toast.makeText(this@MainActivity, "خطأ: ${e.message}", Toast.LENGTH_SHORT).show()
                        } finally {
                            shareChip.setLoading(false)
                        }
                    }
                    true
                }

                val waChip = makeChip("واتساب", Palette.TEAL, null, "#FFFFFF", "chat", 12, 11.5f, 4, 7, 7f)
                waChip.root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f).apply { marginEnd = dp(5) }
                waChip.root.setOnClickListener {
                    hideKeyboard()
                    waChip.setLoading(true)
                    uiScope.launch {
                        try {
                            val details = repo.fetchCaseDetails(c.orderId, c.editUrl)
                            val link = details.shareLink
                            if (!link.isNullOrBlank()) {
                                val noteLine = if (!details.visitNote.isNullOrBlank()) "\n\u200Fالشكوى: ${details.visitNote}" else ""
                                val msg = "\u200Fالمريض: ${c.patientName}\n\u200Fكود المريض: ${c.patientId}\n\u200Fالفحص: ${c.examName}$noteLine\n\u200Fرابط الأشعة:\n$link"
                                sendViaWhatsApp(msg)
                            } else {
                                Toast.makeText(this@MainActivity, "مفيش لينك شير للحالة دي", Toast.LENGTH_SHORT).show()
                            }
                        } catch (_: SessionExpiredException) {
                            markSessionExpired()
                        } catch (e: Exception) {
                            Toast.makeText(this@MainActivity, "خطأ: ${e.message}", Toast.LENGTH_SHORT).show()
                        } finally {
                            waChip.setLoading(false)
                        }
                    }
                }

                val qrChip = makeChip("QR", Palette.SURFACE_ELEV, Palette.BORDER_LIGHT, Palette.TEXT_PRIMARY, "qr", 12, 11.5f, 4, 7, 7f)
                qrChip.root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.85f)
                qrChip.root.setOnClickListener {
                    hideKeyboard()
                    qrChip.setLoading(true)
                    uiScope.launch {
                        try {
                            val link = repo.fetchCaseDetails(c.orderId, c.editUrl).shareLink
                            if (!link.isNullOrBlank()) {
                                showQrDialog(c, link)
                            } else {
                                Toast.makeText(this@MainActivity, "مفيش لينك شير للحالة دي", Toast.LENGTH_SHORT).show()
                            }
                        } catch (_: SessionExpiredException) {
                            markSessionExpired()
                        } catch (e: Exception) {
                            Toast.makeText(this@MainActivity, "خطأ: ${e.message}", Toast.LENGTH_SHORT).show()
                        } finally {
                            qrChip.setLoading(false)
                        }
                    }
                }

                rowPrimary.addView(shareChip.root)
                rowPrimary.addView(waChip.root)
                rowPrimary.addView(qrChip.root)
                card.addView(rowPrimary)

                // --- صف 2: أزرار منفصلة للشكوى / باقي التفاصيل / النفيس ---
                val rowSecondary = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }

                val noteChip = makeChip("شكوى", Palette.AMBER_SOFT_BG, Palette.AMBER_SOFT_BORDER, Palette.AMBER_TEXT, "note", 12, 11f, 4, 6, 7f)
                noteChip.root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5) }

                // استعادة حالة الشكوى المفتوحة لو المستخدم رجع من فلتر/بحث
                if (expandedNotes.contains(c.orderId)) {
                    uiScope.launch {
                        try {
                            val note = repo.fetchCaseDetails(c.orderId, c.editUrl).visitNote
                            if (!note.isNullOrBlank()) {
                                noteBodyTv.text = note
                                noteContainer.visibility = View.VISIBLE
                                noteChip.label.text = "إخفاء الشكوى"
                            } else {
                                expandedNotes.remove(c.orderId)
                            }
                        } catch (_: Exception) {
                        }
                    }
                }

                noteChip.root.setOnClickListener {
                    hideKeyboard()
                    if (noteContainer.visibility == View.VISIBLE) {
                        noteContainer.visibility = View.GONE
                        expandedNotes.remove(c.orderId)
                        noteChip.label.text = "شكوى"
                        return@setOnClickListener
                    }
                    noteChip.setLoading(true)
                    uiScope.launch {
                        try {
                            val note = repo.fetchCaseDetails(c.orderId, c.editUrl).visitNote
                            if (!note.isNullOrBlank()) {
                                noteBodyTv.text = note
                                noteContainer.visibility = View.VISIBLE
                                expandedNotes.add(c.orderId)
                                noteChip.setLoading(false)
                                noteChip.label.text = "إخفاء الشكوى"
                            } else {
                                noteChip.setLoading(false)
                                Toast.makeText(this@MainActivity, "لا توجد شكوى مسجلة لهذه الحالة", Toast.LENGTH_SHORT).show()
                            }
                        } catch (_: SessionExpiredException) {
                            noteChip.setLoading(false)
                            markSessionExpired()
                        } catch (e: Exception) {
                            noteChip.setLoading(false)
                            Toast.makeText(this@MainActivity, "خطأ: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                    }
                }

                val detailsChip = makeChip("تفاصيل", Palette.BLUE_SOFT_BG, Palette.BLUE_SOFT_BORDER, Palette.BLUE_TEXT, "info", 12, 11f, 4, 6, 7f)
                detailsChip.root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.05f).apply { marginEnd = dp(5) }
                detailsChip.root.setOnClickListener {
                    hideKeyboard()
                    detailsChip.setLoading(true)
                    uiScope.launch {
                        try {
                            val details = repo.fetchCaseDetails(c.orderId, c.editUrl)
                            showDetailsSheet(c, details)
                        } catch (_: SessionExpiredException) {
                            markSessionExpired()
                        } catch (e: Exception) {
                            Toast.makeText(this@MainActivity, "خطأ: ${e.message}", Toast.LENGTH_SHORT).show()
                        } finally {
                            detailsChip.setLoading(false)
                        }
                    }
                }

                val editChip = makeChip("نفيس", Palette.SURFACE_ALT, Palette.BORDER_LIGHT, Palette.TEXT_SECONDARY, "edit", 12, 11f, 4, 6, 7f)
                editChip.root.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f)
                editChip.root.setOnClickListener {
                    hideKeyboard()
                    val editFullUrl = if (c.editUrl.startsWith("http")) c.editUrl else "https://omega.alnafis.com${c.editUrl}"
                    openInternalWeb(editFullUrl, "النفيس — ${c.patientId}")
                }

                rowSecondary.addView(noteChip.root)
                rowSecondary.addView(detailsChip.root)
                rowSecondary.addView(editChip.root)
                card.addView(rowSecondary)
            }

            casesContainer.addView(cardOuter)
        }
    }
}
