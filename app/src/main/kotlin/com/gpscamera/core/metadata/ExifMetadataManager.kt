package com.gpscamera.core.metadata

import androidx.exifinterface.media.ExifInterface
import com.gpscamera.core.location.LocationData
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToLong

data class PhotoExifSummary(
    val latitude: Double?,
    val longitude: Double?,
    val altitudeMeters: Double?,
    val gpsDateStamp: String?,
    val gpsTimeStamp: String?,
    val dateTimeOriginal: String?,
    val gpsProcessingMethod: String?,
    val horizontalAccuracyMeters: Double?,
    val orientation: Int
)

object ExifMetadataManager {

    private val cameraCopyTags = listOf(
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_F_NUMBER,
        ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
        ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_FLASH,
        ExifInterface.TAG_WHITE_BALANCE
    )

    private val gpsStripTags = listOf(
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_GPS_PROCESSING_METHOD,
        ExifInterface.TAG_GPS_H_POSITIONING_ERROR,
        ExifInterface.TAG_GPS_SPEED,
        ExifInterface.TAG_GPS_SPEED_REF,
        ExifInterface.TAG_GPS_TRACK,
        ExifInterface.TAG_GPS_TRACK_REF,
        ExifInterface.TAG_GPS_IMG_DIRECTION,
        ExifInterface.TAG_GPS_IMG_DIRECTION_REF,
        ExifInterface.TAG_GPS_DOP,
        ExifInterface.TAG_GPS_SATELLITES,
        ExifInterface.TAG_GPS_STATUS,
        ExifInterface.TAG_GPS_MEASURE_MODE,
        ExifInterface.TAG_GPS_MAP_DATUM,
        ExifInterface.TAG_GPS_AREA_INFORMATION,
        ExifInterface.TAG_GPS_VERSION_ID
    )

    fun writeCaptureMetadata(
        jpegFile: File,
        captureTimeMillis: Long,
        location: LocationData?,
        timeZone: TimeZone = TimeZone.getDefault()
    ) {
        val exif = ExifInterface(jpegFile)

        val localDateTime = formatExifLocalDateTime(captureTimeMillis, timeZone)
        val offsetString = formatTimezoneOffset(captureTimeMillis, timeZone)
        exif.setAttribute(ExifInterface.TAG_DATETIME, localDateTime)
        exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, localDateTime)
        exif.setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, localDateTime)
        exif.setAttribute(ExifInterface.TAG_OFFSET_TIME, offsetString)
        exif.setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, offsetString)
        exif.setAttribute(ExifInterface.TAG_OFFSET_TIME_DIGITIZED, offsetString)

        if (location != null) {
            exif.setLatLong(location.latitude, location.longitude)
            location.altitudeMeters?.let { exif.setAltitude(it) }

            val utcDate = Date(location.timestampMillis)
            exif.setAttribute(ExifInterface.TAG_GPS_DATESTAMP, formatUtcGpsDate(utcDate))
            exif.setAttribute(ExifInterface.TAG_GPS_TIMESTAMP, formatUtcGpsTime(utcDate))

            location.provider
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.let { provider ->
                    exif.setAttribute(
                        ExifInterface.TAG_GPS_PROCESSING_METHOD,
                        provider.uppercase(Locale.US)
                    )
                }

            location.horizontalAccuracyMeters
                ?.takeIf { it >= 0f }
                ?.let { accuracy ->
                    exif.setAttribute(
                        ExifInterface.TAG_GPS_H_POSITIONING_ERROR,
                        formatPositiveRational(accuracy.toDouble())
                    )
                }

            location.speedMetersPerSecond
                ?.takeIf { it >= 0f }
                ?.let { speedMps ->
                    val kmh = speedMps * 3.6
                    exif.setAttribute(ExifInterface.TAG_GPS_SPEED_REF, "K")
                    exif.setAttribute(ExifInterface.TAG_GPS_SPEED, formatPositiveRational(kmh))
                }

            location.bearingDegrees
                ?.takeIf { it in 0f..360f }
                ?.let { bearing ->
                    exif.setAttribute(ExifInterface.TAG_GPS_TRACK_REF, "T")
                    exif.setAttribute(
                        ExifInterface.TAG_GPS_TRACK,
                        formatPositiveRational(bearing.toDouble())
                    )
                }
        }

        exif.saveAttributes()
    }

    /**
     * Copies camera hardware tags from [sourceJpegFile] to the upright [destJpegFile],
     * resets orientation to [ExifInterface.ORIENTATION_NORMAL], and writes capture & GPS EXIF.
     */
    fun writeWatermarkedMetadata(
        sourceJpegFile: File,
        destJpegFile: File,
        captureTimeMillis: Long,
        location: LocationData?,
        timeZone: TimeZone = TimeZone.getDefault()
    ) {
        val sourceExif = ExifInterface(sourceJpegFile)
        val destExif = ExifInterface(destJpegFile)
        cameraCopyTags.forEach { tag ->
            sourceExif.getAttribute(tag)?.let { value ->
                destExif.setAttribute(tag, value)
            }
        }
        destExif.setAttribute(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL.toString()
        )
        destExif.saveAttributes()
        writeCaptureMetadata(destJpegFile, captureTimeMillis, location, timeZone)
    }

    fun stripGpsMetadata(jpegFile: File) {
        val exif = ExifInterface(jpegFile)
        gpsStripTags.forEach { tag ->
            exif.setAttribute(tag, null)
        }
        exif.saveAttributes()
    }

    fun readSummary(jpegFile: File): PhotoExifSummary =
        parseSummary(ExifInterface(jpegFile))

    fun readSummary(inputStream: InputStream): PhotoExifSummary =
        parseSummary(ExifInterface(inputStream))

    private fun parseSummary(exif: ExifInterface): PhotoExifSummary {
        val latLong = exif.latLong
        val altitude = exif.getAltitude(Double.NaN).takeUnless { it.isNaN() }
        val horizontalError = exif.getAttributeDouble(
            ExifInterface.TAG_GPS_H_POSITIONING_ERROR,
            Double.NaN
        ).takeUnless { it.isNaN() }

        return PhotoExifSummary(
            latitude = latLong?.getOrNull(0),
            longitude = latLong?.getOrNull(1),
            altitudeMeters = altitude,
            gpsDateStamp = exif.getAttribute(ExifInterface.TAG_GPS_DATESTAMP),
            gpsTimeStamp = exif.getAttribute(ExifInterface.TAG_GPS_TIMESTAMP),
            dateTimeOriginal = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL),
            gpsProcessingMethod = exif.getAttribute(ExifInterface.TAG_GPS_PROCESSING_METHOD),
            horizontalAccuracyMeters = horizontalError,
            orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_UNDEFINED
            )
        )
    }

    internal fun formatExifLocalDateTime(millis: Long, timeZone: TimeZone): String =
        SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).apply {
            this.timeZone = timeZone
        }.format(Date(millis))

    internal fun formatTimezoneOffset(millis: Long, timeZone: TimeZone): String {
        val offsetMinutes = timeZone.getOffset(millis) / 60_000
        val sign = if (offsetMinutes >= 0) "+" else "-"
        val absMinutes = kotlin.math.abs(offsetMinutes)
        return String.format(Locale.US, "%s%02d:%02d", sign, absMinutes / 60, absMinutes % 60)
    }

    internal fun formatUtcGpsDate(date: Date): String =
        SimpleDateFormat("yyyy:MM:dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(date)

    internal fun formatUtcGpsTime(date: Date): String =
        SimpleDateFormat("HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(date)

    internal fun formatPositiveRational(value: Double): String {
        val scaled = (value.coerceAtLeast(0.0) * 100.0).roundToLong()
        return "$scaled/100"
    }
}
