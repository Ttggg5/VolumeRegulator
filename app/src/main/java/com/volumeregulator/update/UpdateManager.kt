package com.volumeregulator.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import com.volumeregulator.BuildConfig
import com.volumeregulator.Diagnostics
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Checks GitHub Releases for a newer version and installs it when the user asks.
 * All callbacks arrive on the main thread.
 */
object UpdateManager {
    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object UpToDate : State
        data class Available(val release: Release) : State
        data class Downloading(val release: Release, val progress: Float) : State
        data class Installing(val release: Release) : State
        data class Failed(val message: String) : State
    }

    private const val PREFS = "updates"
    private const val KEY_LAST_CHECK = "last_check"
    private const val KEY_SKIPPED = "skipped"
    private const val CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L
    const val ACTION_INSTALL_STATUS = "com.volumeregulator.INSTALL_STATUS"

    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val listeners = mutableSetOf<(State) -> Unit>()

    val currentVersion: String get() = BuildConfig.VERSION_NAME

    var state: State = State.Idle
        private set(value) {
            field = value
            listeners.toList().forEach { it(value) }
        }

    fun addListener(l: (State) -> Unit) { listeners += l; l(state) }
    fun removeListener(l: (State) -> Unit) { listeners -= l }

    /** Checks when the last check is older than six hours (on app start). */
    fun maybeCheck(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (System.currentTimeMillis() - prefs.getLong(KEY_LAST_CHECK, 0) >= CHECK_INTERVAL_MS) {
            check(context, manual = false)
        }
    }

    fun check(context: Context, manual: Boolean = true) {
        if (state is State.Checking || state is State.Downloading || state is State.Installing) return
        val app = context.applicationContext
        state = State.Checking
        io.execute {
            val result = runCatching { fetchLatest() }
            main.post {
                val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                result.onSuccess { release ->
                    prefs.edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
                    val skipped = prefs.getString(KEY_SKIPPED, null)
                    state = when {
                        release == null || !Versions.isNewer(release.version, currentVersion) -> State.UpToDate
                        !manual && release.version == skipped -> State.UpToDate
                        else -> State.Available(release)
                    }
                }.onFailure {
                    state = if (manual) State.Failed("無法檢查更新：${it.message}") else State.Idle
                }
            }
        }
    }

    fun skip(context: Context, release: Release) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_SKIPPED, release.version).apply()
        state = State.UpToDate
    }

    /** Whether Android lets this app install packages (the user grants it once). */
    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    /** Opens the "install unknown apps" switch for this app. */
    fun openInstallPermission(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /** Downloads the release APK and hands it to the system installer. */
    fun install(context: Context, release: Release) {
        val app = context.applicationContext
        if (!canInstall(app)) {
            openInstallPermission(context)
            return
        }
        state = State.Downloading(release, 0f)
        io.execute {
            try {
                val file = File(app.cacheDir, "update.apk")
                download(release, file) { p -> main.post { state = State.Downloading(release, p) } }
                main.post { state = State.Installing(release) }
                commit(app, file)
            } catch (e: Exception) {
                Diagnostics.record(app, "update", e)
                main.post { state = State.Failed("更新失敗：${e.message}") }
            }
        }
    }

    /** Called by [InstallResultReceiver]. */
    internal fun onInstallFailed(message: String) {
        state = State.Failed("安裝未完成：$message")
    }

    private fun fetchLatest(): Release? {
        val url = URL("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "VolumeRegulator-app")
        }
        try {
            if (conn.responseCode == 404) return null
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            return Release.fromGitHubJson(conn.inputStream.bufferedReader().readText())
        } finally {
            conn.disconnect()
        }
    }

    private fun download(release: Release, file: File, onProgress: (Float) -> Unit) {
        val conn = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "VolumeRegulator-app")
        }
        try {
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.apkSize
            var done = 0L
            var lastReport = 0L
            conn.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0 && done - lastReport > 128 * 1024) {
                            lastReport = done
                            onProgress(done.toFloat() / total)
                        }
                    }
                }
            }
            onProgress(1f)
        } finally {
            conn.disconnect()
        }
    }

    private fun commit(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val intent = Intent(ACTION_INSTALL_STATUS).setPackage(context.packageName)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val pending = PendingIntent.getBroadcast(context, id, intent, flags)
            session.commit(pending.intentSender)
        }
    }
}
