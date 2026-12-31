package com.yp.jupiter.app

import android.content.Context
import android.os.Bundle
import com.yp.jupiter.ui.withJupiterLanguage
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.yp.jupiter.core.Catalog
import com.yp.jupiter.core.Collections
import com.yp.jupiter.core.Indexer
import com.yp.jupiter.core.LibraryBackup
import com.yp.jupiter.core.Playback
import com.yp.jupiter.core.PlaybackStore
import com.yp.jupiter.core.Preferences
import com.yp.jupiter.ui.JupiterRoot
import com.yp.jupiter.ui.MobileModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : JupiterActivity() {
    @Inject lateinit var catalog: Catalog
    @Inject lateinit var collections: Collections
    @Inject lateinit var indexer: Indexer
    @Inject lateinit var playback: Playback
    @Inject lateinit var store: PlaybackStore
    @Inject lateinit var preferences: Preferences
    @Inject lateinit var backup: LibraryBackup

    private val model: MobileModel by viewModels {
        MobileModel.factory(catalog, collections, indexer, playback, store.statistics, preferences, backup, store.history)
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase.withJupiterLanguage())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { JupiterRoot(model) { OutputButton() } }
    }

    override fun onStart() {
        super.onStart()
        playback.connect()
    }

    override fun onStop() {
        playback.disconnect()
        super.onStop()
    }
}
