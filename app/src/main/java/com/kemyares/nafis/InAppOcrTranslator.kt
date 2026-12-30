package com.kemyares.nafis

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * استخراج النص من صور المرفقات (In-App OCR عبر Google ML Kit)
 * وترجمته للعربية مباشرة داخل التطبيق بدون الخروج لتطبيقات خارجية.
 */
object InAppOcrTranslator {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun extractText(bitmap: Bitmap): String = suspendCancellableCoroutine { cont ->
        val image = InputImage.fromBitmap(bitmap, 0)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(image)
            .addOnSuccessListener { visionText ->
                recognizer.close()
                if (cont.isActive) cont.resume(visionText.text.orEmpty().trim())
            }
            .addOnFailureListener { e ->
                recognizer.close()
                if (cont.isActive) cont.resumeWithException(e)
            }
    }

    suspend fun translateToArabic(text: String): String = withContext(Dispatchers.IO) {
        val clean = text.trim()
        if (clean.isEmpty()) return@withContext ""

        val chunks = splitIntoChunks(clean, maxLen = 1400)
        val translatedParts = mutableListOf<String>()

        for (chunk in chunks) {
            val encoded = URLEncoder.encode(chunk, "UTF-8")
            val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=ar&dt=t&q=$encoded"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0")
                .build()

            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    throw IllegalStateException("HTTP ${res.code}")
                }
                val body = res.body?.string().orEmpty()
                val root = JSONArray(body)
                val sentences = root.optJSONArray(0)
                val sb = StringBuilder()
                if (sentences != null) {
                    for (i in 0 until sentences.length()) {
                        val row = sentences.optJSONArray(i) ?: continue
                        val piece = row.optString(0, "")
                        sb.append(piece)
                    }
                }
                translatedParts.add(sb.toString())
            }
        }

        translatedParts.joinToString("\n").trim()
    }

    private fun splitIntoChunks(text: String, maxLen: Int): List<String> {
        if (text.length <= maxLen) return listOf(text)
        val out = mutableListOf<String>()
        var current = StringBuilder()
        for (line in text.lines()) {
            if (current.length + line.length + 1 > maxLen && current.isNotEmpty()) {
                out.add(current.toString())
                current = StringBuilder()
            }
            if (current.isNotEmpty()) current.append('\n')
            current.append(line)
        }
        if (current.isNotEmpty()) out.add(current.toString())
        return out
    }
}
