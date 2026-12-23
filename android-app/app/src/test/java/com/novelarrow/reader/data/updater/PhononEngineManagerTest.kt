package com.novelarrow.reader.data.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhononEngineManagerTest {

    private val good = """{"versionName":"1.0.0","versionCode":1,"fingerprint":"abc",
        "apk":"phonon-engine.apk","size":123,"sha256":"ff00"}"""

    private val release = EngineRelease("1.2.0", 3, 123, "ff00", "https://example.test/phonon-engine.apk")

    @Test
    fun parsesAPublishedRelease() {
        val parsed = PhononEngineManager.parseRelease(good)
        assertEquals(
            EngineRelease(
                "1.0.0", 1, 123, "ff00",
                "https://github.com/faycalrafa/free-novel-reader-tts-android/releases/latest/download/phonon-engine.apk"
            ),
            parsed
        )
    }

    @Test
    fun refusesAMissingField() {
        listOf("versionName", "versionCode", "apk", "size", "sha256").forEach { field ->
            val broken = good.replace("\"$field\"", "\"other\"")
            assertNull(field, PhononEngineManager.parseRelease(broken))
        }
        assertNull(PhononEngineManager.parseRelease("not json"))
    }

    @Test
    fun refusesANameWithASlash() {
        assertNull(PhononEngineManager.parseRelease(good.replace("phonon-engine.apk", "../phonon-engine.apk")))
    }

    @Test
    fun resolvesTheStatus() {
        assertEquals(PhononEngineStatus.NotInstalled(null), PhononEngineManager.resolve(null, null, null))
        assertEquals(PhononEngineStatus.NotInstalled(release), PhononEngineManager.resolve(null, null, release))
        assertEquals(PhononEngineStatus.Installed("1.0.0"), PhononEngineManager.resolve(1, "1.0.0", null))
        assertEquals(PhononEngineStatus.UpdateAvailable(release), PhononEngineManager.resolve(2, "1.1.0", release))
        assertEquals(PhononEngineStatus.Installed("1.2.0"), PhononEngineManager.resolve(3, "1.2.0", release))
        assertEquals(PhononEngineStatus.Installed("1.3.0"), PhononEngineManager.resolve(4, "1.3.0", release))
    }
}
