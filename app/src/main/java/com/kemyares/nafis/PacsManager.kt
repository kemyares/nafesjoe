package com.kemyares.nafis

import android.content.SharedPreferences
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class PacsHistoryItem(
    val title: String,
    val url: String,
    val time: String
)

object PacsManager {
    const val PACS_BASE = "https://pacs.omegascaneg.com/viewer"
    private const val PREF_HISTORY = "pacs_share_history_json"
    private const val MAX_HISTORY = 25

    fun viewerUrl(patientId: String): String {
        return "$PACS_BASE/#/viewer?patientid=${Uri.encode(patientId.trim())}"
    }

    fun listUrl(
        patientId: String = "",
        patientNameEn: String = "",
        studyDate: String = "",
        modality: String = ""
    ): Pair<String, String> {
        val params = mutableListOf<String>()
        val idClean = patientId.trim()
        val nameClean = patientNameEn.trim()
        if (idClean.isNotEmpty()) params.add("patientid=${Uri.encode(idClean)}")
        if (nameClean.isNotEmpty()) {
            val words = nameClean.split(" ").filter { it.isNotBlank() }
            val pattern = if (words.isNotEmpty()) words.joinToString("*", prefix = "*", postfix = "*") else nameClean
            params.add("patientname=${Uri.encode(pattern)}")
        }
        if (studyDate.isNotEmpty()) params.add("studydate=$studyDate")
        if (modality.isNotEmpty()) params.add("modality=$modality")
        val query = if (params.isEmpty()) "studydate=today" else params.joinToString("&")
        val title = when {
            idClean.isNotEmpty() -> "PACS — $idClean"
            nameClean.isNotEmpty() -> "PACS — $nameClean"
            else -> "PACS List"
        }
        return "$PACS_BASE/#/list?$query" to title
    }

    fun saveShareHistory(prefs: SharedPreferences, title: String, url: String) {
        try {
            val raw = prefs.getString(PREF_HISTORY, "[]") ?: "[]"
            val arr = JSONArray(raw)
            val newArr = JSONArray()
            val timeStr = SimpleDateFormat("dd/MM HH:mm", Locale.ENGLISH).format(Calendar.getInstance().time)
            newArr.put(JSONObject().apply {
                put("title", title)
                put("url", url)
                put("time", timeStr)
            })
            var count = 1
            for (i in 0 until arr.length()) {
                if (count >= MAX_HISTORY) break
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optString("url") == url) continue
                newArr.put(obj)
                count++
            }
            prefs.edit().putString(PREF_HISTORY, newArr.toString()).apply()
        } catch (e: Exception) {
            android.util.Log.w("PacsManager", "Failed to save PACS share history", e)
        }
    }

    fun getShareHistory(prefs: SharedPreferences): List<PacsHistoryItem> {
        val list = mutableListOf<PacsHistoryItem>()
        try {
            val raw = prefs.getString(PREF_HISTORY, "[]") ?: "[]"
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val u = obj.optString("url", "")
                if (u.isNotBlank()) {
                    list.add(PacsHistoryItem(obj.optString("title", "رابط PACS"), u, obj.optString("time", "")))
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("PacsManager", "Failed to read PACS share history", e)
        }
        return list
    }

    fun removeShareHistoryAt(prefs: SharedPreferences, index: Int) {
        try {
            val raw = prefs.getString(PREF_HISTORY, "[]") ?: "[]"
            val arr = JSONArray(raw)
            val newArr = JSONArray()
            for (i in 0 until arr.length()) {
                if (i != index) arr.optJSONObject(i)?.let { newArr.put(it) }
            }
            prefs.edit().putString(PREF_HISTORY, newArr.toString()).apply()
        } catch (e: Exception) {
            android.util.Log.w("PacsManager", "Failed to remove PACS share history entry at index $index", e)
        }
    }
}
