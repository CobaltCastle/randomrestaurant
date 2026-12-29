package com.randomrestaurant.app

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class HoursCacheTest {
    @get:Rule
    val temp = TemporaryFolder()
    private lateinit var fallback: File
    private val shared = FakeFolder()
    private val hour = 60 * 60 * 1000L
    private var now = 1_000 * hour
    private var requests = 0
    private var error: Exception? = null
    private var closes = 21
    private val milanos = Restaurant("Milanos", placeId = "abc")

    @Before
    fun setUp() {
        fallback = File(temp.root, HOURS_FILE)
    }

    private fun place(id: String) = """{"id": "$id", "displayName": {"text": "Milanos"}, "utcOffsetMinutes": -300,
        "regularOpeningHours": {"weekdayDescriptions": ["Monday: 11:00 AM – $closes:00"],
        "periods": [{"open": {"day": 1, "hour": 11}, "close": {"day": 1, "hour": $closes}}]}}"""

    /** The app as just opened: only what was saved is remembered. */
    private fun open() = PlacesClient("key", HoursCache(shared, fallback), { now }) { _, path, _, _ ->
        requests++
        error?.let { throw it }
        if (path == "places:searchText") """{"places": [${place("abc")}]}""" else place("abc")
    }

    private fun PlacesClient.closing() = runBlocking { lookUp(milanos, "Columbus, OH") }!!.periods!!.single().close!! % 1440 / 60

    @Test
    fun `hours are kept for 24 hours, also after closing the app`() {
        open().closing()
        closes = 22
        now += 24 * hour - 1
        assertEquals(21, open().closing())
        assertEquals(1, requests)
        now += 1
        assertEquals(22, open().closing())
        assertEquals(2, requests)
    }

    @Test
    fun `old hours are used when Google fails for any reason`() {
        open().closing()
        now += 500 * hour
        listOf(PlacesException("429: out of quota"), IOException("offline"), IllegalStateException()).forEach {
            error = it
            assertEquals(21, open().closing())
        }
        error = null
        closes = 22
        assertEquals(22, open().closing())
    }

    @Test
    fun `while offline, old hours don't wait for Google each time`() {
        val client = open()
        client.closing()
        now += 25 * hour
        error = IOException("offline")
        repeat(3) { client.closing() }
        assertEquals(2, requests)
        error = null
        now += 60_000
        client.closing()
        assertEquals(3, requests)
    }

    @Test
    fun `without old hours the error is passed on`() {
        error = PlacesException("429")
        assertThrows(PlacesException::class.java) { open().closing() }
    }

    @Test
    fun `picking a search result doesn't fetch it again`() {
        val client = open()
        runBlocking { client.search("Milanos, Columbus, OH") }
        client.closing()
        assertEquals(1, requests)
        assertTrue("abc" in decodeHours(shared.files.getValue(HOURS_FILE)))
    }

    @Test
    fun `hours stay in the app until the folder can be used, then move there`() {
        shared.files[HOURS_FILE] = encodeHours(emptyMap())
        shared.accessible = false
        open().closing()
        assertTrue(fallback.exists())
        assertEquals(21, open().closing())
        assertEquals(1, requests)

        shared.accessible = true
        now += 25 * hour
        open().closing()
        assertFalse(fallback.exists())
        assertTrue("abc" in decodeHours(shared.files.getValue(HOURS_FILE)))
    }

    @Test
    fun `saving keeps every detail, and damage is skipped`() {
        val places = mapOf(
            "a" to CachedPlace(PlaceDetails("A", "1 Main St", "a", listOf("Monday: Closed"), listOf(OpenPeriod(0, null), OpenPeriod(60, 120)), -300, "Pizza Restaurant"), 5),
            "b" to CachedPlace(PlaceDetails("B", null, null, emptyList(), null, null), 6),
        )
        assertEquals(places, decodeHours(encodeHours(places)))
        assertEquals(emptyMap<String, CachedPlace>(), decodeHours("{\"places\": {\"a\": {}}}"))
        assertEquals(emptyMap<String, CachedPlace>(), decodeHours("half a fi"))
    }
}
