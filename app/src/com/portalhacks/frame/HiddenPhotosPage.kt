package com.portalhacks.frame

import android.content.Context
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * The phone page for the hidden Dropbox photos, served by [LocalDropServer]:
 *
 * - `GET /hidden`: the list, with a thumbnail, the date, the Dropbox path, "Open in Dropbox"
 *   and "Show again" for each photo.
 * - `GET /hidden/thumb?id=…`: the JPEG of one hidden photo.
 * - `POST /hidden/restore`: body `id=…`. Removes the photo from the hidden list.
 * - `GET /hidden.csv`: the list as a CSV file.
 *
 * Frame does not delete files: the Dropbox login is read-only. The user deletes them in
 * Dropbox with the "Open in Dropbox" link.
 */
internal object HiddenPhotosPage {
    const val MAX_FORM_BYTES = 1024
    private const val HTML = "text/html; charset=utf-8"

    /** An HTTP response for [LocalDropServer.respond]. */
    class Response(val status: Int, val type: String, val body: ByteArray, val extra: String = "")

    private val ROUTES = setOf("GET /hidden", "GET /hidden.csv", "GET /hidden/thumb", "POST /hidden/restore")

    fun handles(route: String): Boolean = route in ROUTES

    fun page(
        ctx: Context,
        token: String,
    ): Response {
        val photos = DropboxHidden.all(ctx)
        val k = HiddenPhotosFormat.enc(token)
        val rows = photos.joinToString("\n") { row(it, k) }
        val body =
            if (photos.isEmpty()) {
                "<p>No hidden photos.</p>"
            } else {
                "<p>${photos.size} hidden. Delete them in Dropbox, or show them again on the frame.</p>" +
                    "<p><a class=\"btn\" href=\"/hidden.csv?k=$k\">Download list (CSV)</a></p>" +
                    "<ul>$rows</ul>"
            }
        return Response(200, HTML, wrap(body).toByteArray(Charsets.UTF_8))
    }

    private fun row(
        h: HiddenPhoto,
        k: String,
    ): String {
        val id = HiddenPhotosFormat.enc(h.id)
        val link = esc(HiddenPhotosFormat.dropboxLink(h.path))
        val open =
            if (h.path.isEmpty()) "" else "<a class=\"btn\" href=\"$link\" target=\"_blank\">Open in Dropbox</a>"
        return """
            <li>
              <img src="/hidden/thumb?id=$id&amp;k=$k" loading="lazy" alt="">
              <div class="meta">
                <div class="date">${esc(HiddenPhotosFormat.takenText(h.timeMs).ifEmpty { "No date" })}</div>
                <div class="path">${esc(h.path.ifEmpty { "(path unknown)" })}</div>
                <div class="actions">
                  $open
                  <form method="post" action="/hidden/restore?k=$k">
                    <input type="hidden" name="id" value="${esc(h.id)}">
                    <button class="btn ghost" type="submit">Show again</button>
                  </form>
                </div>
              </div>
            </li>
            """.trimIndent()
    }

    fun csv(ctx: Context): Response {
        val disposition = "Content-Disposition: attachment; filename=\"frame-hidden-photos.csv\"\r\n"
        val text = HiddenPhotosFormat.csvText(DropboxHidden.all(ctx))
        return Response(200, "text/csv; charset=utf-8", text.toByteArray(), disposition)
    }

    /** The JPEG of a hidden photo. Only hidden photos: this route does not show other files. */
    fun thumb(
        ctx: Context,
        id: String?,
    ): Response {
        if (id == null || id !in DropboxHidden.ids(ctx) || !DropboxCache.ensure(ctx, id)) {
            return Response(404, "text/plain; charset=utf-8", "not found".toByteArray())
        }
        val bytes = ImageLoader.cacheFile(ctx, id).readBytes()
        return Response(200, "image/jpeg", bytes, "Cache-Control: private, max-age=86400\r\n")
    }

    fun restore(
        ctx: Context,
        token: String,
        form: ByteArray,
    ): Response {
        field(String(form, Charsets.UTF_8), "id")?.let { DropboxHidden.unhide(ctx, it) }
        return page(ctx, token)
    }

    private fun field(
        form: String,
        name: String,
    ): String? {
        for (kv in form.split("&")) {
            val eq = kv.indexOf('=')
            if (eq > 0 && kv.substring(0, eq) == name) return URLDecoder.decode(kv.substring(eq + 1), "UTF-8")
        }
        return null
    }

    private fun esc(s: String): String {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    }

    private fun wrap(body: String): String =
        """
        <!doctype html><html lang="en"><head><meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <title>Hidden photos · Frame</title>
        <style>
          :root { color-scheme: dark; }
          body { margin:0 auto; padding:24px; max-width:640px; line-height:1.4;
            font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,sans-serif;
            background:#0d0f12; color:#f3f4f6; font-size:16px; }
          h1 { font-size:24px; }
          ul { list-style:none; padding:0; margin:0; }
          li { display:flex; gap:14px; padding:14px 0; border-top:1px solid #23262d; }
          img { width:120px; height:90px; object-fit:cover; border-radius:10px; background:#1a1d22; flex:none; }
          .meta { min-width:0; }
          .date { font-weight:600; }
          .path { color:#9ca3af; font-size:14px; word-break:break-all; margin:2px 0 8px; }
          .actions { display:flex; gap:8px; flex-wrap:wrap; }
          .actions form { margin:0; }
          .btn { display:inline-block; background:#0467df; color:#fff; border:0; border-radius:10px;
            padding:9px 14px; font-size:15px; text-decoration:none; }
          .ghost { background:#23262d; }
        </style></head><body>
        <h1>Hidden photos</h1>
        $body
        </body></html>
        """.trimIndent()
}

/** The text forms of a hidden photo: the Dropbox link, the date and the CSV file. */
internal object HiddenPhotosFormat {
    /** A link that opens the file in Dropbox (the website, or the app on a phone). */
    fun dropboxLink(path: String): String {
        val folder = path.substringBeforeLast('/', "")
        val name = path.substringAfterLast('/')
        val parts = folder.split('/').filter { it.isNotEmpty() }.joinToString("") { "/" + enc(it) }
        return "https://www.dropbox.com/home$parts?preview=${enc(name)}"
    }

    /** The CSV text: a header line and one line per photo. */
    fun csvText(photos: List<HiddenPhoto>): String {
        val sb = StringBuilder("path,taken,hidden_at,dropbox_link\n")
        val hiddenFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        for (h in photos) {
            val link = if (h.path.isEmpty()) "" else dropboxLink(h.path)
            val cells = listOf(h.path, takenText(h.timeMs), hiddenFmt.format(Date(h.hiddenAt)), link)
            sb.append(cells.joinToString(",") { csvCell(it) }).append('\n')
        }
        return sb.toString()
    }

    /** The capture time (a UTC wall clock, see [Slide.timeMs]) as "yyyy-MM-dd HH:mm", or "". */
    fun takenText(timeMs: Long): String {
        if (timeMs == Slide.NO_DATE) return ""
        val f = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        f.timeZone = TimeZone.getTimeZone("UTC")
        return f.format(Date(timeMs))
    }

    private fun csvCell(s: String): String {
        val special = s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (special) "\"" + s.replace("\"", "\"\"") + "\"" else s
    }

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
}
