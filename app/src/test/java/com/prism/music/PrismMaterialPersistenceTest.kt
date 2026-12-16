package com.prism.music

import androidx.datastore.preferences.core.booleanPreferencesKey
import com.prism.music.data.prefs.SettingsRepository
import com.prism.music.data.prefs.GlassKind
import com.prism.music.ui.screens.GlassChoice
import com.prism.music.ui.screens.LookChoices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class PrismMaterialPersistenceTest {
    @Test fun materialPersistsAndOnlyOneModeIsActive() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val app = RuntimeEnvironment.getApplication()
        val settings = SettingsRepository(app, scope)
        try {
            settings.editNow { it.clear() }
            withTimeout(5_000) { settings.stored.first { it.liquidGlass && !it.frostedGlass } }
            for (choice in GlassChoice.entries) {
                LookChoices.setGlass(settings, choice)
                settings.editNow { }
                val model = withTimeout(5_000) { settings.stored.first { LookChoices.glass(it) == choice } }
                assertFalse(model.liquidGlass && model.frostedGlass)
                val reopened = SettingsRepository(app, scope).stored.value
                assertEquals(choice, LookChoices.glass(reopened))
            }
            // Earlier Frosted-only preference is honored when Liquid has no explicit stored value.
            settings.editNow { it.clear(); it[booleanPreferencesKey("frosted_glass")] = true }
            assertEquals(GlassChoice.FROSTED, withTimeout(5_000) { settings.stored.first { it.frostedGlass } }.let(LookChoices::glass))
            settings.resetOfficialDefaults()
            val reset = withTimeout(5_000) { settings.stored.first { it.liquidGlass && !it.frostedGlass } }
            assertEquals(GlassKind.CLEAR, reset.glassKind)
        } finally { settings.editNow { it.clear() }; scope.cancel() }
    }
}
