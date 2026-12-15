package com.prism.music

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import com.prism.music.data.prefs.AppSettings
import com.prism.music.ui.components.AnchoredActionMenu
import com.prism.music.ui.theme.PrismTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AnchoredActionMenuTest {
    @get:Rule val compose = createComposeRule()

    @Test fun firstSelectionSurvivesImmediateOwnerDisposal() {
        val visible = mutableStateOf(true)
        val calls = mutableListOf<String>()
        lateinit var close: (() -> Unit) -> Unit
        compose.setContent {
            PrismTheme(AppSettings(), artworkColor = null) {
                if (visible.value) AnchoredActionMenu(null, {}, Color.Black) { close = it }
            }
        }
        compose.runOnIdle {
            close { calls.add("remove"); visible.value = false }
            close { calls.add("second") }
            assertEquals(listOf("remove"), calls)
        }
        compose.waitForIdle()
        assertEquals(listOf("remove"), calls)
    }

    @Test fun selectionRunsOnceBeforeAnimatedDismissal() {
        val calls = mutableListOf<String>()
        lateinit var close: (() -> Unit) -> Unit
        compose.setContent {
            PrismTheme(AppSettings(), artworkColor = null) {
                AnchoredActionMenu(null, { calls.add("dismiss") }, Color.Black) { close = it }
            }
        }
        compose.runOnIdle {
            close { calls.add("select") }
            close {}
            assertEquals(listOf("select"), calls)
        }
        compose.waitForIdle()
        assertEquals(listOf("select", "dismiss"), calls)
    }
}
