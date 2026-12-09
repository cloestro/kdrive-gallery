package com.cloestro.kdrivegallery.data.metadata

import android.content.Context
import androidx.exifinterface.media.ExifInterface
import com.cloestro.kdrivegallery.data.api.KDriveApi
import com.cloestro.kdrivegallery.data.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Reads EXIF directly from the beginning of the original file.
 *
 * kDrive does not expose EXIF through its JSON API, so the first few megabytes
 * of the original image are fetched with a Range request, cached briefly, and
 * parsed with AndroidX ExifInterface. Nothing is stored permanently and the
 * full picture is never downloaded just to show its info.
 */
class PhotoMetadataRepository(
    context: Context,
    private val client: OkHttpClient,
) {
    private val cacheDir = File(context.cacheDir, "exif").apply { mkdirs() }

    // Small access-ordered cache so swiping back and forth stays instant.
    private val cache = object : LinkedHashMap<String, PhotoMetadata>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PhotoMetadata>?): Boolean =
            size > 48
    }
    private val cacheLock = Mutex()

    suspend fun metadataFor(item: MediaItem): PhotoMetadata = withContext(Dispatchers.IO) {
        readMetadataOrNull(item) ?: PhotoMetadata(
            name = item.name,
            takenAt = item.takenAt,
            sizeBytes = item.sizeBytes,
        )
    }

    /**
     * Returns null when the EXIF head could not be fetched (network/auth error),
     * so callers can decide not to mark the photo as indexed and retry later.
     */
    suspend fun readMetadataOrNull(item: MediaItem): PhotoMetadata? = withContext(Dispatchers.IO) {
        cacheLock.withLock { cache[item.id] }?.let { return@withContext it }

        val file = runCatching { fetchExifHead(item) }.getOrNull() ?: return@withContext null
        val parsed = parseExif(file, item)
        file?.delete()

        val metadata = parsed ?: PhotoMetadata(
            name = item.name,
            takenAt = item.takenAt,
            sizeBytes = item.sizeBytes,
        )
        cacheLock.withLock { cache[item.id] = metadata }
        metadata
    }

    private fun fetchExifHead(item: MediaItem): File {
        val target = File(cacheDir, "${item.driveId}-${item.fileId}.exif")
        val request = Request.Builder()
            .url(KDriveApi.downloadUrl(item.driveId, item.fileId))
            // EXIF lives at the start of the file; 3 MB is generous for HEIC too.
            .header("Range", "bytes=0-${HEAD_BYTES - 1}")
            .build()

        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            val body = response.body ?: error("Empty body")
            body.byteStream().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var written = 0L
                    while (written < HEAD_BYTES) {
                        val remaining = (HEAD_BYTES - written).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                        val read = input.read(buffer, 0, minOf(buffer.size, remaining))
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        written += read
                    }
                }
            }
        }
        check(target.length() > 0) { "No data" }
        return target
    }

    private fun parseExif(file: File, item: MediaItem): PhotoMetadata? = runCatching {
        val exif = ExifInterface(file.absolutePath)

        val gps = FloatArray(2)
        val hasGps = exif.getLatLong(gps)

        val width = firstPositive(
            exif.getAttributeInt(ExifInterface.TAG_PIXEL_X_DIMENSION, 0),
            exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0),
        )
        val height = firstPositive(
            exif.getAttributeInt(ExifInterface.TAG_PIXEL_Y_DIMENSION, 0),
            exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0),
        )

        val rawDate = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
            ?: exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED)
            ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
        val exifDate = parseExifDate(rawDate)

        PhotoMetadata(
            name = item.name,
            takenAt = exifDate ?: item.takenAt,
            make = exif.getAttribute(ExifInterface.TAG_MAKE).clean(),
            model = exif.getAttribute(ExifInterface.TAG_MODEL).clean(),
            lens = (exif.getAttribute(ExifInterface.TAG_LENS_MODEL)
                ?: exif.getAttribute(ExifInterface.TAG_LENS_SPECIFICATION)).clean(),
            aperture = exif.getAttribute(ExifInterface.TAG_F_NUMBER).formatAperture(),
            shutterSpeed = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME).formatShutter(),
            iso = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY).clean()?.let { "ISO $it" },
            focalLength = exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH).formatFocalLength(),
            width = width,
            height = height,
            sizeBytes = item.sizeBytes,
            latitude = if (hasGps) gps[0].toDouble() else null,
            longitude = if (hasGps) gps[1].toDouble() else null,
            hasExif = true,
            takenAtFromExif = exifDate != null,
        )
    }.getOrNull()

    private fun firstPositive(vararg values: Int): Int? = values.firstOrNull { it > 0 }

    private fun String?.clean(): String? =
        this?.trim()?.trim('\u0000')?.takeIf { it.isNotBlank() }

    private fun String?.formatAperture(): String? {
        val value = this?.toDoubleOrNull() ?: return this.clean()
        return "ƒ/${trimTrailingZero(value)}"
    }

    private fun String?.formatShutter(): String? {
        val seconds = this?.toDoubleOrNull() ?: return this.clean()
        if (seconds <= 0.0) return clean()
        return if (seconds >= 1.0) {
            "${trimTrailingZero(seconds)} s"
        } else {
            "1/${(1.0 / seconds).roundToInt()} s"
        }
    }

    private fun String?.formatFocalLength(): String? {
        val value = this?.toDoubleOrNull() ?: return this.clean()
        return "${trimTrailingZero(value)} mm"
    }

    private fun trimTrailingZero(value: Double): String =
        if (value == value.toLong().toDouble()) value.toLong().toString()
        else String.format(Locale.US, "%.1f", value)

    private fun parseExifDate(raw: String?): LocalDateTime? {
        val value = raw?.trim()?.takeIf { it.length >= 19 } ?: return null
        return runCatching {
            LocalDateTime.parse(value.substring(0, 19), EXIF_DATE_FORMAT)
        }.getOrNull()
    }

    companion object {
        private const val HEAD_BYTES = 3L * 1024 * 1024
        private val EXIF_DATE_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss", Locale.US)
    }
}
