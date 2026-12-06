package app.podstash.core.data.repository

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Where downloaded episodes live: app-private storage, `files/episodes/<episodeId>.<ext>`. */
@Singleton
class EpisodeFiles
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) {
        val dir: File get() = File(context.filesDir, "episodes").apply { mkdirs() }

        fun fileFor(
            episodeId: String,
            extension: String,
        ): File = File(dir, "$episodeId.${extension.ifBlank { "mp3" }}")

        fun partFileFor(episodeId: String): File = File(dir, "$episodeId.part")

        fun delete(path: String?) {
            if (path.isNullOrBlank()) return
            val f = File(path)
            // only ever delete inside our own directory
            if (f.canonicalPath.startsWith(dir.canonicalPath)) f.delete()
        }

        fun freeBytes(): Long = dir.usableSpace
    }
