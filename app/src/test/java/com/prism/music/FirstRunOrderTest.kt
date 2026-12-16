package com.prism.music

import com.prism.music.ui.tour.FirstSteps
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.8.8 (plan-tour.md §3 B, D11): a new install's first visit is one thing at a time. The two Home offer cards
 * (Performance mode, Smart Downloads) wait while First steps is pending; the Holiday Mode question never comes while
 * First steps is pending or its closing card is up, and not at all in a new install's first session. The rules, and
 * that Home and the activity ask them where those things are shown.
 */
class FirstRunOrderTest {
    @Test fun theOfferCardsWaitWhileFirstStepsIsPending() {
        assertTrue(FirstSteps.offersWait(pending = true))
        assertFalse(FirstSteps.offersWait(pending = false))
    }

    @Test fun theHolidayQuestionWaits() {
        assertTrue("First steps pending", FirstSteps.holidayWaits(pending = true, closing = false, newInstallSession = false))
        assertTrue("its closing card up", FirstSteps.holidayWaits(pending = false, closing = true, newInstallSession = false))
        assertTrue("a new install's first session, even with First steps done", FirstSteps.holidayWaits(pending = false, closing = false, newInstallSession = true))
        assertFalse("another day", FirstSteps.holidayWaits(pending = false, closing = false, newInstallSession = false))
    }

    private fun source(path: String) = File("src/main/java/com/prism/music/$path").readText()

    @Test fun homeAsksBeforeEitherOfferCard() {
        val home = source("ui/screens/HomeScreen.kt")
        for (offer in listOf("PerformanceOffer(", "SmartDownloadsOffer(smartAnswered")) {
            val line = home.lines().single { offer in it && "item(key" in it }
            assertTrue("$offer waits for First steps: $line", "FirstSteps.offersWait(" in line && line.indexOf("FirstSteps.offersWait(") < line.indexOf(offer))
        }
    }

    @Test fun theHolidayQuestionAsksFirst() {
        val main = source("MainActivity.kt")
        // The standalone holiday question was removed from the Prism Glass root.
        // Keep the policy tests above for compatible helpers and guard against a surprise dialog here.
        assertFalse("no automatic Holiday Mode dialog on the root", "HolidayModeDialog(" in main)
    }
}
