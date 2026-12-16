package com.liquid.browser.browser

import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewFeature

/** 下載相關的共用工具（實際下載由 [DownloadEngine] 處理）。 */
object Downloads {
    /** 分頁所屬設定檔的 Cookie（無痕分頁用獨立的設定檔） */
    fun cookieManager(incognito: Boolean): CookieManager =
        if (incognito && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE))
            ProfileStore.getInstance().getProfile(INCOGNITO_PROFILE)?.cookieManager ?: CookieManager.getInstance()
        else CookieManager.getInstance()

    /**
     * 下載的檔名。系統的 guessFileName 會依 MIME 換掉副檔名：伺服器只回 application/octet-stream 時，
     * 「報告.docx」會變成「報告.bin」，微信、釘釘就認不出來。
     * 伺服器指定了檔名，或 MIME 只是通用類型時，保留原本認得的副檔名（與 Chromium 相同）。
     */
    fun fileName(url: String, contentDisposition: String?, mime: String?): String {
        val type = mime?.substringBefore(';')?.trim()?.lowercase()
        dispositionName(contentDisposition)?.let { name ->
            if (MimeTypeMap.getSingleton().hasExtension(name.substringAfterLast('.', "").lowercase())) return name
            val ext = if (type in GENERIC) null else MimeTypeMap.getSingleton().getExtensionFromMimeType(type)
            return if (ext == null || '.' in name) name else "$name.$ext"
        }
        return URLUtil.guessFileName(url, null, type?.takeIf { it !in GENERIC })
    }

    /**
     * Content-Disposition 裡的檔名。系統的 guessFileName 認不得 filename*=UTF-8''…（中文檔名的標準寫法），所以自己解析：
     * filename* 優先；filename 若是 %E5… 編碼或 UTF-8 被當成 Latin-1 的亂碼，還原成中文。
     */
    internal fun dispositionName(cd: String?): String? {
        if (cd == null) return null
        val ext = Regex("filename\\*\\s*=\\s*\"?([\\w-]+)'[^']*'([^;\"]+)", RegexOption.IGNORE_CASE).find(cd)?.let { m ->
            decode(m.groupValues[2].trim(), runCatching { charset(m.groupValues[1]) }.getOrDefault(Charsets.UTF_8))
        }
        val raw = ext ?: Regex("filename\\s*=\\s*(?:\"((?:\\\\.|[^\"])*)\"|([^;]+))", RegexOption.IGNORE_CASE).find(cd)?.let { m ->
            val v = m.groupValues[1].replace(Regex("\\\\(.)"), "$1").ifEmpty { m.groupValues[2].trim() }
            decode(if (v.any { it.code in 0x80..0xFF } && v.all { it.code <= 0xFF }) strict(v.toByteArray(Charsets.ISO_8859_1), Charsets.UTF_8) ?: v else v, Charsets.UTF_8)
        }
        return raw?.substringAfterLast('/')?.substringAfterLast('\\')?.trim()?.takeIf { it.isNotEmpty() }
    }

    /** 還原 %XX；不是合法編碼（例如檔名本來就有「100%」）就原樣保留 */
    private fun decode(s: String, cs: java.nio.charset.Charset): String {
        if (!Regex("%[0-9a-fA-F]{2}").containsMatchIn(s)) return s
        val out = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < s.length) {
            val b = if (s[i] == '%' && i + 2 < s.length) s.substring(i + 1, i + 3).toIntOrNull(16) else null
            if (b != null) { out.write(b); i += 3 } else { out.write(s[i].toString().toByteArray(cs)); i++ }
        }
        return strict(out.toByteArray(), cs) ?: s
    }

    private fun strict(b: ByteArray, cs: java.nio.charset.Charset) = runCatching { cs.newDecoder().decode(java.nio.ByteBuffer.wrap(b)).toString() }.getOrNull()

    private val GENERIC = setOf(
        "application/octet-stream", "binary/octet-stream", "application/force-download", "application/x-download",
        "application/download", "application/x-msdownload", "application/unknown", "unknown/unknown",
    )
}
