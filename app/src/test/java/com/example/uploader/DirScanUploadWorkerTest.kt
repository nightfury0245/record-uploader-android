package com.example.uploader

import org.junit.Assert.assertEquals
import org.junit.Test

class DirScanUploadWorkerTest {

    @Test
    fun `buildDedupKey combines name length and modified`() {
        val key = DirScanUploadWorker.buildDedupKey("song.mp3", 1024L, 1700000000L)
        assertEquals("song.mp3|1024|1700000000", key)
    }
}
