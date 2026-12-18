package com.kemyares.nafis

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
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

    suspend fun fetchShareLink(editUrl: String): String? = withContext(Dispatchers.IO) {
        val cookie = cookieProvider()
        if (cookie.isBlank()) return@withContext null

        val fullUrl = if (editUrl.startsWith("http")) editUrl else "https://omega.alnafis.com$editUrl"
        val request = Request.Builder()
            .url(fullUrl)
            .header("Cookie", cookie)
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Referer", "https://omega.alnafis.com/his/patient_radiation_index/")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@withContext null
            val html = response.body?.string().orEmpty()

            // البحث عن أي لينك PACS / SonicDICOM جوه صفحة الحالة
            val pacsRegex = Regex("""https?://[^\s"'<>]*omegascaneg\.com[^\s"'<>]*""", RegexOption.IGNORE_CASE)
            pacsRegex.find(html)?.value?.let { return@withContext it }

            // لو لينك الشير على دومين تاني جوه حقل input أو textarea
            val doc = Jsoup.parse(html)
            for (input in doc.select("input[value], textarea")) {
                val v = if (input.tagName() == "textarea") input.text().trim() else input.attr("value").trim()
                if (v.startsWith("http://") || v.startsWith("https://")) {
                    return@withContext v
                }
            }
            null
        }
    }
}
