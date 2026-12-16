package com.prism.music

import com.prism.music.data.prefs.HomeSectionConfig
import com.prism.music.data.prefs.HomeSections
import com.prism.music.data.prefs.SectionStyle
import org.junit.Assert.*
import org.junit.Test

class BitPrismDiscoveryPreferencesTest {
    @Test fun splitKeepsOrderAndUserCustomization() {
        val old = HomeSectionConfig(HomeSections.MOODS, "Moods & genres", visible = false, style = SectionStyle.LIST, name = "My moods")
        val other = HomeSectionConfig(HomeSections.RECENT, "Recent")
        val result = HomeSections.splitDiscovery(listOf(other, old))
        assertEquals(listOf(HomeSections.RECENT, HomeSections.TOP_PICKS, HomeSections.MOODS), result.map { it.key })
        assertEquals(other, result.first())
        assertEquals("My moods", result.last().name)
        assertEquals(SectionStyle.LIST, result.last().style)
        assertFalse(result[1].visible)
        assertFalse(result[2].visible)
        assertEquals(result, HomeSections.splitDiscovery(result))
        val customized = result.map { if (it.key == HomeSections.TOP_PICKS) it.copy(visible = true, style = SectionStyle.GRID) else it }
        assertTrue(customized[1].visible)
        assertFalse(customized[2].visible)
        assertEquals(SectionStyle.LIST, customized[2].style)
        assertEquals(listOf(other), HomeSections.splitDiscovery(listOf(other)))
    }
}
