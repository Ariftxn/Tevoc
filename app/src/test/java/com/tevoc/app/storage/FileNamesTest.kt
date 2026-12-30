package com.tevoc.app.storage

import org.junit.Assert.assertEquals
import org.junit.Test

class FileNamesTest {
    @Test fun removesPath() = assertEquals("a.mp3", safeFileName("../../a.mp3"))
    @Test fun replacesForbidden() = assertEquals("a_b_.mp3", safeFileName("a:b?.mp3"))
    @Test fun keepsNonLatin() = assertEquals("lagu 音楽.mp3", safeFileName("lagu 音楽.mp3"))
}
