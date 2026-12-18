package com.kemyares.nafis

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class CaseDetails(
    val shareLink: String? = null,
    val visitNote: String? = null
)

class NafisRepository(private val cookieProvider: () -> String) {
    private val client = OkHttpClient()
    private val detailsCache = ConcurrentHashMap<String, CaseDetails>()

    fun clearCache() {
        detailsCache.clear()
    }

    fun todayDateStr(): String {
        return SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH).format(Date())
    }

    suspend fun fetchCases(
        status: Int = 2,
        category: Int = 0,
        dateStr: String = todayDateStr(),
        nameQuery: String = ""
    ): List<RadiationCase> = withContext(Dispatchers.IO) {
        val cookie = cookieProvider()
        if (cookie.isBlank()) return@withContext emptyList()

        val encodedName = URLEncoder.encode(nameQuery, "UTF-8")
        val allCases = mutableListOf<RadiationCase>()
        var page = 1
        var totalPages = 1

        while (page <= totalPages) {
            val url = "https://omega.alnafis.com/his/search_patient_radiation/" +
                    "?page=$page&initial_again=true&category=$category&status=$status" +
                    "&to_date=$dateStr&from_date=$dateStr&to_time=&from_time=&name=$encodedName" +
                    "&X-Requested-With=XMLHttpRequest&_=${System.currentTimeMillis()}"

            val request = Request.Builder()
                .url(url)
                .header("Cookie", cookie)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Referer", "https://omega.alnafis.com/his/patient_radiation_index/")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext allCases
                val html = response.body?.string().orEmpty()
                val result = NafisParser.parse(html)
                allCases.addAll(result.cases)
                totalPages = result.totalPages
                page++
            }
        }
        allCases
    }

    private fun extractCsrfToken(cookie: String): String {
        return Regex("""csrftoken=([^;]+)""").find(cookie)?.groupValues?.get(1)?.trim().orEmpty()
    }

    private fun cleanUrl(raw: String): String {
        return Parser.unescapeEntities(raw, false)
            .replace("&amp;", "&")
            .trim()
    }

    private fun extractDetailsFromHtml(html: String): CaseDetails {
        val doc = Jsoup.parse(html)

        // 1. استخراج لينك الشير (PACS Link)
        var shareLink: String? = null
        val pacsRegex = Regex("""https?://[^\s"'<>]*omegascaneg\.com[^\s"'<>]*""", RegexOption.IGNORE_CASE)
        shareLink = pacsRegex.find(html)?.value?.let { cleanUrl(it) }

        if (shareLink == null) {
            for (el in doc.select("input[value], textarea, a[href]")) {
                val v = when (el.tagName()) {
                    "textarea" -> el.text().trim()
                    "a" -> el.attr("href").trim()
                    else -> el.attr("value").trim()
                }
                if ((v.startsWith("http://") || v.startsWith("https://")) &&
                    !v.contains("alnafis.com", ignoreCase = true) &&
                    !v.contains("w3.org", ignoreCase = true)
                ) {
                    shareLink = cleanUrl(v)
                    break
                }
            }
        }

        // 2. استخراج ملاحظة الزيارة (الشكوى) من حقل Notes
        var visitNote: String? = null
        val inputs = doc.select("input:not([type=hidden]), textarea")
        for (el in inputs) {
            val placeholder = el.attr("placeholder")
            val name = el.attr("name")
            val id = el.attr("id")
            val isNoteField = placeholder.contains("note", ignoreCase = true) ||
                    name.contains("note", ignoreCase = true) ||
                    id.contains("note", ignoreCase = true) ||
                    placeholder.contains("ملاحظ") ||
                    name.contains("comment", ignoreCase = true)

            if (isNoteField) {
                val value = if (el.tagName() == "textarea") el.text().trim() else el.attr("value").trim()
                if (value.isNotBlank() && !value.startsWith("http", ignoreCase = true)) {
                    visitNote = Parser.unescapeEntities(value, false).trim()
                    break
                }
            }
        }

        // محاولة احتياطية: البحث عن الحقل المجاور لكلمة "ملاحظة الزيارة"
        if (visitNote == null) {
            val labelEl = doc.select("*").firstOrNull { it.ownText().contains("ملاحظة الزيارة") }
            val nearbyInput = labelEl?.parent()?.selectFirst("input:not([type=hidden]), textarea")
                ?: labelEl?.parent()?.parent()?.selectFirst("input:not([type=hidden]), textarea")
            if (nearbyInput != null) {
                val value = if (nearbyInput.tagName() == "textarea") nearbyInput.text().trim() else nearbyInput.attr("value").trim()
                if (value.isNotBlank() && !value.startsWith("http", ignoreCase = true)) {
                    visitNote = Parser.unescapeEntities(value, false).trim()
                }
            }
        }

        return CaseDetails(shareLink = shareLink, visitNote = visitNote)
    }

    suspend fun fetchCaseDetails(orderId: String, editUrl: String, forceRefresh: Boolean = false): CaseDetails =
        withContext(Dispatchers.IO) {
            if (!forceRefresh) {
                detailsCache[orderId]?.let { return@withContext it }
            }

            val cookie = cookieProvider()
            if (cookie.isBlank()) return@withContext CaseDetails()

            val fullUrl = if (editUrl.startsWith("http")) editUrl else "https://omega.alnafis.com$editUrl"
            val csrf = extractCsrfToken(cookie)

            // المحاولة الأولى: GET
            val getReq = Request.Builder()
                .url(fullUrl)
                .header("Cookie", cookie)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Referer", "https://omega.alnafis.com/his/patient_radiation_index/")
                .build()

            client.newCall(getReq).execute().use { res ->
                if (res.isSuccessful) {
                    val details = extractDetailsFromHtml(res.body?.string().orEmpty())
                    if (details.shareLink != null || details.visitNote != null) {
                        detailsCache[orderId] = details
                        return@withContext details
                    }
                }
            }

            // المحاولة الثانية: POST
            val postReq = Request.Builder()
                .url(fullUrl)
                .post(FormBody.Builder().build())
                .header("Cookie", cookie)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("X-CSRFToken", csrf)
                .header("Referer", "https://omega.alnafis.com/his/patient_radiation_index/")
                .build()

            client.newCall(postReq).execute().use { res ->
                if (res.isSuccessful) {
                    val details = extractDetailsFromHtml(res.body?.string().orEmpty())
                    detailsCache[orderId] = details
                    return@withContext details
                }
            }

            CaseDetails()
        }
}
