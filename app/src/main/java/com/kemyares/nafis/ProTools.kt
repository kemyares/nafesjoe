package com.kemyares.nafis

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

object ProTools {

    private val pingClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    private fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    private fun roundedBg(ctx: Context, fillHex: String, radiusDp: Float = 10f, strokeHex: String? = null): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusDp * ctx.resources.displayMetrics.density
            setColor(Color.parseColor(fillHex))
            if (strokeHex != null) setStroke(dp(ctx, 1).coerceAtLeast(1), Color.parseColor(strokeHex))
        }
    }

    private fun createSheet(ctx: Context, title: String, subtitle: String? = null): Pair<BottomSheetDialog, LinearLayout> {
        val dialog = BottomSheetDialog(ctx)
        val density = ctx.resources.displayMetrics.density
        val scroll = ScrollView(ctx).apply { isVerticalScrollBarEnabled = false }
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                val r = 18f * density
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                setColor(Color.parseColor("#161B22"))
            }
            setPadding(dp(ctx, 16), dp(ctx, 10), dp(ctx, 16), dp(ctx, 18))
        }
        box.addView(View(ctx).apply {
            background = roundedBg(ctx, "#3B4452", 3f)
            layoutParams = LinearLayout.LayoutParams(dp(ctx, 40), dp(ctx, 4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(ctx, 10)
            }
        })
        box.addView(TextView(ctx).apply {
            text = title
            setTextColor(Color.parseColor("#F0F6FC"))
            textSize = 15.5f
            typeface = Typeface.DEFAULT_BOLD
        })
        if (!subtitle.isNullOrBlank()) {
            box.addView(TextView(ctx).apply {
                text = subtitle
                setTextColor(Color.parseColor("#8B949E"))
                textSize = 11.5f
                setPadding(0, dp(ctx, 2), 0, dp(ctx, 10))
            })
        } else {
            box.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(ctx, 10)) })
        }
        scroll.addView(box)
        dialog.setContentView(scroll)
        dialog.setOnShowListener {
            dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                ?.setBackgroundColor(Color.TRANSPARENT)
        }
        return dialog to box
    }

    // --- 1. مؤشر حالة السيرفرات (Server Status) ---
    data class PingResult(val ok: Boolean, val ms: Long, val code: Int)

    private suspend fun pingUrl(url: String): PingResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val req = Request.Builder().url(url).head().build()
            pingClient.newCall(req).execute().use { res ->
                val elapsed = System.currentTimeMillis() - start
                PingResult(ok = res.code in 200..499, ms = elapsed, code = res.code)
            }
        } catch (_: Exception) {
            try {
                val req = Request.Builder().url(url).get().build()
                pingClient.newCall(req).execute().use { res ->
                    val elapsed = System.currentTimeMillis() - start
                    PingResult(ok = res.code in 200..499, ms = elapsed, code = res.code)
                }
            } catch (_: Exception) {
                PingResult(ok = false, ms = System.currentTimeMillis() - start, code = 0)
            }
        }
    }

    fun showServerStatusSheet(ctx: Context, scope: CoroutineScope) {
        val (dialog, box) = createSheet(ctx, "حالة السيرفرات وسرعة الاستجابة", "اختبار مباشر لاتصال النفيس والـ PACS")

        fun makeServerRow(name: String): Pair<LinearLayout, TextView> {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = roundedBg(ctx, "#1C222B", 10f, "#2B333E")
                setPadding(dp(ctx, 12), dp(ctx, 12), dp(ctx, 12), dp(ctx, 12))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(ctx, 8)
                }
            }
            row.addView(TextView(ctx).apply {
                text = name
                setTextColor(Color.parseColor("#F0F6FC"))
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            val statusTv = TextView(ctx).apply {
                text = "جاري الفحص..."
                setTextColor(Color.parseColor("#8B949E"))
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
            }
            row.addView(statusTv)
            return row to statusTv
        }

        val (nafisRow, nafisTv) = makeServerRow("سيرفر النفيس (omega.alnafis.com)")
        val (pacsRow, pacsTv) = makeServerRow("سيرفر PACS (pacs.omegascaneg.com)")
        box.addView(nafisRow)
        box.addView(pacsRow)

        fun applyStatus(tv: TextView, res: PingResult) {
            when {
                !res.ok -> {
                    tv.text = "🔴 غير متصل"
                    tv.setTextColor(Color.parseColor("#FF9492"))
                }
                res.ms <= 800 -> {
                    tv.text = "🟢 ممتاز (${res.ms} ms)"
                    tv.setTextColor(Color.parseColor("#56D364"))
                }
                res.ms <= 2000 -> {
                    tv.text = "🟡 متوسط (${res.ms} ms)"
                    tv.setTextColor(Color.parseColor("#F2CC60"))
                }
                else -> {
                    tv.text = "🟠 بطيء (${res.ms} ms)"
                    tv.setTextColor(Color.parseColor("#FF9492"))
                }
            }
        }

        fun runChecks() {
            nafisTv.text = "جاري الفحص..."; nafisTv.setTextColor(Color.parseColor("#8B949E"))
            pacsTv.text = "جاري الفحص..."; pacsTv.setTextColor(Color.parseColor("#8B949E"))
            scope.launch {
                val r1 = pingUrl("https://omega.alnafis.com")
                applyStatus(nafisTv, r1)
            }
            scope.launch {
                val r2 = pingUrl("https://pacs.omegascaneg.com")
                applyStatus(pacsTv, r2)
            }
        }

        val retestBtn = TextView(ctx).apply {
            text = "🔄 إعادة الفحص"
            setTextColor(Color.WHITE)
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = roundedBg(ctx, "#1F6FEB", 9f)
            setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(ctx, 4)
            }
            setOnClickListener { runChecks() }
        }
        box.addView(retestBtn)

        runChecks()
        dialog.show()
    }

    // --- 2. تصدير التقرير كصورة احترافية (Report Card Image) ---
    fun shareReportAsImage(ctx: Context, title: String, subtitle: String, bodyText: String) {
        try {
            val cleanBody = bodyText.replace("*", "").replace("\u200F", "")
            val width = 1080
            val pad = 64
            val contentWidth = width - pad * 2

            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F0F6FC")
                textSize = 36f
                typeface = Typeface.DEFAULT
            }

            val bodyLayout = StaticLayout.Builder
                .obtain(cleanBody, 0, cleanBody.length, bodyPaint, contentWidth - 48)
                .setAlignment(Layout.Alignment.ALIGN_OPPOSITE)
                .setLineSpacing(14f, 1.0f)
                .setIncludePad(true)
                .build()

            val headerHeight = 190
            val footerHeight = 90
            val cardTop = headerHeight + 20
            val cardHeight = bodyLayout.height + 76
            val totalHeight = cardTop + cardHeight + footerHeight

            val bmp = Bitmap.createBitmap(width, totalHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)

            // خلفية داكنة فاخرة
            canvas.drawColor(Color.parseColor("#0D1117"))

            // شريط علوي أزرق رفيع
            val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1F6FEB") }
            canvas.drawRect(0f, 0f, width.toFloat(), 14f, accentPaint)

            // العنوان والتاريخ
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F0F6FC")
                textSize = 48f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.RIGHT
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#79C0FF")
                textSize = 30f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText(title, (width - pad).toFloat(), 96f, titlePaint)
            canvas.drawText(subtitle, (width - pad).toFloat(), 148f, subPaint)

            // كارت المحتوى
            val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#161B22") }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#2B333E")
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
            val rect = RectF(pad.toFloat(), cardTop.toFloat(), (width - pad).toFloat(), (cardTop + cardHeight).toFloat())
            canvas.drawRoundRect(rect, 28f, 28f, cardPaint)
            canvas.drawRoundRect(rect, 28f, 28f, borderPaint)

            // رسم نص التقرير
            canvas.save()
            canvas.translate((pad + 24).toFloat(), (cardTop + 38).toFloat())
            bodyLayout.draw(canvas)
            canvas.restore()

            // تذييل احترافي
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#6E7681")
                textSize = 26f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Nafis Monitor • Radiology Department", width / 2f, (totalHeight - 34).toFloat(), footerPaint)

            val dir = File(ctx.cacheDir, "reports").apply { mkdirs() }
            val outFile = File(dir, "nafis_report_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { fos ->
                bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }

            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", outFile)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(Intent.createChooser(shareIntent, "مشاركة صورة التقرير"))
        } catch (e: Exception) {
            Toast.makeText(ctx, "خطأ في إنشاء الصورة: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun shareReportAsCsv(ctx: Context, dateStr: String, cases: List<RadiationCase>) {
        try {
            val sb = StringBuilder()
            // UTF-8 BOM so Microsoft Excel renders Arabic text correctly
            sb.append('\uFEFF')
            sb.appendLine("Order ID,Patient ID,Patient Name,Modality,Exam Name,Contrast,Emergency,3D")
            for (c in cases) {
                val safeName = c.patientName.replace("\"", "\"\"")
                val safeExam = c.examName.replace("\"", "\"\"")
                sb.appendLine("\"${c.orderId}\",\"${c.patientId}\",\"$safeName\",\"${c.modality}\",\"$safeExam\",\"${if (c.isContrast) "Yes" else "No"}\",\"${if (c.isEmergency) "Yes" else "No"}\",\"${if (c.is3D) "Yes" else "No"}\"")
            }
            val dir = File(ctx.cacheDir, "reports").apply { mkdirs() }
            val safeDate = dateStr.replace("/", "-")
            val outFile = File(dir, "nafis_report_$safeDate.csv")
            outFile.writeText(sb.toString(), Charsets.UTF_8)

            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", outFile)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(Intent.createChooser(shareIntent, "تصدير تقرير الشيفت (Excel / CSV)"))
        } catch (e: Exception) {
            Toast.makeText(ctx, "خطأ في إنشاء ملف Excel/CSV: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun shareReportAsPdf(ctx: Context, title: String, subtitle: String, reportText: String) {
        try {
            val pdf = android.graphics.pdf.PdfDocument()
            val pageWidth = 595
            val pageHeight = 842
            val pageInfo = android.graphics.pdf.PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
            var page = pdf.startPage(pageInfo)
            var canvas = page.canvas

            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A") }
            canvas.drawRect(0f, 0f, pageWidth.toFloat(), 88f, headerPaint)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 20f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.RIGHT
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#94A3B8")
                textSize = 12f
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText(title, pageWidth - 28f, 40f, titlePaint)
            canvas.drawText(subtitle, pageWidth - 28f, 64f, subPaint)

            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#111827")
                textSize = 12.5f
                textAlign = Paint.Align.RIGHT
            }
            val cleanLines = reportText.replace("*", "").split("\n")
            var y = 120f
            for (line in cleanLines) {
                if (y > pageHeight - 50f) {
                    pdf.finishPage(page)
                    val nextInfo = android.graphics.pdf.PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pdf.pages.size + 1).create()
                    page = pdf.startPage(nextInfo)
                    canvas = page.canvas
                    y = 48f
                }
                canvas.drawText(line, pageWidth - 28f, y, bodyPaint)
                y += 20f
            }

            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                textSize = 10f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Nafis Monitor • Radiology Department", pageWidth / 2f, pageHeight - 24f, footerPaint)
            pdf.finishPage(page)

            val dir = File(ctx.cacheDir, "reports").apply { mkdirs() }
            val outFile = File(dir, "nafis_report_${System.currentTimeMillis()}.pdf")
            FileOutputStream(outFile).use { fos -> pdf.writeTo(fos) }
            pdf.close()

            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", outFile)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(Intent.createChooser(shareIntent, "مشاركة تقرير الشيفت (PDF)"))
        } catch (e: Exception) {
            Toast.makeText(ctx, "خطأ في إنشاء ملف PDF: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun fmtPct(count: Int, total: Int): String {
        if (total <= 0 || count <= 0) return "0%"
        val pct = (count * 100.0) / total
        return if (pct >= 10.0 && pct % 1.0 == 0.0) {
            "${pct.toInt()}%"
        } else {
            String.format(Locale.ENGLISH, "%.1f%%", pct)
        }
    }

    private class DonutChartView(
        ctx: Context,
        private val slices: List<Triple<String, Int, String>>,
        private val centerTop: String,
        private val centerBottom: String
    ) : View(ctx) {
        private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.BUTT
        }
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.parseColor("#2B333E")
        }
        private val topPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F0F6FC")
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        private val botPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8B949E")
            textAlign = Paint.Align.CENTER
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val size = minOf(width, height).toFloat()
            if (size <= 0f) return
            val stroke = size * 0.16f
            arcPaint.strokeWidth = stroke
            bgPaint.strokeWidth = stroke
            val pad = stroke / 2f + 4f
            val cx = width / 2f
            val cy = height / 2f
            val r = (size / 2f) - pad
            val rect = RectF(cx - r, cy - r, cx + r, cy + r)

            val total = slices.sumOf { it.second }
            if (total <= 0) {
                canvas.drawArc(rect, 0f, 360f, false, bgPaint)
            } else {
                var startAngle = -90f
                for ((_, value, hex) in slices) {
                    if (value <= 0) continue
                    val sweep = (value.toFloat() / total.toFloat()) * 360f
                    arcPaint.color = Color.parseColor(hex)
                    canvas.drawArc(rect, startAngle, sweep.coerceAtLeast(1.5f), false, arcPaint)
                    startAngle += sweep
                }
            }
            topPaint.textSize = size * 0.18f
            botPaint.textSize = size * 0.095f
            canvas.drawText(centerTop, cx, cy + size * 0.02f, topPaint)
            canvas.drawText(centerBottom, cx, cy + size * 0.16f, botPaint)
        }
    }

    private fun shareAnalyticsAsPdf(
        ctx: Context,
        periodLabel: String,
        statusLabel: String,
        modLabel: String,
        metricLabel: String,
        kpiItems: List<Triple<String, String, String>>,
        modalitySlices: List<Triple<String, Int, String>>,
        featureBars: List<Triple<String, Int, String>>,
        trendPoints: List<Triple<String, Int, Boolean>>,
        groupedExams: List<Map.Entry<String, Int>>,
        totalForExams: Int,
        allMetricSeries: List<Triple<String, String, List<Triple<String, Int, Boolean>>>> = emptyList(),
        weekdayPoints: List<Pair<String, Int>> = emptyList()
    ) {
        try {
            val pdf = android.graphics.pdf.PdfDocument()
            val pageW = 595
            val pageH = 842
            val year = Calendar.getInstance().get(Calendar.YEAR)
            val nowStr = SimpleDateFormat("dd-MM-yyyy  HH:mm", Locale.ENGLISH).format(Date())

            fun drawFooter(canvas: Canvas, pageNum: Int) {
                val lineP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#CBD5E1")
                    strokeWidth = 0.8f
                }
                canvas.drawLine(28f, pageH - 42f, pageW - 28f, pageH - 42f, lineP)
                val footP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#475569")
                    textSize = 9.5f
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText(
                    "© $year Nafis Monitor • Kemyares — جميع الحقوق محفوظة  |  صفحة $pageNum",
                    pageW / 2f,
                    pageH - 22f,
                    footP
                )
            }

            // ===== الصفحة 1: الغلاف + KPI + الرسوم البيانية =====
            var pageNum = 1
            var page = pdf.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
            var canvas = page.canvas

            // خلفية رأس احترافية
            val headerP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A") }
            canvas.drawRect(0f, 0f, pageW.toFloat(), 110f, headerP)
            val accentP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#10B981") }
            canvas.drawRect(0f, 104f, pageW.toFloat(), 110f, accentP)

            // شعار التطبيق
            val logoBox = RectF(26f, 22f, 88f, 84f)
            try {
                val d = ctx.applicationInfo.loadIcon(ctx.packageManager)
                val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
                val bc = Canvas(bmp)
                d.setBounds(0, 0, 128, 128)
                d.draw(bc)
                val bgLogo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
                canvas.drawRoundRect(RectF(logoBox.left - 3f, logoBox.top - 3f, logoBox.right + 3f, logoBox.bottom + 3f), 14f, 14f, bgLogo)
                canvas.drawBitmap(bmp, null, logoBox, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                bmp.recycle()
            } catch (_: Exception) {
                val fallbackBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1F6FEB") }
                canvas.drawRoundRect(logoBox, 12f, 12f, fallbackBg)
                val nmP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 24f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText("NM", logoBox.centerX(), logoBox.centerY() + 8f, nmP)
            }

            val titleP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 22f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.RIGHT
            }
            val subP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#94A3B8")
                textSize = 11.5f
                textAlign = Paint.Align.RIGHT
            }
            val metaP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#34D399")
                textSize = 10.5f
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText("Nafis Monitor — تقرير التحليلات المتقدم", pageW - 26f, 40f, titleP)
            canvas.drawText("المدة: $periodLabel  |  الحالة: $statusLabel  |  الجهاز: $modLabel", pageW - 26f, 64f, subP)
            canvas.drawText("المقياس: $metricLabel  •  تاريخ التقرير: $nowStr", pageW - 26f, 84f, metaP)

            // بطاقات KPI (4 بطاقات ملوّنة)
            val cardTop = 128f
            val cardGap = 10f
            val cardW = (pageW - 52f - cardGap * 3f) / 4f
            val cardH = 66f
            val kpiCardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F8FAFC") }
            val kpiStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E2E8F0")
                style = Paint.Style.STROKE
                strokeWidth = 1f
            }
            kpiItems.take(4).forEachIndexed { idx, (kTitle, kVal, kColor) ->
                val left = 26f + idx * (cardW + cardGap)
                val rect = RectF(left, cardTop, left + cardW, cardTop + cardH)
                canvas.drawRoundRect(rect, 9f, 9f, kpiCardBg)
                canvas.drawRoundRect(rect, 9f, 9f, kpiStroke)
                val stripeP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(kColor) }
                canvas.drawRoundRect(RectF(left, cardTop, left + cardW, cardTop + 5f), 4f, 4f, stripeP)
                val ktP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#475569")
                    textSize = 9.5f
                    textAlign = Paint.Align.CENTER
                }
                val kvP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor(kColor)
                    textSize = 18f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText(kTitle, rect.centerX(), cardTop + 26f, ktP)
                canvas.drawText(kVal, rect.centerX(), cardTop + 52f, kvP)
            }

            // رسم دائري لتوزيع الأجهزة (Donut Chart)
            val secTitleP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 13.5f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText("توزيع الأجهزة والفحوصات (Donut Chart)", pageW - 26f, 224f, secTitleP)
            val boxRect1 = RectF(26f, 234f, pageW - 26f, 396f)
            canvas.drawRoundRect(boxRect1, 10f, 10f, kpiCardBg)
            canvas.drawRoundRect(boxRect1, 10f, 10f, kpiStroke)

            val modTotal = modalitySlices.sumOf { it.second }.coerceAtLeast(1)
            val donutCx = 122f
            val donutCy = 315f
            val donutR = 54f
            val donutRect = RectF(donutCx - donutR, donutCy - donutR, donutCx + donutR, donutCy + donutR)
            val arcP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 22f
            }
            if (modalitySlices.all { it.second == 0 }) {
                arcP.color = Color.parseColor("#E2E8F0")
                canvas.drawArc(donutRect, 0f, 360f, false, arcP)
            } else {
                var start = -90f
                modalitySlices.forEach { (_, cnt, hex) ->
                    if (cnt <= 0) return@forEach
                    val sweep = (cnt.toFloat() / modTotal.toFloat()) * 360f
                    arcP.color = Color.parseColor(hex)
                    canvas.drawArc(donutRect, start, sweep, false, arcP)
                    start += sweep
                }
            }
            val centerNumP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 18f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
            val centerLblP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                textSize = 9.5f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("${modalitySlices.sumOf { it.second }}", donutCx, donutCy + 2f, centerNumP)
            canvas.drawText("إجمالي", donutCx, donutCy + 16f, centerLblP)

            var ly = 262f
            modalitySlices.forEach { (lbl, cnt, hex) ->
                val pctF = (cnt * 100f) / modTotal
                val dotP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(hex) }
                canvas.drawRoundRect(RectF(pageW - 52f, ly - 9f, pageW - 40f, ly + 3f), 3f, 3f, dotP)
                val lP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#1E293B")
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.RIGHT
                }
                val vP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor(hex)
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.LEFT
                }
                canvas.drawText(lbl, pageW - 60f, ly + 1f, lP)
                canvas.drawText("$cnt (${fmtPct(cnt, modTotal)})", 215f, ly + 1f, vP)
                // شريط صغير
                val barBgP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E2E8F0") }
                canvas.drawRoundRect(RectF(275f, ly - 5f, 415f, ly + 2f), 3f, 3f, barBgP)
                val fillW = (140f * pctF / 100f).coerceAtLeast(if (cnt > 0) 4f else 0f)
                if (fillW > 0f) {
                    canvas.drawRoundRect(RectF(275f, ly - 5f, 275f + fillW, ly + 2f), 3f, 3f, dotP)
                }
                ly += 27f
            }

            // خصائص الحالات (صبغة / أمبول / طوارئ / 3D)
            canvas.drawText("خصائص الفحوصات (صبغة • أمبول • طوارئ • 3D)", pageW - 26f, 424f, secTitleP)
            val boxRect2 = RectF(26f, 434f, pageW - 26f, 526f)
            canvas.drawRoundRect(boxRect2, 10f, 10f, kpiCardBg)
            canvas.drawRoundRect(boxRect2, 10f, 10f, kpiStroke)
            val fMax = (featureBars.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
            val fW = (pageW - 84f) / featureBars.size.coerceAtLeast(1)
            featureBars.forEachIndexed { idx, (lbl, cnt, hex) ->
                val x = 42f + idx * fW
                val fBarBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E2E8F0") }
                val fBarP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(hex) }
                val barAreaW = fW - 18f
                val fillW = ((cnt.toFloat() / fMax.toFloat()) * barAreaW).coerceAtLeast(if (cnt > 0) 6f else 0f)
                val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#334155")
                    textSize = 10.5f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                val vp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor(hex)
                    textSize = 16f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText("$cnt", x + barAreaW / 2f, 468f, vp)
                canvas.drawRoundRect(RectF(x, 478f, x + barAreaW, 488f), 4f, 4f, fBarBg)
                if (fillW > 0f) {
                    canvas.drawRoundRect(RectF(x, 478f, x + fillW, 488f), 4f, 4f, fBarP)
                }
                canvas.drawText(lbl, x + barAreaW / 2f, 509f, lp)
            }

            // المخطط اليومي بالأعمدة (Daily Bar Chart)
            canvas.drawText("المخطط اليومي ($metricLabel — $periodLabel)", pageW - 26f, 556f, secTitleP)
            val boxRect3 = RectF(26f, 566f, pageW - 26f, 772f)
            canvas.drawRoundRect(boxRect3, 10f, 10f, kpiCardBg)
            canvas.drawRoundRect(boxRect3, 10f, 10f, kpiStroke)

            val pts = trendPoints.takeLast(14)
            val maxTrend = (pts.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
            val chartLeft = 44f
            val chartRight = pageW - 44f
            val chartBottom = 738f
            val chartMaxH = 128f
            val slotW = (chartRight - chartLeft) / pts.size.coerceAtLeast(1)
            val barW = (slotW * 0.56f).coerceIn(10f, 28f)
            val gridP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E2E8F0")
                strokeWidth = 0.8f
            }
            for (g in 0..3) {
                val gy = chartBottom - (chartMaxH * g / 3f)
                canvas.drawLine(chartLeft, gy, chartRight, gy, gridP)
            }
            pts.forEachIndexed { idx, (lbl, valNum, isToday) ->
                val cx = chartLeft + slotW * idx + slotW / 2f
                val bh = ((valNum.toFloat() / maxTrend.toFloat()) * chartMaxH).coerceAtLeast(if (valNum > 0) 6f else 2f)
                val bColor = when {
                    isToday -> "#10B981"
                    valNum == maxTrend -> "#F59E0B"
                    else -> "#2563EB"
                }
                val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(bColor) }
                canvas.drawRoundRect(RectF(cx - barW / 2f, chartBottom - bh, cx + barW / 2f, chartBottom), 4f, 4f, bp)
                val vp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#0F172A")
                    textSize = 9.5f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                val dpP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#64748B")
                    textSize = 8.5f
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText("$valNum", cx, chartBottom - bh - 5f, vp)
                canvas.drawText(lbl, cx, chartBottom + 16f, dpP)
            }

            drawFooter(canvas, pageNum)
            pdf.finishPage(page)

            // ===== الصفحات 2 & 3: مخططات جميع الخيارات بعرض الصفحة الكامل (رسمين واسعين في كل صفحة) =====
            if (allMetricSeries.isNotEmpty()) {
                val chunks = allMetricSeries.take(4).chunked(2)
                chunks.forEachIndexed { chunkIdx, pairList ->
                    pageNum++
                    page = pdf.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                    canvas = page.canvas
                    canvas.drawRect(0f, 0f, pageW.toFloat(), 58f, headerP)
                    canvas.drawRect(0f, 54f, pageW.toFloat(), 58f, accentP)
                    canvas.drawText(
                        "مخططات الأداء اليومي التفصيلية (${chunkIdx + 1}/${chunks.size}) — $periodLabel",
                        pageW - 26f,
                        36f,
                        Paint(titleP).apply { textSize = 13.5f }
                    )

                    val cardLeft = 26f
                    val cardRight = pageW - 26f
                    val cardWidth = cardRight - cardLeft
                    val fullCardH = 330f
                    val cardGapY = 24f

                    pairList.forEachIndexed { rowIdx, (mLabel, mColor, mPts) ->
                        val top = 80f + rowIdx * (fullCardH + cardGapY)
                        val cellRect = RectF(cardLeft, top, cardRight, top + fullCardH)
                        canvas.drawRoundRect(cellRect, 12f, 12f, kpiCardBg)
                        canvas.drawRoundRect(cellRect, 12f, 12f, kpiStroke)
                        val accentBar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(mColor) }
                        canvas.drawRoundRect(RectF(cardLeft, top, cardRight, top + 7f), 4f, 4f, accentBar)

                        val totalM = mPts.sumOf { it.second }
                        val avgM = if (mPts.isNotEmpty()) totalM.toFloat() / mPts.size else 0f
                        val maxM = mPts.maxOfOrNull { it.second } ?: 0
                        val minM = mPts.minOfOrNull { it.second } ?: 0

                        canvas.drawText(
                            mLabel,
                            cardRight - 16f,
                            top + 32f,
                            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = Color.parseColor("#0F172A")
                                textSize = 14f
                                typeface = Typeface.DEFAULT_BOLD
                                textAlign = Paint.Align.RIGHT
                            }
                        )
                        canvas.drawText(
                            "الإجمالي: $totalM  |  المتوسط: ${String.format(Locale.ENGLISH, "%.1f", avgM)}  |  الذروة: $maxM  |  الأدنى: $minM",
                            cardLeft + 16f,
                            top + 32f,
                            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = Color.parseColor(mColor)
                                textSize = 10f
                                typeface = Typeface.DEFAULT_BOLD
                                textAlign = Paint.Align.LEFT
                            }
                        )

                        val cLeft = cardLeft + 36f
                        val cRight = cardRight - 18f
                        val cBottom = top + fullCardH - 38f
                        val cMaxH = 216f
                        val maxV = maxM.coerceAtLeast(1)
                        val sW = (cRight - cLeft) / mPts.size.coerceAtLeast(1)
                        val bW = (sW * 0.62f).coerceIn(4f, 24f)

                        val yAxisP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.parseColor("#94A3B8")
                            textSize = 8f
                            textAlign = Paint.Align.RIGHT
                        }
                        for (g in 0..4) {
                            val gy = cBottom - (cMaxH * g / 4f)
                            canvas.drawLine(cLeft, gy, cRight, gy, gridP)
                            val yVal = (maxV * g / 4f).toInt()
                            canvas.drawText("$yVal", cLeft - 6f, gy + 3f, yAxisP)
                        }

                        val valTxtSz = when {
                            mPts.size <= 14 -> 8.5f
                            mPts.size <= 24 -> 7.0f
                            else -> 5.8f
                        }
                        val lblTxtSz = when {
                            mPts.size <= 14 -> 8.0f
                            mPts.size <= 24 -> 6.5f
                            else -> 5.2f
                        }
                        mPts.forEachIndexed { pi, (pl, pv, isTd) ->
                            val cx = cLeft + sW * pi + sW / 2f
                            val bh = ((pv.toFloat() / maxV.toFloat()) * cMaxH).coerceAtLeast(if (pv > 0) 6f else 2f)
                            val barColor = when {
                                isTd -> "#10B981"
                                pv == maxM && maxM > 0 -> "#F59E0B"
                                else -> mColor
                            }
                            val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(barColor) }
                            canvas.drawRoundRect(RectF(cx - bW / 2f, cBottom - bh, cx + bW / 2f, cBottom), 4f, 4f, bp)
                            canvas.drawText(
                                "$pv",
                                cx,
                                cBottom - bh - 5f,
                                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = Color.parseColor("#0F172A")
                                    textSize = valTxtSz
                                    typeface = Typeface.DEFAULT_BOLD
                                    textAlign = Paint.Align.CENTER
                                }
                            )
                            canvas.drawText(
                                pl,
                                cx,
                                cBottom + 16f,
                                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = Color.parseColor("#475569")
                                    textSize = lblTxtSz
                                    textAlign = Paint.Align.CENTER
                                }
                            )
                        }
                    }

                    drawFooter(canvas, pageNum)
                    pdf.finishPage(page)
                }
            }

            // ===== صفحة مخصصة: أكثر أيام الأسبوع زحمة (Horizontal Bar Chart) =====
            if (weekdayPoints.isNotEmpty()) {
                pageNum++
                page = pdf.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                canvas = page.canvas
                canvas.drawRect(0f, 0f, pageW.toFloat(), 58f, headerP)
                canvas.drawRect(0f, 54f, pageW.toFloat(), 58f, accentP)
                canvas.drawText(
                    "🔥 أكثر أيام الأسبوع زحمة ($metricLabel — $periodLabel)",
                    pageW - 26f,
                    36f,
                    Paint(titleP).apply { textSize = 13.5f }
                )

                val wdBox = RectF(26f, 88f, pageW - 26f, 430f)
                canvas.drawRoundRect(wdBox, 12f, 12f, kpiCardBg)
                canvas.drawRoundRect(wdBox, 12f, 12f, kpiStroke)

                val maxWd = weekdayPoints.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
                val trackLeft = 104f
                val trackRight = pageW - 116f
                val trackW = (trackRight - trackLeft).coerceAtLeast(80f)
                var wy = 134f
                weekdayPoints.forEach { (dayName, avgVal) ->
                    val isPeak = avgVal == maxWd && avgVal > 0
                    val barColor = if (isPeak) "#F59E0B" else "#2563EB"
                    canvas.drawText(
                        if (isPeak) "⭐ $dayName" else dayName,
                        pageW - 40f,
                        wy + 5f,
                        Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.parseColor(if (isPeak) "#B45309" else "#0F172A")
                            textSize = 12.5f
                            typeface = Typeface.DEFAULT_BOLD
                            textAlign = Paint.Align.RIGHT
                        }
                    )
                    val trackP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E2E8F0") }
                    canvas.drawRoundRect(RectF(trackLeft, wy - 9f, trackRight, wy + 9f), 6f, 6f, trackP)
                    val fillW = ((avgVal.toFloat() / maxWd.toFloat()) * trackW).coerceAtLeast(if (avgVal > 0) 8f else 0f)
                    if (fillW > 0f) {
                        val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(barColor) }
                        canvas.drawRoundRect(RectF(trackRight - fillW, wy - 9f, trackRight, wy + 9f), 6f, 6f, fillP)
                    }
                    canvas.drawText(
                        "$avgVal / يوم",
                        40f,
                        wy + 5f,
                        Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.parseColor(barColor)
                            textSize = 11.5f
                            typeface = Typeface.DEFAULT_BOLD
                            textAlign = Paint.Align.LEFT
                        }
                    )
                    wy += 42f
                }

                drawFooter(canvas, pageNum)
                pdf.finishPage(page)
            }

            // ===== جدول تفصيلي باليوم (بدون تخطّي أي يوم) =====
            if (allMetricSeries.size >= 4 && allMetricSeries[0].third.isNotEmpty()) {
                val sAll = allMetricSeries[0].third
                val sNoAmp = allMetricSeries[1].third
                val sContrast = allMetricSeries[2].third
                val sPat = allMetricSeries[3].third
                pageNum++
                page = pdf.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                canvas = page.canvas
                canvas.drawRect(0f, 0f, pageW.toFloat(), 58f, headerP)
                canvas.drawRect(0f, 54f, pageW.toFloat(), 58f, accentP)
                canvas.drawText("جدول تفصيلي باليوم — ${sAll.size} يوم", pageW - 26f, 36f, Paint(titleP).apply { textSize = 15.5f })

                fun drawTableHeader(c: Canvas, hy: Float) {
                    val hdrBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1E293B") }
                    c.drawRoundRect(RectF(26f, hy - 15f, pageW - 26f, hy + 9f), 5f, 5f, hdrBg)
                    val hp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.WHITE
                        textSize = 9.5f
                        typeface = Typeface.DEFAULT_BOLD
                        textAlign = Paint.Align.CENTER
                    }
                    c.drawText("التاريخ", pageW - 72f, hy + 1f, hp)
                    c.drawText("فحوصات+أمبول", pageW - 180f, hy + 1f, hp)
                    c.drawText("بدون أمبول", pageW - 290f, hy + 1f, hp)
                    c.drawText("صبغة+أمبول", pageW - 398f, hy + 1f, hp)
                    c.drawText("المرضى", 68f, hy + 1f, hp)
                }

                var dy = 86f
                drawTableHeader(canvas, dy)
                dy += 24f
                val rowEvenP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F1F5F9") }
                val rowTodayP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#DCFCE7") }
                val cellP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#0F172A")
                    textSize = 9.5f
                    textAlign = Paint.Align.CENTER
                }
                val cellBoldP = Paint(cellP).apply { typeface = Typeface.DEFAULT_BOLD }

                sAll.forEachIndexed { idx, (dateLbl, vAll, isTd) ->
                    if (dy > pageH - 64f) {
                        drawFooter(canvas, pageNum)
                        pdf.finishPage(page)
                        pageNum++
                        page = pdf.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                        canvas = page.canvas
                        canvas.drawRect(0f, 0f, pageW.toFloat(), 44f, headerP)
                        canvas.drawRect(0f, 40f, pageW.toFloat(), 44f, accentP)
                        canvas.drawText("تابع الجدول اليومي", pageW - 26f, 28f, Paint(titleP).apply { textSize = 14f })
                        dy = 70f
                        drawTableHeader(canvas, dy)
                        dy += 24f
                    }
                    when {
                        isTd -> canvas.drawRoundRect(RectF(26f, dy - 13f, pageW - 26f, dy + 8f), 4f, 4f, rowTodayP)
                        idx % 2 == 0 -> canvas.drawRoundRect(RectF(26f, dy - 13f, pageW - 26f, dy + 8f), 4f, 4f, rowEvenP)
                    }
                    val vNoAmp = sNoAmp.getOrNull(idx)?.second ?: 0
                    val vContrast = sContrast.getOrNull(idx)?.second ?: 0
                    val vPat = sPat.getOrNull(idx)?.second ?: 0
                    canvas.drawText(dateLbl, pageW - 72f, dy, if (isTd) cellBoldP else cellP)
                    canvas.drawText("$vAll", pageW - 180f, dy, Paint(cellBoldP).apply { color = Color.parseColor("#2563EB") })
                    canvas.drawText("$vNoAmp", pageW - 290f, dy, Paint(cellBoldP).apply { color = Color.parseColor("#059669") })
                    canvas.drawText("$vContrast", pageW - 398f, dy, Paint(cellBoldP).apply { color = Color.parseColor("#D97706") })
                    canvas.drawText("$vPat", 68f, dy, Paint(cellBoldP).apply { color = Color.parseColor("#7C3AED") })
                    dy += 20f
                }

                drawFooter(canvas, pageNum)
                pdf.finishPage(page)
            }

            // ===== الصفحة الأخيرة+: جدول تفصيل كل الفحوصات المضافة =====
            if (groupedExams.isNotEmpty()) {
                pageNum++
                page = pdf.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                canvas = page.canvas
                canvas.drawRect(0f, 0f, pageW.toFloat(), 58f, headerP)
                canvas.drawRect(0f, 54f, pageW.toFloat(), 58f, accentP)
                canvas.drawText("تفصيل جميع الفحوصات المضافة (${groupedExams.size} نوع)", pageW - 26f, 36f, Paint(titleP).apply { textSize = 16f })

                var y = 84f
                val safeTotal = totalForExams.coerceAtLeast(1)
                val rowBgEven = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F1F5F9") }
                val rowText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#0F172A")
                    textSize = 10.5f
                    textAlign = Paint.Align.RIGHT
                }
                val rowNum = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#0284C7")
                    textSize = 10.5f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.LEFT
                }
                groupedExams.forEachIndexed { idx, entry ->
                    if (y > pageH - 64f) {
                        drawFooter(canvas, pageNum)
                        pdf.finishPage(page)
                        pageNum++
                        page = pdf.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                        canvas = page.canvas
                        canvas.drawRect(0f, 0f, pageW.toFloat(), 44f, headerP)
                        canvas.drawRect(0f, 40f, pageW.toFloat(), 44f, accentP)
                        canvas.drawText("تابع تفصيل الفحوصات", pageW - 26f, 28f, Paint(titleP).apply { textSize = 14f })
                        y = 70f
                    }
                    if (idx % 2 == 0) {
                        canvas.drawRoundRect(RectF(26f, y - 14f, pageW - 26f, y + 8f), 4f, 4f, rowBgEven)
                    }
                    canvas.drawText(entry.key.take(56), pageW - 34f, y, rowText)
                    canvas.drawText("${entry.value}  (${fmtPct(entry.value, safeTotal)})", 34f, y, rowNum)
                    y += 22f
                }
                drawFooter(canvas, pageNum)
                pdf.finishPage(page)
            }

            val dir = File(ctx.cacheDir, "reports").apply { mkdirs() }
            val outFile = File(dir, "nafis_analytics_${System.currentTimeMillis()}.pdf")
            FileOutputStream(outFile).use { fos -> pdf.writeTo(fos) }
            pdf.close()

            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", outFile)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(Intent.createChooser(shareIntent, "مشاركة تقرير التحليلات (PDF)"))
        } catch (e: Exception) {
            Toast.makeText(ctx, "خطأ في إنشاء ملف PDF: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    // --- 3. رسوم بيانية بسيطة للأجهزة وأوقات الذروة ---
    fun showAnalyticsChartsSheet(
        ctx: Context,
        prefs: SharedPreferences,
        todayCases: List<RadiationCase>,
        repo: NafisRepository? = null
    ) {
        val (dialog, box) = createSheet(
            ctx,
            "تحليلات ورسوم بيانية متقدمة 📊",
            "احسب مباشرةً من سيستم النفيس لجميع الحالات أو حسب الحالة والجهاز والمدة"
        )

        val fmt = SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH)
        val shortFmt = SimpleDateFormat("dd/MM", Locale.ENGLISH)
        val todayCal = java.util.Calendar.getInstance()
        val allScans = todayCases
        val todayTotalAll = allScans.size
        val todayPatientsAll = allScans.map { it.patientId }.filter { it.isNotBlank() }.distinct().size
        val todayDateStr = fmt.format(todayCal.time)

        var selectedDays = prefs.getInt("analytics_compare_days", 7).let {
            if (it in listOf(1, 7, 14, 30, 90)) it else 7
        }
        var selectedStatus = prefs.getInt("analytics_status", 0) // 0=الكل, 2=غير مؤكدة, 1=مؤكدة
        var selectedMod = "ALL"
        var selectedMetric = prefs.getString("analytics_metric", "EXAMS_ALL").orEmpty().ifBlank { "EXAMS_ALL" }
        val metricDefs = listOf(
            "EXAMS_ALL" to "فحوصات + أمبولات",
            "EXAMS_NO_AMP" to "بدون أمبولات",
            "CONTRAST_ALL" to "صبغة + أمبولات",
            "PATIENTS" to "عدد المرضى"
        )
        val metricRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(ctx, 10)
            }
        }
        val metricViews = mutableMapOf<String, TextView>()
        var lastReportText = ""
        var exportPdfAction: (() -> Unit)? = null
        val liveCasesByDate = mutableMapOf<String, List<RadiationCase>>()
        var fetchJob: kotlinx.coroutines.Job? = null
        dialog.setOnDismissListener { fetchJob?.cancel() }

        fun isDexa(c: RadiationCase): Boolean =
            c.examName.contains("DEXA", ignoreCase = true) || c.examName.contains("كثافة")

        fun matchesMod(c: RadiationCase, mod: String): Boolean = when (mod) {
            "ALL" -> true
            "DEXA" -> isDexa(c)
            "OTHER" -> c.modality == "OTHER" && !isDexa(c)
            else -> c.modality == mod
        }

        // 1. شريط اختيار مدة المقارنة
        val periodRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(ctx, 8)
            }
        }
        val periodLabels = listOf(1 to "أمس", 7 to "7 أيام", 14 to "14 يوم", 30 to "30 يوم", 90 to "90 يوم")
        val periodViews = mutableMapOf<Int, TextView>()

        // 1.5 شريط اختيار حالة الحالات (الكل / غير مؤكدة / مؤكدة)
        val statusRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(ctx, 8)
            }
        }
        val statusDefs = listOf(0 to "كل الحالات", 2 to "غير مؤكدة", 1 to "مؤكدة")
        val statusViews = mutableMapOf<Int, TextView>()

        // زر الجلب الحي من سيستم النفيس + شريط التقدم
        val fetchBtn = TextView(ctx).apply {
            text = "🔄 حساب مباشر من سيستم النفيس الآن"
            setTextColor(Color.WHITE)
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = roundedBg(ctx, "#7C3AED", 9f, null)
            setPadding(dp(ctx, 12), dp(ctx, 9), dp(ctx, 12), dp(ctx, 9))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(ctx, 8)
            }
        }
        val fetchStatusTv = TextView(ctx).apply {
            textSize = 11.5f
            setTextColor(Color.parseColor("#C4B5FD"))
            visibility = View.GONE
            setPadding(0, 0, 0, dp(ctx, 4))
        }
        val fetchProgress = ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            visibility = View.GONE
            progressTintList = ColorStateList.valueOf(Color.parseColor("#A78BFA"))
            progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#2B333E"))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 6)).apply {
                bottomMargin = dp(ctx, 10)
            }
        }

        // 2. شريط فلترة الجهاز
        val modFilterScroll = android.widget.HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(ctx, 10)
            }
        }
        val modFilterRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val modFilterDefs = listOf(
            "ALL" to "الكل",
            "MRI" to "MRI",
            "CT" to "CT",
            "CR" to "CR",
            "DEXA" to "DEXA",
            "OTHER" to "أخرى"
        )
        val modFilterViews = mutableMapOf<String, TextView>()
        val dynamicContainer = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

        fun makeKpiTile(title: String, value: String, sub: String, accentHex: String): LinearLayout {
            return LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBg(ctx, "#161B22", 10f, "#2B333E")
                setPadding(dp(ctx, 10), dp(ctx, 9), dp(ctx, 10), dp(ctx, 9))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(ctx, 6)
                }
                addView(TextView(ctx).apply {
                    text = title
                    setTextColor(Color.parseColor("#8B949E"))
                    textSize = 10.5f
                })
                addView(TextView(ctx).apply {
                    text = value
                    setTextColor(Color.parseColor(accentHex))
                    textSize = 15.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(0, dp(ctx, 2), 0, dp(ctx, 1))
                })
                addView(TextView(ctx).apply {
                    text = sub
                    setTextColor(Color.parseColor("#C9D1D9"))
                    textSize = 10f
                })
            }
        }

        // اختيار تاريخ مخصص (من - إلى) — متاح لكل الحسابات والرسوم والـ PDF
        val fromCal = (todayCal.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_YEAR, -(selectedDays - 1).coerceAtLeast(0)) }
        val toCal = (todayCal.clone() as java.util.Calendar)

        fun renderAll() {
            periodViews.forEach { (d, tv) ->
                val active = d == selectedDays
                tv.background = roundedBg(ctx, if (active) "#1F6FEB" else "#1C222B", 8f, if (active) null else "#2B333E")
                tv.setTextColor(Color.parseColor(if (active) "#FFFFFF" else "#8B949E"))
            }
            statusViews.forEach { (st, tv) ->
                val active = st == selectedStatus
                tv.background = roundedBg(ctx, if (active) "#7C3AED" else "#1C222B", 8f, if (active) null else "#2B333E")
                tv.setTextColor(Color.parseColor(if (active) "#FFFFFF" else "#8B949E"))
            }
            modFilterViews.forEach { (m, tv) ->
                val active = m == selectedMod
                tv.background = roundedBg(ctx, if (active) "#0D9488" else "#1C222B", 16f, if (active) null else "#2B333E")
                tv.setTextColor(Color.parseColor(if (active) "#FFFFFF" else "#8B949E"))
            }
            metricViews.forEach { (mk, tv) ->
                val active = mk == selectedMetric
                tv.background = roundedBg(ctx, if (active) "#D97706" else "#1C222B", 8f, if (active) null else "#2B333E")
                tv.setTextColor(Color.parseColor(if (active) "#FFFFFF" else "#8B949E"))
            }

            dynamicContainer.removeAllViews()
            val todayRaw = liveCasesByDate[todayDateStr] ?: todayCases
            val scans = todayRaw.filter { matchesMod(it, selectedMod) }
            val todayScansNoAmp = scans.filter { !it.isContrastAmpoule }
            val todayTotal = scans.size
            val todayPatients = scans.map { it.patientId }.filter { it.isNotBlank() }.distinct().size
            val contrastCount = scans.count { it.isContrast }
            val emergencyCount = scans.count { it.isEmergency }
            val threeDCount = scans.count { it.is3D }
            val ampouleCount = todayRaw.count { it.isContrastAmpoule && matchesMod(it, selectedMod) }
            val todayMetricVal = when (selectedMetric) {
                "EXAMS_NO_AMP" -> todayScansNoAmp.size
                "CONTRAST_ALL" -> scans.count { it.isContrast || it.isContrastAmpoule }
                "PATIENTS" -> todayPatients
                else -> todayTotal
            }

            val trendPoints = mutableListOf<Triple<String, Int, Boolean>>() // (label, count, isToday)
            val seriesAll = mutableListOf<Triple<String, Int, Boolean>>()
            val seriesNoAmp = mutableListOf<Triple<String, Int, Boolean>>()
            val seriesContrast = mutableListOf<Triple<String, Int, Boolean>>()
            val seriesPatients = mutableListOf<Triple<String, Int, Boolean>>()
            val wdTotals = IntArray(8)
            val wdCounts = IntArray(8)
            val pastTotals = mutableListOf<Int>()
            val pastPatients = mutableListOf<Int>()
            val daysToChart = selectedDays.coerceAtMost(30)
            for (i in selectedDays downTo 1) {
                val c = (todayCal.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_YEAR, -i) }
                val dateStr = fmt.format(c.time)
                val dow = c.get(java.util.Calendar.DAY_OF_WEEK)
                val dayList = liveCasesByDate[dateStr]
                if (dayList != null) {
                    val dayScans = dayList.filter { matchesMod(it, selectedMod) }
                    val tAll = dayScans.size
                    val tNoAmp = dayScans.count { !it.isContrastAmpoule }
                    val tContrastAll = dayScans.count { it.isContrast || it.isContrastAmpoule }
                    val p = dayScans.map { it.patientId }.filter { it.isNotBlank() }.distinct().size
                    val metricVal = when (selectedMetric) {
                        "EXAMS_NO_AMP" -> tNoAmp
                        "CONTRAST_ALL" -> tContrastAll
                        "PATIENTS" -> p
                        else -> tAll
                    }
                    pastTotals.add(metricVal)
                    pastPatients.add(p)
                    wdTotals[dow] += metricVal
                    wdCounts[dow] += 1
                    if (i <= daysToChart) {
                        val sLbl = shortFmt.format(c.time)
                        trendPoints.add(Triple(sLbl, metricVal, false))
                        seriesAll.add(Triple(sLbl, tAll, false))
                        seriesNoAmp.add(Triple(sLbl, tNoAmp, false))
                        seriesContrast.add(Triple(sLbl, tContrastAll, false))
                        seriesPatients.add(Triple(sLbl, p, false))
                    }
                } else {
                    val t = prefs.getInt("daily_total_$dateStr", -1)
                    val p = prefs.getInt("daily_patients_$dateStr", -1)
                    if (t >= 0 && selectedMod == "ALL") {
                        val metricVal = if (selectedMetric == "PATIENTS" && p >= 0) p else t
                        pastTotals.add(metricVal)
                        wdTotals[dow] += metricVal
                        wdCounts[dow] += 1
                        if (i <= daysToChart) {
                            val sLbl = shortFmt.format(c.time)
                            trendPoints.add(Triple(sLbl, metricVal, false))
                            seriesAll.add(Triple(sLbl, t, false))
                            seriesNoAmp.add(Triple(sLbl, t, false))
                            seriesContrast.add(Triple(sLbl, 0, false))
                            seriesPatients.add(Triple(sLbl, if (p >= 0) p else 0, false))
                        }
                    }
                    if (p >= 0 && selectedMod == "ALL") pastPatients.add(p)
                }
            }
            val todayDow = todayCal.get(java.util.Calendar.DAY_OF_WEEK)
            wdTotals[todayDow] += todayMetricVal
            wdCounts[todayDow] += 1
            trendPoints.add(Triple("اليوم", todayMetricVal, true))
            seriesAll.add(Triple("اليوم", todayTotal, true))
            seriesNoAmp.add(Triple("اليوم", todayScansNoAmp.size, true))
            seriesContrast.add(Triple("اليوم", scans.count { it.isContrast || it.isContrastAmpoule }, true))
            seriesPatients.add(Triple("اليوم", todayPatients, true))

            val allMetricSeries = listOf(
                Triple("فحوصات + أمبولات", "#2563EB", seriesAll),
                Triple("بدون أمبولات", "#10B981", seriesNoAmp),
                Triple("صبغة + أمبولات", "#F59E0B", seriesContrast),
                Triple("عدد المرضى", "#8B5CF6", seriesPatients)
            )
            val wdNames = listOf(
                Calendar.SATURDAY to "السبت",
                Calendar.SUNDAY to "الأحد",
                Calendar.MONDAY to "الاثنين",
                Calendar.TUESDAY to "الثلاثاء",
                Calendar.WEDNESDAY to "الأربعاء",
                Calendar.THURSDAY to "الخميس",
                Calendar.FRIDAY to "الجمعة"
            )
            val weekdayPoints = wdNames.map { (dow, name) ->
                val avg = if (wdCounts[dow] > 0) wdTotals[dow] / wdCounts[dow] else 0
                name to avg
            }

            val rangeFromStr = fmt.format(fromCal.time)
            val rangeToStr = fmt.format(toCal.time)
            val periodBaseLabel = periodLabels.firstOrNull { it.first == selectedDays }?.second ?: "$selectedDays يوم"
            val periodLabel = "$periodBaseLabel (من $rangeFromStr إلى $rangeToStr)"
            val modLabel = modFilterDefs.firstOrNull { it.first == selectedMod }?.second ?: "الكل"
            val periodSum = pastTotals.sum()
            val avgTotal = if (pastTotals.isNotEmpty()) (periodSum.toFloat() / pastTotals.size) else todayMetricVal.toFloat()
            val avgPatients = if (pastPatients.isNotEmpty()) (pastPatients.sum().toFloat() / pastPatients.size) else todayPatients.toFloat()
            val maxDay = pastTotals.maxOrNull() ?: todayMetricVal
            val minDay = pastTotals.minOrNull() ?: todayMetricVal
            val diffPct = if (avgTotal > 0f && pastTotals.isNotEmpty()) {
                (((todayMetricVal - avgTotal) / avgTotal) * 100f).toInt()
            } else 0

            val hourNow = todayCal.get(java.util.Calendar.HOUR_OF_DAY)
            val startH = prefs.getInt("shift_start_hour", 8)
            val endH = prefs.getInt("shift_end_hour", 20)
            val shiftDuration = if (endH > startH) (endH - startH) else (24 - startH + endH)
            val inShift = if (endH > startH) (hourNow in startH until endH) else (hourNow >= startH || hourNow < endH)
            val projectedShift = if (inShift) {
                val elapsed = if (hourNow >= startH) (hourNow - startH) else (24 - startH + hourNow)
                val safeElapsed = elapsed.coerceIn(1, shiftDuration.coerceAtLeast(1))
                ((todayMetricVal.toFloat() / safeElapsed) * shiftDuration).toInt().coerceAtLeast(todayMetricVal)
            } else {
                todayTotal
            }
            val projectedMonth = (avgTotal * 30f).toInt()

            // شبكة KPI (صفين × بطاقتين)
            val kpiRow1 = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(ctx, 6)
                }
            }
            val metricUnit = when (selectedMetric) {
                "EXAMS_NO_AMP" -> "بدون أمبول"
                "CONTRAST_ALL" -> "صبغة+أمبول"
                "PATIENTS" -> "مريض"
                else -> "فحص"
            }
            val metricShortTitle = when (selectedMetric) {
                "EXAMS_NO_AMP" -> "بدون أمبولات"
                "CONTRAST_ALL" -> "صبغة + أمبولات"
                "PATIENTS" -> "عدد المرضى"
                else -> "فحوصات + أمبولات"
            }
            kpiRow1.addView(makeKpiTile("اليوم — $metricShortTitle", "$todayMetricVal $metricUnit", "الكل: $todayTotal فحص | $todayPatients مريض", "#38BDF8"))
            kpiRow1.addView(makeKpiTile("المتوسط ($periodLabel)", String.format(Locale.ENGLISH, "%.1f", avgTotal), "$metricUnit/يوم • ${String.format(Locale.ENGLISH, "%.1f", avgPatients)} مريض", "#34D399").apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = 0
            })
            dynamicContainer.addView(kpiRow1)

            val kpiRow2 = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(ctx, 8)
                }
            }
            val diffTxt = when {
                pastTotals.isEmpty() -> "لا توجد بيانات مقارنة"
                diffPct > 0 -> "+$diffPct% أعلى من المتوسط"
                diffPct < 0 -> "$diffPct% أقل من المتوسط"
                else -> "مطابق للمتوسط"
            }
            kpiRow2.addView(makeKpiTile("التوقّع (الشيفت / الشهر)", "~$projectedShift", "شهرياً: ~$projectedMonth", "#C4B5FD"))
            kpiRow2.addView(makeKpiTile("الذروة / الأدنى", "$maxDay / $minDay", diffTxt, "#F2CC60").apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = 0
            })
            dynamicContainer.addView(kpiRow2)

            // شريط خصائص اليوم (صبغة+أمبول / صبغة / أمبول / طوارئ / 3D)
            val todayContrastAll = scans.count { it.isContrast || it.isContrastAmpoule }
            val flagsCard = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                background = roundedBg(ctx, "#1C222B", 10f, "#2B333E")
                setPadding(dp(ctx, 8), dp(ctx, 8), dp(ctx, 8), dp(ctx, 8))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(ctx, 12)
                }
            }
            listOf(
                Triple("صبغة+أمبول", todayContrastAll, "#F59E0B"),
                Triple("صبغة", contrastCount, "#F2CC60"),
                Triple("أمبول", ampouleCount, "#38BDF8"),
                Triple("طوارئ", emergencyCount, "#F87171"),
                Triple("3D", threeDCount, "#A78BFA")
            ).forEach { (lbl, cnt, col) ->
                flagsCard.addView(TextView(ctx).apply {
                    text = "$lbl: $cnt"
                    setTextColor(Color.parseColor(col))
                    textSize = 10.5f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
            }
            dynamicContainer.addView(flagsCard)

            // إجمالي الفترة كلها (فحوصات / بدون أمبولات / مرضى / صبغة+أمبول / صبغة / أمبولات / طوارئ / 3D)
            val allLivePeriodCases = liveCasesByDate.values.flatten().filter { matchesMod(it, selectedMod) }
            val allLiveScans = allLivePeriodCases
            val periodTotalExams = if (allLiveScans.isNotEmpty()) allLiveScans.size else (periodSum + todayTotal)
            val periodTotalNoAmp = if (allLiveScans.isNotEmpty()) allLiveScans.count { !it.isContrastAmpoule } else periodTotalExams
            val periodTotalPatients = if (allLiveScans.isNotEmpty()) {
                allLiveScans.map { it.patientId }.filter { it.isNotBlank() }.distinct().size
            } else {
                pastPatients.sum() + todayPatients
            }
            val periodContrast = allLiveScans.count { it.isContrast }
            val periodAmpoules = allLivePeriodCases.count { it.isContrastAmpoule }
            val periodContrastAll = allLiveScans.count { it.isContrast || it.isContrastAmpoule }
            val periodEmergency = allLiveScans.count { it.isEmergency }
            val period3D = allLiveScans.count { it.is3D }

            val periodTotalsCard = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBg(ctx, "#161B22", 10f, "#2B333E")
                setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(ctx, 12)
                }
            }
            periodTotalsCard.addView(TextView(ctx).apply {
                text = if (allLiveScans.isNotEmpty()) {
                    "🧮 إجمالي الفترة من السيستم ($periodLabel • $modLabel)"
                } else {
                    "🧮 إجمالي الفترة ($periodLabel • $modLabel)"
                }
                setTextColor(Color.parseColor("#38BDF8"))
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 0, 0, dp(ctx, 6))
            })
            periodTotalsCard.addView(TextView(ctx).apply {
                text = buildString {
                    appendLine("• فحوصات + أمبولات: $periodTotalExams  |  بدون أمبولات: $periodTotalNoAmp")
                    appendLine("• إجمالي المرضى: $periodTotalPatients مريض  |  صبغة + أمبولات: $periodContrastAll")
                    if (allLiveScans.isNotEmpty()) {
                        append("• صبغة: $periodContrast  |  أمبول: $periodAmpoules  |  طوارئ: $periodEmergency  |  3D: $period3D")
                    } else {
                        append("• اضغط (حساب مباشر من سيستم النفيس) لحساب الصبغة والطوارئ والـ 3D لكل الفترة.")
                    }
                }
                setTextColor(Color.parseColor("#F0F6FC"))
                textSize = 11.5f
                setLineSpacing(dp(ctx, 3).toFloat(), 1f)
            })
            dynamicContainer.addView(periodTotalsCard)

            // تفصيل كل فحص اتعمل واتضاف على السيستم (مجمّع باسم الفحص ومرتب بالأكثر)
            val sourceForExams = if (allLiveScans.isNotEmpty()) allLiveScans else scans
            if (sourceForExams.isNotEmpty()) {
                val groupedExams = sourceForExams
                    .groupBy { it.examName.trim().ifBlank { "بدون اسم" } }
                    .mapValues { it.value.size }
                    .entries
                    .sortedByDescending { it.value }
                val maxExamCount = (groupedExams.firstOrNull()?.value ?: 1).coerceAtLeast(1)
                val totalExamCount = sourceForExams.size.coerceAtLeast(1)

                val examCard = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    background = roundedBg(ctx, "#1C222B", 10f, "#2B333E")
                    setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(ctx, 12)
                    }
                }
                examCard.addView(TextView(ctx).apply {
                    text = "📋 كل الفحوصات المضافة (${groupedExams.size} نوع • $totalExamCount فحص)"
                    setTextColor(Color.parseColor("#34D399"))
                    textSize = 12.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(0, 0, 0, dp(ctx, 8))
                })
                groupedExams.take(40).forEach { (examName, count) ->
                    val rowHeader = LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    rowHeader.addView(TextView(ctx).apply {
                        text = examName
                        setTextColor(Color.parseColor("#F0F6FC"))
                        textSize = 11.5f
                        maxLines = 2
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            marginEnd = dp(ctx, 8)
                        }
                    })
                    rowHeader.addView(TextView(ctx).apply {
                        text = "$count (${fmtPct(count, totalExamCount)})"
                        setTextColor(Color.parseColor("#38BDF8"))
                        textSize = 11.5f
                        typeface = Typeface.DEFAULT_BOLD
                    })
                    examCard.addView(rowHeader)
                    examCard.addView(ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
                        max = maxExamCount
                        progress = count
                        progressTintList = ColorStateList.valueOf(Color.parseColor("#10B981"))
                        progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#2B333E"))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 5)).apply {
                            topMargin = dp(ctx, 3); bottomMargin = dp(ctx, 8)
                        }
                    })
                }
                dynamicContainer.addView(examCard)
            }

            // رسم بياني يومي بالأعمدة (Trend Bar Chart)
            dynamicContainer.addView(TextView(ctx).apply {
                text = "📊 المخطط اليومي (آخر $periodLabel — إجمالي المحفوظ: $periodSum)"
                setTextColor(Color.parseColor("#F0F6FC"))
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 0, 0, dp(ctx, 6))
            })
            val chartScroll = android.widget.HorizontalScrollView(ctx).apply {
                isHorizontalScrollBarEnabled = false
                background = roundedBg(ctx, "#1C222B", 10f, "#2B333E")
                setPadding(dp(ctx, 10), dp(ctx, 12), dp(ctx, 10), dp(ctx, 10))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(ctx, 12)
                }
            }
            val barRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.BOTTOM
            }
            val maxBarVal = (trendPoints.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
            val maxBarHeight = dp(ctx, 84)
            trendPoints.forEach { (lbl, value, isToday) ->
                val col = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
                    layoutParams = LinearLayout.LayoutParams(dp(ctx, 38), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = dp(ctx, 6)
                    }
                }
                col.addView(TextView(ctx).apply {
                    text = "$value"
                    setTextColor(Color.parseColor(if (isToday) "#34D399" else "#C9D1D9"))
                    textSize = 10f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                })
                val barH = ((value.toFloat() / maxBarVal) * maxBarHeight).toInt().coerceAtLeast(dp(ctx, 6))
                val barColor = when {
                    isToday -> "#10B981"
                    value == maxBarVal -> "#F2CC60"
                    else -> "#1F6FEB"
                }
                col.addView(View(ctx).apply {
                    background = roundedBg(ctx, barColor, 5f, null)
                    layoutParams = LinearLayout.LayoutParams(dp(ctx, 18), barH).apply {
                        topMargin = dp(ctx, 3); bottomMargin = dp(ctx, 4)
                    }
                })
                col.addView(TextView(ctx).apply {
                    text = lbl
                    setTextColor(Color.parseColor(if (isToday) "#34D399" else "#8B949E"))
                    textSize = 9.5f
                    gravity = Gravity.CENTER
                })
                barRow.addView(col)
            }
            chartScroll.addView(barRow)
            dynamicContainer.addView(chartScroll)

            lastReportText = buildString {
                appendLine("📊 تقرير تحليلات النفيس — $todayDateStr")
                appendLine("المدة: $periodLabel | الفلتر: $modLabel")
                appendLine("• اليوم: $todayTotal فحص | $todayPatients مريض")
                appendLine("• صبغة: $contrastCount | طوارئ: $emergencyCount | 3D: $threeDCount | أمبول: $ampouleCount")
                if (pastTotals.isNotEmpty()) {
                    appendLine("• المتوسط اليومي: ${String.format(Locale.ENGLISH, "%.1f", avgTotal)} فحص | ${String.format(Locale.ENGLISH, "%.1f", avgPatients)} مريض")
                    appendLine("• إجمالي الفترة المحفوظة: $periodSum (${pastTotals.size} يوم)")
                    appendLine("• أعلى يوم: $maxDay | أقل يوم: $minDay | الفرق: $diffTxt")
                }
                appendLine("• التوقع لنهاية الشيفت: ~$projectedShift فحص")
                append("• التوقع الشهري: ~$projectedMonth فحص")
            }

            // رسم دائري احترافي ملوّن لتوزيع الأجهزة في الفترة
            val donutSource = if (allLiveScans.isNotEmpty()) allLiveScans else scans
            val modSlices = listOf(
                Triple("MRI (رنين)", donutSource.count { it.modality == "MRI" }, "#8B5CF6"),
                Triple("CT (مقطعية)", donutSource.count { it.modality == "CT" }, "#38BDF8"),
                Triple("CR (عادية)", donutSource.count { it.modality == "CR" }, "#10B981"),
                Triple("DEXA (هشاشة)", donutSource.count { isDexa(it) }, "#F59E0B"),
                Triple("أخرى", donutSource.count { it.modality == "OTHER" && !isDexa(it) }, "#64748B")
            )
            val donutCard = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBg(ctx, "#161B22", 12f, "#2B333E")
                setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(ctx, 12)
                }
            }
            donutCard.addView(TextView(ctx).apply {
                text = "🍩 مخطط دائري لتوزيع الأجهزة ($periodLabel)"
                setTextColor(Color.parseColor("#F0F6FC"))
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 0, 0, dp(ctx, 8))
            })
            val donutRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            donutRow.addView(DonutChartView(ctx, modSlices, "${donutSource.size}", "فحص").apply {
                layoutParams = LinearLayout.LayoutParams(dp(ctx, 126), dp(ctx, 126)).apply {
                    marginEnd = dp(ctx, 12)
                }
            })
            val legendCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val safeDonutTotal = donutSource.size.coerceAtLeast(1)
            modSlices.forEach { (lbl, cnt, hex) ->
                val lr = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(ctx, 5)
                    }
                }
                lr.addView(View(ctx).apply {
                    background = roundedBg(ctx, hex, 3f, null)
                    layoutParams = LinearLayout.LayoutParams(dp(ctx, 10), dp(ctx, 10)).apply {
                        marginEnd = dp(ctx, 6)
                    }
                })
                lr.addView(TextView(ctx).apply {
                    text = lbl
                    setTextColor(Color.parseColor("#E6EDF3"))
                    textSize = 11f
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                lr.addView(TextView(ctx).apply {
                    text = "$cnt (${fmtPct(cnt, safeDonutTotal)})"
                    setTextColor(Color.parseColor(hex))
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                })
                legendCol.addView(lr)
            }
            donutRow.addView(legendCol)
            donutCard.addView(donutRow)
            dynamicContainer.addView(donutCard)

            val statusLabelPdf = statusDefs.firstOrNull { it.first == selectedStatus }?.second ?: "كل الحالات"
            val metricLabelPdf = metricDefs.firstOrNull { it.first == selectedMetric }?.second ?: "فحوصات + أمبولات"

            // كارد أكثر أيام الأسبوع زحمة (تفاعلي مباشرةً مع المدة، الجهاز، الحالة، والمقياس)
            val livePeakTitle = TextView(ctx).apply {
                text = "🔥 أكثر أيام الأسبوع زحمة ($metricLabelPdf — $periodLabel)"
                setTextColor(Color.parseColor("#F0F6FC"))
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, dp(ctx, 12), 0, dp(ctx, 6))
            }
            dynamicContainer.addView(livePeakTitle)

            val livePeakCard = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBg(ctx, "#1C222B", 10f, "#2B333E")
                setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(ctx, 10)
                }
            }
            val maxLiveWd = weekdayPoints.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
            if (weekdayPoints.all { it.second == 0 }) {
                livePeakCard.addView(TextView(ctx).apply {
                    text = "لا توجد بيانات كافية للفترة المختارة — اضغط «حساب مباشر» بالأعلى."
                    setTextColor(Color.parseColor("#8B949E"))
                    textSize = 11.5f
                    gravity = Gravity.CENTER
                    setPadding(dp(ctx, 8), dp(ctx, 10), dp(ctx, 8), dp(ctx, 10))
                })
            } else {
                for ((dName, avgVal) in weekdayPoints) {
                    val isPeak = avgVal == maxLiveWd && avgVal > 0
                    val barColor = if (isPeak) "#F59E0B" else "#2563EB"
                    val row = LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(0, dp(ctx, 4), 0, dp(ctx, 4))
                    }
                    row.addView(TextView(ctx).apply {
                        text = if (isPeak) "⭐ $dName" else dName
                        setTextColor(Color.parseColor(if (isPeak) "#FBBF24" else "#E6EDF3"))
                        textSize = 12f
                        typeface = Typeface.DEFAULT_BOLD
                        layoutParams = LinearLayout.LayoutParams(dp(ctx, 74), ViewGroup.LayoutParams.WRAP_CONTENT)
                    })
                    row.addView(ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
                        max = maxLiveWd
                        progress = avgVal
                        progressTintList = ColorStateList.valueOf(Color.parseColor(barColor))
                        progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#2B333E"))
                        layoutParams = LinearLayout.LayoutParams(0, dp(ctx, 8), 1f).apply {
                            marginEnd = dp(ctx, 8)
                        }
                    })
                    row.addView(TextView(ctx).apply {
                        text = "$avgVal / يوم"
                        setTextColor(Color.parseColor(barColor))
                        textSize = 11.5f
                        typeface = Typeface.DEFAULT_BOLD
                        gravity = Gravity.END
                        layoutParams = LinearLayout.LayoutParams(dp(ctx, 56), ViewGroup.LayoutParams.WRAP_CONTENT)
                    })
                    livePeakCard.addView(row)
                }
            }
            dynamicContainer.addView(livePeakCard)

            val pdfKpis = listOf(
                Triple("إجمالي الفحوصات", "$periodTotalExams", "#0284C7"),
                Triple("عدد المرضى", "$periodTotalPatients", "#059669"),
                Triple("المتوسط اليومي", String.format(Locale.ENGLISH, "%.1f", avgTotal), "#7C3AED"),
                Triple("الذروة / التوقّع", "$maxDay / ~$projectedShift", "#D97706")
            )
            val pdfFeatures = listOf(
                Triple("صبغة", periodContrast.takeIf { allLiveScans.isNotEmpty() } ?: contrastCount, "#F59E0B"),
                Triple("أمبول", periodAmpoules.takeIf { allLiveScans.isNotEmpty() } ?: ampouleCount, "#0EA5E9"),
                Triple("طوارئ", periodEmergency.takeIf { allLiveScans.isNotEmpty() } ?: emergencyCount, "#EF4444"),
                Triple("3D", period3D.takeIf { allLiveScans.isNotEmpty() } ?: threeDCount, "#8B5CF6")
            )
            val pdfExams = (if (allLiveScans.isNotEmpty()) allLiveScans else scans)
                .groupBy { it.examName.trim().ifBlank { "بدون اسم" } }
                .mapValues { it.value.size }
                .entries
                .sortedByDescending { it.value }
            val pdfExamsTotal = (if (allLiveScans.isNotEmpty()) allLiveScans else scans).size

            exportPdfAction = {
                shareAnalyticsAsPdf(
                    ctx = ctx,
                    periodLabel = periodLabel,
                    statusLabel = statusLabelPdf,
                    modLabel = modLabel,
                    metricLabel = metricLabelPdf,
                    kpiItems = pdfKpis,
                    modalitySlices = modSlices,
                    featureBars = pdfFeatures,
                    trendPoints = trendPoints,
                    groupedExams = pdfExams,
                    totalForExams = pdfExamsTotal,
                    allMetricSeries = allMetricSeries,
                    weekdayPoints = weekdayPoints
                )
            }
        }

        periodLabels.forEachIndexed { idx, (days, label) ->
            val tv = TextView(ctx).apply {
                text = label
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(ctx, 4), dp(ctx, 7), dp(ctx, 4), dp(ctx, 7))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < periodLabels.lastIndex) marginEnd = dp(ctx, 5)
                }
                setOnClickListener {
                    selectedDays = days
                    prefs.edit().putInt("analytics_compare_days", days).apply()
                    renderAll()
                }
            }
            periodViews[days] = tv
            periodRow.addView(tv)
        }
        box.addView(periodRow)

        // اختيار تاريخ مخصص (من - إلى)
        val rangeRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(ctx, 8)
            }
        }
        val fromTv = TextView(ctx).apply {
            text = "من: ${fmt.format(fromCal.time)}"
            setTextColor(Color.parseColor("#E6EDF3"))
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = roundedBg(ctx, "#1C222B", 8f, "#2B333E")
            setPadding(dp(ctx, 8), dp(ctx, 7), dp(ctx, 8), dp(ctx, 7))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(ctx, 6) }
        }
        val toTv = TextView(ctx).apply {
            text = "إلى: ${fmt.format(toCal.time)}"
            setTextColor(Color.parseColor("#E6EDF3"))
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = roundedBg(ctx, "#1C222B", 8f, "#2B333E")
            setPadding(dp(ctx, 8), dp(ctx, 7), dp(ctx, 8), dp(ctx, 7))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        fun openPicker(target: java.util.Calendar, labelPrefix: String, tv: TextView) {
            android.app.DatePickerDialog(
                ctx,
                { _, y, m, d ->
                    target.set(y, m, d, 0, 0, 0)
                    tv.text = "$labelPrefix: ${fmt.format(target.time)}"
                },
                target.get(java.util.Calendar.YEAR),
                target.get(java.util.Calendar.MONTH),
                target.get(java.util.Calendar.DAY_OF_MONTH)
            ).show()
        }
        fromTv.setOnClickListener { openPicker(fromCal, "من", fromTv) }
        toTv.setOnClickListener { openPicker(toCal, "إلى", toTv) }
        rangeRow.addView(fromTv)
        rangeRow.addView(toTv)
        box.addView(rangeRow)

        statusDefs.forEachIndexed { idx, (st, label) ->
            val tv = TextView(ctx).apply {
                text = label
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(ctx, 6), dp(ctx, 7), dp(ctx, 6), dp(ctx, 7))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < statusDefs.lastIndex) marginEnd = dp(ctx, 6)
                }
                setOnClickListener {
                    selectedStatus = st
                    prefs.edit().putInt("analytics_status", st).apply()
                    renderAll()
                }
            }
            statusViews[st] = tv
            statusRow.addView(tv)
        }
        box.addView(statusRow)

        if (repo != null) {
            box.addView(fetchBtn)
            box.addView(fetchStatusTv)
            box.addView(fetchProgress)

            fetchBtn.setOnClickListener {
                val startC = (fromCal.clone() as java.util.Calendar).apply {
                    set(java.util.Calendar.HOUR_OF_DAY, 0)
                    set(java.util.Calendar.MINUTE, 0)
                    set(java.util.Calendar.SECOND, 0)
                    set(java.util.Calendar.MILLISECOND, 0)
                }
                val endC = (toCal.clone() as java.util.Calendar).apply {
                    set(java.util.Calendar.HOUR_OF_DAY, 0)
                    set(java.util.Calendar.MINUTE, 0)
                    set(java.util.Calendar.SECOND, 0)
                    set(java.util.Calendar.MILLISECOND, 0)
                }
                if (startC.after(endC)) {
                    Toast.makeText(ctx, "تاريخ (من) يجب أن يكون قبل أو يساوي تاريخ (إلى)", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val datesToFetch = mutableListOf<String>()
                val cursor = startC.clone() as java.util.Calendar
                while (!cursor.after(endC) && datesToFetch.size < 92) {
                    datesToFetch.add(fmt.format(cursor.time))
                    cursor.add(java.util.Calendar.DAY_OF_YEAR, 1)
                }
                if (datesToFetch.isNotEmpty()) {
                    selectedDays = datesToFetch.size
                }

                fetchJob?.cancel()
                fetchStatusTv.visibility = View.VISIBLE
                fetchProgress.visibility = View.VISIBLE
                fetchProgress.progress = 0
                fetchBtn.isEnabled = false
                fetchBtn.alpha = 0.7f

                fetchJob = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                    try {
                        val editor = prefs.edit()
                        var completed = 0
                        val totalDays = datesToFetch.size
                        for (batch in datesToFetch.chunked(5)) {
                            fetchStatusTv.text = "جارِ جلب البيانات بالتوازي ($completed من $totalDays يوم)..."
                            val batchResults: List<Pair<String, List<RadiationCase>>> = withContext(Dispatchers.IO) {
                                coroutineScope {
                                    batch.map { dStr ->
                                        async {
                                            dStr to repo.fetchCases(status = selectedStatus, dateStr = dStr)
                                        }
                                    }.awaitAll()
                                }
                            }
                            batchResults.forEach { (dStr, cases) ->
                                liveCasesByDate[dStr] = cases
                                val dPatients = cases.map { it.patientId }.filter { it.isNotBlank() }.distinct().size
                                editor.putInt("daily_total_$dStr", cases.size)
                                editor.putInt("daily_patients_$dStr", dPatients)
                            }
                            editor.apply()
                            completed += batch.size
                            fetchProgress.progress = (completed * 100) / totalDays
                            renderAll()
                        }
                        fetchStatusTv.text = "تم حساب $totalDays يوم مباشرةً من سيستم النفيس بسرعة عالية ✅"
                        fetchStatusTv.setTextColor(Color.parseColor("#34D399"))
                    } catch (_: SessionExpiredException) {
                        fetchStatusTv.text = "انتهت جلسة النفيس — سجّل الدخول أولاً"
                        fetchStatusTv.setTextColor(Color.parseColor("#F87171"))
                    } catch (e: Exception) {
                        fetchStatusTv.text = "تعذر الجلب: ${e.message ?: "خطأ في الاتصال"}"
                        fetchStatusTv.setTextColor(Color.parseColor("#F87171"))
                    } finally {
                        fetchBtn.isEnabled = true
                        fetchBtn.alpha = 1f
                    }
                }
            }
        }

        modFilterDefs.forEachIndexed { idx, (id, label) ->
            val tv = TextView(ctx).apply {
                text = label
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(ctx, 12), dp(ctx, 6), dp(ctx, 12), dp(ctx, 6))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    if (idx < modFilterDefs.lastIndex) marginEnd = dp(ctx, 6)
                }
                setOnClickListener {
                    selectedMod = id
                    renderAll()
                }
            }
            modFilterViews[id] = tv
            modFilterRow.addView(tv)
        }
        modFilterScroll.addView(modFilterRow)
        box.addView(modFilterScroll)

        metricDefs.forEachIndexed { idx, (mk, label) ->
            val tv = TextView(ctx).apply {
                text = label
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(ctx, 4), dp(ctx, 7), dp(ctx, 4), dp(ctx, 7))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < metricDefs.lastIndex) marginEnd = dp(ctx, 5)
                }
                setOnClickListener {
                    selectedMetric = mk
                    prefs.edit().putString("analytics_metric", mk).apply()
                    renderAll()
                }
            }
            metricViews[mk] = tv
            metricRow.addView(tv)
        }
        box.addView(metricRow)
        box.addView(dynamicContainer)
        renderAll()

        // أزرار النسخ والمشاركة
        val actionRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(ctx, 12)
            }
        }
        actionRow.addView(TextView(ctx).apply {
            text = "نسخ التقرير"
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = roundedBg(ctx, "#1F6FEB", 9f, null)
            setPadding(dp(ctx, 10), dp(ctx, 9), dp(ctx, 10), dp(ctx, 9))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(ctx, 6) }
            setOnClickListener {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                cm?.setPrimaryClip(android.content.ClipData.newPlainText("NafisAnalytics", lastReportText))
                Toast.makeText(ctx, "تم نسخ تقرير التحليلات", Toast.LENGTH_SHORT).show()
            }
        })
        actionRow.addView(TextView(ctx).apply {
            text = "مشاركة التقرير"
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = roundedBg(ctx, "#10B981", 9f, null)
            setPadding(dp(ctx, 10), dp(ctx, 9), dp(ctx, 10), dp(ctx, 9))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, lastReportText)
                }
                ctx.startActivity(Intent.createChooser(sendIntent, "مشاركة تقرير التحليلات"))
            }
        })
        box.addView(actionRow)

        box.addView(TextView(ctx).apply {
            text = "📄 تصدير تقرير PDF احترافي (بالشعار والرسوم البيانية)"
            setTextColor(Color.WHITE)
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = roundedBg(ctx, "#7C3AED", 9f, null)
            setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(ctx, 12)
            }
            setOnClickListener { exportPdfAction?.invoke() }
        })

        // قسم توزيع أجهزة اليوم
        box.addView(TextView(ctx).apply {
            text = "🏥 توزيع الأجهزة والفحوصات اليوم ($todayTotalAll فحص • $todayPatientsAll مريض)"
            setTextColor(Color.parseColor("#F0F6FC"))
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(ctx, 8))
        })

        val total = allScans.size.coerceAtLeast(1)
        val dexaCount = allScans.count { isDexa(it) }
        val otherCount = allScans.count { it.modality == "OTHER" && !isDexa(it) }
        val mods = listOf(
            Triple("MRI (رنين)", allScans.count { it.modality == "MRI" }, "#C9A7FF"),
            Triple("CT (مقطعية)", allScans.count { it.modality == "CT" }, "#79C0FF"),
            Triple("CR (عادية)", allScans.count { it.modality == "CR" }, "#56D364"),
            Triple("DEXA (هشاشة)", dexaCount, "#F2CC60"),
            Triple("أخرى", otherCount, "#8B949E")
        )

        val modCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(ctx, "#1C222B", 10f, "#2B333E")
            setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(ctx, 12)
            }
        }

        for ((label, count, colorHex) in mods) {
            val pct = if (allScans.isEmpty()) 0 else (count * 100) / total
            val header = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            header.addView(TextView(ctx).apply {
                text = label
                setTextColor(Color.parseColor("#F0F6FC"))
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            header.addView(TextView(ctx).apply {
                text = "$count فحص (${fmtPct(count, total)})"
                setTextColor(Color.parseColor(colorHex))
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
            })
            modCard.addView(header)
            modCard.addView(ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                progress = pct
                progressTintList = ColorStateList.valueOf(Color.parseColor(colorHex))
                progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#2B333E"))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 6)).apply {
                    topMargin = dp(ctx, 4); bottomMargin = dp(ctx, 9)
                }
            })
        }
        box.addView(modCard)

        // قسم أكثر أيام الأسبوع زحمة (من السيستم مباشرةً أو السجل المحفوظ)
        box.addView(TextView(ctx).apply {
            text = if (liveCasesByDate.isNotEmpty()) {
                "🔥 إجمالي ومتوسط أيام الأسبوع (مباشرةً من السيستم)"
            } else {
                "🔥 أكثر أيام الأسبوع زحمة (اضغط حساب مباشر أعلاه للتحديث من السيستم)"
            }
            setTextColor(Color.parseColor("#F0F6FC"))
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(ctx, 8))
        })

        val dayTotals = IntArray(8)
        val dayCounts = IntArray(8)
        val sdf = SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH)
        val allCachedDates = mutableSetOf<String>()
        allCachedDates.addAll(liveCasesByDate.keys)
        prefs.all.keys.forEach { k ->
            if (k.startsWith("daily_total_")) allCachedDates.add(k.removePrefix("daily_total_"))
        }
        if (allCachedDates.isNotEmpty()) {
            allCachedDates.forEach { dateKey ->
                val dayCases = liveCasesByDate[dateKey]
                val totalDayCases = if (dayCases != null) {
                    dayCases.count { matchesMod(it, selectedMod) }
                } else {
                    prefs.getInt("daily_total_$dateKey", 0)
                }
                val date = sdf.parse(dateKey) ?: return@forEach
                val cal = Calendar.getInstance().apply { time = date }
                val dow = cal.get(Calendar.DAY_OF_WEEK)
                dayTotals[dow] += totalDayCases
                dayCounts[dow] += 1
            }
        } else {
            val rawHistory = prefs.getString("bonus_history_json", "{}").orEmpty()
            try {
                val obj = JSONObject(rawHistory)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val dateKey = keys.next()
                    val item = obj.optJSONObject(dateKey) ?: continue
                    val summary = item.optString("summary", "")
                    val totalDayCases = Regex("""(\d+)""").findAll(summary).sumOf { it.value.toIntOrNull() ?: 0 }
                    val date = sdf.parse(dateKey) ?: continue
                    val cal = Calendar.getInstance().apply { time = date }
                    val dow = cal.get(Calendar.DAY_OF_WEEK)
                    dayTotals[dow] += totalDayCases
                    dayCounts[dow] += 1
                }
            } catch (_: Exception) {
            }
        }

        val dayNames = listOf(
            Calendar.SATURDAY to "السبت",
            Calendar.SUNDAY to "الأحد",
            Calendar.MONDAY to "الاثنين",
            Calendar.TUESDAY to "الثلاثاء",
            Calendar.WEDNESDAY to "الأربعاء",
            Calendar.THURSDAY to "الخميس",
            Calendar.FRIDAY to "الجمعة"
        )

        val avgList = dayNames.map { (dow, name) ->
            val avg = if (dayCounts[dow] > 0) dayTotals[dow] / dayCounts[dow] else 0
            name to avg
        }
        val maxAvg = avgList.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1

        val peakCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(ctx, "#1C222B", 10f, "#2B333E")
            setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
        }

        if (avgList.all { it.second == 0 }) {
            peakCard.addView(TextView(ctx).apply {
                text = "احفظ أيامك في (حاسبة البونص ← حفظ في الشهر) عشان يظهرلك رسم بياني لأكتر أيام الأسبوع زحمة."
                setTextColor(Color.parseColor("#8B949E"))
                textSize = 12f
                gravity = Gravity.CENTER
                setPadding(dp(ctx, 8), dp(ctx, 12), dp(ctx, 8), dp(ctx, 12))
            })
        } else {
            for ((name, avg) in avgList) {
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(ctx, 6)
                    }
                }
                row.addView(TextView(ctx).apply {
                    text = name
                    setTextColor(Color.parseColor("#F0F6FC"))
                    textSize = 11.5f
                    layoutParams = LinearLayout.LayoutParams(dp(ctx, 62), ViewGroup.LayoutParams.WRAP_CONTENT)
                })
                row.addView(ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = maxAvg
                    progress = avg
                    progressTintList = ColorStateList.valueOf(Color.parseColor(if (avg == maxAvg) "#F2CC60" else "#1F6FEB"))
                    progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#2B333E"))
                    layoutParams = LinearLayout.LayoutParams(0, dp(ctx, 7), 1f).apply { marginEnd = dp(ctx, 8) }
                })
                row.addView(TextView(ctx).apply {
                    text = if (avg > 0) "$avg حالة" else "—"
                    setTextColor(Color.parseColor(if (avg == maxAvg) "#F2CC60" else "#8B949E"))
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    layoutParams = LinearLayout.LayoutParams(dp(ctx, 48), ViewGroup.LayoutParams.WRAP_CONTENT)
                })
                peakCard.addView(row)
            }
        }
        box.addView(peakCard)

        dialog.behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true
        dialog.behavior.isDraggable = false
        dialog.show()
    }
}
