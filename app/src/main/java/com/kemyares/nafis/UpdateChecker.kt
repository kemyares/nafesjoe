package com.kemyares.nafis

import android.app.AlertDialog
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val versionTag: String,
    val releaseNotes: String,
    val downloadUrl: String
)

object UpdateChecker {

    private const val REPO_OWNER = "kemyares"
    private const val REPO_NAME = "nafesjoe"
    private const val API_URL =
        "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"

    /**
     * يفحص آخر إصدار على GitHub Releases.
     * تم استبدال أي إرجاع null صريح بقيمة آمنة (String) لمنع تحذير Nothing? vs String.
     */
    suspend fun fetchLatestRelease(): ReleaseInfo? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val url = URL(API_URL)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
            }

            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                return@withContext null
            }

            val responseText = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(responseText)

            val tagName: String = json.optString("tag_name", "").trim()
            val bodyNotes: String = json.optString("body", "تحسينات عامة وإصلاحات في الأداء.")
                .trim()
                .ifEmpty { "تحسينات عامة وإصلاحات في الأداء." }

            val assets = json.optJSONArray("assets")
            var apkUrl = ""
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name: String = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url", "")
                        break
                    }
                }
            }

            if (tagName.isEmpty() || apkUrl.isEmpty()) {
                return@withContext null
            }

            ReleaseInfo(
                versionTag = tagName,
                releaseNotes = bodyNotes,
                downloadUrl = apkUrl
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * يقارن رقم الإصدار الحالي بآخر Release على GitHub.
     */
    fun isNewerVersion(currentVersion: String, latestTag: String): Boolean {
        val currentClean = currentVersion.removePrefix("v").trim()
        val latestClean = latestTag.removePrefix("v").trim()
        if (currentClean == latestClean) return false

        val currentParts = currentClean.split(".").map { it.toIntOrNull() ?: 0 }
        val latestParts = latestClean.split(".").map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(currentParts.size, latestParts.size)

        for (i in 0 until maxLen) {
            val c = currentParts.getOrElse(i) { 0 }
            val l = latestParts.getOrElse(i) { 0 }
            if (l > c) return true
            if (l < c) return false
        }
        return false
    }

    /**
     * يعرض نافذة التحديث الذكية بملاحظات الإصدار وزرار تحميل وتثبيت مباشر.
     */
    fun showUpdateDialog(context: Context, release: ReleaseInfo) {
        AlertDialog.Builder(context, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("تحديث جديد متاح (${release.versionTag})")
            .setMessage("ما الجديد في هذا الإصدار:\n\n${release.releaseNotes}")
            .setPositiveButton("تحميل وتثبيت") { _, _ ->
                downloadAndInstallApk(context, release.downloadUrl, release.versionTag)
            }
            .setNegativeButton("لاحقاً", null)
            .show()
    }

    /**
     * يحمّل ملف الـ APK عبر DownloadManager ويفتح شاشة التثبيت تلقائياً فور الانتهاء.
     */
    fun downloadAndInstallApk(context: Context, apkUrl: String, versionTag: String) {
        val fileName = "NafisMonitor-${versionTag}.apk"
        val destinationDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        val destinationFile = File(destinationDir, fileName)
        if (destinationFile.exists()) {
            destinationFile.delete()
        }

        val request = DownloadManager.Request(Uri.parse(apkUrl))
            .setTitle("تحديث Nafis Monitor $versionTag")
            .setDescription("جارِ تحميل التحديث...")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(
                context,
                Environment.DIRECTORY_DOWNLOADS,
                fileName
            )
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(true)

        val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val downloadId = downloadManager.enqueue(request)

        Toast.makeText(context, "بدأ تحميل التحديث $versionTag...", Toast.LENGTH_SHORT).show()

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val id = intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) ?: -1L
                if (id == downloadId && ctx != null) {
                    try {
                        ctx.unregisterReceiver(this)
                    } catch (_: Exception) {
                    }
                    installApk(ctx, destinationFile)
                }
            }
        }

        val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(receiver, filter)
        }
    }

    private fun installApk(context: Context, apkFile: File) {
        if (!apkFile.exists()) {
            Toast.makeText(context, "لم يتم العثور على ملف التحديث", Toast.LENGTH_SHORT).show()
            return
        }

        val apkUri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )

        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        context.startActivity(installIntent)
    }
}
