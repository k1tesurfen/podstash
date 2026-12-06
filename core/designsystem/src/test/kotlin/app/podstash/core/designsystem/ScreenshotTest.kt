package app.podstash.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.podstash.core.designsystem.theme.PodstashTheme
import app.podstash.core.model.Accent
import app.podstash.core.model.ThemeMode
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Base for Roborazzi screenshot tests: renders [content] on a 412 dp wide canvas (the prototype's phone width)
 * at 2× density inside [PodstashTheme], and stores the image under `src/test/screenshots`.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w412dp-h892dp-xhdpi")
abstract class ScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    protected fun snapshot(
        name: String,
        theme: ThemeMode,
        accent: Accent = Accent.SKY,
        content: @Composable () -> Unit,
    ) {
        compose.setContent {
            PodstashTheme(theme, accent) {
                Box(Modifier.width(412.dp).background(PodstashTheme.colors.bg)) {
                    Column { content() }
                }
            }
        }
        // let enter animations settle; an occasional blank first frame was seen otherwise
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage(
            filePath = "src/test/screenshots/${name}_${theme.name.lowercase()}.png",
            // Tolerates sub-pixel anti-aliasing differences between macOS and the Linux CI runner.
            roborazziOptions = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.005f)),
        )
    }
}
