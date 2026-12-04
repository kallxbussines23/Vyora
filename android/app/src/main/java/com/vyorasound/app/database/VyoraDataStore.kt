package com.vyorasound.app.database

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.vyorasound.app.domain.model.Album
import com.vyorasound.app.domain.model.Artist
import com.vyorasound.app.domain.model.Playlist
import com.vyorasound.app.domain.model.RepeatMode
import com.vyorasound.app.domain.model.Song
import com.vyorasound.app.presentation.theme.THEME_DEFAULT
import com.vyorasound.app.presentation.theme.THEME_LIQUID_GLASS
import com.vyorasound.app.presentation.theme.THEME_PURE_GLASS
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class ListeningStatEntry(
    val monthKey: String,
    val songId: String,
    val title: String,
    val artist: String,
    val playCount: Int = 0,
    val listeningMs: Long = 0L
)

private val Context.vyoraDataStore: DataStore<Preferences> by preferencesDataStore(name = "vyora_music_prefs")

class VyoraDataStore(
    private val context: Context,
    private val moshi: Moshi
) {
    private object Keys {
        val LIKED_SONGS = stringPreferencesKey("liked_songs_json")
        val RECENTLY_PLAYED = stringPreferencesKey("recently_played_json")
        val SAVED_ALBUMS = stringPreferencesKey("saved_albums_json")
        val SAVED_ARTISTS = stringPreferencesKey("saved_artists_json")
        val SAVED_PLAYLISTS = stringPreferencesKey("saved_playlists_json")
        val SEARCH_HISTORY = stringPreferencesKey("search_history_json")
        val SHUFFLE_ENABLED = booleanPreferencesKey("shuffle_enabled")
        val REPEAT_MODE = stringPreferencesKey("repeat_mode")
        val TASTE_SETUP_DONE = booleanPreferencesKey("taste_setup_done")
        val PROFILE_NAME = stringPreferencesKey("profile_name")
        val PREFERRED_GENRES = stringPreferencesKey("preferred_genres_json")
        val PREFERRED_ARTISTS = stringPreferencesKey("preferred_artists_json")
        val TOTAL_LISTENING_MS = longPreferencesKey("total_listening_ms")
        val TOTAL_PLAYS = intPreferencesKey("total_plays")
        val SELECTED_THEME = stringPreferencesKey("selected_theme")
        val LISTENING_STATS = stringPreferencesKey("listening_stats_json")
    }

    private val songListAdapter = moshi.adapter<List<Song>>(
        Types.newParameterizedType(List::class.java, Song::class.java)
    )
    private val albumListAdapter = moshi.adapter<List<Album>>(
        Types.newParameterizedType(List::class.java, Album::class.java)
    )
    private val artistListAdapter = moshi.adapter<List<Artist>>(
        Types.newParameterizedType(List::class.java, Artist::class.java)
    )
    private val playlistListAdapter = moshi.adapter<List<Playlist>>(
        Types.newParameterizedType(List::class.java, Playlist::class.java)
    )
    private val stringListAdapter = moshi.adapter<List<String>>(
        Types.newParameterizedType(List::class.java, String::class.java)
    )
    private val listeningStatsAdapter = moshi.adapter<List<ListeningStatEntry>>(
        Types.newParameterizedType(List::class.java, ListeningStatEntry::class.java)
    )

    val likedSongsFlow: Flow<List<Song>> = context.vyoraDataStore.data.map { prefs ->
        decodeList(prefs[Keys.LIKED_SONGS], songListAdapter)
    }

    val recentlyPlayedFlow: Flow<List<Song>> = context.vyoraDataStore.data.map { prefs ->
        decodeList(prefs[Keys.RECENTLY_PLAYED], songListAdapter)
    }

    val savedAlbumsFlow: Flow<List<Album>> = context.vyoraDataStore.data.map { prefs ->
        decodeList(prefs[Keys.SAVED_ALBUMS], albumListAdapter)
    }

    val savedArtistsFlow: Flow<List<Artist>> = context.vyoraDataStore.data.map { prefs ->
        decodeList(prefs[Keys.SAVED_ARTISTS], artistListAdapter)
    }

    val savedPlaylistsFlow: Flow<List<Playlist>> = context.vyoraDataStore.data.map { prefs ->
        decodeList(prefs[Keys.SAVED_PLAYLISTS], playlistListAdapter)
    }

    val searchHistoryFlow: Flow<List<String>> = context.vyoraDataStore.data.map { prefs ->
        decodeList(prefs[Keys.SEARCH_HISTORY], stringListAdapter)
    }

    val shuffleEnabledFlow: Flow<Boolean> = context.vyoraDataStore.data.map { prefs ->
        prefs[Keys.SHUFFLE_ENABLED] ?: false
    }

    val selectedThemeFlow: Flow<String> = context.vyoraDataStore.data.map { prefs ->
        when (prefs[Keys.SELECTED_THEME]) {
            THEME_LIQUID_GLASS -> THEME_LIQUID_GLASS
            THEME_PURE_GLASS -> THEME_PURE_GLASS
            else -> THEME_DEFAULT
        }
    }

    val profileNameFlow: Flow<String> = context.vyoraDataStore.data.map { it[Keys.PROFILE_NAME].orEmpty() }
    val tasteSetupDoneFlow: Flow<Boolean> = context.vyoraDataStore.data.map { it[Keys.TASTE_SETUP_DONE] ?: false }
    val preferredGenresFlow: Flow<List<String>> = context.vyoraDataStore.data.map { decodeList(it[Keys.PREFERRED_GENRES], stringListAdapter) }
    val preferredArtistsFlow: Flow<List<String>> = context.vyoraDataStore.data.map { decodeList(it[Keys.PREFERRED_ARTISTS], stringListAdapter) }
    val totalListeningMsFlow: Flow<Long> = context.vyoraDataStore.data.map { it[Keys.TOTAL_LISTENING_MS] ?: 0L }
    val totalPlaysFlow: Flow<Int> = context.vyoraDataStore.data.map { it[Keys.TOTAL_PLAYS] ?: 0 }
    val listeningStatsFlow: Flow<List<ListeningStatEntry>> = context.vyoraDataStore.data.map {
        decodeList(it[Keys.LISTENING_STATS], listeningStatsAdapter)
    }

    val repeatModeFlow: Flow<RepeatMode> = context.vyoraDataStore.data.map { prefs ->
        val raw = prefs[Keys.REPEAT_MODE]
        runCatching { if (raw != null) RepeatMode.valueOf(raw) else RepeatMode.OFF }
            .getOrDefault(RepeatMode.OFF)
    }

    suspend fun setSelectedTheme(themeId: String) {
        val normalizedTheme = when (themeId) {
            THEME_LIQUID_GLASS -> THEME_LIQUID_GLASS
            THEME_PURE_GLASS -> THEME_PURE_GLASS
            else -> THEME_DEFAULT
        }
        context.vyoraDataStore.edit { prefs ->
            prefs[Keys.SELECTED_THEME] = normalizedTheme
        }
    }

    suspend fun updateLikedSongs(transform: (List<Song>) -> List<Song>) {
        context.vyoraDataStore.edit { prefs ->
            val current = decodeList(prefs[Keys.LIKED_SONGS], songListAdapter)
            prefs[Keys.LIKED_SONGS] = songListAdapter.toJson(transform(current))
        }
    }

    suspend fun updateRecentlyPlayed(transform: (List<Song>) -> List<Song>) {
        context.vyoraDataStore.edit { prefs ->
            val current = decodeList(prefs[Keys.RECENTLY_PLAYED], songListAdapter)
            prefs[Keys.RECENTLY_PLAYED] = songListAdapter.toJson(transform(current).take(50))
        }
    }

    suspend fun updateSavedAlbums(transform: (List<Album>) -> List<Album>) {
        context.vyoraDataStore.edit { prefs ->
            val current = decodeList(prefs[Keys.SAVED_ALBUMS], albumListAdapter)
            prefs[Keys.SAVED_ALBUMS] = albumListAdapter.toJson(transform(current))
        }
    }

    suspend fun updateSavedArtists(transform: (List<Artist>) -> List<Artist>) {
        context.vyoraDataStore.edit { prefs ->
            val current = decodeList(prefs[Keys.SAVED_ARTISTS], artistListAdapter)
            prefs[Keys.SAVED_ARTISTS] = artistListAdapter.toJson(transform(current))
        }
    }

    suspend fun updateSavedPlaylists(transform: (List<Playlist>) -> List<Playlist>) {
        context.vyoraDataStore.edit { prefs ->
            val current = decodeList(prefs[Keys.SAVED_PLAYLISTS], playlistListAdapter)
            prefs[Keys.SAVED_PLAYLISTS] = playlistListAdapter.toJson(transform(current))
        }
    }

    suspend fun updateSearchHistory(transform: (List<String>) -> List<String>) {
        context.vyoraDataStore.edit { prefs ->
            val current = decodeList(prefs[Keys.SEARCH_HISTORY], stringListAdapter)
            prefs[Keys.SEARCH_HISTORY] = stringListAdapter.toJson(transform(current).take(20))
        }
    }

    suspend fun saveMusicTaste(name: String, genres: List<String>, artists: List<String>) {
        context.vyoraDataStore.edit { prefs ->
            prefs[Keys.PROFILE_NAME] = name.trim().take(40)
            prefs[Keys.PREFERRED_GENRES] = stringListAdapter.toJson(genres.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(12))
            prefs[Keys.PREFERRED_ARTISTS] = stringListAdapter.toJson(artists.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(20))
            prefs[Keys.TASTE_SETUP_DONE] = true
        }
    }

    suspend fun addListeningTime(milliseconds: Long, song: Song? = null) {
        if (milliseconds <= 0L) return
        context.vyoraDataStore.edit { prefs ->
            prefs[Keys.TOTAL_LISTENING_MS] = (prefs[Keys.TOTAL_LISTENING_MS] ?: 0L) + milliseconds
            if (song != null) {
                val monthKey = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
                val current = decodeList(prefs[Keys.LISTENING_STATS], listeningStatsAdapter).toMutableList()
                val index = current.indexOfFirst { it.monthKey == monthKey && it.songId == song.id }
                if (index >= 0) current[index] = current[index].copy(listeningMs = current[index].listeningMs + milliseconds)
                else current.add(ListeningStatEntry(monthKey, song.id, song.title, song.artist, listeningMs = milliseconds))
                prefs[Keys.LISTENING_STATS] = listeningStatsAdapter.toJson(current.takeLast(3000))
            }
        }
    }

    suspend fun recordPlay(song: Song) {
        context.vyoraDataStore.edit { prefs ->
            prefs[Keys.TOTAL_PLAYS] = (prefs[Keys.TOTAL_PLAYS] ?: 0) + 1
            val monthKey = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
            val current = decodeList(prefs[Keys.LISTENING_STATS], listeningStatsAdapter).toMutableList()
            val index = current.indexOfFirst { it.monthKey == monthKey && it.songId == song.id }
            if (index >= 0) current[index] = current[index].copy(playCount = current[index].playCount + 1)
            else current.add(ListeningStatEntry(monthKey, song.id, song.title, song.artist, playCount = 1))
            prefs[Keys.LISTENING_STATS] = listeningStatsAdapter.toJson(current.takeLast(3000))
        }
    }

    suspend fun setShuffleEnabled(enabled: Boolean) {
        context.vyoraDataStore.edit { prefs ->
            prefs[Keys.SHUFFLE_ENABLED] = enabled
        }
    }

    suspend fun setRepeatMode(mode: RepeatMode) {
        context.vyoraDataStore.edit { prefs ->
            prefs[Keys.REPEAT_MODE] = mode.name
        }
    }

    private fun <T> decodeList(
        json: String?,
        adapter: com.squareup.moshi.JsonAdapter<List<T>>
    ): List<T> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching { adapter.fromJson(json).orEmpty() }.getOrDefault(emptyList())
    }
}
