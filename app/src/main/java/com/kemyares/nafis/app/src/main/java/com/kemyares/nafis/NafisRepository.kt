package com.kemyares.nafis

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NafisRepository(private val cookieProvider: () -> String) {
    private val client = OkHttpClient()

    suspend fun fetchTodayCases(status: Int = 1, category: Int = 0): List<RadiationCase> =
        withContext(Dispatchers.IO) {
            val cookie = cookieProvider()
            if (cookie.isBlank()) return@withContext emptyList()

            val today = SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH).format(Date())
            val allCases = mutableListOf<RadiationCase>()
            var page = 1
            var totalPages = 1

            while (page <= totalPages) {
                val url = "https://omega.alnafis.com/his/search_patient_radiation/" +
                        "?page=$page&initial_again=true&category=$category&status=$status" +
                        "&to_date=$today&from_date=$today&to_time=&from_time=&name=" +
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
}
