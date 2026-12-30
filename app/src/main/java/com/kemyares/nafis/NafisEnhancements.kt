package com.kemyares.nafis

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class SharedLinkRecord(
    val title: String,
    val patientId: String,
    val url: String,
    val timestampMs: Long
)

data class SavedFilter(
    val name: String,
    val modality: String = "ALL",
    val onlyEmergency: Boolean = false,
    val onlyContrast: Boolean = false,
    val query: String = ""
)

data class BonusGoalProgress(
    val monthlyGoal: Int,
    val currentCount: Int,
    val percent: Int,
    val remaining: Int,
    val remainingDaysInMonth: Int,
    val dailyAverageNeeded: Double
)

/**
 * سجل الروابط الأخيرة التي تمت مشاركتها من PACS (Recent Shares).
 */
object RecentSharesManager {
    private const val PREFS = "nafis_enhancements"
    private const val KEY_SHARES = "recent_shares_json"
    private const val MAX_ITEMS = 30

    fun addShare(context: Context, title: String, patientId: String, url: String) {
        if (url.isBlank()) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = getShares(context).toMutableList()
        current.removeAll { it.url == url }
        current.add(0, SharedLinkRecord(title.ifBlank { patientId }, patientId, url, System.currentTimeMillis()))
        val trimmed = current.take(MAX_ITEMS)

        val arr = JSONArray()
        for (item in trimmed) {
            arr.put(JSONObject().apply {
                put("title", item.title)
                put("patientId", item.patientId)
                put("url", item.url)
                put("timestampMs", item.timestampMs)
            })
        }
        prefs.edit().putString(KEY_SHARES, arr.toString()).apply()
    }

    fun getShares(context: Context): List<SharedLinkRecord> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_SHARES, null)
            ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        SharedLinkRecord(
                            title = o.optString("title", ""),
                            patientId = o.optString("patientId", ""),
                            url = o.optString("url", ""),
                            timestampMs = o.optLong("timestampMs", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_SHARES).apply()
    }
}

/**
 * إدارة أهداف البونص الشهرية وحساب التقدم والمتوسط اليومي المطلوب.
 */
object BonusGoalsManager {
    private const val PREFS = "nafis_enhancements"
    private const val KEY_MONTHLY_GOAL = "monthly_bonus_goal"

    fun setMonthlyGoal(context: Context, goal: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_MONTHLY_GOAL, goal.coerceAtLeast(1)).apply()
    }

    fun getMonthlyGoal(context: Context): Int {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_MONTHLY_GOAL, 200)
    }

    fun calculateProgress(context: Context, currentCount: Int): BonusGoalProgress {
        val goal = getMonthlyGoal(context)
        val cal = Calendar.getInstance()
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val today = cal.get(Calendar.DAY_OF_MONTH)
        val remainingDays = (maxDay - today + 1).coerceAtLeast(1)
        val remaining = (goal - currentCount).coerceAtLeast(0)
        val percent = ((currentCount * 100.0) / goal).toInt().coerceIn(0, 100)
        val dailyNeeded = remaining.toDouble() / remainingDays.toDouble()
        return BonusGoalProgress(
            monthlyGoal = goal,
            currentCount = currentCount,
            percent = percent,
            remaining = remaining,
            remainingDaysInMonth = remainingDays,
            dailyAverageNeeded = dailyNeeded
        )
    }
}

/**
 * حفظ الفلاتر الجاهزة (مثل: حالات اليوم، الطوارئ، CT/MRI).
 */
object SavedFiltersManager {
    private const val PREFS = "nafis_enhancements"
    private const val KEY_FILTERS = "saved_filters_json"

    fun saveFilter(context: Context, filter: SavedFilter) {
        val list = getFilters(context).toMutableList()
        list.removeAll { it.name.equals(filter.name, ignoreCase = true) }
        list.add(filter)
        val arr = JSONArray()
        for (f in list) {
            arr.put(JSONObject().apply {
                put("name", f.name)
                put("modality", f.modality)
                put("onlyEmergency", f.onlyEmergency)
                put("onlyContrast", f.onlyContrast)
                put("query", f.query)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_FILTERS, arr.toString()).apply()
    }

    fun getFilters(context: Context): List<SavedFilter> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_FILTERS, null)
            ?: return listOf(
                SavedFilter("الطوارئ فقط", onlyEmergency = true),
                SavedFilter("الصبغة فقط", onlyContrast = true),
                SavedFilter("CT فقط", modality = "CT"),
                SavedFilter("MRI فقط", modality = "MRI")
            )
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        SavedFilter(
                            name = o.optString("name", ""),
                            modality = o.optString("modality", "ALL"),
                            onlyEmergency = o.optBoolean("onlyEmergency", false),
                            onlyContrast = o.optBoolean("onlyContrast", false),
                            query = o.optString("query", "")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

/**
 * تصدير سجل الحالات بصيغة CSV ومشاركته عبر FileProvider.
 */
object CsvExportHelper {
    fun buildCasesCsv(cases: List<RadiationCase>): String {
        val sb = StringBuilder()
        // UTF-8 BOM for proper Arabic display in Excel
        sb.append('\uFEFF')
        sb.appendLine("OrderID,PatientID,PatientName,Modality,ExamName,Emergency,Contrast")
        for (c in cases) {
            sb.appendLine(
                listOf(
                    c.orderId,
                    c.patientId,
                    c.patientName,
                    c.modality,
                    c.examName,
                    if (c.isEmergency) "Yes" else "No",
                    if (c.isContrast) "Yes" else "No"
                ).joinToString(",") { escapeCsv(it) }
            )
        }
        return sb.toString()
    }

    fun shareCasesCsv(context: Context, cases: List<RadiationCase>): Boolean {
        return try {
            val ts = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, "nafis_cases_$ts.csv")
            file.writeText(buildCasesCsv(cases), Charsets.UTF_8)

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Nafis Cases Report $ts")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "تصدير تقرير الحالات (CSV)"))
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun escapeCsv(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}

/**
 * إعدادات وضع عدم الاتصال (Offline Cache) وقفل البصمة (Biometric Lock).
 */
object SecurityAndCachePrefs {
    private const val PREFS = "nafis_enhancements"
    private const val KEY_BIOMETRIC = "biometric_lock_enabled"
    private const val KEY_LAST_SYNC = "last_sync_timestamp_ms"
    private const val KEY_OFFLINE_COUNT = "last_cached_case_count"

    fun setBiometricLockEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_BIOMETRIC, enabled).apply()
    }

    fun isBiometricLockEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_BIOMETRIC, false)
    }

    fun recordSync(context: Context, caseCount: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_LAST_SYNC, System.currentTimeMillis())
            .putInt(KEY_OFFLINE_COUNT, caseCount)
            .apply()
    }

    fun getLastSyncTimestampMs(context: Context): Long {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_SYNC, 0L)
    }

    fun getLastCachedCaseCount(context: Context): Int {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_OFFLINE_COUNT, 0)
    }
}
