package app.podstash.core.data.repository

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Where audiobooks live: app-private storage, `files/audiobooks/<bookId>/`, copied there when a book is added
 * (design/AUDIOBOOKS.md). Separate from downloaded episodes, so "Delete all downloads" and the orphan cleanup
 * never touch books; a book's folder is deleted only when the book is removed.
 */
@Singleton
class AudiobookFiles(
    val root: File,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : this(File(context.filesDir, "audiobooks"))

    fun bookDir(bookId: String): File = File(root, bookId)

    fun deleteBook(bookId: String) {
        val dir = bookDir(bookId)
        // only ever delete inside our own directory
        if (bookId.isNotBlank() && dir.canonicalPath.startsWith(root.canonicalPath + File.separator)) dir.deleteRecursively()
    }
}
