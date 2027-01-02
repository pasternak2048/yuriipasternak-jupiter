package com.yp.jupiter.ui.feature.search

import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.InlineFilter
import com.yp.jupiter.ui.designsystem.theme.JupiterMotion
import com.yp.jupiter.ui.feature.library.Category

@Composable
internal fun SearchField(search: SearchViewModel, history: SearchHistory, showHistory: (Boolean) -> Unit) {
    val query by search.query.collectAsStateWithLifecycle()
    InlineFilter(query, stringResource(R.string.search_hint), stringResource(R.string.clear),
        modifier = Modifier.onFocusChanged { if (it.isFocused) showHistory(true) }
            .pointerInput(history) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    showHistory(true)
                }
            },
        onQuery = { showHistory(it.isEmpty()); search.setQuery(it) },
        onSubmit = { showHistory(false); history.record(query) })
}

@Composable
internal fun SearchScreen(
    model: MobileModel, history: SearchHistory, showing: Boolean,
    showHistory: (Boolean) -> Unit, open: (Category, String) -> Unit,
) {
    val results by model.search.results.collectAsStateWithLifecycle()
    val query = results.query
    val allTracks = androidx.compose.foundation.lazy.rememberLazyListState()
    val matches = androidx.compose.foundation.lazy.rememberLazyListState()
    val list = if (query.isBlank()) allTracks else matches
    val focus = LocalFocusManager.current
    val dragging by list.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragging) { if (dragging) focus.clearFocus() }
    var previous by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(query) }
    LaunchedEffect(query) {
        if (previous != query && query.isNotBlank()) matches.requestScrollToItem(0)
        previous = query
    }
    val recent = showing && history.entries.isNotEmpty()
    androidx.activity.compose.BackHandler(recent) {
        showHistory(false)
        focus.clearFocus()
    }
    val colors = MaterialTheme.colorScheme
    androidx.compose.animation.Crossfade(recent, animationSpec = androidx.compose.animation.core.tween(JupiterMotion.content),
        label = "Search history") { visible ->
        if (visible) RecentSearches(history) { term ->
            showHistory(false)
            history.record(term)
            model.search.setQuery(term)
            focus.clearFocus()
        } else if (results.isEmptyFor(query)) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.search_empty), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.search_tip), color = colors.onSurfaceVariant)
                androidx.compose.material3.TextButton(onClick = { model.search.setQuery(""); showHistory(true) }) {
                    Text(stringResource(R.string.clear_search))
                }
            }
        } else SearchList(model, results, history, list, open)
    }
}
