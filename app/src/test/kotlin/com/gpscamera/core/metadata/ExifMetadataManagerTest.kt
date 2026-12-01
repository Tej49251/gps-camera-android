package com.gpscamera.core.metadata

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Date
import java.util.TimeZone

class ExifMetadataManagerTest {
    @Test
    fun formatLocalDateTimeAndOffsetRespectTimezone() {
        val captureTimeMs = 1_796_021_340_000L // 2026-11-30T06:49:00Z -> 12:19:00 IST
        val ist = TimeZone.getTimeZone("Asia/Kolkata")

        assertEquals("2026:11:30 12:19:00", ExifMetadataManager.formatExifLocalDateTime(captureTimeMs, ist))
        assertEquals("+05:30", ExifMetadataManager.formatTimezoneOffset(captureTimeMs, ist))

        val utc = TimeZone.getTimeZone("UTC")
        assertEquals("2026:11:30 06:49:00", ExifMetadataManager.formatExifLocalDateTime(captureTimeMs, utc))
        assertEquals("+00:00", ExifMetadataManager.formatTimezoneOffset(captureTimeMs, utc))
    }

    @Test
    fun formatUtcGpsDateAndTimeUseUtc() {
        val captureTimeMs = 1_796_021_340_000L // 2026-11-30T06:49:00Z
        val date = Date(captureTimeMs)

        assertEquals("2026:11:30", ExifMetadataManager.formatUtcGpsDate(date))
        assertEquals("06:49:00", ExifMetadataManager.formatUtcGpsTime(date))
    }

    @Test
    fun formatPositiveRationalRoundsToTwoDecimals() {
        assertEquals("450/100", ExifMetadataManager.formatPositiveRational(4.5))
        assertEquals("1235/100", ExifMetadataManager.formatPositiveRational(12.346))
        assertEquals("0/100", ExifMetadataManager.formatPositiveRational(-3.0))
    }
}
