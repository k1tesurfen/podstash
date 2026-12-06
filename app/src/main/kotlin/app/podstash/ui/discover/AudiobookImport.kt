package app.podstash.ui.discover

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import app.podstash.core.data.audiobook.AudiobookImportProgress
import app.podstash.core.data.audiobook.AudiobookImportSummary
import app.podstash.core.data.audiobook.AudiobookImporter
import app.podstash.core.data.audiobook.DocumentSourceFolder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Discover → Add audiobook (design/AUDIOBOOKS.md). Runs app-wide, so copying a big book keeps going when you leave
 * Discover; the progress row and the result toast pick it up wherever you are.
 */
@Singleton
class AudiobookImportRunner
    @Inject
    constructor(
        private val importer: AudiobookImporter,
        private val artHues: app.podstash.ArtHueResolver,
    ) {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

        /** "Adding Twig im Dunkelwald · 40 %" while running, else null. */
        private val _progress = MutableStateFlow<String?>(null)
        val progress: StateFlow<String?> = _progress

        private val _results = MutableSharedFlow<String>(extraBufferCapacity = 4)
        val results: SharedFlow<String> = _results

        @Suppress("TooGenericExceptionCaught") // a broken file must end in a toast, never in a crash
        fun start(
            resolver: ContentResolver,
            treeUri: Uri,
        ) {
            if (_progress.value != null) return
            _progress.value = "Looking for audiobooks…"
            scope.launch {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                // keep read access for the whole copy, even if the picker's grant ends with the activity
                runCatching { resolver.takePersistableUriPermission(treeUri, flags) }
                try {
                    val summary = importer.import(DocumentSourceFolder.root(resolver, treeUri)) { _progress.value = progressText(it) }
                    _results.tryEmit(resultText(summary))
                    // tints the book page and player from the new cover
                    if (summary.added.isNotEmpty()) artHues.resolveMissing()
                } catch (e: SecurityException) {
                    _results.tryEmit("Couldn't read the folder: ${e.message}")
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _results.tryEmit("Couldn't add audiobook: ${e.message ?: e.javaClass.simpleName}")
                } finally {
                    runCatching { resolver.releasePersistableUriPermission(treeUri, flags) }
                    _progress.value = null
                }
            }
        }

        companion object {
            fun progressText(p: AudiobookImportProgress): String =
                buildString {
                    append("Adding ")
                    if (p.bookCount > 1) append("${p.bookIndex} of ${p.bookCount} · ")
                    append(p.title)
                    append(" · ${p.percent} %")
                }

            fun resultText(s: AudiobookImportSummary): String =
                when {
                    s.nothingFound -> {
                        "No audiobooks found in this folder"
                    }

                    s.added.size == 1 && s.alreadyAdded.isEmpty() && s.failed.isEmpty() -> {
                        "Added ${s.added.single()}"
                    }

                    s.added.isEmpty() && s.failed.isEmpty() && s.alreadyAdded.size == 1 -> {
                        "Already added: ${s.alreadyAdded.single()}"
                    }

                    s.added.isEmpty() && s.alreadyAdded.isEmpty() && s.failed.size == 1 -> {
                        "Couldn't add ${s.failed.single().first}: ${s.failed.single().second}"
                    }

                    else -> {
                        buildString {
                            append("Added ${s.added.size} ${if (s.added.size == 1) "audiobook" else "audiobooks"}")
                            if (s.alreadyAdded.isNotEmpty()) append(" · ${s.alreadyAdded.size} already added")
                            if (s.failed.isNotEmpty()) append(" · ${s.failed.size} failed")
                        }
                    }
                }
        }
    }

@HiltViewModel
class AudiobookImportViewModel
    @Inject
    constructor(
        private val runner: AudiobookImportRunner,
    ) : ViewModel() {
        val progress: StateFlow<String?> = runner.progress

        fun start(
            resolver: ContentResolver,
            treeUri: Uri,
        ) = runner.start(resolver, treeUri)
    }
