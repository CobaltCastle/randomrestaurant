package com.randomrestaurant.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AppStoreTest {
    @get:Rule
    val temp = TemporaryFolder()
    private val shared = FakeFolder()

    /** The app as just installed: nothing in its own storage. */
    private fun install(older: String? = null) = AppStore(temp.newFolder(), temp.newFolder(), shared) { older }

    private fun data(name: String) =
        AppData(categories = listOf(Category(name, name, "Columbus, OH", listOf(Restaurant("Milanos")))))

    private fun sharedData() = decodeAppData(shared.files.getValue(DATA_FILE))

    @Test
    fun `a reinstall picks up the file and keeps saving to it`() {
        val first = install()
        assertEquals(Connection.NothingSaved, first.connect(first.load()))
        first.save(data("North"))
        assertEquals(Connection.Connected(), first.connect(data("North")))

        val second = install()
        assertEquals(Connection.Connected(data("North")), second.connect(second.load()))
        assertEquals(data("North"), second.load())
        assertTrue(second.save(data("South")))
        assertEquals(data("South"), sharedData())
    }

    @Test
    fun `a file Android blocks is never overwritten, and loads after access`() {
        shared.files[DATA_FILE] = encodeAppData(data("Old"))
        shared.accessible = false
        val store = install()
        assertEquals(Connection.NeedsAccess, store.connect(store.load()))
        assertTrue(store.save(defaultAppData)) // "Start fresh"
        assertFalse(store.isConnected)

        shared.accessible = true
        assertEquals(data("Old"), sharedData())
        assertEquals(Connection.Connected(data("Old")), store.connect(store.load()))
    }

    @Test
    fun `different restaurants in both places are left for the person to choose`() {
        shared.files[DATA_FILE] = encodeAppData(data("Old"))
        val store = install()
        store.save(data("New"))
        assertEquals(Connection.Conflict(data("Old")), store.connect(data("New")))
        assertEquals(data("Old"), sharedData())

        assertEquals(Connection.Connected(), store.connect(data("New"), replace = true))
        assertEquals(data("New"), sharedData())
    }

    @Test
    fun `an app update starts saving to the folder without asking`() {
        val store = install(older = encodeAppData(data("North")))
        assertEquals(Connection.Connected(), store.connect(store.load()))
        assertEquals(data("North"), sharedData())
    }

    @Test
    fun `a loaded file replaces the one in the folder`() {
        shared.files[DATA_FILE] = "damaged"
        val store = install()
        assertEquals(Connection.NothingSaved, store.connect(store.load()))
        store.save(data("Imported"))
        assertEquals(Connection.Connected(), store.connect(data("Imported"), replace = true))
        assertEquals(data("Imported"), sharedData())
    }

    @Test
    fun `a deleted file is written again, and a failed write is reported`() {
        val store = install(older = encodeAppData(data("North")))
        store.connect(store.load())
        shared.files.clear()
        assertEquals(Connection.Connected(), store.connect(data("North")))
        assertEquals(data("North"), sharedData())

        shared.accessible = false
        assertFalse(store.save(data("South")))
        assertEquals(data("South"), store.load())
    }
}
