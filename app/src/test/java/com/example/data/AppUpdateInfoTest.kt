package com.example.data

import org.junit.Assert.*
import org.junit.Test

class AppUpdateInfoTest {
    private val hash="a".repeat(64)
    @Test fun newerOnlyAndCanonicalDownload() {
        val info=AppUpdateInfo.validate(19,"3.4-cloud","com.example",hash,1000,"Test","com.example")!!
        assertTrue(info.isNewerThan(18))
        assertFalse(info.isNewerThan(19))
        assertFalse(info.isNewerThan(20))
        assertEquals("tractorbook-v19",info.tag)
        assertEquals("https://github.com/jyotisingh2018bst-creator/Tractor-bookk/releases/download/tractorbook-v19/TractorBook.apk",info.downloadUrl)
    }
    @Test fun rejectsInvalidMetadata() {
        assertNull(AppUpdateInfo.validate(19,"3.4","bad.package",hash,1000,"","com.example"))
        assertNull(AppUpdateInfo.validate(19,"3.4","com.example","bogus",1000,"","com.example"))
        assertNull(AppUpdateInfo.validate(0,"3.4","com.example",hash,1000,"","com.example"))
        assertNull(AppUpdateInfo.validate(19,"bad/name","com.example",hash,1000,"","com.example"))
        assertNull(AppUpdateInfo.validate(19,"3.4","com.example",hash,AppUpdateInfo.MAX_APK_BYTES+1,"","com.example"))
        assertNull(AppUpdateInfo.validate(19,"3.4","com.example",hash,0,"","com.example"))
    }
    @Test fun refusesUntrustedHosts() {
        assertTrue(AppUpdateInfo.trustedHost("github.com"))
        assertTrue(AppUpdateInfo.trustedHost("release-assets.githubusercontent.com"))
        assertFalse(AppUpdateInfo.trustedHost("github.com.fake.example"))
        assertFalse(AppUpdateInfo.trustedHost("evil.example"))
    }
}
