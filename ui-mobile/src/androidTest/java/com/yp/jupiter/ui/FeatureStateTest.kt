package com.yp.jupiter.ui

import androidx.activity.ComponentActivity
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ActivityScenario
import com.yp.jupiter.core.ScanRootId
import com.yp.jupiter.core.Track
import com.yp.jupiter.core.TrackId
import com.yp.jupiter.ui.feature.search.SearchViewModel
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test

class FeatureStateTest {
    @Test fun freshSearchRebuildsMatchesFromSavedQueryAndNewCatalog() = runBlocking {
        val catalog = MutableStateFlow(LibraryView(emptyList(), loading = true))
        val state = SavedStateHandle()
        val original = SearchViewModel(catalog, state)
        original.setQuery("Atlas")
        original.viewModelScope.cancel()

        // Simulate a fresh store with just the keys Android would restore.
        val restored = SearchViewModel(catalog, SavedStateHandle(state.keys().associateWith { state.get<Any>(it) }))
        try {
            assertEquals("Atlas", restored.query.value)
            assertEquals(setOf("query"), state.keys())
            val track = Track(TrackId(2), "Song", "Atlas", "Sky", "Ambient", "Music", 90000, 1, 0)
            catalog.value = LibraryView(listOf(track))
            withTimeout(5000) { restored.results.first { it.forQuery("Atlas") == listOf(track) } }
            restored.setQuery("")
            assertEquals("", restored.query.value)
        } finally {
            restored.viewModelScope.cancel()
        }
    }

    @Test fun recreationKeepsFeatureStateAndOneCatalogSubscription() {
        val fixture = MobileFixture()
        val track = Track(TrackId(1), "Northern Lights", "Atlas", "Sky", "Ambient", "Music", 90000, 1, 0)
        fixture.tracks.value = listOf(track)
        val folder = ScanRootId("test")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        try {
            ActivityScenario.launch(ComponentActivity::class.java).use { activity ->
                lateinit var before: MobileModel
                activity.onActivity {
                    before = fixture.createModel(it)
                    before.search.setQuery("Lights")
                    before.scan.removeFolder(folder, TimeUnit.MINUTES.toMillis(1))
                    scope.launch { before.home.shelves.collect {} }
                    scope.launch { before.search.results.collect {} }
                }
                runBlocking {
                    withTimeout(5000) {
                        before.search.results.first { it.forQuery("Lights") == listOf(track) }
                        before.home.shelves.first { it.added == listOf(track) }
                    }
                }
                activity.recreate()
                activity.onActivity {
                    val after = fixture.createModel(it)
                    assertSame(before.library, after.library)
                    assertSame(before.artwork, after.artwork)
                    assertSame(before.home, after.home)
                    assertSame(before.collection, after.collection)
                    assertSame(before.preferences, after.preferences)
                    assertSame(before.statistics, after.statistics)
                    assertEquals("Lights", after.search.query.value)
                    assertEquals(listOf(track), after.search.results.value.forQuery("Lights"))
                    assertEquals(folder, after.scan.pendingRemoval.value)
                    after.scan.undoRemoval()
                    assertNull(before.scan.pendingRemoval.value)
                    assertEquals(1, fixture.tracks.subscriptionCount.value)
                    assertEquals(0, fixture.starts)
                }
            }
        } finally {
            scope.cancel()
            fixture.clear()
        }
    }
}
