package com.yp.jupiter.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.yp.jupiter.core.Track

internal enum class LibraryOrder(@StringRes val label: Int) {
    Default(R.string.library_sort_name),
    Descending(R.string.library_sort_descending),
    Newest(R.string.library_sort_newest),
    MostTracks(R.string.library_sort_count),
    Artist(R.string.artist),
    Longest(R.string.library_sort_longest);

    fun supports(category: Category) = when (this) {
        Artist, Longest -> category == Category.Tracks
        MostTracks -> category != Category.Tracks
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

internal fun List<Track>.sortedTracks(order: LibraryOrder): List<Track> = when (order) {
    LibraryOrder.Descending -> sortedWith(compareByDescending(naturalName) { it.title })
    LibraryOrder.Newest -> sortedByDescending { it.addedAtMs }
    LibraryOrder.Artist -> sortedWith(compareBy(naturalName) { it.artist })
    LibraryOrder.Longest -> sortedByDescending { it.durationMs }
    else -> sortedWith(compareBy(naturalName) { it.title })
}

internal fun List<Group>.sortedGroups(order: LibraryOrder): List<Group> = when (order) {
    LibraryOrder.Descending -> sortedWith(compareByDescending(naturalName) { it.name })
    LibraryOrder.MostTracks -> sortedByDescending { it.tracks.size }
    LibraryOrder.Newest -> {
        val timestamps = associate { group -> group.key to group.tracks.maxOfOrNull { it.addedAtMs } }
        sortedByDescending { timestamps[it.key] }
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
    var sorting by remember(category) { mutableStateOf(false) }
    if (!searching) ActionIcon(JupiterIcons.Search, stringResource(R.string.library_search), onClick = startSearch)
    Box {
        ActionIcon(JupiterIcons.ListFilter, stringResource(R.string.library_sort), active = order != LibraryOrder.Default) {
            sorting = true
        }
        DropdownMenu(expanded = sorting, onDismissRequest = { sorting = false }) {
            LibraryOrder.entries.filter { it.supports(category) }.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.label)) },
                    modifier = Modifier.heightIn(min = 48.dp).semantics { selected = order == option },
                    trailingIcon = {
                        if (order == option) Icon(JupiterIcons.Check, null, tint = MaterialTheme.colorScheme.primary)
                    },
                    onClick = {
                        sorting = false
                        onOrder(option)
                    },
                )
            }
        }
    }
}
