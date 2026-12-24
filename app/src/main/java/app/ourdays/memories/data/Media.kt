package app.ourdays.memories.data

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** One photo or video. [key] is its folder and name, which survives a gallery re-index; [id] may not. */
data class Media(
    val id: Long,
    val key: String,
    val isVideo: Boolean,
    val takenAt: Long,
    val addedAt: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val bucketId: Long,
) {
    val uri: Uri
        get() = ContentUris.withAppendedId(
            if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            id,
        )

    val aspect: Float get() = if (width > 0 && height > 0) width.toFloat() / height else 1f

    fun dateTime(zone: ZoneId = ZoneId.systemDefault()): LocalDateTime =
        LocalDateTime.ofInstant(Instant.ofEpochMilli(takenAt), zone)

    fun date(zone: ZoneId = ZoneId.systemDefault()): LocalDate = dateTime(zone).toLocalDate()
}

data class Album(val id: Long, val name: String, val count: Int, val cover: Media)
