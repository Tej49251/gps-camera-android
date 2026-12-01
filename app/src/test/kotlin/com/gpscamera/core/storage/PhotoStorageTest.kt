package com.gpscamera.core.storage

import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoStorageTest {
    @Test
    fun buildPhotoDisplayNameProducesValidJpegFilename() {
        val name = PhotoStorage.buildPhotoDisplayName(1_796_021_340_123L)
        assertTrue(name.matches(Regex("^IMG_\\d{8}_\\d{6}_\\d{3}\\.jpg$")))

        val origName = PhotoStorage.buildPhotoDisplayName(1_796_021_340_123L, "_ORIG")
        assertTrue(origName.matches(Regex("^IMG_\\d{8}_\\d{6}_\\d{3}_ORIG\\.jpg$")))
    }
}
