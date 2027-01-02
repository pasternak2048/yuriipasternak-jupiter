package com.yp.jupiter.ui.feature.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yp.jupiter.ui.LibraryView
import com.yp.jupiter.ui.SearchResults
import com.yp.jupiter.ui.sharing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*

internal class SearchViewModel(library: StateFlow<LibraryView>, saved: SavedStateHandle?) : ViewModel() {
    private val input = saved?.getMutableStateFlow("query", "") ?: MutableStateFlow("")
    val query = input.asStateFlow()

    fun setQuery(text: String) { input.value = text }

    @OptIn(ExperimentalCoroutinesApi::class)
    internal val results = combine(library, query, ::Pair).mapLatest { (items, search) ->
        items.searchResults(search)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, sharing, SearchResults(query.value, emptyList()))
}
