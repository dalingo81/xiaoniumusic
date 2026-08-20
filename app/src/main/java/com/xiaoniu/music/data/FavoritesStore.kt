package com.xiaoniu.music.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.favoritesDataStore by preferencesDataStore(name = "favorites")

/** 收藏歌曲的本地持久化（按音乐 path 存储） */
object FavoritesStore {
    private val KEY_FAVORITES = stringSetPreferencesKey("favorite_paths")

    /** 收藏的歌曲 path 集合 */
    val favorites: Flow<Set<String>> =
        AppContextHolder.context.favoritesDataStore.data.map { prefs ->
            prefs[KEY_FAVORITES] ?: emptySet()
        }

    /** 切换某首歌的收藏状态 */
    suspend fun toggle(path: String) {
        AppContextHolder.context.favoritesDataStore.edit { prefs ->
            val current = prefs[KEY_FAVORITES] ?: emptySet()
            prefs[KEY_FAVORITES] = if (path in current) current - path else current + path
        }
    }
}
