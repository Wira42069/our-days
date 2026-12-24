package app.ourdays.memories.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import java.time.ZoneId
import android.content.ContentUris

enum class Access { NONE, SOME, ALL }

class Gallery(private val context: Context, private val store: Store) {

    val permissions: Array<String>
        get() = when {
            Build.VERSION.SDK_INT >= 34 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            )
            Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

    fun access(): Access {
        fun has(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
        return when {
            Build.VERSION.SDK_INT < 33 -> if (has(Manifest.permission.READ_EXTERNAL_STORAGE)) Access.ALL else Access.NONE
            has(Manifest.permission.READ_MEDIA_IMAGES) && has(Manifest.permission.READ_MEDIA_VIDEO) -> Access.ALL
            has(Manifest.permission.READ_MEDIA_IMAGES) || has(Manifest.permission.READ_MEDIA_VIDEO) -> Access.SOME
            Build.VERSION.SDK_INT >= 34 && has(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> Access.SOME
            else -> Access.NONE
        }
    }

    /** Every photo and video, newest first, with the name of the folder it is in. */
    private fun scan(buckets: Set<Long>?): List<Pair<Media, String>> {
        if (access() == Access.NONE || buckets?.isEmpty() == true) return emptyList()
        val c = MediaStore.Files.FileColumns._ID
        val columns = arrayOf(
            c,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.MediaColumns.DATE_TAKEN,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.ORIENTATION,
            MediaStore.MediaColumns.DURATION,
            MediaStore.MediaColumns.BUCKET_ID,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
        )
        val types = "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}, ${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO})"
        val where = if (buckets == null) types else "$types AND ${MediaStore.MediaColumns.BUCKET_ID} IN (${buckets.joinToString(",")})"
        val zone = ZoneId.systemDefault()
        val known = if (buckets == null) emptyMap() else store.fileDates()
        val learned = mutableMapOf<String, Long>()
        val found = mutableListOf<Pair<Media, String>>()
        context.contentResolver.query(
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), columns, where, null, null,
        )?.use { row ->
            while (row.moveToNext()) {
                val name = row.getString(1) ?: continue
                val sideways = row.getInt(9) % 180 != 0
                val w = row.getInt(7)
                val h = row.getInt(8)
                val added = row.getLong(5) * 1000
                val key = (row.getString(2) ?: "") + name
                val isVideo = row.getInt(3) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                val id = row.getLong(0)
                val insideFile = {
                    // Opening files is slow, so skip it when only listing albums and remember the answers.
                    if (buckets == null || isVideo) 0L
                    else known[key] ?: learned.getOrPut(key) { exifDate(ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id), zone) }
                }
                found += Media(
                    id = id,
                    key = key,
                    isVideo = isVideo,
                    takenAt = Dates.takenAt(name, row.getLong(4), added, row.getLong(6) * 1000, zone, insideFile),
                    addedAt = added,
                    width = if (sideways) h else w,
                    height = if (sideways) w else h,
                    durationMs = row.getLong(10),
                    bucketId = row.getLong(11),
                ) to (row.getString(12) ?: "Internal storage")
            }
        }
        if (learned.isNotEmpty()) store.saveFileDates(learned)
        return found.sortedByDescending { it.first.takenAt }
    }

    private fun exifDate(uri: Uri, zone: ZoneId): Long = runCatching {
        context.contentResolver.openInputStream(uri)?.use {
            val exif = ExifInterface(it)
            Dates.fromExif(exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) ?: exif.getAttribute(ExifInterface.TAG_DATETIME), zone)
        }
    }.getOrNull() ?: 0L

    fun load(buckets: Set<Long>): List<Media> = scan(buckets).map { it.first }.distinctBy { it.key }

    fun albums(): List<Album> = scan(null).groupBy { it.first.bucketId }
        .map { (id, items) -> Album(id, items.first().second, items.size, items.first().first) }
        .sortedByDescending { it.count }
}
