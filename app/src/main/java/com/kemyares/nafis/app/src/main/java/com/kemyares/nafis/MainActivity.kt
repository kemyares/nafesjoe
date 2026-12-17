package com.kemyares.nafis

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var repo: NafisRepository

    private var allCases: List<RadiationCase> = emptyList()
    private var currentModality = "ALL"
    private var currentStatus = 2 // الافتراضي: 2 = غير مؤكدة (حالات جديدة)
    private var currentDaysAgo = 0 // 0 = اليوم، 1 = أمس

    private lateinit var casesContainer: LinearLayout
    private lateinit var statusText: TextView
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var webView: WebView
    private lateinit var webContainer: LinearLayout
    private lateinit var mainPanel: LinearLayout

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
            setPadding(24, 32, 24, 16)
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        statusText = TextView(this).apply {
            text = "حالات جديدة (غير مؤكدة)"
            setTextColor(Color.WHITE)
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val loginBtn = Button(this).apply {
            text = "دخول"
            setBackgroundColor(Color.parseColor("#1E88E5"))
            setTextColor(Color.WHITE)
            setOnClickListener { showLoginWebView() }
        }

        headerRow.addView(statusText)
        headerRow.addView(loginBtn)
        mainPanel.addView(headerRow)

        // صف اختيار الحالة (غير مؤكدة / مؤكدة / الكل) + اليوم/أمس
        val statusRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 12, 0, 8)
        }
        listOf(2 to "جديدة", 1 to "مؤكدة", 0 to "الكل").forEach { (st, label) ->
            val btn = Button(this).apply {
                text = label
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor("#37474F"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = 6
                }
                setOnClickListener {
                    currentStatus = st
                    loadCases()
                }
            }
            statusRow.addView(btn)
        }
        val dayBtn = Button(this).apply {
            text = "اليوم"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#4A148C"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                currentDaysAgo = if (currentDaysAgo == 0) 1 else 0
                text = if (currentDaysAgo == 0) "اليوم" else "أمس"
                loadCases()
            }
        }
        statusRow.addView(dayBtn)
        mainPanel.addView(statusRow)

        // أزرار فلتر الجهاز (الكل / CT / MRI / CR)
        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 4, 0, 12)
        }
        listOf("ALL" to "الكل", "CT" to "CT", "MRI" to "MRI", "CR" to "CR").forEach { (key, label) ->
            val btn = Button(this).apply {
                text = label
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor("#2A2A2A"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = 6
                }
                setOnClickListener {
                    currentModality = key
                    renderCases()
                }
            }
            filterRow.addView(btn)
        }
        mainPanel.addView(filterRow)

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

        // --- شاشة تسجيل الدخول (WebView) مع زرار تأكيد يدوي ---
        webContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val doneLoginBtn = Button(this).apply {
            text = "تم تسجيل الدخول — عرض الحالات"
            setBackgroundColor(Color.parseColor("#2E7D32"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                val cookies = CookieManager.getInstance().getCookie("https://omega.alnafis.com").orEmpty()
                if (cookies.isNotBlank()) {
                    saveCookieAndOpenCases(cookies)
                } else {
                    Toast.makeText(this@MainActivity, "سجل دخول على الموقع الأول", Toast.LENGTH_SHORT).show()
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

        webContainer.addView(doneLoginBtn)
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

    private fun saveCookieAndOpenCases(cookies: String) {
        prefs.edit().putString("session_cookie", cookies).apply()
        webContainer.visibility = View.GONE
        mainPanel.visibility = View.VISIBLE
        scheduleBackgroundSync()
        loadCases()
    }

    private fun showLoginWebView() {
        mainPanel.visibility = View.GONE
        webContainer.visibility = View.VISIBLE
        webView.loadUrl("https://omega.alnafis.com")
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

    private fun loadCases() {
        swipeRefresh.isRefreshing = true
        CoroutineScope(Dispatchers.Main).launch {
            try {
                allCases = repo.fetchCases(status = currentStatus, daysAgo = currentDaysAgo)
                if (currentStatus == 2 && currentDaysAgo == 0) {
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
                Toast.makeText(this@MainActivity, "خطأ في التحديث: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                swipeRefresh.isRefreshing = false
            }
        }
    }

    private fun renderCases() {
        casesContainer.removeAllViews()
        val filtered = if (currentModality == "ALL") allCases else allCases.filter { it.modality == currentModality }
        val statusLabel = when (currentStatus) {
            2 -> "جديدة"
            1 -> "مؤكدة"
            else -> "الكل"
        }
        val dayLabel = if (currentDaysAgo == 0) "اليوم" else "أمس"
        statusText.text = "$statusLabel ($dayLabel): ${filtered.size}"

        if (filtered.isEmpty()) {
            val emptyView = TextView(this).apply {
                text = "لا توجد حالات ($statusLabel) لـ $dayLabel.\nجرب تضغط (أمس) أو (مؤكدة)، أو اسحب للأسفل للتحديث."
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
                setPadding(24, 20, 24, 20)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 16 }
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

            val pacsBtn = Button(this).apply {
                text = "فتح على SonicDICOM"
                setBackgroundColor(Color.parseColor("#2E7D32"))
                setTextColor(Color.WHITE)
                setOnClickListener {
                    val pacsUrl = "https://pacs.omegascaneg.com/"
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(pacsUrl)))
                }
            }

            card.addView(title)
            card.addView(exam)
            card.addView(pacsBtn)
            casesContainer.addView(card)
        }
    }
}
