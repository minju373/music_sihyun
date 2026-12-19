package com.hyunwoo.musicplayer.data

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File

/** SAF로 고른 파일들을 Track으로 바꾸는 도우미. 제목/아티스트/길이/앨범아트를 메타데이터에서 읽는다. */
object TrackImporter {

    fun import(context: Context, uris: List<Uri>): List<Track> =
        uris.mapNotNull { uri -> importOne(context, uri) }

    private fun importOne(context: Context, uri: Uri): Track? {
        // 재실행 후에도 파일을 열 수 있게 읽기 권한을 영구 보관
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }

        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() }
                ?: displayName(context, uri)
                ?: "제목 없음"
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty()
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val artworkPath = retriever.embeddedPicture?.let { bytes ->
                saveArtwork(context, uri, bytes)
            }
            Track(
                uri = uri.toString(),
                title = title,
                artist = artist,
                durationMs = duration,
                artworkPath = artworkPath,
            )
        } catch (e: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun displayName(context: Context, uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0) ?: return null
                    return name.substringBeforeLast('.')
                }
            }
        return uri.lastPathSegment
    }

    private fun saveArtwork(context: Context, uri: Uri, bytes: ByteArray): String? =
        runCatching {
            val dir = File(context.filesDir, "artwork").apply { mkdirs() }
            val file = File(dir, "${uri.toString().hashCode()}.img")
            file.writeBytes(bytes)
            file.absolutePath
        }.getOrNull()

    /** 가사 텍스트 파일 읽기 (UTF-8 기준, 실패하면 기본 인코딩으로 재시도) */
    fun readText(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?.toString(Charsets.UTF_8)
    }.getOrNull()
}
