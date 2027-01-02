package com.yp.jupiter.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.yp.jupiter.core.ScanRoot
import com.yp.jupiter.core.ChallengePlay
import com.yp.jupiter.core.ListeningEvent
import com.yp.jupiter.core.PlayId
import com.yp.jupiter.core.ScanRootId
import com.yp.jupiter.core.Track
import com.yp.jupiter.core.TrackId
import com.yp.jupiter.ui.navigation.JupiterRoot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ChallengesScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val fixture = MobileFixture()

    @After fun clearFixture() { fixture.clear() }

    private fun label(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)
    private fun text(id: Int) = compose.onNodeWithText(label(id))
    private fun action(id: Int) = compose.onNodeWithContentDescription(label(id))
    private fun back() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

    @Test fun enableBrowseRestoreAndDisableFromStatistics() {
        InstrumentationRegistry.getArguments().getString("expectedOrientation")?.let {
            assertEquals(it.toInt(), compose.activity.resources.configuration.orientation)
        }
        fixture.folders.value = listOf(ScanRoot(ScanRootId("test"), "Music", true))
        fixture.tracks.value = (1L..30L).map {
            Track(TrackId(it), "Track $it", "Artist ${it % 5}", "Album ${it % 3}",
                "Ambient", "Music", 180_000, 1, 0, year = 1990 + it.toInt())
        }
        val restoration = StateRestorationTester(compose)
        restoration.setContent { JupiterRoot(fixture.model) }
        compose.waitUntil(5000) {
            compose.onAllNodesWithContentDescription(label(R.string.listening_statistics)).fetchSemanticsNodes().isNotEmpty()
        }
        action(R.string.challenges_title).performClick()
        text(R.string.challenges_enabled).assertIsOff().performClick()
        compose.waitUntil(5000) { fixture.model.challenges.board.value?.lifetime?.size == 60 }
        val assigned = fixture.model.challenges.board.value!!.daily.map { it.id }
        assertEquals(3, assigned.size)
        assertEquals(3, fixture.model.challenges.board.value!!.weekly.size)
        fixture.challengeEvents.value = fixture.tracks.value.take(10).map {
            ChallengePlay(ListeningEvent(PlayId("play-" + it.id.value), it.id, System.currentTimeMillis(), 40000, it.durationMs))
        }
        compose.waitUntil(5000) { fixture.model.challenges.board.value?.history?.any { it.id == "A21" } == true }
        assertEquals(assigned, fixture.model.challenges.board.value!!.daily.map { it.id })
        text(R.string.challenges_daily).assertIsSelected()
        text(R.string.challenges_days).assertIsDisplayed()
        text(R.string.challenges_weekly).performClick().assertIsSelected()
        text(R.string.challenges_weeks).assertIsDisplayed()
        text(R.string.challenges_lifetime).performClick()
        restoration.emulateSavedInstanceStateRestore()
        text(R.string.challenges_lifetime).assertIsSelected()
        text(R.string.challenges_unlocked).assertIsDisplayed()
        action(R.string.challenges_history).performClick()
        text(R.string.challenges_history).assertIsDisplayed()
        back()
        text(R.string.challenges_lifetime).assertIsSelected()
        back()
        action(R.string.listening_statistics).performClick()
        action(R.string.challenges_title).performClick()
        text(R.string.challenges_enabled).assertIsOn().performClick()
        text(R.string.challenges_enabled).assertIsOff()
        text(R.string.challenges_daily).assertDoesNotExist()
        compose.waitUntil(5000) { fixture.challengeEvents.subscriptionCount.value == 0 }
        back()
        compose.onNode(hasText(label(R.string.listening_statistics)) and isHeading()).assertIsDisplayed()
    }
}
