package com.portalhacks.frame

import java.io.InputStream
import java.util.Locale
import java.util.zip.GZIPInputStream
import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * An offline list of cities, for "City, Country" captions. Frame sends no coordinates out:
 * the list is the asset `cities.tsv.gzip` (GeoNames cities15000, CC BY 4.0, made by
 * `tools/gen_cities.py`). One line per city: name, country code, latitude, longitude.
 *
 * [nearest] finds the nearest city within [MAX_KM]. A grid of 1° cells keeps each search to
 * a few hundred cities.
 */
internal class PlaceNames private constructor(
    private val names: Array<String>,
    private val countries: Array<String>,
    private val lats: DoubleArray,
    private val lons: DoubleArray,
) {
    private val grid = HashMap<Int, MutableList<Int>>()

    init {
        for (i in names.indices) {
            val key = cell(floor(lats[i]).toInt(), floor(lons[i]).toInt())
            grid.getOrPut(key) { ArrayList() }.add(i)
        }
    }

    /** A city and its country code. */
    data class City(val name: String, val country: String)

    /** The nearest city to the point, or null when no city is within [MAX_KM]. */
    fun nearest(
        lat: Double,
        lon: Double,
    ): City? {
        val row = floor(lat).toInt()
        val col = floor(lon).toInt()
        val kmPerLonDegree = KM_PER_DEGREE * max(cos(Math.toRadians(lat)), MIN_COS)
        val cols = min(ceil(MAX_KM / kmPerLonDegree).toInt(), HALF_CIRCLE)
        var best = -1
        var bestKm = MAX_KM
        for (i in around(row, col, cols)) {
            val km = distanceKm(lat, lon, lats[i], lons[i])
            if (km <= bestKm) {
                best = i
                bestKm = km
            }
        }
        return if (best < 0) null else City(names[best], countries[best])
    }

    /** The cities in the cells [row] ± 1 and [col] ± [cols]. */
    private fun around(
        row: Int,
        col: Int,
        cols: Int,
    ): Sequence<Int> =
        sequence {
            for (r in row - 1..row + 1) {
                for (c in col - cols..col + cols) yieldAll(grid[cell(r, wrap(c))].orEmpty())
            }
        }

    companion object {
        const val MAX_KM = 50.0
        private const val KM_PER_DEGREE = 111.2
        private const val EARTH_KM = 6371.0
        private const val MIN_COS = 0.01
        private const val HALF_CIRCLE = 180
        private const val FIELDS = 4

        /** Read the list from a gzip stream, the format of `cities.tsv.gzip`. */
        fun read(gz: InputStream): PlaceNames {
            val names = ArrayList<String>()
            val countries = ArrayList<String>()
            val lats = ArrayList<Double>()
            val lons = ArrayList<Double>()
            GZIPInputStream(gz).bufferedReader(Charsets.UTF_8).forEachLine { line ->
                val p = line.split('\t')
                val lat = p.getOrNull(2)?.toDoubleOrNull()
                val lon = p.getOrNull(3)?.toDoubleOrNull()
                if (p.size == FIELDS && lat != null && lon != null) {
                    names.add(p[0])
                    countries.add(p[1])
                    lats.add(lat)
                    lons.add(lon)
                }
            }
            return PlaceNames(
                names.toTypedArray(),
                countries.toTypedArray(),
                lats.toDoubleArray(),
                lons.toDoubleArray(),
            )
        }

        /** "City, Country" in the language of [locale]. Only the country when both names are the same. */
        fun label(
            city: City,
            locale: Locale = Locale.getDefault(),
        ): String {
            val country = Locale("", city.country).getDisplayCountry(locale).ifEmpty { city.country }
            return if (country.equals(city.name, ignoreCase = true)) country else "${city.name}, $country"
        }

        fun distanceKm(
            lat1: Double,
            lon1: Double,
            lat2: Double,
            lon2: Double,
        ): Double {
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a =
                sin(dLat / 2) * sin(dLat / 2) +
                    cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
            return 2 * EARTH_KM * asin(sqrt(min(1.0, a)))
        }

        private fun cell(
            row: Int,
            col: Int,
        ): Int = row * 1000 + col

        private fun wrap(col: Int): Int = ((col + HALF_CIRCLE) % 360 + 360) % 360 - HALF_CIRCLE
    }
}
