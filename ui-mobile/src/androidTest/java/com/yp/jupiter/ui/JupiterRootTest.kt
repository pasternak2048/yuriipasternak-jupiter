package com.yp.jupiter.ui

import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.yp.jupiter.ui.designsystem.theme.JupiterTheme
import com.yp.jupiter.ui.feature.scan.ManualScan
import com.yp.jupiter.ui.navigation.JupiterRoot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class JupiterRootTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val fixture = MobileFixture()

    @After fun clearFixture() { fixture.clear() }

    private fun label(@StringRes id: Int) = compose.activity.getString(id)
    private fun tab(@StringRes id: Int) = compose.onNode(hasText(label(id)) and isSelectable())
    private fun heading(@StringRes id: Int) = compose.onNode(hasText(label(id)) and isHeading())

    @Test
    fun emptyLibraryOpensScanAndRestoresTheOriginatingTab() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { JupiterRoot(fixture.model) }
        tab(R.string.tab_for_you).assertIsSelected()
        heading(R.string.library_empty).assertIsDisplayed()
        tab(R.string.tab_library).performClick()
        tab(R.string.tab_library).assertIsSelected()
        compose.onNodeWithText(label(R.string.open_scan)).performScrollTo().performClick()

        restoration.emulateSavedInstanceStateRestore()
        heading(R.string.scan).assertIsDisplayed()
        compose.onNodeWithText(label(R.string.manual_scan_hint)).performScrollTo().assertIsDisplayed()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        tab(R.string.tab_library).assertIsSelected()
        heading(R.string.library_empty).assertIsDisplayed()
    }

    @Test
    fun settingsScanReturnsThroughSettingsToSearch() {
        compose.setContent { JupiterRoot(fixture.model) }
        tab(R.string.tab_search).performClick()
        compose.onNodeWithContentDescription(label(R.string.settings)).performClick()
        heading(R.string.settings).assertIsDisplayed()
        compose.onNodeWithText(label(R.string.music_library)).performScrollTo().performClick()
        heading(R.string.scan).assertIsDisplayed()
        compose.onNodeWithContentDescription(label(R.string.back)).performClick()
        heading(R.string.settings).assertIsDisplayed()
        compose.onNodeWithContentDescription(label(R.string.back)).performClick()
        tab(R.string.tab_search).assertIsSelected()
    }

    @Test
    fun manualScanOnlyStartsOnExplicitAction() {
        var starts = 0
        compose.setContent { JupiterTheme { ManualScan { starts++ } } }
        compose.runOnIdle { assertEquals(0, starts) }
        compose.onNodeWithText(label(R.string.scan_library)).performClick()
        compose.runOnIdle { assertEquals(1, starts) }
    }
}
