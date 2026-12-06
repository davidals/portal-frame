package com.portalhacks.frame

import android.content.Context
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * The place of each Dropbox photo, as "City, Country", for the caption.
 *
 * Dropbox has the GPS location of a photo in `media_info`, but `list_folder` does not
 * return it. So [ensure] asks `files/get_metadata` one time per photo, when Frame downloads
 * the photo, and finds the city offline with [PlaceNames]. Only Dropbox sees the request.
 *
 * The results go in `filesDir/dropbox/places.tsv`: slide ID and label, with an empty label
 * for a photo with no location. Frame asks for each photo only one time.
 */
internal object DropboxPlaces {
    private const val TAG = "PortalFrame"
    private const val ASSET = "cities.tsv.gzip"

    private val labels = HashMap<String, String>()
    private var loaded = false
    private var cities: PlaceNames? = null

    /** The place of the photo [id], or null when it has none or Frame has not asked yet. */
    @Synchronized
    fun label(
        ctx: Context,
        id: String,
    ): String? {
        load(ctx)
        return labels[id]?.ifEmpty { null }
    }

    /** Load the saved places, so that [label] on the main thread is a map lookup. */
    @Synchronized
    fun preload(ctx: Context) = load(ctx)

    /** Find the place of the photo [id] if Frame does not know it yet. Call it on a background thread. */
    fun ensure(
        ctx: Context,
        id: String,
    ) {
        synchronized(this) {
            load(ctx)
            if (id in labels) return
        }
        val label =
            try {
                lookup(ctx, id)
            } catch (e: IOException) {
                Log.w(TAG, "dropbox: no place for $id", e)
                return // try again next time
            }
        synchronized(this) {
            labels[id] = label
            append(ctx, id, label)
        }
    }

    private fun lookup(
        ctx: Context,
        id: String,
    ): String {
        val args = JSONObject().put("path", id.removePrefix(DropboxSource.SCHEME)).put("include_media_info", true)
        val meta =
            try {
                DropboxApi.rpc(DropboxAuth.accessToken(ctx), "files/get_metadata", args)
            } catch (e: DropboxApi.HttpError) {
                if (e.code == HTTP_CONFLICT) return "" // the file is gone
                throw e
            }
        val loc =
            meta.optJSONObject("media_info")?.optJSONObject("metadata")?.optJSONObject("location")
                ?: return ""
        val city = cities(ctx).nearest(loc.optDouble("latitude"), loc.optDouble("longitude")) ?: return ""
        return PlaceNames.label(city)
    }

    @Synchronized
    private fun cities(ctx: Context): PlaceNames {
        cities?.let { return it }
        val list = ctx.assets.open(ASSET).use { PlaceNames.read(it) }
        cities = list
        return list
    }

    private fun file(ctx: Context): File = File(DropboxLibrary.root(ctx).apply { mkdirs() }, "places.tsv")

    private fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val f = file(ctx)
        if (!f.exists()) return
        f.forEachLine { line ->
            val tab = line.indexOf('\t')
            if (tab > 0) labels[line.substring(0, tab)] = line.substring(tab + 1)
        }
    }

    private fun append(
        ctx: Context,
        id: String,
        label: String,
    ) {
        try {
            file(ctx).appendText("$id\t$label\n")
        } catch (e: IOException) {
            Log.w(TAG, "dropbox: could not save a place", e)
        }
    }

    private const val HTTP_CONFLICT = 409
}
