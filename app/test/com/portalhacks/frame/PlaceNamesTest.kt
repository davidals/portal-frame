package com.portalhacks.frame

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.zip.GZIPOutputStream

class PlaceNamesTest {
    private fun list(vararg lines: String): PlaceNames {
        val bytes = ByteArrayOutputStream()
        GZIPOutputStream(bytes).use { it.write(lines.joinToString("") { "$it\n" }.toByteArray()) }
        return PlaceNames.read(ByteArrayInputStream(bytes.toByteArray()))
    }

    @Test
    fun nearestCityWithin50Km() {
        val cities = list("Lindos\tGR\t36.092\t28.088", "Rhodes\tGR\t36.436\t28.222", "bad line")

        assertEquals(PlaceNames.City("Rhodes", "GR"), cities.nearest(36.45, 28.22))
        assertEquals(PlaceNames.City("Lindos", "GR"), cities.nearest(36.10, 28.05))
        assertNull(cities.nearest(35.0, 25.0)) // about 300 km away
    }

    @Test
    fun searchCrossesTheDateLine() {
        val cities = list("East\tFJ\t-17.0\t179.9", "West\tFJ\t-17.0\t-179.9")

        assertEquals(PlaceNames.City("West", "FJ"), cities.nearest(-17.0, -179.95))
        assertEquals(PlaceNames.City("East", "FJ"), cities.nearest(-17.0, 179.95))
    }

    @Test
    fun labelUsesTheCountryNameAndSkipsADuplicate() {
        assertEquals("Rhodes, Greece", PlaceNames.label(PlaceNames.City("Rhodes", "GR"), Locale.ENGLISH))
        assertEquals("São Paulo, Brazil", PlaceNames.label(PlaceNames.City("São Paulo", "BR"), Locale.ENGLISH))
        assertEquals("Singapore", PlaceNames.label(PlaceNames.City("Singapore", "SG"), Locale.ENGLISH))
    }

    @Test
    fun bundledListFindsKnownPlaces() {
        val cities = File("assets/cities.tsv.gzip").inputStream().use { PlaceNames.read(it) }

        assertEquals("Rhodes", cities.nearest(36.443, 28.227)?.name) // the old town
        assertEquals("Stockholm", cities.nearest(59.325, 18.071)?.name) // Gamla stan
        assertEquals("BR", cities.nearest(-23.56, -46.66)?.country) // São Paulo, Avenida Paulista
        assertNull(cities.nearest(0.0, -30.0)) // the Atlantic Ocean
    }
}
