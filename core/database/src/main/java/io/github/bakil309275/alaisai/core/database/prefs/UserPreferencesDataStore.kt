package io.github.bakil309275.alaisai.core.database.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.alaisaiDataStore by preferencesDataStore(name = "alaisai_prefs")

data class UserPreferences(
    val themeMode: String = "DARK",
    val dynamicColors: Boolean = false,
    val videoOnlyFeed: Boolean = false,
    val mediaCacheLimitBytes: Long = DEFAULT_MEDIA_CACHE_BYTES,
    val mutedByDefault: Boolean = false,
    val ownerAudioAlertsEnabled: Boolean = true,
    val hideOnlineStatus: Boolean = false,
    val language: String = "ar",
    val bookmarkedPostIds: Set<Int> = emptySet(),
    val followedUserIds: Set<Int> = emptySet(),
    val welcomeAddonsDismissed: Boolean = false,
) {
    companion object {
        const val DEFAULT_MEDIA_CACHE_BYTES = 700L * 1024L * 1024L // 700 MB
    }
}

@Singleton
class UserPreferencesDataStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    val preferencesFlow: Flow<UserPreferences> = context.alaisaiDataStore.data.map { prefs ->
        UserPreferences(
            themeMode = prefs[KEY_THEME_MODE] ?: "DARK",
            dynamicColors = prefs[KEY_DYNAMIC_COLORS] ?: false,
            videoOnlyFeed = prefs[KEY_VIDEO_ONLY_FEED] ?: false,
            mediaCacheLimitBytes = prefs[KEY_MEDIA_CACHE_BYTES]
                ?: UserPreferences.DEFAULT_MEDIA_CACHE_BYTES,
            mutedByDefault = prefs[KEY_MUTED_DEFAULT] ?: false,
            ownerAudioAlertsEnabled = prefs[KEY_OWNER_AUDIO_ALERTS] ?: true,
            hideOnlineStatus = prefs[KEY_HIDE_ONLINE] ?: false,
            language = prefs[KEY_LANGUAGE] ?: "ar",
            bookmarkedPostIds = prefs[KEY_BOOKMARKED_POST_IDS]
                ?.mapNotNull { it.toIntOrNull() }
                ?.toSet()
                .orEmpty(),
            followedUserIds = prefs[KEY_FOLLOWED_USER_IDS]
                ?.mapNotNull { it.toIntOrNull() }
                ?.toSet()
                .orEmpty(),
            welcomeAddonsDismissed = prefs[KEY_WELCOME_ADDONS_DISMISSED] ?: false,
        )
    }

    suspend fun setThemeMode(mode: String) {
        context.alaisaiDataStore.edit { it[KEY_THEME_MODE] = mode }
    }

    suspend fun setDynamicColors(enabled: Boolean) {
        context.alaisaiDataStore.edit { it[KEY_DYNAMIC_COLORS] = enabled }
    }

    suspend fun setVideoOnlyFeed(enabled: Boolean) {
        context.alaisaiDataStore.edit { it[KEY_VIDEO_ONLY_FEED] = enabled }
    }

    suspend fun setMutedByDefault(muted: Boolean) {
        context.alaisaiDataStore.edit { it[KEY_MUTED_DEFAULT] = muted }
    }

    suspend fun setOwnerAudioAlerts(enabled: Boolean) {
        context.alaisaiDataStore.edit { it[KEY_OWNER_AUDIO_ALERTS] = enabled }
    }

    suspend fun setHideOnlineStatus(hidden: Boolean) {
        context.alaisaiDataStore.edit { it[KEY_HIDE_ONLINE] = hidden }
    }

    suspend fun setLanguage(lang: String) {
        context.alaisaiDataStore.edit { it[KEY_LANGUAGE] = if (lang == "en") "en" else "ar" }
    }

    suspend fun setWelcomeAddonsDismissed(dismissed: Boolean) {
        context.alaisaiDataStore.edit { it[KEY_WELCOME_ADDONS_DISMISSED] = dismissed }
    }

    suspend fun toggleBookmarkedPost(postId: Int): Boolean {
        var isNowBookmarked = false
        context.alaisaiDataStore.edit { prefs ->
            val key = postId.toString()
            val current = prefs[KEY_BOOKMARKED_POST_IDS].orEmpty()
            if (key in current) {
                prefs[KEY_BOOKMARKED_POST_IDS] = current - key
                isNowBookmarked = false
            } else {
                prefs[KEY_BOOKMARKED_POST_IDS] = current + key
                isNowBookmarked = true
            }
        }
        return isNowBookmarked
    }

    suspend fun setFollowedUser(userId: Int, follow: Boolean) {
        context.alaisaiDataStore.edit { prefs ->
            val key = userId.toString()
            val current = prefs[KEY_FOLLOWED_USER_IDS].orEmpty()
            prefs[KEY_FOLLOWED_USER_IDS] = if (follow) current + key else current - key
        }
    }

    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_DYNAMIC_COLORS = booleanPreferencesKey("dynamic_colors")
        private val KEY_VIDEO_ONLY_FEED = booleanPreferencesKey("video_only_feed")
        private val KEY_MEDIA_CACHE_BYTES = longPreferencesKey("media_cache_bytes")
        private val KEY_MUTED_DEFAULT = booleanPreferencesKey("muted_default")
        private val KEY_OWNER_AUDIO_ALERTS = booleanPreferencesKey("owner_audio_alerts")
        private val KEY_HIDE_ONLINE = booleanPreferencesKey("hide_online_status")
        private val KEY_LANGUAGE = stringPreferencesKey("language")
        private val KEY_BOOKMARKED_POST_IDS = stringSetPreferencesKey("bookmarked_post_ids")
        private val KEY_FOLLOWED_USER_IDS = stringSetPreferencesKey("followed_user_ids")
        private val KEY_WELCOME_ADDONS_DISMISSED = booleanPreferencesKey("welcome_addons_dismissed")
    }
}
