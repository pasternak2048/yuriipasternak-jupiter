package com.yp.jupiter.app

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.yp.jupiter.core.Catalog
import com.yp.jupiter.data.LocalChallenges
import com.yp.jupiter.core.Collections
import com.yp.jupiter.core.Indexer
import com.yp.jupiter.core.LibraryBackup
import com.yp.jupiter.core.Playback
import com.yp.jupiter.core.PlaybackStore
import com.yp.jupiter.core.Preferences
import com.yp.jupiter.ui.navigation.JupiterRoot
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.feature.settings.languageTag
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

// Activities and widgets share the same fallback before Android's per-app locale service.
internal fun Context.withJupiterLanguage(): Context {
    if (Build.VERSION.SDK_INT >= 33) return this
    val tag = languageTag()
    if (tag.isEmpty()) return this
    return createConfigurationContext(Configuration().apply { setLocales(LocaleList.forLanguageTags(tag)) })
}

@AndroidEntryPoint
class MainActivity : JupiterActivity() {
    @Inject lateinit var catalog: Catalog
    @Inject lateinit var collections: Collections
    @Inject lateinit var indexer: Indexer
    @Inject lateinit var playback: Playback
    @Inject lateinit var store: PlaybackStore
    @Inject lateinit var preferences: Preferences
    @Inject lateinit var backup: LibraryBackup
    @Inject lateinit var challenges: LocalChallenges

    private val model by lazy {
        MobileModel(this, catalog, collections, indexer, playback, store.statistics, preferences, backup,
            store.history, challenges, store.challengePlays)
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
