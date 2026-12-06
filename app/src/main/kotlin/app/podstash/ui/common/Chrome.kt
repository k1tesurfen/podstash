package app.podstash.ui.common

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

/** Space the floating mini player + bottom navigation take at the bottom of tab screens. */
val LocalChromePadding = staticCompositionLocalOf { PaddingValues(bottom = 64.dp + 68.dp + 24.dp) }
