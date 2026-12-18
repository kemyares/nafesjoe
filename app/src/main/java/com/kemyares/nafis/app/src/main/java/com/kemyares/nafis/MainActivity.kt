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
import android.graphics.Bitmap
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
    private var currentStatus = 2
    private var selectedCal: Calendar = Calendar.getInstance()
    private var searchQuery = ""
    private var isExternalWebMode = false
    private var loadJob: Job? = null

    private lateinit var casesContainer: LinearLayout
    private lateinit var statsText: TextView
    private lateinit var dateBtn: Button
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var webView: WebView
    private lateinit var webContainer: LinearLayout
    private lateinit var webActionBtn: Button
    private lateinit var mainPanel: LinearLayout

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

        mainPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setPadding(20, 28, 20, 12)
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

        val settingsBtn = Button(this).apply {
            text = "⚙️"
            setBackgroundColor(Color.parseColor("#2A2A2A"))
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = 8 }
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

        // 2. صف التاريخ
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
            setPadding(24, 16, 24, 16)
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

        // 6. قائمة الحالات
        swipeRefresh = SwipeRefreshLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            setOnRefreshListener {
                repo.clearCache()
                loadCases()
            }
        }

        val scrollView = ScrollView(this)
        casesContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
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
        val liveShift = prefs.getBoolean("live_shift_enabled", false)
        val notifEnabled = prefs.getBoolean("notifications_enabled", true)
        val notifyModality = prefs.getString("notify_modality", "ALL") ?: "ALL"
        val internalPacs = prefs.getBoolean("internal_pacs", false)

        val items = arrayOf(
            "وضع الشيفت المباشر (فحص كل دقيقة): ${if (liveShift) "شغال 🟢" else "متوقف ⚪"}",
            "التنبيهات في الخلفية: ${if (notifEnabled) "مفعّلة 🔔" else "متوقفة 🔕"}",
            "نوع التنبيهات: $notifyModality (اضغط للتغيير)",
            "فتح الـ PACS: ${if (internalPacs) "داخل التطبيق" else "في المتصفح (Chrome)"}",
            "📋 نسخ تقرير الشيفت (Shift Report)"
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
                    4 -> copyShiftReport()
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

    private fun copyShiftReport() {
        val totalExams = allCases.size
        val uniquePatients = allCases.map { it.patientId }.distinct().size
        val ctAll = allCases.filter { it.modality == "CT" }
        val ctContrast = ctAll.count { it.isContrast }
        val ctPlain = ctAll.size - ctContrast
        val mriCount = allCases.count { it.modality == "MRI" }
        val crCount = allCases.count { it.modality == "CR" }
        val statusLabel = when (currentStatus) {
            2 -> "جديدة (غير مؤكدة)"
            1 -> "مؤكدة"
            else -> "الكل"
        }

        val report = """
            تقرير حالات الأشعة (${selectedDateStr()})
            الحالة: $statusLabel
            --------------------
            إجمالي الفحوصات: $totalExams
            عدد المرضى: $uniquePatients
            CT (مقطعية): ${ctAll.size} (بصبغة: $ctContrast | بدون: $ctPlain)
            MRI (رنين): $mriCount
            CR (عادية): $crCount
        """.trimIndent()

        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("ShiftReport", report))
        Toast.makeText(this, "تم نسخ تقرير الشيفت للحافظة", Toast.LENGTH_SHORT).show()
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
        prefs.edit().putString("session_cookie", cookies).apply()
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
        loadJob = CoroutineScope(Dispatchers.Main).launch {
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
                if (!silent && e !is kotlinx.coroutines.CancellationException) {
                    Toast.makeText(this@MainActivity, "خطأ في التحديث: ${e.message}", Toast.LENGTH_LONG).show()
                }
            } finally {
                swipeRefresh.isRefreshing = false
            }
        }
    }

    private fun renderCases() {
        casesContainer.removeAllViews()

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

        val groupedByPatient = filtered.groupBy { it.patientId }

        for ((patientId, patientCases) in groupedByPatient) {
            val first = patientCases.first()
            val hasContrast = patientCases.any { it.isContrast }
            val hasEmergency = patientCases.any { it.isEmergency }

            val cardBg = when {
                hasEmergency -> "#2D1618"
                hasContrast -> "#2A2112"
                else -> "#1E1E1E"
            }

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.parseColor(cardBg))
                setPadding(20, 18, 20, 18)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 16 }
            }

            val patientHeader = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val patientTitle = TextView(this).apply {
                val countTag = if (patientCases.size > 1) " (${patientCases.size} فحوصات)" else ""
                text = "${first.patientName}\nكود: $patientId$countTag"
                setTextColor(Color.parseColor("#90CAF9"))
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }

            val openPacsBtn = Button(this).apply {
                text = "PACS: $patientId"
                textSize = 12f
                setBackgroundColor(Color.parseColor("#1565C0"))
                setTextColor(Color.WHITE)
                setOnClickListener {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("PatientID", patientId))
                    val viewerUrl = "https://pacs.omegascaneg.com/viewer/#/viewer?patientid=${Uri.encode(patientId)}"
                    openPacsUrl(viewerUrl)
                }
            }

            patientHeader.addView(patientTitle)
            patientHeader.addView(openPacsBtn)
            card.addView(patientHeader)

            for (c in patientCases) {
                val divider = View(this).apply {
                    setBackgroundColor(Color.parseColor("#333333"))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 2).apply {
                        topMargin = 12
                        bottomMargin = 10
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
                    textSize = 14f
                    setPadding(0, 0, 0, 6)
                }
                card.addView(examView)

                // نص الشكوى (يظهر فقط عند الضغط على زرار "شكوى")
                val noteView = TextView(this).apply {
                    visibility = View.GONE
                    setTextColor(Color.parseColor("#A5D6A7"))
                    textSize = 13f
                    setPadding(0, 0, 0, 8)
                }
                card.addView(noteView)

                val actionsRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }

                // 1. لينك الشير
                val shareBtn = Button(this).apply {
                    text = "شير"
                    textSize = 11f
                    setPadding(4, 0, 4, 0)
                    setBackgroundColor(Color.parseColor("#2E7D32"))
                    setTextColor(Color.WHITE)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 4 }
                    setOnClickListener {
                        text = "..."
                        isEnabled = false
                        CoroutineScope(Dispatchers.Main).launch {
                            try {
                                val details = repo.fetchCaseDetails(c.orderId, c.editUrl)
                                val link = details.shareLink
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
                                text = "شير"
                                isEnabled = true
                            }
                        }
                    }
                }

                // 2. واتساب (مع الشكوى والكود)
                val waBtn = Button(this).apply {
                    text = "واتس"
                    textSize = 11f
                    setPadding(4, 0, 4, 0)
                    setBackgroundColor(Color.parseColor("#00695C"))
                    setTextColor(Color.WHITE)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 4 }
                    setOnClickListener {
                        text = "..."
                        isEnabled = false
                        CoroutineScope(Dispatchers.Main).launch {
                            try {
                                val details = repo.fetchCaseDetails(c.orderId, c.editUrl)
                                val link = details.shareLink
                                if (!link.isNullOrBlank()) {
                                    val noteLine = if (!details.visitNote.isNullOrBlank()) "\nالشكوى: ${details.visitNote}" else ""
                                    val msg = "المريض: ${c.patientName}\nكود المريض: ${c.patientId}\nالفحص: ${c.examName}$noteLine\nرابط الأشعة:\n$link"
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
                                        startActivity(Intent.createChooser(fallback, "مشاركة رابط الأشعة"))
                                    }
                                } else {
                                    Toast.makeText(this@MainActivity, "مفيش لينك شير للحالة دي", Toast.LENGTH_SHORT).show()
                                }
                            } catch (e: Exception) {
                                Toast.makeText(this@MainActivity, "خطأ: ${e.message}", Toast.LENGTH_SHORT).show()
                            } finally {
                                text = "واتس"
                                isEnabled = true
                            }
                        }
                    }
                }

                // 3. زرار الشكوى (يسحبها عند الطلب فقط)
                val noteBtn = Button(this).apply {
                    text = "شكوى"
                    textSize = 11f
                    setPadding(4, 0, 4, 0)
                    setBackgroundColor(Color.parseColor("#5D4037"))
                    setTextColor(Color.WHITE)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 4 }
                    setOnClickListener {
                        text = "..."
                        isEnabled = false
                        CoroutineScope(Dispatchers.Main).launch {
                            try {
                                val details = repo.fetchCaseDetails(c.orderId, c.editUrl)
                                if (!details.visitNote.isNullOrBlank()) {
                                    noteView.text = "📝 الشكوى: ${details.visitNote}"
                                    noteView.visibility = View.VISIBLE
                                } else {
                                    Toast.makeText(this@MainActivity, "لا توجد شكوى مسجلة لهذه الحالة", Toast.LENGTH_SHORT).show()
                                }
                            } catch (e: Exception) {
                                Toast.makeText(this@MainActivity, "خطأ: ${e.message}", Toast.LENGTH_SHORT).show()
                            } finally {
                                text = "شكوى"
                                isEnabled = true
                            }
                        }
                    }
                }

                // 4. QR
                val qrBtn = Button(this).apply {
                    text = "QR"
                    textSize = 11f
                    setPadding(4, 0, 4, 0)
                    setBackgroundColor(Color.parseColor("#455A64"))
                    setTextColor(Color.WHITE)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f).apply { marginEnd = 4 }
                    setOnClickListener {
                        text = "..."
                        isEnabled = false
                        CoroutineScope(Dispatchers.Main).launch {
                            try {
                                val details = repo.fetchCaseDetails(c.orderId, c.editUrl)
                                val link = details.shareLink
                                if (!link.isNullOrBlank()) {
                                    showQrDialog(c.patientName, link)
                                } else {
                                    Toast.makeText(this@MainActivity, "مفيش لينك شير للحالة دي", Toast.LENGTH_SHORT).show()
                                }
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
                val editBtn = Button(this).apply {
                    text = "النفيس"
                    textSize = 11f
                    setPadding(4, 0, 4, 0)
                    setBackgroundColor(Color.parseColor("#37474F"))
                    setTextColor(Color.WHITE)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener {
                        val editFullUrl = if (c.editUrl.startsWith("http")) c.editUrl else "https://omega.alnafis.com${c.editUrl}"
                        openInternalWeb(editFullUrl, "✖ إغلاق والعودة للحالات")
                    }
                }

                actionsRow.addView(shareBtn)
                actionsRow.addView(waBtn)
                actionsRow.addView(noteBtn)
                actionsRow.addView(qrBtn)
                actionsRow.addView(editBtn)
                card.addView(actionsRow)
            }

            casesContainer.addView(card)
        }
    }
}
