package com.portalhacks.frame

import org.junit.Assert.assertEquals
import org.junit.Test

class HiddenPhotosPageTest {
    @Test
    fun dropboxLinkEncodesSpacesAndNonAsciiCharacters() {
        assertEquals(
            "https://www.dropbox.com/home/Camera%20Uploads/S%C3%A3o%20Paulo?preview=2024-07-12%2014.33.21.jpg",
            HiddenPhotosFormat.dropboxLink("/Camera Uploads/São Paulo/2024-07-12 14.33.21.jpg"),
        )
        assertEquals("https://www.dropbox.com/home?preview=a.jpg", HiddenPhotosFormat.dropboxLink("/a.jpg"))
    }

    @Test
    fun csvHasAHeaderAndOneQuotedLinePerPhoto() {
        val photos =
            listOf(
                HiddenPhoto("dropbox:id:1", "/P/a, b.jpg", Slide.NO_DATE, 0L),
                HiddenPhoto("dropbox:id:2", "", Slide.NO_DATE, 0L),
            )

        val lines = HiddenPhotosFormat.csvText(photos).trimEnd().lines()

        assertEquals(3, lines.size)
        assertEquals("path,taken,hidden_at,dropbox_link", lines[0])
        assertEquals(true, lines[1].startsWith("\"/P/a, b.jpg\",,"))
        assertEquals(true, lines[1].endsWith(",https://www.dropbox.com/home/P?preview=a%2C%20b.jpg"))
        assertEquals(true, lines[2].startsWith(",,") && lines[2].endsWith(","))
    }
}
