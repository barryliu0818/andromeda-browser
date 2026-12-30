package com.liquid.browser.browser

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 不需要 Android 的純邏輯：主網域判斷（跳轉阻擋、網站例外） */
class PureLogicTest {
    @Test
    fun baseDomainKeepsSiteLevel() {
        assertEquals("example.com", baseDomain("www.example.com"))
        assertEquals("example.com", baseDomain("a.b.example.com"))
        assertEquals("example.com", baseDomain("Example.COM"))
        // 兩層後綴
        assertEquals("example.co.uk", baseDomain("shop.example.co.uk"))
        assertEquals("example.com.tw", baseDomain("www.example.com.tw"))
        assertEquals("yahoo.co.jp", baseDomain("news.yahoo.co.jp"))
        // 只有一兩段的照原樣
        assertEquals("localhost", baseDomain("localhost"))
        assertEquals("example.com", baseDomain("example.com"))
    }

    @Test
    fun updaterVersions() {
        assertTrue(Updater.newer("0.5.137", "0.5.99"), "比數字，不是比字串")
        assertTrue(Updater.newer("0.6", "0.5.200"))
        assertTrue(!Updater.newer("0.5.137", "0.5.137"))
        assertTrue(!Updater.newer("0.5.136", "0.5.137"), "舊版不提醒")
    }

    /** 手勢放開後的落點（切換分頁、關面板）：甩動方向算數，拖過頭往回甩要取消 */
    @Test
    fun gestureProjection() {
        val project = com.liquid.browser.core.Motion::project
        assertEquals(499f, project(1000f), 1f)
        val w = 1000f
        assertTrue(-50f + project(-900f) < -w * 0.3f, "輕甩就切換")
        assertTrue(-400f + project(0f) < -w * 0.3f, "慢慢拖過門檻也切換")
        assertTrue(-400f + project(900f) > -w * 0.3f, "拖過頭又往回甩＝取消")
        val rubber = com.liquid.browser.core.Motion::rubber
        assertTrue(rubber(0f, w) > rubber(200f, w) && rubber(200f, w) > rubber(600f, w), "越拉越重")
    }

    @Test
    fun userScriptVersions() {
        // 使用者腳本更新：遠端版本較新才重裝
        assertTrue(Extensions.newerVersion("1.10", "1.9"))
        assertTrue(Extensions.newerVersion("2.0", "1.99.9"))
        assertTrue(Extensions.newerVersion("1.0.1", "1.0"))
        assertTrue(Extensions.newerVersion("2024.11.10", "2024.9.30"))
        assertTrue(!Extensions.newerVersion("1.0", "1.0"))
        assertTrue(!Extensions.newerVersion("1.0", "1.0.0"))
        assertTrue(!Extensions.newerVersion("1.2", "1.10"))
        assertTrue(Extensions.newerVersion("1.0b", "1.0a"))
    }

    @Test
    fun baseDomainDistinguishesSites() {
        // 跳轉阻擋：同一個網站的子網域不算跳出去，不同網站要算
        assertEquals(baseDomain("m.youtube.com"), baseDomain("www.youtube.com"))
        assertTrue(baseDomain("ads.doubleclick.net") != baseDomain("www.youtube.com"))
    }

}
