package com.prism.music

import com.prism.music.ui.components.PlayerCover
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BitPrismUnderlayTest {
    @Test fun underlayRevealsOnCloseIntentBeforeExitStateIsPublished() {
        val cover = PlayerCover()
        assertFalse(cover.hidesWhile(true)) // opening
        cover.settled = true
        assertTrue(cover.hidesWhile(true))
        assertFalse(cover.hidesWhile(false)) // close intent arrives before the exit transition's side effect
        cover.leaving = true
        assertFalse(cover.hidesWhile(true)) // reopening before exit finishes must not freeze the underlay
        cover.leaving = false
        cover.pulled = true
        assertFalse(cover.hidesWhile(true)) // drag or predictive back
        cover.pulled = false
        assertTrue(cover.hidesWhile(true)) // cancelled drag, fully covered again
        cover.settled = false
        assertFalse(cover.hidesWhile(false))
    }

    @Test fun rootCaptureIsNotDetachedByPlayerCoverState() {
        val source = File("src/main/java/com/prism/music/MainActivity.kt").readText()
        val root = source.lineSequence().single { ".glassSource(haze," in it }
        assertTrue(root, "glassSamplesThePage(settings)" in root)
        assertFalse(root, "playerCover" in root || "hiddenByPlayer" in root)
    }

    @Test fun appLabelChangesWithoutChangingAndroidIdentity() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        val gradle = File("build.gradle.kts").readText()
        assertTrue(manifest.contains("android:label=\"\${appLabel}\""))
        assertTrue(gradle.contains("manifestPlaceholders[\"appLabel\"] = \"@string/app_name\""))
        assertTrue(gradle.contains("applicationId = \"com.jared.prismglass\""))
        assertTrue(gradle.contains("namespace = \"com.prism.music\""))
        val locales = File("src/main/res").listFiles().orEmpty().filter { File(it, "strings.xml").isFile && it.name.startsWith("values") }
        assertEquals(32, locales.size)
        for (dir in locales) {
            assertTrue(dir.name, File(dir, "strings.xml").readText().contains("<string name=\"app_name\">BitPrism</string>"))
        }
    }
}
