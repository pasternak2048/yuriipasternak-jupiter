package com.yp.jupiter.data

import android.content.Context
import android.util.AtomicFile
import com.yp.jupiter.core.ChallengeCard
import com.yp.jupiter.core.ChallengeGoal
import com.yp.jupiter.core.ChallengeJournal
import com.yp.jupiter.core.ChallengePeriod
import com.yp.jupiter.core.ChallengeStorage
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Assignments and awards are one atomic snapshot, separate from music and manual library backups. */
@Singleton
class LocalChallenges @Inject constructor(@ApplicationContext context: Context) : ChallengeStorage {
    private val preferences = context.getSharedPreferences("challenges", Context.MODE_PRIVATE)
    private val file = AtomicFile(File(context.noBackupFilesDir, "challenges-v1.json"))
    private val writer = Mutex()

    override val enabled get() = preferences.getBoolean("enabled", false)
    override fun setEnabled(enabled: Boolean) {
        preferences.edit().putBoolean("enabled", enabled).apply()
    }

    @Synchronized
    internal fun created() {
        if (enabled) preferences.edit().putInt("created", playlistsCreated() + 1).apply()
    }

    internal fun liked(track: Long, at: Long) {
        if (enabled) preferences.edit().putLong("like:$track", at).apply()
    }

    override fun playlistsCreated() = preferences.getInt("created", 0)
    override fun favoritesAdded() = preferences.all.mapNotNull { (key, value) ->
        if (key.startsWith("like:") && value is Long) key.substringAfter(':').toLong() to value else null
    }.toMap()

    override suspend fun read() = withContext(Dispatchers.IO) {
        writer.withLock {
            val bytes = try { file.readFully() } catch (_: java.io.FileNotFoundException) {
                return@withLock ChallengeJournal()
            }
            val root = JSONObject(bytes.decodeToString())
            fun period(key: String) = root.optJSONObject(key)?.let { obj ->
                ChallengePeriod(obj.getString("date"), obj.getLong("start"), obj.getLong("end"), obj.getString("zone"),
                    obj.getJSONArray("goals").objects { goal ->
                        val ids = goal.getJSONArray("tracks")
                        ChallengeGoal(goal.getString("id"), goal.getLong("target"), goal.params(),
                            List(ids.length()) { ids.getLong(it) })
                    })
            }
            ChallengeJournal(period("daily"), period("weekly"), root.getJSONArray("awards").objects {
                val target = it.getLong("target")
                ChallengeCard(it.getString("id"), it.params(), target, target, true, it.getString("date"))
            })
        }
    }

    override suspend fun save(journal: ChallengeJournal) = withContext(Dispatchers.IO) {
        writer.withLock {
            val root = JSONObject()
            fun putPeriod(key: String, period: ChallengePeriod?) {
                if (period == null) return
                root.put(key, JSONObject().put("date", period.date).put("zone", period.zone)
                    .put("start", period.start).put("end", period.end)
                    .put("goals", JSONArray(period.goals.map {
                        entry(it.id, it.target, it.params).put("tracks", JSONArray(it.tracks))
                    })))
            }
            putPeriod("daily", journal.daily)
            putPeriod("weekly", journal.weekly)
            root.put("awards", JSONArray(journal.awards.map {
                entry(it.id, it.target, it.params).put("date", it.date)
            }))
            val out = file.startWrite()
            try {
                out.write(root.toString().encodeToByteArray())
                file.finishWrite(out)
            } catch (failure: Exception) {
                file.failWrite(out)
                throw failure
            }
        }
    }

    private fun entry(id: String, target: Long, params: Map<String, String>) =
        JSONObject().put("id", id).put("target", target).put("params", JSONObject(params))
    private fun JSONObject.params() = getJSONObject("params").let { values ->
        values.keys().asSequence().associateWith { values.getString(it) }
    }
    private fun <T> JSONArray.objects(map: (JSONObject) -> T) = List(length()) { map(getJSONObject(it)) }
}
