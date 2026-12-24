package com.tsubasa.android.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

data class OfficialCoreRelease(
    val version: String,
    val htmlUrl: String,
)

data class AppUpdateInfo(
    val versionName: String,
    val versionCode: Int,
    val coreVersion: String,
    val apkUrl: String,
    val sha256: String,
    val notes: String,
)

object UpdateChecker {
    private const val OFFICIAL_LATEST =
        "https://api.github.com/repos/AFK-in-RL/tsubasa/releases/latest"
    private const val APP_MANIFEST =
        "https://raw.githubusercontent.com/zihaocx/tsubasa-android/main/update.json"
    private const val APK_PREFIX =
        "https://github.com/zihaocx/tsubasa-android/releases/download/"
    private const val USER_AGENT = "Tsubasa-Android"

    suspend fun checkOfficialLatest(): Result<OfficialCoreRelease> = withContext(Dispatchers.IO) {
        runCatching {
            val obj = JSONObject(getText(OFFICIAL_LATEST))
            val tag = obj.optString("tag_name").trim()
            if (tag.isEmpty()) error("官方 Release 没有 tag_name")
            OfficialCoreRelease(
                version = tag.removePrefix("v"),
                htmlUrl = obj.optString("html_url"),
            )
        }
    }

    suspend fun checkAppUpdate(): Result<AppUpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val text = getText(APP_MANIFEST, accept = "application/json")
            val obj = JSONObject(text)
            val versionCode = obj.optInt("versionCode")
            if (versionCode <= 0) error("更新包 versionCode 无效")
            val apkUrl = obj.optString("apkUrl").trim()
            if (!apkUrl.startsWith(APK_PREFIX)) error("更新包地址不在允许的 Release 路径")
            val sha = obj.optString("sha256").trim().lowercase(Locale.US)
            if (!Regex("[0-9a-f]{64}").matches(sha)) error("更新包 SHA-256 格式无效")
            AppUpdateInfo(
                versionName = obj.optString("versionName").trim(),
                versionCode = versionCode,
                coreVersion = obj.optString("coreVersion").trim(),
                apkUrl = apkUrl,
                sha256 = sha,
                notes = obj.optString("notes").trim(),
            )
        }
    }

    suspend fun downloadApk(
        context: Context,
        update: AppUpdateInfo,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val safeVersion = update.versionName.replace(Regex("[^0-9A-Za-z._-]"), "_")
            val target = File(dir, "Tsubasa-$safeVersion-${update.versionCode}.apk")
            val tmp = File(dir, target.name + ".part")
            val conn = (URL(update.apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 120_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/octet-stream")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) error("下载更新包失败：HTTP $code")
                val digest = MessageDigest.getInstance("SHA-256")
                FileOutputStream(tmp).use { output ->
                    conn.inputStream.use { input ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            digest.update(buf, 0, n)
                        }
                    }
                }
                val actual = digest.digest().toHex()
                if (actual != update.sha256) {
                    tmp.delete()
                    error("更新包 SHA-256 校验失败")
                }
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
                target
            } finally {
                conn.disconnect()
            }
        }
    }

    fun isNewerVersion(candidate: String, current: String): Boolean {
        val a = versionParts(candidate) ?: return false
        val b = versionParts(current) ?: return false
        val n = maxOf(a.size, b.size)
        for (i in 0 until n) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    fun canInstallPackages(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun unknownSourcesSettingsIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        )

    fun installApk(context: Context, file: File) {
        if (!file.isFile) error("更新包文件不存在")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun getText(url: String, accept: String = "application/vnd.github+json"): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", accept)
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) error("HTTP $code")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun versionParts(value: String): List<Int>? {
        val clean = value.trim().removePrefix("v").substringBefore("-")
        if (clean.isEmpty()) return null
        return clean.split('.').map { it.toIntOrNull() ?: return null }
    }

    private fun ByteArray.toHex(): String =
        joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
}
