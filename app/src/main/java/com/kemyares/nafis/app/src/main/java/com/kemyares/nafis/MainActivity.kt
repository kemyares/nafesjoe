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
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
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

    private lateinit var prefs: SharedPreferences
    private lateinit var repo: NafisRepository
    private val uiScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private var allCases: List<RadiationCase> = emptyList()
    private var currentModality = "ALL"
    private var currentStatus = 2
    private var selectedCal: Calendar = Calendar.getInstance()
    private var searchQuery = ""
    private var isExternalWebMode = false
    private var loadJob: Job? = null

    private lateinit var casesContainer: LinearLayout
    private lateinit var statsText: TextView
    private lateinit var sessionBanner: TextView
    private lateinit var dateBtn: Button
    private lateinit var searchBox: EditText
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var webView: WebView
    private lateinit var webContainer: LinearLayout
    private lateinit var webActionBtn: Button
    private lateinit var mainPanel: LinearLayout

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
            setBackgroundColor(Color.parseColor("#121212"))
        }

        mainPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isFocusable = true
            isFocusableInTouchMode = true
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setPadding(20, 26, 20, 10)
        }

        // 1. الشريط العلوي
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val appTitle = TextView(this).apply {
            text = "Nafis Monitor"
            setTextColor(Color.WHITE)
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val settingsBtn = makeCompactButton("⚙️", "#2A2A2A", 14f, 10, 14).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = 8 }
            setOnClickListener {
                hideKeyboard()
                showSettingsDialog()
            }
        }

        val loginBtn = makeCompactButton("دخول", "#1E88E5", 13f, 14, 14).apply {
            setOnClickListener {
                hideKeyboard()
                showLoginWebView()
            }
        }

        headerRow.addView(appTitle)
        headerRow.addView(settingsBtn)
        headerRow.addView(loginBtn)
        mainPanel.addView(headerRow)

        // شريط تحذير انتهاء الجلسة
        sessionBanner = TextView(this).apply {
            text = "⚠️ انتهت جلسة تسجيل الدخول — اضغط هنا لإعادة الدخول"
            setTextColor(Color.WHITE)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = roundedBg("#B71C1C", 8f)
            setPadding(16, 14, 16, 14)
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 8 }
            setOnClickListener {
                hideKeyboard()
                showLoginWebView()
            }
        }
        mainPanel.addView(sessionBanner)

        // 2. صف التاريخ (أسهم مضبوطة للعربي RTL: اليمين ▶ لليوم السابق، اليسار ◀ لليوم التالي)
        val dateRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 10, 0, 8)
        }

        val prevDayBtn = makeCompactButton("▶", "#2A2A2A", 14f, 18, 12).apply {
            contentDescription = "اليوم السابق"
            setOnClickListener {
                hideKeyboard()
                selectedCal.add(Calendar.DAY_OF_YEAR, -1)
                updateDateButtonText()
                loadCases()
            }
        }

        dateBtn = makeCompactButton("", "#4A148C", 14f, 10, 12).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = 8
                marginEnd = 8
            }
            setOnClickListener {
                hideKeyboard()
                openDatePicker()
            }
        }
        updateDateButtonText()

        val nextDayBtn = makeCompactButton("◀", "#2A2A2A", 14f, 18, 12).apply {
            contentDescription = "اليوم التالي"
            setOnClickListener {
                hideKeyboard()
                selectedCal.add(Calendar.DAY_OF_YEAR, 1)
                updateDateButtonText()
                loadCases()
            }
        }

        dateRow.addView(prevDayBtn)
        dateRow.addView(dateBtn)
        dateRow.addView(nextDayBtn)
        mainPanel.addView(dateRow)

        // 3. صف القوائم المنسدلة (الحالة + الفئة)
        val spinnersRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 2, 0, 8)
        }

        val statusOptions = listOf("جديدة (غير مؤكدة)" to 2, "مؤكدة" to 1, "الكل" to 0)
        val statusSpinner = Spinner(this).apply {
            background = roundedBg("#263238", 8f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 8
            }
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                statusOptions.map { it.first }
            )
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                    (view as? TextView)?.setTextColor(Color.WHITE)
                    val newStatus = statusOptions[pos].second
                    if (newStatus != currentStatus) {
                        hideKeyboard()
                        currentStatus = newStatus
                        loadCases()
                    }
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }

        val modalityOptions = listOf("كل الأجهزة" to "ALL", "CT (مقطعية)" to "CT", "MRI (رنين)" to "MRI", "CR (عادية)" to "CR")
        val modalitySpinner = Spinner(this).apply {
            background = roundedBg("#263238", 8f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                modalityOptions.map { it.first }
            )
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                    (view as? TextView)?.setTextColor(Color.WHITE)
                    currentModality = modalityOptions[pos].second
                    renderCases()
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }

        spinnersRow.addView(statusSpinner)
        spinnersRow.addView(modalitySpinner)
        mainPanel.addView(spinnersRow)

        // 4. شريط البحث الفوري
        searchBox = EditText(this).apply {
            hint = "بحث بالاسم أو الكود أو نوع الفحص..."
            setHintTextColor(Color.parseColor("#888888"))
            setTextColor(Color.WHITE)
            background = roundedBg("#1E1E1E", 8f, "#333333", 1)
            setPadding(22, 14, 22, 14)
            textSize = 14f
            isSingleLine = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 8 }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    searchQuery = s?.toString()?.trim().orEmpty()
                    renderCases()
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        mainPanel.addView(searchBox)

        // 5. شريط الإحصائيات
        statsText = TextView(this).apply {
            text = "جاري التحميل..."
            setTextColor(Color.parseColor("#B0BEC5"))
            textSize = 12.5f
            gravity = Gravity.CENTER
            background = roundedBg("#1A1A1A", 8f)
            setPadding(12, 10, 12, 10)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 8 }
        }
        mainPanel.addView(statsText)

        // 6. قائمة الحالات + إخفاء الكيبورد تلقائيًا عند السكرول
        swipeRefresh = SwipeRefreshLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            setOnRefreshListener {
                hideKeyboard()
                repo.clearCache()
                loadCases()
            }
        }

        val scrollView = ScrollView(this).apply {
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
            setPadding(0, 0, 0, 12)
        }
        scrollView.addView(casesContainer)
        swipeRefresh.addView(scrollView)
        mainPanel.addView(swipeRefresh)

        // --- WebView ---
        webContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        webActionBtn = Button(this).apply {
            text = "تم تسجيل الدخول — عرض الحالات"
            isAllCaps = false
            setBackgroundColor(Color.parseColor("#2E7D32"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                if (isExternalWebMode) {
                    webContainer.visibility = View.GONE
                    mainPanel.visibility = View.VISIBLE
                } else {
                    val cookies = CookieManager.getInstance().getCookie("https://omega.alnafis.com").orEmpty()
                    if (cookies.isNotBlank()) {
                        saveCookieAndOpenCases(cookies)
                    } else {
                        Toast.makeText(this@MainActivity, "سجل دخول على الموقع الأول", Toast.LENGTH_SHORT).show()
                    }
                }
            }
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

        webContainer.addView(webActionBtn)
        webContainer.addView(webView)

        root.addView(mainPanel)
        root.addView(webContainer)
        setContentView(root)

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

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent?.getBooleanExtra("open_login", false) == true) {
            showLoginWebView()
        }
    }

    override fun onResume() {
        super.onResume()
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

    private fun roundedBg(
        fillHex: String,
        radiusDp: Float = 8f,
        strokeHex: String? = null,
        strokeWidthPx: Int = 2
    ): GradientDrawable {
        val density = resources.displayMetrics.density
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusDp * density
            setColor(Color.parseColor(fillHex))
            if (strokeHex != null) {
                setStroke(strokeWidthPx, Color.parseColor(strokeHex))
            }
        }
    }

    private fun makeCompactButton(
        label: String,
        bgHex: String,
        textSizeSp: Float = 11f,
        padHDp: Int = 2,
        padVDp: Int = 8
    ): Button {
        val d = resources.displayMetrics.density
        return Button(this).apply {
            text = label
            textSize = textSizeSp
            isAllCaps = false
            maxLines = 1
            minHeight = 0
            minimumHeight = 0
            minWidth = 0
            minimumWidth = 0
            setTextColor(Color.WHITE)
            background = roundedBg(bgHex, 7f)
            setPadding((padHDp * d).toInt(), (padVDp * d).toInt(), (padHDp * d).toInt(), (padVDp * d).toInt())
        }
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

    private fun showPinDialog(patientId: String, patientName: String) {
        val pinned = getPinnedMap()
        val isPinned = pinned.containsKey(patientId)

        val options = mutableListOf(
            "منتظر وظائف كلى",
            "صايم",
            "جاري التحضير",
            "فيلم مؤجل",
            "انتظار دكتور / موافقة",
            "سبب آخر (كتابة يدوية)"
        )
        if (isPinned) options.add("✖ إزالة التثبيت")

        AlertDialog.Builder(this)
            .setTitle("تثبيت متابعة — $patientName")
            .setItems(options.toTypedArray()) { _, which ->
                val choice = options[which]
                when {
                    choice.startsWith("✖") -> {
                        pinned.remove(patientId)
                        savePinnedMap(pinned)
                        Toast.makeText(this, "تمت إزالة التثبيت", Toast.LENGTH_SHORT).show()
                        renderCases()
                    }
                    choice.startsWith("سبب آخر") -> {
                        val input = EditText(this).apply {
                            hint = "اكتب سبب المتابعة..."
                            setText(pinned[patientId].orEmpty())
                        }
                        AlertDialog.Builder(this)
                            .setTitle("سبب المتابعة")
                            .setView(input)
                            .setPositiveButton("حفظ") { _, _ ->
                                val reason = input.text.toString().trim().ifBlank { "متابعة" }
                                pinned[patientId] = reason
                                savePinnedMap(pinned)
                                renderCases()
                            }
                            .setNegativeButton("إلغاء", null)
                            .show()
                    }
                    else -> {
                        pinned[patientId] = choice
                        savePinnedMap(pinned)
                        Toast.makeText(this, "تم التثبيت: $choice", Toast.LENGTH_SHORT).show()
                        renderCases()
                    }
                }
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun showDetailsDialog(c: RadiationCase, details: CaseDetails) {
        val lines = mutableListOf<String>()
        lines.add("المريض: ${c.patientName}")
        lines.add("كود المريض: ${c.patientId}")
        lines.add("الفحص: ${c.examName}")
        if (!details.age.isNullOrBlank()) lines.add("السن: ${details.age}")
        if (!details.referringDoctor.isNullOrBlank()) lines.add("الطبيب المحول: ${details.referringDoctor}")
        if (!details.requestTime.isNullOrBlank()) lines.add("وقت الطلب: ${details.requestTime}")
        if (!details.visitNote.isNullOrBlank()) lines.add("\nملاحظة الزيارة (الشكوى):\n${details.visitNote}")
        if (details.consumables.isNotEmpty()) {
            lines.add("\nالمستهلكات (المخزن):")
            details.consumables.forEach { lines.add("• $it") }
        }

        val hasExtra = !details.age.isNullOrBlank() ||
                !details.referringDoctor.isNullOrBlank() ||
                !details.requestTime.isNullOrBlank() ||
                !details.visitNote.isNullOrBlank() ||
                details.consumables.isNotEmpty()

        val message = if (hasExtra) {
            lines.joinToString("\n")
        } else {
            lines.joinToString("\n") + "\n\nلا توجد تفاصيل إضافية أو ملاحظات مسجلة لهذه الحالة."
        }

        AlertDialog.Builder(this)
            .setTitle("تفاصيل الحالة")
            .setMessage(message)
            .setPositiveButton("إغلاق", null)
            .setNeutralButton("نسخ التفاصيل") { _, _ ->
                copyToClipboard("CaseDetails", message)
                Toast.makeText(this, "تم نسخ التفاصيل", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("🔄 تحديث") { _, _ ->
                uiScope.launch {
                    try {
                        val fresh = repo.fetchCaseDetails(c.orderId, c.editUrl, forceRefresh = true)
                        showDetailsDialog(c, fresh)
                    } catch (_: SessionExpiredException) {
                        markSessionExpired()
                    } catch (e: Exception) {
                        Toast.makeText(this@MainActivity, "خطأ: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .show()
    }

    private fun selectedDateStr(): String {
        return SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH).format(selectedCal.time)
    }

    private fun updateDateButtonText() {
        dateBtn.text = "📅 ${selectedDateStr()}"
    }

    private fun openDatePicker() {
        DatePickerDialog(
            this,
            { _, year, month, day ->
                selectedCal.set(year, month, day)
                updateDateButtonText()
                loadCases()
            },
            selectedCal.get(Calendar.YEAR),
            selectedCal.get(Calendar.MONTH),
            selectedCal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun showSettingsDialog() {
        val liveShift = prefs.getBoolean("live_shift_enabled", false)
        val notifEnabled = prefs.getBoolean("notifications_enabled", true)
        val notifyModality = prefs.getString("notify_modality", "ALL") ?: "ALL"
        val internalPacs = prefs.getBoolean("internal_pacs", false)

        val items = arrayOf(
            "وضع الشيفت المباشر (فحص كل دقيقة): ${if (liveShift) "شغال 🟢" else "متوقف ⚪"}",
            "التنبيهات في الخلفية: ${if (notifEnabled) "مفعّلة 🔔" else "متوقفة 🔕"}",
            "نوع التنبيهات: $notifyModality (اضغط للتغيير)",
            "فتح الـ PACS: ${if (internalPacs) "داخل التطبيق" else "في المتصفح (Chrome)"}",
            "📋 تقرير الشيفت (نسخ / واتساب)"
        )

        AlertDialog.Builder(this)
            .setTitle("إعدادات التطبيق والشيفت")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> toggleLiveShift(!liveShift)
                    1 -> {
                        val newVal = !notifEnabled
                        prefs.edit().putBoolean("notifications_enabled", newVal).apply()
                        Toast.makeText(this, if (newVal) "تم تفعيل التنبيهات" else "تم كتم التنبيهات", Toast.LENGTH_SHORT).show()
                    }
                    2 -> {
                        val mods = arrayOf("ALL", "CT", "MRI", "CR")
                        val nextIdx = (mods.indexOf(notifyModality) + 1) % mods.size
                        prefs.edit().putString("notify_modality", mods[nextIdx]).apply()
                        Toast.makeText(this, "تنبيهات: ${mods[nextIdx]}", Toast.LENGTH_SHORT).show()
                    }
                    3 -> {
                        val newVal = !internalPacs
                        prefs.edit().putBoolean("internal_pacs", newVal).apply()
                        Toast.makeText(this, if (newVal) "سيتم فتح PACS داخل التطبيق" else "سيتم فتح PACS في المتصفح", Toast.LENGTH_SHORT).show()
                    }
                    4 -> showShiftReportDialog()
                }
            }
            .setNegativeButton("إغلاق", null)
            .show()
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
    }

    private fun buildShiftReport(): String {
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
            2 -> "جديدة (غير مؤكدة)"
            1 -> "مؤكدة"
            else -> "الكل"
        }

        return buildString {
            appendLine("تقرير حالات الأشعة (${selectedDateStr()})")
            appendLine("الحالة: $statusLabel")
            appendLine("--------------------")
            appendLine("إجمالي الفحوصات: $totalExams")
            appendLine("عدد المرضى: $uniquePatients")
            append("CT (مقطعية): ${ctScans.size} (بصبغة: $ctContrast | بدون: $ctPlain)")
            if (ctAmpoules > 0) append(" [بالأمبولات: ${ctAll.size}]")
            appendLine()
            append("MRI (رنين): ${mriScans.size} (بصبغة: $mriContrast | بدون: $mriPlain)")
            if (mriAmpoules > 0) append(" [بالأمبولات: ${mriAll.size}]")
            appendLine()
            appendLine("CR (عادية): $crCount")
            if (otherCount > 0) appendLine("أخرى: $otherCount")
            append("أمبولات صبغة منفصلة: ${ampoules.size} (CT: $ctAmpoules | MRI: $mriAmpoules")
            if (otherAmpoules > 0) append(" | أخرى: $otherAmpoules")
            append(")")
        }.trim()
    }

    private fun showShiftReportDialog() {
        val report = buildShiftReport()
        AlertDialog.Builder(this)
            .setTitle("تقرير الشيفت")
            .setMessage(report)
            .setPositiveButton("📲 إرسال واتساب") { _, _ -> sendViaWhatsApp(report) }
            .setNeutralButton("📋 نسخ") { _, _ ->
                copyToClipboard("ShiftReport", report)
                Toast.makeText(this, "تم نسخ تقرير الشيفت", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun showQrDialog(patientName: String, link: String) {
        try {
            val size = 650
            val matrix = QRCodeWriter().encode(link, BarcodeFormat.QR_CODE, size, size)
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
            for (x in 0 until size) {
                for (y in 0 until size) {
                    bmp.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
                }
            }
            val imageView = ImageView(this).apply {
                setImageBitmap(bmp)
                setPadding(24, 24, 24, 24)
            }
            AlertDialog.Builder(this)
                .setTitle("QR الأشعة — $patientName")
                .setView(imageView)
                .setPositiveButton("إغلاق", null)
                .show()
        } catch (e: Exception) {
            Toast.makeText(this, "خطأ في إنشاء QR: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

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
        webActionBtn.text = "تم تسجيل الدخول — عرض الحالات"
        mainPanel.visibility = View.GONE
        webContainer.visibility = View.VISIBLE
        webView.loadUrl("https://omega.alnafis.com")
    }

    private fun openInternalWeb(url: String, titleBtn: String) {
        isExternalWebMode = true
        webActionBtn.text = titleBtn
        mainPanel.visibility = View.GONE
        webContainer.visibility = View.VISIBLE
        webView.loadUrl(url)
    }

    private fun openPacsUrl(url: String) {
        val internalPacs = prefs.getBoolean("internal_pacs", false)
        if (internalPacs) {
            openInternalWeb(url, "✖ إغلاق العارض والعودة للحالات")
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

    private fun renderCases() {
        casesContainer.removeAllViews()

        val pinnedMap = getPinnedMap()
        val totalExams = allCases.size
        val totalPatients = allCases.map { it.patientId }.distinct().size
        val ctCount = allCases.count { it.modality == "CT" }
        val mriCount = allCases.count { it.modality == "MRI" }
        val crCount = allCases.count { it.modality == "CR" }
        statsText.text = "فحوصات: $totalExams (مرضى: $totalPatients) | CT: $ctCount | MRI: $mriCount | CR: $crCount"

        val filtered = allCases.filter { c ->
            val modMatch = (currentModality == "ALL" || c.modality == currentModality)
            val searchMatch = searchQuery.isBlank() ||
                    c.patientName.contains(searchQuery, ignoreCase = true) ||
                    c.patientId.contains(searchQuery, ignoreCase = true) ||
                    c.examName.contains(searchQuery, ignoreCase = true)
            modMatch && searchMatch
        }

        if (filtered.isEmpty()) {
            val emptyView = TextView(this).apply {
                text = "لا توجد حالات مطابقة.\nجرّب تغيير التاريخ أو الحالة أو اسحب للأسفل للتحديث."
                setTextColor(Color.parseColor("#AAAAAA"))
                textSize = 14f
                gravity = Gravity.CENTER
                setPadding(24, 64, 24, 24)
            }
            casesContainer.addView(emptyView)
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
                hasEmergency -> "#2D1618"
                hasContrast -> "#2A2112"
                isPinned -> "#1D2233"
                else -> "#1E1E1E"
            }
            val strokeHex = if (isPinned) "#FFB300" else null

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBg(cardBg, 10f, strokeHex, if (isPinned) 3 else 0)
                setPadding(18, 14, 18, 14)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 12 }
            }

            // رأس الكارت
            val patientHeader = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val patientTitle = TextView(this).apply {
                val countTag = if (patientCases.size > 1) " (${patientCases.size} فحوصات)" else ""
                text = "${first.patientName}\nكود: $patientId$countTag"
                setTextColor(Color.parseColor("#90CAF9"))
                textSize = 14.5f
                typeface = Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }

            val pinBtn = makeCompactButton("📌", if (isPinned) "#F57F17" else "#2F3542", 12f, 10, 8).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = 6 }
                setOnClickListener {
                    hideKeyboard()
                    showPinDialog(patientId, first.patientName)
                }
            }

            val openPacsBtn = makeCompactButton("PACS: $patientId", "#1565C0", 11.5f, 10, 8).apply {
                setOnClickListener {
                    hideKeyboard()
                    copyToClipboard("PatientID", patientId)
                    val viewerUrl = "https://pacs.omegascaneg.com/viewer/#/viewer?patientid=${Uri.encode(patientId)}"
                    openPacsUrl(viewerUrl)
                }
                setOnLongClickListener {
                    val viewerUrl = "https://pacs.omegascaneg.com/viewer/#/viewer?patientid=${Uri.encode(patientId)}"
                    copyToClipboard("PACSUrl", viewerUrl)
                    Toast.makeText(this@MainActivity, "تم نسخ رابط الـ PACS فقط", Toast.LENGTH_SHORT).show()
                    true
                }
            }

            patientHeader.addView(patientTitle)
            patientHeader.addView(pinBtn)
            patientHeader.addView(openPacsBtn)
            card.addView(patientHeader)

            if (isPinned) {
                val pinBanner = TextView(this).apply {
                    text = "📌 متابعة: $pinReason"
                    setTextColor(Color.parseColor("#FFD54F"))
                    textSize = 12f
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(0, 6, 0, 2)
                }
                card.addView(pinBanner)
            }

            // زرار واتساب مجمّع للمريض متعدد الفحوصات
            if (patientCases.size > 1) {
                val sendAllBtn = makeCompactButton(
                    "📲 إرسال كل الفحوصات (${patientCases.size}) واتساب",
                    "#004D40",
                    11.5f,
                    8,
                    7
                ).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 8 }
                    setOnClickListener {
                        hideKeyboard()
                        text = "جاري تجهيز الرسالة..."
                        isEnabled = false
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
                                        appendLine("${idx + 1}) ${c.examName}")
                                        if (!details.visitNote.isNullOrBlank()) {
                                            appendLine("الشكوى: ${details.visitNote}")
                                        }
                                        append("الرابط: ${details.shareLink ?: "لا يوجد لينك شير بعد"}")
                                    }
                                    examBlocks.add(block)
                                }

                                if (expired) {
                                    markSessionExpired()
                                } else if (!anyLink) {
                                    Toast.makeText(this@MainActivity, "لا توجد روابط شير مضافة لهذا المريض بعد", Toast.LENGTH_SHORT).show()
                                } else {
                                    val msg = buildString {
                                        appendLine("المريض: ${first.patientName}")
                                        appendLine("كود المريض: $patientId")
                                        appendLine("عدد الفحوصات: ${patientCases.size}")
                                        appendLine("--------------------")
                                        append(examBlocks.joinToString("\n\n"))
                                    }
                                    sendViaWhatsApp(msg)
                                }
                            } finally {
                                text = "📲 إرسال كل الفحوصات (${patientCases.size}) واتساب"
                                isEnabled = true
                            }
                        }
                    }
                }
                card.addView(sendAllBtn)
            }

            // فحوصات المريض
            for (c in patientCases) {
                val divider = View(this).apply {
                    setBackgroundColor(Color.parseColor("#333333"))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply {
                        topMargin = 10
                        bottomMargin = 8
                    }
                }
                card.addView(divider)

                val tags = mutableListOf("[${c.modality}]")
                if (c.isContrast) tags.add("💉 صبغة")
                if (c.is3D) tags.add("🧊 3D")
                if (c.isEmergency) tags.add("🚨 طوارئ")

                val examView = TextView(this).apply {
                    text = "${tags.joinToString("  ")} — ${c.examName}"
                    setTextColor(
                        when {
                            c.isEmergency -> Color.parseColor("#FF8A80")
                            c.isContrast -> Color.parseColor("#FFD180")
                            else -> Color.parseColor("#E0E0E0")
                        }
                    )
                    textSize = 13.5f
                    setPadding(0, 0, 0, 6)
                }
                card.addView(examView)

                val actionsRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }

                // 1. شير (ضغطة عادية: نسخ وفتح | ضغطة مطولة: نسخ فقط)
                val shareBtn = makeCompactButton("🔗 شير", "#2E7D32", 11f, 2, 8).apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 4 }
                    setOnClickListener {
                        hideKeyboard()
                        text = "..."
                        isEnabled = false
                        uiScope.launch {
                            try {
                                val details = repo.fetchCaseDetails(c.orderId, c.editUrl)
                                val link = details.shareLink
                                if (!link.isNullOrBlank()) {
                                    copyToClipboard("ShareLink", link)
                                    Toast.makeText(this@MainActivity, "تم نسخ وفتح لينك الشير", Toast.LENGTH_SHORT).show()
                                    openPacsUrl(link)
                                } else {
                                    Toast.makeText(this@MainActivity, "مفيش لينك شير للحالة دي", Toast.LENGTH_SHORT).show()
                                }
                            } catch (_: SessionExpiredException) {
                                markSessionExpired()
                            } catch (e: Exception) {
                                Toast.makeText(this@MainActivity, "خطأ: ${e.message}", Toast.LENGTH_SHORT).show()
                            } finally {
                                text = "🔗 شير"
                                isEnabled = true
                            }
                        }
                    }
                    setOnLongClickListener {
                        hideKeyboard()
                        text = "..."
                        isEnabled = false
                        uiScope.launch {
                            try {
                                val details = repo.fetchCaseDetails(c.orderId, c.editUrl)
                                val link = details.shareLink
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
                                text = "🔗 شير"
                                isEnabled = true
                            }
                        }
                        true
                    }
                }

                // 2. واتساب (مع الشكوى والكود)
                val waBtn = makeCompactButton("📲 واتس", "#00695C", 11f, 2, 8).apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 4 }
                    setOnClickListener {
                        hideKeyboard()
                        text = "..."
                        isEnabled = false
                        uiScope.launch {
                            try {
                                val details = repo.fetchCaseDetails(c.orderId, c.editUrl)
                                val link = details.shareLink
                                if (!link.isNullOrBlank()) {
                                    val noteLine = if (!details.visitNote.isNullOrBlank()) "\nالشكوى: ${details.visitNote}" else ""
                                    val msg = "المريض: ${c.patientName}\nكود المريض: ${c.patientId}\nالفحص: ${c.examName}$noteLine\nرابط الأشعة:\n$link"
                                    sendViaWhatsApp(msg)
                                } else {
                                    Toast.makeText(this@MainActivity, "مفيش لينك شير للحالة دي", Toast.LENGTH_SHORT).show()
                                }
                            } catch (_: SessionExpiredException) {
                                markSessionExpired()
                            } catch (e: Exception) {
                                Toast.makeText(this@MainActivity, "خطأ: ${e.message}", Toast.LENGTH_SHORT).show()
                            } finally {
                                text = "📲 واتس"
                                isEnabled = true
                            }
                        }
                    }
                }

                // 3. تفاصيل (السن + الطبيب المحول + وقت الطلب + الشكوى + المستهلكات)
                val detailsBtn = makeCompactButton("📋 تفاصيل", "#5D4037", 11f, 2, 8).apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f).apply { marginEnd = 4 }
                    setOnClickListener {
                        hideKeyboard()
                        text = "..."
                        isEnabled = false
                        uiScope.launch {
                            try {
                                val details = repo.fetchCaseDetails(c.orderId, c.editUrl)
                                showDetailsDialog(c, details)
                            } catch (_: SessionExpiredException) {
                                markSessionExpired()
                            } catch (e: Exception) {
                                Toast.makeText(this@MainActivity, "خطأ: ${e.message}", Toast.LENGTH_SHORT).show()
                            } finally {
                                text = "📋 تفاصيل"
                                isEnabled = true
                            }
                        }
                    }
                }

                // 4. QR
                val qrBtn = makeCompactButton("QR", "#455A64", 11f, 2, 8).apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.7f).apply { marginEnd = 4 }
                    setOnClickListener {
                        hideKeyboard()
                        text = "..."
                        isEnabled = false
                        uiScope.launch {
                            try {
                                val details = repo.fetchCaseDetails(c.orderId, c.editUrl)
                                val link = details.shareLink
                                if (!link.isNullOrBlank()) {
                                    showQrDialog(c.patientName, link)
                                } else {
                                    Toast.makeText(this@MainActivity, "مفيش لينك شير للحالة دي", Toast.LENGTH_SHORT).show()
                                }
                            } catch (_: SessionExpiredException) {
                                markSessionExpired()
                            } catch (e: Exception) {
                                Toast.makeText(this@MainActivity, "خطأ: ${e.message}", Toast.LENGTH_SHORT).show()
                            } finally {
                                text = "QR"
                                isEnabled = true
                            }
                        }
                    }
                }

                // 5. النفيس
                val editBtn = makeCompactButton("✏️ نفيس", "#37474F", 11f, 2, 8).apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener {
                        hideKeyboard()
                        val editFullUrl = if (c.editUrl.startsWith("http")) c.editUrl else "https://omega.alnafis.com${c.editUrl}"
                        openInternalWeb(editFullUrl, "✖ إغلاق والعودة للحالات")
                    }
                }

                actionsRow.addView(shareBtn)
                actionsRow.addView(waBtn)
                actionsRow.addView(detailsBtn)
                actionsRow.addView(qrBtn)
                actionsRow.addView(editBtn)
                card.addView(actionsRow)
            }

            casesContainer.addView(card)
        }
    }
}
