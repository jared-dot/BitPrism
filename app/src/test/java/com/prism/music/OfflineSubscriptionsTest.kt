package com.prism.music

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.prism.music.data.OfflineLibrary
import com.prism.music.data.model.ArtistItem
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class OfflineSubscriptionsTest {
    private lateinit var app: Application
    private lateinit var store: OfflineLibrary
    private val artist = ArtistItem("UCartist", "Artist", "Subscription", null)
    @Before fun fresh() {
        app = ApplicationProvider.getApplicationContext<Application>()
        app.filesDir.resolve("offline").deleteRecursively()
        store = OfflineLibrary(app)
    }
    @Test fun distinctSubscriptionsSurviveColdStartAndUnrelatedListWrites() {
        store.saveLibrary(emptyList(),emptyList(),listOf(artist),listOf(artist,artist),"0:channel-A")
        val kept = OfflineLibrary(app).library()!!
        assertEquals(listOf(artist), kept.subscriptions)
        assertEquals("0:channel-A", kept.subscriptionAccount)
        store.saveLibrary(emptyList(),emptyList(),listOf(artist),subscriptionAccount="0:channel-A")
        assertEquals(listOf(artist), OfflineLibrary(app).library()!!.subscriptions)
        store.saveLibrary(emptyList(),emptyList(),listOf(artist),emptyList(),"0:channel-A")
        assertTrue(OfflineLibrary(app).library()!!.subscriptions.isEmpty())
    }
    @Test fun newAccountDoesNotCarryPreviousSubscriptions() {
        store.saveLibrary(emptyList(),emptyList(),listOf(artist),listOf(artist),"0:channel-A")
        store.saveLibrary(emptyList(),emptyList(),emptyList(),subscriptionAccount="1:channel-B")
        assertTrue(store.library()!!.subscriptions.isEmpty())
        assertEquals("1:channel-B",store.library()!!.subscriptionAccount)
        store.clear()
        assertNull(store.library())
    }
    @Test fun oldLibraryJsonStillReadsWithoutSubscriptionFields() {
        app.filesDir.resolve("offline/library.json").writeText("""{"playlists":[],"albums":[],"artists":[]}""")
        val old = store.library()!!
        assertTrue(old.subscriptions.isEmpty())
        assertNull(old.subscriptionAccount)
    }
}
