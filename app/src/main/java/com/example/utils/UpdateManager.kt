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
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

data class ApkVerificationResult(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val sha256Hex: String,
    val signatureDigestHex: String,
    val isSignatureValid: Boolean
)

object UpdateManager {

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
