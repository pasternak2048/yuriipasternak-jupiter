package com.yp.jupiter.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.yp.jupiter.ui.designsystem.components.ActionIcon
import com.yp.jupiter.ui.designsystem.components.DialogAction
import com.yp.jupiter.ui.designsystem.components.Pill
import com.yp.jupiter.ui.designsystem.components.SettingSwitch
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ComponentTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun sharedControlsExposeRolesAndTouchTargets() {
        val selected = mutableStateOf(false)
        val enabled = mutableStateOf(false)
        compose.setContent {
            JupiterTheme(dark = false) {
                Column {
                    ActionIcon(JupiterIcons.Play, "Play", enabled = enabled.value) {}
                    Pill("Albums", selected.value) { selected.value = true }
                    SettingSwitch("Playback", null, enabled.value) { enabled.value = it }
                }
            }
        }
        val play = compose.onNodeWithContentDescription("Play")
        play.assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).assertIsNotEnabled()
        val albums = compose.onNodeWithText("Albums")
        albums.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assertHeightIsAtLeast(48.dp).assertIsNotSelected().performClick()
        albums.assertIsSelected()
        val toggle = compose.onNodeWithText("Playback")
        toggle.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assertHeightIsAtLeast(48.dp).assertIsOff().performClick()
        toggle.assertIsOn()
        play.assertIsEnabled()
    }

    @Test fun longDialogLabelWrapsWithoutClippingAtLargeFontScale() {
        val label = "Створити плейлист із вкладеними папками"
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                JupiterTheme(dark = true) {
                    Column(Modifier.width(280.dp)) {
                        DialogAction(label, icon = JupiterIcons.Folder) {}
                        DialogAction("Delete", enabled = false, destructive = true) {}
                    }
                }
            }
        }
        compose.onNodeWithText("Delete").assertHeightIsAtLeast(48.dp).assertIsNotEnabled()
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(label, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertTrue(layout.lineCount > 1)
        assertFalse(layout.hasVisualOverflow)
    }
}
