package com.portalhacks.frame

import android.content.Context
import android.util.Log
import java.io.File
import java.io.IOException

/** One hidden photo: its slide ID, Dropbox path, capture time and the time it was hidden. */
internal data class HiddenPhoto(val id: String, val path: String, val timeMs: Long, val hiddenAt: Long)

/**
 * The Dropbox photos that the user hid with the trash icon on the screensaver. Frame never
 * shows them again. Frame does not delete them: the Dropbox login is read-only. The user
 * reviews the list on the phone page `/hidden` ([HiddenPhotosPage]) and deletes the files in
 * Dropbox.
 *
 * The list is the file `filesDir/dropbox/hidden.tsv`, with one line per photo:
 * slide ID, path, capture time, hidden time. One list for all Dropbox albums.
 */
internal object DropboxHidden {
    private const val TAG = "PortalFrame"
    private const val FIELDS = 4

    private val hidden = LinkedHashMap<String, HiddenPhoto>()
    private var loaded = false

    @Synchronized
    fun hide(
        ctx: Context,
        photo: HiddenPhoto,
    ) {
        load(ctx)
        hidden[photo.id] = photo
        save(ctx)
    }

    @Synchronized
    fun unhide(
        ctx: Context,
        id: String,
    ) {
        load(ctx)
        if (hidden.remove(id) != null) save(ctx)
    }

    /** The slide IDs of all hidden photos. */
    @Synchronized
    fun ids(ctx: Context): Set<String> {
        load(ctx)
        return HashSet(hidden.keys)
    }

    /** All hidden photos, the last hidden first. */
    @Synchronized
    fun all(ctx: Context): List<HiddenPhoto> {
        load(ctx)
        return hidden.values.sortedByDescending { it.hiddenAt }
    }

    /**
     * Remove photos that are no longer in Dropbox: [exists] is false for them. Then a photo that
     * the user deleted in Dropbox leaves the list after the next sync.
     */
    @Synchronized
    fun prune(
        ctx: Context,
        exists: (String) -> Boolean,
    ) {
        load(ctx)
        if (hidden.keys.removeIf { !exists(it) }) save(ctx)
    }

    private fun file(ctx: Context): File = File(DropboxLibrary.root(ctx).apply { mkdirs() }, "hidden.tsv")

    private fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val f = file(ctx)
        if (!f.exists()) return
        f.forEachLine { line ->
            val p = line.split('\t')
            if (p.size == FIELDS) {
                val time = p[2].toLongOrNull() ?: Slide.NO_DATE
                hidden[p[0]] = HiddenPhoto(p[0], p[1], time, p[3].toLongOrNull() ?: 0L)
            }
        }
    }

    private fun save(ctx: Context) {
        val f = file(ctx)
        val tmp = File(f.parentFile, "hidden.tsv.tmp")
        try {
            tmp.bufferedWriter().use { w ->
                for (h in hidden.values) {
                    w.append(h.id).append('\t').append(h.path).append('\t')
                    w.append(h.timeMs.toString()).append('\t').append(h.hiddenAt.toString()).append('\n')
                }
            }
            tmp.renameTo(f)
        } catch (e: IOException) {
            Log.w(TAG, "dropbox: could not save the hidden list", e)
        }
    }
}
