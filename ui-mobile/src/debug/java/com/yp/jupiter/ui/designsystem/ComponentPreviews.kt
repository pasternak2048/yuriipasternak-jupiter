package com.yp.jupiter.ui.designsystem

import android.content.res.Configuration
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.Pill
import com.yp.jupiter.ui.designsystem.components.SectionTitle
import com.yp.jupiter.ui.designsystem.components.SettingSwitch
import com.yp.jupiter.ui.designsystem.components.SettingsCard
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.designsystem.theme.JupiterTheme
import com.yp.jupiter.ui.designsystem.theme.LocalWideLayout

@Preview(name = "Dark", widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Light · large text", widthDp = 360, fontScale = 1.5f, locale = "uk", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Composable
private fun PlaybackCardsPreview() {
    JupiterTheme(dark = isSystemInDarkTheme()) {
        Surface {
            Column(Modifier.padding(JupiterSpacing.screen), verticalArrangement = Arrangement.spacedBy(JupiterSpacing.card)) {
                SettingsCard {
                    SettingSwitch(stringResource(R.string.crossfade), stringResource(R.string.crossfade_hint), false) {}
                }
                SettingsCard {
                    SettingSwitch(stringResource(R.string.gapless), stringResource(R.string.gapless_hint), true) {}
                }
            }
        }
    }
}

@Preview(name = "Wide · library", widthDp = 720)
@Composable
private fun LibraryControlsPreview() {
    JupiterTheme {
        CompositionLocalProvider(LocalWideLayout provides true) {
            Surface {
                Column(Modifier.padding(horizontal = JupiterSpacing.screen)) {
                    SectionTitle(stringResource(R.string.tab_library))
                    Row(horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.related)) {
                        Pill(stringResource(R.string.artists), selected = false) {}
                        Pill(stringResource(R.string.albums), selected = false) {}
                        Pill(stringResource(R.string.tracks), selected = true, showCheck = true) {}
                    }
                }
            }
        }
    }
}
