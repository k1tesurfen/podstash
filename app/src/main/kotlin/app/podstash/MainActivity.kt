package app.podstash

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.util.UnstableApi
import app.podstash.core.data.settings.SettingsRepository
import app.podstash.core.model.ThemeMode
import app.podstash.core.playback.PlaybackConnection
import app.podstash.ui.PodstashApp
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@androidx.annotation.OptIn(UnstableApi::class)
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var connection: PlaybackConnection

    @Inject lateinit var settings: SettingsRepository

    @Inject lateinit var artHues: ArtHueResolver

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        // status/navigation bar icons follow the chosen theme
        lifecycleScope.launch {
            settings.settings.map { it.appearance.theme }.distinctUntilChanged().collect { theme ->
                val style =
                    if (theme ==
                        ThemeMode.LIGHT
                    ) {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    }
                enableEdgeToEdge(style, style)
            }
        }
        lifecycleScope.launch { artHues.resolveMissing() }
        setContent { PodstashApp() }
    }

    override fun onStart() {
        super.onStart()
        connection.connect()
    }
}
