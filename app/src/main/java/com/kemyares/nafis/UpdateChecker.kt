package com.kemyares.nafis

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object UpdateChecker {

    // عدّل السطرين دول باسم حسابك واسم المستودع على GitHub
    private const val GITHUB_OWNER = "YOUR_GITHUB_USERNAME"
    private const val GITHUB_REPO = "YOUR_REPO_NAME"

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    data class ReleaseInfo(
        val tagName: String,
        val notes: String,
        val apkUrl: String?,
        val htmlUrl: String
    )

    fun checkForUpdates(ctx: Context, scope: CoroutineScope, manual: Boolean = true) {
        if (manual) Toast.makeText(ctx, "جاري فحص التحديثات...", Toast.LENGTH_SHORT).show()

        scope.launch {
            val release = fetchLatestRelease()
            if (release == null) {
                if (manual) Toast.makeText(ctx, "تعذّر الوصول إلى GitHub Releases أو لا توجد إصدارات بعد", Toast.LENGTH_LONG).show()
                return@launch
            }

            val currentVersion = try {
                ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "1.0"
            } catch (_: Exception) { "1.0" }

            val latestClean = release.tagName.trim().removePrefix("v").removePrefix("V")
            val currentClean = currentVersion.trim().removePrefix("v").removePrefix("V")

            if (isNewerVersion(latestClean, currentClean)) {
                val downloadUrl = release.apkUrl ?: release.htmlUrl
                AlertDialog.Builder(ctx)
                    .setTitle("تحديث جديد متاح (${release.tagName})")
                    .setMessage(
                        "الإصدار الحالي: $currentVersion\n" +
                        "الإصدار الجديد: ${release.tagName}\n\n" +
                        release.notes.ifBlank { "تحسينات وإصلاحات جديدة في التطبيق." }
                    )
                    .setPositiveButton("تحميل التحديث") { _, _ ->
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl)))
                    }
                    .setNegativeButton("لاحقًا", null)
                    .show()
            } else if (manual) {
                Toast.makeText(ctx, "✅ أنت تستخدم أحدث إصدار ($currentVersion)", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private suspend fun fetchLatestRelease(): ReleaseInfo? = withContext(Dispatchers.IO) {
        try {
            val url = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .build()

            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext null
                val body = res.body?.string().orEmpty()
                val obj = JSONObject(body)
                val tag = obj.optString("tag_name", "")
                val notes = obj.optString("body", "")
                val htmlUrl = obj.optString("html_url", "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases")

                var apkUrl: String? = null
                val assets = obj.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        val name = a.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = a.optString("browser_download_url", null)
                            break
                        }
                    }
                }
                if (tag.isBlank()) null else ReleaseInfo(tag, notes, apkUrl, htmlUrl)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun isNewerVersion(latest: String, current: String): Boolean {
        val lParts = latest.split(".").map { it.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
        val cParts = current.split(".").map { it.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
        val maxLen = maxOf(lParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val l = lParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (l != c) return l > c
        }
        return false
    }
}
