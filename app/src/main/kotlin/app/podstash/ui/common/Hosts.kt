package app.podstash.ui.common

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import app.podstash.core.designsystem.component.Sheet
import app.podstash.core.designsystem.component.SheetStyle

data class SheetSpec(
    val title: String?,
    val style: SheetStyle,
    val content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
)

/** One bottom sheet at a time, drawn above the mini player and navigation (and the full player). */
@Stable
class SheetHostState {
    var current by mutableStateOf<SheetSpec?>(null)
        private set

    fun show(
        title: String?,
        style: SheetStyle = SheetStyle.Plain,
        content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
    ) {
        current = SheetSpec(title, style, content)
    }

    fun dismiss() {
        current = null
    }
}

val LocalSheetHost = staticCompositionLocalOf<SheetHostState> { error("No SheetHostState provided") }

/** Shows a short message (the prototype's toast). */
val LocalToaster = staticCompositionLocalOf<(String) -> Unit> { {} }

@Composable
fun BoxScope.SheetHostView(state: SheetHostState) {
    // keep the last sheet's content while it animates out
    var last by remember { mutableStateOf<SheetSpec?>(null) }
    state.current?.let { last = it }
    val spec = last ?: return
    Sheet(visible = state.current != null, onDismiss = state::dismiss, style = spec.style, title = spec.title) {
        spec.content(this, state::dismiss)
    }
}
