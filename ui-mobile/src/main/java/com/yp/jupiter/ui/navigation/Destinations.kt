package com.yp.jupiter.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons

internal enum class Tab(@StringRes val title: Int, val icon: ImageVector) {
    ForYou(R.string.tab_for_you, JupiterIcons.House),
    Search(R.string.tab_search, JupiterIcons.Search),
    Library(R.string.tab_library, JupiterIcons.Music),
    Collection(R.string.tab_collection, JupiterIcons.Heart),
}

internal enum class Entry(@StringRes val title: Int) {
    Settings(R.string.settings),
    PlaybackOptions(R.string.playback_settings),
    Sound(R.string.sound),
    Appearance(R.string.appearance),
    Language(R.string.language),
    About(R.string.about),
    Scan(R.string.scan),
    Maintenance(R.string.maintenance),
    Backup(R.string.backup_title),
    Challenges(R.string.challenges_title),
    Player(R.string.playing),
    Lyrics(R.string.lyrics),
    Queue(R.string.queue),
    Shelf(R.string.tab_for_you),
    Group(R.string.tab_library),
    Playlist(R.string.playlist),
}
