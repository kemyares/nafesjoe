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
 * تحليل صور الريكوست والتقارير الطبية باستخدام Gemini API
 * مباشرةً من التطبيق باستخدام مفتاح المستخدم (gemini_api_key).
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
     * اختبار سريع لمفتاح Gemini API للتأكد من الاتصال والموديل المتاح.
     * يرجع Pair(success, message).
     */
    suspend fun testApiKey(apiKey: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) return@withContext false to "المفتاح فارغ"

        val startMs = System.currentTimeMillis()
        val url = "https://generativelanguage.googleapis.com/v1beta/models?pageSize=5&key=$key"
        val req = Request.Builder()
            .url(url)
            .get()
            .build()

        try {
            testClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                val elapsed = System.currentTimeMillis() - startMs
                if (res.isSuccessful) {
                    return@withContext true to "المفتاح متصل وشغال ✅ (${elapsed}ms)"
                }
                val errMsg = try {
                    JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
                } catch (_: Exception) {
                    ""
                }
                val msg = if (errMsg.isNotBlank()) "خطأ (${res.code}): $errMsg" else "HTTP ${res.code}"
                false to msg
            }
        } catch (e: java.io.IOException) {
            false to "انتهت مهلة الاتصال: ${e.message ?: "timeout"}"
        }
    }

    suspend fun analyzeAttachment(
        apiKey: String,
        imageBytes: ByteArray,
        extractedText: String = ""
    ): String = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        require(key.isNotEmpty()) { "مفتاح Gemini API غير موجود" }

        val prompt = buildString {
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

        val parts = JSONArray().apply {
            put(JSONObject().put("text", prompt))
            if (imageBytes.isNotEmpty()) {
                val compressed = compressForUpload(imageBytes)
                val b64 = Base64.encodeToString(compressed, Base64.NO_WRAP)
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

        return@withContext callGeminiWithFallback(key, parts)
    }

    suspend fun askQuestion(
        apiKey: String,
        imageBytes: ByteArray,
        previousAnalysis: String,
        question: String
    ): String = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        require(key.isNotEmpty()) { "مفتاح Gemini API غير موجود" }
        val q = question.trim()
        require(q.isNotEmpty()) { "اكتب سؤالك أولاً" }

        val prompt = buildString {
            appendLine("أنت مساعد أشعة طبي محترف تتحدث العربية بوضوح واختصار.")
            appendLine("لا تستخدم علامات ** أو markdown في الإجابة.")
            if (previousAnalysis.isNotBlank()) {
                appendLine("التحليل السابق لهذه الحالة:")
                appendLine(previousAnalysis.take(2000))
                appendLine()
            }
            appendLine("سؤال المستخدم:")
            appendLine(q)
        }

        val parts = JSONArray().apply {
            put(JSONObject().put("text", prompt))
            if (imageBytes.isNotEmpty()) {
                val compressed = compressForUpload(imageBytes)
                val b64 = Base64.encodeToString(compressed, Base64.NO_WRAP)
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

        return@withContext callGeminiWithFallback(key, parts)
    }

    private fun callGeminiWithFallback(key: String, parts: JSONArray): String {
        val models = listOf(
            "gemini-3.5-flash-lite",
            "gemini-3.8-flash"
        )
        var lastError = "فشل الاتصال بـ Gemini"

        for (model in models) {
            val genConfig = JSONObject().put("maxOutputTokens", 900)
            val payload = JSONObject()
                .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
                .put("generationConfig", genConfig)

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
                        } catch (_: Exception) {
                            ""
                        }
                        lastError = if (errMsg.isNotBlank()) "Gemini Error (${res.code}): $errMsg" else "HTTP ${res.code}"
                        if (res.code == 503 || res.code == 429 || res.code == 404) {
                            return@use
                        }
                        throw IllegalStateException(lastError)
                    }

                    val root = JSONObject(body)
                    val candidates = root.optJSONArray("candidates")
                        ?: run {
                            lastError = "لم يرجع Gemini أي رد"
                            return@use
                        }
                    val content = candidates.optJSONObject(0)?.optJSONObject("content")
                    val respParts = content?.optJSONArray("parts")
                    val out = StringBuilder()
                    if (respParts != null) {
                        for (i in 0 until respParts.length()) {
                            val t = respParts.optJSONObject(i)?.optString("text", "").orEmpty()
                            if (t.isNotBlank()) out.append(t)
                        }
                    }
                    val result = out.toString().replace("**", "").trim()
                    if (result.isNotEmpty()) {
                        return result
                    }
                    lastError = "الرد من Gemini فارغ"
                }
            } catch (e: java.io.IOException) {
                lastError = "انتهت مهلة الاتصال ($model): ${e.message ?: "timeout"}"
            }
        }

        throw IllegalStateException(lastError)
    }
}
