package com.liquid.browser.browser

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.liquid.browser.core.Http
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okhttp3.Request
import org.json.JSONObject

/**
 * 檢查 GitHub Releases 有沒有新版：打開 App 時自動檢查（最多每 12 小時一次），設定頁與選單顯示提醒。
 * 點一下用內建下載引擎下載 APK，完成後交給系統的安裝畫面（簽章不同的 APK 系統會拒絕安裝）。
 * 只讀公開的 release 資訊，不帶任何使用者資料。
 */
object Updater {
    class Release(val version: String, val url: String, val size: Long, val notes: String) {
        val file get() = url.substringAfterLast('/')
    }

    enum class State { Idle, Checking, Latest, Failed }

    private const val API = "https://api.github.com/repos/barryliu0818/andromeda-browser/releases/latest"
    private const val EVERY = 12 * 3600_000L

    /** 比目前安裝的還新的版本；沒有就是 null */
    var available by mutableStateOf<Release?>(null)
        private set
    var state by mutableStateOf(State.Idle)
        private set
    private var started by mutableStateOf<DlTask?>(null)

    /** 正在下載（或下載好）的更新檔；在下載頁被取消、刪掉就不算 */
    val task: DlTask? get() {
        val r = available ?: return null
        return started?.takeIf { it in DownloadEngine.tasks }
            ?: DownloadEngine.tasks.firstOrNull { it.name == r.file && it.status == DlStatus.Done }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun current(context: Context) = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()

    /** force＝使用者自己點「檢查更新」：不管上次什麼時候檢查過 */
    fun check(context: Context, force: Boolean = false) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences("update", Context.MODE_PRIVATE)
        // 上次查到的先顯示，不用等網路
        if (available == null) available = prefs.getString("release", null)?.let { parse(it, current(app)) }
        val age = System.currentTimeMillis() - prefs.getLong("at", 0)
        if (state == State.Checking || (!force && age in 0 until EVERY)) return
        state = State.Checking
        scope.launch {
            val json = runCatching {
                Http.exec(Request.Builder().url(API).header("Accept", "application/vnd.github+json").build()) { r ->
                    check(r.isSuccessful) { "HTTP ${r.code}" }
                    r.body.string()
                }
            }.onFailure { com.liquid.browser.BugLog.event("update", "檢查失敗 $it") }.getOrNull()
            if (json == null) { state = State.Failed; return@launch }
            prefs.edit().putLong("at", System.currentTimeMillis()).putString("release", json).apply()
            available = parse(json, current(app))
            state = State.Latest
        }
    }

    private fun parse(json: String, current: String): Release? = runCatching {
        val o = JSONObject(json)
        val version = o.getString("tag_name").removePrefix("v")
        if (!newer(version, current)) return null
        val assets = o.getJSONArray("assets")
        val apk = (0 until assets.length()).map(assets::getJSONObject).first { it.getString("name").endsWith(".apk") }
        val notes = o.optString("body").lines().map { it.trim() }.filter { it.startsWith("- ") }.joinToString("\n") { "・" + it.drop(2) }
        Release(version, apk.getString("browser_download_url"), apk.optLong("size"), notes)
    }.getOrNull()

    /** 逐段比數字（0.5.99 < 0.5.137） */
    internal fun newer(a: String, b: String): Boolean {
        val x = a.split('.').map { it.toIntOrNull() ?: 0 }
        val y = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    /** 點「有新版本」：還沒下載就下載，完成後自動開安裝畫面；下載好的直接安裝；失敗、暫停的接著下載 */
    fun install(context: Context) {
        val r = available ?: return
        val t = task
        when (t?.status) {
            DlStatus.Running -> return
            DlStatus.Done -> return DownloadEngine.open(context, t)
            DlStatus.Paused, DlStatus.Failed -> DownloadEngine.resume(t)
            null -> started = DownloadEngine.enqueue(r.url, r.file, emptyMap())
        }
        val now = started ?: return
        scope.launch {
            val end = snapshotFlow { if (now in DownloadEngine.tasks) now.status else null }.first { it != DlStatus.Running }
            if (end == DlStatus.Done) DownloadEngine.open(context, now)
        }
    }
}
