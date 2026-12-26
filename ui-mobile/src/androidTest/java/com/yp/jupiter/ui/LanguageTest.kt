package com.yp.jupiter.ui

import android.content.res.Configuration
import androidx.test.platform.app.InstrumentationRegistry
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class LanguageTest {
    @Test fun localizedLabelsAndTrackCounts() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        fun check(language: String, settings: String, expected: List<String>) {
            val config = Configuration(context.resources.configuration)
            config.setLocale(Locale.forLanguageTag(language))
            val resources = context.createConfigurationContext(config).resources
            assertEquals(settings, resources.getString(R.string.settings))
            assertEquals(expected, listOf(1, 2, 11, 21).map {
                resources.getQuantityString(R.plurals.track_count, it, it)
            })
        }
        check("en-US", "Settings", listOf("1 track", "2 tracks", "11 tracks", "21 tracks"))
        check("uk-UA", "Налаштування", listOf("1 трек", "2 треки", "11 треків", "21 трек"))
    }
}
