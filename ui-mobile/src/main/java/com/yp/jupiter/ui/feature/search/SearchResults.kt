package com.yp.jupiter.ui.feature.search

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.yp.jupiter.core.Track
import com.yp.jupiter.ui.LibraryView
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.SearchResults
import com.yp.jupiter.ui.designsystem.components.ActionIcon
import com.yp.jupiter.ui.designsystem.components.focusOutline
import com.yp.jupiter.ui.designsystem.components.slowMarquee
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.designsystem.theme.LocalWideLayout
import com.yp.jupiter.ui.feature.library.Category
import com.yp.jupiter.ui.feature.library.groupBy
import com.yp.jupiter.ui.feature.library.naturalName
import com.yp.jupiter.ui.feature.track.TrackList
import com.yp.jupiter.ui.shared.Artwork
import com.yp.jupiter.ui.shared.TrackText
import com.yp.jupiter.ui.shared.trackCount
import com.yp.jupiter.ui.shared.trackRowPadding

internal data class SearchGroup(val key: String, val name: String, val count: Int, val cover: Track? = null)

// Built once per library snapshot on the search dispatcher. Include ancestors even
// when all their files are in subfolders, and keep equal names on different paths.
internal fun LibraryView.buildSearchGroups(): Map<Category, List<SearchGroup>> {
    fun groups(category: Category) = groupBy(category).filter { it.name.isNotBlank() }.map {
        SearchGroup(it.key, it.name, it.tracks.size, it.tracks.firstOrNull().takeIf { category == Category.Albums })
    }
    val counts = mutableMapOf<String, Int>()
    for (track in tracks) {
        var path = track.folder.trim('/')
        while (path.isNotEmpty()) {
            counts[path] = (counts[path] ?: 0) + 1
            path = path.substringBeforeLast('/', "")
        }
    }
    val folders = counts.map { (path, count) -> SearchGroup("$path/", path.substringAfterLast('/'), count) }
        .sortedWith(compareBy(naturalName) { it.name })
    return linkedMapOf(Category.Artists to groups(Category.Artists), Category.Albums to groups(Category.Albums),
        Category.Folders to folders, Category.Genres to groups(Category.Genres))
}

internal fun recentQueries(previous: List<String>, input: String): List<String> {
    val term = input.trim()
    if (term.isEmpty()) return previous
    return (listOf(term) + previous.filterNot { it.equals(term, ignoreCase = true) }).take(10)
}

internal class SearchHistory(context: Context) {
    private val prefs by lazy { context.getSharedPreferences("recent_searches", Context.MODE_PRIVATE) }
    private val state by lazy { mutableStateOf(List(10) { prefs.getString(it.toString(), null) }.filterNotNull()) }
    val entries get() = state.value

    fun record(input: String) {
        if (input.isNotBlank()) save(recentQueries(entries, input))
    }

    fun remove(term: String) = save(entries - term)
    fun clear() = save(emptyList())

    private fun save(items: List<String>) {
        if (items == entries) return
        state.value = items
        prefs.edit {
            clear()
            items.forEachIndexed { index, item -> putString(index.toString(), item) }
        }
    }
}

@Composable
private fun SearchHeading(label: String, action: String?, count: Int? = null, toggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = JupiterSpacing.actionHeadingTop).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall)
            if (count != null) Text(count.toString(),
                Modifier.background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.small)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        }
        if (action != null) TextButton(onClick = toggle) { Text(action) }
    }
}

@Composable
internal fun SearchList(
    model: MobileModel, results: SearchResults, history: SearchHistory, list: LazyListState,
    open: (Category, String) -> Unit,
) {
    val term = results.query.trim()
    val tracks = results.forQuery(results.query)
    var expanded by rememberSaveable(term) { mutableStateOf(emptyList<Category>()) }
    val focus = LocalFocusManager.current
    fun commit() {
        focus.clearFocus()
        history.record(term)
    }
    fun limit(category: Category, size: Int) =
        if (category in expanded || results.groups.isEmpty() && category == Category.Tracks) size else minOf(3, size)

    @Composable fun heading(category: Category, count: Int) {
        val action = when {
            count <= 3 || category == Category.Tracks && results.groups.isEmpty() -> null
            category in expanded -> stringResource(R.string.search_less)
            else -> stringResource(R.string.search_all, count)
        }
        SearchHeading(stringResource(category.title), action, count.takeIf { action == null || category in expanded }) {
            expanded = if (category in expanded) expanded - category else expanded + category
        }
    }
    TrackList(model, tracks, listState = list, visibleCount = limit(Category.Tracks, tracks.size),
        onResult = ::commit,
        beforeTracks = {
            if (tracks.isNotEmpty() && term.isNotEmpty()) {
                item("tracks") { heading(Category.Tracks, tracks.size) }
            }
        },
        afterTracks = {
            for ((category, matches) in results.groups) {
                item(category.name) { heading(category, matches.size) }
                items(matches.subList(0, limit(category, matches.size)), key = { "$category:${it.key}" }) { group ->
                    SearchGroupRow(model, category, group) {
                        commit()
                        open(category, group.key)
                    }
                }
            }
        })
}

@Composable
private fun SearchGroupRow(
    model: MobileModel, category: Category, group: SearchGroup, open: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().focusOutline().clickable(role = Role.Button, onClick = open).padding(vertical = trackRowPadding()),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (group.cover != null) Artwork(model.artwork, group.cover, Modifier.size(48.dp), thumbnail = true)
        else Icon(when (category) {
            Category.Artists -> JupiterIcons.UserRound
            Category.Folders -> JupiterIcons.Folder
            else -> JupiterIcons.Music
        }, null, Modifier.size(48.dp).background(colors.surfaceContainer, MaterialTheme.shapes.small).padding(12.dp),
            tint = colors.primary)
        val detail = if (category == Category.Folders) group.key.trimEnd('/') else trackCount(group.count)
        TrackText(group.name, detail, Modifier.weight(1f))
        Icon(JupiterIcons.ChevronRight, null, tint = colors.onSurfaceVariant)
    }
}

@Composable
internal fun RecentSearches(history: SearchHistory, choose: (String) -> Unit) {
    val columns = if (LocalWideLayout.current) 2 else 1
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.recent_searches), Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleSmall)
            TextButton(onClick = history::clear) { Text(stringResource(R.string.search_clear_all)) }
        }
        history.entries.chunked(columns).forEach { entries ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.screen)) {
                entries.forEach { entry ->
                    key(entry) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.weight(1f).clickable(role = Role.Button) { choose(entry) }
                                .heightIn(min = 52.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(JupiterIcons.Clock, null, Modifier.size(20.dp), tint = muted)
                                Text(entry, Modifier.weight(1f).slowMarquee(), maxLines = 1,
                                    overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                            }
                            ActionIcon(JupiterIcons.X, stringResource(R.string.search_remove, entry)) {
                                history.remove(entry)
                            }
                        }
                    }
                }
                if (entries.size < columns) Spacer(Modifier.weight(1f))
            }
        }
    }
}
