package com.kemyares.nafis

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var repo: NafisRepository

    private var allCases: List<RadiationCase> = emptyList()
    private var currentModality = "ALL"
    private var currentStatus = 2 // 2 = جديدة (غير مؤكدة)
    private var selectedCal: Calendar = Calendar.getInstance()
    private var searchQuery = ""
    private var isPacsWebMode = false

    private lateinit var casesContainer: LinearLayout
    private lateinit var statsText: TextView
    private lateinit var dateBtn: Button
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var webView: WebView
    private lateinit var webContainer: LinearLayout
    private lateinit var webActionBtn: Button
    private lateinit var mainPanel: LinearLayout

    // تحديث تلقائي كل 60 ثانية أثناء فتح التطبيق
    private val autoRefreshHandler = Handler(Looper.getMainLooper())
    private val autoRefreshRunnable = object : Runnable {
        override fun run() {
            if (mainPanel.visibility == View.VISIBLE && !prefs.getString("session_cookie", "").isNullOrBlank()) {
                loadCases(silent = true)
            }
            autoRefreshHandler.postDelayed(this, 60_000L)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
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

        // --- لوحة الحالات الرئيسية ---
        mainPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setPadding(20, 28, 20, 12)
        }

        // 1. الشريط العلوي: العنوان + الإعدادات + تسجيل الدخول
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

        val settingsBtn = Button(this).apply {
            text = "⚙️"
            setBackgroundColor(Color.parseColor("#2A2A2A"))
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = 8
            }
            setOnClickListener { showSettingsDialog() }
        }

        val loginBtn = Button(this).apply {
            text = "دخول"
            setBackgroundColor(Color.parseColor("#1E88E5"))
            setTextColor(Color.WHITE)
            setOnClickListener { showLoginWebView() }
        }

        headerRow.addView(appTitle)
        headerRow.addView(settingsBtn)
        headerRow.addView(loginBtn)
        mainPanel.addView(headerRow)

        // 2. صف التاريخ: سهم يوم سابق + زرار التقويم + سهم يوم تالي
        val dateRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 12, 0, 8)
        }

        val prevDayBtn = Button(this).apply {
            text = "◀"
            setBackgroundColor(Color.parseColor("#2A2A2A"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                selectedCal.add(Calendar.DAY_OF_YEAR, -1)
                updateDateButtonText()
                loadCases()
            }
        }

        dateBtn = Button(this).apply {
            setBackgroundColor(Color.parseColor("#4A148C"))
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = 8
                marginEnd = 8
            }
            setOnClickListener { openDatePicker() }
        }
        updateDateButtonText()

        val nextDayBtn = Button(this).apply {
            text = "▶"
            setBackgroundColor(Color.parseColor("#2A2A2A"))
            setTextColor(Color.WHITE)
            setOnClickListener {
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
            setPadding(0, 4, 0, 8)
        }

        val statusOptions = listOf("جديدة (غير مؤكدة)" to 2, "مؤكدة" to 1, "الكل" to 0)
        val statusSpinner = Spinner(this).apply {
            setBackgroundColor(Color.parseColor("#263238"))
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
                        currentStatus = newStatus
                        loadCases()
                    }
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }

        val modalityOptions = listOf("كل الأجهزة" to "ALL", "CT (مقطعية)" to "CT", "MRI (رنين)" to "MRI", "CR (عادية)" to "CR")
        val modalitySpinner = Spinner(this).apply {
            setBackgroundColor(Color.parseColor("#263238"))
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
        val searchBox = EditText(this).apply {
            hint = "بحث بالاسم أو الكود أو نوع الفحص..."
            setHintTextColor(Color.parseColor("#888888"))
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#1E1E1E"))
            setPadding(24, 18, 24, 18)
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

        // 5. شريط إحصائيات الشيفت
        statsText = TextView(this).apply {
            text = "جاري التحميل..."
            setTextColor(Color.parseColor("#B0BEC5"))
            textSize = 13f
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#1A1A1A"))
            setPadding(12, 10, 12, 10)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 10 }
        }
        mainPanel.addView(statsText)

        // 6. قائمة الحالات مع السحب للتحديث
        swipeRefresh = SwipeRefreshLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            setOnRefreshListener { loadCases() }
        }

        val scrollView = ScrollView(this)
        casesContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scrollView.addView(casesContainer)
        swipeRefresh.addView(scrollView)
        mainPanel.addView(swipeRefresh)

        // --- شاشة WebView (لتسجيل الدخول أو فتح PACS داخليًا) ---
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
            setBackgroundColor(Color.parseColor("#2E7D32"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                if (isPacsWebMode) {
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
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    if (isPacsWebMode) return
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

        if (prefs.getString("session_cookie", "").isNullOrBlank()) {
            showLoginWebView()
        } else {
            scheduleBackgroundSync()
            loadCases()
        }
    }

    override fun onResume() {
        super.onResume()
        autoRefreshHandler.postDelayed(autoRefreshRunnable, 60_000L)
    }

    override fun onPause() {
        super.onPause()
        autoRefreshHandler.removeCallbacks(autoRefreshRunnable)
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
        val notifEnabled = prefs.getBoolean("notifications_enabled", true)
        val notifyModality = prefs.getString("notify_modality", "ALL") ?: "ALL"
        val internalPacs = prefs.getBoolean("internal_pacs", false)

        val items = arrayOf(
            "التنبيهات في الخلفية: ${if (notifEnabled) "مفعّلة 🔔" else "متوقفة 🔕"}",
            "نوع التنبيهات: $notifyModality (اضغط للتغيير)",
            "فتح الـ PACS: ${if (internalPacs) "داخل التطبيق" else "في المتصفح (Chrome)"}"
        )

        AlertDialog.Builder(this)
            .setTitle("إعدادات التطبيق والشيفت")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> {
                        val newVal = !notifEnabled
                        prefs.edit().putBoolean("notifications_enabled", newVal).apply()
                        Toast.makeText(
                            this,
                            if (newVal) "تم تفعيل التنبيهات" else "تم كتم التنبيهات",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    1 -> {
                        val mods = arrayOf("ALL", "CT", "MRI", "CR")
                        val nextIdx = (mods.indexOf(notifyModality) + 1) % mods.size
                        prefs.edit().putString("notify_modality", mods[nextIdx]).apply()
                        Toast.makeText(this, "تنبيهات: ${mods[nextIdx]}", Toast.LENGTH_SHORT).show()
                    }
                    2 -> {
                        val newVal = !internalPacs
                        prefs.edit().putBoolean("internal_pacs", newVal).apply()
                        Toast.makeText(
                            this,
                            if (newVal) "سيتم فتح PACS داخل التطبيق" else "سيتم فتح PACS في المتصفح",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun saveCookieAndOpenCases(cookies: String) {
        prefs.edit().putString("session_cookie", cookies).apply()
        webContainer.visibility = View.GONE
        mainPanel.visibility = View.VISIBLE
        scheduleBackgroundSync()
        loadCases()
    }

    private fun showLoginWebView() {
        isPacsWebMode = false
        webActionBtn.text = "تم تسجيل الدخول — عرض الحالات"
        mainPanel.visibility = View.GONE
        webContainer.visibility = View.VISIBLE
        webView.loadUrl("https://omega.alnafis.com")
    }

    private fun openPacsUrl(url: String) {
        val internalPacs = prefs.getBoolean("internal_pacs", false)
        if (internalPacs) {
            isPacsWebMode = true
            webActionBtn.text = "✖ إغلاق العارض والعودة للحالات"
            mainPanel.visibility = View.GONE
            webContainer.visibility = View.VISIBLE
            webView.loadUrl(url)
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
        if (!silent) swipeRefresh.isRefreshing = true
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val dateStr = selectedDateStr()
                allCases = repo.fetchCases(status = currentStatus, dateStr = dateStr)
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
            } catch (e: Exception) {
                if (!silent) {
                    Toast.makeText(this@MainActivity, "خطأ في التحديث: ${e.message}", Toast.LENGTH_LONG).show()
                }
            } finally {
                swipeRefresh.isRefreshing = false
            }
        }
    }

    private fun renderCases() {
        casesContainer.removeAllViews()

        // تحديث عدّادات الشيفت
        val ctCount = allCases.count { it.modality == "CT" }
        val mriCount = allCases.count { it.modality == "MRI" }
        val crCount = allCases.count { it.modality == "CR" }
        statsText.text = "الكل: ${allCases.size}  |  CT: $ctCount  |  MRI: $mriCount  |  CR: $crCount"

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

        for (c in filtered) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.parseColor("#1E1E1E"))
                setPadding(20, 18, 20, 18)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 14 }
            }

            val title = TextView(this).apply {
                text = "[${c.modality}]  ${c.patientId} - ${c.patientName}"
                setTextColor(Color.parseColor("#90CAF9"))
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
            }

            val exam = TextView(this).apply {
                text = c.examName
                setTextColor(Color.parseColor("#E0E0E0"))
                textSize = 14f
                setPadding(0, 6, 0, 12)
            }

            val actionsRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }

            // 1. فتح PACS بالكود
            val openViewerBtn = Button(this).apply {
                text = "كود: ${c.patientId}"
                textSize = 12f
                setBackgroundColor(Color.parseColor("#1565C0"))
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = 6
                }
                setOnClickListener {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("PatientID", c.patientId))
                    val viewerUrl = "https://pacs.omegascaneg.com/viewer/#/viewer?patientid=${Uri.encode(c.patientId)}"
                    openPacsUrl(viewerUrl)
                }
            }

            // 2. سحب وفتح لينك الشير
            val shareLinkBtn = Button(this).apply {
                text = "لينك الشير"
                textSize = 12f
                setBackgroundColor(Color.parseColor("#2E7D32"))
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = 6
                }
                setOnClickListener {
                    text = "..."
                    isEnabled = false
                    CoroutineScope(Dispatchers.Main).launch {
                        try {
                            val link = repo.fetchShareLink(c.editUrl)
                            if (!link.isNullOrBlank()) {
                                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("ShareLink", link))
                                Toast.makeText(this@MainActivity, "تم نسخ وفتح لينك الشير", Toast.LENGTH_SHORT).show()
                                openPacsUrl(link)
                            } else {
                                Toast.makeText(this@MainActivity, "مفيش لينك شير للحالة دي", Toast.LENGTH_SHORT).show()
                            }
                        } catch (e: Exception) {
                            Toast.makeText(this@MainActivity, "خطأ: ${e.message}", Toast.LENGTH_SHORT).show()
                        } finally {
                            text = "لينك الشير"
                            isEnabled = true
                        }
                    }
                }
            }

            // 3. مشاركة مباشرة على واتساب
            val whatsappBtn = Button(this).apply {
                text = "واتساب"
                textSize = 12f
                setBackgroundColor(Color.parseColor("#00695C"))
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.85f)
                setOnClickListener {
                    text = "..."
                    isEnabled = false
                    CoroutineScope(Dispatchers.Main).launch {
                        try {
                            val link = repo.fetchShareLink(c.editUrl)
                            if (!link.isNullOrBlank()) {
                                val msg = "المريض: ${c.patientName}\nالفحص: ${c.examName}\nرابط الأشعة:\n$link"
                                val waIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, msg)
                                    setPackage("com.whatsapp")
                                }
                                try {
                                    startActivity(waIntent)
                                } catch (e: Exception) {
                                    val fallback = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, msg)
                                    }
                                    startActivity(Intent.createChooser(fallback, "مشاركة رابط الأشعة"))
                                }
                            } else {
                                Toast.makeText(this@MainActivity, "مفيش لينك شير للحالة دي", Toast.LENGTH_SHORT).show()
                            }
                        } catch (e: Exception) {
                            Toast.makeText(this@MainActivity, "خطأ: ${e.message}", Toast.LENGTH_SHORT).show()
                        } finally {
                            text = "واتساب"
                            isEnabled = true
                        }
                    }
                }
            }

            actionsRow.addView(openViewerBtn)
            actionsRow.addView(shareLinkBtn)
            actionsRow.addView(whatsappBtn)

            card.addView(title)
            card.addView(exam)
            card.addView(actionsRow)
            casesContainer.addView(card)
        }
    }
}
