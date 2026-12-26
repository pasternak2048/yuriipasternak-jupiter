package com.yp.jupiter.ui

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

private fun Context.languagePreferences() = getSharedPreferences("language", Context.MODE_PRIVATE)

private fun Context.languageTag(): String =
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
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for ((tag, label) in listOf("" to stringResource(R.string.language_system), "en" to "English", "uk" to "Українська")) {
            Pill(label, current == tag) {
                if (current != tag) {
                    if (Build.VERSION.SDK_INT >= 33) {
                        activity.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
                    } else {
                        activity.languagePreferences().edit().putString("tag", tag).apply()
                        activity.recreate()
                    }
                }
            }
        }
    }
}
