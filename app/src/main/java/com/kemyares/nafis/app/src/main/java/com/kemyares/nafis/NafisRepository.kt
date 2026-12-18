package com.kemyares.nafis

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class NafisRepository(private val cookieProvider: () -> String) {
    private val client = OkHttpClient()

    suspend fun fetchCases(status: Int = 2, category: Int = 0, daysAgo: Int = 0): List<RadiationCase> =
        withContext(Dispatchers.IO) {
            val cookie = cookieProvider()
            if (cookie.isBlank()) return@withContext emptyList()

            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -daysAgo) }
            val dateStr = SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH).format(cal.time)

            val allCases = mutableListOf<RadiationCase>()
            var page = 1
            var totalPages = 1

            while (page <= totalPages) {
                val url = "https://omega.alnafis.com/his/search_patient_radiation/" +
                        "?page=$page&initial_again=true&category=$category&status=$status" +
                        "&to_date=$dateStr&from_date=$dateStr&to_time=&from_time=&name=" +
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

    private fun extractLinkFromHtml(html: String): String? {
        // 1. البحث عن رابط SonicDICOM / omegascaneg وتنظيف رموز الـ HTML مثل &amp;
        val pacsRegex = Regex("""https?://[^\s"'<>]*omegascaneg\.com[^\s"'<>]*""", RegexOption.IGNORE_CASE)
        pacsRegex.find(html)?.value?.let { return cleanUrl(it) }

        // 2. البحث جوه حقول الإدخال (input / textarea) مع استبعاد روابط النفيس نفسه
        val doc = Jsoup.parse(html)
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
                return cleanUrl(v)
            }
        }
        return null
    }

    suspend fun fetchShareLink(editUrl: String): String? = withContext(Dispatchers.IO) {
        val cookie = cookieProvider()
        if (cookie.isBlank()) return@withContext null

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
                extractLinkFromHtml(res.body?.string().orEmpty())?.let { return@withContext it }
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
                extractLinkFromHtml(res.body?.string().orEmpty())?.let { return@withContext it }
            }
        }

        null
    }
}
