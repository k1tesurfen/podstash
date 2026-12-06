package app.podstash.ui.discover

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.podstash.core.data.sync.FeedSync
import app.podstash.core.feed.FeedClient
import app.podstash.core.feed.FeedParseException
import app.podstash.core.feed.Opml
import app.podstash.core.feed.OpmlEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

/** OPML import (file or URL) and export, shared by Discover and Settings → OPML. */
@HiltViewModel
class OpmlViewModel
    @Inject
    constructor(
        private val sync: FeedSync,
        private val client: FeedClient,
    ) : ViewModel() {
        /** "Importing 3 of 24…" while running, else null. */
        private val _progress = MutableStateFlow<String?>(null)
        val progress: StateFlow<String?> = _progress

        fun importFile(
            resolver: ContentResolver,
            uri: Uri,
            onResult: (String) -> Unit,
        ) = viewModelScope.launch {
            val entries =
                try {
                    withContext(Dispatchers.IO) { resolver.openInputStream(uri)?.use { Opml.parseDocument(it) } }
                        ?: app.podstash.core.feed.OpmlDocument(emptyList())
                } catch (e: FeedParseException) {
                    onResult(e.message ?: "Not an OPML file")
                    return@launch
                } catch (e: IOException) {
                    onResult(e.message ?: "Could not read the file")
                    return@launch
                }
            import(entries, onResult)
        }

        fun importUrl(
            url: String,
            onResult: (String) -> Unit,
        ) = viewModelScope.launch {
            val entries =
                try {
                    client.fetchOpmlDocument(url.trim())
                } catch (e: FeedParseException) {
                    onResult(e.message ?: "Not an OPML file")
                    return@launch
                } catch (e: IOException) {
                    onResult(e.message ?: "Could not download the file")
                    return@launch
                } catch (_: IllegalArgumentException) {
                    onResult("Invalid URL")
                    return@launch
                }
            import(entries, onResult)
        }

        private suspend fun import(
            doc: app.podstash.core.feed.OpmlDocument,
            onResult: (String) -> Unit,
        ) {
            val entries = doc.entries
            doc.stats?.let { sync.importStats(it) }
            if (entries.isEmpty() && doc.stats != null) {
                onResult("Stats imported")
                return
            }
            if (entries.isEmpty()) {
                onResult("No podcasts found in this file")
                return
            }
            _progress.value = "Importing 0 of ${entries.size}…"
            val summary = sync.importOpml(entries) { done, total -> _progress.value = "Importing $done of $total…" }
            _progress.value = null
            onResult(
                buildString {
                    append("Imported ${summary.subscribed}")
                    if (summary.alreadySubscribed > 0) append(" · ${summary.alreadySubscribed} already followed")
                    if (summary.failed.isNotEmpty()) append(" · ${summary.failed.size} failed")
                    if (doc.stats != null) append(" · stats imported")
                },
            )
        }

        fun export(
            resolver: ContentResolver,
            uri: Uri,
            onResult: (String) -> Unit,
        ) = viewModelScope.launch {
            runCatching {
                val xml = sync.exportOpml()
                withContext(Dispatchers.IO) { resolver.openOutputStream(uri)?.use { it.write(xml.toByteArray()) } }
            }.onSuccess { onResult("Podcasts exported") }.onFailure { onResult("Export failed: ${it.message}") }
        }
    }
