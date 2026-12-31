package com.kemyares.nafis

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * تحليل صور الريكوست والتقارير الطبية باستخدام:
 * - أكثر من مفتاح Gemini API (تبديل تلقائي عند الضغط أو انتهاء الحصة)
 * - مزوّد AI احتياطي (OpenRouter / Groq / OpenAI) عند فشل جميع مفاتيح Gemini
 */
object GeminiAnalyzer {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val testClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    /** تحليل نص يحتوي على مفتاح واحد أو عدة مفاتيح (كل مفتاح في سطر أو مفصول بفاصلة) */
    fun parseKeys(raw: String): List<String> =
        raw.split(Regex("[,\\n\\r;]+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    private fun compressForUpload(rawBytes: ByteArray): ByteArray {
        return try {
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            val maxDim = 1024
            var sample = 1
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2
            }
            val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = android.graphics.BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
                ?: return rawBytes
            val scale = minOf(
                1f,
                maxDim.toFloat() / maxOf(bmp.width, bmp.height).coerceAtLeast(1)
            )
            val finalBmp = if (scale < 1f) {
                android.graphics.Bitmap.createScaledBitmap(
                    bmp,
                    (bmp.width * scale).toInt().coerceAtLeast(1),
                    (bmp.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else bmp
            val baos = java.io.ByteArrayOutputStream()
            finalBmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 70, baos)
            if (finalBmp !== bmp) finalBmp.recycle()
            bmp.recycle()
            baos.toByteArray()
        } catch (_: Exception) {
            rawBytes
        }
    }

    /**
     * اختبار سريع لمفاتيح Gemini API (كل مفتاح على حدة) + المفتاح الاحتياطي إن وجد.
     */
    suspend fun testApiKeys(
        rawGeminiKeys: String,
        backupProvider: String = "OPENROUTER",
        backupKey: String = ""
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val keys = parseKeys(rawGeminiKeys)
        val lines = mutableListOf<String>()
        var anyOk = false

        if (keys.isEmpty() && backupKey.isBlank()) {
            return@withContext false to "لا توجد مفاتيح مضافة"
        }

        keys.forEachIndexed { idx, key ->
            val startMs = System.currentTimeMillis()
            val url = "https://generativelanguage.googleapis.com/v1beta/models?pageSize=5&key=$key"
            val req = Request.Builder().url(url).get().build()
            try {
                testClient.newCall(req).execute().use { res ->
                    val elapsed = System.currentTimeMillis() - startMs
                    if (res.isSuccessful) {
                        anyOk = true
                        lines.add("Gemini #${idx + 1}: شغال ✅ (${elapsed}ms)")
                    } else {
                        lines.add("Gemini #${idx + 1}: خطأ HTTP ${res.code}")
                    }
                }
            } catch (e: java.io.IOException) {
                lines.add("Gemini #${idx + 1}: timeout")
            }
        }

        val backupKeys = parseKeys(backupKey)
        if (backupKeys.isNotEmpty()) {
            val (endpoint, _) = backupEndpointAndModels(backupProvider)
            val modelsUrl = endpoint.replace("/chat/completions", "/models")
            backupKeys.forEachIndexed { idx, bk ->
                val startMs = System.currentTimeMillis()
                val req = Request.Builder()
                    .url(modelsUrl)
                    .header("Authorization", "Bearer $bk")
                    .get()
                    .build()
                try {
                    testClient.newCall(req).execute().use { res ->
                        val elapsed = System.currentTimeMillis() - startMs
                        if (res.isSuccessful) {
                            anyOk = true
                            lines.add("$backupProvider #${idx + 1}: شغال ✅ (${elapsed}ms)")
                        } else {
                            lines.add("$backupProvider #${idx + 1}: خطأ HTTP ${res.code}")
                        }
                    }
                } catch (_: java.io.IOException) {
                    lines.add("$backupProvider #${idx + 1}: timeout")
                }
            }
        }

        anyOk to lines.joinToString("\n")
    }

    private fun backupEndpointAndModels(provider: String): Pair<String, List<String>> = when (provider.uppercase()) {
        "GROQ" -> "https://api.groq.com/openai/v1/chat/completions" to listOf(
            "meta-llama/llama-4-scout-17b-16e-instruct"
        )
        "OPENAI" -> "https://api.openai.com/v1/chat/completions" to listOf("gpt-4o-mini")
        else -> "https://openrouter.ai/api/v1/chat/completions" to listOf("openrouter/free")
    }

    /** يجلب الموديلات المجانية المتاحة حالياً والتي تدعم الصور من OpenRouter مباشرةً */
    private fun discoverOpenRouterFreeVisionModels(apiKey: String): List<String> {
        return try {
            val req = Request.Builder()
                .url("https://openrouter.ai/api/v1/models")
                .header("Authorization", "Bearer $apiKey")
                .get()
                .build()
            testClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return emptyList()
                val arr = JSONObject(res.body?.string().orEmpty()).optJSONArray("data") ?: return emptyList()
                val found = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "")
                    if (!id.endsWith(":free")) continue
                    val mods = obj.optJSONObject("architecture")?.optJSONArray("input_modalities")
                    var supportsImage = false
                    if (mods != null) {
                        for (j in 0 until mods.length()) {
                            if (mods.optString(j) == "image") {
                                supportsImage = true
                                break
                            }
                        }
                    }
                    if (supportsImage) {
                        found.add(id)
                        if (found.size >= 5) break
                    }
                }
                found
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun analyzeAttachment(
        apiKey: String,
        imageBytes: ByteArray,
        extractedText: String = "",
        backupProvider: String = "OPENROUTER",
        backupKey: String = "",
        concise: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        val prompt = if (concise) {
            buildString {
                appendLine("أنت مساعد أشعة طبي. أجب بالعربية باختصار شديد بدون markdown أو ** وبحد أقصى 6 أسطر:")
                appendLine("🔬 الفحص: ...")
                appendLine("🩺 التشخيص/الشكوى: ...")
                appendLine("⚠️ ملاحظة للفني (صبغة/تحضير): ...")
                if (extractedText.isNotBlank()) {
                    appendLine("نص مساعد: ${extractedText.take(800)}")
                }
            }
        } else {
            buildString {
                appendLine("أنت مساعد أشعة طبي محترف تتحدث العربية بأسلوب واضح ومنظّم ومبسّط.")
                appendLine("لا تستخدم علامات ** أو ### أو markdown في الإجابة.")
                appendLine("اقرأ كل ما هو مكتوب داخل الصورة بعناية، ثم أجب بالعربية بهذا التنسيق بالضبط:")
                appendLine()
                appendLine("📝 نص الريكوست كما هو:")
                appendLine("...")
                appendLine()
                appendLine("🔬 نوع الفحص المطلوب:")
                appendLine("...")
                appendLine()
                appendLine("🧠 شرح الفحص والبروتوكول:")
                appendLine("(ماذا يشمل الفحص، ولماذا يُطلب، وما أهم الـ sequences)")
                appendLine()
                appendLine("🩺 شرح الأمراض والمصطلحات والتاريخ المرضي:")
                appendLine("(اشرح كل مرض أو مصطلح طبي أو اختصار موجود في الريكوست مع كتابة المصطلح بالإنجليزية بين قوسين، واشرح معناه ببساطة)")
                appendLine()
                appendLine("📋 ملخص الحالة والشكوى:")
                appendLine("...")
                appendLine()
                appendLine("⚠️ ملاحظات مهمة للفني:")
                appendLine("(الصبغة، الصيام، وظائف الكلى، أي تحضير خاص أو علامة عاجلة)")
                if (extractedText.isNotBlank()) {
                    appendLine()
                    appendLine("نص مستخرج مسبقاً للمساعدة:")
                    appendLine(extractedText.take(2000))
                }
            }
        }

        return@withContext callWithAllProviders(apiKey, backupProvider, backupKey, prompt, imageBytes, concise)
    }

    suspend fun askQuestion(
        apiKey: String,
        imageBytes: ByteArray,
        previousAnalysis: String,
        question: String,
        backupProvider: String = "OPENROUTER",
        backupKey: String = "",
        concise: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        val q = question.trim()
        require(q.isNotEmpty()) { "اكتب سؤالك أولاً" }

        val prompt = buildString {
            if (concise) {
                appendLine("أنت مساعد أشعة طبي. أجب بالعربية باختصار شديد (سطرين إلى 3 أسطر) بدون ** أو markdown.")
            } else {
                appendLine("أنت مساعد أشعة طبي محترف تتحدث العربية بوضوح واختصار.")
                appendLine("لا تستخدم علامات ** أو ### أو markdown في الإجابة.")
            }
            if (previousAnalysis.isNotBlank()) {
                appendLine("التحليل السابق لهذه الحالة:")
                appendLine(previousAnalysis.take(if (concise) 800 else 2000))
                appendLine()
            }
            appendLine("سؤال المستخدم:")
            appendLine(q)
        }

        return@withContext callWithAllProviders(apiKey, backupProvider, backupKey, prompt, imageBytes, concise)
    }

    private fun callWithAllProviders(
        rawGeminiKeys: String,
        backupProvider: String,
        backupKey: String,
        prompt: String,
        imageBytes: ByteArray,
        concise: Boolean = false
    ): String {
        val maxTokens = if (concise) 320 else 900
        val keys = parseKeys(rawGeminiKeys)
        val compressed = if (imageBytes.isNotEmpty()) compressForUpload(imageBytes) else ByteArray(0)
        val b64 = if (compressed.isNotEmpty()) Base64.encodeToString(compressed, Base64.NO_WRAP) else ""

        var lastError = "لا توجد مفاتيح AI مضافة"

        if (keys.isNotEmpty()) {
            val parts = JSONArray().apply {
                put(JSONObject().put("text", prompt))
                if (b64.isNotEmpty()) {
                    put(
                        JSONObject().put(
                            "inline_data",
                            JSONObject()
                                .put("mime_type", "image/jpeg")
                                .put("data", b64)
                        )
                    )
                }
            }

            val models = listOf("gemini-3.5-flash-lite", "gemini-3.8-flash")
            for (key in keys) {
                for (model in models) {
                    val payload = JSONObject()
                        .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
                        .put("generationConfig", JSONObject().put("maxOutputTokens", maxTokens))
                    val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$key"
                    val req = Request.Builder()
                        .url(url)
                        .post(payload.toString().toRequestBody(JSON_MEDIA))
                        .build()
                    try {
                        client.newCall(req).execute().use { res ->
                            val body = res.body?.string().orEmpty()
                            if (!res.isSuccessful) {
                                val errMsg = try {
                                    JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
                                } catch (_: Exception) { "" }
                                lastError = if (errMsg.isNotBlank()) "Gemini (${res.code}): $errMsg" else "HTTP ${res.code}"
                                // جرّب الموديل/المفتاح التالي تلقائياً
                                return@use
                            }
                            val candidates = JSONObject(body).optJSONArray("candidates") ?: return@use
                            val respParts = candidates.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
                            val out = StringBuilder()
                            if (respParts != null) {
                                for (i in 0 until respParts.length()) {
                                    val t = respParts.optJSONObject(i)?.optString("text", "").orEmpty()
                                    if (t.isNotBlank()) out.append(t)
                                }
                            }
                            val result = out.toString().replace("**", "").replace("###", "").trim()
                            if (result.isNotEmpty()) return result
                        }
                    } catch (e: java.io.IOException) {
                        lastError = "timeout ($model)"
                    }
                }
            }
        }

        // Fallback لمزوّد AI احتياطي (OpenRouter / Groq / OpenAI) مع دعم عدة مفاتيح
        val backupKeys = parseKeys(backupKey)
        if (backupKeys.isNotEmpty()) {
            val (endpoint, models) = backupEndpointAndModels(backupProvider)
            val contentArr = JSONArray().apply {
                put(JSONObject().put("type", "text").put("text", prompt))
                if (b64.isNotEmpty()) {
                    put(
                        JSONObject()
                            .put("type", "image_url")
                            .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$b64"))
                    )
                }
            }
            for (bk in backupKeys) {
                val activeModels = if (backupProvider.uppercase() == "OPENROUTER") {
                    (discoverOpenRouterFreeVisionModels(bk) + models).distinct()
                } else {
                    models
                }
                for (model in activeModels) {
                    val payload = JSONObject()
                        .put("model", model)
                        .put("max_tokens", maxTokens)
                        .put(
                            "messages",
                            JSONArray().put(
                                JSONObject().put("role", "user").put("content", contentArr)
                            )
                        )
                    val req = Request.Builder()
                        .url(endpoint)
                        .header("Authorization", "Bearer $bk")
                        .post(payload.toString().toRequestBody(JSON_MEDIA))
                        .build()
                    try {
                        client.newCall(req).execute().use { res ->
                            val body = res.body?.string().orEmpty()
                            if (!res.isSuccessful) {
                                val errMsg = try {
                                    JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
                                } catch (_: Exception) { "" }
                                lastError = if (errMsg.isNotBlank()) "$backupProvider ($model / ${res.code}): $errMsg" else "$backupProvider HTTP ${res.code}"
                            } else {
                                val msg = JSONObject(body)
                                    .optJSONArray("choices")
                                    ?.optJSONObject(0)
                                    ?.optJSONObject("message")
                                fun readNonNull(field: String): String {
                                    if (msg == null || msg.isNull(field)) return ""
                                    val v = msg.optString(field, "").trim()
                                    return if (v.equals("null", ignoreCase = true)) "" else v
                                }
                                val rawContent = readNonNull("content")
                                    .ifBlank { readNonNull("reasoning") }
                                    .ifBlank { readNonNull("reasoning_content") }
                                val text = rawContent
                                    .replace("**", "")
                                    .replace("###", "")
                                    .trim()
                                if (text.isNotEmpty()) {
                                    return text
                                }
                                lastError = "$backupProvider ($model): رد فارغ، جاري تجربة موديل آخر"
                            }
                        }
                    } catch (_: java.io.IOException) {
                        lastError = "$backupProvider timeout ($model)"
                    }
                }
            }
        }

        throw IllegalStateException(lastError)
    }
}
