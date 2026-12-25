package com.kemyares.nafis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NafisParserTest {

    @Test
    fun parseValidHtmlWithMultipleCasesAndPagination() {
        val html = """
            <html>
              <body>
                <div class="collection search-collection">
                  <a class="search-collection-item" href="/his/add_patient_radiation/10123/">
                    <span class="badge" data-badge-caption="أشعة مقطعية على المخ بالصبغة"></span>
                    <bdi>23335 - أحمد محمد حسن</bdi>
                  </a>
                  <a class="search-collection-item" href="/his/add_patient_radiation/10124/">
                    <span class="badge" data-badge-caption="رنين مغناطيسي على الفقرات القطنية"></span>
                    <bdi>23336 - فاطمة علي</bdi>
                  </a>
                </div>
                <ul class="pagination">
                  <li class="page-active"><a>2 من 5</a></li>
                </ul>
              </body>
            </html>
        """.trimIndent()

        val result = NafisParser.parse(html)

        assertEquals(2, result.cases.size)
        assertEquals(2, result.currentPage)
        assertEquals(5, result.totalPages)

        val first = result.cases[0]
        assertEquals("10123", first.orderId)
        assertEquals("23335", first.patientId)
        assertEquals("أحمد محمد حسن", first.patientName)
        assertEquals("أشعة مقطعية على المخ بالصبغة", first.examName)
        assertEquals("/his/add_patient_radiation/10123/", first.editUrl)
        assertEquals("CT", first.modality)
        assertTrue(first.isContrast)

        val second = result.cases[1]
        assertEquals("10124", second.orderId)
        assertEquals("23336", second.patientId)
        assertEquals("فاطمة علي", second.patientName)
        assertEquals("MRI", second.modality)
    }

    @Test
    fun parseEmptyHtmlReturnsDefaults() {
        val result = NafisParser.parse("<html><body></body></html>")
        assertTrue(result.cases.isEmpty())
        assertEquals(1, result.currentPage)
        assertEquals(1, result.totalPages)
    }

    @Test
    fun skipsItemsWithoutOrderIdInHref() {
        val html = """
            <div class="collection search-collection">
              <a class="search-collection-item" href="/his/other_link/">
                <span class="badge" data-badge-caption="أشعة عادية"></span>
                <bdi>11111 - مريض تجريبي</bdi>
              </a>
              <a class="search-collection-item" href="/his/add_patient_radiation/555/">
                <span class="badge" data-badge-caption="أشعة عادية على الصدر"></span>
                <bdi>22222 - سارة خالد</bdi>
              </a>
            </div>
        """.trimIndent()

        val result = NafisParser.parse(html)
        assertEquals(1, result.cases.size)
        assertEquals("555", result.cases[0].orderId)
        assertEquals("CR", result.cases[0].modality)
    }

    @Test
    fun handlesBdiWithoutDashSeparator() {
        val html = """
            <div class="collection search-collection">
              <a class="search-collection-item" href="/his/add_patient_radiation/777/">
                <span class="badge" data-badge-caption="CT Brain"></span>
                <bdi>998877</bdi>
              </a>
            </div>
        """.trimIndent()

        val result = NafisParser.parse(html)
        assertEquals(1, result.cases.size)
        assertEquals("998877", result.cases[0].patientId)
        assertEquals("998877", result.cases[0].patientName)
    }
}
