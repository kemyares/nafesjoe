package com.kemyares.nafis

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class SessionExpiredException : Exception("انتهت جلسة تسجيل الدخول في النفيس")

data class CaseDetails(
    val shareLink: String? = null,
    val visitNote: String? = null,
    val age: String? = null,
    val referringDoctor: String? = null,
    val requestTime: String? = null,
    val consumables: List<String> = emptyList(),
    val attachments: List<String> = emptyList()
)

class NafisRepository(private val cookieProvider: () -> String) {
    private val client = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(8, 2, TimeUnit.MINUTES))
        .retryOnConnectionFailure(true)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    private val detailsCache = ConcurrentHashMap<String, CaseDetails>()

    fun clearCache() {
        detailsCache.clear()
    }

    fun todayDateStr(): String {
        return SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH).format(Date())
    }

    private fun isLoginRedirectOrStatus(code: Int, finalUrl: String): Boolean {
        if (code == 401 || code == 403) return true
        return finalUrl.contains("/login", ignoreCase = true) ||
                finalUrl.contains("accounts/login", ignoreCase = true)
    }

    private fun isLoginHtml(html: String): Boolean {
        val lower = html.lowercase(Locale.ENGLISH)
        val hasPasswordInput = lower.contains("type=\"password\"") ||
                lower.contains("type='password'") ||
                lower.contains("name=\"password\"") ||
                lower.contains("name='password'")
        val hasAppContent = lower.contains("search-collection") ||
                lower.contains("ملاحظة الزيارة") ||
                lower.contains("add_patient_radiation") ||
                lower.contains("pacs url")
        return hasPasswordInput && !hasAppContent
    }

    suspend fun fetchCases(
        status: Int = 2,
        category: Int = 0,
        dateStr: String = todayDateStr(),
        nameQuery: String = ""
    ): List<RadiationCase> = withContext(Dispatchers.IO) {
        val cookie = cookieProvider()
        if (cookie.isBlank()) throw SessionExpiredException()

        val encodedName = URLEncoder.encode(nameQuery, "UTF-8")

        fun fetchPage(page: Int): Pair<List<RadiationCase>, Int> {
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
                val finalUrl = response.request.url.toString()
                if (isLoginRedirectOrStatus(response.code, finalUrl)) {
                    throw SessionExpiredException()
                }
                if (!response.isSuccessful) return emptyList<RadiationCase>() to 1
                val html = response.body?.string().orEmpty()
                if (isLoginHtml(html)) {
                    throw SessionExpiredException()
                }
                val result = NafisParser.parse(html)
                return result.cases to result.totalPages
            }
        }

        val (firstCases, totalPages) = fetchPage(1)
        if (totalPages <= 1) return@withContext firstCases

        val remainingCases = coroutineScope {
            (2..totalPages).map { p ->
                async(Dispatchers.IO) { fetchPage(p).first }
            }.awaitAll().flatten()
        }

        val allCases = ArrayList<RadiationCase>(firstCases.size + remainingCases.size)
        allCases.addAll(firstCases)
        allCases.addAll(remainingCases)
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

    private fun formatAge(numRaw: String, unitRaw: String): String {
        val cleanNum = numRaw.replace(",", ".").let {
            if (it.endsWith(".0")) it.dropLast(2) else it
        }
        val unit = when (unitRaw.lowercase(Locale.ENGLISH)) {
            "year", "years", "سنة", "سنه", "عام" -> "سنة"
            "month", "months", "شهر", "أشهر", "اشهر" -> "شهر"
            "day", "days", "يوم", "أيام", "ايام" -> "يوم"
            else -> unitRaw
        }
        return "$cleanNum $unit"
    }

    private fun cleanDoctorValue(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        var v = raw.trim().trimStart(':', '：', '-').trim()
        val stopMarkers = listOf("طلب في", "طلب فى", "ملاحظة الزيارة", "PACS Link", "Save Info")
        for (m in stopMarkers) {
            val idx = v.indexOf(m)
            if (idx > 0) v = v.substring(0, idx).trim()
        }
        return v.takeIf { it.isNotBlank() && it != "-" }
    }

    private fun extractLabelValue(doc: Document, labels: List<String>): String? {
        for (el in doc.select("*")) {
            val own = el.ownText().trim()
            val matchedLabel = labels.firstOrNull { own.contains(it) } ?: continue

            val afterInSelf = el.text().substringAfter(matchedLabel, "").trim().trimStart(':', '：').trim()
            if (afterInSelf.isNotBlank() && afterInSelf != "-") {
                return afterInSelf.lineSequence().firstOrNull()?.trim()
            }

            val nextText = el.nextElementSibling()?.text()?.trim()
            if (!nextText.isNullOrBlank() && nextText != "-") {
                return nextText
            }

            val parentAfter = el.parent()?.text()?.substringAfter(matchedLabel, "")?.trim()?.trimStart(':', '：')?.trim()
            if (!parentAfter.isNullOrBlank() && parentAfter != "-") {
                return parentAfter.lineSequence().firstOrNull()?.trim()
            }
        }
        return null
    }

    private fun readCellText(cell: Element): String {
        val selectedOpt = cell.selectFirst("select option[selected]")?.text()?.trim()?.takeIf { it.isNotBlank() }
            ?: cell.select("select option").firstOrNull { it.text().isNotBlank() }?.text()?.trim()
        if (selectedOpt != null) return selectedOpt

        val input = cell.selectFirst("input:not([type=hidden])")
        if (input != null) {
            val v = input.attr("value").trim()
            if (v.isNotBlank()) return v
        }

        return cell.text().trim()
    }

    private fun extractDetailsFromHtml(html: String): CaseDetails {
        val doc = Jsoup.parse(html)
        val fullText = doc.text()

        // 1. استخراج لينك الشير (PACS Link)
        val pacsRegex = Regex("""https?://[^\s"'<>]*omegascaneg\.com[^\s"'<>]*""", RegexOption.IGNORE_CASE)
        var shareLink: String? = pacsRegex.find(html)?.value?.let { cleanUrl(it) }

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

        // 2. استخراج ملاحظة الزيارة (الشكوى)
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

        // 3. استخراج السن (مثل: year / 60,0)
        val ageRegex1 = Regex("""(\d+(?:[.,]\d+)?)\s*/\s*(year|years|month|months|day|days|سنة|سنه|أشهر|اشهر|شهر|أيام|ايام|يوم)""", RegexOption.IGNORE_CASE)
        val ageRegex2 = Regex("""(year|years|month|months|day|days|سنة|سنه|أشهر|اشهر|شهر|أيام|ايام|يوم)\s*/\s*(\d+(?:[.,]\d+)?)""", RegexOption.IGNORE_CASE)
        val age = ageRegex1.find(fullText)?.let { formatAge(it.groupValues[1], it.groupValues[2]) }
            ?: ageRegex2.find(fullText)?.let { formatAge(it.groupValues[2], it.groupValues[1]) }
            ?: Regex("""(\d+)\s*(سنة|سنه|عام|شهر|يوم|years?|months?|days?)""", RegexOption.IGNORE_CASE)
                .find(fullText)?.let { formatAge(it.groupValues[1], it.groupValues[2]) }

        // 4. استخراج الطبيب المحول
        val referringDoctor = cleanDoctorValue(extractLabelValue(doc, listOf("الطبيب المحول")))

        // 5. استخراج وقت تسجيل الطلب
        val timeRaw = extractLabelValue(doc, listOf("طلب في", "طلب فى"))
        val tsRegex = Regex("""\d{4}-\d{2}-\d{2}\s+\d{1,2}:\d{2}(?:\s*[مصAMPMampm\.]{1,4})?|\d{2}-\d{2}-\d{4}\s+\d{1,2}:\d{2}(?:\s*[مصAMPMampm\.]{1,4})?""")
        val requestTime = timeRaw?.let { tsRegex.find(it)?.value?.trim() }
            ?: tsRegex.find(fullText.substringAfter("طلب", ""))?.value?.trim()

        // 6. استخراج المستهلكات من جدول المخزن
        val consumables = mutableListOf<String>()
        for (table in doc.select("table")) {
            val headerCells = table.select("thead th, tr:first-child th")
            if (headerCells.isEmpty()) continue
            val headers = headerCells.map { it.text().trim() }
            val nameIdx = headers.indexOfFirst { it.contains("الصنف") }
            val qtyIdx = headers.indexOfFirst { it.contains("الكمية") }
            val unitIdx = headers.indexOfFirst { it.contains("وحدة") || it.contains("الوحدة") }
            if (nameIdx == -1) continue

            val rows = table.select("tbody tr").ifEmpty { table.select("tr").drop(1) }
            for (row in rows) {
                val cols = row.select("td")
                if (cols.size <= nameIdx) continue
                val itemName = readCellText(cols[nameIdx])
                if (itemName.isBlank()) continue
                val qty = if (qtyIdx in cols.indices) readCellText(cols[qtyIdx]) else ""
                val unit = if (unitIdx in cols.indices) readCellText(cols[unitIdx]) else ""
                val line = buildString {
                    append(itemName)
                    if (qty.isNotBlank() || unit.isNotBlank()) {
                        append(" — ")
                        append(listOf(qty, unit).filter { it.isNotBlank() }.joinToString(" "))
                    }
                }
                consumables.add(line)
            }
            if (consumables.isNotEmpty()) break
        }

        // 7. استخراج المرفقات (Attachments) مثل صور الروشتة/الطلب المرفوعة مع الحالة
        val attachments = LinkedHashSet<String>()
        fun addAttachmentUrl(raw: String?) {
            if (raw.isNullOrBlank()) return
            val cleaned = cleanUrl(raw)
            if (cleaned.startsWith("data:", ignoreCase = true) || cleaned.startsWith("javascript:", ignoreCase = true)) return
            val lower = cleaned.lowercase(Locale.ENGLISH)
            if (lower.contains("/static/") || lower.contains("favicon") || lower.contains("logo") || lower.contains("avatar")) return
            val abs = when {
                cleaned.startsWith("http://", ignoreCase = true) || cleaned.startsWith("https://", ignoreCase = true) -> cleaned
                cleaned.startsWith("/") -> "https://omega.alnafis.com$cleaned"
                else -> "https://omega.alnafis.com/$cleaned"
            }
            attachments.add(abs)
        }

        // أ. البحث حول كلمة Attachments / المرفقات
        for (el in doc.select("*")) {
            val own = el.ownText().trim()
            if (own.contains("Attachments", ignoreCase = true) || own.contains("المرفقات")) {
                val container = el.parent() ?: el
                container.select("a[href]").forEach { a ->
                    val href = a.attr("href")
                    if (href.isNotBlank() && href != "#") addAttachmentUrl(href)
                }
                container.select("img[src]").forEach { img ->
                    addAttachmentUrl(img.attr("src"))
                }
                el.nextElementSibling()?.let { sib ->
                    sib.select("a[href]").forEach { a ->
                        val href = a.attr("href")
                        if (href.isNotBlank() && href != "#") addAttachmentUrl(href)
                    }
                    sib.select("img[src]").forEach { img ->
                        addAttachmentUrl(img.attr("src"))
                    }
                }
            }
        }

        // ب. بحث عام عن روابط وصور المرفقات (/media/ أو امتدادات الصور/PDF)
        val fileExtRegex = Regex("""\.(jpe?g|png|webp|gif|pdf)(\?.*)?$""", RegexOption.IGNORE_CASE)
        doc.select("a[href]").forEach { a ->
            val href = a.attr("href").trim()
            val lower = href.lowercase(Locale.ENGLISH)
            if (lower.contains("/media/") || lower.contains("attachment") || lower.contains("upload") || fileExtRegex.containsMatchIn(href)) {
                addAttachmentUrl(href)
            }
        }
        doc.select("img[src]").forEach { img ->
            val src = img.attr("src").trim()
            val lower = src.lowercase(Locale.ENGLISH)
            if (lower.contains("/media/") || lower.contains("attachment") || lower.contains("upload")) {
                addAttachmentUrl(src)
            }
        }

        return CaseDetails(
            shareLink = shareLink,
            visitNote = visitNote,
            age = age,
            referringDoctor = referringDoctor,
            requestTime = requestTime,
            consumables = consumables,
            attachments = attachments.toList()
        )
    }

    suspend fun fetchAttachmentBytes(url: String): ByteArray? = withContext(Dispatchers.IO) {
        val cookie = cookieProvider()
        val req = Request.Builder()
            .url(url)
            .apply {
                if (cookie.isNotBlank() && url.contains("alnafis.com", ignoreCase = true)) {
                    header("Cookie", cookie)
                }
            }
            .header("Referer", "https://omega.alnafis.com/his/patient_radiation_index/")
            .build()
        try {
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext null
                res.body?.bytes()
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchCaseDetails(orderId: String, editUrl: String, forceRefresh: Boolean = false): CaseDetails =
        withContext(Dispatchers.IO) {
            if (!forceRefresh) {
                detailsCache[orderId]?.let { return@withContext it }
            }

            val cookie = cookieProvider()
            if (cookie.isBlank()) throw SessionExpiredException()

            val fullUrl = if (editUrl.startsWith("http")) editUrl else "https://omega.alnafis.com$editUrl"
            val csrf = extractCsrfToken(cookie)

            val getReq = Request.Builder()
                .url(fullUrl)
                .header("Cookie", cookie)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Referer", "https://omega.alnafis.com/his/patient_radiation_index/")
                .build()

            client.newCall(getReq).execute().use { res ->
                if (isLoginRedirectOrStatus(res.code, res.request.url.toString())) {
                    throw SessionExpiredException()
                }
                if (res.isSuccessful) {
                    val html = res.body?.string().orEmpty()
                    if (isLoginHtml(html)) throw SessionExpiredException()
                    val details = extractDetailsFromHtml(html)
                    val hasAnyData = details.shareLink != null ||
                            details.visitNote != null ||
                            details.age != null ||
                            details.referringDoctor != null ||
                            details.requestTime != null ||
                            details.consumables.isNotEmpty() ||
                            details.attachments.isNotEmpty()
                    if (hasAnyData) {
                        detailsCache[orderId] = details
                        return@withContext details
                    }
                }
            }

            val postReq = Request.Builder()
                .url(fullUrl)
                .post(FormBody.Builder().build())
                .header("Cookie", cookie)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("X-CSRFToken", csrf)
                .header("Referer", "https://omega.alnafis.com/his/patient_radiation_index/")
                .build()

            client.newCall(postReq).execute().use { res ->
                if (isLoginRedirectOrStatus(res.code, res.request.url.toString())) {
                    throw SessionExpiredException()
                }
                if (res.isSuccessful) {
                    val html = res.body?.string().orEmpty()
                    if (isLoginHtml(html)) throw SessionExpiredException()
                    val details = extractDetailsFromHtml(html)
                    detailsCache[orderId] = details
                    return@withContext details
                }
            }

            CaseDetails()
        }

    suspend fun saveCaseInfo(
        orderId: String,
        editUrl: String,
        note: String,
        pacsUrl: String
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val cookie = cookieProvider()
        if (cookie.isBlank()) throw SessionExpiredException()

        val fullUrl = if (editUrl.startsWith("http")) editUrl else "https://omega.alnafis.com$editUrl"
        val csrf = extractCsrfToken(cookie)

        // 1. جلب HTML الصفحة الحالية لاستخراج الفورم أو رابط الحفظ والـ CSRF
        val getReq = Request.Builder()
            .url(fullUrl)
            .header("Cookie", cookie)
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Referer", "https://omega.alnafis.com/his/patient_radiation_index/")
            .build()

        val html = client.newCall(getReq).execute().use { res ->
            if (isLoginRedirectOrStatus(res.code, res.request.url.toString())) {
                throw SessionExpiredException()
            }
            if (!res.isSuccessful) return@withContext false to "HTTP ${res.code}"
            val body = res.body?.string().orEmpty()
            if (isLoginHtml(body)) throw SessionExpiredException()
            body
        }

        val doc = Jsoup.parse(html, fullUrl)
        val noteEl = doc.select("textarea, input[type=text]").firstOrNull { el ->
            val s = (el.attr("placeholder") + " " + el.attr("name") + " " + el.attr("id")).lowercase(Locale.ENGLISH)
            s.contains("note") || s.contains("شكو") || s.contains("ملاحظ")
        }
        val linkEl = doc.select("textarea, input[type=text], input[type=url]").firstOrNull { el ->
            val s = (el.attr("placeholder") + " " + el.attr("name") + " " + el.attr("id")).lowercase(Locale.ENGLISH)
            s.contains("pacs") || s.contains("url") || s.contains("link")
        }

        val noteName = noteEl?.attr("name")?.takeIf { it.isNotBlank() } ?: "notes"
        val linkName = linkEl?.attr("name")?.takeIf { it.isNotBlank() } ?: "pacs_url"

        // 2. البحث عن الفورم أو رابط الـ AJAX داخل زر Save Info أو الـ scripts
        val parentForm = noteEl?.closest("form") ?: linkEl?.closest("form")
        val actionRaw = parentForm?.attr("action")?.takeIf { it.isNotBlank() }
            ?: doc.select("button, a, input[type=submit]").firstOrNull { el ->
                val t = (el.text() + " " + el.attr("value")).lowercase(Locale.ENGLISH)
                t.contains("save info") || t.contains("save")
            }?.attr("data-url")?.takeIf { it.isNotBlank() }
            ?: Regex("""['"](/his/[^'"]*save[^'"]*|/his/[^'"]*info[^'"]*|/his/[^'"]*note[^'"]*)['"]""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.get(1)
            ?: fullUrl

        val postUrl = when {
            actionRaw.startsWith("http") -> actionRaw
            actionRaw.startsWith("/") -> "https://omega.alnafis.com$actionRaw"
            else -> fullUrl
        }

        val formBuilder = FormBody.Builder()
        if (csrf.isNotBlank()) {
            formBuilder.add("csrfmiddlewaretoken", csrf)
        }
        // الحفاظ على أي حقول hidden داخل الفورم
        parentForm?.select("input[type=hidden]")?.forEach { h ->
            val name = h.attr("name")
            if (name.isNotBlank() && name != "csrfmiddlewaretoken" && name != noteName && name != linkName) {
                formBuilder.add(name, h.attr("value"))
            }
        }
        formBuilder.add(noteName, note)
        formBuilder.add(linkName, pacsUrl)
        // إضافة أسماء بديلة شائعة احتياطياً إذا لم نجد name صريح
        if (noteEl?.attr("name").isNullOrBlank()) {
            formBuilder.add("note", note)
            formBuilder.add("visit_note", note)
        }
        if (linkEl?.attr("name").isNullOrBlank()) {
            formBuilder.add("pacs_link", pacsUrl)
            formBuilder.add("share_link", pacsUrl)
        }

        val postReq = Request.Builder()
            .url(postUrl)
            .post(formBuilder.build())
            .header("Cookie", cookie)
            .header("X-Requested-With", "XMLHttpRequest")
            .header("X-CSRFToken", csrf)
            .header("Referer", "https://omega.alnafis.com/his/patient_radiation_index/")
            .build()

        client.newCall(postReq).execute().use { res ->
            if (isLoginRedirectOrStatus(res.code, res.request.url.toString())) {
                throw SessionExpiredException()
            }
            if (!res.isSuccessful) {
                return@withContext false to "HTTP ${res.code} ($noteName / $linkName)"
            }
        }

        // 3. التحقق الفعلي من أن الحفظ تم على السيرفر
        detailsCache.remove(orderId)
        val after = fetchCaseDetails(orderId, editUrl, forceRefresh = true)
        val noteOk = note.isBlank() || (after.visitNote?.trim() == note.trim())
        val linkOk = pacsUrl.isBlank() || (after.shareLink?.trim() == pacsUrl.trim())
        if (noteOk && linkOk) {
            true to "OK"
        } else {
            false to "السيرفر لم يقبل الحفظ ($noteName / $linkName)"
        }
    }
}
