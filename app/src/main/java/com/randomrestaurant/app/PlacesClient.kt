package com.randomrestaurant.app

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/** What Google knows about a restaurant. */
data class PlaceDetails(
    val name: String,
    val address: String?,
    val placeId: String?,
    /** One line per day, e.g. "Monday: 11:00 AM – 10:00 PM", Monday first. */
    val weeklyHours: List<String>,
    /** Null when Google has no hours for the place. */
    val periods: List<OpenPeriod>?,
    val utcOffsetMinutes: Int?,
    /** Google's kind of place, e.g. "Mexican Restaurant". */
    val primaryType: String? = null,
)

/** Sends a request to the Places API and returns the response body, or throws. */
typealias PlacesRequest = suspend (method: String, path: String, fieldMask: String, body: String?) -> String

/**
 * Talks to the Google Places API (New). Needs an API key with Places API (New) enabled.
 * Restaurants are looked up at most once every 24 hours; in between, [cache] answers.
 */
class PlacesClient(
    private val apiKey: String,
    private val cache: HoursCache,
    private val now: () -> Long = System::currentTimeMillis,
    private val request: PlacesRequest = googlePlacesRequest(apiKey),
) {
    val isConfigured: Boolean get() = apiKey.isNotBlank()

    /** Searches that found nothing, while the app is open. */
    private val notFound = ConcurrentHashMap.newKeySet<String>()

    /** Search results by place id, so a restaurant picked from them needn't be fetched again. */
    private val searched = ConcurrentHashMap<String, CachedPlace>()

    /** When Google last couldn't be reached at all, to not wait for a timeout per restaurant. */
    @Volatile
    private var unreachableAt: Long? = null

    /**
     * Details for a restaurant: by its Google place when confirmed, otherwise by searching its name.
     * When Google can't answer, for any reason, this uses what it said last time, however old.
     */
    suspend fun lookUp(restaurant: Restaurant, area: String): PlaceDetails? = withContext(Dispatchers.IO) {
        val key = restaurant.placeId ?: searchQuery(restaurant.name, area)
        searched.remove(key)?.let { cache.put(key, it) }
        val cached = cache.get(key)
        if (cached != null && (cached.isFresh(now()) || recentlyUnreachable())) return@withContext cached.details
        if (key in notFound) return@withContext null
        val details = try {
            fetch(restaurant, area)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is IOException) unreachableAt = now()
            return@withContext cached?.details ?: throw e
        }
        unreachableAt = null
        if (details == null) notFound += key else cache.put(key, CachedPlace(details, now()))
        details
    }

    private fun recentlyUnreachable(): Boolean =
        unreachableAt?.let { now() - it in 0 until RETRY_MILLIS } == true

    private suspend fun fetch(restaurant: Restaurant, area: String): PlaceDetails? =
        if (restaurant.placeId != null) {
            parsePlace(JSONObject(request("GET", "places/${URLEncoder.encode(restaurant.placeId, "UTF-8")}", FIELDS, null)))
        } else {
            search(searchQuery(restaurant.name, area), max = 1).firstOrNull()
        }

    /** Google's matches for a text search, e.g. "McDonald's, Columbus, OH". */
    suspend fun search(query: String, max: Int = 10): List<PlaceDetails> {
        val body = JSONObject().put("textQuery", query).put("pageSize", max).toString()
        val fields = FIELDS.split(",").joinToString(",") { "places.$it" }
        return parsePlaceSearch(request("POST", "places:searchText", fields, body)).onEach { place ->
            if (max > 1) place.placeId?.let { searched[it] = CachedPlace(place, now()) }
        }
    }

    private companion object {
        const val RETRY_MILLIS = 30_000L
        const val FIELDS = "id,displayName,formattedAddress,utcOffsetMinutes,primaryTypeDisplayName," +
            "regularOpeningHours.weekdayDescriptions,regularOpeningHours.periods"
    }
}

private fun googlePlacesRequest(apiKey: String): PlacesRequest = { method, path, fieldMask, body ->
    withContext(Dispatchers.IO) {
        val connection = URL("https://places.googleapis.com/v1/$path").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("X-Goog-Api-Key", apiKey)
            connection.setRequestProperty("X-Goog-FieldMask", fieldMask)
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                val error = connection.errorStream?.bufferedReader()?.use { it.readText() }
                throw PlacesException("Google Places returned $code: ${error ?: "no details"}")
            }
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}

class PlacesException(message: String) : Exception(message)

/** Parses a Places Text Search response into its matches, best first. */
fun parsePlaceSearch(json: String): List<PlaceDetails> {
    val places = JSONObject(json).optJSONArray("places") ?: return emptyList()
    return List(places.length()) { parsePlace(places.getJSONObject(it)) }
}

/** Kept for callers that want only the best match. */
fun parsePlaceDetails(json: String): PlaceDetails? = parsePlaceSearch(json).firstOrNull()

fun parsePlace(place: JSONObject): PlaceDetails {
    val hours = place.optJSONObject("regularOpeningHours")
    val days = hours?.optJSONArray("weekdayDescriptions")
    return PlaceDetails(
        name = place.optJSONObject("displayName")?.optString("text").orEmpty(),
        address = place.optString("formattedAddress").takeIf { it.isNotEmpty() },
        placeId = place.optString("id").takeIf { it.isNotEmpty() },
        weeklyHours = if (days == null) emptyList() else List(days.length()) { days.getString(it) },
        periods = hours?.optJSONArray("periods")?.let(::parsePeriods),
        utcOffsetMinutes = if (place.has("utcOffsetMinutes")) place.getInt("utcOffsetMinutes") else null,
        primaryType = place.optJSONObject("primaryTypeDisplayName")?.optString("text")?.takeIf { it.isNotEmpty() },
    )
}

private fun parsePeriods(array: JSONArray): List<OpenPeriod> = List(array.length()) { i ->
    val period = array.getJSONObject(i)
    fun point(o: JSONObject) = minuteOfWeek(o.optInt("day"), o.optInt("hour"), o.optInt("minute"))
    OpenPeriod(
        open = point(period.getJSONObject("open")),
        close = period.optJSONObject("close")?.let(::point),
    )
}
