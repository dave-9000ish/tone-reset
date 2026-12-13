package com.tonereset.app.data

import android.content.Context
import com.tonereset.app.model.SessionRecord
import com.tonereset.app.model.SpacingModel
import com.tonereset.app.model.SymptomEntry
import com.tonereset.app.model.TherapyMode
import com.tonereset.app.model.TherapySettings
import com.tonereset.app.model.ToneGainDb
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

class ToneResetRepository private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<TherapySettings> = _settings.asStateFlow()

    private val _sessions = MutableStateFlow(loadSessions())
    val sessions: StateFlow<List<SessionRecord>> = _sessions.asStateFlow()

    private val _symptoms = MutableStateFlow(loadSymptoms())
    val symptoms: StateFlow<List<SymptomEntry>> = _symptoms.asStateFlow()

    fun updateSettings(transform: (TherapySettings) -> TherapySettings) {
        val updated = transform(_settings.value).sanitized()
        _settings.value = updated
        saveSettings(updated)
    }

    fun addSessionRecord(record: SessionRecord) {
        val updated = (listOf(record) + _sessions.value).take(200)
        _sessions.value = updated
        saveSessions(updated)
    }

    fun deleteSessionRecord(id: Long) {
        val updated = _sessions.value.filterNot { it.id == id }
        _sessions.value = updated
        saveSessions(updated)
    }

    fun addSymptomEntry(
        loudness: Int,
        annoyance: Int,
        note: String,
        matchedSlDb: Int? = null,
        matchedSlFreqHz: Float? = null
    ) {
        val entry = SymptomEntry(
            id = System.currentTimeMillis(),
            timestampMs = System.currentTimeMillis(),
            loudness = loudness.coerceIn(1, 10),
            annoyance = annoyance.coerceIn(1, 10),
            note = note.trim(),
            matchedSlDb = matchedSlDb,
            matchedSlFreqHz = matchedSlFreqHz
        )
        val updated = (listOf(entry) + _symptoms.value).take(200)
        _symptoms.value = updated
        saveSymptoms(updated)
    }

    fun deleteSymptomEntry(id: Long) {
        val updated = _symptoms.value.filterNot { it.id == id }
        _symptoms.value = updated
        saveSymptoms(updated)
    }

    private fun saveSettings(s: TherapySettings) {
        val obj = JSONObject().apply {
            put("leftTinnitusFreqHz", s.leftTinnitusFreqHz.toDouble())
            put("rightTinnitusFreqHz", s.rightTinnitusFreqHz.toDouble())
            put("linkEarPitch", s.linkEarPitch)
            put("mode", s.mode.name)
            put("spacingModel", s.spacingModel.name)
            put("cycleRateHz", s.cycleRateHz.toDouble())
            put("onCycles", s.onCycles)
            put("offCycles", s.offCycles)
            put("notchWidthOctaves", s.notchWidthOctaves.toDouble())
            put("masterVolume", s.masterVolume.toDouble())
            put("linkEarGains", s.linkEarGains)
            put("noiseBalanceLeftDb", s.noiseBalanceLeftDb.toDouble())
            put("noiseBalanceRightDb", s.noiseBalanceRightDb.toDouble())
            put("sessionMinutes", s.sessionMinutes)
            put("toneGains", JSONArray().apply {
                s.toneGains.forEach { g ->
                    put(JSONObject().apply {
                        put("l", g.leftDb.toDouble())
                        put("r", g.rightDb.toDouble())
                    })
                }
            })
        }
        prefs.edit().putString(KEY_SETTINGS, obj.toString()).apply()
    }

    private fun loadSettings(): TherapySettings {
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return TherapySettings()
        return runCatching {
            val obj = JSONObject(raw)
            val legacyFreq = obj.optDouble("tinnitusFreqHz", 6000.0)
            val leftFreq = obj.optDouble("leftTinnitusFreqHz", legacyFreq).toFloat()
            val rightFreq = obj.optDouble("rightTinnitusFreqHz", legacyFreq).toFloat()

            val gainsArr = obj.optJSONArray("toneGains")
            val gains = (0 until 4).map { idx ->
                val gObj = gainsArr?.optJSONObject(idx)
                ToneGainDb(
                    leftDb = gObj?.optDouble("l", 0.0)?.toFloat() ?: 0f,
                    rightDb = gObj?.optDouble("r", 0.0)?.toFloat() ?: 0f
                )
            }
            TherapySettings(
                leftTinnitusFreqHz = leftFreq,
                rightTinnitusFreqHz = rightFreq,
                linkEarPitch = obj.optBoolean("linkEarPitch", false),
                mode = runCatching { TherapyMode.valueOf(obj.optString("mode")) }
                    .getOrDefault(TherapyMode.ACOUSTIC_CR),
                spacingModel = runCatching { SpacingModel.valueOf(obj.optString("spacingModel")) }
                    .getOrDefault(SpacingModel.CLASSIC_TASS_2012),
                cycleRateHz = obj.optDouble("cycleRateHz", 1.5).toFloat(),
                onCycles = obj.optInt("onCycles", 3),
                offCycles = obj.optInt("offCycles", 2),
                notchWidthOctaves = obj.optDouble("notchWidthOctaves", 0.5).toFloat(),
                masterVolume = obj.optDouble("masterVolume", 0.45).toFloat(),
                toneGains = gains,
                linkEarGains = obj.optBoolean("linkEarGains", false),
                noiseBalanceLeftDb = obj.optDouble("noiseBalanceLeftDb", 0.0).toFloat(),
                noiseBalanceRightDb = obj.optDouble("noiseBalanceRightDb", 0.0).toFloat(),
                sessionMinutes = obj.optInt("sessionMinutes", 60)
            ).sanitized()
        }.getOrDefault(TherapySettings())
    }

    private fun saveSessions(list: List<SessionRecord>) {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("timestampMs", r.timestampMs)
                put("mode", r.mode.name)
                put("durationSeconds", r.durationSeconds)
                put("leftFreqHz", r.leftFreqHz.toDouble())
                put("rightFreqHz", r.rightFreqHz.toDouble())
            })
        }
        prefs.edit().putString(KEY_SESSIONS, arr.toString()).apply()
    }

    private fun loadSessions(): List<SessionRecord> {
        val raw = prefs.getString(KEY_SESSIONS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val legacyFreq = o.optDouble("tinnitusFreqHz", 6000.0)
                SessionRecord(
                    id = o.getLong("id"),
                    timestampMs = o.getLong("timestampMs"),
                    mode = runCatching { TherapyMode.valueOf(o.optString("mode")) }
                        .getOrDefault(TherapyMode.ACOUSTIC_CR),
                    durationSeconds = o.getLong("durationSeconds"),
                    leftFreqHz = o.optDouble("leftFreqHz", legacyFreq).toFloat(),
                    rightFreqHz = o.optDouble("rightFreqHz", legacyFreq).toFloat()
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveSymptoms(list: List<SymptomEntry>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("timestampMs", e.timestampMs)
                put("loudness", e.loudness)
                put("annoyance", e.annoyance)
                put("note", e.note)
                if (e.matchedSlDb != null) put("matchedSlDb", e.matchedSlDb)
                if (e.matchedSlFreqHz != null) put("matchedSlFreqHz", e.matchedSlFreqHz.toDouble())
            })
        }
        prefs.edit().putString(KEY_SYMPTOMS, arr.toString()).apply()
    }

    private fun loadSymptoms(): List<SymptomEntry> {
        val raw = prefs.getString(KEY_SYMPTOMS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SymptomEntry(
                    id = o.getLong("id"),
                    timestampMs = o.getLong("timestampMs"),
                    loudness = o.getInt("loudness"),
                    annoyance = o.getInt("annoyance"),
                    note = o.optString("note", ""),
                    matchedSlDb = if (o.has("matchedSlDb")) o.getInt("matchedSlDb") else null,
                    matchedSlFreqHz = if (o.has("matchedSlFreqHz")) o.getDouble("matchedSlFreqHz").toFloat() else null
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val PREFS_NAME = "tone_reset_prefs"
        private const val KEY_SETTINGS = "settings_json"
        private const val KEY_SESSIONS = "sessions_json"
        private const val KEY_SYMPTOMS = "symptoms_json"

        @Volatile
        private var instance: ToneResetRepository? = null

        fun getInstance(context: Context): ToneResetRepository {
            return instance ?: synchronized(this) {
                instance ?: ToneResetRepository(context).also { instance = it }
            }
        }
    }
}
