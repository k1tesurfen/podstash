package app.podstash.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.podstash.core.model.Appearance
import app.podstash.core.model.GlobalSettings
import app.podstash.core.model.PlaybackDefaults
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Global settings in Preferences DataStore (ARCHITECTURE.md §3). Missing keys fall back to [GlobalSettings] defaults. */
@Singleton
class SettingsRepository
    @Inject
    constructor(
        private val store: DataStore<Preferences>,
    ) {
        val settings: Flow<GlobalSettings> = store.data.map { it.toSettings() }.distinctUntilChanged()

        suspend fun current(): GlobalSettings = settings.first()

        suspend fun update(transform: (GlobalSettings) -> GlobalSettings) {
            store.edit { prefs ->
                val next = transform(prefs.toSettings())
                prefs.write(next)
            }
        }

        /** Episode loaded in the player when the app was last running (restored paused on next start). */
        suspend fun lastEpisodeId(): String? = store.data.first()[LAST_EPISODE]

        suspend fun setLastEpisodeId(id: String?) {
            store.edit { if (id == null) it.remove(LAST_EPISODE) else it[LAST_EPISODE] = id }
        }

        private object K {
            val speed = floatPreferencesKey("playback.speed")
            val trim = stringPreferencesKey("playback.trimSilence")
            val boost = booleanPreferencesKey("playback.volumeBoost")
            val skipBack = intPreferencesKey("playback.skipBackSec")
            val skipFwd = intPreferencesKey("playback.skipForwardSec")
            val autoDownload = booleanPreferencesKey("playback.autoDownload")
            val bookSpeed = floatPreferencesKey("audiobook.speed")
            val bookTrim = stringPreferencesKey("audiobook.trimSilence")
            val bookBoost = booleanPreferencesKey("audiobook.volumeBoost")
            val bookSkipBack = intPreferencesKey("audiobook.skipBackSec")
            val bookSkipFwd = intPreferencesKey("audiobook.skipForwardSec")
            val rewind = booleanPreferencesKey("general.rewindOnResume")
            val autoplay = booleanPreferencesKey("general.autoplay")
            val adjusted = booleanPreferencesKey("general.adjustedRemaining")
            val keepAwake = booleanPreferencesKey("general.keepScreenAwake")
            val autoOpen = booleanPreferencesKey("general.autoOpenPlayer")
            val sleepRestart = booleanPreferencesKey("general.sleepAutoRestart")
            val sleepShake = booleanPreferencesKey("general.sleepShake")
            val finishThreshold = intPreferencesKey("general.finishThresholdSec")
            val stream = booleanPreferencesKey("storage.stream")
            val warnMobile = booleanPreferencesKey("storage.warnMobile")
            val dlUnmetered = booleanPreferencesKey("autodl.onlyUnmetered")
            val dlStorage = booleanPreferencesKey("autodl.onlyEnoughStorage")
            val queueLimit = intPreferencesKey("queue.limit")
            val limitAction = stringPreferencesKey("queue.limitAction")
            val sort = stringPreferencesKey("library.sort")
            val layout = stringPreferencesKey("library.layout")
            val badges = booleanPreferencesKey("library.badges")
            val chartStore = stringPreferencesKey("discover.chartStore")
            val theme = stringPreferencesKey("appearance.theme")
            val accent = stringPreferencesKey("appearance.accent")
            val refresh = intPreferencesKey("refresh.intervalMinutes")
        }

        @Suppress("CyclomaticComplexMethod") // a flat list of `stored ?: default` mappings
        private fun Preferences.toSettings(): GlobalSettings {
            val d = GlobalSettings()
            val p = d.playback
            val b = d.audiobookPlayback
            return GlobalSettings(
                playback =
                    PlaybackDefaults(
                        speed = this[K.speed] ?: p.speed,
                        trimSilence = enumOr(this[K.trim], p.trimSilence),
                        volumeBoost = this[K.boost] ?: p.volumeBoost,
                        skipBackSec = this[K.skipBack] ?: p.skipBackSec,
                        skipForwardSec = this[K.skipFwd] ?: p.skipForwardSec,
                        autoDownload = this[K.autoDownload] ?: p.autoDownload,
                    ),
                audiobookPlayback =
                    b.copy(
                        speed = this[K.bookSpeed] ?: b.speed,
                        trimSilence = enumOr(this[K.bookTrim], b.trimSilence),
                        volumeBoost = this[K.bookBoost] ?: b.volumeBoost,
                        skipBackSec = this[K.bookSkipBack] ?: b.skipBackSec,
                        skipForwardSec = this[K.bookSkipFwd] ?: b.skipForwardSec,
                    ),
                rewindOnResume = this[K.rewind] ?: d.rewindOnResume,
                autoplay = this[K.autoplay] ?: d.autoplay,
                adjustedRemaining = this[K.adjusted] ?: d.adjustedRemaining,
                keepScreenAwake = this[K.keepAwake] ?: d.keepScreenAwake,
                autoOpenPlayer = this[K.autoOpen] ?: d.autoOpenPlayer,
                sleepAutoRestart = this[K.sleepRestart] ?: d.sleepAutoRestart,
                sleepShakeToRestart = this[K.sleepShake] ?: d.sleepShakeToRestart,
                finishThresholdSec = this[K.finishThreshold] ?: d.finishThresholdSec,
                streamIfNotDownloaded = this[K.stream] ?: d.streamIfNotDownloaded,
                warnStreamingOnMobile = this[K.warnMobile] ?: d.warnStreamingOnMobile,
                autoDownloadOnlyUnmetered = this[K.dlUnmetered] ?: d.autoDownloadOnlyUnmetered,
                autoDownloadOnlyEnoughStorage = this[K.dlStorage] ?: d.autoDownloadOnlyEnoughStorage,
                queueLimit = this[K.queueLimit] ?: d.queueLimit,
                queueLimitAction = enumOr(this[K.limitAction], d.queueLimitAction),
                librarySort = enumOr(this[K.sort], d.librarySort),
                libraryLayout = enumOr(this[K.layout], d.libraryLayout),
                showUnplayedBadges = this[K.badges] ?: d.showUnplayedBadges,
                chartStore = enumOr(this[K.chartStore], d.chartStore),
                appearance = Appearance(enumOr(this[K.theme], d.appearance.theme), enumOr(this[K.accent], d.appearance.accent)),
                refreshIntervalMinutes = this[K.refresh] ?: d.refreshIntervalMinutes,
            )
        }

        private fun MutablePreferences.write(s: GlobalSettings) {
            this[K.speed] = s.playback.speed
            this[K.trim] = s.playback.trimSilence.name
            this[K.boost] = s.playback.volumeBoost
            this[K.skipBack] = s.playback.skipBackSec
            this[K.skipFwd] = s.playback.skipForwardSec
            this[K.autoDownload] = s.playback.autoDownload
            this[K.bookSpeed] = s.audiobookPlayback.speed
            this[K.bookTrim] = s.audiobookPlayback.trimSilence.name
            this[K.bookBoost] = s.audiobookPlayback.volumeBoost
            this[K.bookSkipBack] = s.audiobookPlayback.skipBackSec
            this[K.bookSkipFwd] = s.audiobookPlayback.skipForwardSec
            this[K.rewind] = s.rewindOnResume
            this[K.autoplay] = s.autoplay
            this[K.adjusted] = s.adjustedRemaining
            this[K.keepAwake] = s.keepScreenAwake
            this[K.autoOpen] = s.autoOpenPlayer
            this[K.sleepRestart] = s.sleepAutoRestart
            this[K.sleepShake] = s.sleepShakeToRestart
            this[K.finishThreshold] = s.finishThresholdSec
            this[K.stream] = s.streamIfNotDownloaded
            this[K.warnMobile] = s.warnStreamingOnMobile
            this[K.dlUnmetered] = s.autoDownloadOnlyUnmetered
            this[K.dlStorage] = s.autoDownloadOnlyEnoughStorage
            this[K.queueLimit] = s.queueLimit
            this[K.limitAction] = s.queueLimitAction.name
            this[K.sort] = s.librarySort.name
            this[K.layout] = s.libraryLayout.name
            this[K.badges] = s.showUnplayedBadges
            this[K.chartStore] = s.chartStore.name
            this[K.theme] = s.appearance.theme.name
            this[K.accent] = s.appearance.accent.name
            this[K.refresh] = s.refreshIntervalMinutes
        }
    }

private val LAST_EPISODE = stringPreferencesKey("playback.lastEpisodeId")

private inline fun <reified E : Enum<E>> enumOr(
    raw: String?,
    default: E,
): E = raw?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default
