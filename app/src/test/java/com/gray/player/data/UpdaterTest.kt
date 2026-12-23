package com.gray.player.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class) // for the real org.json
class UpdaterTest {
    private val answer = """{"tag_name":"v2.0.70","assets":[
        {"name":"aether-70-armeabi-v7a.apk","browser_download_url":"https://github.com/v7","digest":"sha256:cd","size":2},
        {"name":"aether-70.apk","browser_download_url":"https://github.com/arm64","digest":"sha256:ab","size":1}]}"""

    @Test
    fun picksTheApkForThisPhone() {
        assertEquals(Release("2.0.70", "https://github.com/arm64", "ab", 1), newer(answer, 61, listOf("arm64-v8a", "armeabi-v7a")))
        assertEquals("https://github.com/v7", newer(answer, 61, listOf("armeabi-v7a"))?.url)
        assertNull(newer(answer, 61, listOf("x86")))
    }

    @Test
    fun staysQuietWhenUpToDate() {
        assertNull(newer(answer, 70, listOf("arm64-v8a")))
        assertNull(newer(answer.replace("v2.0.70", "test-set"), 61, listOf("arm64-v8a")))
    }
}
