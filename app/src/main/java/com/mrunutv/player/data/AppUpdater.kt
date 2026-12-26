package com.mrunutv.player.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File

/** A newer MrunuTV on GitHub Releases. */
data class AppUpdate(val versionName: String, val apkUrl: String, val sizeBytes: Long)

/**
 * Keeps MrunuTV up to date from the GitHub Releases of [REPO]. Every release there is signed with
 * the same key, so an update keeps the saved provider, favourites and Continue Watching.
 * Android does not let an app install silently: the Fire TV shows its own Install screen.
 */
class AppUpdater(private val context: Context) {

    private val prefs = context.getSharedPreferences("mrunutv_updates", Context.MODE_PRIVATE)

    val installedVersion: String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()

    /**
     * A copy built on a computer for testing (debuggable, version "23.0"). It doesn't offer
     * updates by itself, which would look like a real install being out of date.
     */
    private val isTestBuild: Boolean =
        (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0

    /** True at most once a day, so starting the app doesn't call GitHub every time. */
    fun dailyCheckDue(now: Long = System.currentTimeMillis()): Boolean =
        !isTestBuild && now - prefs.getLong(KEY_LAST_CHECK, 0L) >= CHECK_INTERVAL_MS

    /** The latest release if it is newer than this app, else null. Fails on network errors. */
    suspend fun checkForUpdate(): Result<AppUpdate?> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("https://api.github.com/repos/$REPO/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .build()
            val body = HttpClientProvider.shared.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "GitHub answered ${response.code}" }
                response.body?.string().orEmpty()
            }
            prefs.edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
            val release = JsonParser.parseString(body).asJsonObject
            val version = release.get("tag_name")?.asString.orEmpty().removePrefix("v")
            val apk = release.getAsJsonArray("assets")
                ?.map { it.asJsonObject }
                ?.firstOrNull { it.get("name")?.asString == APK_NAME }
            if (apk == null || !isNewer(version, installedVersion)) {
                null
            } else {
                AppUpdate(version, apk.get("browser_download_url").asString, apk.get("size")?.asLong ?: 0L)
            }
        }
    }

    /** Downloads the update, reporting progress from 0 to 1. Returns the saved APK. */
    suspend fun download(update: AppUpdate, onProgress: (Float) -> Unit): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            // App-specific external storage: the installer can read it on old Fire OS (file://),
            // and FileProvider shares it on Android 7 and later (content://).
            val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val target = File(dir, APK_NAME)
            val request = Request.Builder().url(update.apkUrl).build()
            HttpClientProvider.shared.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "Download failed (${response.code})" }
                val body = response.body ?: error("Download was empty")
                val total = body.contentLength().takeIf { it > 0 } ?: update.sizeBytes
                body.byteStream().use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            done += read
                            if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            if (update.sizeBytes > 0 && target.length() != update.sizeBytes) {
                target.delete()
                error("Download was incomplete. Try again.")
            }
            target.setReadable(true, false)
            target
        }
    }

    /** False when Android 8+ still needs "Install unknown apps" allowed for MrunuTV. */
    fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** Opens the screen where MrunuTV is allowed to install apps (Android 8+). */
    fun openInstallPermissionSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    /** Hands the APK to the Fire TV installer, which asks the viewer to press Install. */
    fun install(apk: File) {
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        } else {
            Uri.fromFile(apk)
        }
        @Suppress("DEPRECATION")
        val intent = Intent(Intent.ACTION_INSTALL_PACKAGE)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(intent)
    }

    companion object {
        const val REPO = "rahulchoudhari/mrunutv"
        private const val APK_NAME = "MrunuTV.apk"
        private const val KEY_LAST_CHECK = "last_check_ms"
        private const val CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000

        /** "23.0.10" is newer than "23.0.9": compares each number in turn. */
        fun isNewer(candidate: String, installed: String): Boolean {
            fun parts(v: String) = v.split('.', '-').map { it.toIntOrNull() ?: 0 }
            val a = parts(candidate)
            val b = parts(installed)
            for (i in 0 until maxOf(a.size, b.size)) {
                val x = a.getOrElse(i) { 0 }
                val y = b.getOrElse(i) { 0 }
                if (x != y) return x > y
            }
            return false
        }
    }
}
