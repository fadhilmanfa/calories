package com.muhammadfadhil0.calories.data.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

private const val UPDATES_DIR = "updates"
private const val APK_MIME = "application/vnd.android.package-archive"

private fun updatesDir(context: Context) = File(context.cacheDir, UPDATES_DIR)

/** Removes downloaded APKs; after an update they are no longer needed. */
fun clearDownloadedUpdates(context: Context) {
    updatesDir(context).listFiles()?.forEach { it.delete() }
}

/**
 * Downloads [info]'s APK into the cache and checks its SHA-256, so a broken or swapped file never
 * reaches the installer. [onProgress] gets 0..1 and runs on a background thread.
 */
suspend fun downloadUpdate(context: Context, info: UpdateInfo, onProgress: (Float) -> Unit): File =
    withContext(Dispatchers.IO) {
        clearDownloadedUpdates(context)
        val dir = updatesDir(context).apply { mkdirs() }
        val file = File(dir, "calories-${info.versionCode}.apk")
        val connection = URL(info.apkUrl).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        try {
            if (connection.responseCode !in 200..299) throw IOException("HTTP ${connection.responseCode}")
            val total = connection.contentLengthLong.takeIf { it > 0 } ?: info.sizeBytes
            val digest = MessageDigest.getInstance("SHA-256")
            var read = 0L
            var lastPercent = -1
            connection.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                        read += n
                        // Whole percents only, so the UI isn't flooded with updates.
                        val percent = (read * 100 / total).toInt().coerceIn(0, 100)
                        if (percent != lastPercent) {
                            lastPercent = percent
                            onProgress(percent / 100f)
                        }
                    }
                }
            }
            val hex = digest.digest().joinToString("") { "%02x".format(it) }
            if (!hex.equals(info.sha256, ignoreCase = true)) {
                file.delete()
                throw IOException("Checksum mismatch")
            }
            file
        } catch (e: Exception) {
            file.delete()
            throw e
        } finally {
            connection.disconnect()
        }
    }

/** Hands the APK to Android's package installer, which asks the user to confirm. */
fun launchInstaller(context: Context, apk: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, APK_MIME)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(intent)
}
