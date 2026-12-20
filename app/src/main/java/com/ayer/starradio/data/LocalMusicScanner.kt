package com.ayer.starradio.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 本机音乐扫描器：通过 MediaStore 读取手机本地音频文件（MP3 / FLAC / WAV / M4A / OGG，时长 ≥ 5 秒）。
 */
object LocalMusicScanner {
    const val LOCAL_ID_PREFIX = "local:"
    private const val MIN_DURATION_MS = 5_000L
    private val SUPPORTED_EXTS = setOf("mp3", "flac", "wav", "m4a", "ogg", "aac")
    private val ALBUM_ART_URI = Uri.parse("content://media/external/audio/albumart")

    fun requiredPermission(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, requiredPermission()) == PackageManager.PERMISSION_GRANTED

    fun isLocalTrack(track: Track): Boolean = track.id.startsWith(LOCAL_ID_PREFIX)

    suspend fun scan(context: Context): List<Track> = withContext(Dispatchers.IO) {
        if (!hasPermission(context)) return@withContext emptyList()
        val tracks = mutableListOf<Track>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DISPLAY_NAME,
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= ?"
        val selectionArgs = arrayOf(MIN_DURATION_MS.toString())
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder,
            )?.use { cursor ->
                val colId = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val colTitle = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val colArtist = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val colAlbum = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val colAlbumId = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val colSize = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val colMime = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val colDisplay = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val colDuration = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(colId)
                    val displayName = cursor.getString(colDisplay).orEmpty()
                    val mime = cursor.getString(colMime)
                    val ext = displayName.substringAfterLast('.', "").lowercase()
                    if (ext.isNotEmpty() && ext !in SUPPORTED_EXTS && mime?.startsWith("audio/") != true) {
                        continue
                    }
                    val title = cursor.getString(colTitle)?.trim()
                        ?.takeIf { it.isNotEmpty() }
                        ?: displayName.substringBeforeLast('.').ifBlank { "未知音轨" }
                    val rawArtist = cursor.getString(colArtist)?.trim().orEmpty()
                    val artist = if (rawArtist.isEmpty() || rawArtist == "<unknown>") "本机音乐" else rawArtist
                    val rawAlbum = cursor.getString(colAlbum)?.trim().orEmpty()
                    val album = if (rawAlbum.isEmpty() || rawAlbum == "<unknown>") "本机音频" else rawAlbum
                    val albumId = cursor.getLong(colAlbumId)
                    val duration = colDuration.takeIf { it >= 0 }?.let { cursor.getLong(it) }?.takeIf { it > 0L }
                    val size = cursor.getLong(colSize).takeIf { it > 0L }
                    val audioUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    val coverUri = if (albumId > 0L) ContentUris.withAppendedId(ALBUM_ART_URI, albumId).toString() else null

                    tracks += Track(
                        id = LOCAL_ID_PREFIX + id,
                        title = title,
                        artist = artist,
                        album = album,
                        audioUrl = audioUri.toString(),
                        coverUrl = coverUri,
                        lyrics = LyricsSource.None,
                        publishedAt = null,
                        updatedAt = null,
                        audioBytes = size,
                        audioMime = mime,
                        durationMs = duration,
                    )
                }
            }
        }
        tracks
    }
}
