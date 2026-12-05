package com.local.offlinemediaplayer.shrinkit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipFileNamesTest {
    @Test
    fun `reserved characters become spaces and whitespace collapses`() {
        assertEquals("AC DC Back In Black", ClipFileNames.sanitize("AC/DC: Back\\In  *Black?"))
    }

    @Test
    fun `a typed extension is not doubled`() {
        assertEquals("Bell.m4a", ClipFileNames.displayName("Bell.m4a"))
        assertEquals("Bell.m4a", ClipFileNames.displayName("Bell.M4A"))
    }

    @Test
    fun `leading dots cannot make a hidden file`() {
        assertEquals("hidden", ClipFileNames.sanitize("...hidden"))
    }

    @Test
    fun `empty or junk-only input falls back to a usable name`() {
        assertEquals("Ringtone", ClipFileNames.sanitize("   "))
        assertEquals("Ringtone", ClipFileNames.sanitize("///"))
        assertEquals("Ringtone", ClipFileNames.sanitize(".m4a"))
    }

    @Test
    fun `long names are capped`() {
        assertTrue(ClipFileNames.sanitize("x".repeat(500)).length <= 80)
    }

    @Test
    fun `suggestion is based on the song title`() {
        assertEquals("Shape of You ringtone", ClipFileNames.suggest("Shape of You"))
    }

    @Test
    fun `unique appends a counter until the name is free`() {
        val taken = setOf("Bell.m4a", "Bell (1).m4a")
        assertEquals("Bell (2).m4a", ClipFileNames.unique("Bell") { it in taken })
        assertEquals("New.m4a", ClipFileNames.unique("New") { it in taken })
    }
}
