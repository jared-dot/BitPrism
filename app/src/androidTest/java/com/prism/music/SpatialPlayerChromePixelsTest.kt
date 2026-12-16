package com.prism.music

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.prism.music.data.prefs.AppSettings
import com.prism.music.ui.player.PlayPauseMotion
import com.prism.music.ui.player.PlayerChromeTint
import com.prism.music.ui.player.spatialPlayerChrome
import com.prism.music.ui.theme.LocalAppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Hardware pixel coverage: the actual cached blend modifier over a changing composed destination. */
class SpatialPlayerChromePixelsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun eachBarAndGlyphRegionFollowsItsCurrentBackdrop() {
        val palette = mutableStateOf(listOf(Color(0xff1a2559), Color(0xff265459), Color(0xff342052)))
        val v = PlayerChromeTint.SLIDER_INK / 255f
        val ink = Color(v, v, v)
        compose.setContent {
            Box(Modifier.size(300.dp, 140.dp).testTag("spatial")) {
                Canvas(Modifier.matchParentSize()) {
                    palette.value.forEachIndexed { i, color ->
                        val w = size.width / 3
                        drawRect(color, topLeft = Offset(i*w, 0f), size = Size(w, size.height))
                    }
                }
                Canvas(Modifier.matchParentSize().spatialPlayerChrome(true)) {
                    drawRect(ink, Offset(0f,size.height*.15f), Size(size.width,size.height*.10f))
                    drawRect(ink.copy(alpha = PlayerChromeTint.TRACK_ALPHA), Offset(0f,size.height*.35f), Size(size.width,size.height*.10f))
                    for (i in 0..2) drawCircle(ink, size.height*.07f, Offset(size.width*(i+.5f)/3f,size.height*.72f))
                }
            }
        }
        fun read(): List<Int> {
            val map = compose.onNodeWithTag("spatial").captureToImage().toPixelMap()
            val xs = (0..2).map { ((it+.5)*map.width/3).toInt() }
            fun row(y: Double) = xs.map { map[it,(map.height*y).toInt()].toArgb() }
            val active = row(.20); val inactive = row(.40); val glyph = row(.72)
            assertEquals(3, active.distinct().size); assertEquals(3, inactive.distinct().size); assertEquals(3, glyph.distinct().size)
            assertEquals(palette.value.map { it.toArgb() }, row(.94))
            for (i in 0..2) {
                assertTrue(PlayerChromeTint.luminance(active[i]) > PlayerChromeTint.luminance(inactive[i]))
                assertTrue(PlayerChromeTint.luminance(inactive[i]) > PlayerChromeTint.luminance(palette.value[i].toArgb()))
                // The same neutral mask uses the same destination at the bar and glyph.
                fun channel(c: Int, shift: Int) = c ushr shift and 255
                for (shift in listOf(0,8,16)) assertTrue(kotlin.math.abs(channel(active[i],shift)-channel(glyph[i],shift)) <= 4)
            }
            return active
        }
        val cool = read()
        compose.runOnIdle { palette.value = palette.value.drop(1) + palette.value.first() }
        assertEquals(cool.drop(1)+cool.first(), read())
        compose.runOnIdle { palette.value = listOf(Color(0xff542316),Color(0xff681c12),Color(0xff52451a)) }
        assertTrue(read() != cool)
    }

    @Test fun settledSharedPlayIconHasNoInteriorSeamAtMultipleSizes() {
        val side = mutableStateOf(44.dp)
        compose.setContent {
            CompositionLocalProvider(LocalAppSettings provides AppSettings(reduceMotion = true)) {
                Box(Modifier.size(side.value).background(Color.Black).testTag("transport")) {
                    PlayPauseMotion(false, "Play", Modifier.matchParentSize(), Color.White)
                }
            }
        }
        for (s in listOf(26.dp, 44.dp, 72.dp)) {
            compose.runOnIdle { side.value = s }
            val map = compose.onNodeWithTag("transport").captureToImage().toPixelMap()
            // Old join at x=.53, inside the silhouette. Sample a band wide enough to catch AA cracks.
            for (y in (.40f*map.height).toInt()..(.60f*map.height).toInt())
                for (x in (.48f*map.width).toInt()..(.58f*map.width).toInt()) {
                    val c = map[x,y]
                    assertTrue("interior seam at $x,$y (${map.width}px)", c.red > .98f && c.green > .98f && c.blue > .98f)
                }
        }
    }
}
