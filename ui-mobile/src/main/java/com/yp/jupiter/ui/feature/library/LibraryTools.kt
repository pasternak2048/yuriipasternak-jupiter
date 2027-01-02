package com.yp.jupiter.ui.feature.library

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.yp.jupiter.core.Track
import com.yp.jupiter.core.TrackId
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.ActionIcon
import com.yp.jupiter.ui.designsystem.components.CancelButton
import com.yp.jupiter.ui.designsystem.components.Pill
import com.yp.jupiter.ui.designsystem.components.PopupActionHeight
import com.yp.jupiter.ui.designsystem.components.PopupBody
import com.yp.jupiter.ui.designsystem.components.ThemedDialog
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons

internal enum class LibraryOrder {
    Default, Descending, Newest, Oldest, MostTracks, FewestTracks,
    Artist, ArtistDescending, Longest, Shortest, MostPlayed, LeastPlayed, YearDescending, YearAscending;

    fun supports(category: Category) = when (this) {
        Artist, ArtistDescending, Longest, Shortest, MostPlayed, LeastPlayed, YearDescending, YearAscending -> category == Category.Tracks
        MostTracks, FewestTracks -> category != Category.Tracks
        else -> true
    }
}

// Compare digit runs by magnitude without allocating substrings or parsing bounded integers.
internal val naturalName = Comparator<String> { a, b ->
    var i = 0
    var j = 0
    while (i < a.length && j < b.length) {
        if (a[i] in '0'..'9' && b[j] in '0'..'9') {
            while (i < a.length && a[i] == '0') i++
            while (j < b.length && b[j] == '0') j++
            val left = i
            val right = j
            while (i < a.length && a[i] in '0'..'9') i++
            while (j < b.length && b[j] in '0'..'9') j++
            val size = (i - left).compareTo(j - right)
            if (size != 0) return@Comparator size
            for (n in 0 until i - left) {
                val digit = a[left + n].compareTo(b[right + n])
                if (digit != 0) return@Comparator digit
            }
        } else {
            val letter = a[i++].lowercaseChar().compareTo(b[j++].lowercaseChar())
            if (letter != 0) return@Comparator letter
        }
    }
    (a.length - i).compareTo(b.length - j)
}

internal fun List<Track>.sortedTracks(
    order: LibraryOrder, counts: Map<TrackId, Long> = emptyMap(),
): List<Track> = when (order) {
    LibraryOrder.Descending -> sortedWith(compareByDescending(naturalName) { it.title })
    LibraryOrder.Newest -> sortedByDescending { it.addedAtMs }
    LibraryOrder.Oldest -> sortedBy { it.addedAtMs }
    LibraryOrder.Shortest -> sortedBy { if (it.durationMs > 0) it.durationMs else Long.MAX_VALUE }
    LibraryOrder.MostPlayed -> sortedByDescending { counts[it.id] ?: 0L }
    LibraryOrder.LeastPlayed -> sortedBy { counts[it.id] ?: 0L }
    LibraryOrder.YearDescending -> sortedByDescending { it.year }
    LibraryOrder.YearAscending -> sortedBy { if (it.year > 0) it.year else Int.MAX_VALUE }
    LibraryOrder.ArtistDescending -> sortedWith(compareByDescending(naturalName) { it.artist })
    LibraryOrder.Artist -> sortedWith(compareBy(naturalName) { it.artist })
    LibraryOrder.Longest -> sortedByDescending { it.durationMs }
    else -> sortedWith(compareBy(naturalName) { it.title })
}

internal fun List<Group>.sortedGroups(order: LibraryOrder): List<Group> = when (order) {
    LibraryOrder.Descending -> sortedWith(compareByDescending(naturalName) { it.name })
    LibraryOrder.FewestTracks -> sortedBy { it.tracks.size }
    LibraryOrder.MostTracks -> sortedByDescending { it.tracks.size }
    LibraryOrder.Newest, LibraryOrder.Oldest -> {
        val timestamps = associate { group -> group.key to group.tracks.maxOfOrNull { it.addedAtMs } }
        if (order == LibraryOrder.Oldest) sortedBy { timestamps[it.key] } else sortedByDescending { timestamps[it.key] }
    }
    else -> this
}

@Composable
internal fun rememberLibraryOrder(category: Category): MutableState<LibraryOrder> {
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("library_order", Context.MODE_PRIVATE) }
    val order = remember(preferences, category) {
        val saved = preferences.getString(category.name, null)
        mutableStateOf(LibraryOrder.entries.firstOrNull { it.name == saved && it.supports(category) } ?: LibraryOrder.Default)
    }
    val selected = order.value
    LaunchedEffect(category, selected) {
        if (preferences.getString(category.name, LibraryOrder.Default.name) != selected.name) {
            preferences.edit { putString(category.name, selected.name) }
        }
    }
    return order
}

@Composable
internal fun LibraryTools(
    category: Category,
    searching: Boolean,
    startSearch: () -> Unit,
    order: LibraryOrder,
    onOrder: (LibraryOrder) -> Unit,
) {
    var sorting by rememberSaveable(category) { mutableStateOf(false) }
    if (!searching) ActionIcon(JupiterIcons.Search, stringResource(R.string.library_search), onClick = startSearch)
    ActionIcon(JupiterIcons.ListFilter, stringResource(R.string.library_sort), active = order != LibraryOrder.Default) {
        sorting = true
    }
    if (sorting) SortDialog(category, order, { sorting = false }) {
        onOrder(it)
        sorting = false
    }
}

private enum class SortField(val title: Int, val ascending: LibraryOrder, val descending: LibraryOrder) {
    Name(R.string.sort_name, LibraryOrder.Default, LibraryOrder.Descending),
    Artist(R.string.artist, LibraryOrder.Artist, LibraryOrder.ArtistDescending),
    Added(R.string.sort_added, LibraryOrder.Oldest, LibraryOrder.Newest),
    Duration(R.string.duration, LibraryOrder.Shortest, LibraryOrder.Longest),
    Plays(R.string.sort_plays, LibraryOrder.LeastPlayed, LibraryOrder.MostPlayed),
    Year(R.string.maintenance_year, LibraryOrder.YearAscending, LibraryOrder.YearDescending),
    Size(R.string.sort_size, LibraryOrder.FewestTracks, LibraryOrder.MostTracks),
}

@Composable
private fun SortDialog(category: Category, order: LibraryOrder, close: () -> Unit, apply: (LibraryOrder) -> Unit) {
    var field by rememberSaveable { mutableStateOf(SortField.entries.first { order == it.ascending || order == it.descending }) }
    var descending by rememberSaveable { mutableStateOf(order == field.descending) }
    ThemedDialog(stringResource(R.string.library_sort), close, actions = {
        CancelButton(close)
        Button(onClick = { apply(if (descending) field.descending else field.ascending) }) { Text(stringResource(R.string.apply)) }
    }) {
        PopupBody {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill(stringResource(R.string.sort_ascending), !descending) { descending = false }
                Pill(stringResource(R.string.sort_descending), descending) { descending = true }
            }
            SortField.entries.filter { it.ascending.supports(category) }.forEach { option ->
                Row(Modifier.fillMaxWidth().heightIn(min = PopupActionHeight).selectable(
                    selected = field == option, role = Role.RadioButton, onClick = { field = option }
                ), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(option.title), Modifier.weight(1f))
                    RadioButton(selected = option == field, onClick = null)
                }
            }
        }
    }
}
