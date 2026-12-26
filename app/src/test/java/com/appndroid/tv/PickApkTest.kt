package com.appndroid.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PickApkTest {
    private fun apk(code: Long, minSdk: Int = 1, abi: String? = null) =
        Apk("u$code", "$code", code, 1, minSdk = minSdk, abis = listOfNotNull(abi))

    @Test fun ignoresIncompatibleVersions() {
        val list = listOf(apk(1), apk(2, minSdk = 99), apk(3, abi = "x86"))
        assertEquals(1L, pickApk(list, 28, listOf("armeabi-v7a"))?.versionCode)
    }

    @Test fun respectsSuggestedVersion() {
        assertEquals(2L, pickApk(listOf(apk(1), apk(2), apk(3)), 28, emptyList(), 2)?.versionCode)
    }

    @Test fun returnsNullWhenNothingFits() {
        assertNull(pickApk(listOf(apk(1, minSdk = 30)), 28, emptyList()))
    }
}
