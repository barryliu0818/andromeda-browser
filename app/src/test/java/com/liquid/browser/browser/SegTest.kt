package com.liquid.browser.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SegTest {
    /** 長度未知的下載曾因溢位存成 0 位元組的空檔案 */
    @Test fun unknownLengthHasBytesLeft() = assertTrue(Seg(0, DownloadEngine.UNKNOWN_END).left > 0)

    @Test fun dispositionNames() {
        fun n(s: String?) = Downloads.dispositionName(s)
        assertEquals("報告.docx", n("attachment; filename*=UTF-8''%E5%A0%B1%E5%91%8A.docx"))
        assertEquals("報告.docx", n("attachment; filename=\"x.docx\"; filename*=utf-8''%E5%A0%B1%E5%91%8A.docx"))
        assertEquals("報告.docx", n("attachment; filename=\"%E5%A0%B1%E5%91%8A.docx\""))
        assertEquals("報告.docx", n("attachment; filename=" + String("報告.docx".toByteArray(), Charsets.ISO_8859_1)))
        assertEquals("报告.doc", n("attachment; filename*=GBK''%B1%A8%B8%E6.doc"))
        assertEquals("a b;c.pdf", n("attachment; filename=\"a b;c.pdf\""))
        assertEquals("100%.txt", n("attachment; filename=\"100%.txt\""))
        assertEquals("evil.sh", n("attachment; filename=\"../../evil.sh\""))
        assertEquals("%41", n("attachment; filename=\"%2541\""))
        assertEquals(null, n("inline")); assertEquals(null, n(null))
    }
}
