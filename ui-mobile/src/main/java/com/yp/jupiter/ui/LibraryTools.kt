package com.yp.jupiter.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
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

// The catalog and groupBy already return alphabetical results. Leave their stable ties intact.
internal fun List<Track>.sortedTracks(order: LibraryOrder): List<Track> = when (order) {
    LibraryOrder.Descending -> sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.title })
    LibraryOrder.Newest -> sortedByDescending { it.addedAtMs }
    LibraryOrder.Artist -> sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.artist })
    LibraryOrder.Longest -> sortedByDescending { it.durationMs }
    else -> this
}

internal fun List<Group>.sortedGroups(order: LibraryOrder): List<Group> = when (order) {
    LibraryOrder.Descending -> sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.name })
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
    query: String,
    onQuery: (String) -> Unit,
    order: LibraryOrder,
    onOrder: (LibraryOrder) -> Unit,
) {
    var searching by rememberSaveable(category) { mutableStateOf(false) }
    var sorting by remember(category) { mutableStateOf(false) }
    ActionIcon(JupiterIcons.Search, stringResource(R.string.library_search), active = query.isNotBlank()) {
        searching = true
    }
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
    if (searching) {
        var draft by rememberSaveable(query) { mutableStateOf(query) }
        val focus = remember { FocusRequester() }
        fun submit() {
            searching = false
            onQuery(draft.trim())
        }
        ThemedDialog(stringResource(R.string.library_search), { searching = false }) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    label = { Text(stringResource(category.title)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submit() }),
                    trailingIcon = {
                        if (draft.isNotEmpty()) ActionIcon(JupiterIcons.X, stringResource(R.string.clear_search)) {
                            draft = ""
                        }
                    },
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { searching = false }) { Text(stringResource(R.string.cancel)) }
                    TextButton(onClick = ::submit) { Text(stringResource(R.string.tab_search)) }
                }
            }
            LaunchedEffect(focus) { focus.requestFocus() }
        }
    }
}
