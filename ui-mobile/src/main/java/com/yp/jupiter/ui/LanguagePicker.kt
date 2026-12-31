package com.yp.jupiter.ui

import android.app.LocaleManager
import androidx.core.content.edit
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

private fun Context.languagePreferences() = getSharedPreferences("language", Context.MODE_PRIVATE)

internal fun Context.languageTag(): String =
    if (Build.VERSION.SDK_INT >= 33) {
        getSystemService(LocaleManager::class.java).applicationLocales.get(0)?.language.orEmpty()
    } else {
        languagePreferences().getString("tag", "").orEmpty()
    }

// Older Android versions have no per-app locale service.
fun Context.withJupiterLanguage(): Context {
    if (Build.VERSION.SDK_INT >= 33) return this
    val tag = languageTag()
    if (tag.isEmpty()) return this
    return createConfigurationContext(Configuration().apply { setLocales(LocaleList.forLanguageTags(tag)) })
}

@Composable
internal fun languageSummary(): String = when (LocalActivity.current?.languageTag()) {
    "en" -> "English"
    "uk" -> "Українська"
    else -> stringResource(R.string.language_system)
}

@Composable
internal fun LanguagePicker() {
    val activity = LocalActivity.current ?: return
    val current = activity.languageTag()
    Column(Modifier.selectableGroup()) {
        for ((tag, label) in listOf("" to stringResource(R.string.language_system), "en" to "English", "uk" to "Українська")) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).focusOutline()
                    .selectable(current == tag, role = Role.RadioButton, onClick = {
                        if (current != tag) {
                            if (Build.VERSION.SDK_INT >= 33) {
                                activity.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
                            } else {
                                activity.languagePreferences().edit { putString("tag", tag) }
                                activity.recreate()
                            }
                        }
                    }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, Modifier.weight(1f))
                RadioButton(selected = current == tag, onClick = null)
            }
        }
    }
}
