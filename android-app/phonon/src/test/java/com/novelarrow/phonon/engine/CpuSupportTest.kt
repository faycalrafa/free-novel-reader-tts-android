package com.novelarrow.phonon.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class CpuSupportTest {
    private val all = "processor\t: 0\nFeatures\t: fp asimd fphp asimdhp asimddp\n"

    @Test
    fun allFeaturesUseTheFastLibrary() {
        assertEquals("ptts_ffi", CpuSupport.libraryName("arm64-v8a", all))
    }

    @Test
    fun oneMissingFeatureUsesTheBaseLibrary() {
        assertEquals("ptts_ffi_base", CpuSupport.libraryName("arm64-v8a", "Features\t: fp asimd asimdhp\n"))
    }

    @Test
    fun x86AlwaysUsesTheFastLibrary() {
        assertEquals("ptts_ffi", CpuSupport.libraryName("x86_64", "flags\t: fpu sse2\n"))
    }

    @Test
    fun anyCoreLackingFeaturesUsesTheBaseLibrary() {
        val mixed = all + "processor\t: 1\nFeatures\t: fp asimd\n"
        assertEquals("ptts_ffi_base", CpuSupport.libraryName("arm64-v8a", mixed))
    }
}
