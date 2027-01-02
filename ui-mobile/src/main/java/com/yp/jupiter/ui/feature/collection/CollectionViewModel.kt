package com.yp.jupiter.ui.feature.collection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yp.jupiter.core.Catalog
import com.yp.jupiter.core.Collections
import com.yp.jupiter.core.Playlist
import com.yp.jupiter.core.PlaylistId
import com.yp.jupiter.core.TrackId
import com.yp.jupiter.ui.UiFeedback
import com.yp.jupiter.ui.sharing
import kotlinx.coroutines.flow.*

internal class CollectionViewModel(
    private val collections: Collections,
    catalog: Catalog,
    private val feedback: UiFeedback,
) : ViewModel() {
    val playlistFiles = PlaylistFiles(viewModelScope, catalog, feedback::notifyUser)
    internal val favorites = collections.favorites.stateIn(viewModelScope, sharing, emptyList())
    internal val playlists = collections.playlists.stateIn(viewModelScope, sharing, emptyList())

    internal fun favorite(id: TrackId) = feedback.write(viewModelScope) { collections.toggleFavorite(id) }
    internal fun replaceTracks(list: Playlist, tracks: List<TrackId>, done: () -> Unit = {}) = feedback.write(viewModelScope) {
        if (collections.replaceTracks(list.id, list.tracks, tracks)) done() else feedback.writeFailed.value = true
    }
    internal fun addToList(playlist: PlaylistId, id: TrackId, done: () -> Unit = {}) =
        feedback.write(viewModelScope) { if (collections.addToPlaylist(playlist, id)) done() else feedback.writeFailed.value = true }
    internal fun deletePlaylist(id: PlaylistId) = feedback.write(viewModelScope) {
        if (!collections.deletePlaylist(id)) feedback.writeFailed.value = true
    }
    internal fun renamePlaylist(id: PlaylistId, name: String) = feedback.write(viewModelScope) {
        if (!collections.renamePlaylist(id, name)) feedback.writeFailed.value = true
    }
    internal fun createPlaylist(name: String, tracks: List<TrackId> = emptyList(), done: () -> Unit = {}) = feedback.write(viewModelScope) {
        if (collections.createPlaylist(name, tracks)) done() else feedback.writeFailed.value = true
    }
}
