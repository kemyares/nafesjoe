package com.kemyares.nafis

import org.jsoup.Jsoup

data class ParseResult(
    val cases: List<RadiationCase>,
    val currentPage: Int,
    val totalPages: Int
)

object NafisParser {
    fun parse(html: String): ParseResult {
        val doc = Jsoup.parse(html)
        val cases = mutableListOf<RadiationCase>()

        val items = doc.select("div.collection.search-collection a.search-collection-item")
        for (el in items) {
            val href = el.attr("href")
            val orderId = Regex("""/add_patient_radiation/(\d+)/""").find(href)?.groupValues?.get(1) ?: continue

            val examName = el.selectFirst("span.badge")?.attr("data-badge-caption")?.trim().orEmpty()
            val bdiText = el.selectFirst("bdi")?.ownText()?.trim().orEmpty()

            val parts = bdiText.split("-", limit = 2)
            val patientId = parts.getOrNull(0)?.trim().orEmpty()
            val patientName = parts.getOrNull(1)?.trim() ?: bdiText

            cases.add(
                RadiationCase(
                    orderId = orderId,
                    patientId = patientId,
                    patientName = patientName,
                    examName = examName,
                    editUrl = href
                )
            )
        }

        val pageText = doc.selectFirst("ul.pagination li.page-active a")?.text().orEmpty()
        val pageMatch = Regex("""(\d+)\s+من\s+(\d+)""").find(pageText)
        val currentPage = pageMatch?.groupValues?.get(1)?.toIntOrNull() ?: 1
        val totalPages = pageMatch?.groupValues?.get(2)?.toIntOrNull() ?: 1

        return ParseResult(cases, currentPage, totalPages)
    }
}
