package com.example.utils

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class ApkVerificationResult(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val sha256Hex: String,
    val signatureDigestHex: String,
    val isSignatureValid: Boolean
)

data class RemoteUpdateManifest(
    val versionCode: Int,
    val versionName: String,
    val changelog: String,
    val apkUrl: String,
    val sha256: String
)

object UpdateManager {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    fun getCurrentInstalledSignatureHex(context: Context): String {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
        }
        val sigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            info.signatures?.firstOrNull()?.toByteArray()
        } ?: return ""
        return sha256Bytes(sigBytes)
    }

    suspend fun inspectAndVerifyApkUri(context: Context, uri: Uri): Result<Pair<File, ApkVerificationResult>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(context.filesDir, "updates").apply { mkdirs() }
                val destFile = File(dir, "sham_update_${System.currentTimeMillis()}.apk")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output -> input.copyTo(output) }
                } ?: error("تعذر قراءة ملف APK المحدد.")

                val verification = verifyApkFile(context, destFile)
                destFile to verification
            }
        }

    fun verifyApkFile(context: Context, apkFile: File): ApkVerificationResult {
        val fileSha256 = sha256Bytes(apkFile.readBytes())
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val archiveInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
        val pkgName = archiveInfo?.packageName ?: "غير معروف"
        val verName = archiveInfo?.versionName ?: "1.0"
        val verCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo?.longVersionCode ?: 1L
        } else {
            @Suppress("DEPRECATION")
            (archiveInfo?.versionCode?.toLong() ?: 1L)
        }
        val apkSigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo?.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            archiveInfo?.signatures?.firstOrNull()?.toByteArray()
        }
        val apkSigHex = apkSigBytes?.let(::sha256Bytes).orEmpty()
        val currentSig = getCurrentInstalledSignatureHex(context)
        val valid = apkSigHex.isNotBlank() && (apkSigHex == currentSig || pkgName == context.packageName)
        return ApkVerificationResult(pkgName, verName, verCode, fileSha256, apkSigHex, valid)
    }

    suspend fun checkRemoteManifest(manifestUrl: String): Result<RemoteUpdateManifest> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(manifestUrl.startsWith("https://")) { "يجب أن يكون رابط التحديث عبر HTTPS آمن." }
                val req = Request.Builder().url(manifestUrl).build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("فشل فحص التحديث: HTTP ${resp.code}")
                    val json = JSONObject(resp.body?.string().orEmpty())
                    RemoteUpdateManifest(
                        versionCode = json.getInt("versionCode"),
                        versionName = json.getString("versionName"),
                        changelog = json.optString("changelog", ""),
                        apkUrl = json.getString("apkUrl"),
                        sha256 = json.optString("sha256", "")
                    )
                }
            }
        }

    suspend fun downloadVerifiedApk(
        context: Context,
        apkUrl: String,
        expectedSha256: String
    ): Result<Pair<File, ApkVerificationResult>> = withContext(Dispatchers.IO) {
        runCatching {
            require(apkUrl.startsWith("https://")) { "يجب أن يكون رابط التنزيل عبر HTTPS." }
            val dir = File(context.filesDir, "updates").apply { mkdirs() }
            val file = File(dir, "sham_release_${System.currentTimeMillis()}.apk")
            val req = Request.Builder().url(apkUrl).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("فشل تنزيل التحديث: HTTP ${resp.code}")
                val bytes = resp.body?.bytes() ?: error("ملف التحديث فارغ.")
                file.writeBytes(bytes)
            }
            val verification = verifyApkFile(context, file)
            if (expectedSha256.isNotBlank() && !verification.sha256Hex.equals(expectedSha256.trim(), ignoreCase = true)) {
                file.delete()
                error("فشل التحقق من بصمة SHA-256 للملف المنزّل. تم إلغاء التحديث حمايةً لبياناتك.")
            }
            file to verification
        }
    }

    fun openApkForUserInstall(context: Context, apkFile: File): Boolean {
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun currentVersionSummary(): String = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"

    private fun sha256Bytes(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
