package app.podstash.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.podstash.core.data.settings.SettingsRepository
import app.podstash.core.model.Accent
import app.podstash.core.model.GlobalSettings
import app.podstash.core.model.LibraryLayout
import app.podstash.core.model.QueueLimitAction
import app.podstash.core.model.ThemeMode
import app.podstash.core.model.TrimSilence
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SettingsRepositoryTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun TestScope.repo(
        file: File = File(tmp.root, "settings.preferences_pb"),
        scope: CoroutineScope = backgroundScope,
    ) = SettingsRepository(PreferenceDataStoreFactory.create(scope = scope) { file })

    @Test fun `defaults when nothing is stored`() =
        runTest {
            assertThat(repo().current()).isEqualTo(GlobalSettings())
        }

    @Test fun `updates persist and survive a new instance`() =
        runTest {
            val file = File(tmp.root, "s.preferences_pb")
            // DataStore allows one active instance per file: close the first before reading with a second
            val firstScope = CoroutineScope(coroutineContext + Job())
            repo(file, firstScope).update {
                it.copy(
                    playback = it.playback.copy(speed = 1.3f, trimSilence = TrimSilence.MAX, skipForwardSec = 30),
                    appearance = it.appearance.copy(theme = ThemeMode.EXTRA_DARK, accent = Accent.VIOLET),
                    queueLimitAction = QueueLimitAction.ONLY_TOP,
                    libraryLayout = LibraryLayout.LARGE,
                    keepScreenAwake = true,
                    audiobookPlayback = it.audiobookPlayback.copy(speed = 1.2f, skipBackSec = 30),
                    chartStore = app.podstash.core.model.ChartStore.DE,
                )
            }
            firstScope.cancel()
            firstScope.coroutineContext[Job]!!.join()
            val s = repo(file).current()
            assertThat(s.playback.speed).isEqualTo(1.3f)
            assertThat(s.playback.trimSilence).isEqualTo(TrimSilence.MAX)
            assertThat(s.playback.skipForwardSec).isEqualTo(30)
            assertThat(s.appearance.theme).isEqualTo(ThemeMode.EXTRA_DARK)
            assertThat(s.appearance.accent).isEqualTo(Accent.VIOLET)
            assertThat(s.queueLimitAction).isEqualTo(QueueLimitAction.ONLY_TOP)
            assertThat(s.libraryLayout).isEqualTo(LibraryLayout.LARGE)
            assertThat(s.keepScreenAwake).isTrue()
            assertThat(s.chartStore).isEqualTo(app.podstash.core.model.ChartStore.DE)
            assertThat(s.autoplay).isTrue()
            assertThat(s.audiobookPlayback.speed).isEqualTo(1.2f)
            assertThat(s.audiobookPlayback.skipBackSec).isEqualTo(30)
            assertThat(s.audiobookPlayback.trimSilence).isEqualTo(TrimSilence.OFF)
            // the podcast defaults are separate
            assertThat(s.playback.skipBackSec).isEqualTo(15)
        }
}
