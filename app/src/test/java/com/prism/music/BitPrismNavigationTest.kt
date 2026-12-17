package com.prism.music

import com.prism.music.data.prefs.NavTab
import com.prism.music.data.prefs.NavTabOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BitPrismNavigationTest {
    @Test fun defaultAndMissingValuesUseFiveTabs() {
        assertEquals(listOf(NavTab.HOME, NavTab.EXPLORE, NavTab.PODCASTS, NavTab.LIBRARY, NavTab.SEARCH), NavTabOrder.read(null))
        assertEquals(NavTabOrder.defaults, NavTabOrder.read(""))
        assertEquals(NavTabOrder.defaults, NavTabOrder.read("UNKNOWN"))
    }
    @Test fun legacyAndExplicitOrderSurvive() {
        assertEquals(listOf(NavTab.HOME), NavTabOrder.read("HOME"))
        assertEquals(listOf(NavTab.HOME, NavTab.LIBRARY, NavTab.PODCASTS, NavTab.SEARCH), NavTabOrder.read("HOME,LIBRARY,PODCASTS,SEARCH"))
        val order = listOf(NavTab.LIBRARY, NavTab.HOME, NavTab.RADIO, NavTab.DOWNLOADS, NavTab.SEARCH)
        assertEquals(order.map(NavTabOrder::canonical), NavTabOrder.read(order.joinToString(",") { it.name }))
        assertEquals(listOf(NavTab.HOME, NavTab.PODCASTS, NavTab.LIBRARY, NavTab.SEARCH), NavTabOrder.read("HOME,RADIO,PODCASTS,LIBRARY,SEARCH"))
        assertTrue(NavTab.RADIO !in NavTabOrder.offered)
        assertEquals(listOf(NavTab.HOME, NavTab.LIBRARY, NavTab.DOWNLOADS, NavTab.SEARCH), NavTabOrder.read("DOWNLOADS"))
    }
    @Test fun invalidConfigurationsKeepReachableCoreDestinations() {
        for (order in listOf(emptyList(), NavTab.entries, listOf(NavTab.SEARCH, NavTab.RADIO, NavTab.RADIO))) {
            val result = NavTabOrder.normalize(order)
            assertTrue(result.size <= NavTab.MAX)
            assertEquals(result.distinct(), result)
            assertTrue(result.containsAll(NavTabOrder.required))
            assertEquals(NavTab.SEARCH, result.last())
            assertEquals(result, NavTabOrder.normalize(result))
        }
    }
}
