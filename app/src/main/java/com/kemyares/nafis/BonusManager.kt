package com.kemyares.nafis

import android.app.AlertDialog
import android.content.Context
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.bottomsheet.BottomSheetDialog
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

object BonusManager {

    data class SpecialRule(
        val keyword: String,
        val amount: Int,
        val modality: String = "ALL"
    )

    private const val BG_SURFACE = "#161B22"
    private const val BG_ALT = "#1C222B"
    private const val BORDER = "#2B333E"
    private const val TEXT_PRIMARY = "#F0F6FC"
    private const val TEXT_SECONDARY = "#8B949E"
    private const val BLUE = "#1F6FEB"
    private const val BLUE_SOFT = "#162436"
    private const val BLUE_TEXT = "#79C0FF"
    private const val GREEN = "#1F6F43"
    private const val GREEN_SOFT = "#12291C"
    private const val GREEN_TEXT = "#56D364"
    private const val AMBER_SOFT = "#2A2111"
    private const val AMBER_TEXT = "#F2CC60"
    private const val RED_SOFT = "#271416"
    private const val RED_TEXT = "#FF9492"
    private const val TEAL = "#0E6251"

    private fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    private fun roundedBg(ctx: Context, fillHex: String, radiusDp: Float = 9f, strokeHex: String? = null): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusDp * ctx.resources.displayMetrics.density
            setColor(Color.parseColor(fillHex))
            if (strokeHex != null) setStroke(dp(ctx, 1).coerceAtLeast(1), Color.parseColor(strokeHex))
        }
    }

    private fun rippleBg(ctx: Context, fillHex: String, strokeHex: String? = null, radiusDp: Float = 9f): RippleDrawable {
        return RippleDrawable(
            ColorStateList.valueOf(Color.parseColor("#33FFFFFF")),
            roundedBg(ctx, fillHex, radiusDp, strokeHex),
            roundedBg(ctx, "#FFFFFF", radiusDp)
        )
    }

    private fun makeBtn(
        ctx: Context, label: String, bgHex: String, strokeHex: String? = null,
        textHex: String = TEXT_PRIMARY, textSizeSp: Float = 11.5f, padHDp: Int = 10, padVDp: Int = 8, radiusDp: Float = 9f
    ): TextView {
        return TextView(ctx).apply {
            text = label; setTextColor(Color.parseColor(textHex)); textSize = textSizeSp; typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER; isClickable = true; isFocusable = true
            background = rippleBg(ctx, bgHex, strokeHex, radiusDp)
            setPadding(dp(ctx, padHDp), dp(ctx, padVDp), dp(ctx, padHDp), dp(ctx, padVDp))
        }
    }

    private fun createSheet(ctx: Context, title: String, subtitle: String? = null): Pair<BottomSheetDialog, LinearLayout> {
        val dialog = BottomSheetDialog(ctx)
        val density = ctx.resources.displayMetrics.density
        val scroll = ScrollView(ctx).apply { isVerticalScrollBarEnabled = false }
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE; val r = 18f * density
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f); setColor(Color.parseColor(BG_SURFACE))
            }
            setPadding(dp(ctx, 16), dp(ctx, 10), dp(ctx, 16), dp(ctx, 18))
        }
        box.addView(View(ctx).apply {
            background = roundedBg(ctx, "#3B4452", 3f)
            layoutParams = LinearLayout.LayoutParams(dp(ctx, 40), dp(ctx, 4)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(ctx, 10) }
        })
        box.addView(TextView(ctx).apply { text = title; setTextColor(Color.parseColor(TEXT_PRIMARY)); textSize = 15.5f; typeface = Typeface.DEFAULT_BOLD })
        if (!subtitle.isNullOrBlank()) {
            box.addView(TextView(ctx).apply { text = subtitle; setTextColor(Color.parseColor(TEXT_SECONDARY)); textSize = 11.5f; setPadding(0, dp(ctx, 2), 0, dp(ctx, 10)) })
        } else {
            box.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(ctx, 10)) })
        }
        scroll.addView(box)
        dialog.setContentView(scroll)
        dialog.setOnShowListener { dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.setBackgroundColor(Color.TRANSPARENT) }
        return dialog to box
    }

    // --- تنبيه الاقتراب من التارجت أو كسره (مرة واحدة يوميًا لكل جهاز) ---
    fun checkTargetAlerts(ctx: Context, prefs: SharedPreferences, confirmedCases: List<RadiationCase>, dateStr: String) {
        val includeAmpoules = prefs.getBoolean("bonus_include_ampoules", false)
        val active = if (includeAmpoules) confirmedCases else confirmedCases.filter { !it.isContrastAmpoule }
        val countMode = prefs.getString("bonus_count_mode", "EXAMS") ?: "EXAMS"

        for (mod in listOf("CT", "MRI", "CR")) {
            val minTarget = prefs.getInt("bonus_min_$mod", when (mod) { "CT" -> 15; "MRI" -> 12; else -> 20 })
            if (minTarget <= 0) continue
            val modList = active.filter { it.modality == mod }
            val count = if (countMode == "PATIENTS") modList.map { it.patientId }.distinct().size else modList.size

            val hitKey = "target_hit_${mod}_$dateStr"
            val nearKey = "target_near_${mod}_$dateStr"

            if (count >= minTarget && !prefs.getBoolean(hitKey, false)) {
                prefs.edit().putBoolean(hitKey, true).putBoolean(nearKey, true).apply()
                Toast.makeText(ctx, "🎉 مبروك! عدّيت تارجت $mod ($count/$minTarget) وبدأت البونص!", Toast.LENGTH_LONG).show()
                return
            } else if (count == minTarget - 1 && !prefs.getBoolean(nearKey, false)) {
                prefs.edit().putBoolean(nearKey, true).apply()
                Toast.makeText(ctx, "🔥 فاضل حالة واحدة بس وتبدأ بونص $mod ($count/$minTarget)!", Toast.LENGTH_LONG).show()
                return
            }
        }
    }

    private fun getSpecialRules(prefs: SharedPreferences): MutableList<SpecialRule> {
        val raw = prefs.getString("bonus_special_rules_json", "[]").orEmpty()
        val list = mutableListOf<SpecialRule>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(SpecialRule(o.optString("keyword", ""), o.optInt("amount", 0), o.optString("modality", "ALL")))
            }
        } catch (e: Exception) {
            android.util.Log.w("BonusManager", "Failed to parse bonus_special_rules_json", e)
        }
        return list.filter { it.keyword.isNotBlank() && it.amount > 0 }.toMutableList()
    }

    private fun saveSpecialRules(prefs: SharedPreferences, rules: List<SpecialRule>) {
        val arr = JSONArray()
        for (r in rules) arr.put(JSONObject().apply { put("keyword", r.keyword); put("amount", r.amount); put("modality", r.modality) })
        prefs.edit().putString("bonus_special_rules_json", arr.toString()).apply()
    }

    fun exportToJson(prefs: SharedPreferences, target: JSONObject) {
        target.put("bonus_min_CT", prefs.getInt("bonus_min_CT", 15))
        target.put("bonus_rate_CT", prefs.getInt("bonus_rate_CT", 10))
        target.put("bonus_min_MRI", prefs.getInt("bonus_min_MRI", 12))
        target.put("bonus_rate_MRI", prefs.getInt("bonus_rate_MRI", 15))
        target.put("bonus_min_CR", prefs.getInt("bonus_min_CR", 20))
        target.put("bonus_rate_CR", prefs.getInt("bonus_rate_CR", 5))
        target.put("bonus_contrast_extra", prefs.getInt("bonus_contrast_extra", 0))
        target.put("bonus_include_ampoules", prefs.getBoolean("bonus_include_ampoules", false))
        target.put("bonus_count_mode", prefs.getString("bonus_count_mode", "EXAMS"))
        target.put("bonus_special_rules_json", prefs.getString("bonus_special_rules_json", "[]"))
        target.put("bonus_history_json", prefs.getString("bonus_history_json", "{}"))
    }

    fun importFromJson(prefs: SharedPreferences, src: JSONObject) {
        prefs.edit()
            .putInt("bonus_min_CT", src.optInt("bonus_min_CT", 15))
            .putInt("bonus_rate_CT", src.optInt("bonus_rate_CT", 10))
            .putInt("bonus_min_MRI", src.optInt("bonus_min_MRI", 12))
            .putInt("bonus_rate_MRI", src.optInt("bonus_rate_MRI", 15))
            .putInt("bonus_min_CR", src.optInt("bonus_min_CR", 20))
            .putInt("bonus_rate_CR", src.optInt("bonus_rate_CR", 5))
            .putInt("bonus_contrast_extra", src.optInt("bonus_contrast_extra", 0))
            .putBoolean("bonus_include_ampoules", src.optBoolean("bonus_include_ampoules", false))
            .putString("bonus_count_mode", src.optString("bonus_count_mode", "EXAMS"))
            .putString("bonus_special_rules_json", src.optString("bonus_special_rules_json", "[]"))
            .putString("bonus_history_json", src.optString("bonus_history_json", "{}"))
            .apply()
    }

    fun showBonusSheet(
        ctx: Context, prefs: SharedPreferences, cases: List<RadiationCase>, dateStr: String,
        onSendWhatsApp: (String) -> Unit, onCopy: (String) -> Unit
    ) {
        val (dialog, container) = createSheet(ctx, "حاسبة البونص — $dateStr", "تحسب تلقائيًا من الحالات المعروضة حاليًا")

        var includeAmpoules = prefs.getBoolean("bonus_include_ampoules", false)
        var countMode = prefs.getString("bonus_count_mode", "EXAMS") ?: "EXAMS"
        var splitBy = prefs.getInt("bonus_split_count", 1).coerceAtLeast(1)
        val manualDelta = mutableMapOf("CT" to 0, "MRI" to 0, "CR" to 0)

        val contentBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        container.addView(contentBox)

        fun render() {
            contentBox.removeAllViews()
            val activeCases = if (includeAmpoules) cases else cases.filter { !it.isContrastAmpoule }
            val contrastExtraRate = prefs.getInt("bonus_contrast_extra", 0)
            val specialRules = getSpecialRules(prefs)

            fun countFor(mod: String): Int {
                val modList = activeCases.filter { it.modality == mod }
                val base = if (countMode == "PATIENTS") modList.map { it.patientId }.distinct().size else modList.size
                return max(0, base + (manualDelta[mod] ?: 0))
            }

            val mods = listOf("CT" to "المقطعية (CT)", "MRI" to "الرنين (MRI)", "CR" to "العادية (CR)")
            var totalBonus = 0
            val summaryParts = mutableListOf<String>()
            val detailLines = mutableListOf<String>()

            val modCards = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            for ((mod, title) in mods) {
                val minTarget = prefs.getInt("bonus_min_$mod", when (mod) { "CT" -> 15; "MRI" -> 12; else -> 20 })
                val rate = prefs.getInt("bonus_rate_$mod", when (mod) { "CT" -> 10; "MRI" -> 15; else -> 5 })
                val count = countFor(mod)
                val extraCount = max(0, count - minTarget)
                val modBonus = extraCount * rate
                totalBonus += modBonus
                summaryParts.add("$mod:$count")

                val card = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL; background = roundedBg(ctx, BG_ALT, 10f, BORDER)
                    setPadding(dp(ctx, 11), dp(ctx, 9), dp(ctx, 11), dp(ctx, 9))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 7) }
                }

                val topRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                topRow.addView(TextView(ctx).apply {
                    text = title; setTextColor(Color.parseColor(TEXT_PRIMARY)); textSize = 13f; typeface = Typeface.DEFAULT_BOLD
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                topRow.addView(makeBtn(ctx, "−", BG_SURFACE, BORDER, TEXT_PRIMARY, 13f, 9, 2, 6f).apply {
                    setOnClickListener { manualDelta[mod] = (manualDelta[mod] ?: 0) - 1; render() }
                })
                topRow.addView(TextView(ctx).apply {
                    text = "$count / $minTarget"; setTextColor(Color.parseColor(if (extraCount > 0) GREEN_TEXT else BLUE_TEXT))
                    textSize = 12f; typeface = Typeface.DEFAULT_BOLD; setPadding(dp(ctx, 8), 0, dp(ctx, 8), 0)
                })
                topRow.addView(makeBtn(ctx, "+", BG_SURFACE, BORDER, TEXT_PRIMARY, 13f, 9, 2, 6f).apply {
                    setOnClickListener { manualDelta[mod] = (manualDelta[mod] ?: 0) + 1; render() }
                })
                card.addView(topRow)

                card.addView(ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = max(1, minTarget); progress = count.coerceAtMost(max(1, minTarget))
                    progressTintList = ColorStateList.valueOf(Color.parseColor(if (extraCount > 0) GREEN_TEXT else BLUE))
                    progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor(BORDER))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 4)).apply { topMargin = dp(ctx, 6); bottomMargin = dp(ctx, 5) }
                })

                val infoText = if (extraCount > 0) "زيادة $extraCount × $rate ج = $modBonus ج" else "فاضل ${max(0, minTarget - count)} على البونص (سعر الحالة: $rate ج)"
                detailLines.add("• $title: $count (تارجت $minTarget) ← $modBonus ج")
                card.addView(TextView(ctx).apply { text = infoText; setTextColor(Color.parseColor(if (extraCount > 0) GREEN_TEXT else TEXT_SECONDARY)); textSize = 11.5f })
                modCards.addView(card)
            }

            val extraBox = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            if (contrastExtraRate > 0) {
                val contrastCount = activeCases.count { it.isContrast && !it.isContrastAmpoule }
                val cBonus = contrastCount * contrastExtraRate
                if (contrastCount > 0) {
                    totalBonus += cBonus
                    detailLines.add("• بونص الصبغة الإضافي: $contrastCount × $contrastExtraRate = $cBonus ج")
                    extraBox.addView(TextView(ctx).apply {
                        text = "💉 بونص الصبغة الإضافي: $contrastCount × $contrastExtraRate ج = $cBonus ج"
                        setTextColor(Color.parseColor(AMBER_TEXT)); textSize = 12f
                        background = roundedBg(ctx, AMBER_SOFT, 8f, BORDER); setPadding(dp(ctx, 10), dp(ctx, 7), dp(ctx, 10), dp(ctx, 7))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 6) }
                    })
                }
            }

            for (rule in specialRules) {
                val matchedCount = activeCases.count { c -> (rule.modality == "ALL" || c.modality == rule.modality) && c.examName.contains(rule.keyword, ignoreCase = true) }
                if (matchedCount > 0) {
                    val sBonus = matchedCount * rule.amount
                    totalBonus += sBonus
                    detailLines.add("• حالة خاصة (${rule.keyword}): $matchedCount × ${rule.amount} = $sBonus ج")
                    extraBox.addView(TextView(ctx).apply {
                        text = "⭐ بونص خاص (${rule.keyword}): $matchedCount × ${rule.amount} ج = $sBonus ج"
                        setTextColor(Color.parseColor(BLUE_TEXT)); textSize = 12f
                        background = roundedBg(ctx, BLUE_SOFT, 8f, BORDER); setPadding(dp(ctx, 10), dp(ctx, 7), dp(ctx, 10), dp(ctx, 7))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 6) }
                    })
                }
            }

            val netBonus = (totalBonus.toDouble() / splitBy).roundToInt()

            val kpiCard = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = roundedBg(ctx, GREEN_SOFT, 12f, GREEN)
                setPadding(dp(ctx, 14), dp(ctx, 12), dp(ctx, 14), dp(ctx, 12))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 9) }
            }
            kpiCard.addView(TextView(ctx).apply { text = if (splitBy > 1) "نصيبك من البونص (÷ $splitBy)" else "إجمالي بونص اليوم"; setTextColor(Color.parseColor(TEXT_SECONDARY)); textSize = 11.5f })
            kpiCard.addView(TextView(ctx).apply { text = "$netBonus جنيه"; setTextColor(Color.parseColor(GREEN_TEXT)); textSize = 24f; typeface = Typeface.DEFAULT_BOLD })
            if (splitBy > 1) kpiCard.addView(TextView(ctx).apply { text = "الإجمالي قبل القسمة: $totalBonus جنيه"; setTextColor(Color.parseColor(TEXT_SECONDARY)); textSize = 11f })
            contentBox.addView(kpiCard)

            val quickScroll = HorizontalScrollView(ctx).apply {
                isHorizontalScrollBarEnabled = false
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 9) }
            }
            val quickRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            quickRow.addView(makeBtn(ctx, if (includeAmpoules) "✓ شامل الأمبولات" else "بدون الأمبولات", if (includeAmpoules) BLUE_SOFT else BG_ALT, BORDER, if (includeAmpoules) BLUE_TEXT else TEXT_SECONDARY, 11f, 9, 6, 14f).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(ctx, 5) }
                setOnClickListener { includeAmpoules = !includeAmpoules; prefs.edit().putBoolean("bonus_include_ampoules", includeAmpoules).apply(); render() }
            })
            quickRow.addView(makeBtn(ctx, if (countMode == "EXAMS") "الحساب: بالفحوصات" else "الحساب: بالمرضى", BG_ALT, BORDER, TEXT_PRIMARY, 11f, 9, 6, 14f).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(ctx, 5) }
                setOnClickListener { countMode = if (countMode == "EXAMS") "PATIENTS" else "EXAMS"; prefs.edit().putString("bonus_count_mode", countMode).apply(); render() }
            })
            quickRow.addView(makeBtn(ctx, "قسمة الشيفت: ÷$splitBy", if (splitBy > 1) AMBER_SOFT else BG_ALT, BORDER, if (splitBy > 1) AMBER_TEXT else TEXT_PRIMARY, 11f, 9, 6, 14f).apply {
                setOnClickListener { splitBy = if (splitBy >= 4) 1 else splitBy + 1; prefs.edit().putInt("bonus_split_count", splitBy).apply(); render() }
            })
            quickScroll.addView(quickRow)
            contentBox.addView(quickScroll)
            contentBox.addView(modCards)
            contentBox.addView(extraBox)

            val rlm = "\u200F"
            val reportMsg = buildString {
                appendLine("${rlm}💰 *حساب بونص اليوم* — $dateStr")
                appendLine("────────────────")
                detailLines.forEach { appendLine("$rlm$it") }
                appendLine("────────────────")
                if (splitBy > 1) appendLine("${rlm}الإجمالي: *$totalBonus ج* (÷ $splitBy)")
                append("${rlm}الصافي: *$netBonus جنيه*")
            }

            val row1 = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(ctx, 4); bottomMargin = dp(ctx, 6) }
            }
            row1.addView(makeBtn(ctx, "💾 حفظ", GREEN, null, "#FFFFFF", 11.5f, 6, 9, 9f).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(ctx, 5) }
                setOnClickListener {
                    saveDayBonus(prefs, dateStr, totalBonus, splitBy, netBonus, summaryParts.joinToString(" | "))
                    Toast.makeText(ctx, "تم حفظ بونص $dateStr ($netBonus ج)", Toast.LENGTH_SHORT).show()
                }
            })
            row1.addView(makeBtn(ctx, "واتساب", TEAL, null, "#FFFFFF", 11.5f, 6, 9, 9f).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f).apply { marginEnd = dp(ctx, 5) }
                setOnClickListener { onSendWhatsApp(reportMsg) }
            })
            row1.addView(makeBtn(ctx, "📷 صورة", BLUE, null, "#FFFFFF", 11.5f, 6, 9, 9f).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f)
                setOnClickListener { ProTools.shareReportAsImage(ctx, "تقرير بونص اليوم", dateStr, reportMsg) }
            })
            contentBox.addView(row1)

            val row2 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            row2.addView(makeBtn(ctx, "⚙️ إعدادات القواعد", BLUE_SOFT, BORDER, BLUE_TEXT, 11.5f, 6, 9, 9f).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(ctx, 5) }
                setOnClickListener {
                    dialog.dismiss()
                    showBonusSettingsSheet(ctx, prefs) { showBonusSheet(ctx, prefs, cases, dateStr, onSendWhatsApp, onCopy) }
                }
            })
            row2.addView(makeBtn(ctx, "📅 سجل الشهر", BG_ALT, BORDER, TEXT_PRIMARY, 11.5f, 6, 9, 9f).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { dialog.dismiss(); showMonthlyHistorySheet(ctx, prefs, onSendWhatsApp, onCopy) }
            })
            contentBox.addView(row2)
        }

        render()
        dialog.show()
    }

    private fun showBonusSettingsSheet(ctx: Context, prefs: SharedPreferences, onDone: () -> Unit) {
        val (dialog, container) = createSheet(ctx, "إعدادات قواعد البونص", "حدد التارجت وسعر الحالة لكل جهاز، وأضف الحالات ذات البونص المختلف")
        fun makeNumInput(value: Int) = EditText(ctx).apply {
            setText(value.toString()); inputType = InputType.TYPE_CLASS_NUMBER; setTextColor(Color.parseColor(TEXT_PRIMARY))
            textSize = 13f; gravity = Gravity.CENTER; background = roundedBg(ctx, BG_SURFACE, 7f, BORDER)
            setPadding(dp(ctx, 6), dp(ctx, 6), dp(ctx, 6), dp(ctx, 6))
        }
        val minInputs = mutableMapOf<String, EditText>()
        val rateInputs = mutableMapOf<String, EditText>()
        for ((mod, title) in listOf("CT" to "CT (مقطعية)", "MRI" to "MRI (رنين)", "CR" to "CR (عادية)")) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = roundedBg(ctx, BG_ALT, 9f, BORDER)
                setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 6) }
            }
            row.addView(TextView(ctx).apply { text = title; setTextColor(Color.parseColor(TEXT_PRIMARY)); textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD; layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f) })
            val minEd = makeNumInput(prefs.getInt("bonus_min_$mod", when (mod) { "CT" -> 15; "MRI" -> 12; else -> 20 }))
            val rateEd = makeNumInput(prefs.getInt("bonus_rate_$mod", when (mod) { "CT" -> 10; "MRI" -> 15; else -> 5 }))
            minInputs[mod] = minEd; rateInputs[mod] = rateEd
            row.addView(TextView(ctx).apply { text = "بعد:"; setTextColor(Color.parseColor(TEXT_SECONDARY)); textSize = 11f; setPadding(dp(ctx, 4), 0, dp(ctx, 4), 0) })
            row.addView(minEd.apply { layoutParams = LinearLayout.LayoutParams(dp(ctx, 48), ViewGroup.LayoutParams.WRAP_CONTENT) })
            row.addView(TextView(ctx).apply { text = "بـ:"; setTextColor(Color.parseColor(TEXT_SECONDARY)); textSize = 11f; setPadding(dp(ctx, 6), 0, dp(ctx, 4), 0) })
            row.addView(rateEd.apply { layoutParams = LinearLayout.LayoutParams(dp(ctx, 48), ViewGroup.LayoutParams.WRAP_CONTENT) })
            row.addView(TextView(ctx).apply { text = "ج"; setTextColor(Color.parseColor(GREEN_TEXT)); textSize = 11.5f; setPadding(dp(ctx, 4), 0, 0, 0) })
            container.addView(row)
        }

        val contrastRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = roundedBg(ctx, AMBER_SOFT, 9f, BORDER)
            setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 10) }
        }
        contrastRow.addView(TextView(ctx).apply { text = "💉 بونص إضافي لحالة الصبغة"; setTextColor(Color.parseColor(AMBER_TEXT)); textSize = 12f; typeface = Typeface.DEFAULT_BOLD; layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) })
        val contrastExtraEd = makeNumInput(prefs.getInt("bonus_contrast_extra", 0)).apply { layoutParams = LinearLayout.LayoutParams(dp(ctx, 56), ViewGroup.LayoutParams.WRAP_CONTENT) }
        contrastRow.addView(contrastExtraEd)
        contrastRow.addView(TextView(ctx).apply { text = "ج"; setTextColor(Color.parseColor(AMBER_TEXT)); textSize = 11.5f; setPadding(dp(ctx, 5), 0, 0, 0) })
        container.addView(contrastRow)

        container.addView(TextView(ctx).apply { text = "⭐ حالات ببونص مختلف (حسب اسم الفحص)"; setTextColor(Color.parseColor(TEXT_PRIMARY)); textSize = 13f; typeface = Typeface.DEFAULT_BOLD; setPadding(0, dp(ctx, 2), 0, dp(ctx, 6)) })
        val rulesBox = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        container.addView(rulesBox)

        fun renderSpecialRules() {
            rulesBox.removeAllViews()
            val rules = getSpecialRules(prefs)
            if (rules.isEmpty()) {
                rulesBox.addView(TextView(ctx).apply { text = "لا توجد حالات خاصة بعد (مثال: ثلاثي = 25 ج، انجيو = 30 ج)"; setTextColor(Color.parseColor(TEXT_SECONDARY)); textSize = 11.5f; setPadding(dp(ctx, 4), dp(ctx, 4), dp(ctx, 4), dp(ctx, 8)) })
            } else {
                rules.forEachIndexed { idx, r ->
                    val rRow = LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = roundedBg(ctx, BG_ALT, 8f, BORDER)
                        setPadding(dp(ctx, 10), dp(ctx, 7), dp(ctx, 10), dp(ctx, 7))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 5) }
                    }
                    rRow.addView(TextView(ctx).apply { text = "${r.keyword} [${r.modality}] ← ${r.amount} ج"; setTextColor(Color.parseColor(BLUE_TEXT)); textSize = 12f; typeface = Typeface.DEFAULT_BOLD; layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) })
                    rRow.addView(makeBtn(ctx, "حذف", RED_SOFT, BORDER, RED_TEXT, 10.5f, 8, 4, 6f).apply {
                        setOnClickListener { rules.removeAt(idx); saveSpecialRules(prefs, rules); renderSpecialRules() }
                    })
                    rulesBox.addView(rRow)
                }
            }
        }
        renderSpecialRules()

        container.addView(makeBtn(ctx, "+ إضافة حالة ببونص مختلف", BLUE_SOFT, BORDER, BLUE_TEXT, 12f, 10, 9, 9f).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(ctx, 4); bottomMargin = dp(ctx, 10) }
            setOnClickListener {
                val wrap = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(ctx, 18), dp(ctx, 10), dp(ctx, 18), dp(ctx, 6)) }
                val kwInput = EditText(ctx).apply { hint = "كلمة من اسم الفحص (مثال: ثلاثي / انجيو)"; setTextColor(Color.parseColor(TEXT_PRIMARY)); background = roundedBg(ctx, BG_ALT, 8f, BORDER); setPadding(dp(ctx, 10), dp(ctx, 9), dp(ctx, 10), dp(ctx, 9)); layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 8) } }
                val amtInput = EditText(ctx).apply { hint = "قيمة البونص بالجنيه (مثال: 25)"; inputType = InputType.TYPE_CLASS_NUMBER; setTextColor(Color.parseColor(TEXT_PRIMARY)); background = roundedBg(ctx, BG_ALT, 8f, BORDER); setPadding(dp(ctx, 10), dp(ctx, 9), dp(ctx, 10), dp(ctx, 9)) }
                wrap.addView(kwInput); wrap.addView(amtInput)
                AlertDialog.Builder(ctx).setTitle("إضافة حالة ببونص مختلف").setView(wrap).setPositiveButton("إضافة") { _, _ ->
                    val kw = kwInput.text.toString().trim(); val amt = amtInput.text.toString().trim().toIntOrNull() ?: 0
                    if (kw.isNotBlank() && amt > 0) { val list = getSpecialRules(prefs); list.add(SpecialRule(kw, amt, "ALL")); saveSpecialRules(prefs, list); renderSpecialRules() }
                }.setNegativeButton("إلغاء", null).show()
            }
        })

        container.addView(makeBtn(ctx, "✓ حفظ الإعدادات", GREEN, null, "#FFFFFF", 12.5f, 10, 10, 9f).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setOnClickListener {
                val ed = prefs.edit()
                for (mod in listOf("CT", "MRI", "CR")) {
                    ed.putInt("bonus_min_$mod", minInputs[mod]?.text?.toString()?.toIntOrNull() ?: 0)
                    ed.putInt("bonus_rate_$mod", rateInputs[mod]?.text?.toString()?.toIntOrNull() ?: 0)
                }
                ed.putInt("bonus_contrast_extra", contrastExtraEd.text.toString().toIntOrNull() ?: 0)
                ed.apply()
                Toast.makeText(ctx, "تم حفظ قواعد البونص", Toast.LENGTH_SHORT).show()
                dialog.dismiss(); onDone()
            }
        })
        dialog.show()
    }

    private fun saveDayBonus(prefs: SharedPreferences, dateStr: String, total: Int, split: Int, net: Int, summary: String) {
        val raw = prefs.getString("bonus_history_json", "{}").orEmpty()
        val obj = try { JSONObject(raw) } catch (_: Exception) { JSONObject() }
        obj.put(dateStr, JSONObject().apply { put("total", total); put("split", split); put("net", net); put("summary", summary) })
        prefs.edit().putString("bonus_history_json", obj.toString()).apply()
    }

    // --- سجل البونص الشهري + توقع آخر الشهر + مقارنة الشهر السابق ---
    private fun showMonthlyHistorySheet(
        ctx: Context, prefs: SharedPreferences, onSendWhatsApp: (String) -> Unit, onCopy: (String) -> Unit
    ) {
        val (dialog, container) = createSheet(ctx, "سجل البونص الشهري والتوقعات", "إجمالي الشهر الحالي، التوقع الشهري، والمقارنة")
        val listBox = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        container.addView(listBox)

        fun renderHistory() {
            listBox.removeAllViews()
            val raw = prefs.getString("bonus_history_json", "{}").orEmpty()
            val obj = try { JSONObject(raw) } catch (_: Exception) { JSONObject() }
            val keys = obj.keys().asSequence().toList().sortedDescending()

            if (keys.isEmpty()) {
                listBox.addView(TextView(ctx).apply {
                    text = "لا توجد أيام محفوظة في السجل بعد.\nافتح حاسبة البونص واضغط (حفظ)."
                    setTextColor(Color.parseColor(TEXT_SECONDARY)); textSize = 12.5f; gravity = Gravity.CENTER; setPadding(dp(ctx, 12), dp(ctx, 20), dp(ctx, 12), dp(ctx, 20))
                })
                return
            }

            val now = Calendar.getInstance()
            val curMonthKey = SimpleDateFormat("MM-yyyy", Locale.ENGLISH).format(now.time)
            val prevCal = (now.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
            val prevMonthKey = SimpleDateFormat("MM-yyyy", Locale.ENGLISH).format(prevCal.time)
            val daysInCurMonth = now.getActualMaximum(Calendar.DAY_OF_MONTH)

            var curMonthTotal = 0; var curMonthDays = 0; var prevMonthTotal = 0; var grandTotal = 0
            val rlm = "\u200F"
            val reportLines = mutableListOf<String>()

            for (dateKey in keys) {
                val item = obj.optJSONObject(dateKey) ?: continue
                val net = item.optInt("net", 0)
                val split = item.optInt("split", 1)
                val summary = item.optString("summary", "")
                grandTotal += net
                if (dateKey.endsWith(curMonthKey)) { curMonthTotal += net; curMonthDays++ }
                else if (dateKey.endsWith(prevMonthKey)) { prevMonthTotal += net }
                reportLines.add("${rlm}• $dateKey: *$net ج* ($summary)")

                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = roundedBg(ctx, BG_ALT, 9f, BORDER)
                    setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 6) }
                }
                val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) }
                col.addView(TextView(ctx).apply { text = "$dateKey  —  $net جنيه" + if (split > 1) " (÷$split)" else ""; setTextColor(Color.parseColor(GREEN_TEXT)); textSize = 13f; typeface = Typeface.DEFAULT_BOLD })
                if (summary.isNotBlank()) col.addView(TextView(ctx).apply { text = summary; setTextColor(Color.parseColor(TEXT_SECONDARY)); textSize = 11f })
                row.addView(col)
                row.addView(makeBtn(ctx, "حذف", RED_SOFT, BORDER, RED_TEXT, 10.5f, 8, 5, 6f).apply {
                    setOnClickListener { obj.remove(dateKey); prefs.edit().putString("bonus_history_json", obj.toString()).apply(); renderHistory() }
                })
                listBox.addView(row)
            }

            // كارت التوقع والمقارنة الشهرية
            val avgDaily = if (curMonthDays > 0) curMonthTotal / curMonthDays else 0
            val projected = avgDaily * minOf(26, daysInCurMonth)
            val diffPrev = curMonthTotal - prevMonthTotal

            val statsBox = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL; background = roundedBg(ctx, GREEN_SOFT, 10f, GREEN)
                setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 8) }
            }
            statsBox.addView(TextView(ctx).apply { text = "الشهر الحالي ($curMonthKey): $curMonthTotal جنيه ($curMonthDays يوم)"; setTextColor(Color.parseColor(GREEN_TEXT)); textSize = 14f; typeface = Typeface.DEFAULT_BOLD })
            if (curMonthDays > 0) {
                statsBox.addView(TextView(ctx).apply { text = "متوسط يومي: $avgDaily ج  •  توقع آخر الشهر: ~$projected ج"; setTextColor(Color.parseColor(TEXT_PRIMARY)); textSize = 11.5f; setPadding(0, dp(ctx, 3), 0, 0) })
            }
            if (prevMonthTotal > 0) {
                val sign = if (diffPrev >= 0) "+" else ""
                statsBox.addView(TextView(ctx).apply { text = "الشهر السابق ($prevMonthKey): $prevMonthTotal ج ($sign$diffPrev ج)"; setTextColor(Color.parseColor(AMBER_TEXT)); textSize = 11.5f; setPadding(0, dp(ctx, 2), 0, 0) })
            }
            listBox.addView(statsBox, 0)

            val fullMsg = buildString {
                appendLine("${rlm}📅 *ملخص البونص الشهري*")
                appendLine("${rlm}الشهر الحالي: *$curMonthTotal ج* (متوسط: $avgDaily ج/يوم)")
                if (curMonthDays > 0) appendLine("${rlm}توقع آخر الشهر: *~$projected ج*")
                appendLine("────────────────")
                reportLines.forEach { appendLine(it) }
                appendLine("────────────────")
                append("${rlm}الإجمالي الكلي: *$grandTotal جنيه*")
            }

            val btnRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            btnRow.addView(makeBtn(ctx, "واتساب", TEAL, null, "#FFFFFF", 12f, 6, 9, 9f).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(ctx, 5) }
                setOnClickListener { onSendWhatsApp(fullMsg) }
            })
            btnRow.addView(makeBtn(ctx, "📷 صورة", BLUE, null, "#FFFFFF", 12f, 6, 9, 9f).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(ctx, 5) }
                setOnClickListener { ProTools.shareReportAsImage(ctx, "ملخص البونص الشهري", curMonthKey, fullMsg) }
            })
            btnRow.addView(makeBtn(ctx, "📄 PDF", "#DC2626", null, "#FFFFFF", 12f, 6, 9, 9f).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f).apply { marginEnd = dp(ctx, 5) }
                setOnClickListener { ProTools.shareReportAsPdf(ctx, "ملخص البونص الشهري", curMonthKey, fullMsg) }
            })
            btnRow.addView(makeBtn(ctx, "نسخ", BG_ALT, BORDER, TEXT_PRIMARY, 12f, 6, 9, 9f).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f)
                setOnClickListener { onCopy(fullMsg); Toast.makeText(ctx, "تم نسخ ملخص البونص", Toast.LENGTH_SHORT).show() }
            })
            listBox.addView(btnRow)
        }

        renderHistory()
        dialog.show()
    }
}
