package com.randomrestaurant.app

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

const val HOURS_FILE = "cached-hours.json"

/** What Google said about a place, and when (milliseconds since 1970). */
data class CachedPlace(val details: PlaceDetails, val fetchedAt: Long) {
    /** True when it was fetched in the 24 hours before [now]. */
    fun isFresh(now: Long): Boolean = now - fetchedAt in 0 until MAX_AGE_MILLIS

    private companion object {
        const val MAX_AGE_MILLIS = 24 * 60 * 60 * 1000L
    }
}

/**
 * Remembers opening hours between runs, in the shared folder. While Android doesn't allow
 * that (see [DocumentsFolder]), they're kept in [fallback], in the app's own storage.
 * Old entries stay, as they're still useful when Google can't be reached.
 */
class HoursCache(private val shared: SharedFolder, private val fallback: File) {
    private val places = mutableMapOf<String, CachedPlace>()
    private var loaded = false

    /** Call off the main thread. */
    @Synchronized
    fun get(key: String): CachedPlace? {
        if (!loaded) load()
        return places[key]
    }

    /** Call off the main thread. */
    @Synchronized
    fun put(key: String, place: CachedPlace) {
        if (!loaded) load()
        places[key] = place
        val json = encodeHours(places)
        if (shared.write(HOURS_FILE, json)) fallback.delete()
        else runCatching { fallback.writeText(json) }
    }

    /** Reads the files again on the next use, e.g. after getting access to the shared folder. */
    @Synchronized
    fun reload() {
        loaded = false
    }

    private fun load() {
        loaded = true
        val texts = listOfNotNull(
            (shared.read(HOURS_FILE) as? SharedFile.Found)?.text,
            runCatching { fallback.readText() }.getOrNull(),
        )
        texts.flatMap { decodeHours(it).entries }.forEach { (key, place) ->
            val known = places[key]
            if (known == null || known.fetchedAt < place.fetchedAt) places[key] = place
        }
    }
}

fun encodeHours(places: Map<String, CachedPlace>): String {
    val all = JSONObject()
    places.forEach { (key, place) ->
        val d = place.details
        all.put(
            key,
            JSONObject().put("fetchedAt", place.fetchedAt).put("name", d.name).apply {
                d.address?.let { put("address", it) }
                d.placeId?.let { put("placeId", it) }
                d.utcOffsetMinutes?.let { put("utcOffsetMinutes", it) }
                d.primaryType?.let { put("primaryType", it) }
                put("weeklyHours", JSONArray(d.weeklyHours))
                d.periods?.let { periods ->
                    val array = JSONArray()
                    periods.forEach { p ->
                        array.put(JSONObject().put("open", p.open).apply { p.close?.let { put("close", it) } })
                    }
                    put("periods", array)
                }
            },
        )
    }
    return JSONObject().put("version", 1).put("places", all).toString()
}

/** Reads the cache file, skipping anything damaged: it can always be fetched again. */
fun decodeHours(json: String): Map<String, CachedPlace> {
    val all = runCatching { JSONObject(json).getJSONObject("places") }.getOrNull() ?: return emptyMap()
    val places = mutableMapOf<String, CachedPlace>()
    all.keys().forEach { key ->
        runCatching { places[key] = decodePlace(all.getJSONObject(key)) }
    }
    return places
}

private fun decodePlace(o: JSONObject): CachedPlace {
    fun text(name: String) = if (o.has(name)) o.getString(name) else null
    fun number(from: JSONObject, name: String) = if (from.has(name)) from.getInt(name) else null
    val days = o.getJSONArray("weeklyHours")
    return CachedPlace(
        fetchedAt = o.getLong("fetchedAt"),
        details = PlaceDetails(
            name = o.getString("name"),
            address = text("address"),
            placeId = text("placeId"),
            weeklyHours = List(days.length()) { days.getString(it) },
            periods = o.optJSONArray("periods")?.let { array ->
                List(array.length()) { i ->
                    val p = array.getJSONObject(i)
                    OpenPeriod(p.getInt("open"), number(p, "close"))
                }
            },
            utcOffsetMinutes = number(o, "utcOffsetMinutes"),
            primaryType = text("primaryType"),
        ),
    )
}
