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
            appendLine("أنت مساعد أشعة طبي محترف تتحدث العربية بوضوح واختصار.")
            appendLine("حلّل هذه الصورة/الريكوست أو التقرير الطبي وأجب بالعربية بالتنسيق التالي:")
            appendLine("1) نوع الفحص / المطلوب:")
            appendLine("2) ملخص سريع للحالة أو الشكوى:")
            appendLine("3) أهم الملاحظات أو النقاط المهمة للفني:")
            appendLine("4) هل توجد علامات عاجلة أو تحتاج صبغة/تحضير خاص؟")
            appendLine("5) ترجمة عربية واضحة للمصطلحات المهمة إن وجدت.")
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

        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=$key"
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
                throw IllegalStateException(
                    if (errMsg.isNotBlank()) "Gemini Error (${res.code}): $errMsg" else "HTTP ${res.code}"
                )
            }

            val root = JSONObject(body)
            val candidates = root.optJSONArray("candidates")
                ?: throw IllegalStateException("لم يرجع Gemini أي رد")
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
            if (result.isEmpty()) throw IllegalStateException("الرد من Gemini فارغ")
            result
        }
    }
}
