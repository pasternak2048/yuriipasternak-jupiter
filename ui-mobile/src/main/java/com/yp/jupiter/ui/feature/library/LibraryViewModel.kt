package com.yp.jupiter.ui.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yp.jupiter.core.Catalog
import com.yp.jupiter.ui.LibraryView
import com.yp.jupiter.ui.UiFeedback
import com.yp.jupiter.ui.shared.ArtworkCache
import com.yp.jupiter.ui.sharing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*

internal class LibraryViewModel(catalog: Catalog) : ViewModel() {
    val feedback = UiFeedback()
    val artwork by lazy { ArtworkCache(catalog) }
    internal val library = catalog.tracks.map { LibraryView(it) }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, sharing, LibraryView(emptyList(), loading = true))
}
