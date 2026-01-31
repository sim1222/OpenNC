package com.sim1222.opennc

import io.ktor.client.HttpClient
import io.ktor.client.request.get

class GoogleMapsParser {
    private val client = HttpClient().config { followRedirects = false }

    private val pattern3d4d = """!3d(-?\d+\.\d+)!4d(-?\d+\.\d+)""".toRegex()

    /**
     * Fetches geographic coordinates (latitude and longitude) from the redirected URL of the specified resource.
     * It parses the redirected URL to extract coordinates based on a predefined pattern.
     *
     * @param url The URL to be accessed and analyzed for geographic coordinate data.
     * @return A pair containing latitude and longitude as doubles if found, or null if coordinates could not be extracted.
     */
    suspend fun getCoordinates(url: String): Pair<Double, Double>? {
        if (!url.startsWith("https://maps.app.goo.gl/")) return null

        val response = client.get(url)

        val redirectedUrl = response.headers["Location"] ?: return null

        return pattern3d4d.find(redirectedUrl)?.destructured?.let { (lat, lon) ->
            lat.toDouble() to lon.toDouble()
        }
    }
}