package com.hyunwoo.musicplayer.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore by preferencesDataStore(name = "tracks")

/**
 * 재생목록 저장소.
 *
 * Room 대신 DataStore를 쓴 이유: 개인용 앱이라 곡 수가 많지 않고,
 * 저장할 게 "곡 목록 + 수정한 제목 + 가사"뿐이라 테이블/마이그레이션 없이
 * JSON 한 덩어리로 충분하다. 곡이 수천 개로 늘거나 검색이 필요해지면 Room으로 옮기면 된다.
 */
class TrackStore(private val context: Context) {

    private val key = stringPreferencesKey("tracks_json")

    val tracks: Flow<List<Track>> = context.dataStore.data.map { prefs ->
        decode(prefs[key].orEmpty())
    }

    suspend fun save(tracks: List<Track>) {
        context.dataStore.edit { it[key] = encode(tracks) }
    }

    private fun encode(tracks: List<Track>): String {
        val array = JSONArray()
        tracks.forEach { t ->
            array.put(
                JSONObject()
                    .put("uri", t.uri)
                    .put("title", t.title)
                    .put("artist", t.artist)
                    .put("durationMs", t.durationMs)
                    .put("artworkPath", t.artworkPath ?: JSONObject.NULL)
                    .put("lyrics", t.lyrics ?: JSONObject.NULL)
            )
        }
        return array.toString()
    }

    private fun decode(json: String): List<Track> {
        if (json.isBlank()) return emptyList()
        val array = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        return List(array.length()) { i ->
            val o = array.getJSONObject(i)
            Track(
                uri = o.getString("uri"),
                title = o.optString("title"),
                artist = o.optString("artist"),
                durationMs = o.optLong("durationMs"),
                artworkPath = o.optString("artworkPath").ifBlank { null },
                lyrics = o.optString("lyrics").ifBlank { null },
            )
        }
    }
}
