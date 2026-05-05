package com.sim1222.opennc

import io.ktor.client.HttpClient
import io.ktor.client.request.get

class GoogleMapsParser {
    private val client = HttpClient().config { followRedirects = false }

    private val coordinate = """(-?\d+(?:\.\d+)?)"""
    private val coordinatePatterns = listOf(
        """!3d$coordinate!4d$coordinate""".toRegex(),
        """@$coordinate,$coordinate""".toRegex()
    )

    /**
     * Fetches geographic coordinates (latitude and longitude) from the redirected URL of the specified resource.
     * It parses the redirected URL to extract coordinates based on a predefined pattern.
     *
     * @param url The URL to be accessed and analyzed for geographic coordinate data.
     * @return A pair containing latitude and longitude as doubles if found, or null if coordinates could not be extracted.
     */
    suspend fun getCoordinates(url: String): Pair<Double, Double>? {
        val trimmedUrl = url.trim()
        extractCoordinates(trimmedUrl)?.let { return it }

        if (!trimmedUrl.startsWith("https://maps.app.goo.gl/") &&
            !trimmedUrl.startsWith("http://maps.app.goo.gl/")
        ) {
            return null
        }

        val response = client.get(trimmedUrl)

        val redirectedUrl = response.headers["Location"] ?: return null

        return extractCoordinates(redirectedUrl)
    }

    private fun extractCoordinates(url: String): Pair<Double, Double>? {
        coordinatePatterns.forEach { pattern ->
            pattern.find(url)?.destructured?.let { (lat, lon) ->
                return lat.toDouble() to lon.toDouble()
            }
        }

        return null
    }
}
