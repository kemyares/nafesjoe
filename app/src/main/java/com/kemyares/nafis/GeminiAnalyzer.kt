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
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    suspend fun analyzeAttachment(
        apiKey: String,
        imageBytes: ByteArray,
        extractedText: String = ""
    ): String = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        require(key.isNotEmpty()) { "مفتاح Gemini API غير موجود" }

        val prompt = buildString {
            appendLine("أنت مساعد أشعة طبي محترف تتحدث العربية بوضوح ودقة.")
            appendLine("اقرأ كل ما هو مكتوب داخل الصورة بعناية، ثم أجب بالعربية بالتنسيق التالي:")
            appendLine("1) نص الصورة كما هو (قراءة دقيقة لكل المكتوب في الريكوست/التقرير):")
            appendLine("2) نوع الفحص / المطلوب:")
            appendLine("3) تحليل وملخص الحالة أو الشكوى بالعربية:")
            appendLine("4) أهم الملاحظات للفني (وهل توجد علامات عاجلة أو حاجة لصبغة/تحضير خاص؟):")
            appendLine("5) ترجمة عربية واضحة لأهم المصطلحات الطبية إن وجدت.")
            if (extractedText.isNotBlank()) {
                appendLine()
                appendLine("نص مستخرج مسبقاً للمساعدة:")
                appendLine(extractedText.take(2500))
            }
        }

        val parts = JSONArray().apply {
            put(JSONObject().put("text", prompt))
            if (imageBytes.isNotEmpty()) {
                val b64 = Base64.encodeToString(imageBytes, Base64.NO_WRAP)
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

        val payload = JSONObject().put(
            "contents",
            JSONArray().put(JSONObject().put("parts", parts))
        )

        val models = listOf(
            "gemini-3.8-flash",
            "gemini-2.5-flash",
            "gemini-2.5-flash-lite"
        )
        var lastError = "فشل الاتصال بـ Gemini"

        for (model in models) {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$key"
            val req = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()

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
                        // جرّب الموديل الاحتياطي التالي تلقائياً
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
                val result = out.toString().trim()
                if (result.isNotEmpty()) {
                    return@withContext result
                }
                lastError = "الرد من Gemini فارغ"
            }
        }

        throw IllegalStateException(lastError)
    }
}
