package com.yp.jupiter.data

import android.content.Context
import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import com.yp.jupiter.core.*
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ChallengeJournalTest {
    @Test fun durableAssignmentAndAward() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val key = UUID.randomUUID().toString()
        val dir = File(app.cacheDir, key)
        val context = object : ContextWrapper(app) {
            override fun getNoBackupFilesDir() = dir
            override fun getSharedPreferences(name: String?, mode: Int) =
                app.getSharedPreferences(key, Context.MODE_PRIVATE)
        }
        try {
            val storage = LocalChallenges(context)
            assertFalse(storage.enabled)
            storage.setEnabled(true)
            val params = mapOf("artist" to "Ім’я 🎶", "track" to "Song \"one\"")
            val goal = ChallengeGoal("D58", 1, params, listOf(Long.MAX_VALUE))
            val period = ChallengePeriod("2026-01-05", 1, 100, "UTC", listOf(goal))
            val award = ChallengeCard(goal.id, params, 1, 1, true, period.date)
            val snapshot = ChallengeJournal(period, null, listOf(award))
            storage.save(snapshot)
            val reopened = LocalChallenges(context)
            assertTrue(reopened.enabled)
            assertEquals(snapshot, reopened.read())
            reopened.setEnabled(false)
            assertEquals(snapshot, storage.read())
        } finally {
            app.deleteSharedPreferences(key)
            dir.deleteRecursively()
        }
        Unit
    }
}
